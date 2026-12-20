import ec.jat.tablaturas.*
import java.io.File
fun main(args: Array<String>) {
    val sb = StringBuilder("{")
    var primero = true
    for (f in File(args[0]).listFiles()!!.filter { it.name.matches(Regex(".*\\.gp[345]$")) }.sortedBy { it.name }) {
        if (!primero) sb.append(","); primero = false
        sb.append("\"").append(f.name.replace("\"","")).append("\":")
        try {
            val r = Importar.leer(f.readBytes(), f.name)
            sb.append("{\"titulo\":\"${(r.titulo?:"").replace("\"","'").replace("\\","/")}\",\"ritmo\":${r.ritmo},\"pistas\":[")
            sb.append(r.pistas.joinToString(",") { p ->
                "{\"nombre\":\"${p.nombre.replace("\"","'").replace("\\","/")}\",\"aviso\":${if (p.aviso!=null) "true" else "false"},\"notas\":[" +
                p.golpes.flatMap { g -> g.cuerdas.map { (c, t) -> "[${"%.4f".format(java.util.Locale.US, g.t)},$c,$t]" } }.joinToString(",") + "]}"
            })
            sb.append("]}")
        } catch (e: Throwable) { sb.append("{\"error\":\"${(e.toString()).replace("\"","'").replace("\\","/")}\"}") }
    }
    sb.append("}")
    File("kt_gp.json").writeText(sb.toString())
}
