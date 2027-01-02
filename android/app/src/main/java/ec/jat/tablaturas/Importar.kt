package ec.jat.tablaturas

import java.io.ByteArrayInputStream
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory
import org.w3c.dom.Element
import kotlin.math.abs
import kotlin.math.pow

/**
 * Importa tablaturas bajadas de internet, sin nada de Android (se prueba en la computadora):
 *  - Guitar Pro 3, 4 y 5 (.gp3 .gp4 .gp5): notas, cuerdas, trastes y ritmo exactos.
 *  - MusicXML (.musicxml .xml .mxl, p. ej. de MuseScore): si trae tablatura usa sus cuerdas; si no, las calcula.
 *  - MIDI (.mid): notas y ritmo; las cuerdas y trastes se calculan (como en las detectadas).
 *  - Texto (e|---5---): lo que se copia de una página; el ritmo es aproximado.
 * En MusicXML se siguen las repeticiones (‖: :‖, 1ª y 2ª vez, D.S./D.C. y Coda); en los demás se lee de corrido.
 *
 * JanOceans · JAT – Jorge Andrés Toledo · Cuenca, Ecuador · Dic 2026
 */
object Importar {

    /** Una pista del archivo (Guitar Pro y MusicXML pueden traer varias guitarras). */
    data class Pista(val nombre: String, val golpes: List<Tablatura.GolpeVista>, val esGuitarra: Boolean, val aviso: String? = null,
                     val notas: List<Arreglo.Nota> = emptyList())
    data class Resultado(val titulo: String?, val formato: String, val ritmo: Double?, val pistas: List<Pista>, val aviso: String? = null, val letra: List<Letra.Silaba> = emptyList())

    class NoSoportado(msg: String) : Exception(msg)

    /** Reconoce el formato por su contenido (no por el nombre) y lo lee. */
    fun leer(bytes: ByteArray, nombre: String): Resultado {
        val inicio = String(bytes.copyOf(minOf(bytes.size, 40)), Charsets.ISO_8859_1)
        val n = nombre.lowercase()
        return when {
            inicio.contains("FICHIER GUITAR PRO") || inicio.contains("FICHIER GUITARE PRO") -> GuitarPro(bytes).leer()
            inicio.startsWith("MThd") -> midi(bytes)
            inicio.startsWith("BCFZ") || inicio.startsWith("BCFS") -> throw NoSoportado("Los archivos .gpx (Guitar Pro 6) todavía no se pueden abrir. Busca la misma canción en .gp5, .gp4 o .gp3.")
            inicio.startsWith("PK") -> zip(bytes, n)
            else -> {
                val txt = decodificar(bytes)
                if (txt.contains("<score-partwise") || txt.contains("<score-timewise")) musicXml(txt)
                else texto(txt)
            }
        }
    }

    private fun decodificar(b: ByteArray): String {
        val u = String(b, Charsets.UTF_8)
        return if (u.contains('\uFFFD')) String(b, Charsets.ISO_8859_1) else u
    }

    // ---------------- Golpes a partir de notas sin cuerda ----------------

    /** Notas con su segundo y tono (MIDI): se juntan en golpes y se reparten en cuerdas con el mismo cálculo de la app. */
    /** [fuerza]: qué tan fuerte se tocó cada nota (0 a 127), si el archivo lo dice; el golpe pega con la fuerza de su nota más fuerte. */
    fun golpesDeNotas(notas: List<Pair<Double, Int>>, fuerza: List<Int>? = null): List<Tablatura.GolpeVista> {
        if (notas.isEmpty()) return emptyList()
        val media = fuerza?.sorted()?.let { it[it.size / 2] }?.coerceAtLeast(1) ?: 1; val pega = ArrayList<Float>(); var tope = 0
        val fz = java.util.IdentityHashMap<Pair<Double, Int>, Int>(); if (fuerza != null) notas.forEachIndexed { i, x -> fz[x] = fuerza[i] }
        val orden = notas.sortedBy { it.first }
        val gs = ArrayList<Tablatura.Golpe>()
        val tiempos = ArrayList<Double>()
        var grupo = ArrayList<Pair<Double, Int>>()
        fun cerrar() {
            if (grupo.isEmpty()) return
            var m = grupo.map { var x = it.second; while (x < 40) x += 12; while (x > 64 + Tablatura.TRASTE_MAX) x -= 12; x }.distinct().sorted()
            if (m.size > 6) m = m.takeLast(6)
            gs.add(Tablatura.Golpe((grupo[0].first * Tablatura.FPS).toInt(), m)); tiempos.add(grupo[0].first)
            pega.add(if (fuerza == null) 1f else (tope.toFloat() / media).let { it * it }.coerceIn(.35f, 1.4f)); tope = 0
            grupo = ArrayList()
        }
        for (x in orden) {
            if (grupo.isNotEmpty() && x.first - grupo[0].first > 0.03) cerrar()
            grupo.add(x); tope = maxOf(tope, fz[x] ?: 0)
        }
        cerrar()
        val ps = Tablatura.tablatura(gs)
        return gs.indices.map { Tablatura.GolpeVista(tiempos[it], 0, ps[it].cuerdas, fuerza = pega[it]) }
    }

