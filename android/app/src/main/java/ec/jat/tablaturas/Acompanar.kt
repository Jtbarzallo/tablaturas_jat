package ec.jat.tablaturas

/**
 * 🎵 Para acompañar una canción solo con acordes: busca qué acorde va en cada momento, elige la forma más fácil de pisarlo
 * y dice si un capo la vuelve más fácil. Sin nada de Android: se prueba en la PC.
 * Un acorde es un número: 0–11 mayor desde Do, 12–23 menor desde Do menor.
 * JanOceans · JAT – Jorge Andrés Toledo · Cuenca, Ecuador · Dic 2026
 */
object Acompanar {
    class Tramo(val t: Double, val fin: Double, val ac: Int)
    /** Cómo se pisa: cuerda (0 = 6ª … 5 = 1ª) → traste, y qué dedo. [dificil]: 1 fácil … 3 difícil. */
    class Forma(val cuerdas: Map<Int, Int>, val dedos: Map<Int, Int>, val dificil: Double)

    private val LETRA = arrayOf("C", "C#", "D", "Eb", "E", "F", "F#", "G", "Ab", "A", "Bb", "B")
    private val NOTA = arrayOf("Do", "Do sostenido", "Re", "Mi bemol", "Mi", "Fa", "Fa sostenido", "Sol", "La bemol", "La", "Si bemol", "Si")
    fun letra(a: Int) = LETRA[a % 12] + if (a >= 12) "m" else ""
    fun nombre(a: Int) = NOTA[a % 12] + if (a >= 12) " menor" else " mayor"

    /** El acorde de cada golpe. Cada nota que es del acorde suma y cada una ajena resta; cambiar de acorde cuesta, así no cambia por una nota suelta. */
    fun tramos(gs: List<Tablatura.GolpeVista>, alAire: (Int) -> Int) = deGolpes(gs.map { Golpe(it.t, it.cuerdas.map { (c, t) -> alAire(c) + t }.sorted()) })
    /** Lo que empieza a sonar a la vez: [ms] de grave a agudo; [bajo]: la nota del bajo, si se oye aparte. */
    class Golpe(val t: Double, val ms: List<Int>, val bajo: Int = if (ms[0] < 55) ms[0] else -1)
    fun deGolpes(gs: List<Golpe>): List<Tramo> {
        if (gs.size < 8) return emptyList()
        val total = DoubleArray(12); for (g in gs) for (x in g.ms) total[x % 12] += 1.0
        val propio = propios(total)
        val v = gs.map { g -> DoubleArray(24) { a -> g.ms.distinctBy { it % 12 }.sumOf { x -> if (del(a, x)) (if ((x - a) % 12 == 0) 1.1 else 1.0) else -AJENA } + (if (g.bajo >= 0 && g.bajo % 12 == a % 12) BAJO else 0.0) + if (propio[a]) CASA else 0.0 } }
        val n = gs.size; val p = Array(n) { IntArray(24) }; var pts = v[0].clone()
        for (i in 1 until n) { val m = pts.indices.maxByOrNull { pts[it] }!!; val junto = if (gs[i].t - gs[i - 1].t < .12) 3.0 else 0.0
            pts = DoubleArray(24) { a -> val c = pts[m] - CAMBIO - junto; if (pts[a] >= c) { p[i][a] = a; pts[a] + v[i][a] } else { p[i][a] = m; c + v[i][a] } } }
        val ac = IntArray(n); ac[n - 1] = pts.indices.maxByOrNull { pts[it] }!!; for (i in n - 1 downTo 1) ac[i - 1] = p[i][ac[i]]
        val out = ArrayList<Tramo>(); for (i in 0 until n) if (i == 0 || ac[i] != ac[i - 1]) out.add(Tramo(gs[i].t, 0.0, ac[i]))
        return out.mapIndexed { q, x -> Tramo(x.t, out.getOrNull(q + 1)?.t ?: (gs.last().t + 1.2), x.ac) }
    }
    /** Los seis acordes de la tonalidad: tienen ventaja cuando hay duda. */
    fun propios(total: DoubleArray): BooleanArray { val ton = (0..11).maxByOrNull { k -> intArrayOf(0, 2, 4, 5, 7, 9, 11).sumOf { total[(k + it) % 12] } }!!
        return BooleanArray(24).also { for (q in intArrayOf(0, 5, 7)) it[(ton + q) % 12] = true; for (q in intArrayOf(2, 4, 9)) it[12 + (ton + q) % 12] = true } }
    private const val CAMBIO = 2.6; private const val BAJO = .8; private const val AJENA = 1.0; private const val CASA = .3
    private fun del(a: Int, m: Int) = (m - a % 12 + 120) % 12 in if (a >= 12) MENOR else MAYOR
    private val MAYOR = intArrayOf(0, 4, 7); private val MENOR = intArrayOf(0, 3, 7)
    private fun cabe(g: Tablatura.GolpeVista, a: Int, alAire: (Int) -> Int) = g.cuerdas.count { (c, t) -> del(a, alAire(c) + t) }.toDouble() / g.cuerdas.size
    /** Qué parte de las notas son del acorde puesto (0–1). Si es poca, la guitarra puntea una melodía y no hay acordes que creerle. */
    fun seguro(gs: List<Tablatura.GolpeVista>, ts: List<Tramo>, alAire: (Int) -> Int): Double { var i = 0; var s = 0.0
        for (g in gs) { while (i + 1 < ts.size && g.t >= ts[i + 1].t - .01) i++; s += cabe(g, ts.getOrNull(i)?.ac ?: return 0.0, alAire) }; return s / gs.size }
    const val MINIMO = .84

