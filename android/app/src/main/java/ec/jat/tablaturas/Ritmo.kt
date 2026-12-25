package ec.jat.tablaturas

import kotlin.math.max
import kotlin.math.roundToInt

/**
 * El ritmo de la mano derecha: cuándo baja (a), cuándo sube (s), cuándo es mute (x) y cuándo pasa sin tocar (-). Sin nada de Android.
 * La mano es un péndulo: baja en los tiempos (1, 2, 3, 4) y sube en los «y». Cada letra de un ritmo es medio tiempo.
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
    )
    fun valido(p: String?) = p != null && p.length in 4..16 && p.all { it in "asx-" } && p.any { it != '-' }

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
    fun aplicar(golpes: List<Tablatura.GolpeVista>, pasos: String, bpm: Double? = null): List<Tablatura.GolpeVista> = porVoz(auto(golpes, bpm)) { gs ->
        val es = acordes(gs); val out = ArrayList<Tablatura.GolpeVista>(); var a = 0
        while (a < gs.size) {
            var b = a; if (es[a]) while (b + 1 < gs.size && es[b + 1] && gs[b + 1].t - gs[b].t <= 3.5) b++
            if (b == a) { out.add(gs[a]); a++; continue }
            val saltos = (a until b).map { gs[it + 1].t - gs[it].t }.sorted()
            var tiempo = bpm?.let { 60 / it.coerceIn(30.0, 300.0) } ?: saltos[saltos.size / 2].coerceAtLeast(0.05)
            while (tiempo < 0.45) tiempo *= 2; while (tiempo > 0.95) tiempo /= 2
            val paso = tiempo / 2; var s = 0
            // medio tiempo por medio tiempo, apoyado en los golpes de la grabación para no correrse
            fun pon(g: Tablatura.GolpeVista, t: Double) { val m = pasos[s++ % pasos.length]; if (m != '-') out.add(g.copy(t = t, mano = m, cuerdas = cuerdas(g.cuerdas, m))) }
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
        out
    }

    /** Al subir, la mano solo roza las cuerdas delgadas. */
    private fun cuerdas(c: Map<Int, Int>, m: Char) = if (m == 's' && c.size > 4) c.toSortedMap(reverseOrder()).entries.take(4).associate { it.key to it.value } else c

    private fun porVoz(g: List<Tablatura.GolpeVista>, f: (List<Tablatura.GolpeVista>) -> List<Tablatura.GolpeVista>) =
        g.groupBy { it.voz }.values.let { v -> if (v.size == 1) f(v.first()) else v.flatMap(f).sortedBy { it.t } }

    /** Para practicar: [vueltas] veces el ritmo con un solo acorde. */
    fun practica(c: Map<Int, Int>, pasos: String, vueltas: Int, paso: Double = 0.3) = (0 until vueltas * pasos.length).filter { pasos[it % pasos.length] != '-' }
        .map { val m = pasos[it % pasos.length]; Tablatura.GolpeVista(it * paso, 0, cuerdas(c, m), mano = m) }

    fun signo(m: Char?) = when (m) { 'a' -> "↓"; 's' -> "↑"; 'x' -> "✕"; else -> "·" }
    fun decir(m: Char) = when (m) { 'a' -> "↓ La mano baja"; 's' -> "↑ La mano sube"; else -> "✕ Mute: apoya la mano, golpe seco" }

    // El ritmo elegido se guarda dentro del archivo de la tablatura (así tiene respaldo en Descargas)
    fun leer(txt: String): String? = Regex("(?m)^Rasgueo: ([asx-]+)$").find(txt.replace("\r", ""))?.groupValues?.get(1)?.takeIf { valido(it) }
    fun poner(txt: String, p: String?): String { val l = txt.replace(Regex("(?m)^Rasgueo: .*\\n"), ""); if (p == null) return l; val i = l.indexOf('\n') + 1; return l.substring(0, i) + "Rasgueo: $p\n" + l.substring(i) }
}