    /** Si la afinación no es la estándar, se pasan las notas a la estándar (la app usa E A D G B e). */
    private fun aEstandar(notas: List<Triple<Double, Int, Int>>, afinacion: IntArray): Pair<List<Tablatura.GolpeVista>, Boolean> {
        // notas: (segundo, cuerda 0 = la más grave, traste)
        val estandar = afinacion.size == 6 && afinacion.contentEquals(Tablatura.AFINACION)
        if (estandar) {
            val porT = notas.groupBy { Math.round(it.first * 1000) }.toSortedMap()
            return porT.map { (_, ns) ->
                val m = HashMap<Int, Int>()
                for (n in ns) if (n.second in 0..5 && n.third in 0..30) m[n.second] = n.third
                Tablatura.GolpeVista(ns[0].first, 0, m)
            }.filter { it.cuerdas.isNotEmpty() } to false
        }
        return golpesDeNotas(notas.mapNotNull { n -> afinacion.getOrNull(n.second)?.let { n.first to it + n.third } }) to true
    }

    // ---------------- Guitar Pro 3 / 4 / 5 ----------------

    /** Lector de Guitar Pro 3, 4 y 5 (formato binario; sigue la misma estructura que PyGuitarPro). */
    class GuitarPro(private val b: ByteArray) {
        private var p = 0
        private var ver = 3; private var sub = 0   // 3.00, 4.06, 5.00, 5.10…

        private fun u8(): Int { if (p >= b.size) throw NoSoportado("El archivo Guitar Pro está incompleto o dañado."); return b[p++].toInt() and 0xFF }
        private fun i8(): Int = u8().toByte().toInt()
        private fun bool() = u8() != 0
        private fun i16(): Int { val v = u8() or (u8() shl 8); return v.toShort().toInt() }
        private fun i32(): Int = u8() or (u8() shl 8) or (u8() shl 16) or (u8() shl 24)
        private fun skip(n: Int) { p += n; if (p > b.size) throw NoSoportado("El archivo Guitar Pro está incompleto o dañado.") }
        private fun texto(n: Int): String { val s = String(b, p, minOf(n, b.size - p), Charsets.ISO_8859_1); skip(n); return s }
        /** byte con el largo + [tam] bytes fijos */
        private fun byteSizeString(tam: Int): String { val n = u8(); val s = String(b, p, minOf(n, tam, b.size - p), Charsets.ISO_8859_1); skip(tam); return s }
        /** int con el largo + texto */
        private fun intSizeString(): String { val n = i32(); return texto(maxOf(0, n)) }
        /** int (largo+1) + byte largo + texto */
        private fun intByteSizeString(): String { val n = i32() - 1; val m = u8(); return texto(if (n >= 0) n else m) }

        private val gp5 get() = ver >= 5
        private val gp510 get() = ver == 5 && sub >= 10

        data class Cabecera(val num: Int, val den: Int)
        private class Track(val nombre: String, val cuerdas: Int, val afinacion: IntArray, val bateria: Boolean)

