import ec.jat.tablaturas.Tablatura
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
fun leer(f: String): FloatArray { val b = ByteBuffer.wrap(File(f).readBytes()).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer(); return FloatArray(b.remaining()).also { b.get(it) } }
fun main() { probarLeer()
    val s = leer("suena.f32"); val a = leer("ataque.f32"); val nT = s.size / 88
    val ns = Tablatura.notas(s, a, nT)
    File("kt_notas.json").writeText(ns.joinToString(",", "[", "]") { "[${it.ini},${it.fin},${it.midi}]" })
    val gs = Tablatura.golpes(ns); val ps = Tablatura.tablatura(gs)
    println("notas ${ns.size} golpes ${gs.size}")
    print(Tablatura.texto("Prueba", Tablatura.bloques(gs, ps)))
}
fun probarLeer() {
    val s = leer("suena.f32"); val a = leer("ataque.f32")
    val ns = Tablatura.notas(s, a, s.size / 88); val gs = Tablatura.golpes(ns); val ps = Tablatura.tablatura(gs)
    val bs = Tablatura.bloques(gs, ps)
    val txt = Tablatura.texto("Prueba", bs)
    val de = Tablatura.leer(txt)
    println("bloques ${bs.size} leidos ${de.size} iguales ${bs.map{ (it.segundo.toInt()).toDouble() to it.dibujo } == de.map { it.segundo to it.dibujo }}")
}
