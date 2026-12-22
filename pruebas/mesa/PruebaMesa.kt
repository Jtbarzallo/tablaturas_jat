import ec.jat.tablaturas.*
import java.io.*
import java.nio.*
import kotlin.random.Random

var fallas = 0
fun ok(b: Boolean, q: String) { if (!b) { fallas++; if (fallas < 25) println("FALLA: $q") } }

/** Arma un MIDI: (nombre, programa, notas (tick, duración, tono)), 480 por negra. */
fun midi(ps: List<Triple<String, Int, List<IntArray>>>): ByteArray {
    val o = ByteArrayOutputStream(); val d = DataOutputStream(o)
    d.writeBytes("MThd"); d.writeInt(6); d.writeShort(1); d.writeShort(ps.size); d.writeShort(480)
    for ((i, p) in ps.withIndex()) {
        val b = ByteArrayOutputStream(); val canal = if (i % 15 >= 9) i % 15 + 1 else i % 15
        fun vlq(v: Int) { for (k in 3 downTo 1) if (v shr (7 * k) > 0) b.write((v shr (7 * k) and 0x7F) or 0x80); b.write(v and 0x7F) }
        b.write(0); b.write(0xFF); b.write(3); vlq(p.first.length); b.write(p.first.toByteArray(Charsets.ISO_8859_1))
        b.write(0); b.write(0xC0 + canal); b.write(p.second)
        var t = 0
        for ((tt, on, n) in p.third.flatMap { listOf(Triple(it[0], 1, it[2]), Triple(it[0] + it[1], 0, it[2])) }.sortedWith(compareBy({ it.first }, { it.second }))) {
            vlq(tt - t); t = tt; b.write((if (on == 1) 0x90 else 0x80) + canal); b.write(n); b.write(if (on == 1) 90 else 0)
        }
        d.writeBytes("MTrk"); d.writeInt(b.size()); o.write(b.toByteArray())
    }
    return o.toByteArray()
}