        fun leer(): Resultado {
            val version = byteSizeString(30)
            val m = Regex("v(\\d)\\.(\\d+)").find(version) ?: throw NoSoportado("No reconozco esta versión de Guitar Pro.")
            ver = m.groupValues[1].toInt(); sub = m.groupValues[2].toInt()
            if (ver !in 3..5) throw NoSoportado("Guitar Pro $ver todavía no se puede abrir.")
            // datos de la canción
            val titulo = intByteSizeString(); intByteSizeString(); val artista = intByteSizeString(); intByteSizeString(); intByteSizeString()
            if (gp5) intByteSizeString()   // música
            intByteSizeString(); intByteSizeString(); intByteSizeString()
            repeat(i32().coerceIn(0, 1000)) { intByteSizeString() }
            var tempo: Int
            if (ver == 3) {
                bool(); tempo = i32(); i32()
            } else if (ver == 4) {
                bool(); lyrics(); tempo = i32(); i32(); i8()
            } else {
                lyrics()
                if (gp510) { i32(); i32(); skip(11) }      // efecto maestro + ecualizador
                skip(4 * 2 + 4 * 4 + 4 + 2); repeat(10) { intByteSizeString() }   // hoja
                intByteSizeString(); tempo = i32()
                if (gp510) bool()
                i8(); i32()
            }
            skip(64 * 12)              // canales MIDI
            if (gp5) { skip(19 * 2); i32() }
            val nCompases = i32(); val nPistas = i32()
            if (nCompases !in 1..5000 || nPistas !in 1..64) throw NoSoportado("El archivo Guitar Pro parece dañado.")
            val cab = ArrayList<Cabecera>()
            var num = 4; var den = 4
            for (i in 0 until nCompases) {
                if (gp5 && i > 0) skip(1)
                val f = u8()
                if (f and 0x01 != 0) num = i8()
                if (f and 0x02 != 0) den = i8()
                if (f and 0x08 != 0) i8()
                if (!gp5) {
                    if (f and 0x10 != 0) u8()
                    if (f and 0x20 != 0) { intByteSizeString(); skip(4) }
                    if (f and 0x40 != 0) skip(2)
                } else {
                    if (f and 0x20 != 0) { intByteSizeString(); skip(4) }
                    if (f and 0x40 != 0) skip(2)
                    if (f and 0x10 != 0) u8()
                    if (f and 0x03 != 0) skip(4)
                    if (f and 0x10 == 0) skip(1)
                    u8()
                }
                cab.add(Cabecera(num, den))
            }
            val tracks = ArrayList<Track>()
            for (t in 0 until nPistas) {
                if (gp5 && (t == 0 || !gp510)) skip(1)
                val f = u8()
                val nombre = byteSizeString(40).trim()
                val nc = i32()
                val af = IntArray(7) { i32() }
                i32(); i32(); i32(); i32(); i32(); skip(4)
                if (gp5) {
                    i16(); u8(); u8()
                    u8(); i32(); i32(); i32(); skip(12)
                    i32(); i32(); i32()
                    if (gp510) i32() else { i16(); skip(1) }
                    if (gp510) { skip(4); intByteSizeString(); intByteSizeString() }
                }
                // afinación: la cuerda 1 (la más aguda) va primero
                val n = nc.coerceIn(1, 7)
                tracks.add(Track(nombre, n, IntArray(n) { af[n - 1 - it] }, f and 0x01 != 0))
            }
            if (gp5) skip(if (gp510) 1 else 2)
            // compases: tiempo en "negras" desde el inicio + cambios de tempo
            val notas = Array(nPistas) { ArrayList<Triple<Double, Int, Int>>() }   // (negra, cuerda, traste)
            val tempos = ArrayList<Pair<Double, Int>>().apply { add(0.0 to tempo) }
            var inicio = 0.0
            for (c in cab) {
                val largo = c.num * 4.0 / c.den
                for (t in 0 until nPistas) {
                    val voces = if (gp5) 2 else 1
                    for (v in 0 until voces) {
                        var x = inicio
                        val nb = i32()
                        if (nb !in 0..512) throw NoSoportado("El archivo Guitar Pro parece dañado (compás raro).")
                        repeat(nb) { x += golpe(tracks[t], x, notas[t], tempos) }
                    }
                    if (gp5 && p < b.size) u8()     // salto de línea (el último puede faltar)
                }
                inicio += largo
            }
            // negras → segundos con los cambios de tempo
            val ts = tempos.sortedBy { it.first }
            fun segundo(q: Double): Double {
                var s = 0.0; var qa = 0.0; var bpm = ts[0].second.coerceIn(20, 400)
                for ((qq, tt) in ts) {
                    if (qq > q) break
                    s += (qq - qa) * 60.0 / bpm; qa = qq; bpm = tt.coerceIn(20, 400)
                }
                return s + (q - qa) * 60.0 / bpm
            }
            val pistas = ArrayList<Pista>()
            for ((i, tr) in tracks.withIndex()) {
                if (tr.bateria || notas[i].isEmpty()) continue
                // cuerda: en el archivo 1 = aguda; en la app 0 = la más grave
                val ns = notas[i].map { (q, s, f) -> Triple(segundo(q), tr.cuerdas - s, f) }
                val (gs, convertida) = aEstandar(ns, tr.afinacion)
                val esGuit = tr.cuerdas == 6 && !tr.nombre.lowercase().let { it.contains("bass") || it.contains("bajo") }
                pistas.add(Pista(tr.nombre.ifBlank { "Pista ${i + 1}" }, gs, esGuit,
                    if (convertida) "Esta pista no está en afinación estándar: se pasó a E A D G B e." else null))
            }
            if (pistas.isEmpty()) throw NoSoportado("El archivo no tiene pistas de guitarra con notas.")
            val nombreCancion = listOf(titulo.trim(), artista.trim()).filter { it.isNotEmpty() }.joinToString(" - ").ifBlank { null }
            return Resultado(nombreCancion, "Guitar Pro $ver", tempo.toDouble(), pistas)
        }

        private fun lyrics() { i32(); repeat(5) { i32(); intSizeString() } }

        /** Lee un golpe y devuelve cuánto dura (en negras). */
        private fun golpe(tr: Track, x: Double, notas: MutableList<Triple<Double, Int, Int>>, tempos: MutableList<Pair<Double, Int>>): Double {
            val f = u8()
            var vacio = false
            if (f and 0x40 != 0) { val st = u8(); vacio = st == 0x00 }
            val d = i8()
            var dur = 2.0.pow(-d.toDouble())
            if (f and 0x01 != 0) dur *= 1.5
            if (f and 0x20 != 0) {
                val tup = i32()
                val base = when (tup) { 3 -> 2; 5, 6, 7 -> 4; 9, 10, 11, 12, 13 -> 8; else -> tup }
                if (tup > 0) dur = dur * base / tup
            }
            if (f and 0x02 != 0) acorde()
            if (f and 0x04 != 0) intByteSizeString()
            if (f and 0x08 != 0) efectosGolpe()
            if (f and 0x10 != 0) { val tt = mezcla(); if (tt > 0) tempos.add(x to tt) }
            val cuerdas = u8()
            for (s in 1..tr.cuerdas) {
                if (cuerdas and (1 shl (7 - s)) != 0) {
                    val (tipo, traste) = nota()
                    if (tipo != 2 && tipo != 3 && traste >= 0) notas.add(Triple(x, s, traste))
                }
            }
            if (gp5) { val f2 = i16(); if (f2 and 0x0800 != 0) u8() }
            return if (vacio) 0.0 else dur
        }

        private fun acorde() {
            val nuevo = u8() and 0x01 != 0
            if (!nuevo) {
                intByteSizeString()
                if (i32() != 0) skip(6 * 4)
            } else if (ver == 3) {
                skip(1 + 3); skip(5 * 4); skip(1); byteSizeString(22); skip(4 * 4); skip(6 * 4); skip(4 + 8 + 8 + 8); skip(7 + 1)
            } else {
                skip(1 + 3 + 3); skip(4 + 4); skip(1); byteSizeString(22); skip(3); skip(4); skip(7 * 4); skip(1 + 15); skip(7 + 1 + 7 + 1)
            }
        }

