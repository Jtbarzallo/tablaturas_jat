import ec.jat.tablaturas.*
import java.io.File
/** Lee la hoja con varios instrumentos del Separador (pruebas/ProbarJuntas.java) y hace la pista final: la voz completa, a su tiempo, y que la mano alcance. */
fun main(a: Array<String>) {
    val r = Importar.leer(File(a[0], "juntas.mxl").readBytes(), "x.mxl"); var mal = 0; fun ok(b: Boolean, t: String) { if (!b) { mal++; println("MAL $t") } }
    ok(r.pistas.map { it.nombre } == listOf("Voz", "Teclado", "Guitarra"), "pistas ${r.pistas.map { it.nombre }}")
    val neg = 60 / r.ritmo!!; val real = File(a[0], "voz.txt").readLines().map { it.split(' ').let { x -> x[0].toDouble() * neg to x[1].toInt() } }
    val g0 = r.pistas[2].notas.map { it.t }.sorted()[1]; val ks = listOf(listOf(0, 1, 2), listOf(0, 2), listOf(1, 2), listOf(0, 1))
    for (k in ks) { val ps = k.map { r.pistas[it] }; val m = Mesa.melodia(ps); if (0 in k) ok(ps[m].nombre == "Voz", "melodía")
        for (n in Arreglo.Nivel.values()) { val x = Arreglo.arreglar(Mesa.juntar(ps, m), n, mismoTono = true); val af = Tablatura.AFINACION.copyOf().also { if (x.sextaRe) it[0] = 38 }
            for (q in x.golpes) { val f = q.cuerdas.values.filter { it > 0 }; ok(f.isEmpty() || f.max() - f.min() <= 4, "mano ${q.cuerdas}") }
            if (0 in k) { val hay = real.count { (t, p) -> x.golpes.any { q -> Math.abs(q.t - g0 - t) < neg * .3 && q.cuerdas.any { (c, tr) -> (af[c] + tr - p) % 12 == 0 } } }; ok(hay >= real.size * .97, "voz $k $n: $hay de ${real.size}")
                if (a.size > 1) println("$k $n voz $hay/${real.size} golpes ${x.golpes.size}") } } }
    val sola = Importar.leer(File(a[0], "voz.mxl").readBytes(), "x.mxl").pistas[0].notas.minOf { it.t }; val j = r.pistas[0].notas.minOf { it.t }
    println(if (mal == 0) "TODO BIEN (por separado, la voz quedaría corrida ${"%.1f".format((j - sola) / neg)} tiempos)" else "$mal FALLAS"); if (mal > 0) kotlin.system.exitProcess(1)
}
