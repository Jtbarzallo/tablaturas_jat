package ec.jat.tablaturas

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * El ritmo de la mano derecha: cuándo baja (a), cuándo sube (s), cuándo es mute (x) y cuándo pasa sin tocar (-). Sin nada de Android.
 * La mano es un péndulo: baja en los tiempos (1, 2, 3, 4) y sube en los «y». Cada letra de un ritmo es medio tiempo;
 * si empieza con «2», va al doble (un cuarto de tiempo: rumba). Mayúscula = golpe con acento. b = el pulgar toca el bajo; c = el pulgar toca la otra cuerda gruesa; r = rasgueado flamenco (se abren los dedos).
 * JanOceans · JAT – Jorge Andrés Toledo · Cuenca, Ecuador · Dic 2026
 */
object Ritmo {
    class Patron(val nombre: String, val para: String, val pasos: String)
    val LISTA = listOf(
        Patron("Solo abajo", "Para empezar: una bajada en cada tiempo", "a-a-a-a-"),
        Patron("Abajo y arriba", "La mano no para: baja y sube parejo", "asasasas"),
        Patron("Balada", "El más usado en baladas y pop", "a-as-sas"),
        Patron("Con mute", "Golpe seco en el 2 y en el 4: pop, cumbia", "a-xsa-xs"),
        Patron("Vals", "De tres tiempos: valses y pasillos", "a-asas"),
        Patron("Rumba flamenca", "La de los Gipsy Kings: golpe seco en el medio y acentos en 1, 4 y 7", "2AsaSxsAs"),
        Patron("Rumba con rasgueado", "La misma, abriendo los dedos al comienzo", "2R-aSxsAs"),
        Patron("Bulería", "Flamenco de 12 tiempos, con acento en 12, 3, 6, 8 y 10", "RsaAsaAsAsAs"),
        Patron("Ranchera", "De tres tiempos: el pulgar cambia de cuerda y dos bajadas", "B-a-a-C-a-a-"),
        Patron("Bolero", "Lento y romántico: bajo y mano suave", "B-asC-as"),
        Patron("Rock", "Con golpe seco en el 2 y en el 4, y subidas que empujan", "2A-a-XsaS-sa-XsaS"),
        Patron("Balada de piano", "Para baladas hechas en piano, como las de Keane: el bajo, y la mano que va llenando", "2B-a-A-asC-asA-as"),
    )
    fun cuerpo(p: String) = p.removePrefix("2")
    fun rapido(p: String) = p.startsWith("2")
    fun valido(p: String?) = p != null && cuerpo(p).let { q -> q.length in 4..16 && q.all { it.lowercaseChar() in "asxbcr-" } && q.any { it != '-' } }
    private fun fuerza(m: Char, pasos: String) = if (pasos.none { it.isUpperCase() }) 1f else if (m.isUpperCase()) 1.25f else .82f

    private fun fuerte(g: Tablatura.GolpeVista) = Toque.tipo(g.cuerdas.keys) == Toque.Tipo.RASGUEO
    /** Qué golpes son acordes rasgueados (uno de 4 cuerdas salteadas también, si está entre rasgueos). */
    fun acordes(gs: List<Tablatura.GolpeVista>) = BooleanArray(gs.size) { i ->
        fuerte(gs[i]) || gs[i].cuerdas.size >= 4 && listOf(i - 1, i + 1).any { j -> j in gs.indices && Math.abs(gs[j].t - gs[i].t) < 1.5 && fuerte(gs[j]) } }

    /** Como la grabación: deduce abajo o arriba por el momento en que cae cada rasgueo. */
    fun auto(golpes: List<Tablatura.GolpeVista>, bpm: Double? = null): List<Tablatura.GolpeVista> = porVoz(golpes) { gs ->
        val es = acordes(gs); val ix = gs.indices.filter { es[it] }; val out = gs.toMutableList()
        var a = 0
        while (a < ix.size) {
            var b = a; while (b + 1 < ix.size && gs[ix[b + 1]].t - gs[ix[b]].t <= 1.2) b++
            val saltos = (a until b).map { gs[ix[it + 1]].t - gs[ix[it]].t }.sorted()
            val g = max(0.1, saltos.getOrElse(saltos.size / 4) { 1.0 })
            var paso = if (g < 0.45) g else g / 2                       // rasgueos lentos caen en los tiempos: todos abajo
            if (bpm != null) { paso = 30 / bpm.coerceIn(30.0, 300.0); while (g < 0.7 * paso) paso /= 2 }
            var pos = 0
            for (k in a..b) { if (k > a) pos += max(1, ((gs[ix[k]].t - gs[ix[k - 1]].t) / paso).roundToInt()); out[ix[k]] = gs[ix[k]].copy(mano = if (pos % 2 == 0) 'a' else 's') }
            a = b + 1
        }
        out
    }

