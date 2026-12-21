import ec.jat.tablaturas.*
import java.io.File
import kotlin.random.Random

var fallas = 0
fun ok(b: Boolean, q: String) { if (!b) { fallas++; if (fallas < 25) println("FALLA: $q") } }

/** Reglas que nunca se rompen: se puede tocar y la melodía sigue ahí. */
fun revisar(ns: List<Arreglo.Nota>, nombre: String) {
    for (niv in Arreglo.Nivel.values()) {
        val r = Arreglo.arreglar(ns, niv)
        val al = Tablatura.AFINACION.copyOf().also { if (r.sextaRe) it[0] = 38 }
        for (g in r.golpes) {
            val f = g.cuerdas.values.filter { it > 0 }
            ok(g.cuerdas.isNotEmpty() && g.cuerdas.values.all { it in 0..13 }, "$nombre $niv traste ${g.cuerdas}")
            ok(f.isEmpty() || f.max() - f.min() <= 4, "$nombre $niv mano ${g.cuerdas}")
        }
        ok(r.golpes.zipWithNext().all { it.first.t < it.second.t }, "$nombre $niv orden")
        // melodía: en cada ataque de la derecha sin otra nota más alta sonando, su nota está (en cualquier octava) y es la de arriba
        val porT = r.golpes.associateBy { Math.round(it.t * 1000) }
        var fin = -1.0; var alto = 0
        // (se juntan los ataques a menos de 0,03 s, igual que un dedo que llega un poquito tarde)
        val ord = ns.sortedWith(compareBy<Arreglo.Nota> { it.t }.thenBy { it.midi }); val gs = ArrayList<ArrayList<Arreglo.Nota>>()
        for (n in ord) if (gs.isNotEmpty() && n.t - gs.last()[0].t <= 0.03) gs.last().add(n) else gs.add(arrayListOf(n))
        for (g in gs) {
            val t = Math.round(g[0].t * 1000)
            val top = g.filter { if (it.mano >= 0) it.mano == 0 else it.midi >= 60 }.maxByOrNull { it.midi } ?: continue
            if (fin > t / 1000.0 + 0.05 && alto > top.midi + 2) continue
            fin = g[0].t + top.dur; alto = top.midi
            val v = porT[t]
            ok(v != null && (v.cuerdas.maxOf { (c, tr) -> al[c] + tr } - top.midi - r.tono).mod(12) == 0, "$nombre $niv melodía en $t")
        }
        val txt = Tablatura.texto("x", Tablatura.bloquesDe(r.golpes, 34, r.sextaRe), "o", 90.0, re = r.sextaRe)
        ok(Tablatura.leer(txt).flatMap { it.golpes }.map { it.cuerdas to it.nota } == r.golpes.map { it.cuerdas to it.nota }, "$nombre $niv guardar")
    }
}

fun xml(compases: List<String>) = "<score-partwise><part-list><score-part id=\"P1\"><part-name>Piano</part-name></score-part></part-list><part id=\"P1\">" +
    compases.mapIndexed { i, x -> "<measure number=\"$i\">" + (if (i == 0) "<attributes><divisions>1</divisions></attributes>" else "") + x.substringBefore('#') +
        "<note><pitch><step>${"CDEFGAB"[i % 7]}</step><octave>${4 + i / 7}</octave></pitch><duration>1</duration></note>" + x.substringAfter('#', "") + "</measure>" }.joinToString("") + "</part></score-partwise>"
fun orden(vararg c: String) = Importar.musicXml(xml(c.toList())).pistas[0].notas.joinToString("") { n -> "" + "CDEFGAB"[listOf(0, 2, 4, 5, 7, 9, 11).indexOf(n.midi % 12)] }

