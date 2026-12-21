package ec.jat.tablaturas

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * El cálculo de la tablatura, sin nada de Android (así se puede probar en la computadora).
 *
 * 1) notas(): de la salida de Basic Pitch (por cada cuadro de ~11,6 ms, 88 teclas: "suena" y "ataque")
 *    saca las notas: dónde empieza, dónde termina y qué tono es.
 *    Es la misma extracción que Basic Pitch (ataque 0,5 · sonido 0,3), con dos arreglos para guitarra:
 *    - sin el "truco de melodía" (inventaba notas sin ataque),
 *    - une los "re-ataques" falsos de una nota que sigue sonando cuando entra otra (ataque < 0,8).
 *    Además quita armónicos (octava, quinta) que salen junto a una nota más fuerte.
 * 2) tablatura(): reparte cada nota en una cuerda y un traste, buscando que la mano se mueva lo menos
 *    posible y que los acordes se puedan tocar (programación dinámica, como un GPS de la mano).
 * 3) bloques() / texto(): dibuja la tablatura de 6 líneas.
 *
 * JanOceans · JAT – Jorge Andrés Toledo · Cuenca, Ecuador · Dic 2026
 */
object Tablatura {

    const val FPS = 22050.0 / 256.0          // cuadros por segundo de Basic Pitch
    /** Afinación estándar, de la 6ª (Mi grave) a la 1ª (Mi agudo), en números MIDI. */
    val AFINACION = intArrayOf(40, 45, 50, 55, 59, 64)
    val NOMBRES = arrayOf("E", "A", "D", "G", "B", "e")
    const val TRASTE_MAX = 19
    /** La tablatura que se está viendo usa la 6ª cuerda en Re (un tono más abajo). */
    @Volatile var sextaRe = false
    /** Nota de la cuerda al aire en la tablatura que se está viendo. */
    fun alAire(c: Int) = AFINACION[c] - (if (c == 0 && sextaRe) 2 else 0)
    private const val TXT_RE = "Afinación: 6ª cuerda en Re (D A D G B e)"
    fun esSextaRe(texto: String) = texto.take(3000).contains(TXT_RE)
    /** Las tablaturas sin esta marca se hicieron con el error de tiempo (notas corridas): conviene rehacerlas. */
    const val MARCA_VERSION = "Cálculo v2 (tiempos corregidos)"

    data class Nota(var ini: Int, var fin: Int, val midi: Int, val fuerza: Float, val ataque: Float)
    /** Un golpe de la guitarra: una o varias notas que empiezan juntas. */
    data class Golpe(val ini: Int, val midis: List<Int>)
    /** Dónde se toca: cuerda (0 = Mi grave … 5 = Mi agudo) → traste. */
    data class Posicion(val cuerdas: Map<Int, Int>)

    // ---------------- 1) Notas ----------------

    /**
     * suena[t*88+k] y ataque[t*88+k]: salida del modelo (k = tecla 0..87, MIDI = k + 21).
     */
    fun notas(suena: FloatArray, ataque: FloatArray, nT: Int,
              umbralAtaque: Float = 0.5f, umbralSuena: Float = 0.3f, minimo: Int = 8, energia: Int = 11): List<Nota> {
        // picos de ataque en el tiempo
        data class Pico(val t: Int, val k: Int)
        val picos = ArrayList<Pico>()
        for (t in 1 until nT - 1) for (k in 0 until 88) {
            val v = ataque[t * 88 + k]
            if (v >= umbralAtaque && v > ataque[(t - 1) * 88 + k] && v >= ataque[(t + 1) * 88 + k]) picos.add(Pico(t, k))
        }
        // del último al primero (igual que Basic Pitch)
        picos.sortWith(compareByDescending<Pico> { it.t }.thenByDescending { it.k })
        val resto = suena.copyOf()
        val ev = ArrayList<Nota>()
        for (p in picos) {
            val t0 = p.t; val k = p.k
            if (t0 >= nT - 1) continue
            var i = t0 + 1; var c = 0
            while (i < nT - 1 && c < energia) { c = if (resto[i * 88 + k] < umbralSuena) c + 1 else 0; i++ }
            i -= c
            if (i - t0 <= minimo) continue
            var s = 0f
            for (j in t0 until i) { s += suena[j * 88 + k]; resto[j * 88 + k] = 0f }
            ev.add(Nota(t0, i, k + 21, s / (i - t0), ataque[t0 * 88 + k]))
        }
        ev.sortWith(compareBy<Nota> { it.ini }.thenBy { it.midi })
        // quitar armónicos: nota 12/19/24 más arriba que empieza casi junto a otra más fuerte
        val fuera = HashSet<Int>()
        for (a in ev.indices) for (b in ev.indices) {
            if (a == b) continue
            val x = ev[a]; val y = ev[b]
            if (abs(x.ini - y.ini) <= 5 && (x.midi - y.midi) in intArrayOf(12, 19, 24) && x.fuerza < y.fuerza * 1.05f) fuera.add(a)
        }
        val limpias = ev.filterIndexed { i, _ -> i !in fuera }
        return unir(limpias)
    }

