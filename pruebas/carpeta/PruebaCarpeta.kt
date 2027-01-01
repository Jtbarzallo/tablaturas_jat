import ec.jat.tablaturas.Carpeta
import java.io.File

/** «Mis archivos XML»: encuentra las partituras y nada más. */
fun main() {
    val r = File.createTempFile("cel", "").apply { delete(); mkdirs() }; var mal = 0
    fun ok(b: Boolean, t: String) { if (!b) mal++; println((if (b) "OK  " else "MAL ") + t) }
    fun pon(n: String, t: String, dia: Long) = File(r, n).apply { parentFile.mkdirs(); writeText(t); setLastModified(dia * 86_400_000) }
    val x = "<?xml version=\"1.0\"?>\n<score-partwise version=\"3.1\">"
    pon("Download/Lo_ves.mxl", "PK1", 20); pon("Download/Lo_ves (1).mxl", "PK1", 21); pon("Download/Partituras/Entre dos aguas.xml", x, 30)
    File(r, "Download/utf16.xml").writeBytes(x.toByteArray(Charsets.UTF_16)); File(r, "Download/utf16.xml").setLastModified(5 * 86_400_000L)
    pon("Download/factura.xml", "<factura><total>9</total></factura>", 40); pon("Download/vacio.mxl", "", 41); pon("Download/vacio.xml", "", 41); pon("Download/foto.jpg", "x", 42)
    pon("Android/data/otra/a.mxl", "PK", 43); pon("Download/.oculto/b.mxl", "PK", 44); pon("Download/ReproductorJAT/Tablaturas/Pistas 01 - Lo_ves.mxl", "PK1", 45)
    pon("Music/Partitura 0123456789ab - Un amor.mxl", "PK22", 10); pon("Documents/CANCION.MID", "MThd", 9)
    val l = Carpeta.buscar(r).map { it.titulo }; println(l)
    ok(l == listOf("Entre dos aguas", "Lo ves", "Un amor", "CANCION", "utf16"), "encuentra las partituras, la más nueva primero, sin repetidas, facturas, vacíos, ocultos ni copias de respaldo")
    ok(Carpeta.buscar(File(r, "no existe")).isEmpty(), "sin permiso o sin carpeta no se cae")
    val g = File(r, "g"); for (i in 0 until 5000) File(g, "c${i % 100}/x$i." + if (i % 10 == 0) "xml" else "jpg").apply { parentFile.mkdirs(); writeText(if (i % 20 == 0) x + i else "<a/>") }
    val t = System.nanoTime(); val n = Carpeta.buscar(g).size; val ms = (System.nanoTime() - t) / 1_000_000; ok(n == 250 && ms < 3000, "5000 archivos: $n partituras en $ms ms")
    r.deleteRecursively(); println(if (mal == 0) "TODO BIEN" else "$mal MAL"); if (mal > 0) kotlin.system.exitProcess(1)
}