        private fun efectosGolpe() {
            val f1 = u8()
            val f2 = if (ver >= 4) u8() else 0
            if (f1 and 0x20 != 0) { if (ver == 3) { u8(); i32() } else u8() }
            if (f2 and 0x04 != 0) bend()
            if (f1 and 0x40 != 0) skip(2)
            if (f2 and 0x02 != 0) skip(1)
        }

        private fun bend() { i8(); i32(); val n = i32(); if (n !in 0..100) throw NoSoportado("El archivo Guitar Pro parece dañado."); skip(n * 9) }

        /** Cambio de sonido/tempo; devuelve el tempo nuevo (o -1). */
        private fun mezcla(): Int {
            i8()
            if (gp5) { i32(); i32(); i32(); if (gp510) i32() else { i16(); skip(1) }; if (!gp510) skip(1) }
            val vals = IntArray(6) { i8() }
            if (gp5) intByteSizeString()
            val tempo = i32()
            for (v in vals) if (v >= 0) i8()
            if (tempo >= 0) { i8(); if (gp510) bool() }
            if (ver >= 4) i8()
            if (gp5) { i8(); if (gp510) { intByteSizeString(); intByteSizeString() } }
            return tempo
        }

        /** Lee una nota: devuelve (tipo: 1 normal, 2 ligada, 3 muerta; traste). */
        private fun nota(): Pair<Int, Int> {
            val f = u8()
            var tipo = 1; var traste = -1
            if (f and 0x20 != 0) tipo = u8()
            if (!gp5 && f and 0x01 != 0) skip(2)
            if (f and 0x10 != 0) i8()
            if (f and 0x20 != 0) traste = i8()
            if (f and 0x80 != 0) skip(2)
            if (gp5) { if (f and 0x01 != 0) skip(8); u8() }
            if (f and 0x08 != 0) efectosNota()
            return tipo to traste
        }

        private fun efectosNota() {
            val f1 = u8()
            val f2 = if (ver >= 4) u8() else 0
            if (f1 and 0x01 != 0) bend()
            if (f1 and 0x10 != 0) skip(if (gp5) 5 else 4)
            if (f2 and 0x04 != 0) skip(1)
            if (f2 and 0x08 != 0) skip(1)
            if (f2 and 0x10 != 0) {
                val h = i8()
                if (gp5) { if (h == 2) skip(3) else if (h == 3) skip(1) }
            }
            if (f2 and 0x20 != 0) skip(2)
        }
    }

    // ---------------- MusicXML ----------------

    private fun zip(bytes: ByteArray, nombre: String): Resultado {
        val archivos = HashMap<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { z ->
            while (true) { val e = z.nextEntry ?: break; if (!e.isDirectory && archivos.size < 50) archivos[e.name] = z.readBytes() }
        }
        if (archivos.keys.any { it.endsWith("score.gpif") }) throw NoSoportado("Los archivos .gp (Guitar Pro 7 u 8) todavía no se pueden abrir. Busca la misma canción en .gp5, .gp4 o .gp3.")
        // .mxl: MusicXML comprimido
        val cont = archivos["META-INF/container.xml"]?.let { String(it, Charsets.UTF_8) }
        val raiz = cont?.let { Regex("full-path=\"([^\"]+)\"").find(it)?.groupValues?.get(1) }
        val xml = (raiz?.let { archivos[it] } ?: archivos.entries.firstOrNull { it.key.endsWith(".xml") || it.key.endsWith(".musicxml") }?.value)
            ?: throw NoSoportado("Ese archivo comprimido no trae una partitura que pueda abrir.")
        return musicXml(decodificar(xml))
    }