    /** Une los re-ataques falsos: misma nota que todavía suena (o acaba de callar) y ataque flojo. */
    fun unir(ev: List<Nota>, fuerte: Float = 0.8f, hueco: Int = 15): List<Nota> {
        val orden = ev.sortedWith(compareBy<Nota> { it.ini }.thenBy { it.midi })
        val ultima = HashMap<Int, Nota>()
        val out = ArrayList<Nota>()
        for (x in orden) {
            val u = ultima[x.midi]
            if (u != null && x.ini <= u.fin + hueco && x.ataque < fuerte) { u.fin = max(u.fin, x.fin); continue }
            val n = x.copy(); out.add(n); ultima[x.midi] = n
        }
        return out
    }

    // ---------------- 2) Tablatura ----------------

    /** Junta las notas que empiezan casi a la vez (un rasgueo dura menos de ~90 ms). */
    fun golpes(notas: List<Nota>, juntos: Int = 8): List<Golpe> {
        val out = ArrayList<Golpe>()
        var actual = ArrayList<Nota>()
        for (n in notas.sortedBy { it.ini }) {
            if (actual.isNotEmpty() && n.ini - actual[0].ini > juntos) { out.add(armar(actual)); actual = ArrayList() }
            actual.add(n)
        }
        if (actual.isNotEmpty()) out.add(armar(actual))
        return out
    }

    private fun armar(ns: List<Nota>): Golpe {
        // a la altura de la guitarra (Mi grave a traste 19 de la 1ª) y sin repetidas
        var m = ns.map { var x = it.midi; while (x < 40) x += 12; while (x > 64 + TRASTE_MAX) x -= 12; x }.distinct().sorted()
        if (m.size > 6) m = m.take(6)
        return Golpe(ns[0].ini, m)
    }

    /** Todas las formas razonables de tocar un golpe (cada nota en una cuerda distinta). */
    fun opciones(g: Golpe): List<Posicion> {
        val res = ArrayList<Posicion>()
        val m = g.midis
        fun buscar(i: Int, usadas: Map<Int, Int>) {
            if (res.size > 400) return
            if (i == m.size) { res.add(Posicion(usadas)); return }
            for (c in 0 until 6) {
                if (c in usadas) continue
                val tr = m[i] - AFINACION[c]
                if (tr < 0 || tr > TRASTE_MAX) continue
                // los trastes pisados de un acorde caben en la mano (5 trastes)
                val pisados = usadas.values.filter { it > 0 } + (if (tr > 0) listOf(tr) else emptyList())
                if (pisados.isNotEmpty() && pisados.max() - pisados.min() > 4) continue
                buscar(i + 1, usadas + (c to tr))
            }
        }
        buscar(0, emptyMap())
        if (res.isEmpty()) {
            // no cabe entero: se toca la nota más grave y las que quepan (se deja constancia en el costo)
            return opciones(Golpe(g.ini, g.midis.dropLast(1)))
        }
        return res
    }

