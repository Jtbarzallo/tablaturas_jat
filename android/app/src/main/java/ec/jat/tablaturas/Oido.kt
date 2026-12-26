package ec.jat.tablaturas

import kotlin.math.*

/**
 * 👂 Los acordes de toda la canción (piano, bajo, guitarra y lo demás), aunque la guitarra solo puntee. Encuentra el pulso, junta
 * lo que suena en cada tiempo y elige el camino de acordes más creíble: los cambios caen casi siempre en el primer tiempo del
 * compás y ahí el bajo dice la verdad. Sin nada de Android: se prueba en la PC (pruebas/acompanar).
 * JanOceans · JAT – Jorge Andrés Toledo · Cuenca, Ecuador · Dic 2026
 */
object Oido {
    const val SR = 22050; private const val SEG = 256.0 / SR
    class Oidos(val bpm: Double, val tramos: List<Acompanar.Tramo>, val claro: Double)

    /** [suena]: lo que da el modelo, 88 teclas por cuadro. [b]: los tiempos. */
    fun acordes(suena: FloatArray, b: DoubleArray): Oidos? {
        val n = suena.size / 88; val m = b.size - 1; if (m < 8) return null
        val h = Array(m) { DoubleArray(12) }; val g = Array(m) { DoubleArray(12) }; val hay = DoubleArray(m)
        for (i in 0 until m) { val a = max(0, (b[i] / SEG + .5).toInt()); val z = min(n, (b[i + 1] / SEG + .5).toInt()); if (z <= a + 1) continue; val l = z - a
            for (f in a until z) for (k in 7..75) { val v = suena[f * 88 + k]; if (v <= .3f) continue; val c = (k + 21) % 12
                if (k >= 12) h[i][c] += v.toDouble() / l; if (k < 28) g[i][c] += v * (if (f - a < l * .5) 2.0 else 1.0) / l }
            hay[i] = h[i].sum() + g[i].sum() }
        val piso = max(.3, .35 * hay.sorted()[m / 2])                            // el eco del final no es un acorde
        val ini = hay.indexOfFirst { it > piso }; val fin = hay.indexOfLast { it > piso }; if (ini < 0 || fin - ini < 8) return null
        val total = DoubleArray(12); for (i in 0 until m) for (c in 0..11) total[c] += h[i][c] + g[i][c]; val propio = Acompanar.propios(total)
        // cuánto se parece cada tiempo a cada acorde (v), y cuánto lo confirma el bajo (w)
        val v = Array(m) { DoubleArray(24) }; val w = Array(m) { DoubleArray(24) }
        for (i in 0 until m) { val sh = h[i].sum() + .15; val sg = g[i].sum() + .1; for (a in 0..23) { val r = a % 12; val men = a > 11; val q = (r + 7) % 12
            v[i][a] = (h[i][r] + h[i][(r + if (men) 3 else 4) % 12] + .8 * h[i][q] - .35 * h[i][(r + if (men) 4 else 3) % 12]) / sh + if (propio[a]) .15 else 0.0
            w[i][a] = (1.1 * g[i][r] + .1 * g[i][q]) / sg } }
        // compás de 4 o de 3, empezando en cualquiera de sus tiempos: gana el que mejor explica la canción
        var mejor = -1e9; var ac = IntArray(m)
        for (met in intArrayOf(4, 3)) for (f in 0 until met) {
            val p = Array(m) { IntArray(24) }; val baja = 1 + 1.5 / met; fun val0(i: Int, a: Int) = v[i][a] + w[i][a] * (if ((i - f + met) % met == 0) 2.5 else 1.0) / baja
            var x = DoubleArray(24) { val0(0, it) }
            for (i in 1 until m) { val q = (i - f + met) % met; val c = if (q == 0) .3 else if (q * 2 == met) .8 else 1.6; val j = x.indices.maxByOrNull { x[it] }!!; val s = x[j] - c
                x = DoubleArray(24) { a -> if (x[a] >= s) { p[i][a] = a; x[a] + val0(i, a) } else { p[i][a] = j; s + val0(i, a) } } }
            val z = x.max(); if (z > mejor) { mejor = z; ac = IntArray(m); ac[m - 1] = x.indices.first { x[it] == z }; for (i in m - 1 downTo 1) ac[i - 1] = p[i][ac[i]] }
        }
        val out = ArrayList<Acompanar.Tramo>(); var i = ini
        while (i <= fin) { var j = i; while (j <= fin && ac[j] == ac[i]) j++; out.add(Acompanar.Tramo(max(0.0, b[i]), b[j], ac[i])); i = j }
        if (out.size > 2 && out.last().let { u -> u.fin - u.t < 3.5 * (b[m] - b[m - 1]) && out.count { it.ac == u.ac } == 1 }) out.removeAt(out.size - 1)
        val pasos = DoubleArray(m) { b[it + 1] - b[it] }.sorted(); return Oidos(60 / pasos[m / 2], out, mejor / m)
    }

