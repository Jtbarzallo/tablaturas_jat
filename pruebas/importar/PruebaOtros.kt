import ec.jat.tablaturas.*
import java.io.File
fun main() {
    val m = Importar.leer(File("prueba.mid").readBytes(), "prueba.mid")
    val p = m.pistas[0]
    File("kt_mid.json").writeText(p.golpes.flatMap { g -> g.cuerdas.map { (c, t) -> "[${"%.3f".format(java.util.Locale.US, g.t)},${Tablatura.AFINACION[c] + t}]" } }.joinToString(",", "[", "]"))
    println("MIDI pistas ${m.pistas.size} ${p.nombre} ritmo ${m.ritmo} golpes ${p.golpes.size} guitarra ${p.esGuitarra}")
    val x = Importar.leer(File("prueba.musicxml").readBytes(), "prueba.musicxml")
    val px = x.pistas[0]
    File("kt_xml.json").writeText(px.golpes.flatMap { g -> g.cuerdas.map { (c, t) -> "[${"%.3f".format(java.util.Locale.US, g.t)},$c,$t]" } }.joinToString(",", "[", "]"))
    println("XML titulo ${x.titulo} ritmo ${x.ritmo} golpes ${px.golpes.size} aviso ${px.aviso}")
}