    /** Dónde está la mano (promedio de los trastes pisados; las cuerdas al aire no mueven la mano). */
    private fun mano(p: Posicion): Double? {
        val f = p.cuerdas.values.filter { it > 0 }
        return if (f.isEmpty()) null else f.average()
    }

    /** Qué tan incómodo es tocar esa posición sola. */
    private fun costoPropio(p: Posicion): Double {
        val f = p.cuerdas.values.filter { it > 0 }
        var c = 0.0
        if (f.isNotEmpty()) c += (f.max() - f.min()) * 0.6 + f.average() * 0.12   // abrir mucho la mano / irse muy arriba
        // en acordes, mejor cuerdas seguidas (no saltar cuerdas)
        if (p.cuerdas.size > 1) {
            val cs = p.cuerdas.keys.sorted()
            c += (cs.last() - cs.first() + 1 - cs.size) * 0.8
        }
        return c
    }

    /** Elige la mejor posición de cada golpe pensando en toda la canción (Viterbi). */
    fun tablatura(gs: List<Golpe>): List<Posicion> {
        if (gs.isEmpty()) return emptyList()
        val ops = gs.map { opciones(it) }
        val costo = ArrayList<DoubleArray>(); val previo = ArrayList<IntArray>()
        val manoAnt = ArrayList<Array<Double?>>()
        // primer golpe
        costo.add(DoubleArray(ops[0].size) { costoPropio(ops[0][it]) })
        previo.add(IntArray(ops[0].size) { -1 })
        manoAnt.add(Array(ops[0].size) { mano(ops[0][it]) })
        for (i in 1 until gs.size) {
            val o = ops[i]
            val c = DoubleArray(o.size); val pv = IntArray(o.size); val ma = arrayOfNulls<Double>(o.size)
            val pausa = (gs[i].ini - gs[i - 1].ini) / FPS     // con más tiempo entre golpes, moverse cuesta menos
            for (j in o.indices) {
                val mj = mano(o[j]); val propio = costoPropio(o[j])
                var mejor = Double.MAX_VALUE; var cual = 0; var mano2: Double? = mj
                for (k in ops[i - 1].indices) {
                    val ant = manoAnt[i - 1][k]
                    val mover = if (mj == null || ant == null) 0.0 else abs(mj - ant) / (1.0 + min(pausa, 2.0))
                    val v = costo[i - 1][k] + mover + propio
                    if (v < mejor) { mejor = v; cual = k; mano2 = mj ?: ant }
                }
                c[j] = mejor; pv[j] = cual; ma[j] = mano2
            }
            costo.add(c); previo.add(pv); manoAnt.add(ma)
        }
        // camino de vuelta
        val res = arrayOfNulls<Posicion>(gs.size)
        var j = costo.last().indices.minBy { costo.last()[it] }
        for (i in gs.indices.reversed()) { res[i] = ops[i][j]; j = previo[i][j] }
        return res.map { it!! }
    }

    // ---------------- 3) Dibujo ----------------

    /**
     * Tablatura en texto, en renglones de [ancho] caracteres (para que se lea en el celular sin achicar letra).
     * Cada renglón empieza con el minuto:segundo. La separación entre golpes sigue el tiempo (más guiones = más espera).
     */
    /** Un golpe dentro del dibujo: cuándo suena, en qué columna está y qué cuerda/traste se pisa. */
    data class GolpeVista(val t: Double, val col: Int, val cuerdas: Map<Int, Int>, val voz: Int = 0, val nota: String? = null)

    /** Un renglón de la tablatura: desde qué segundo empieza, su dibujo (6 líneas) y sus golpes con tiempo. */
    data class Bloque(val segundo: Double, val dibujo: String, val golpes: List<GolpeVista>)

    /**
     * Tablatura en renglones de [ancho] caracteres (para que se lea en el celular sin achicar letra).
     * La separación entre golpes sigue el tiempo (más guiones = más espera).
     */
    fun bloques(gs: List<Golpe>, ps: List<Posicion>, ancho: Int = 34): List<Bloque> =
        bloquesDe(gs.indices.map { GolpeVista(gs[it].ini / FPS, 0, ps[it].cuerdas) }, ancho)

