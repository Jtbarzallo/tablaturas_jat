import ec.jat.tablaturas.*
import java.io.File
import java.nio.*
/** Rasgueo: saca el ritmo de la grabación, llena los silencios y hace los demos. Uso: carpeta de assets [carpeta de demos] */
val AM = Acompanar.forma(21).cuerdas; val GG = Acompanar.forma(7).cuerdas; val FF = Acompanar.forma(5).cuerdas; val EE = Acompanar.forma(4).cuerdas; val CC = Acompanar.forma(0).cuerdas
fun si(b: Boolean, t: String) { println((if (b) "OK  " else "MAL ") + t); if (!b) System.exit(1) }
fun main(a: Array<String>) {
    val z = java.util.Random(9); val ac = listOf(AM, GG, FF, EE)
    // canción inventada: 12 compases con mano humana (±15 ms), golpes que el oído pierde (6 %) y otros que inventa (3 %)
    fun graba(p: String, paso: Double, comp: Int = 16, pierde: Double = .06): List<Tablatura.GolpeVista> { val q = Ritmo.cuerpo(p); val o = ArrayList<Tablatura.GolpeVista>(); val x = paso * (1 + z.nextGaussian() * .01)
        for (c in 0 until comp) for (i in q.indices) { val h = q[i] != '-'; if (if (h) z.nextDouble() > pierde else z.nextDouble() < .03) o.add(Tablatura.GolpeVista((c * q.length + i) * x + z.nextGaussian() * .015 * (if (paso < .2) .5 else 1.0) + 5, 0, ac[c / 2 % 4])) }
        return o.sortedBy { it.t } }
    var bien = 0; var n = 0
    for (p in listOf("a-a-a-a-", "asasasas", "a-as-sas", "a-asas", "2a-as-sas", "2as-sasas", "2asas-sas")) for (paso in if (p[0] == '2') listOf(.13, .16) else listOf(.26, .33, .42)) repeat(10) {
        val r = Ritmo.deLaCancion(graba(p, paso)); n++
        val d = Ritmo.cuerpo(p); fun golpea(s: String) = s.map { it != '-' }
        // «a-a-a-a-» visto en casillas dobles es el mismo ritmo: se compara tocándolo
        val ok = r != null && run { val f = (paso / r.paso); val k = Math.round(f).toInt(); val b = Ritmo.cuerpo(r.pasos); if (k == 0) { val g = Math.round(r.paso / paso).toInt(); (0 until 48).all { i -> golpea(d)[i % d.length] == (i % g == 0 && golpea(b)[i / g % b.length]) } } else (0 until 48).all { i -> golpea(b)[i % b.length] == (i % k == 0 && golpea(d)[i / k % d.length]) } }
        if (ok) bien++ else if (a.size > 2) println("  $p $paso → ${r?.pasos} ${r?.paso} ${r?.claro}") }
    si(bien >= n * .9, "saca el ritmo de la grabación: $bien de $n")
    val azar = (0 until 40).count { Ritmo.deLaCancion(List(120) { k -> Tablatura.GolpeVista(k * .35 + z.nextDouble() * .3, 0, ac[z.nextInt(4)]) }.sortedBy { it.t }) != null }; si(azar <= 6, "si no hay un ritmo claro, no lo inventa ($azar de 40)")
    si(Ritmo.deLaCancion(graba("a-a-a-a-", .35))!!.let { Ritmo.cuerpo(it.pasos).length == 8 && Ritmo.parecido(it)?.nombre == "Solo abajo" }, "todo abajo no es ranchera"); si(Ritmo.parecido(Ritmo.deLaCancion(graba("a-asas", .3))!!)?.nombre == "Vals", "reconoce el vals")
    // punteo con silencios: suena 2 compases, calla 2
    val mel = listOf(5 to 0, 5 to 1, 5 to 3, 5 to 0, 4 to 3, 4 to 1, 4 to 0, 3 to 2); val paso = .3
    val tr = (0 until 8).map { Acompanar.Tramo(it * 2.4, (it + 1) * 2.4, listOf(21, 7, 5, 4)[it % 4]) }
    val sola = (0 until 8).filter { it % 4 < 2 }.flatMap { c -> mel.mapIndexed { i, (cu, t) -> Tablatura.GolpeVista(c * 2.4 + i * paso, 0, mapOf(cu to t)) } }
    for (p in Ritmo.LISTA) { val r = Ritmo.rellenar(sola, tr, p.pasos, .6); val nue = r.filter { it !in sola }
        if (!(r.containsAll(sola) && nue.size >= 8 && r.zipWithNext().all { it.first.t <= it.second.t } && nue.all { x -> sola.none { Math.abs(it.t - x.t) < .11 } })) si(false, "relleno ${p.nombre}")
        val hueco = r.map { it.t }.zipWithNext { x, y -> y - x }.max(); if (hueco > 1.25) si(false, "${p.nombre}: queda un silencio de $hueco s")
        for (x in nue) if (x.mano != 'b') { val c = tr.last { it.t <= x.t + Ritmo.pasoDe(p.pasos) / 2 + .001 }; if (!x.cuerdas.all { (k, v) -> Acompanar.forma(c.ac).cuerdas[k] == v }) si(false, "${p.nombre}: acorde equivocado en ${x.t}") } }
    si(true, "llena los silencios con los ${Ritmo.LISTA.size} ritmos, sin tocar el punteo y con el acorde correcto")
    for (p in Ritmo.LISTA) { val s = Ritmo.poner("t\n", p.pasos); if (Ritmo.leer(s) != p.pasos) si(false, "guardar ${p.nombre}") }; si(Ritmo.silencios(Ritmo.ponerSilencios("t\nx\n", false)) == false, "se guarda")
    // ---- sonido
    val c = HashMap<Int, ShortArray>(); var tipo = "nylon"
    fun m(x: Int): ShortArray? = if (x !in 38..84) null else c.getOrPut(x + if (tipo == "nylon") 0 else 500) { File("${a[0]}/$tipo/$x.pcm").let { f -> if (!f.exists()) return null; f.readBytes() }.let { b -> Toque.recortar(ShortArray(b.size / 2).also { ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(it) }, 22050) } }
    fun suena(g: List<Tablatura.GolpeVista>) = Toque.mezclar(g, 1.0, 0, .6, 22050, { FloatArray(1) }, ::m)
    fun wav(n: String, g: List<Tablatura.GolpeVista>) { val x = suena(g); val pico = x.maxOf { Math.abs(it.toInt()) }; si(pico in 3000..32767 && x.count { Math.abs(it.toInt()) > 32600 } < 50, "$n sin distorsión ($pico)")
        if (a.size > 1) { val b = ByteBuffer.allocate(44 + x.size * 2).order(ByteOrder.LITTLE_ENDIAN); b.put("RIFF".toByteArray()).putInt(36 + x.size * 2).put("WAVEfmt ".toByteArray()).putInt(16).putShort(1).putShort(1).putInt(22050).putInt(44100).putShort(2).putShort(16).put("data".toByteArray()).putInt(x.size * 2); x.forEach { b.putShort(it) }; File(a[1], "$n.wav").writeBytes(b.array()) } }
    fun canta(p: String, u: Double): List<Tablatura.GolpeVista> { val q = Ritmo.cuerpo(p); val por = if (q.length <= 8 && Ritmo.rapido(p)) 2 else 1; return Ritmo.caminar((0 until 4).flatMap { k -> Ritmo.practica(ac[k], p, por, u).map { it.copy(t = it.t + k * por * q.length * u) } } + Ritmo.practica(AM, "a---", 1, u).map { it.copy(t = it.t + 4 * por * q.length * u) }) }
    val t0 = System.nanoTime()
    wav("rumba", canta("2AsaSxsAs", .145)); wav("rasgueado", canta("2R-aSxsAs", .145)); wav("buleria", canta("RsaAsaAsAsAs", .2)); wav("balada", canta("a-as-sas", .36)); wav("bolero", canta("B-asC-as", .33)); wav("silencio_antes", sola)
    wav("silencio_despues", Ritmo.rellenar(sola, tr, "a-as-sas", .6)); wav("silencio_rumba", Ritmo.rellenar(sola, tr, "2AsaSxsAs", .6)); tipo = "acero"; wav("ranchera", canta("B-a-a-C-a-a-", .24)); wav("rock", canta("2A-a-XsaS-sa-XsaS", .135)); wav("piano", canta("2B-a-A-asC-asA-as", .19))
    tipo = "nylon"; val sin = "a-as-sas"; val con = Ritmo.ponerPulgar(sin); si(con == "B-asCsas", "pulgar: $con"); wav("pulgar_antes", canta(sin, .33)); wav("pulgar", canta(con, .33))
    for (p in Ritmo.LISTA) { val x = Ritmo.ponerPulgar(p.pasos); si(Ritmo.valido(x) && Ritmo.leer(Ritmo.poner("t\n", x)) == x, "pulgar en ${p.nombre}") }
    val cam = canta(con, .33).filter { it.mano == 'b' }.map { Tablatura.alAire(it.cuerdas.keys.first()) + it.cuerdas.values.first() }; println("bajos: $cam"); si(cam.size > 8 && cam.all { it in 40..55 }, "el bajo camina de un acorde a otro, en las cuerdas gruesas")
    val e = Runtime.getRuntime().let { it.gc(); (it.totalMemory() - it.freeMemory()) / 1000000 }; println("sonidos en ${(System.nanoTime() - t0) / 1000000} ms, $e MB"); println("TODO BIEN")
}