    /** Toca los acordes de la canción con el ritmo [pasos]. El punteo queda igual y los cambios de acorde caen donde estaban. */
    fun aplicar(golpes: List<Tablatura.GolpeVista>, patron: String, bpm: Double? = null): List<Tablatura.GolpeVista> = porVoz(auto(golpes, bpm)) { gs ->
        val pasos = cuerpo(patron); val es = acordes(gs); val out = ArrayList<Tablatura.GolpeVista>(); var a = 0
        while (a < gs.size) {
            var b = a; if (es[a]) while (b + 1 < gs.size && es[b + 1] && gs[b + 1].t - gs[b].t <= 3.5) b++
            if (b == a) { out.add(gs[a]); a++; continue }
            val saltos = (a until b).map { gs[it + 1].t - gs[it].t }.sorted()
            var tiempo = bpm?.let { 60 / it.coerceIn(30.0, 300.0) } ?: saltos[saltos.size / 2].coerceAtLeast(0.05)
            while (tiempo < 0.45) tiempo *= 2; while (tiempo > 0.95) tiempo /= 2
            val paso = tiempo / if (rapido(patron)) 4 else 2; var s = 0
            // medio tiempo por medio tiempo, apoyado en los golpes de la grabación para no correrse
            fun pon(g: Tablatura.GolpeVista, t: Double) { val m = pasos[s++ % pasos.length]; if (m != '-') out.add(golpe(g, t, m, pasos)) }
            var k = a
            while (k < b) {
                var j = k + 1; while (j < b && gs[j].t - gs[k].t < paso * 0.6) j++          // golpes más rápidos que el ritmo: se juntan
                val d = gs[j].t - gs[k].t; val n = max(1, (d / paso).roundToInt())
                for (m in 0 until n) pon(gs[k], gs[k].t + d * m / n)
                k = j
            }
            val tope = gs.getOrNull(b + 1)?.t?.minus(paso * 0.6) ?: 1e18; var m = 0
            do { val t = gs[b].t + m++ * paso; if (m > 1 && t > tope) break; pon(gs[b], t) } while (s % pasos.length != 0)   // completa el compás
            a = b + 1
        }
        caminar(out)
    }

