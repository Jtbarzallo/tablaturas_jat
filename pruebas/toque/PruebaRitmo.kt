import ec.jat.tablaturas.*
fun prueba(b: Boolean, t: String) { println((if (b) "OK  " else "MAL ") + t); if (!b) System.exit(1) }
fun mainRitmo() {
    val F = mapOf(0 to 2, 1 to 4, 2 to 4, 3 to 2, 4 to 2, 5 to 2); val A = mapOf(1 to 0, 2 to 2, 3 to 2, 4 to 2, 5 to 0)
    fun G(t: Double, c: Map<Int, Int> = F) = Tablatura.GolpeVista(t, 0, c)
    fun m(x: List<Tablatura.GolpeVista>) = x.map { it.mano ?: '.' }.joinToString("")
    prueba(m(Ritmo.auto(List(8) { G(it * .7) })) == "aaaaaaaa", "rasgueos lentos en cada tiempo: todos abajo")
    prueba(m(Ritmo.auto(List(8) { G(it * .3) })) == "asasasas", "seguidos: abajo y arriba")
    // balada a-as-sas con el pulso un poco corrido (mano humana)
    val z = java.util.Random(3); val b = (0 until 64).filter { "a-as-sas"[it % 8] != '-' }
    prueba(m(Ritmo.auto(b.map { G(it * .33 + z.nextGaussian() * .02) })) == b.map { "a-as-sas"[it % 8] }.joinToString(""), "deduce la balada ↓ ↓↑ ↑↓↑ de la grabación")
    // el renglón de Sting: un acorde cada 0,7 s
    val S = List(12) { G(83 + it * .7, if (it < 6) F else A) }; val r = Ritmo.aplicar(S, "a-as-sas")
    println("Sting: " + r.joinToString(" ") { "%.2f%s".format(it.t, it.mano) })
    prueba(m(r).startsWith("aassasaassas") && r.zipWithNext().all { it.second.t - it.first.t > .3 }, "Sting en balada")
    prueba(r.filter { it.t < 83 + 6 * .7 - .01 }.all { x -> x.cuerdas.all { F[it.key] == it.value } } && r.filter { it.t > 83 + 6 * .7 - .01 }.all { x -> x.cuerdas.all { A[it.key] == it.value } }, "el cambio de acorde no se mueve")
    prueba(r.filter { it.mano == 's' }.all { it.cuerdas.size == 4 && 0 !in it.cuerdas }, "al subir solo las delgadas")
    val P = listOf(G(0.0, mapOf(1 to 0)), G(.3, mapOf(3 to 2)), G(.6, mapOf(4 to 1))); prueba(Ritmo.aplicar(P, "asasasas") == P, "el punteo no se toca")
    for (q in 0 until 400) { var t = 0.0; val gs = List(z.nextInt(200) + 1) { t += z.nextDouble() * z.nextInt(5); Tablatura.GolpeVista(t, 0, (0..5).shuffled(z).take(1 + z.nextInt(6)).associateWith { z.nextInt(13) }, voz = z.nextInt(2)) }
        for (p in Ritmo.LISTA) for (bpm in listOf(null, 50.0, 200.0)) { val x = Ritmo.aplicar(gs, p.pasos, bpm); if (x.zipWithNext().any { it.first.t > it.second.t } || x.any { it.cuerdas.isEmpty() } || x.size > 40 * gs.size) prueba(false, "azar $q ${p.nombre}")
            if (q < 20) { val v = Tablatura.bloquesJuntas(x, 34).flatMap { it.golpes }; if (v.size != x.size || v.count { it.mano != null } != x.count { it.mano != null }) prueba(false, "dibujo $q") } } }
    prueba(true, "6000 canciones al azar")
    val txt = Tablatura.texto("x", Tablatura.bloquesDe(S), "o", 90.0); val con = Ritmo.poner(txt, "a-xsa-xs")
    prueba(Ritmo.leer(con) == "a-xsa-xs" && Ritmo.poner(con, null) == txt && Tablatura.leer(con) == Tablatura.leer(txt) && Tablatura.ritmo(con) == 90.0, "se guarda, se lee y se quita sin dañar la tablatura")
}
