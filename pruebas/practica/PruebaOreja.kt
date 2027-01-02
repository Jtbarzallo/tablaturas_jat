import ec.jat.tablaturas.Oreja
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Random

/** El oído de la práctica con grabaciones reales de guitarra, ruido de cuarto y cuerdas que siguen sonando. */
fun lee(f: File): FloatArray { val b = ByteBuffer.wrap(f.readBytes()).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer(); return FloatArray(b.remaining()) { b.get(it) / 32768f } }
fun main(a: Array<String>) {
    val r = Random(7); var mal = 0
    fun ok(b: Boolean, t: String) { if (!b) mal++; println((if (b) "OK  " else "MAL ") + t) }
    /** Toca [notas] juntas y devuelve lo que responde la oreja al pedir [pide]. [cola]: notas de antes que siguen vibrando. */
    fun prueba(g: String, notas: List<Int>, pide: List<Int>, cola: List<Int>, vol: Float, ruido: Float, chico: Boolean): Pair<Boolean?, Double> {
        val o = Oreja(); val x = FloatArray(Oreja.SR * 3)
        fun pon(m: Int, ini: Int, v: Float) { val s = lee(File(a[0], "$g/$m.pcm")); for (i in s.indices) if (ini + i < x.size) x[ini + i] += s[i] * v }
        for (m in cola) pon(m, Oreja.SR * 6 / 10, vol); notas.sorted().forEachIndexed { i, m -> pon(m, Oreja.SR * 3 / 2 + i * 260, vol) }
        if (chico) { var q = 0f; var p = 0f; val k = .96f; for (i in x.indices) { val y = k * (q + x[i] - p); p = x[i]; q = y; x[i] = y } }      // micrófono de celular: pocos graves
        for (i in x.indices) x[i] += (r.nextGaussian() * ruido).toFloat()
        var i = 0; while (i + Oreja.H <= x.size) { if (i in Oreja.SR * 13 / 10 until Oreja.SR * 13 / 10 + Oreja.H) o.poner(pide)
            val e = o.oir(ShortArray(Oreja.H) { (x[i + it] * 32767).toInt().coerceIn(-32768, 32767).toShort() }); i += Oreja.H
            if (e != null) return e.bien to (i - Oreja.SR * 1.5) / Oreja.SR }
        return null to 0.0
    }
    for (g in listOf("acero", "nylon")) for ((vol, ruido, chico) in listOf(Triple(1f, .0005f, false), Triple(.25f, .002f, true))) {
        val t = "$g ${if (chico) "bajito y con ruido" else "claro"}"
        var b = 0; var n = 0; var d = 0.0; val fallas = ArrayList<Int>(); for (m in 40..79) { n++; val (x, s) = prueba(g, listOf(m), listOf(m), emptyList(), vol, ruido, chico); if (x == true) { b++; d += s } else fallas.add(m) }
        ok(b >= n * .95, "$t: nota sola $b de $n, en ${"%.2f".format(d / b)} s  $fallas")
        b = 0; n = 0; for (m in 40..76) for (q in listOf(-12, -3, -2, -1, 1, 2, 3, 12)) if (m + q in 40..79) { n++; if (prueba(g, listOf(m + q), listOf(m), emptyList(), vol, ruido, chico).first == true) { b++; print(" $m<-${m + q}") } }; println()
        ok(b <= n * .03, "$t: nota equivocada que deja pasar $b de $n")
        b = 0; n = 0; repeat(60) { n++; val m = 45 + r.nextInt(30); val c = List(2) { 40 + r.nextInt(25) }.filter { it != m }; if (prueba(g, listOf(m), listOf(m), c, vol, ruido, chico).first == true) b++ }
        ok(b >= n * .85, "$t: nota con otras cuerdas vibrando $b de $n")
        b = 0; n = 0; repeat(60) { n++; val m = 45 + r.nextInt(30); val c = List(2) { 40 + r.nextInt(25) }; val q = m + listOf(-2, -1, 1, 2)[r.nextInt(4)]; if (prueba(g, listOf(q), listOf(m), c + m, vol, ruido, chico).first == true) b++ }
        ok(b <= n * .1, "$t: equivocada mientras la buena sigue vibrando, deja pasar $b de $n")
        val ac = listOf(listOf(43, 50), listOf(40, 50, 55), listOf(45, 52, 57, 60, 64), listOf(40, 47, 52, 56, 59, 64), listOf(50, 57, 62, 65), listOf(43, 47, 50, 55, 59, 67), listOf(45, 64), listOf(41, 57))
        b = ac.count { prueba(g, it, it, emptyList(), vol, ruido, chico).first == true }; ok(b >= 7, "$t: varias cuerdas juntas $b de ${ac.size}")
        b = 0; n = 0; for (x in ac) for (y in ac) if (x != y && x.count { it in y } < x.size * .5) { n++; if (prueba(g, y, x, emptyList(), vol, ruido, chico).first == true) b++ }; ok(b <= n * .15, "$t: otro acorde, deja pasar $b de $n")
    }
    var f = 0; repeat(20) { if (prueba("acero", emptyList(), listOf(55), emptyList(), 1f, .01f, false).first != null) f++ }; ok(f == 0, "solo ruido de cuarto: $f avisos falsos")
    // afinador: las seis cuerdas, afinadas y corridas a propósito
    for (g in listOf("acero", "nylon")) { var peor = 0.0; var oidas = 0
        for (m in listOf(38, 40, 45, 50, 55, 59, 64)) for (cent in listOf(-80, -30, -8, 0, 8, 30, 80)) { val s = lee(File(a[0], "$g/$m.pcm")); val k = Math.pow(2.0, cent / 1200.0); val o = Oreja(); val l = ArrayList<Double>(); var i = 0
            fun v(q: Int): Float { val x = q * k; val j = x.toInt(); return if (j + 1 < s.size) s[j] + (s[j + 1] - s[j]) * (x - j).toFloat() else 0f }
            while (i + Oreja.H < Oreja.SR) { o.oir(ShortArray(Oreja.H) { ((v(i + it) * .4f + r.nextGaussian().toFloat() * .001f) * 32767).toInt().toShort() }); i += Oreja.H; if (i > Oreja.SR / 2) o.tono()?.let { l.add(it) } }
            if (l.isNotEmpty()) { oidas++; val c = 1200 * Math.log(l.sorted()[l.size / 2] / (440 * Math.pow(2.0, (m - 69) / 12.0))) / Math.log(2.0) - cent; if (Math.abs(c) > Math.abs(peor)) peor = c } }
        ok(oidas == 49 && Math.abs(peor) < 20, "afinador $g: oye $oidas de 49, la mayor diferencia ${"%.1f".format(peor)} centésimas (incluye lo que traiga la grabación)") }
    println(if (mal == 0) "TODO BIEN" else "$mal MAL")
}