    fun musicXml(txt: String): Resultado {
        val f = DocumentBuilderFactory.newInstance()
        try { f.setFeature("http://apache.org/xml/features/nonvalidating/load-external-dtd", false) } catch (e: Exception) {}
        try { f.isValidating = false; f.isExpandEntityReferences = false } catch (e: Exception) {}
        val limpio = txt.replace(Regex("<!DOCTYPE[^>]*>"), "")
        val doc = f.newDocumentBuilder().parse(ByteArrayInputStream(limpio.toByteArray(Charsets.UTF_8)))
        val raiz = doc.documentElement
        fun hijos(e: Element, n: String) = (0 until e.childNodes.length).map { e.childNodes.item(it) }.filterIsInstance<Element>().filter { it.tagName == n }
        fun hijo(e: Element, n: String) = hijos(e, n).firstOrNull()
        fun texto(e: Element?, n: String) = e?.let { hijo(it, n)?.textContent?.trim() }
        val titulo = listOfNotNull(texto(hijo(raiz, "work"), "work-title"), texto(raiz, "movement-title")).firstOrNull { it.isNotBlank() }
            ?: hijos(raiz, "credit").firstOrNull { texto(it, "credit-type") == "title" }?.let { texto(it, "credit-words") }?.takeIf { it.isNotBlank() }
        val nombres = HashMap<String, String>()
        hijo(raiz, "part-list")?.let { pl -> for (sp in hijos(pl, "score-part")) nombres[sp.getAttribute("id")] = texto(sp, "part-name") ?: "" }
        val pistas = ArrayList<Pista>()
        var ritmoGeneral: Double? = null
        // el ritmo suele venir solo en la 1ª parte: se guardan las partes y después se usan los tempos de la que los trae
        class Parte(val id: String, val tempos: List<Pair<Double, Double>>, val con: List<Triple<Double, Int, Int>>, val sin: List<DoubleArray>, val af: IntArray?, val lineas: Int, val pegan: Map<Double, Double>, val secos: List<Double>, val letra: List<Letra.Silaba>)
        val partes = ArrayList<Parte>()
        var orden: List<Int>? = null
        for (part in hijos(raiz, "part")) {
            val compases = hijos(part, "measure")
            val ord = orden ?: ordenCompases(compases).also { orden = it }
            var divisiones = 1.0
            var q = 0.0                     // posición en negras
            var ultimaIni = 0.0
            val tempos = ArrayList<Pair<Double, Double>>()
            val conCuerda = ArrayList<Triple<Double, Int, Int>>(); val pegan = HashMap<Double, Double>(); val secos = ArrayList<Double>()
            val sinCuerda = ArrayList<DoubleArray>()   // inicio, duración (negras), tono, pentagrama
            var afinacion: IntArray? = null
            var lineas = 6; val letra = ArrayList<Letra.Silaba>(); val veces = HashMap<Int, Int>()
            for (nc in ord) {
                val comp = compases.getOrNull(nc) ?: continue; val vez = (veces[nc] ?: 0) + 1; veces[nc] = vez
                var qFin = q                // el compás termina donde termina su voz más larga
                for (e in (0 until comp.childNodes.length).map { comp.childNodes.item(it) }.filterIsInstance<Element>()) {
                    when (e.tagName) {
                        "attributes" -> {
                            texto(e, "divisions")?.toDoubleOrNull()?.let { if (it > 0) divisiones = it }
                            hijo(e, "staff-details")?.let { sd ->
                                texto(sd, "staff-lines")?.toIntOrNull()?.let { lineas = it }
                                val st = hijos(sd, "staff-tuning")
                                if (st.isNotEmpty()) {
                                    val a = IntArray(st.size)
                                    for (x in st) {
                                        val l = x.getAttribute("line").toIntOrNull() ?: continue
                                        a.getOrNull(l - 1)?.let { a[l - 1] = midiDe(texto(x, "tuning-step"), texto(x, "tuning-alter"), texto(x, "tuning-octave")) ?: 0 }
                                    }
                                    afinacion = a
                                }
                            }
                        }
                        "direction" -> {
                            val s = e.getElementsByTagName("sound").let { if (it.length > 0) it.item(0) as Element else null }
                            s?.getAttribute("tempo")?.toDoubleOrNull()?.let { tempos.add(q to it); if (ritmoGeneral == null) ritmoGeneral = it }
                        }
                        "sound" -> e.getAttribute("tempo").toDoubleOrNull()?.let { tempos.add(q to it); if (ritmoGeneral == null) ritmoGeneral = it }
                        "backup" -> q -= (texto(e, "duration")?.toDoubleOrNull() ?: 0.0) / divisiones
                        "forward" -> q += (texto(e, "duration")?.toDoubleOrNull() ?: 0.0) / divisiones
                        "note" -> {
                            val dur = (texto(e, "duration")?.toDoubleOrNull() ?: 0.0) / divisiones
                            val acorde = hijo(e, "chord") != null
                            val gracia = hijo(e, "grace") != null
                            val ini = if (acorde) ultimaIni else q
                            val ligada = hijos(e, "tie").any { it.getAttribute("type") == "stop" }
                            val silencio = hijo(e, "rest") != null
                            if (!silencio && !ligada && !gracia && !acorde) hijos(e, "lyric").let { l -> l.firstOrNull { it.getAttribute("number") == "$vez" } ?: if (vez > 1 || l.size == 1 && l[0].getAttribute("number").let { n -> n.isEmpty() || n == "1" || n.toIntOrNull() == null }) l.firstOrNull() else null }?.let { l -> val x = hijos(l, "text").joinToString(" ") { it.textContent.trim() }.trim(); if (x.isNotEmpty() && letra.none { z -> abs(z.t - q) < .01 }) letra.add(Letra.Silaba(q, q + dur, x, texto(l, "syllabic") in setOf("begin", "middle"))) }
                            if (!silencio && !ligada && !gracia) {
                                val tec = e.getElementsByTagName("technical").let { if (it.length > 0) it.item(0) as Element else null }
                                val cuerda = texto(tec, "string")?.toIntOrNull()
                                val traste = texto(tec, "fret")?.toIntOrNull()
                                val pitch = hijo(e, "pitch")
                                val midi = pitch?.let { midiDe(texto(it, "step"), texto(it, "alter"), texto(it, "octave")) }
                                val v = e.getAttribute("dynamics").toDoubleOrNull(); if (v != null) pegan[ini] = maxOf(pegan[ini] ?: 0.0, v)
                                if (texto(e, "notehead") == "x") secos.add(ini)                       // cuerda apagada: suena seca, no es una nota
                                else if (cuerda != null && traste != null) conCuerda.add(Triple(ini, cuerda, traste))
                                else if (midi != null) sinCuerda.add(doubleArrayOf(ini, dur, midi.toDouble(), texto(e, "staff")?.toDoubleOrNull() ?: 0.0))
                            } else if (ligada && !silencio) {
                                // ligadura: se alarga la nota que ya sonaba
                                val x = hijo(e, "pitch")?.let { midiDe(texto(it, "step"), texto(it, "alter"), texto(it, "octave")) }
                                if (x != null) sinCuerda.lastOrNull { it[2].toInt() == x && abs(it[0] + it[1] - ini) < 0.01 }?.let { it[1] += dur }
                            }
                            if (!acorde) { ultimaIni = q; if (!gracia) q += dur }
                        }
                    }
                    if (q > qFin) qFin = q
                }
                q = qFin
            }
            partes.add(Parte(part.getAttribute("id"), tempos, conCuerda, sinCuerda, afinacion, lineas, pegan, secos, letra))
        }
        val comun = partes.maxByOrNull { it.tempos.size }?.tempos ?: emptyList()
        var letra = emptyList<Letra.Silaba>()
        for (pa in partes) {
            val pegan = pa.pegan; val conCuerda = pa.con; val sinCuerda = pa.sin; val afinacion = pa.af; val lineas = pa.lineas
            val ts = (listOf(0.0 to (ritmoGeneral ?: 120.0)) + pa.tempos.ifEmpty { comun }).sortedBy { it.first }
            fun segundo(x: Double): Double {
                var s = 0.0; var qa = 0.0; var bpm = ts[0].second
                for ((qq, tt) in ts) { if (qq > x) break; s += (qq - qa) * 60.0 / bpm; qa = qq; bpm = tt.coerceIn(20.0, 400.0) }
                return s + (x - qa) * 60.0 / bpm
            }
            if (pa.letra.size > letra.size) letra = pa.letra.map { Letra.Silaba(segundo(it.t), segundo(it.fin), it.texto, it.sigue) }
            val nombre = nombres[pa.id]?.ifBlank { null } ?: "Pista ${pistas.size + 1}"
            var gs: List<Tablatura.GolpeVista>
            var aviso: String? = null
            if (conCuerda.size >= sinCuerda.size && conCuerda.isNotEmpty()) {
                // en MusicXML la línea 1 de staff-tuning es la cuerda más grave; <string>1</string> es la más aguda
                val af = afinacion?.takeIf { a -> a.all { it > 0 } } ?: Tablatura.AFINACION.copyOf(lineas.coerceAtMost(6))
                val ns = conCuerda.map { (x, s, fr) -> Triple(segundo(x), af.size - s, fr) }
                val r = aEstandar(ns, af)
                gs = r.first
                if (r.second) aviso = "Esta pista no está en afinación estándar: se pasó a E A D G B e."
            } else {
                gs = golpesDeNotas(sinCuerda.map { segundo(it[0]) to it[2].toInt() })
                if (gs.isNotEmpty()) aviso = "La partitura no traía cuerdas ni trastes: la app los calculó."
            }
            if (gs.isEmpty()) continue
            // la fuerza de cada golpe y las cuerdas apagadas, si la partitura las trae
            if (pegan.values.distinct().size > 3) { val media = pegan.values.sorted()[pegan.size / 2].coerceAtLeast(1.0); val tm = java.util.TreeMap<Double, Float>(); for ((x, v) in pegan) tm[segundo(x)] = (v / media).let { it * it }.toFloat().coerceIn(.35f, 1.4f)
                gs = gs.map { g -> val k = tm.floorEntry(g.t + .002); if (k != null && g.t - k.key < .03) g.copy(fuerza = k.value) else g } }
            if (pa.secos.isNotEmpty()) { val hay = java.util.TreeSet(gs.map { it.t }); gs = (gs + pa.secos.map { segundo(it) }.distinct().filter { x -> (hay.floor(x + .03) ?: -9.0) < x - .03 }.map { Tablatura.GolpeVista(it, 0, mapOf(0 to 0, 1 to 0, 2 to 0), mano = 'x', fuerza = .8f) }).sortedBy { it.t } }
            val dosManos = sinCuerda.any { it[3] > 1.5 }
            val notas = if (conCuerda.size >= sinCuerda.size) emptyList() else sinCuerda.map {
                val s = segundo(it[0]); Arreglo.Nota(s, segundo(it[0] + it[1]) - s, it[2].toInt(), if (!dosManos) -1 else if (it[3] > 1.5) 1 else 0) }
            val esGuit = nombre.lowercase().let { (it.contains("guit") || it.contains("tab")) && !it.contains("bass") && !it.contains("bajo") } || conCuerda.isNotEmpty()
            pistas.add(Pista(nombre, gs, esGuit, aviso, notas))
        }
        if (pistas.isEmpty()) throw NoSoportado("La partitura no tiene notas que pueda pasar a tablatura.")
        return Resultado(titulo, "MusicXML", ritmoGeneral, pistas, letra = letra)
    }