    private fun golpe(g: Tablatura.GolpeVista, t: Double, m: Char, pasos: String, por: Float = 1f) = m.lowercaseChar().let { x -> g.copy(t = t, mano = if (x == 'c') 'b' else x, cuerdas = cuerdas(g.cuerdas, if (x == 'a' && conPulgar(pasos)) 's' else x), fuerza = fuerza(m, pasos) * por) }
    /** Al subir, la mano solo roza las cuerdas delgadas; «b» toca solo la más gruesa del acorde. */
    private fun cuerdas(c: Map<Int, Int>, m: Char) = if (m == 's' && c.size > 4) c.toSortedMap(reverseOrder()).entries.take(4).associate { it.key to it.value } else if (m == 'b' || m == 'c') bajo(c, m == 'c') else c
    fun conPulgar(p: String) = p.any { it in "bBcC" }
    /** El bajo del acorde (la nota que le da el nombre) o, si es [otro], el segundo bajo; siempre en la 6ª, la 5ª o la 4ª, y si se puede sin mover los dedos. */
    fun bajo(c: Map<Int, Int>, otro: Boolean): Map<Int, Int> {
        val k = c.keys.sorted(); fun n(x: Int) = Tablatura.alAire(x) + c.getValue(x)
        var r = k[0]; var tr = c.getValue(r)
        if (r == 2 && k.size >= 4) {                       // acorde en las cuerdas delgadas: si le falta la nota que le da el nombre, está en la 5ª o en la 6ª, ahí mismo
            val pc = k.map { n(it) % 12 }.toSet(); val raiz = pc.firstOrNull { (it + 7) % 12 in pc && ((it + 4) % 12 in pc || (it + 3) % 12 in pc) }
            if (raiz != null && raiz != n(r) % 12) { val lo = c.values.filter { it > 0 }.minOrNull() ?: 0; val hi = c.values.max()
                for (q in 1 downTo 0) { val t = ((raiz - Tablatura.alAire(q)) % 12 + 12) % 12; if (t == 0 || t in lo - 1..hi + 1) { r = q; tr = t; break } } }
        }
        if (!otro) return mapOf(r to tr)
        val m = Tablatura.alAire(r) + tr; val gruesas = k.filter { it <= 2 && it != r }
        (gruesas.firstOrNull { (n(it) - m) % 12 == 7 || (m - n(it)) % 12 == 5 } ?: gruesas.firstOrNull())?.let { return mapOf(it to c.getValue(it)) }
        if (r > 0) { val t = m - 5 - Tablatura.alAire(r - 1); if (t in 0..12 && abs(t - tr) <= 2) return mapOf(r - 1 to t) }
        return mapOf(r to tr)
    }
    fun decirBajo(b: Map<Int, Int>) = b.entries.first().let { (c, t) -> "${6 - c}ª " + if (t == 0) "al aire" else "traste $t" }
    /** Cualquier ritmo, con bajos de pulgar al empezar el compás y en la mitad. */
    fun ponerPulgar(p: String): String { val q = StringBuilder(cuerpo(p)); if (conPulgar(p)) return p; q.setCharAt(0, 'B'); if (q.length % 4 == 0) q.setCharAt(q.length / 2, 'C'); return (if (rapido(p)) "2" else "") + q }
    /** El bajo camina: justo antes de cambiar de acorde, el pulgar toca la nota vecina que lleva al bajo nuevo. */
    fun caminar(gs: List<Tablatura.GolpeVista>): List<Tablatura.GolpeVista> {
        if (gs.none { it.mano == 'b' }) return gs; val o = gs.toMutableList(); val hay = gs.flatMap { g -> g.cuerdas.map { (c, t) -> (Tablatura.alAire(c) + t) % 12 } }.toSet(); var ant = -1
        for ((i, g) in gs.withIndex()) { if (g.mano != 'b') continue; val (c, tr) = g.cuerdas.entries.first(); val n = Tablatura.alAire(c) + tr
            val p = gs.getOrNull(i - 1); if (ant >= 0 && n != ant && p != null && (p.mano == 'a' || p.mano == 's') && g.t - p.t < .6 && gs.getOrNull(i - 2)?.mano != 'b' && p.cuerdas.keys.none { it == c && p.cuerdas[it] == tr }) {
                val d = if (n > ant) -1 else 1; val x = listOf(n + d, n + 2 * d).firstOrNull { it % 12 in hay && it != ant } ?: (n + 2 * d)
                (0..2).firstOrNull { x - Tablatura.alAire(it) in 0..4 }?.let { q -> o[i - 1] = p.copy(cuerdas = mapOf(q to x - Tablatura.alAire(q)), mano = 'b', fuerza = p.fuerza) } }
            ant = n }
        return o
    }

    private fun porVoz(g: List<Tablatura.GolpeVista>, f: (List<Tablatura.GolpeVista>) -> List<Tablatura.GolpeVista>) =
        g.groupBy { it.voz }.values.let { v -> if (v.size == 1) f(v.first()) else v.flatMap(f).sortedBy { it.t } }

    /** Para practicar: [vueltas] veces el ritmo con un solo acorde. */
    fun practica(c: Map<Int, Int>, patron: String, vueltas: Int, paso: Double = pasoDe(patron)): List<Tablatura.GolpeVista> { val p = cuerpo(patron); val g = Tablatura.GolpeVista(0.0, 0, c)
        return (0 until vueltas * p.length).filter { p[it % p.length] != '-' }.map { golpe(g, it * paso, p[it % p.length], p) } }
    fun pasoDe(p: String) = if (rapido(p)) .15 else .3

    // ---------------- el rasgueo de la misma canción ----------------

