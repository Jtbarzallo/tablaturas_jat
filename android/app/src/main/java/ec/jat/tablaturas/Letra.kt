package ec.jat.tablaturas

import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.sqrt

/**
 * 🎤 Cuándo se canta y qué letra va: busca en la pista de la voz dónde empieza y dónde termina cada frase, y reparte ahí las líneas
 * de la letra que pega la persona. Sin nada de Android: se prueba en la PC.
 * JanOceans · JAT – Jorge Andrés Toledo · Cuenca, Ecuador · Dic 2026
 */
object Letra {
    class Canto(val de: Double, val a: Double)
    class Linea(val t: Double, val texto: String)

    /** Dónde se canta. [x]: la pista de la voz. Lo que se cuela de otros instrumentos es más bajo y no cuenta. */
    fun cantos(x: FloatArray, n: Int, sr: Int): List<Canto> {
        val h = sr / 20; val m = n / h; if (m < 20) return emptyList()
        val e = FloatArray(m) { k -> var s = 0.0; for (i in k * h until (k + 1) * h) s += x[i] * x[i]; sqrt(s / h).toFloat() }
        val alto = e.sorted()[(m * .95).toInt()]; if (alto < 2e-3f) return emptyList()
        val sube = alto * .16f; val baja = alto * .07f; val r = ArrayList<Canto>(); var i = 0
        while (i < m) { if (e[i] < sube) { i++; continue }
            var a = i; while (a > 0 && e[a - 1] > baja) a--; var b = i; while (b + 1 < m && e[b + 1] > baja) b++
            r.add(Canto(a / 20.0, (b + 1) / 20.0)); i = b + 2 }
        return juntar(r, .45, .3)
    }
    fun deNotas(ns: List<Arreglo.Nota>) = juntar(ns.sortedBy { it.t }.map { Canto(it.t, it.t + it.dur) }, .45, .15)
    /** Une lo que casi se toca y quita los ruiditos. */
    private fun juntar(cs: List<Canto>, hueco: Double, minimo: Double): List<Canto> { val r = ArrayList<Canto>()
        for (c in cs) { val u = r.lastOrNull(); if (u != null && c.de - u.a < hueco) r[r.size - 1] = Canto(u.de, maxOf(u.a, c.a)) else r.add(c) }
        return r.filter { it.a - it.de >= minimo } }

    private val LRC = Regex("\\[(\\d{1,2}):(\\d{2}(?:[.:]\\d{1,3})?)]")
    /** Reparte la letra. Si trae sus tiempos (formato .lrc, [01:23.45]), se usan; si no, cada línea va a la frase cantada que le toca según lo larga que es. */
    fun repartir(letra: String, cs: List<Canto>): List<Linea> {
        val crudas = letra.replace("\r", "").split('\n').map { it.trim() }
        if (crudas.count { LRC.containsMatchIn(it) } >= 2) return crudas.flatMap { l -> val s = l.replace(LRC, "").trim(); if (s.isEmpty()) emptyList() else LRC.findAll(l).map { Linea(it.groupValues[1].toInt() * 60 + it.groupValues[2].replace(':', '.').toDouble(), s) }.toList() }.sortedBy { it.t }
        val ls = crudas.filter { it.isNotEmpty() && !Regex("[\\[(].*[])]|(?i)(coro|estribillo|verso|puente|intro|estrofa)[ \\d:]*").matches(it) }; if (ls.isEmpty() || cs.isEmpty()) return emptyList()
        val pesos = ls.map { l -> l.count { it.isLetter() }.coerceAtLeast(4).toDouble() }; val total = cs.sumOf { it.a - it.de }; val k = total / pesos.sum()
        if (ls.size <= cs.size) {                          // cada línea toma una o más frases seguidas: la división en que cada una dura lo que debe
            val n = cs.size; val m = ls.size; val suma = DoubleArray(n + 1); for (i in 0 until n) suma[i + 1] = suma[i] + cs[i].a - cs[i].de
            val c = Array(m + 1) { DoubleArray(n + 1) { 1e18 } }; val de = Array(m + 1) { IntArray(n + 1) }; c[0][0] = 0.0
            for (j in 1..m) for (i in j..n - (m - j)) for (q in j - 1 until i) { if (c[j - 1][q] > 1e17) continue
                val d = suma[i] - suma[q] - pesos[j - 1] * k; var dentro = 0.0; for (z in q + 1 until i) dentro += (cs[z].de - cs[z - 1].a).coerceAtMost(4.0)      // dos frases con una pausa larga no son la misma línea
                val v = c[j - 1][q] + d * d + dentro * .8; if (v < c[j][i]) { c[j][i] = v; de[j][i] = q } }
            var i = n; val r = ArrayList<Linea>(); for (j in m downTo 1) { val q = de[j][i]; r.add(Linea(cs[q].de, ls[j - 1])); i = q }; return r.reversed()
        }
        // más líneas que frases: se reparten por lo largas que son, y si caen cerca del comienzo de una frase, van ahí
        val r = ArrayList<Linea>(); var va = 0.0; var f = 0; var antes = 0.0; var usado = -1
        for ((j, l) in ls.withIndex()) { while (f < cs.size - 1 && va >= antes + cs[f].a - cs[f].de) { antes += cs[f].a - cs[f].de; f++ }
            var t = cs[f].de + (va - antes); val largo = pesos[j] * k; val cerca = cs.indices.filter { it > usado }.minByOrNull { abs(cs[it].de - t) }
            if (cerca != null && abs(cs[cerca].de - t) < largo * .45 && (r.isEmpty() || cs[cerca].de > r.last().t)) { t = cs[cerca].de; usado = cerca }
            if (r.isNotEmpty() && t <= r.last().t) t = r.last().t + .3; r.add(Linea(t, l)); va += largo }
        return r
    }