    /** En qué orden se tocan los compases: repeticiones, casillas de 1ª y 2ª vez, D.S./D.C., Coda y Fine. */
    private fun ordenCompases(cs: List<Element>): List<Int> {
        class C(var abre: Boolean = false, var cierra: Int = 0, var casilla: Set<Int> = emptySet(), var segno: Boolean = false, var coda: Boolean = false,
                var aCoda: Boolean = false, var ds: Boolean = false, var dc: Boolean = false, var fine: Boolean = false)
        val info = cs.map { C() }
        var abierta = emptySet<Int>()
        for ((i, c) in cs.withIndex()) {
            val x = info[i]
            fun todos(n: String) = c.getElementsByTagName(n).let { l -> (0 until l.length).map { l.item(it) as Element } }
            var termina = false
            for (e in todos("ending")) if (e.getAttribute("type") == "start") abierta = e.getAttribute("number").split(',', ' ').mapNotNull { it.trim().toIntOrNull() }.toSet() else termina = true
            x.casilla = abierta; if (termina) abierta = emptySet()
            for (e in todos("repeat")) if (e.getAttribute("direction") == "forward") x.abre = true else x.cierra = (e.getAttribute("times").toIntOrNull() ?: 2).coerceIn(2, 8)
            for (e in todos("sound")) {
                if (e.hasAttribute("segno")) x.segno = true; if (e.hasAttribute("coda")) x.coda = true
                if (e.hasAttribute("tocoda")) x.aCoda = true; if (e.hasAttribute("dalsegno")) x.ds = true
                if (e.hasAttribute("dacapo")) x.dc = true; if (e.hasAttribute("fine")) x.fine = true
            }
            if (todos("segno").isNotEmpty()) x.segno = true
        }
        val out = ArrayList<Int>()
        var i = 0; var inicio = 0; var vez = 1; var salto = false
        while (i < cs.size && out.size < cs.size * 8 + 8) {
            val x = info[i]
            if (x.abre && inicio != i) { inicio = i; vez = 1 }
            if (x.casilla.isNotEmpty() && !salto && vez !in x.casilla) { i++; continue }
            if (x.casilla.isNotEmpty() && salto && (i + 1 until cs.size).any { info[it].casilla.isNotEmpty() && (i..it).all { k -> info[k].casilla.isNotEmpty() } && info[it].casilla != x.casilla }) { i++; continue }
            out.add(i)
            if (salto && x.fine) break
            if (salto && x.aCoda) { val c = info.indexOfFirst { it.coda }; if (c > i) { i = c; continue } }
            if (x.cierra > 0 && !salto) { if (vez < x.cierra) { vez++; i = inicio; continue } else { vez = 1; inicio = i + 1 } }
            if (!salto && (x.ds || x.dc)) { salto = true; i = if (x.ds) info.indexOfFirst { it.segno }.coerceAtLeast(0) else 0; continue }
            // al salir de la última casilla empieza otra sección
            if (x.casilla.isNotEmpty() && x.cierra == 0 && info.getOrNull(i + 1)?.casilla?.isEmpty() == true) { vez = 1; inicio = i + 1 }
            i++
        }
        return out
    }

