package ec.jat.tablaturas

/**
 * La mesa de pistas, sin nada de Android (se prueba en la computadora):
 *  - qué tan bien cabe cada pista en la guitarra, cuáles están repetidas y cuál lleva la melodía,
 *  - junta las pistas elegidas para que [Arreglo] haga una sola que se pueda tocar.
 * JanOceans · JAT – Jorge Andrés Toledo · Cuenca, Ecuador · Dic 2026
 */
object Mesa {
    private const val PEGAR = 0.05     // notas de distintas pistas así de cerca son el mismo golpe
    private const val HUECO = 1.5      // si la melodía calla más que esto, otra pista la reemplaza

    /** De cada 100 notas, cuántas caben en la guitarra tal cual (sin cambiar de octava ni quitar). */
    fun cabe(p: Importar.Pista): Int {
        if (p.notas.isEmpty()) return 100          // ya venía con cuerdas y trastes
        val fuera = p.notas.count { it.midi !in 40..64 + Tablatura.TRASTE_MAX }
        val puestas = minOf(p.golpes.sumOf { it.cuerdas.size }, p.notas.size)
        return ((puestas - fuera).coerceAtLeast(0) * 100) / p.notas.size
    }

    /** Para cada pista: el número de otra anterior que toca lo mismo, o -1. */
    fun repetidas(ps: List<Importar.Pista>): IntArray = IntArray(ps.size) { i ->
        (0 until i).firstOrNull { Importar.parecidas(ps[it].golpes, ps[i].golpes) } ?: -1
    }

    /** La pista que seguramente lleva la melodía: la voz; si no hay, un solo; si no, la más aguda. */
    fun melodia(ps: List<Importar.Pista>, entre: List<Int> = ps.indices.toList()): Int {
        fun con(r: String) = entre.firstOrNull { Regex(r).containsMatchIn(ps[it].nombre.lowercase()) }
        return con("\\bvo[zc]|vocal|voice|melod|cant[oa]|lead") ?: con("solo")
            ?: entre.maxByOrNull { i -> notasDe(ps[i]).let { n -> if (n.isEmpty()) 0.0 else n.sumOf { it.midi }.toDouble() / n.size } } ?: -1
    }

    /** Notas de una pista; si venía con trastes, se sacan de ellos (cada nota dura hasta la siguiente de su cuerda). */
    fun notasDe(p: Importar.Pista): List<Arreglo.Nota> {
        if (p.notas.isNotEmpty()) return p.notas
        val sig = DoubleArray(6) { Double.MAX_VALUE }
        val out = ArrayList<Arreglo.Nota>()
        for (g in p.golpes.asReversed()) for ((c, tr) in g.cuerdas) {
            out.add(Arreglo.Nota(g.t, minOf(sig[c] - g.t, 1.5), Tablatura.AFINACION[c] + tr, -1)); sig[c] = g.t
        }
        return out.asReversed()
    }

    /**
     * Junta las pistas para tocarlas con una guitarra: [melodia] manda (mano 0) y las demás acompañan (mano 1).
     * Donde la melodía calla, la reemplaza un «solo» o la pista más aguda que toque seguido en ese rato.
     */
    fun juntar(ps: List<Importar.Pista>, melodia: Int): List<Arreglo.Nota> {
        val ns = ps.map { p -> notasDe(p).sortedBy { it.t } }
        val mel = ns.getOrNull(melodia) ?: return emptyList()
        val otras = ns.indices.filter { it != melodia && ns[it].isNotEmpty() }.sortedByDescending { i -> ns[i].sumOf { it.midi }.toDouble() / ns[i].size }
        // huecos de la melodía
        val huecos = ArrayList<Pair<Double, Double>>(); var fin = -1e9
        for (n in mel) { if (n.t - fin > HUECO) huecos.add(fin to n.t - PEGAR); fin = maxOf(fin, n.t + n.dur) }
        huecos.add(fin to maxOf(fin, ns.maxOf { it.lastOrNull()?.t ?: 0.0 } + 1))
        val solos = otras.sortedByDescending { ps[it].nombre.lowercase().contains("solo") }
        val todas = ArrayList<Arreglo.Nota>()
        todas += manda(mel)
        val reemplazo = Array(ns.size) { ArrayList<Pair<Double, Double>>() }
        for (h in huecos) {
            // que toque de verdad en ese rato (en la mitad de los pedazos de 2 s, por lo menos), no solo un adorno
            val ini = maxOf(h.first, 0.0); val trozos = ((h.second - ini) / 2).toInt() + 1
            val toca = solos.associateWith { i -> ns[i].filter { it.t >= h.first && it.t < h.second }.map { ((it.t - ini) / 2).toInt() }.distinct().size }
            (solos.firstOrNull { toca[it]!! * 2 >= trozos } ?: solos.filter { toca[it]!! > 0 }.maxByOrNull { toca[it]!! })?.let { reemplazo[it].add(h) }
        }
        for (i in otras) {
            var k = 0
            val (si, no) = ns[i].partition { n ->
                while (k < reemplazo[i].size && reemplazo[i][k].second <= n.t) k++
                k < reemplazo[i].size && n.t >= reemplazo[i][k].first
            }
            todas += manda(si); todas += no.map { it.copy(mano = 1) }
        }
        // un solo golpe para lo que suena casi junto (manda el tiempo de la melodía)
        todas.sortBy { it.t }
        val out = ArrayList<Arreglo.Nota>(todas.size); var a = 0
        while (a < todas.size) {
            var b = a; while (b < todas.size && todas[b].t - todas[a].t <= PEGAR) b++
            val g = todas.subList(a, b).sortedBy { it.mano }
            for (n in g.distinctBy { it.midi }) out.add(n.copy(t = g[0].t))
            a = b
        }
        return out
    }