    // forma y dedos, de la 6ª a la 1ª cuerda
    private val ABIERTOS = mapOf(0 to "x32010|x32010|1", 2 to "xx0232|xx0132|1", 4 to "022100|023100|1", 7 to "320003|210003|1.2", 9 to "x02220|x01230|1", 14 to "xx0231|xx0231|1", 16 to "022000|023000|.8", 21 to "x02210|x02310|.9", 5 to "xx3211|xx3211|2")
    fun forma(a: Int): Forma {
        ABIERTOS[a]?.split('|')?.let { (f, d, x) -> return Forma(f.indices.filter { f[it] != 'x' }.associateWith { f[it] - '0' }, f.indices.filter { f[it] in '1'..'9' }.associateWith { d[it] - '0' }, x.toDouble()) }
        val r = a % 12; val men = a >= 12
        val b1 = (r - 5 + 12) % 12 + 1; val b2 = (r - 9 + 12) % 12                       // forma de Fa y forma de La, en cuatro cuerdas
        val fa = if (men) listOf(b1 + 2, b1, b1, b1) to listOf(3, 1, 1, 1) else listOf(b1 + 2, b1 + 1, b1, b1) to listOf(3, 2, 1, 1)
        val la = if (men) listOf(b2 + 2, b2 + 2, b2 + 1, b2) to listOf(3, 4, 2, 1) else listOf(b2 + 2, b2 + 2, b2 + 2, b2) to listOf(2, 3, 4, 1)
        val (f, d) = if (b2 in 1 until b1) la else fa; val b = f.last()
        return Forma((2..5).associateWith { f[it - 2] }, (2..5).associateWith { d[it - 2] }, 2.4 + b * .06)
    }

    /** Acorde que se pisa con el capo en [capo] para que suene [a]. */
    fun conCapo(a: Int, capo: Int) = (a % 12 - capo + 12) % 12 + a / 12 * 12
    /** El traste del capo que deja los acordes más fáciles; 0 si no vale la pena. */
    fun capo(ts: List<Tramo>): Int {
        val peso = ts.groupBy { it.ac }.mapValues { (_, l) -> l.sumOf { it.fin - it.t } }; val s = peso.values.sum(); if (s <= 0) return 0
        fun costo(c: Int) = peso.entries.sumOf { (a, w) -> forma(conCapo(a, c)).dificil * (w / s + 1.0 / peso.size) } / 2 + if (c == 0) 0.0 else .25 + c * .03
        val m = (0..7).minByOrNull { costo(it) }!!; return if (costo(0) - costo(m) > .1) m else 0
    }

    /** Los acordes en el orden en que aparecen; los que casi no suenan se dejan fuera de la lista de estudio. */
    fun lista(ts: List<Tramo>): List<Int> { val s = ts.sumOf { it.fin - it.t }; return ts.map { it.ac }.distinct().filter { a -> ts.filter { it.ac == a }.sumOf { it.fin - it.t } > s * .03 } }
    /** Los cambios de un acorde a otro, del más usado al menos usado (ida y vuelta es el mismo). */
    fun cambios(ts: List<Tramo>, l: List<Int>): List<Pair<Int, Int>> = ts.zipWithNext().map { (x, y) -> x.ac to y.ac }.filter { it.first in l && it.second in l && it.first != it.second }
        .groupingBy { if (l.indexOf(it.first) < l.indexOf(it.second)) it else it.second to it.first }.eachCount().entries.sortedByDescending { it.value }.map { it.key }

    /** Un acorde y otro, cuatro golpes hacia abajo cada uno. */
    fun practica(x: Map<Int, Int>, y: Map<Int, Int>, vueltas: Int, paso: Double) = (0 until vueltas * 8).map { Tablatura.GolpeVista(it * paso, 0, if (it / 4 % 2 == 0) x else y, mano = 'a') }

    // ---- avance, dentro del .txt de la tablatura ----
    class Avance(val acordes: MutableSet<Int> = HashSet(), val cambios: MutableSet<String> = HashSet(), var capo: Int = -1)
    fun leer(txt: String): Avance { val l = Regex("(?m)^Acordes aprendidos: (.*)$").find(txt.replace("\r", ""))?.groupValues?.get(1) ?: return Avance(); val p = l.split(';').map { it.trim() }
        return Avance(p[0].split(' ').mapNotNull { x -> (0..23).firstOrNull { letra(it) == x } }.toHashSet(), p.getOrNull(1)?.removePrefix("cambios")?.trim()?.split(' ')?.filter { it.isNotEmpty() }?.toHashSet() ?: HashSet(), p.getOrNull(2)?.removePrefix("capo")?.trim()?.toIntOrNull() ?: -1) }
    fun poner(txt: String, a: Avance): String { val l = txt.replace(Regex("(?m)^Acordes aprendidos: .*\\n"), ""); val i = l.indexOf('\n') + 1
        return l.substring(0, i) + "Acordes aprendidos: " + a.acordes.sorted().joinToString(" ") { letra(it) } + "; cambios " + a.cambios.sorted().joinToString(" ") + "; capo ${a.capo}\n" + l.substring(i) }
}
