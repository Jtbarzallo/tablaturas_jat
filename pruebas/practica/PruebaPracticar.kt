import ec.jat.tablaturas.*
import ec.jat.tablaturas.Tablatura.GolpeVista
import java.util.Random

fun main() {
    var mal = 0; fun ok(b: Boolean, t: String) { if (!b) mal++; println((if (b) "OK  " else "MAL ") + t) }
    // «¿Lo ves?», copiado de la captura de Jorge (0:25 a 0:35)
    val s = listOf("3:5", "1:5 0:3", "3:0 0:3", "3b:0", "3b:2", "3b:0", "3:2 0:0", "3b:1", "2:2 0:0", "3b:2", "3:2 2:0", "3:0", "2:3", "0:5", "3:3", "3:2", "3:0", "3:3", "3b:2", "3b:0", "0:3", "3:0 0:3", "3:2", "3:2", "3b:4 0:0", "4:1", "4:3", "0:0", "3:0 2:2", "3:3", "3:2", "0:1 3:0", "3:3 2:5", "3b:2", "3b:0")
    // en esta lista 3b = 3ª cuerda (Sol), 3 = 4ª (Re), 2 y 1 = 5ª (La), 4 = 2ª (Si), 0 = 6ª (Mi)
    val cu = mapOf("3b" to 3, "3" to 2, "2" to 1, "1" to 1, "4" to 4, "0" to 0)
    val lo = s.mapIndexed { i, x -> GolpeVista(25 + i * .29, 0, x.split(' ').associate { q -> cu[q.substringBefore(':')]!! to q.substringAfter(':').toInt() }) }
    val ps = Practicar.partes(lo); for (p in ps) println("parte ${p.de} a ${p.a}: " + p.posturas.joinToString { it.clave + " (" + (it.acorde?.simbolo ?: "-") + ") dedos " + it.dedos } + " orden ${p.orden}")
    ok(ps.flatMap { it.golpes }.size == lo.size, "no se pierde ninguna nota"); ok(ps.all { p -> p.posturas.isNotEmpty() && p.orden.all { it in p.posturas.indices } }, "cada parte tiene sus posturas")
    val e = Practicar.escalas(lo, ps); ok(e[0].parte >= 90, "la escala de «¿Lo ves?» tiene casi todas sus notas"); println("escalas: " + e.joinToString { it.nombre + " ${it.parte} % " + it.dichas() }); for (x in Practicar.dibujo(e[0], lo)) print("${6 - x.cuerda}ª/${x.traste}(${x.dedo}) "); println()
    // escalas conocidas
    val r = Random(5); val NOM = listOf(intArrayOf(0, 2, 4, 5, 7, 9, 11) to 0, intArrayOf(0, 2, 3, 5, 7, 8, 10) to 1); var b = 0; var n = 0; var misma = 0
    fun pos(m: Int): Pair<Int, Int> = (5 downTo 0).first { Tablatura.AFINACION[it] <= m }.let { it to m - Tablatura.AFINACION[it] }
    for (raiz in 0..11) for ((iv, mo) in NOM) { n++; var t = 0.0; val gs = ArrayList<GolpeVista>(); val gr = if (mo == 0) listOf(0, 3, 4, 0) else listOf(0, 5, 3, 0)
        repeat(4) { for (g in gr) { val ac = listOf(0, 2, 4).map { raiz + iv[(g + it) % 7] }; repeat(4) { q -> val mel = 64 + ((if (r.nextInt(3) > 0) ac[r.nextInt(3)] else raiz + iv[r.nextInt(7)]) + 8) % 12; val c = HashMap<Int, Int>(); pos(mel).let { c[it.first] = it.second }; if (q == 0) pos(40 + (ac[0] - 4 + 24) % 12).let { c[it.first] = it.second }; gs.add(GolpeVista(t, 0, c)); t += .4 } } }
        val x = Practicar.escalas(gs, Practicar.partes(gs))[0]; if (x.raiz == raiz && x.modo == mo) b++ else println("  $raiz/$mo -> ${x.nombre} ${x.parte}"); if (x.notas.toSet() == iv.map { (raiz + it) % 12 }.toSet()) misma++ }
    ok(b >= n * .9, "escala con su nombre exacto: $b de $n"); ok(misma >= n * .95, "las 7 notas correctas: $misma de $n")
    // dibujos: todas las notas seguidas, sin huecos, y la mano no se estira
    var bien = true; for (q in 0 until 48) for (z in listOf(0, 3, 5, 7)) { val es = Practicar.Escala(q % 12, q / 12, 100); val fl = List(20) { GolpeVista(it * .4, 0, mapOf(3 to z + it % 4)) }; val d = Practicar.dibujo(es, fl)
        val esp = (d.first().midi..d.last().midi).filter { it % 12 in es.notas }; if (d.map { it.midi } != esp) bien = false; val f = d.filter { it.traste > 0 }.map { it.traste }; if (f.max() - f.min() > 4) bien = false; if (Practicar.recorrido(d, es, false).let { it.size != 8 || it[0].midi % 12 != es.raiz || it[7].midi - it[0].midi != 12 }) bien = false }
    ok(bien, "los dibujos de las 48 escalas, sin huecos y con la mano quieta")
    // canciones al azar: la mano siempre alcanza y no se pierde nada
    bien = true; repeat(300) { var t = 0.0; val gs = List(20 + r.nextInt(300)) { t += .1 + r.nextDouble() * 1.5; val base = r.nextInt(9); GolpeVista(t, 0, (0..5).shuffled(r).take(1 + r.nextInt(5)).associateWith { if (r.nextInt(3) == 0) 0 else base + r.nextInt(4) }) }
        val p = Practicar.partes(gs); if (p.flatMap { it.golpes } != gs) bien = false; for (x in p) { if (x.orden.any { it !in x.posturas.indices }) bien = false; for (q in x.posturas) if (q.cuerdas.values.filter { it > 0 }.let { it.max() - it.min() > 4 }) bien = false }; Practicar.escalas(gs, p) }
    ok(bien, "300 canciones al azar: no se pierden notas y la mano alcanza")
    ok(Practicar.partes(emptyList()).isEmpty() && Practicar.escalas(emptyList(), emptyList()).isEmpty(), "canción vacía")
    val a = Practicar.Avance(hashSetOf("3.5.5.x.x.x", "x.0.2.2.1.0"), hashSetOf(0, 2), hashMapOf(1 to 3), hashMapOf("9-1" to 87), 340, 70); val tx = Practicar.poner(Practicar.poner("Título\nHecha por\n\n0:00\n", a), a); val l = Practicar.leer(tx.replace("\n", "\r\n"))
    ok(l.posturas == a.posturas && l.cambios == a.cambios && l.partes == a.partes && l.escalas == a.escalas && l.puntos == 340 && l.vel == 70 && tx.lines().size == 6, "el avance se guarda y se lee igual"); val v = Practicar.leer(Practicar.poner("T\n", Practicar.Avance())); ok(v.posturas.isEmpty() && v.escalas.isEmpty(), "avance vacío")
    ok(Practicar.racha(setOf(10, 9, 8, 6), 10) == 3 && Practicar.racha(setOf(9, 8), 10) == 2 && Practicar.racha(setOf(8), 10) == 0 && Practicar.racha(emptySet(), 10) == 0, "racha de días")
    ok(Practicar.velocidad(50, 90) == 60 && Practicar.velocidad(50, 60) == 50 && Practicar.velocidad(50, 20) == 40 && Practicar.velocidad(100, 99) == 100 && Practicar.velocidad(30, 0) == 30, "la velocidad sube, se queda o baja")
    ok(Practicar.dificiles(setOf(0, 5, 6, 19), 20) == listOf(0..1, 4..7, 18..19) && Practicar.dificiles(emptySet(), 5).isEmpty(), "junta lo difícil en pedacitos: " + Practicar.dificiles(setOf(0, 5, 6, 19), 20))
    println(if (mal == 0) "TODO BIEN" else "$mal MAL")
}
