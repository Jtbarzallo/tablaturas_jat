package ec.jat.tablaturas

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log2
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 👂 Escucha la guitarra por el micrófono y dice si sonó lo que se pidió. Sin nada de Android: se prueba en la PC.
 * Espera un toque nuevo (la púa o la uña mete agudos de golpe) y mira qué sonó DESPUÉS que no sonaba ANTES:
 * así una cuerda que sigue vibrando no se confunde con la que se acaba de tocar.
 * JanOceans · JAT – Jorge Andrés Toledo · Cuenca, Ecuador · Ene 2027
 */
class Oreja {
    /** [bien]: sonó lo pedido. Si no, [oyo] es la nota que se oyó en su lugar. */
    class Oido(val bien: Boolean, val oyo: Int, /** a qué pedido responde */ val id: Int = 0)
    companion object { const val SR = 22050; const val H = 1024; private const val N = 8192; private const val GRAVE = 36; private const val AGUDA = 88 }

    /** 🎯 Para afinar: los ciclos por segundo de una cuerda sola (YIN), o null si no se oye clara. Usa lo último que entró. */
    @Synchronized fun tono(): Double? {
        if (nivel < .0035f) return null
        val n = 3072; val max = SR / 66; val x = FloatArray(n + max + 2048); System.arraycopy(buf, largo - x.size, x, 0, x.size); for (h in intArrayOf(60, 120, 180)) quita(x, h.toDouble()); val ini = 2048; val d = DoubleArray(max + 1); var suma = 0.0; d[0] = 1.0
        for (k in 1..max) { var s = 0.0; for (i in 0 until n) { val q = (x[ini + i] - x[ini + i + k]).toDouble(); s += q * q }; suma += s; d[k] = if (suma > 0) s * k / suma else 1.0 }
        var k = SR / 500; while (k < max && d[k] > .14) k++; if (k >= max) return null; while (k + 1 < max && d[k + 1] < d[k]) k++
        val y = d[k - 1] - 2 * d[k] + d[k + 1]; return SR / (k + if (y > 0) .5 * (d[k - 1] - d[k + 1]) / y else 0.0)
    }

    /** Saca el zumbido de la corriente eléctrica (60 ciclos y sus múltiplos), sin tocar lo demás. */
    private fun quita(x: FloatArray, f: Double) { val w = 2 * PI * f / SR; val al = sin(w) / (2 * 14); val c = -2 * cos(w); val a0 = 1 + al; var x1 = 0.0; var x2 = 0.0; var y1 = 0.0; var y2 = 0.0
        for (i in x.indices) { val v = x[i].toDouble(); val y = (v + c * x1 + x2 - c * y1 - (1 - al) * y2) / a0; x2 = x1; x1 = v; y2 = y1; y1 = y; x[i] = y.toFloat() } }

    private val largo = N + 12 * H; private val buf = FloatArray(largo); private var metas = listOf<Int>(); private var id = 0; private var juzga = listOf<Int>(); private var idJuzga = 0; private var ajeno = false
    private val agudos = FloatArray(4) { 1f }; private val fuerzas = FloatArray(4) { 1f }; private var piso = .002f; private var desde = -1; private var antes = FloatArray(N / 2); private var sordo = 0; private var ult = 0f
    private val re = FloatArray(N); private val im = FloatArray(N); private val cosT = FloatArray(N / 2) { cos(2 * PI * it / N).toFloat() }; private val sinT = FloatArray(N / 2) { sin(2 * PI * it / N).toFloat() }
    private var votoBien = 0; private var votoMal = 0; private var ultMal = -1; private var dicho = false
    /** Qué tan fuerte entra el sonido (0–1), para mostrar que el micrófono oye. */
    @Volatile var nivel = 0f; private set

    /** Lo que se espera oír desde ahora: una nota o varias a la vez. Si ya hay un toque a medio oír que nadie ha juzgado, vale para lo nuevo;
     *  con [termina] (al ritmo), ese toque se sigue juzgando con lo que se pedía cuando sonó. */
    @Synchronized fun poner(m: List<Int>, n: Int = 0, termina: Boolean = false) { metas = m.distinct().sorted(); id = n; if (termina && desde >= 0) return; if (desde > 6 || dicho) desde = -1; juzga = metas; idJuzga = id }
    /** No hace caso durante [ms]: mientras suena la misma app. */
    @Synchronized fun taparse(ms: Int) { sordo = maxOf(sordo, ms * SR / 1000 / H + 1); desde = -1 }

