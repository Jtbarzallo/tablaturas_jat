import ec.jat.tablaturas.*
/** Dónde se canta, cómo se reparte la letra (inventada) y qué cuerda toca el pulgar. */
fun vale(b: Boolean, t: String) { println((if (b) "OK  " else "MAL ") + t); if (!b) System.exit(1) }
fun main() {
    val z = java.util.Random(4); var ini = 0; var frases = 0; var hay = 0; var malas = 0; var lin = 0; var linOk = 0
    repeat(30) { v ->
        // voz inventada: sílabas con respiros; de fondo se cuela la banda, más bajo
        val sr = 8000; val x = FloatArray(sr * 120); val real = ArrayList<Letra.Canto>(); var t = 6 + z.nextDouble() * 20; val ls = ArrayList<Pair<Double, String>>(); var q = 0
        while (t < 108) { val d = 1.6 + z.nextDouble() * 3; real.add(Letra.Canto(t, t + d)); val sil = (d / .28).toInt(); for (s in 0 until sil) { val f = 180 + 200 * z.nextDouble(); val a = .15 + .2 * z.nextDouble(); val i0 = ((t + s * d / sil) * sr).toInt(); val n = (d / sil * sr * .92).toInt(); for (i in 0 until n) if (i0 + i < x.size) x[i0 + i] += (a * Math.sin(2 * Math.PI * f * i / sr) * Math.sin(Math.PI * i / n).let { Math.sqrt(it) }).toFloat() }
            ls.add(t to "ba".repeat((d * 4).toInt().coerceAtLeast(2)) + " " + q++); t += d + if (q % 4 == 0 && z.nextInt(3) == 0) 6 + z.nextDouble() * 8 else .6 + z.nextDouble() * .9 }
        for (i in x.indices) x[i] += ((z.nextFloat() - .5f) * .012f + .008f * Math.sin(2 * Math.PI * 110 * i / sr).toFloat())
        val c = Letra.cantos(x, x.size, sr); if (c.isNotEmpty() && Math.abs(c[0].de - real[0].de) < .15) ini++
        hay += real.size; frases += real.count { r -> c.any { Math.abs(it.de - r.de) < .2 && Math.abs(it.a - r.a) < .3 } }; malas += c.count { k -> real.none { Math.abs(it.de - k.de) < .3 } }
        val rep = Letra.repartir("[Coro]\n" + ls.joinToString("\n\n") { it.second }, c); lin += ls.size; linOk += ls.indices.count { rep.getOrNull(it)?.let { r -> Math.abs(r.t - ls[it].first) < .5 } == true }
        // dos frases en cada línea, y también la mitad de frases que de líneas
        val dos = ls.chunked(2).map { it[0].first to it.joinToString(" ") { p -> p.second } }; val r2 = Letra.repartir(dos.joinToString("\n") { it.second }, c); lin += dos.size; linOk += dos.indices.count { r2.getOrNull(it)?.let { r -> Math.abs(r.t - dos[it].first) < .6 } == true }
        val r3 = Letra.repartir(ls.joinToString("\n") { it.second + "\n" + it.second }, c); if (r3.size != ls.size * 2 || r3.zipWithNext().any { it.first.t >= it.second.t }) vale(false, "más líneas que frases")
        val txt = Tablatura.texto("Título", Tablatura.bloquesDe(List(20) { Tablatura.GolpeVista(it * .5, 0, mapOf(1 to 0, 3 to 2)) }), "o", 90.0); val y = Letra.poner(Letra.ponerCantos(txt, c), rep)
        if (Tablatura.leer(y) != Tablatura.leer(txt) || Letra.leer(y).map { it.texto } != rep.map { it.texto } || Letra.leerCantos(y).size != c.size || Letra.poner(Letra.ponerCantos(y, c), rep) != y || Tablatura.ritmo(y) != 90.0) vale(false, "guardar y leer")
        for (k in 0..1200) Letra.guia(k / 10.0, c, rep)
    }
    vale(ini == 30, "acierta cuándo empieza el canto: $ini de 30"); vale(frases >= hay * .95 && malas <= hay * .03, "frases: $frases de $hay, $malas de más"); vale(linOk >= lin * .93, "líneas en su lugar: $linOk de $lin"); vale(true, "se guarda y se lee sin dañar la tablatura")
    val cs = listOf(Letra.Canto(12.0, 15.0), Letra.Canto(15.8, 18.0), Letra.Canto(30.0, 33.0)); val l = listOf(Letra.Linea(12.0, "uno"), Letra.Linea(15.8, "dos"), Letra.Linea(30.0, "tres"))
    for ((t, q) in listOf(null to "El canto empieza en 0:12", 2.0 to "Introducción. La voz entra en 0:10", 9.5 to "entra en 3…", 11.5 to "entra en 1…", 12.5 to "🎤 uno\nSigue: dos", 15.3 to "uno", 16.0 to "🎤 dos", 20.0 to "vuelve en 0:10", 28.0 to "entra en 2…", 31.0 to "tres", 40.0 to "Terminó")) vale(q in Letra.guia(t, cs, l), "en $t: " + Letra.guia(t, cs, l).trim().replace("\n", " / "))
    vale(Letra.repartir("[00:12.50]hola\n[01:02.00]chao\n", cs).map { it.t } == listOf(12.5, 62.0), "letra con tiempos (.lrc)"); vale(Letra.cantos(FloatArray(80000), 80000, 8000).isEmpty(), "sin voz no inventa")
    // el pulgar
    for (a in 0..23) { val f = Acompanar.forma(a).cuerdas; val b = Ritmo.bajo(f, false); val c = Ritmo.bajo(f, true); val (q, tr) = b.entries.first(); val n = (Tablatura.alAire(q) + tr) % 12; println("  ${Acompanar.nombre(a)}: ${Ritmo.decirBajo(b)} → ${Ritmo.decirBajo(c)}")
        if (n != a % 12 || q > 2 || c.keys.first() > 2) vale(false, "bajo de ${Acompanar.nombre(a)}"); val m = (Tablatura.alAire(c.keys.first()) + c.values.first()) % 12; if ((m - a % 12 + 12) % 12 !in if (a < 12) setOf(0, 4, 7) else setOf(0, 3, 7)) vale(false, "segundo bajo de ${Acompanar.nombre(a)}") }
    println("TODO BIEN")
}
