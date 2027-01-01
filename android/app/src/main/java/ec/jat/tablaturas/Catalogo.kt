package ec.jat.tablaturas

import java.text.Normalizer

/** 🎵 Carpetas de canciones: las que pidió Jorge (assets/pedidas.txt, la misma lista de Piano JAT y Fingerstyle JAT) y las que ya tiene, por artista o por canción. */
object Catalogo {
    /** [abrir] null: todavía no la tiene, se busca en MuseScore. */
    class Cancion(val titulo: String, val artista: String, val abrir: (() -> Unit)?)
    class Mia(val titulo: String, val abrir: () -> Unit)
    const val SIN = "Sin artista"

    /** « el amor »: sin tildes, signos ni mayúsculas, con un espacio a cada lado para comparar palabras enteras. */
    fun llano(t: String) = " " + Normalizer.normalize(t.lowercase(), Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "").replace(Regex("[^a-z0-9]+"), " ").trim() + " "

    /** Palabras que traen los archivos y no son del nombre. */
    private val SOBRA = Regex(" (?:easy|facil|piano|guitar|guitarra|solo|tab|tabs|tablatura|partitura|cover|version|arr|arreglo|acoustic|acustica|fingerstyle|sheet|music|intermediate|advanced|beginner|original|de|by|for|[0-9]+)(?= )")
    private fun limpio(z: String) = llano(SOBRA.replace(z, " "))

    fun juntar(lista: String, mias: List<Mia>): List<Cancion> {
        class M(val m: Mia) { val z = llano(m.titulo); val k = limpio(z); var usada = false }
        val ms = mias.map { M(it) }; val out = ArrayList<Cancion>()
        val art = lista.lines().filter { it.isNotBlank() && it[0] != '#' }.map { it.substringBefore(": ") to it.substringAfter(": ").split("; ") }
        val clave = art.associate { it.first to llano(it.first.removePrefix("Los ").substringBefore(" (")) }
        for ((a, ts) in art) for (x in ts) {
            val t = x.substringBefore(" [").trim(); val pal = Regex("\\[(.+)]").find(x)?.groupValues?.get(1)?.split(' '); val q = llano(t); val ar = clave.getValue(a)
            val s = ms.filter { m -> !m.usada && (pal != null && pal.all { it in m.z } || q in m.z && (m.k == limpio(q) || ar in m.z || q.trim().split(' ').size > 2 && m.z.startsWith(q) && clave.values.none { it != ar && it in m.z })) }
            if (s.isEmpty()) out.add(Cancion(t, a, null)) else for (m in s) { m.usada = true; out.add(Cancion(if (s.size > 1) m.m.titulo else t, a, m.m.abrir)) }
        }
        for (m in ms) if (!m.usada) out.add(Cancion(m.m.titulo, clave.entries.firstOrNull { it.value in m.z }?.key ?: "", m.m.abrir))
        return out.sortedWith(compareBy({ llano(it.titulo) }, { llano(it.artista) }))
    }

    /** Las carpetas de la A a la Z; «Sin artista» y los números, al final. */
    fun carpetas(l: List<Cancion>, porArtista: Boolean): List<Pair<String, List<Cancion>>> = l.groupBy { c ->
        if (porArtista) c.artista.ifEmpty { SIN } else llano(c.titulo).trim().firstOrNull()?.takeIf { it in 'a'..'z' }?.uppercase() ?: "0 a 9"
    }.toList().sortedWith(compareBy({ it.first == SIN || it.first == "0 a 9" }, { llano(it.first) }))

    fun buscar(l: List<Cancion>, q: String): List<Cancion> { val w = llano(q).trim().split(' ').filter { it.isNotEmpty() }; return l.filter { c -> val z = llano(c.titulo + " " + c.artista); w.all { it in z } } }
}
