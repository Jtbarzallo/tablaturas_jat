package ec.jat.tablaturas

/**
 * 🎓 Parte una tablatura en pedazos cortos para aprenderla, y dice con qué dedo va cada nota. Sin nada de Android: se prueba en la PC.
 * Un pedazo que se repite más adelante se reconoce: lo que ya se aprendió no se vuelve a estudiar.
 * JanOceans · JAT – Jorge Andrés Toledo · Cuenca, Ecuador · Dic 2026
 */
object Leccion {
    /** [igualA]: número del pedazo ya visto que es igual, o -1. */
    class Pedazo(val golpes: List<Tablatura.GolpeVista>, val igualA: Int)
    val DEDOS = arrayOf("", "índice", "medio", "anular", "meñique")
    private const val LARGO = 4

    private fun igual(a: Tablatura.GolpeVista, b: Tablatura.GolpeVista): Boolean {
        if (a.cuerdas == b.cuerdas) return true
        val n = a.cuerdas.size + b.cuerdas.size
        return n >= 6 && a.cuerdas.count { b.cuerdas[it.key] == it.value } * 2.0 / n >= .74       // un acorde con una nota de diferencia es el mismo
    }

    fun pedazos(gs: List<Tablatura.GolpeVista>): List<Pedazo> {
        val out = ArrayList<Pedazo>(); var i = 0
        fun visto(k: Int): Int = out.indices.firstOrNull { p -> val q = out[p]; q.igualA < 0 && q.golpes.size >= 3 && k + q.golpes.size <= gs.size && q.golpes.indices.all { igual(q.golpes[it], gs[k + it]) } } ?: -1
        while (i < gs.size) {
            val v = visto(i)
            if (v >= 0) { val n = out[v].golpes.size; out.add(Pedazo(gs.subList(i, i + n), v)); i += n; continue }
            var n = minOf(LARGO, gs.size - i)
            for (k in 2 until n) if (gs[i + k].t - gs[i + k - 1].t > 1.2 || visto(i + k) >= 0) { n = k; break }      // corta en los silencios y antes de algo conocido
            if (gs.size - i - n == 1) n++
            out.add(Pedazo(gs.subList(i, i + n), -1)); i += n
        }
        return out
    }

    /** Dedos de la mano que pisa (1 índice … 4 meñique) para cada golpe: cuerda → dedo. La mano cubre cuatro trastes y se queda quieta mientras pueda. */
    fun dedos(gs: List<Tablatura.GolpeVista>): List<Map<Int, Int>> {
        val base = IntArray(gs.size); var i = 0
        while (i < gs.size) {
            var lo = 99; var hi = 0; var k = i
            while (k < gs.size) { val p = gs[k].cuerdas.values.filter { it > 0 }; val l = minOf(lo, p.minOrNull() ?: 99); val h = maxOf(hi, p.maxOrNull() ?: 0); if (k > i && h > 0 && h - l > 3) break; lo = l; hi = h; k++ }
            for (q in i until k) base[q] = if (lo == 99) 1 else lo
            i = k
        }
        return gs.mapIndexed { q, g -> mano(g.cuerdas, base[q]) }
    }

    private fun mano(c: Map<Int, Int>, base: Int): Map<Int, Int> {
        val p = c.filter { it.value > 0 }.toList().sortedWith(compareBy({ it.second }, { it.first }))
        if (p.isEmpty()) return emptyMap()
        if (p.size == 1) return mapOf(p[0].first to (p[0].second - base + 1).coerceIn(1, 4))
        val min = p[0].second; val r = HashMap<Int, Int>(); var d = 0
        val cejilla = p.size > 4
        for ((cu, tr) in p) { d = if (cejilla && tr == min) 1 else maxOf(d + 1, minOf(4, tr - min + 1)); r[cu] = d }
        if (r.values.any { it > 4 }) p.forEachIndexed { i, x -> r[x.first] = if (cejilla && x.second == min) 1 else minOf(4, (if (cejilla) p.take(i).count { it.second > min } + 2 else i + 1)) }
        return r
    }

    /** Lo que hay que hacer, dicho con palabras: una línea por cuerda, de la más delgada a la más gruesa. */
    fun decir(g: Tablatura.GolpeVista, dedos: Map<Int, Int>): List<String> = g.cuerdas.toList().sortedByDescending { it.first }.map { (c, tr) ->
        "Cuerda ${6 - c}: " + if (tr == 0) "al aire, sin pisar" else "traste $tr, dedo ${dedos[c]} (${DEDOS[dedos[c] ?: 1]})" }

    /** Los pedazos ya aprendidos se guardan dentro del mismo archivo de la tablatura (así tienen respaldo). */
    fun leerAvance(txt: String): Set<Int> = Regex("(?m)^Pedazos aprendidos: (.*)$").find(txt)?.groupValues?.get(1)?.split(',')?.mapNotNull { it.trim().toIntOrNull()?.minus(1) }?.toSet() ?: emptySet()
    fun ponerAvance(txt: String, s: Set<Int>): String {
        val limpio = txt.replace(Regex("(?m)^Pedazos aprendidos: .*\\n"), "")
        if (s.isEmpty()) return limpio
        val i = limpio.indexOf('\n') + 1
        return limpio.substring(0, i) + "Pedazos aprendidos: " + s.sorted().joinToString(", ") { "${it + 1}" } + "\n" + limpio.substring(i)
    }
}
