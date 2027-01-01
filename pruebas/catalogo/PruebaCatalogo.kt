import ec.jat.tablaturas.Catalogo
import java.io.File
/** kotlinc Catalogo.kt PruebaCatalogo.kt -include-runtime -d p.jar && java -cp p.jar PruebaCatalogoKt pedidas.txt */
fun main(a: Array<String>) {
    var mal = 0; fun ok(b: Boolean, t: String) { println((if (b) "bien  " else "FALLA ") + t); if (!b) mal++ }
    val l = Catalogo.juntar(File(a[0]).readText(), listOf("LET IT BE - The Beatles", "Chiquitita", "Inolvidable Laura Pausini", "El amor de mi vida", "Mia & Sebastian’s Theme", "Dancing Queen easy", "Concierto de Aranjuez").map { Catalogo.Mia(it) {} })
    val de = { t: String -> l.first { it.abrir != null && t in it.titulo }.artista }
    ok(l.size == 257, "${l.size} canciones"); ok(de("Let It Be") == "Los Beatles" && de("Chiquitita") == "ABBA" && de("Inolvidable") == "Laura Pausini" && de("Tema de Mia") == "La La Land" && de("Dancing") == "ABBA", "cada una con su artista")
    ok(de("El amor de mi vida") == "" && de("Concierto") == "", "las que no están en la lista quedan sin artista")
    val p = Catalogo.carpetas(l, true); ok(p.first().first == "ABBA" && p.first().second.size == 19 && p.last().first == Catalogo.SIN, "por artista: ${p.size} carpetas"); println(p.joinToString { it.first })
    val c = Catalogo.carpetas(l, false).map { it.first }; ok(c == c.sorted(), "por canción: " + c.joinToString(" "))
    ok(Catalogo.buscar(l, "perales america").size == 1 && Catalogo.buscar(l, "xxxx").isEmpty(), "buscador"); println(if (mal == 0) "TODO BIEN" else "$mal MAL")
}
