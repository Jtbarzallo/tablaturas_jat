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
    // 🧭 la ruta: lo lento y abierto va antes que lo rápido y con cejillas
    fun cancion(paso: Double, formas: List<Map<Int, Int>>) = (0 until 160).map { i -> val f = formas[i / 8 % formas.size].entries.toList(); GolpeVista(i * paso, 0, if (i % 8 == 0) formas[i / 8 % formas.size] else mapOf(f[i % f.size].toPair())) }
    val am = mapOf(1 to 0, 2 to 2, 3 to 2, 4 to 1, 5 to 0); val e0 = mapOf(0 to 0, 1 to 2, 2 to 2, 3 to 0, 4 to 0, 5 to 0); val bar = (0..8).map { b -> mapOf(0 to b + 3, 1 to b + 5, 2 to b + 5, 3 to b + 3, 4 to b + 3, 5 to b + 3) }
    val ni = listOf(cancion(.8, listOf(am, e0)), cancion(.4, listOf(am, e0)), cancion(.4, bar), cancion(.13, bar)).map { Practicar.nivel(it, Practicar.partes(it)) }; ok(ni == ni.sorted() && ni.distinct().size == 4 && ni[0] < 34 && ni[3] > 55, "niveles en orden: $ni"); println("nivel de «¿Lo ves?»: ${Practicar.nivel(lo, ps)}")
    ok(Practicar.nombreDe("x.0.2.2.1.0", false) == "Am" && Practicar.nombreDe("3.5.x.x.x.x", false) == null && Practicar.nombreEscala("9-1") == "La menor" && Practicar.nombreEscala("x") == null, "nombres guardados")
    fun po(c: Map<Int, Int>) = Practicar.Postura(c, Leccion.dedos(listOf(GolpeVista(0.0, 0, c)))[0], null)
    val c0 = mapOf(1 to 3, 2 to 2, 3 to 0, 4 to 1, 5 to 0)
    val ta = Practicar.traslado(po(c0), po(am)); val tb = Practicar.traslado(po(bar[0]), po(bar[2])); val tc = Practicar.traslado(po(mapOf(0 to 3, 1 to 2, 5 to 3)), po(mapOf(3 to 2, 4 to 3))); println("${ta.consejo} | ${tb.consejo} | ${tc.consejo}"); ok(1 in ta.ancla && tb.ancla.isEmpty() && tb.guia.isNotEmpty(), "Do a La menor tiene ancla; la cejilla resbala")
    bien = true; for (q in 0 until 48) { val es = Practicar.Escala(q % 12, q / 12, 100); val x = Practicar.intercalado(Practicar.dibujo(es, lo), es); if (x.size != 20 || x.count { it.sitio == null } != 4) bien = false
        for (t in x) if (t.sitio == null) { val f = Acompanar.forma(t.acorde).cuerdas.map { (c, tr) -> (Tablatura.alAire(c) + tr) % 12 }; if (f.any { it !in es.notas }) { bien = false; println("  ${es.nombre}: ${Acompanar.letra(t.acorde)}") } } else if (t.sitio!!.midi % 12 !in es.notas) bien = false }
    ok(bien, "intercalado: en las 48 escalas, notas y acordes salen de la escala")
    val cu2 = Practicar.leer(Practicar.poner("T\n", Practicar.Avance(cuestan = hashMapOf("x.0.2.2.1.0" to 3)))); ok(cu2.cuestan == mapOf("x.0.2.2.1.0" to 3), "lo que cuesta se guarda"); ok(Practicar.leer("T\nEscalera de práctica: posturas ; cambios ; partes 1=2; escalas ; puntos 5; velocidad 70\n").partes == mapOf(0 to 2), "lee avances de antes")
    val pd = Practicar.partes(lo)[0]; val dd = Practicar.dedos(pd.golpes, pd.posturas); ok(pd.golpes.indices.all { i -> pd.posturas.none { p -> pd.golpes[i].cuerdas.all { p.cuerdas[it.key] == it.value } } || pd.posturas.any { p -> dd[i].all { p.dedos[it.key] == it.value } } }, "en la estrofa se usan los dedos de la postura")
    // lo que encontró el supervisor (2 ene 2027)
    fun di(c: String) = c.split('-').map { it.toInt() }.let { Practicar.Escala(it[0], it[1], 0) }
    ok(di("4-0").dichas() == listOf("Mi", "Fa sostenido", "Sol sostenido", "La", "Si", "Do sostenido", "Re sostenido") && di("9-2").dichas().last() == "Sol sostenido" && di("5-0").dichas()[3] == "Si bemol" && di("1-0").nombre == "Re bemol mayor", "nombres correctos: " + di("4-0").dichas())
    ok((0 until 48).all { q -> val es = Practicar.Escala(q % 12, q / 12, 0); es.dichas().map { it.substringBefore(' ') }.toSet().size == 7 }, "las 48 escalas, una letra por nota")
    Tablatura.sextaRe = true; ok((0 until 48).all { q -> listOf(0, 3, 5, 7).all { z -> val d = Practicar.dibujo(Practicar.Escala(q % 12, q / 12, 100), List(20) { GolpeVista(it * .4, 0, mapOf(3 to z + it % 4)) }); val f = d.map { it.traste }.filter { it > 0 }; f.max() - (if (f.max() <= 5) 1 else f.min()) <= 4 } }, "con la 6ª en Re, todo el dibujo se ve")
    ok((0 until 48).all { q -> val es = Practicar.Escala(q % 12, q / 12, 100); val c = Practicar.recorrido(Practicar.dibujo(es, lo), es, false); c.size == 8 && c[7].midi - c[0].midi == 12 && c.map { it.midi % 12 } == es.notas + es.raiz }, "con la 6ª en Re, las 48 escalas cortas completas y sin saltos")
    Tablatura.sextaRe = false
    val arp = List(200) { GolpeVista(it * .1, 0, mapOf(am.entries.toList()[it % 5].toPair())) }; ok(Practicar.partes(arp).all { it.golpes.size <= 45 }, "estrofas cortas: " + Practicar.partes(arp).map { it.golpes.size })
    val vj = Letra.poner(Letra.ponerCantos(Practicar.poner("Canción\nImportada\n\n0:00\ne|--1\n", a), listOf(Letra.Canto(1.0, 2.0))), listOf(Letra.Linea(1.0, "uno"), Letra.Linea(2.0, "dos"))); val nv = Practicar.heredar(vj, "Canción\nImportada\n\n0:00\ne|--1\n")
    ok(Practicar.leer(nv).puntos == 340 && Letra.leer(nv).map { it.texto } == listOf("uno", "dos") && Letra.leerCantos(nv).size == 1 && nv.startsWith("Canción\n") && nv.contains("0:00\ne|--1") && Practicar.heredar(nv, nv) == nv, "abrir otra vez la misma partitura conserva el avance y la letra")
    val rh = Practicar.leer(Practicar.rehecha(vj, "C\n\n")); ok(di("4-0").nota(68) == "Sol sostenido" && di("4-0").nota(65) == "Fa", "el aviso usa el nombre de la escala"); ok(Letra.leer(Practicar.rehecha(vj, "C\n\n")).size == 2, "rehacerla conserva la letra"); ok(rh.puntos == 340 && rh.escalas == a.escalas && rh.partes.isEmpty(), "rehacerla conserva puntos y escalas")
    println(if (mal == 0) "TODO BIEN" else "$mal MAL")
}