    /**
     * Vuelve a armar los renglones a partir de los golpes con su segundo (sirve para cambiar el tamaño
     * de letra y para las tablaturas importadas). La columna de cada golpe se recalcula.
     */
    fun bloquesDe(golpes: List<GolpeVista>, ancho: Int = 34, re: Boolean = false): List<Bloque> {
        val gs = golpes.filter { it.cuerdas.isNotEmpty() }
        val out = ArrayList<Bloque>()
        var i = 0
        while (i < gs.size) {
            val lineas = Array(6) { StringBuilder() }
            val vistas = ArrayList<GolpeVista>()
            val desde = gs[i].t
            while (i < gs.size) {
                val p = gs[i].cuerdas
                val w = p.values.maxOf { it.toString().length }
                val espera = if (i + 1 < gs.size) gs[i + 1].t - gs[i].t else 0.25
                val guiones = (espera / 0.15).toInt().coerceIn(1, 4)
                if (lineas[0].isNotEmpty() && lineas[0].length + w + guiones > ancho - 2) break
                vistas.add(gs[i].copy(col = lineas[0].length + 2))
                for (c in 0 until 6) {
                    val t = p[c]?.toString() ?: ""
                    lineas[c].append(t.padEnd(w, '-')).append("-".repeat(guiones))
                }
                i++
            }
            val sb = StringBuilder()
            for (c in 5 downTo 0) { sb.append(if (c == 0 && re) "D" else NOMBRES[c]).append('|').append(lineas[c]); if (c > 0) sb.append('\n') }
            out.add(Bloque(desde, sb.toString(), vistas))
        }
        return out
    }

    /** Varias guitarras a la vez: el renglón de la 1ª y debajo lo que tocan las otras en ese mismo rato. */
    fun bloquesJuntas(golpes: List<GolpeVista>, ancho: Int = 34, re: Boolean = false): List<Bloque> {
        val voces = golpes.map { it.voz }.distinct().sorted()
        val base = bloquesDe(golpes.filter { it.voz == voces.firstOrNull() }, ancho)
        if (voces.size < 2 || base.isEmpty()) return bloquesDe(golpes, ancho, re)
        val out = ArrayList<Bloque>()
        for ((k, b) in base.withIndex()) {
            val ini = if (k == 0) -1e9 else b.segundo
            val fin = base.getOrNull(k + 1)?.segundo ?: 1e18
            out.add(b)
            for (v in voces.drop(1)) out.addAll(bloquesDe(golpes.filter { it.voz == v && it.t >= ini && it.t < fin }, ancho))
        }
        return out
    }

    /** Nombres de las guitarras guardadas juntas (líneas «## n Nombre»). */
    fun voces(texto: String): List<String> = Regex("(?m)^## (\\d+) (.+)$").findAll(texto)
        .map { it.groupValues[1].toInt() to it.groupValues[2] }.distinct().sortedBy { it.first }.map { it.second }.toList()

