package ec.jat.tablaturas

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * La "mano derecha": cómo se toca cada golpe para que suene a guitarra y no a un jalón de cuerdas. Sin nada de Android.
 * - PUNTEO: una nota sola.
 * - PELLIZCO: 2 o 3 cuerdas con los dedos (el bajo apenas antes, la melodía más clara).
 * - RASGUEO: la mano barre las cuerdas una tras otra, hacia abajo (grave → aguda) o hacia arriba (aguda → grave).
 * JanOceans · JAT – Jorge Andrés Toledo · Cuenca, Ecuador · Dic 2026
 */
object Toque {
    enum class Tipo { PUNTEO, PELLIZCO, RASGUEO }

    /** Una cuerda que suena: cuándo empieza y cuándo se apaga (segundos reales desde el inicio), con qué fuerza. */
    class Son(val ini: Double, val midi: Int, val fuerza: Float, val cuerda: Int, val traste: Int) {
        var fin = Double.MAX_VALUE
        /** Cuerda apagada con la mano: suena seco, sin nota. */
        var mute = false
        /** Cuánto tarda en apagarse. */
        var apaga = 0.015
    }

    fun tipo(cuerdas: Collection<Int>): Tipo {
        val n = cuerdas.size
        if (n <= 1) return Tipo.PUNTEO
        val huecos = cuerdas.max() - cuerdas.min() + 1 - n     // cuerdas saltadas en el medio
        return if (n >= 5 || (n == 4 && huecos <= 1) || (n == 3 && huecos == 0)) Tipo.RASGUEO else Tipo.PELLIZCO
    }

    /** Las cuerdas de un golpe en el orden en que suenan: (cuerda, retraso en segundos, fuerza). [cabe]: segundos hasta el golpe siguiente. */
    fun orden(cuerdas: Collection<Int>, arriba: Boolean, cabe: Double, forzar: Boolean = false): List<Triple<Int, Double, Float>> {
        val n = cuerdas.size; val cs = cuerdas.sorted()
        if (n <= 1) return cs.map { Triple(it, 0.0, 1f) }
        val ras = forzar || tipo(cuerdas) == Tipo.RASGUEO
        val paso = min(if (!ras) 0.012 else if (arriba) 0.013 else 0.017, cabe * 0.4 / (n - 1))   // el barrido termina antes de la nota que sigue
        val base = if (ras) 1.5f / sqrt(n.toFloat()) else 0.85f
        return (if (ras && arriba) cs.reversed() else cs).mapIndexed { i, c ->
            val f = when {
                !ras -> if (i == n - 1) 1.1f else 0.9f                          // la melodía (la más aguda) se oye más
                arriba -> 0.9f - 0.35f * i / (n - 1)                            // hacia arriba: más suave y se pierde en los bajos
                else -> 1f - 0.2f * i / (n - 1)
            }
            Triple(c, i * paso, base * f)
        }
    }

    /** Todo lo que suena en una guitarra, desde el segundo [t0] de la canción. */
    fun plan(crudos: List<Tablatura.GolpeVista>, t0: Double, velocidad: Double, alAire: (Int) -> Int): List<Son> {
        val golpes = if (crudos.any { it.mano != null }) crudos else Ritmo.auto(crudos)
        val out = ArrayList<Son>()
        val viva = arrayOfNulls<Son>(6)
        for ((k, g) in golpes.withIndex()) {
            if (g.cuerdas.isEmpty()) continue
            val t = (g.t - t0) / velocidad
            val cabe = if (k + 1 < golpes.size) max(0.0, (golpes[k + 1].t - g.t) / velocidad) else 1.0
            val ras = g.mano != null || tipo(g.cuerdas.keys) == Tipo.RASGUEO
            val mute = g.mano == 'x'
            // lo que venía sonando se apaga si la mano rasguea un acorde o se va a otro lugar del brazo
            val pisados = g.cuerdas.values.filter { it > 0 }
            for (c in 0 until 6) {
                val v = viva[c] ?: continue
                if (c in g.cuerdas) continue
                val seFue = v.traste > 0 && pisados.isNotEmpty() && max(pisados.max(), v.traste) - min(pisados.min(), v.traste) > 4
                if (mute || (ras && g.cuerdas.size >= 4) || seFue) { v.fin = t; v.apaga = 0.05; viva[c] = null }
            }
            for ((c, d, f) in orden(g.cuerdas.keys, g.mano == 's', if (mute) min(cabe, 0.07) else cabe, ras)) {
                val tr = g.cuerdas.getValue(c)
                val s = Son(t + d, alAire(c) + tr, f * (1f + ((k * 7 + c * 3) % 5 - 2) * 0.025f), c, tr)   // una mano nunca pega dos veces igual
                viva[c]?.fin = s.ini
                s.mute = mute
                viva[c] = if (mute) null else s; out.add(s)
            }
        }
        return out
    }