    /** Las 3 notas de arriba de cada golpe van con la melodía (así se conservan los acordes); el resto acompaña. Si ya se sabe la mano, se respeta. */
    private fun manda(ns: List<Arreglo.Nota>): List<Arreglo.Nota> {
        val out = ArrayList<Arreglo.Nota>(ns.size); var a = 0
        while (a < ns.size) {
            var b = a; while (b < ns.size && ns[b].t - ns[a].t <= 0.03) b++
            val g = ns.subList(a, b)
            if (g.any { it.mano == 0 }) out += g else g.sortedByDescending { it.midi }.mapIndexedTo(out) { k, n -> n.copy(mano = if (k < 3) 0 else 1) }
            a = b
        }
        return out
    }
}

/**
 * Mezcla las pistas pedacito a pedacito mientras suenan: silenciar una se oye al instante
 * y no hace falta armar toda la canción en memoria.
 */
class Mezclador(pistas: List<List<Tablatura.GolpeVista>>, desde: Double, private val sr: Int, muestra: (Int) -> ShortArray?) {
    private class N(val ini: Int, val voz: Int, val datos: ShortArray, val largo: Int)
    private val ns = ArrayList<N>()
    private val vol = FloatArray(pistas.size) { -1f }
    private val activas = ArrayList<N>()
    private var sig = 0
    private var pos = 0
    private var gan = 1f
    private val apagar = sr * 15 / 1000
    private var mezcla = FloatArray(0)

    init {
        for ((v, gs) in pistas.withIndex()) {
            val prox = IntArray(6) { Int.MAX_VALUE }
            for (g in gs.asReversed()) {
                if (g.t < desde - 0.001) break
                val ini = ((g.t - desde) * sr).toInt().coerceAtLeast(0)
                for ((c, tr) in g.cuerdas) {
                    val m = muestra(Tablatura.AFINACION[c] + tr) ?: continue
                    ns.add(N(ini, v, m, minOf(m.size, prox[c] - ini))); prox[c] = ini
                }
            }
        }
        ns.sortBy { it.ini }
    }

    /** Llena [out] con lo que sigue; [suena] dice qué pistas se oyen. Devuelve false cuando ya no queda nada. */
    fun llenar(out: ShortArray, suena: (Int) -> Boolean): Boolean {
        val n = out.size
        if (mezcla.size != n) mezcla = FloatArray(n) else mezcla.fill(0f)
        while (sig < ns.size && ns[sig].ini < pos + n) activas.add(ns[sig++])
        if (activas.isEmpty() && sig >= ns.size) return false
        val antes = vol.copyOf()
        for (v in vol.indices) vol[v] = if (suena(v)) 0.45f else 0f
        for (x in activas) {
            val v1 = vol[x.voz]; val v0 = if (antes[x.voz] < 0) v1 else antes[x.voz]
            if (v0 == 0f && v1 == 0f) continue
            val a = maxOf(0, x.ini - pos); val b = minOf(n, x.ini + x.largo - pos)
            val corta = x.largo < x.datos.size
            for (i in a until b) {
                val k = pos + i - x.ini
                var s = x.datos[k] / 32768f * (v0 + (v1 - v0) * i / n)
                if (corta && k > x.largo - apagar) s *= (x.largo - k).toFloat() / apagar
                mezcla[i] += s
            }
        }
        pos += n
        activas.removeAll { it.ini + it.largo <= pos }
        // muchas pistas a la vez: baja el volumen solo, para que no se distorsione
        var pico = 0f
        for (s in mezcla) pico = maxOf(pico, Math.abs(s))
        val meta = if (pico > 0.95f) 0.95f / pico else 1f
        val g0 = minOf(gan, meta); val g1 = if (meta < gan) meta else gan + (meta - gan) * 0.03f
        for (i in 0 until n) out[i] = ((mezcla[i] * (g0 + (g1 - g0) * i / n)).coerceIn(-1f, 1f) * 32767).toInt().toShort()
        gan = g1
        return true
    }
}