    /**
     * Junta varias guitarras en una tablatura que se pueda tocar con una sola mano. Arreglos, en orden:
     * octava si no alcanza, quitar repetidas, quitar notas del medio (melodía y bajo se cuidan), subir el bajo.
     * Devuelve los golpes (con la nota del arreglo) y el % de notas que quedaron tal cual.
     */
    fun unir(pistas: List<List<GolpeVista>>): Pair<List<GolpeVista>, Int> {
        val ns = pistas.flatMap { p -> p.flatMap { g -> g.cuerdas.map { (c, tr) -> g.t to AFINACION[c] + tr } } }.sortedBy { it.first }
        if (ns.isEmpty()) return emptyList<GolpeVista>() to 100
        val gs = ArrayList<Golpe>(); val ts = ArrayList<Double>(); val marcas = ArrayList<String?>()
        var cambios = 0; var i = 0
        while (i < ns.size) {
            var j = i; while (j < ns.size && ns[j].first - ns[i].first <= 0.03) j++
            val q = ArrayList<String>()
            val m = ns.subList(i, j).map { it.second }.map { o -> var x = o; while (x < 40) x += 12; while (x > 64 + TRASTE_MAX) x -= 12
                if (x != o) { cambios++; q.add("cambié de octava una nota que no alcanzaba") }; x }
            val r = m.distinct().sorted().toMutableList()
            if (r.size < m.size) q.add("quité una nota repetida (la tocaban las dos)")
            while (r.size > 1 && opciones(Golpe(0, r)).none { it.cuerdas.size == r.size }) {
                cambios++
                when {
                    r.size >= 3 -> { r.removeAt(r.size / 2); q.add("quité una nota del medio para que alcance la mano") }
                    r[0] + 12 < r[1] -> { r[0] += 12; q.add("subí el bajo una octava") }
                    else -> { r.removeAt(0); q.add("quité el bajo: no alcanzaba junto a la melodía") }
                }
            }
            gs.add(Golpe((ns[i].first * FPS).toInt(), r)); ts.add(ns[i].first)
            marcas.add(q.distinct().joinToString("; ").ifEmpty { null })
            i = j
        }
        val ps = tablatura(gs)
        return gs.indices.map { GolpeVista(ts[it], 0, ps[it].cuerdas, 0, marcas[it]) } to (100 - cambios * 100 / ns.size).coerceAtLeast(0)
    }

    fun tiempo(seg: Double): String { val s = seg.toInt(); return String.format("%d:%02d", s / 60, s % 60) }

    /** Toda la tablatura como texto (es lo que se guarda en Descargas). */
    fun texto(titulo: String, bs: List<Bloque>, origen: String? = null, ritmo: Double? = null, voces: List<String> = emptyList(), re: Boolean = false): String {
        val sb = StringBuilder()
        sb.append(titulo).append('\n')
        sb.append(if (re) TXT_RE else "Afinación estándar (E A D G B e)").append(" · la línea de arriba es la 1ª cuerda (Mi agudo)\n")
        sb.append(origen ?: "Hecha por Tablaturas JAT a partir de la guitarra separada (aproximada: revísala con el oído)").append('\n')
        if (ritmo != null) sb.append("Ritmo: ").append(ritmo.toInt()).append(" golpes por minuto\n")
        sb.append("Las líneas que empiezan con @ son los segundos de cada golpe (las usa la app)\n")
        sb.append(MARCA_VERSION).append("\n\n")
        for (b in bs) {
            val v = b.golpes.firstOrNull()?.voz ?: 0
            if (voces.size > 1) sb.append("## ").append(v + 1).append(' ').append(voces.getOrElse(v) { "Guitarra ${v + 1}" }).append('\n')
            sb.append(tiempo(b.segundo)).append('\n').append(b.dibujo).append('\n')
            // tiempos exactos de cada golpe (para la línea de tiempo al volver a abrir)
            sb.append("@ ").append(b.golpes.joinToString(" ") { String.format(java.util.Locale.US, "%.2f", it.t) }).append('\n')
            // notas arregladas (al unir guitarras): «! golpe=qué se hizo»
            val ar = b.golpes.withIndex().filter { it.value.nota != null }
            if (ar.isNotEmpty()) sb.append("! ").append(ar.joinToString(" | ") { "${it.index}=${it.value.nota}" }).append('\n')
            sb.append('\n')
        }
        sb.append("JanOceans · JAT – Jorge Andrés Toledo · Cuenca, Ecuador\n")
        return sb.toString()
    }

    /** Golpes por minuto guardados en el archivo (las importadas lo traen; las detectadas no). */
    fun ritmo(texto: String): Double? = Regex("(?m)^Ritmo: (\\d+) golpes por minuto").find(texto)?.groupValues?.get(1)?.toDoubleOrNull()