    /** Quita el silencio del principio de una grabación: así todas las cuerdas arrancan cuando deben (venían con hasta 14 ms de atraso). */
    fun recortar(s: ShortArray, sr: Int): ShortArray {
        val pico = s.maxOfOrNull { abs(it.toInt()) } ?: return s
        val i = max(0, s.indexOfFirst { abs(it.toInt()) > pico / 10 } - sr / 500)
        if (i == 0) return s
        return s.copyOfRange(i, s.size).also { for (k in 0 until min(sr / 1000, it.size)) it[k] = (it[k] * k / (sr / 1000)).toShort() }
    }

    /** El golpe seco del mute: la cuerda apenas suena, más el roce de la mano. */
    fun seca(m: ShortArray, sr: Int): ShortArray {
        val z = java.util.Random(5); var r = 0f
        return ShortArray(min(m.size, sr / 9)) { i ->
            r += (z.nextFloat() * 2 - 1 - r) * 0.35f
            ((m[i] * 1.5f * Math.exp(-i / (sr * 0.013)) + r * 9000 * Math.exp(-i / (sr * 0.007)))).toInt().coerceIn(-32767, 32767).toShort() }
    }

    /** La grabación que le toca a cada cuerda (las secas se arman una sola vez y se guardan en [secas]). */
    fun datos(s: Son, sr: Int, secas: HashMap<Int, ShortArray>, muestra: (Int) -> ShortArray?): ShortArray? =
        if (!s.mute) muestra(s.midi) else secas[s.midi] ?: muestra(s.midi)?.let { seca(it, sr) }?.also { secas[s.midi] = it }

    /** Cuando suenan muchas cuerdas a la vez, redondea en vez de cortar (sin distorsión). */
    fun suave(x: Float): Float { val a = abs(x); return if (a <= 0.7f) x else (if (x < 0) -1 else 1) * (0.7f + 0.299f * tanh((a - 0.7f) / 0.299f)) }

    /**
     * Arma el sonido de toda la tablatura. [velocidad] 1.0 = normal, 0.5 = a la mitad (el tono no cambia).
     * Con cuenta de entrada (1-2-3-4) empieza [cuenta] pulsos antes del primer golpe.
     */
    fun mezclar(golpes: List<Tablatura.GolpeVista>, velocidad: Double, cuenta: Int, pulso: Double, sr: Int,
                clic: (Boolean) -> FloatArray, muestra: (Int) -> ShortArray?): ShortArray {
        if (golpes.isEmpty()) return ShortArray(0)
        val t0 = golpes.first().t - cuenta * pulso
        val total = ((golpes.last().t - t0) / velocidad * sr).toInt() + sr * 3
        val mezcla = FloatArray(total)
        for (k in 0 until cuenta) {
            val ini = (k * pulso / velocidad * sr).toInt(); val c = clic(k == 0)
            for (i in c.indices) if (ini + i < total) mezcla[ini + i] += c[i]
        }
        val secas = HashMap<Int, ShortArray>()
        for (gs in golpes.groupBy { it.voz }.values) for (s in plan(gs, t0, velocidad, Tablatura::alAire)) {   // cada guitarra tiene sus 6 cuerdas
            val m = datos(s, sr, secas, muestra) ?: continue
            val ini = (s.ini * sr).toInt(); val ap = (s.apaga * sr).toInt()
            val largo = largo(s, m.size, sr)
            val vol = s.fuerza * 0.45f / 32768f
            for (i in 0 until min(largo, total - ini)) {
                var v = m[i] * vol
                if (largo < m.size && i > largo - ap) v *= (largo - i).toFloat() / ap
                mezcla[ini + i] += v
            }
        }
        return ShortArray(total) { (suave(mezcla[it]) * 32767).toInt().toShort() }
    }

    /** Cuántas muestras suena: si la cuerda se vuelve a tocar, termina justo ahí; si solo se apaga, se desvanece desde ahí. */
    fun largo(s: Son, hay: Int, sr: Int): Int {
        if (s.fin == Double.MAX_VALUE) return hay
        return min(hay, ((s.fin - s.ini + if (s.apaga > 0.02) s.apaga else 0.0) * sr).toInt().coerceAtLeast(0))
    }

    /** Notas sueltas (al tocar un número o un acorde): de la grave a la aguda, barriendo. */
    fun juntas(ms: List<ShortArray>, sr: Int): ShortArray {
        if (ms.isEmpty()) return ShortArray(0)
        val o = orden(ms.indices.toList(), false, 1.0)
        val out = FloatArray(o.maxOf { (i, d, _) -> ms[i].size + (d * sr).toInt() })
        for ((i, d, f) in o) { val a = (d * sr).toInt(); val m = ms[i]; for (k in m.indices) out[a + k] += m[k] / 32768f * f * 0.6f }
        return ShortArray(out.size) { (suave(out[it]) * 32767).toInt().toShort() }
    }
}