    /** El ritmo que más se repite en la grabación. [paso]: segundos por casilla; [claro]: qué tan parejo se repite (0–1). */
    class Propio(val pasos: String, val paso: Double, val claro: Double)
    fun deLaCancion(golpes: List<Tablatura.GolpeVista>): Propio? {
        val gs = golpes.filter { it.voz == 0 }; val es = acordes(gs); val ix = gs.indices.filter { es[it] }; if (ix.size < 16) return null
        val saltos = ix.zipWithNext { a, b -> gs[b].t - gs[a].t }.filter { it in .08..1.2 }.sorted(); if (saltos.size < 12) return null
        // la casilla: el paso en que casi todos los espacios caen en un número entero
        val base = saltos[saltos.size / 8]; var paso = 0.0; var mejor = 1e9
        for (d in 1..3) { var x = base / d * .94; while (x <= base / d * 1.06) { if (x in 0.1..0.45) { val e = saltos.sumOf { s -> val q = s / x; abs(q - max(1, q.roundToInt())) } / saltos.size + (d - 1) * .06; if (e < mejor) { mejor = e; paso = x } }; x += .002 } }
        if (paso == 0.0) return null
        // cada tramo seguido de rasgueos: en qué casilla cae cada golpe, y dónde cambia el acorde
        class T(val p: IntArray, val cambio: IntArray)
        val ts = ArrayList<T>(); var a = 0
        while (a < ix.size) { var b = a; while (b + 1 < ix.size && gs[ix[b + 1]].t - gs[ix[b]].t <= 1.2) b++
            if (b - a >= 5) { val p = IntArray(b - a + 1); for (k in 1 until p.size) p[k] = p[k - 1] + max(1, ((gs[ix[a + k]].t - gs[ix[a + k - 1]].t) / paso).roundToInt())
                ts.add(T(p, (1 until p.size).filter { k -> val u = gs[ix[a + k]].cuerdas; val v = gs[ix[a + k - 1]].cuerdas; (u.keys intersect v.keys).any { u[it] != v[it] } }.map { p[it] }.toIntArray())) }
            a = b + 1 }
        if (ts.isEmpty()) return null; ts.sortByDescending { it.p.size }
        var r: Propio? = null; var pts = -1.0
        for (n in intArrayOf(6, 8, 12, 16)) {
            val si = DoubleArray(n); val hay = DoubleArray(n); val cam = DoubleArray(n)
            for (t in ts) { val f = if (hay.sum() == 0.0) 0 else (0 until n).maxByOrNull { f -> t.p.sumOf { val i = (it + f) % n; if (hay[i] > 0) si[i] / hay[i] else 0.0 } }!!
                for (i in 0..t.p.last()) hay[(i + f) % n] += 1.0; for (i in t.p) si[(i + f) % n] += 1.0; for (i in t.cambio) cam[(i + f) % n] += 1.0 }
            if (hay.any { it < 3 }) continue
            val fr = DoubleArray(n) { si[it] / hay[it] }; val claro = fr.sumOf { max(it, 1 - it) } / n; val pp = claro - when (n) { 8 -> 0.0; 6 -> .02; 12 -> .035; else -> .04 }      // ante la duda, compás de 4
            if (pp > pts && fr.any { it >= .5 }) { pts = pp
                val ini = (0 until n).maxByOrNull { cam[it] + fr[it] }!!                    // el compás empieza donde suele cambiar el acorde
                r = Propio((if (paso < .22) "2" else "") + String(CharArray(n) { i -> if (fr[(i + ini) % n] < .5) '-' else if (i % 2 == 0) 'a' else 's' }), paso, claro) }
        }
        return r?.takeIf { it.claro >= .75 && cuerpo(it.pasos).count { c -> c != '-' } >= 2 }
    }
    /** El ritmo de la lista que más se le parece. */
    fun parecido(p: Propio): Patron? { val x = cuerpo(p.pasos); return LISTA.filter { rapido(it.pasos) == rapido(p.pasos) && cuerpo(it.pasos).length.let { n -> x.length % n == 0 || n % x.length == 0 } }
        .map { l -> val y = cuerpo(l.pasos); val n = max(x.length, y.length); l to (0 until n).count { i -> (x[i % x.length] != '-') == (y[i % y.length] != '-') }.toDouble() / n }.maxByOrNull { it.second }?.takeIf { it.second >= .85 }?.first }