    private fun midiDe(paso: String?, alter: String?, octava: String?): Int? {
        val base = when (paso?.uppercase()) { "C" -> 0; "D" -> 2; "E" -> 4; "F" -> 5; "G" -> 7; "A" -> 9; "B" -> 11; else -> return null }
        val o = octava?.toIntOrNull() ?: return null
        return (o + 1) * 12 + base + (alter?.toDoubleOrNull()?.toInt() ?: 0)
    }

    // ---------------- MIDI ----------------

    fun midi(b: ByteArray): Resultado {
        var p = 0
        fun u8() = b[p++].toInt() and 0xFF
        fun u16() = (u8() shl 8) or u8()
        fun u32() = (u8() shl 24) or (u8() shl 16) or (u8() shl 8) or u8()
        fun vlq(): Int { var v = 0; repeat(4) { val c = u8(); v = (v shl 7) or (c and 0x7F); if (c and 0x80 == 0) return v }; return v }
        p = 4; val hl = u32(); u16(); val nTr = u16(); val div = u16(); p = 8 + hl
        if (div and 0x8000 != 0) throw NoSoportado("Este MIDI usa un tiempo que no puedo leer (SMPTE).")
        class Ev(val tick: Long, val canal: Int, val nota: Int, var fin: Long, val v: Int)
        val notasPorPista = ArrayList<Pair<String, ArrayList<Ev>>>()
        val tempos = ArrayList<Pair<Long, Int>>().apply { add(0L to 500000) }
        val programa = HashMap<Int, Int>()
        for (t in 0 until nTr) {
            if (p + 8 > b.size) break
            val id = String(b, p, 4, Charsets.ISO_8859_1); p += 4
            val len = u32(); val fin = minOf(b.size, p + len)
            if (id != "MTrk") { p = fin; continue }
            var tick = 0L; var estado = 0; var nombre = ""
            val evs = ArrayList<Ev>(); val suenan = HashMap<Int, Ev>()
            try {
                while (p < fin) {
                    tick += vlq()
                    var c = u8()
                    if (c < 0x80) { p--; c = estado } else if (c < 0xF0) estado = c
                    when {
                        c == 0xFF -> {
                            val tipo = u8(); val l = vlq()
                            if (tipo == 0x51 && l == 3) tempos.add(tick to ((u8() shl 16) or (u8() shl 8) or u8()))
                            else { if (tipo == 0x03) nombre = String(b, p, minOf(l, fin - p), Charsets.ISO_8859_1); p += l }
                        }
                        c == 0xF0 || c == 0xF7 -> p += vlq()
                        c and 0xF0 == 0x90 -> { val n = u8(); val v = u8(); val k = (c and 0x0F) * 128 + n
                            suenan.remove(k)?.fin = tick; if (v > 0) { val x = Ev(tick, c and 0x0F, n, tick + div, v); evs.add(x); suenan[k] = x } }
                        c and 0xF0 == 0x80 -> { val n = u8(); u8(); suenan.remove((c and 0x0F) * 128 + n)?.fin = tick }
                        c and 0xF0 == 0xA0 || c and 0xF0 == 0xB0 || c and 0xF0 == 0xE0 -> p += 2
                        c and 0xF0 == 0xC0 -> programa[c and 0x0F] = u8()
                        c and 0xF0 == 0xD0 -> p += 1
                        else -> break
                    }
                }
            } catch (e: IndexOutOfBoundsException) {}
            p = fin
            if (evs.isNotEmpty()) notasPorPista.add(nombre.trim() to evs)
        }
        val ts = tempos.sortedBy { it.first }
        fun segundo(tick: Long): Double {
            var s = 0.0; var ta = 0L; var us = ts[0].second
            for ((tt, u) in ts) { if (tt > tick) break; s += (tt - ta).toDouble() / div * us / 1e6; ta = tt; us = u }
            return s + (tick - ta).toDouble() / div * us / 1e6
        }
        val pistas = ArrayList<Pista>()
        for ((i, par) in notasPorPista.withIndex()) {
            // separar por canal (el 10 es batería)
            // una guitarra escrita en varios canales (melodía y bajo) es una sola guitarra
            for ((canal, evs) in par.second.groupBy { val g = programa[it.canal] ?: 0; if (it.canal != 9 && g in 24..31) 100 else it.canal }) {
                if (canal == 9) continue
                val prog = programa[if (canal == 100) evs[0].canal else canal] ?: 0
                val gs = golpesDeNotas(evs.map { segundo(it.tick) to it.nota }, if (evs.map { it.v }.distinct().size > 3) evs.map { it.v } else null)
                if (gs.isEmpty()) continue
                val nombre = par.first.ifBlank { "Pista ${i + 1}" + if (par.second.map { it.canal }.distinct().size > 1) " (canal ${canal + 1})" else "" }
                pistas.add(Pista(nombre, gs, prog in 24..31 || nombre.lowercase().contains("guit"), "El MIDI no trae cuerdas ni trastes: la app los calculó.",
                    evs.map { val s = segundo(it.tick); Arreglo.Nota(s, segundo(it.fin) - s, it.nota, -1) }))
            }
        }
        if (pistas.isEmpty()) throw NoSoportado("El MIDI no tiene notas.")
        val bpm = 60_000_000.0 / ts.firstOrNull { it.first == 0L }.let { (ts.lastOrNull { x -> x.first == 0L } ?: ts[0]).second }
        return Resultado(null, "MIDI", bpm, pistas)
    }

