import ec.jat.tablaturas.*
import kotlin.random.Random
/** Canciones inventadas en todos los tonos, con fallos como los del detector: ¿encuentra los acordes? ¿se calla cuando es una melodía? */
fun main() {
    val aire = intArrayOf(40, 45, 50, 55, 59, 64); val alAire = { c: Int -> aire[c] }; val giros = listOf(listOf(0, 7, 9, 5), listOf(9, 5, 0, 7), listOf(0, 5, 7), listOf(2, 7, 0, 9), listOf(0, 4, 5, 7), listOf(9, 2, 4), listOf(0, 9, 2, 7))
    for ((estilo, nombre) in listOf("rasgueo", "arpegio", "punteo").withIndex()) for (malo in listOf(0.0, .25)) {
        var bien = 0.0; var a = 0; var tot = 0; var si = 0; val segs = ArrayList<Double>(); var caps = 0; var listas = 0
        for (z in 0 until 100) { val r = Random(z * 7 + estilo); val ton = r.nextInt(12); val q = 60.0 / r.nextInt(65, 140); val giro = giros[r.nextInt(giros.size)]; val largo = if (r.nextInt(4) == 0) 2 else 4
            val verdad = ArrayList<Pair<Double, Int>>(); val gs = ArrayList<Tablatura.GolpeVista>(); var t = .5
            for (v in 0 until 6) for (gr in giro) { val ac = (ton + gr) % 12 + if (gr in listOf(2, 4, 9)) 12 else 0; verdad.add(t to ac); val f = Acompanar.forma(ac).cuerdas; val ks = f.keys.sorted()
                for (k in 0 until largo * 2) { val tt = t + k * q / 2 + r.nextDouble(-.02, .02)
                    var c: Map<Int, Int> = when (estilo) { 0 -> if (k % 2 == 1 && r.nextInt(3) == 0) continue else f; 1 -> mapOf(ks[if (k % 4 == 0) 0 else 1 + (k * 2 + 1) % (ks.size - 1)].let { it to f[it]!! }); else -> mapOf(r.nextInt(3, 6).let { cu -> cu to (0..11).filter { x -> ((aire[cu] + x - ton + 120) % 12) in listOf(0, 2, 4, 5, 7, 9, 11) }.random(r) }) }
                    if (malo > 0) { c = c.filter { r.nextDouble() > malo }; if (r.nextDouble() < malo * .6) c = c + (r.nextInt(6) to r.nextInt(8)) }
                    if (c.isNotEmpty()) gs.add(Tablatura.GolpeVista(tt, 0, c)) }
                t += largo * q }
            val ts = Acompanar.tramos(gs, alAire); val s = Acompanar.seguro(gs, ts, alAire); segs.add(s); if (s >= Acompanar.MINIMO) si++
            var ok = 0; var n = 0; var u = .55; while (u < t - .1) { if (ts.lastOrNull { it.t <= u + .001 }?.ac == verdad.last { it.first <= u }.second) ok++; n++; u += .05 }
            bien += ok.toDouble() / n; for (i in 1 until verdad.size) if (verdad[i].second != verdad[i - 1].second) { tot++; if (ts.any { kotlin.math.abs(it.t - verdad[i].first) < .3 }) a++ }
            if (Acompanar.lista(ts).toSet() == verdad.map { it.second }.toSet()) listas++
            val cp = Acompanar.capo(ts); if (cp > 0) caps++ }
        segs.sort(); println("$nombre ${if (malo > 0) "con fallos" else "limpio"}: ${(bien).toInt()} % del tiempo bien, cambios ${100 * a / tot} %, lista exacta $listas/100, la app le cree a $si/100 (seguro ${"%.2f".format(segs[5])}–${"%.2f".format(segs[94])}), con capo $caps") }
}
