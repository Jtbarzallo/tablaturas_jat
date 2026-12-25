import ec.jat.tablaturas.*
import java.io.File
import java.nio.*

/** Punteo y rasgueo: orden, tiempos, volumen y casos raros. Uso: java -cp p.jar PruebaToqueKt android/app/src/main/assets [carpeta para los .wav] */
var malas = 0
fun rev(b: Boolean, t: String) { println((if (b) "OK  " else "MAL ") + t); if (!b) malas++ }
fun g(t: Double, vararg c: Pair<Int, Int>, voz: Int = 0) = Tablatura.GolpeVista(t, 0, mapOf(*c), voz)
fun wav(f: File, d: ShortArray) { val b = ByteBuffer.allocate(44 + d.size * 2).order(ByteOrder.LITTLE_ENDIAN)
    b.put("RIFF".toByteArray()).putInt(36 + d.size * 2).put("WAVEfmt ".toByteArray()).putInt(16).putShort(1).putShort(1).putInt(22050).putInt(44100).putShort(2).putShort(16).put("data".toByteArray()).putInt(d.size * 2)
    d.forEach { b.putShort(it) }; f.writeBytes(b.array()) }

fun main(a: Array<String>) {
    mainRitmo()
    val SR = 22050; val alAire = Tablatura::alAire
    fun banco(tipo: String): (Int) -> ShortArray? { val c = HashMap<Int, ShortArray?>(); return { m -> var x = m; while (x > 84) x -= 12; while (x < 40) x += 12
        c.getOrPut(x) { File("${a[0]}/$tipo/$x.pcm").readBytes().let { b -> Toque.recortar(ShortArray(b.size / 2).also { ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(it) }, SR) } } } }
    val clic = { _: Boolean -> FloatArray(100) }
    val lam = arrayOf(1 to 0, 2 to 2, 3 to 2, 4 to 1, 5 to 0); val mi = arrayOf(0 to 0, 1 to 2, 2 to 2, 3 to 1, 4 to 0, 5 to 0)
    // qué es cada golpe
    rev(Toque.tipo(listOf(4)) == Toque.Tipo.PUNTEO, "una nota = punteo")
    rev(Toque.tipo(listOf(5, 4, 2)) == Toque.Tipo.PELLIZCO, "bajo + 2 agudas (0:52 de Jorge) = dedos")
    rev(Toque.tipo(lam.map { it.first }) == Toque.Tipo.RASGUEO, "La menor completo = rasgueo")
    // rasgueo: una cuerda tras otra, abajo y luego arriba
    val r = Toque.plan(listOf(g(0.0, *mi), g(0.25, *mi), g(0.5, *mi), g(2.0, *mi)), 0.0, 1.0, alAire).chunked(6)
    rev(r[0].map { it.cuerda } == (0..5).toList() && r[1].map { it.cuerda } == (5 downTo 0).toList() && r[2][0].cuerda == 0 && r[3][0].cuerda == 0, "abajo, arriba, abajo, y tras la pausa abajo")
    rev(r.all { x -> x.zipWithNext().all { it.second.ini - it.first.ini in 0.012..0.018 } }, "cuerdas separadas 13–17 ms")
    rev(Toque.plan(listOf(g(0.0, 4 to 1), g(0.2, 4 to 3)), 0.0, 1.0, alAire).map { it.ini } == listOf(0.0, 0.2), "el punteo cae exacto en su tiempo")
    // al apagar
    val p = Toque.plan(listOf(g(0.0, 1 to 0), g(0.2, 3 to 2), g(0.4, 4 to 1), g(0.6, 5 to 12)), 0.0, 1.0, alAire)
    rev(p[0].fin == Double.MAX_VALUE && p[1].fin == 0.6 && p[2].fin == 0.6, "arpegio: siguen sonando; se apagan cuando la mano se va lejos")
    // sonido: el rasgueo ya no pega todo junto; no distorsiona
    val m = banco("nylon")
    val antes = ShortArray(SR).also { d -> val z = FloatArray(SR); for ((c, t) in mi) { val s = m(alAire(c) + t)!!; for (i in z.indices) z[i] += s[i] / 32768f * .45f }; for (i in z.indices) d[i] = (z[i].coerceIn(-1f, 1f) * 32767).toInt().toShort() }
    val ahora = Toque.mezclar(listOf(g(0.0, *mi)), 1.0, 0, .6, SR, clic, m)
    fun tope(d: ShortArray) = d.count { Math.abs(it.toInt()) >= 32766 }
    println("muestras recortadas (distorsión): antes ${tope(antes)}, ahora ${tope(ahora)}"); rev(tope(ahora) == 0, "sin distorsión")
    // casos raros
    val z = java.util.Random(7)
    for (v in listOf(.5, 1.0)) { var t = 0.0; val gs = List(3000) { t += if (it % 9 == 0) 0.0 else z.nextDouble() * .3; g(t, *(0..5).shuffled(z).take(z.nextInt(7)).map { c -> c to z.nextInt(20) }.toTypedArray(), voz = z.nextInt(2)) }
        val s = Toque.plan(gs.filter { it.voz == 0 }, 0.0, v, alAire); rev(s.all { it.fin >= it.ini - .1 && it.ini >= 0 }, "azar $v: tiempos sanos")
        val q = System.nanoTime(); val d = Toque.mezclar(gs, v, 4, .6, SR, clic, m); println("3000 golpes, ${d.size / SR} s de música en ${(System.nanoTime() - q) / 1000000} ms"); rev(tope(d) == 0, "azar $v: sin distorsión") }
    rev(Toque.mezclar(emptyList(), 1.0, 0, .6, SR, clic, m).isEmpty() && Toque.juntas(emptyList(), SR).isEmpty(), "vacío")
    // para oír: el renglón 0:52 y unos rasgueos
    if (a.size > 1) { val r = ArrayList<Tablatura.GolpeVista>(); listOf("asasasas", "a-as-sas", "a-xsa-xs").forEachIndexed { i, q -> Ritmo.practica(mapOf(*lam), q, 2).forEach { r += it.copy(t = it.t + i * 6.0) } }
        wav(File(a[1], "ritmos.wav"), Toque.mezclar(r, 1.0, 0, .6, SR, clic, m)); rev(tope(Toque.mezclar(r, 1.0, 0, .6, SR, clic, banco("acero"))) == 0, "mute y ritmos sin distorsión") }
    if (a.size > 1) { val d = .22; val L = listOf(listOf(5 to 0, 4 to 0, 2 to 2), listOf(3 to 2), listOf(3 to 1), listOf(3 to 2), listOf(4 to 0), listOf(4 to 1))
        val gs = ArrayList<Tablatura.GolpeVista>(); L.forEachIndexed { i, x -> gs += g(i * d, *x.toTypedArray()) }
        listOf(0.0, .5, .75, 1.25, 1.5).forEach { gs += g(2.0 + it, *lam) }; listOf(0.0, .5, .75, 1.25, 1.5).forEach { gs += g(4.0 + it, *mi) }
        for (t in listOf("nylon", "acero")) wav(File(a[1], "$t.wav"), Toque.mezclar(gs, 1.0, 0, .6, SR, clic, banco(t)))
        val b = banco("nylon"); val x = FloatArray(SR * 9); val fin = IntArray(6) { x.size }
        for (q in gs.reversed()) for ((c, tr) in q.cuerdas) { val i0 = (q.t * SR).toInt(); val s = b(alAire(c) + tr)!!; for (i in 0 until minOf(s.size, fin[c] - i0)) x[i0 + i] += s[i] / 32768f * .45f; fin[c] = i0 }
        wav(File(a[1], "antes.wav"), ShortArray(x.size) { (x[it].coerceIn(-1f, 1f) * 32767).toInt().toShort() }) }
    println(if (malas == 0) "TODO BIEN" else "$malas FALLAS")
}