    // ---------------- Texto (e|---5---) ----------------

    /**
     * Tablatura en texto, como la que se copia de una página. Busca grupos de 6 renglones seguidos (e B G D A E)
     * y toma cada número como un traste. Cada guion es un pedacito de tiempo (ritmo aproximado).
     */
    fun texto(txt: String, segPorGuion: Double = 0.11): Resultado {
        val l = txt.replace("\r", "").replace("\t", "    ").split('\n')
        val esCuerda = Regex("^\\s*([eEbBgGdDaA]|[1-6])?\\s*[|:]?\\s*[-0-9|hpbr/\\\\~xX().<>=*sS^]{6,}\\s*\\|?\\s*$")
        val golpes = ArrayList<Tablatura.GolpeVista>()
        var t = 0.0
        var titulo: String? = null
        var i = 0
        while (i < l.size) {
            if (titulo == null && l[i].isNotBlank() && !esCuerda.matches(l[i])) titulo = l[i].trim().take(80)
            if (i + 5 < l.size && (0..5).all { esCuerda.matches(l[i + it]) && l[i + it].count { c -> c == '-' } >= 3 }) {
                // quitar el nombre de la cuerda y alinear
                val r = (0..5).map { k ->
                    val s = l[i + k]
                    val m = Regex("^\\s*([eEbBgGdDaA]|[1-6])?\\s*[|:]?").find(s)!!
                    s.substring(m.range.last + 1)
                }
                val largo = r.maxOf { it.length }
                fun car(k: Int, j: Int) = if (j < r[k].length) r[k][j] else '-'
                var j = 0
                var ultima = -1
                while (j < largo) {
                    val empieza = (0..5).any { car(it, j).isDigit() && (j == 0 || !car(it, j - 1).isDigit()) }
                    if (empieza) {
                        val cuerdas = HashMap<Int, Int>()
                        var fin = j + 1
                        for (k in 0..5) if (car(k, j).isDigit() && (j == 0 || !car(k, j - 1).isDigit())) {
                            var e = j; while (e < largo && car(k, e).isDigit() && e - j < 2) e++
                            val v = r[k].substring(j, minOf(e, r[k].length)).toIntOrNull()
                            if (v != null && v <= 24) cuerdas[5 - k] = v
                            fin = maxOf(fin, e)
                        }
                        if (ultima >= 0) {
                            val guiones = (ultima + 1 until j).count { x -> (0..5).any { car(it, x) == '-' } && (0..5).none { car(it, x) == '|' } }
                            t += maxOf(1, guiones) * segPorGuion
                        }
                        if (cuerdas.isNotEmpty()) golpes.add(Tablatura.GolpeVista(t, 0, cuerdas))
                        ultima = j; j = fin
                    } else j++
                }
                t += 4 * segPorGuion
                i += 6
            } else i++
        }
        if (golpes.isEmpty()) throw NoSoportado("No encontré una tablatura en ese texto (6 renglones seguidos tipo e|---5---).")
        return Resultado(titulo, "Texto", null, listOf(Pista("Guitarra", golpes, true, "Tablatura en texto: el ritmo es aproximado (no viene en el texto).")))
    }

    /** ¿Las dos listas tienen casi las mismas notas? */
    fun parecidas(a: List<Tablatura.GolpeVista>, b: List<Tablatura.GolpeVista>, tol: Double = 0.05): Boolean =
        a.size == b.size && a.indices.all { abs(a[it].t - b[it].t) < tol && a[it].cuerdas == b[it].cuerdas }
}