    /** Entra un pedacito de [H] muestras; devuelve algo solo cuando hay una respuesta. */
    @Synchronized fun oir(x: ShortArray): Oido? {
        System.arraycopy(buf, H, buf, 0, largo - H); var e = 0f; var d = 0f
        for (i in 0 until H) { val v = x[i] / 32768f; buf[largo - H + i] = v; e += v * v; val q = v - ult; d += q * q; ult = v }
        e = sqrt(e / H); d = sqrt(d / H); nivel = e
        val antesMin = agudos.min(); val fuerzaMin = fuerzas.min(); for (i in 0 until 3) { agudos[i] = agudos[i + 1]; fuerzas[i] = fuerzas[i + 1] }; agudos[3] = d; fuerzas[3] = e
        if (sordo > 0) { sordo--; return null }
        piso = if (e < piso) e * .5f + piso * .5f else minOf(piso * 1.01f, .02f)
        if (e > maxOf(.0035f, piso * 2.2f) && (d > antesMin * 1.7f || e > fuerzaMin * 1.5f) && (desde < 0 || desde > 3)) {      // un toque nuevo
            espectro(largo - 2 * H - N, N).copyInto(antes); desde = 0; votoBien = 0; votoMal = 0; ultMal = -1; dicho = false; juzga = metas; idJuzga = id }
        if (desde < 0) return null
        desde++; val minimo = if (juzga.isEmpty()) 99 else if (juzga[0] >= 55) 4 else if (juzga[0] >= 47) 5 else 6
        if (desde > 11) { desde = -1; return null }
        if (desde < minimo || dicho) return null
        val n = minOf(desde, 8) * H; val s = espectro(largo - n, n); for (i in s.indices) s[i] = maxOf(0f, s[i] - antes[i] * .8f)
        val p = FloatArray(AGUDA + 2); for (m in GRAVE - 1..AGUDA + 1) p[m] = puntos(s, m); val mejor = (GRAVE..AGUDA).maxByOrNull { p[it] }!!
        if (p[mejor] <= 0f) return null
        if (suena(s, p, mejor)) { votoBien++; votoMal = 0; if (votoBien >= 2) { dicho = true; return Oido(true, mejor, idJuzga) } }
        else { votoBien = 0; votoMal = if (mejor == ultMal) votoMal + 1 else 1; ultMal = mejor; if (votoMal >= 3 && desde >= 8) { dicho = true; return Oido(false, mejor, idJuzga) } }
        return null
    }

    private fun suena(s: FloatArray, p: FloatArray, mejor: Int): Boolean {
        if (juzga.size == 1) { val m = juzga[0]; if (mejor == m) return true
            // con otra cuerda todavía vibrando puede ganar la otra por poco; una octava no vale
            return abs(mejor - m) % 12 != 0 && p[m] > .8f * p[mejor] && p[m] > 1.25f * maxOf(p[m - 1], p[m + 1]) && impares(s, m) }
        val n = juzga.count { m -> p[m] > .3f * p[mejor] && (m - 1 in juzga || p[m] > 1.15f * p[m - 1]) && (m + 1 in juzga || p[m] > 1.15f * p[m + 1]) }
        return n == juzga.size || juzga.size >= 3 && n >= juzga.size - juzga.size / 3 && (mejor in juzga || mejor + 12 in juzga)
    }
    private fun hz(m: Int) = 440.0 * Math.pow(2.0, (m - 69) / 12.0)
    /** Una octava arriba solo tiene los armónicos pares: si faltan los impares, no es esta nota. */
    private fun impares(s: FloatArray, m: Int): Boolean { val f = hz(m); val a = maxOf(pico(s, f), pico(s, 3 * f)); return a > .25f * pico(s, 2 * f) }
    private fun puntos(s: FloatArray, m: Int): Float { val f = hz(m); var t = 0f; var w = 1f; var impar = 0f; var par = 0f
        for (h in 1..7) { if (f * h > 5000) break; val v = sqrt(pico(s, f * h)) * w; t += v; if (h % 2 == 1) impar += v else par += v; w *= .84f }
        return if (impar < .5f * par) t * .6f else t }
    /** Lo fuerte que suena cerca de [f], solo si de verdad hay un pico ahí (a menos de medio semitono). */
    private fun pico(s: FloatArray, f: Double): Float {
        val c = f * N / SR; val a = maxOf(1, Math.floor(c * .955).toInt()); val b = minOf(s.size - 2, Math.ceil(c * 1.047).toInt()); var k = a; for (i in a..b) if (s[i] > s[k]) k = i
        if (s[k] <= 0f || s[k] < s[k - 1] || s[k] < s[k + 1]) return 0f
        val y = s[k - 1] - 2 * s[k] + s[k + 1]; val x = k + if (y < 0) .5 * (s[k - 1] - s[k + 1]) / y else 0.0
        return if (abs(12 * log2(x / c)) < .45) s[k] else 0f
    }
    private fun espectro(ini: Int, n: Int): FloatArray {
        re.fill(0f); im.fill(0f); for (i in 0 until n) re[i] = buf[ini + i] * (.5f - .5f * cos(2 * PI * i / n).toFloat()) * 4 / n
        var j = 0; for (i in 1 until N) { var b = N shr 1; while (j and b != 0) { j = j xor b; b = b shr 1 }; j = j or b; if (i < j) { val t = re[i]; re[i] = re[j]; re[j] = t } }
        var l = 2; while (l <= N) { val p = N / l; for (i in 0 until N step l) for (k in 0 until l / 2) { val c = cosT[k * p]; val q = -sinT[k * p]; val u = i + k; val v = u + l / 2
            val a = re[v] * c - im[v] * q; val b = re[v] * q + im[v] * c; re[v] = re[u] - a; im[v] = im[u] - b; re[u] += a; im[u] += b }; l *= 2 }
        return FloatArray(N / 2) { sqrt(re[it] * re[it] + im[it] * im[it]) }
    }
}