fun main(a: Array<String>) {
    val az = Random(3); val ac = listOf(listOf(45, 52, 57, 60, 64), listOf(41, 48, 53, 57, 60), listOf(48, 52, 55, 60, 64), listOf(43, 50, 55, 59, 62))
    // una canción como la de Jorge: 100 compases, 13 pistas, la voz calla en el solo; tiempos un poco corridos (tocado por una persona)
    fun h() = az.nextInt(0, 25)
    val esc = intArrayOf(57, 59, 60, 62, 64, 65, 67, 69, 71, 72)
    val voz = ArrayList<IntArray>(); val solo = ArrayList<IntArray>(); val bajo = ArrayList<IntArray>(); val rit = ArrayList<IntArray>(); val piano = ArrayList<IntArray>(); val saxo = ArrayList<IntArray>()
    for (c in 0 until 100) { val x = c * 1920 + 480; val cu = ac[c % 4]
        for (n in 0 until 8) for (m in cu) rit.add(intArrayOf(x + n * 240 + h(), 200, m))
        for (n in 0 until 4) bajo.add(intArrayOf(x + n * 480 + h(), 400, cu[0] - 12))
        for (m in cu.drop(2)) piano.add(intArrayOf(x + h(), 1800, m + 12))
        if (c in 40..55) for (n in 0 until 12) solo.add(intArrayOf(x + n * 160, 150, esc[az.nextInt(10)] + 12))
        else if (c % 8 != 7) for (n in 0 until 4) voz.add(intArrayOf(x + n * 480 + h(), 420, esc[az.nextInt(10)]))
        if (c % 8 == 7) for (n in 0 until 4) saxo.add(intArrayOf(x + n * 480, 400, esc[az.nextInt(10)] + 24))
    }
    val bytes = midi(listOf(Triple("Guitarra", 25, rit), Triple("Guitarra solo", 27, solo), Triple("Guitarra solo", 27, solo), Triple("Coros", 52, piano.map { intArrayOf(it[0], it[1], it[2]) }.filterIndexed { i, _ -> i % 2 == 0 }),
        Triple("Si te vas voz", 53, voz), Triple("Piano", 0, piano), Triple("Bajo", 33, bajo), Triple("Saxo", 65, saxo), Triple("Trompeta", 56, saxo), Triple("Brass", 61, saxo), Triple("Bajo picked", 34, bajo.take(10)), Triple("Cuerda", 48, piano)))
    val r = Importar.leer(bytes, "x.mid"); val ps = r.pistas
    ok(ps.size == 12, "pistas ${ps.size}")
    val rep = Mesa.repetidas(ps); println("repetidas " + rep.toList())
    ok(rep[2] == 1 && rep[8] == 7 && rep[9] == 7 && rep.count { it >= 0 } == 4, "repetidas")
    val mel = Mesa.melodia(ps); ok(ps[mel].nombre == "Si te vas voz", "melodía ${ps[mel].nombre}")
    ok(ps[Mesa.melodia(ps, listOf(0, 1, 6))].nombre == "Guitarra solo", "melodía sin voz")
    ok(Mesa.melodia(ps, emptyList()) == -1, "nadie")
    println(ps.map { it.nombre + " " + Mesa.cabe(it) + "%" })
    ok(Mesa.cabe(ps[6]) < 60 && Mesa.cabe(ps[mel]) == 100, "cabe")

    fun final(cuales: List<Int>, m: Int, q: String) {
        val sel = cuales.map { ps[it] }
        val ns = Mesa.juntar(sel, cuales.indexOf(m))
        ok(ns.zipWithNext().all { it.first.t <= it.second.t }, "$q orden")
        for (niv in Arreglo.Nivel.values()) {
            val t0 = System.nanoTime(); val x = Arreglo.arreglar(ns, niv, true); ok(x.tono == 0 && !x.sextaRe, "tono"); val ms = (System.nanoTime() - t0) / 1000000
            val al = Tablatura.AFINACION.copyOf().also { if (x.sextaRe) it[0] = 38 }
            for (g in x.golpes) { val f = g.cuerdas.values.filter { it > 0 }
                ok(g.cuerdas.isNotEmpty() && f.all { it in 1..13 } && (f.isEmpty() || f.max() - f.min() <= 4), "$q $niv mano ${g.cuerdas}") }
            // cada nota de la melodía elegida suena, y es la de arriba
            var bien = 0; val mn = Mesa.notasDe(ps[m]).groupBy { Math.round(it.t * 4) }.map { e -> e.value.maxByOrNull { it.midi }!! }   // la de arriba de cada golpe
            for (n in mn) { val g = x.golpes.minByOrNull { Math.abs(it.t - n.t) }!!
                if (Math.abs(g.t - n.t) <= 0.051 && (g.cuerdas.maxOf { (c, tr) -> al[c] + tr } - n.midi - x.tono).mod(12) == 0) bien++ }
            println("$q $niv: ${ns.size} → ${x.golpes.sumOf { it.cuerdas.size }} notas, melodía $bien/${mn.size}, $ms ms ${x.resumen()}")
            ok(bien == mn.size, "$q $niv melodía $bien/${mn.size}")
            if (1 in cuales && m != 1) { val s = solo.map { it[0] / 960.0 }; val hay = s.count { t -> x.golpes.any { Math.abs(it.t - t) < 0.051 } }; ok(hay == s.size, "$q $niv solo en el hueco $hay/${s.size}") }
            val txt = Tablatura.texto("x", Tablatura.bloquesDe(x.golpes, 34, x.sextaRe), "o", 120.0, re = x.sextaRe)
            ok(Tablatura.leer(txt).flatMap { it.golpes }.map { it.cuerdas to it.nota } == x.golpes.map { it.cuerdas to it.nota }, "$q $niv guardar")
        }
    }
    final(listOf(0, 1, 4), 4, "voz+solo+guitarra")
    final(listOf(1, 4, 6), 4, "voz+solo+bajo")
    final(ps.indices.toList(), 4, "todas")
    final(listOf(0, 6), 0, "guitarra+bajo")
    ok(Mesa.juntar(listOf(ps[0]), 5).isEmpty(), "sin melodía")
    // pistas con trastes (Guitar Pro), sin notas sueltas
    val conTr = listOf(Importar.Pista("A", ps[1].golpes, true), Importar.Pista("B", ps[6].golpes, true))
    ok(Arreglo.arreglar(Mesa.juntar(conTr, 0), Arreglo.Nivel.MEDIO).golpes.size >= ps[1].golpes.size, "con trastes")

    // ---- mezclador, con las grabaciones de verdad
    val cache = HashMap<Int, ShortArray?>()
    fun muestra(m: Int): ShortArray? { var x = m; while (x > 84) x -= 12; while (x < 40) x += 12; return cache.getOrPut(x) { File("${a[0]}/acero/$x.pcm").readBytes().let { b -> ShortArray(b.size / 2).also { ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(it) } } } }
    val gs = ps.map { it.golpes }
    fun rms(x: List<Short>) = Math.sqrt(x.sumOf { it.toDouble() * it } / x.size.coerceAtLeast(1))
    fun corre(desde: Double, suena: (Int, Int) -> Boolean): ShortArray { val m = Mezclador(gs, desde, 22050) { muestra(it) }; val b = ShortArray(1024); val o = ArrayList<Short>(); var k = 0
        while (m.llenar(b) { v -> suena(k, v) }) { o.addAll(b.asList()); k++ }; return o.toShortArray() }
    val t0 = System.nanoTime(); val todo = corre(0.0) { _, _ -> true }; println("mezclar ${todo.size / 22050} s de 12 pistas: ${(System.nanoTime() - t0) / 1000000} ms")
    ok(todo.count { Math.abs(it.toInt()) >= 32767 } < todo.size / 10000, "distorsión ${todo.count { Math.abs(it.toInt()) >= 32767 }}")
    ok(corre(0.0) { _, _ -> false }.all { it.toInt() == 0 }, "todo en silencio")
    val s = corre(0.0) { k, _ -> k < 200 }; ok(rms(s.slice(100 * 1024 until 200 * 1024)) > 300 && s.drop(201 * 1024).all { it.toInt() == 0 }, "silenciar al instante")
    val v = corre(0.0) { k, _ -> k >= 200 }; ok(rms(v.slice(200 * 1024 until 202 * 1024)) > 100, "volver a sonar al instante (sigue la nota que ya venía)")
    // igual que la mezcla de siempre con una sola pista
    val uno = corre(ps[1].golpes[0].t) { _, p -> p == 1 }; ok(rms(uno.toList()) > 100, "una sola pista")
    ok(Math.abs(corre(150.0) { _, _ -> true }.size - (todo.size - 150 * 22050)) < 22050, "empezar en la mitad")
    println(if (fallas == 0) "TODO BIEN" else "$fallas FALLAS")
}
