import ec.jat.tablaturas.*
import java.io.File
import java.nio.*
/** Uso: carpeta y nombres. Lee mez_X.f32 (audio 22050) y tod_X.f32 (salida del modelo) y escribe los acordes en r_oido_X. */
fun main(z: Array<String>) { fun f(n: String) = ByteBuffer.wrap(File(n).readBytes()).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer().let { b -> FloatArray(b.remaining()).also { b.get(it) } }
    for (s in z[1].map { it.toString() }) { val o = Oido.acordes(f("${z[0]}/tod_$s.f32").let { it.copyOf(it.size / 2) }, Oido.pulso(f("${z[0]}/mez_$s.f32")))!!
        val t = Oido.poner("Titulo\nHecha\n", o); val p = Oido.leer(Oido.poner(t, o))!!; check(p.tramos.size == o.tramos.size && p.tramos.zip(o.tramos).all { (x, y) -> x.ac == y.ac && kotlin.math.abs(x.t - y.t) < .01 } && Oido.leer(Oido.heredar(t, "Otra\n"))!!.tramos.size == p.tramos.size)
        println("$s bpm %.1f claro %.2f %s capo %d".format(o.bpm, o.claro, Acompanar.lista(o.tramos).map { Acompanar.letra(it) }, Acompanar.capo(o.tramos))); File("${z[0]}/r_oido_$s").writeText(o.tramos.joinToString("\n") { "${it.t} ${it.fin} ${Acompanar.letra(it.ac)}" }) }
}
