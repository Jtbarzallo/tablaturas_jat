package ec.jat.tablaturas

import java.io.File

/** 📁 Busca solo, en todo el celular, los archivos de música que la app sabe abrir (como un reproductor busca canciones). Solo lee. */
object Carpeta {
    data class Musica(val archivo: File, val titulo: String)

    private val SEGUROS = setOf("mxl", "musicxml", "mid", "midi", "gp3", "gp4", "gp5")

    /** Lo más nuevo primero. Las bajadas dos veces («canción (1).mxl», del mismo tamaño) salen una sola vez. */
    fun buscar(raiz: File): List<Musica> {
        val out = ArrayList<File>()
        fun entra(d: File, nivel: Int) {
            for (f in d.listFiles() ?: return) {
                if (f.name.startsWith(".")) continue
                if (f.isDirectory) {
                    // ni los datos de otras apps ni las copias de respaldo que hace esta misma app
                    if (nivel < 8 && !(nivel == 0 && f.name == "Android") && !f.path.endsWith("/ReproductorJAT/Tablaturas")) entra(f, nivel + 1)
                } else if (sirve(f)) out.add(f)
            }
        }
        entra(raiz, 0)
        return out.sortedByDescending { it.lastModified() }.map { Musica(it, titulo(it.name)) }
            .distinctBy { it.titulo.lowercase() to it.archivo.length() }
    }

    fun titulo(nombre: String) = nombre.substringBeforeLast('.').replace(Regex("^Partitura [0-9a-f]{12} - "), "")
        .replace(Regex(" ?\\(\\d+\\)$"), "").replace('_', ' ').trim().ifEmpty { nombre }

    /** Un .xml puede ser cualquier cosa: se mira si por dentro es una partitura. */
    private fun sirve(f: File): Boolean = when (f.extension.lowercase()) {
        in SEGUROS -> f.length() > 0
        "xml" -> try { f.inputStream().use { i -> val b = ByteArray(4096); val n = i.read(b); n > 0 && String(b, 0, n, Charsets.ISO_8859_1).replace("\u0000", "").let { "<score-partwise" in it || "<score-timewise" in it } } } catch (e: Exception) { false }
        else -> false
    }
}