    /** Una sílaba de la partitura. [sigue]: la palabra continúa en la que viene. */
    class Silaba(val t: Double, val fin: Double, val texto: String, val sigue: Boolean)
    /** Arma las líneas con las sílabas: corta donde hay un respiro, o en una mayúscula cuando la línea ya es larga. */
    fun deSilabas(ss: List<Silaba>): Pair<List<Linea>, List<Canto>> { val r = ArrayList<Linea>(); var t = -1.0; val b = StringBuilder(); var fin = 0.0; var pega = false
        fun cierra() { if (b.isNotBlank()) r.add(Linea(t, b.toString().trim())); b.clear() }
        for (s in ss.sortedBy { it.t }) { if (b.isNotEmpty() && !pega && (s.t - fin > .7 && b.length > 8 || b.length > 18 && s.texto.first().isUpperCase() || b.length > 42)) cierra()
            if (b.isEmpty()) t = s.t; b.append(s.texto); if (!s.sigue) b.append(' '); pega = s.sigue; fin = s.fin }
        cierra(); return r to juntar(ss.sortedBy { it.t }.map { Canto(it.t, it.fin) }, .45, .1) }

    private fun mmss(t: Double) = "%d:%02d".format((t / 60).toInt(), (t % 60).toInt())
    /** Lo que se muestra en el segundo [t] (null: la canción no suena). */
    fun guia(t: Double?, cs: List<Canto>, ls: List<Linea>): String {
        if (cs.isEmpty()) return ""; val ini = cs[0].de
        if (t == null) return "🎤 El canto empieza en ${mmss(ini)}" + if (ls.isEmpty()) ". Toca aquí para poner la letra." else "\n«${ls[0].texto}»"
        val k = ls.indexOfLast { it.t <= t + .15 }; val sig = ls.getOrNull(k + 1)
        val pr = cs.firstOrNull { it.de > t }; val dentro = cs.any { t >= it.de - .05 && t <= it.a + .6 }; val falta = pr?.let { it.de - t }
        if (!dentro && pr != null && (t < ini || falta!! < 3.05 || cs.last { it.de <= t }.a + 3 < t || pr.de - cs.last { it.de <= t }.a > 3))
            return (if (falta!! <= 3) "🎤 La voz entra en ${ceil(falta).toInt().coerceAtLeast(1)}…" else if (t < ini) "🎸 Introducción. La voz entra en ${mmss(ceil(falta))}" else "🎸 Solo música. La voz vuelve en ${mmss(ceil(falta))}") + (sig?.let { "\nEmpieza: «${it.texto}»" } ?: "\n")
        if (pr == null && !dentro) return "🎤 Terminó el canto\n"
        return if (k < 0) "🎤 Cantando\n" else "🎤 ${ls[k].texto}\n" + (sig?.let { "Sigue: ${it.texto}" } ?: "")
    }

    // dentro del archivo de la tablatura (con su copia en Descargas)
    private val CANTO = Regex("(?m)^Canto: (.*)\\n"); private val LETRA = Regex("(?m)^Letra (\\d+\\.\\d+): (.*)\\n")
    private fun d(x: Double) = String.format(java.util.Locale.ROOT, "%.2f", x)
    private fun meter(txt: String, x: String): String { val i = txt.indexOf('\n') + 1; return txt.substring(0, i) + x + txt.substring(i) }
    fun tieneCantos(txt: String) = CANTO.containsMatchIn(txt.replace("\r", ""))
    fun leerCantos(txt: String): List<Canto> = CANTO.find(txt.replace("\r", ""))?.groupValues?.get(1)?.split("; ")?.mapNotNull { p -> p.split('-').mapNotNull { it.toDoubleOrNull() }.takeIf { it.size == 2 }?.let { Canto(it[0], it[1]) } } ?: emptyList()
    fun ponerCantos(txt: String, cs: List<Canto>) = meter(txt.replace(CANTO, ""), "Canto: ${cs.joinToString("; ") { "${d(it.de)}-${d(it.a)}" }}\n")
    fun leer(txt: String): List<Linea> = LETRA.findAll(txt.replace("\r", "")).map { Linea(it.groupValues[1].toDouble(), it.groupValues[2]) }.toList()
    fun poner(txt: String, ls: List<Linea>) = meter(txt.replace(LETRA, ""), ls.joinToString("") { "Letra ${d(it.t)}: ${it.texto.replace('\n', ' ')}\n" })
}