fun main(a: Array<String>) {
    val ab = "<barline><repeat direction=\"forward\"/></barline>#"; val ci = "#<barline><repeat direction=\"backward\"/></barline>"
    fun e(n: Int, fin: String) = "<barline><ending number=\"$n\" type=\"start\"/></barline>#<barline><ending number=\"$n\" type=\"stop\"/>$fin</barline>"
    val rb = "<repeat direction=\"backward\"/>"
    fun igual(x: String, y: String, q: String) { ok(x == y, "$q: $x en vez de $y") }
    igual(orden("", "", ""), "CDE", "corrido")
    igual(orden("", ab, ci, ""), "CDEDEF", "repetir")
    igual(orden("", ci, "", ci), "CDCDEFEF", "repetir desde el inicio y otra sección")
    igual(orden(ab, "", e(1, rb), e(2, ""), "", ci), "CDECDFGAGA", "casillas y luego otra repetición")
    igual(orden("", "<sound segno=\"s\"/>#", "#<sound tocoda=\"c\"/>", "#<sound dalsegno=\"s\"/>", "<sound coda=\"c\"/>#"), "CDEFDEG", "D.S. al Coda")
    igual(orden("", "#<sound fine=\"yes\"/>", "#<sound dacapo=\"yes\"/>"), "CDECD", "D.C. al Fine")
    igual(orden("<sound segno=\"s\"/>" + ab, e(1, rb), e(2, "<sound dalsegno=\"s\"/>")), "CDCECE", "D.S. con casillas")

    for (f in a) {
        val r = Importar.leer(File(f).readBytes(), f)
        val ns = Arreglo.juntar(r.pistas.map { it.notas })
        if (ns.isEmpty()) { println("$f: sin notas para arreglar"); continue }
        val t = System.nanoTime(); val x = Arreglo.arreglar(ns, Arreglo.Nivel.COMPLETO)
        println("${File(f).name}: ${ns.size} notas, ${(System.nanoTime() - t) / 1000000} ms → ${x.resumen()}")
        revisar(ns, File(f).name)
    }
    // casos raros
    revisar(emptyList(), "vacía")
    revisar(listOf(Arreglo.Nota(0.0, 1.0, 21, 1)), "una grave"); revisar(listOf(Arreglo.Nota(0.0, 1.0, 108, 0)), "una aguda")
    revisar((0..9).map { Arreglo.Nota(0.0, 1.0, 60 + it, 0) }, "racimo")
    revisar((0 until 88).map { Arreglo.Nota(it * 0.05, 3.0, 21 + it, -1) }, "teclado entero con pedal")
    // pianos inventados
    val az = Random(7)
    repeat(60) { n ->
        val manos = n % 3 != 0; val ns = ArrayList<Arreglo.Nota>(); var x = 72; val paso = az.nextDouble(0.09, 0.5)
        for (i in 0 until 150) {
            val t = i * paso
            if (az.nextInt(4) > 0) { x = (x + az.nextInt(-9, 10)).coerceIn(58, 105); repeat(1 + az.nextInt(4) / 2) { k -> ns.add(Arreglo.Nota(t, paso * az.nextInt(1, 6), x - k * 4, if (manos) 0 else -1)) } }
            if (az.nextInt(3) > 0) repeat(1 + az.nextInt(3)) { ns.add(Arreglo.Nota(t, paso * az.nextInt(1, 8), az.nextInt(24, 64), if (manos) 1 else -1)) }
        }
        revisar(ns, "inventada $n")
    }
    val largo = (0 until 6000).map { Arreglo.Nota(it * 0.1, 0.3, if (it % 2 == 0) 40 + it % 17 else 65 + it % 30, if (it % 2 == 0) 1 else 0) }
    val t = System.nanoTime(); val rl = Arreglo.arreglar(largo, Arreglo.Nivel.COMPLETO); ok(rl.golpes.last().t > 599, "larga"); revisar(largo, "larga"); println("obra de 10 minutos (6000 notas): ${(System.nanoTime() - t) / 1000000} ms")
    println(if (fallas == 0) "TODO BIEN" else "$fallas FALLAS")
}