    /**
     * Un guitarrista no se queda callado: donde la guitarra para, rasguea el acorde que suena en ese momento ([tramos]) con el ritmo [patron],
     * más suave que lo demás. No toca nada de lo que ya estaba.
     */
    fun rellenar(golpes: List<Tablatura.GolpeVista>, tramos: List<Acompanar.Tramo>, patron: String, tiempo: Double): List<Tablatura.GolpeVista> {
        if (golpes.isEmpty() || tramos.isEmpty()) return golpes
        val p = cuerpo(patron); var tp = tiempo; while (tp < .45) tp *= 2; while (tp > .95) tp /= 2; val paso = tp / if (rapido(patron)) 4 else 2
        val nuevos = ArrayList<Tablatura.GolpeVista>(); val ts = golpes.map { it.t }.sorted()
        fun llena(de: Double, a: Double) {
            var k = 0; var t = de; var i = 0; var ant = -1
            while (t < a) {
                while (i + 1 < tramos.size && tramos[i + 1].t <= t + paso / 2) i++
                val r = tramos[i]; if (r.t > t + paso / 2 || r.fin < t) { t += paso; k++; continue }
                if (i != ant) { if (ant >= 0 || r.t > de - paso) { if (abs(r.t - t) < paso) t = max(r.t, t - paso / 2); k = 0 }; ant = i }
                if (t >= a) break
                val m = p[k++ % p.length]; if (m != '-') nuevos.add(golpe(Tablatura.GolpeVista(t, 0, Acompanar.forma(r.ac).cuerdas), t, m, p, .75f)); t += paso
            }
        }
        val largo = max(1.5, tp * 2.5)
        if (ts[0] - tramos[0].t > largo) llena(tramos[0].t, ts[0] - paso)
        for ((x, y) in ts.zipWithNext()) if (y - x > largo) llena(x + tp, y - paso * .8)
        if (tramos.last().fin - ts.last() > largo) llena(ts.last() + tp, tramos.last().fin - paso)
        return if (nuevos.isEmpty()) golpes else (golpes + caminar(nuevos)).sortedBy { it.t }
    }

    fun signo(m: Char?) = when (m?.lowercaseChar()) { 'a' -> "↓"; 's' -> "↑"; 'x' -> "✕"; 'b', 'c' -> "●"; 'r' -> "⇊"; else -> "·" }
    fun decir(m: Char) = when (m.lowercaseChar()) { 'a' -> if (m == 'A') "↓ La mano baja, más fuerte" else "↓ La mano baja"; 's' -> if (m == 'S') "↑ La mano sube, más fuerte" else "↑ La mano sube"; 'b' -> "● El pulgar toca el bajo"; 'c' -> "● El pulgar, en la otra cuerda gruesa"; 'r' -> "⇊ Rasgueado: abre los dedos uno tras otro"; else -> "✕ Mute: apoya la mano, golpe seco" }

    // El ritmo elegido se guarda dentro del archivo de la tablatura (así tiene respaldo en Descargas)
    fun leer(txt: String): String? = Regex("(?m)^Rasgueo: (2?[asxbcrASXBCR-]+)$").find(txt.replace("\r", ""))?.groupValues?.get(1)?.takeIf { valido(it) }
    /** ¿Llenar los silencios? null = no lo ha decidido. */
    fun silencios(txt: String): Boolean? = Regex("(?m)^Silencios: (si|no)$").find(txt.replace("\r", ""))?.groupValues?.get(1)?.let { it == "si" }
    fun ponerSilencios(txt: String, si: Boolean): String { val l = txt.replace(Regex("(?m)^Silencios: .*\\n"), ""); val i = l.indexOf('\n') + 1; return l.substring(0, i) + "Silencios: ${if (si) "si" else "no"}\n" + l.substring(i) }
    fun poner(txt: String, p: String?): String { val l = txt.replace(Regex("(?m)^Rasgueo: .*\\n"), ""); if (p == null) return l; val i = l.indexOf('\n') + 1; return l.substring(0, i) + "Rasgueo: $p\n" + l.substring(i) }
}