    /** Los tiempos (cada negra) de una canción a 22050 muestras por segundo. El mismo del Separador de Pistas. */
    fun pulso(x: FloatArray): DoubleArray {
        val nn = 1024; val hh = 256; val n = max(0, (x.size - nn) / hh); val fps = SR / hh.toDouble(); val total = x.size / SR.toDouble()
        fun parejo(paso: Double) = DoubleArray((total / paso).toInt() + 3) { it * paso }
        val on = DoubleArray(n); val ant = DoubleArray(24); val re = DoubleArray(nn); val im = DoubleArray(nn); val ven = DoubleArray(nn) { .5 - .5 * cos(2 * PI * it / nn) }; val co = IntArray(25) { (nn / 2.0).pow(it / 24.0).toInt() }
        for (f in 0 until n) { for (i in 0 until nn) { re[i] = x[f * hh + i] * ven[i]; im[i] = 0.0 }; fft(re, im); var s = 0.0
            for (b in 0 until 24) { var e = 0.0; for (i in co[b] until max(co[b] + 1, co[b + 1])) e += re[i] * re[i] + im[i] * im[i]; val l = ln(1e-3 + e); if (f > 0) s += max(0.0, l - ant[b]); ant[b] = l }; on[f] = s }
        val med = if (n > 0) on.average() else 0.0; val des = sqrt(on.sumOf { (it - med) * (it - med) } / max(1, n)); if (n < 200 || des < 1e-6) return parejo(.5)
        for (f in 0 until n) on[f] = (on[f] - med) / des
        // qué tan rápido va: entre 55 y 200 por minuto, prefiriendo lo cercano a 110
        val ac = DoubleArray(200); for (t in 20 until 200) { var s = 0.0; for (f in t until n) s += on[f] * on[f - t]; ac[t] = s / (n - t) }
        val per = (26 until 95).maxByOrNull { t -> (ac[t] + .5 * ac[2 * t] + .25 * max(ac[2 * t - 1], ac[2 * t + 1])) * exp(-.5 * (ln(60 * fps / t / 110) / ln(2.0) / .75).pow(2)) }!!
        val pt = DoubleArray(n); val de = IntArray(n)
        for (f in 0 until n) { var mm = 0.0; var k = -1; for (g in max(0, f - 2 * per)..f - per / 2) { val q = ln((f - g) / per.toDouble()); val v = pt[g] - 100 * q * q; if (k < 0 || v > mm) { mm = v; k = g } }; pt[f] = on[f] + if (k >= 0) max(0.0, mm) else 0.0; de[f] = if (k >= 0 && mm > 0) k else -1 }
        var u = n - 1; for (f in max(0, n - 2 * per) until n) if (pt[f] > pt[u]) u = f
        val b = ArrayList<Double>(); while (u >= 0) { b.add((u * hh + nn / 2.0) / SR); u = de[u] }; b.reverse(); val c = b.size; if (c < 9) return parejo(per / fps)
        // se alisa: cada golpe con la recta de sus vecinos
        val s = DoubleArray(c) { i -> val r = max(0, i - 4)..min(c - 1, i + 4); val mx = r.average(); val my = r.sumOf { b[it] } / r.count(); my + (i - mx) * r.sumOf { (it - mx) * (b[it] - my) } / r.sumOf { (it - mx) * (it - mx) } }
        val p0 = (s[8] - s[0]) / 8; val p1 = (s[c - 1] - s[c - 9]) / 8; val r = ArrayList<Double>(); for (i in ceil(s[0] / p0).toInt() downTo 1) r.add(s[0] - i * p0); r.addAll(s.toList()); var t = s[c - 1] + p1; while (t < total + p1) { r.add(t); t += p1 }
        return r.toDoubleArray()
    }
    private fun fft(re: DoubleArray, im: DoubleArray) {
        val n = re.size; var j = 0
        for (i in 1 until n) { var b = n shr 1; while (j and b != 0) { j = j xor b; b = b shr 1 }; j = j xor b; if (i < j) { var t = re[i]; re[i] = re[j]; re[j] = t; t = im[i]; im[i] = im[j]; im[j] = t } }
        var l = 2
        while (l <= n) { val a = -2 * PI / l; val wr = cos(a); val wi = sin(a); for (i in 0 until n step l) { var r = 1.0; var q = 0.0; for (u in i until i + l / 2) { val v = u + l / 2; val x = re[v] * r - im[v] * q; val y = re[v] * q + im[v] * r; re[v] = re[u] - x; im[v] = im[u] - y; re[u] += x; im[u] += y; val t = r * wr - q * wi; q = r * wi + q * wr; r = t } }; l = l shl 1 }
    }

    // ---- quedan escritos dentro del .txt de la tablatura (con copia en Descargas): no hay que volver a escuchar ----
    private val LINEA = Regex("(?m)^Acordes de la canción: (.*)\\n")
    fun leer(txt: String): Oidos? = LINEA.find(txt.replace("\r", ""))?.groupValues?.get(1)?.split("; ")?.let { p -> try {
        val t = p.drop(2).map { it.split(' ') }; val f = p[1].toDouble() / 100
        Oidos(p[0].toDouble(), t.dropLast(1).mapIndexed { i, x -> Acompanar.Tramo(x[0].toDouble(), t[i + 1][0].toDouble(), (0..23).first { Acompanar.letra(it) == x[1] }) }, f).takeIf { it.tramos.isNotEmpty() } } catch (e: Exception) { null } }
    fun poner(txt: String, o: Oidos): String { val l = txt.replace(LINEA, ""); val i = l.indexOf('\n') + 1; fun d(x: Double, k: Int) = String.format(java.util.Locale.US, "%.${k}f", x)
        return l.substring(0, i) + "Acordes de la canción: ${d(o.bpm, 1)}; ${(o.claro * 100).toInt()}; " + o.tramos.joinToString("") { "${d(it.t, 2)} ${Acompanar.letra(it.ac)}; " } + "${d(o.tramos.last().fin, 2)} fin\n" + l.substring(i) }
    /** Al rehacer una tablatura se conservan los acordes oídos y lo aprendido. */
    fun heredar(viejo: String, nuevo: String): String { var t = nuevo; leer(viejo)?.let { t = poner(t, it) }; val a = Acompanar.leer(viejo); return if (a.acordes.isEmpty() && a.cambios.isEmpty() && a.capo < 0) t else Acompanar.poner(t, a) }
}