    /** Lee una tablatura guardada (el .txt de Descargas) y la vuelve a partir en renglones con su tiempo. */
    fun leer(texto: String): List<Bloque> {
        val out = ArrayList<Bloque>()
        val l = texto.replace("\r", "").split('\n')
        val hora = Regex("^(\\d+):(\\d\\d)$")
        var i = 0; var voz = 0
        while (i < l.size) {
            if (l[i].startsWith("## ")) l[i].substring(3).substringBefore(' ').toIntOrNull()?.let { voz = it - 1 }
            val m = hora.find(l[i].trim())
            if (m != null && (1..6).all { i + it < l.size && l[i + it].length > 2 && l[i + it][1] == '|' }) {
                val seg = m.groupValues[1].toInt() * 60 + m.groupValues[2].toInt()
                val renglones = (1..6).map { l[i + it] }
                val tiempos = l.getOrNull(i + 7)?.takeIf { it.startsWith("@") }
                    ?.substring(1)?.trim()?.split(' ')?.mapNotNull { it.toDoubleOrNull() }
                i += if (tiempos != null) 8 else 7
                val notas = l.getOrNull(i)?.takeIf { it.startsWith("! ") }?.substring(2)?.split(" | ")
                    ?.mapNotNull { x -> x.substringBefore('=').toIntOrNull()?.let { it to x.substringAfter('=') } }?.toMap()
                if (notas != null) i++
                val gv = golpesDe(renglones, seg.toDouble(), tiempos).mapIndexed { k, g -> g.copy(voz = voz, nota = notas?.get(k)) }
                out.add(Bloque(seg.toDouble(), renglones.joinToString("\n"), gv))
            } else i++
        }
        return out
    }

    /** Encuentra en el dibujo dónde está cada golpe y qué traste tiene cada cuerda. */
    fun golpesDe(renglones: List<String>, desde: Double, tiempos: List<Double>?): List<GolpeVista> {
        // renglones[0] = 1ª cuerda (e) … renglones[5] = 6ª (E); en el mapa, cuerda 0 = 6ª
        val largo = renglones.maxOf { it.length }
        fun car(r: Int, j: Int) = if (j < renglones[r].length) renglones[r][j] else '-'
        val out = ArrayList<GolpeVista>()
        var j = 2
        var t = desde
        var ultimaCol = -1
        while (j < largo) {
            val empieza = (0 until 6).any { car(it, j).isDigit() && !car(it, j - 1).isDigit() }
            if (empieza) {
                val cuerdas = HashMap<Int, Int>()
                var fin = j
                for (r in 0 until 6) if (car(r, j).isDigit()) {
                    var k = j; while (k < largo && car(r, k).isDigit()) k++
                    cuerdas[5 - r] = renglones[r].substring(j, k).toInt(); fin = maxOf(fin, k)
                }
                // sin tiempos guardados (archivos viejos): se estima por los guiones (0,15 s cada uno)
                if (ultimaCol >= 0) t += (j - ultimaCol - 1).coerceAtLeast(1) * 0.15 * 0.6
                val tt = tiempos?.getOrNull(out.size) ?: t
                out.add(GolpeVista(tt, j, cuerdas))
                ultimaCol = j; j = fin
            } else j++
        }
        return out
    }

    /** Nombre de la cuerda para mostrar: 0 → "6ª (Mi grave)" … 5 → "1ª (Mi agudo)". */
    fun nombreCuerda(c: Int): String = arrayOf(if (sextaRe) "6ª cuerda (Re grave)" else "6ª cuerda (Mi grave)", "5ª cuerda (La)", "4ª cuerda (Re)",
        "3ª cuerda (Sol)", "2ª cuerda (Si)", "1ª cuerda (Mi agudo)")[c]

    /** Nombre de una nota para mostrar (ej. 57 → "La3"). */
    fun nombreNota(midi: Int): String {
        val n = arrayOf("Do", "Do#", "Re", "Re#", "Mi", "Fa", "Fa#", "Sol", "Sol#", "La", "La#", "Si")
        return n[midi % 12] + (midi / 12 - 1)
    }
}
