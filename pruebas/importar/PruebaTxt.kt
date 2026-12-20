import ec.jat.tablaturas.*
fun main() {
    val tab = """
Stairway riff (ejemplo)
e|-------5-7-----7-|-8-----8-2-----2-|
B|-----5-----5-----|---5-------3-----|
G|---5---------5---|-----5-------2---|
D|-7-------6-------|-5-------4-------|
A|-----------------|-----------------|
E|-----------------|-----------------|

e|---0----|--12h14--|
B|---1----|---------|
G|---2----|---------|
D|---2----|---------|
A|---0----|---------|
E|--------|---------|
""".trimIndent()
    val r = Importar.leer(tab.toByteArray(), "copiada")
    val g = r.pistas[0].golpes
    println("texto: titulo=${r.titulo} golpes=${g.size}")
    g.forEach { println("  %.2f %s".format(it.t, it.cuerdas.toSortedMap())) }
    // acordes
    fun m(vararg trastes: Int?): List<Int> = trastes.withIndex().mapNotNull { (c, t) -> t?.let { Tablatura.AFINACION[c] + it } }
    val casos = listOf(
        "Am" to m(null, 0, 2, 2, 1, 0), "C" to m(null, 3, 2, 0, 1, 0), "G" to m(3, 2, 0, 0, 0, 3), "E7" to m(0, 2, 0, 1, 0, 0),
        "Dm" to m(null, null, 0, 2, 3, 1), "F" to m(1, 3, 3, 2, 1, 1), "A5" to m(5, 7, 7, null, null, null), "D" to m(null, null, 0, 2, 3, 2),
        "Bm" to m(null, 2, 4, 4, 3, 2), "Am7" to m(null, 0, 2, 0, 1, 0), "Cmaj7" to m(null, 3, 2, 0, 0, 0), "Asus4" to m(null, 0, 2, 2, 3, 0),
        "G/B" to m(null, 2, 0, 0, 0, 3), "Em" to m(0, 2, 2, 0, 0, 0), "B7" to m(null, 2, 1, 2, 0, 2))
    var ok = 0
    for ((esperado, ms) in casos) { val a = Acordes.nombrar(ms); val bien = a?.simbolo == esperado; if (bien) ok++; println("  $esperado → ${a?.simbolo} (${a?.nombre}) ${if (bien) "✔" else "✘"}") }
    println("acordes $ok de ${casos.size}")
    // arpegio de Am, luego C, luego G (notas sueltas)
    var t = 0.0
    val gs = ArrayList<Tablatura.GolpeVista>()
    fun arp(vararg ct: Pair<Int, Int>) { for (x in ct) { gs.add(Tablatura.GolpeVista(t, 0, mapOf(x.first to x.second))); t += 0.25 } }
    arp(1 to 0, 3 to 2, 4 to 1, 5 to 0, 4 to 1, 3 to 2)        // Am
    arp(1 to 3, 3 to 0, 4 to 1, 5 to 0, 4 to 1, 3 to 0)        // C
    arp(0 to 3, 3 to 0, 4 to 0, 5 to 3, 4 to 0, 3 to 0)        // G
    val et = Acordes.etiquetas(gs) { c, tr -> Tablatura.AFINACION[c] + tr }
    println("arpegios: " + et.map { "${it.key}:${it.value.simbolo}" })
    // guardar y volver a leer una importada (con ritmo)
    val bs = Tablatura.bloquesDe(g, 34)
    val txt = Tablatura.texto("Prueba", bs, "Importada de prueba", 96.0)
    val de = Tablatura.leer(txt)
    println("ida y vuelta: bloques ${bs.size}=${de.size} golpes ${bs.sumOf { it.golpes.size }}=${de.sumOf { it.golpes.size }} ritmo ${Tablatura.ritmo(txt)} iguales=${Importar.parecidas(bs.flatMap { it.golpes }.map { it.copy(col = 0) }, de.flatMap { it.golpes }.map { it.copy(col = 0) }, 0.006)}")
}
