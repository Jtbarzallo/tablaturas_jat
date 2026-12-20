package ec.jat.tablaturas

/**
 * Pone el nombre del acorde encima de la tablatura (Am, C, G7…), sin nada de Android.
 *
 * - Golpe de 3 o más cuerdas (rasgueo): se nombra con sus propias notas.
 * - Notas sueltas (arpegio): se juntan las de un tramo corto (hasta ~1,6 s o hasta el próximo rasgueo)
 *   y se busca el acorde que mejor las explica (las notas de paso pesan menos).
 * - Solo se escribe el nombre cuando cambia el acorde.
 *
 * JanOceans · JAT – Jorge Andrés Toledo · Cuenca, Ecuador · Dic 2026
 */
object Acordes {

    /** [simbolo] = "Am", [nombre] = "La menor", [midis] = notas para hacerlo sonar. */
    data class Acorde(val simbolo: String, val nombre: String, val midis: List<Int>)

    private val LETRA = arrayOf("C", "C#", "D", "Eb", "E", "F", "F#", "G", "Ab", "A", "Bb", "B")
    private val NOTA = arrayOf("Do", "Do#", "Re", "Mib", "Mi", "Fa", "Fa#", "Sol", "Lab", "La", "Sib", "Si")

    /** Tipo de acorde: intervalos desde la raíz, sufijo del símbolo y cómo se dice. */
    private data class Tipo(val intervalos: Set<Int>, val sufijo: String, val dicho: String, val prioridad: Double)

    private val TIPOS = listOf(
        Tipo(setOf(0, 4, 7), "", "mayor", 1.0),
        Tipo(setOf(0, 3, 7), "m", "menor", 1.0),
        Tipo(setOf(0, 4, 7, 10), "7", "séptima", 0.9),
        Tipo(setOf(0, 3, 7, 10), "m7", "menor séptima", 0.9),
        Tipo(setOf(0, 4, 7, 11), "maj7", "séptima mayor", 0.85),
        Tipo(setOf(0, 7), "5", "quinta (sin tercera)", 0.8),
        Tipo(setOf(0, 5, 7), "sus4", "con cuarta suspendida", 0.75),
        Tipo(setOf(0, 2, 7), "sus2", "con segunda suspendida", 0.75),
        Tipo(setOf(0, 3, 6), "dim", "disminuido", 0.7),
        Tipo(setOf(0, 4, 8), "aug", "aumentado", 0.6),
        Tipo(setOf(0, 4, 7, 9), "6", "sexta", 0.7),
        Tipo(setOf(0, 3, 7, 9), "m6", "menor sexta", 0.7),
        Tipo(setOf(0, 2, 4, 7), "add9", "con novena", 0.7),
        Tipo(setOf(0, 5, 7, 10), "7sus4", "séptima con cuarta", 0.65),
        Tipo(setOf(0, 3, 6, 10), "m7b5", "semidisminuido", 0.65),
        Tipo(setOf(0, 3, 6, 9), "dim7", "disminuido séptima", 0.6),
    )
    /** Para arpegios, solo los acordes comunes (con tantas notas sueltas, los raros adivinan de más). */
    private val COMUNES = TIPOS.filter { it.sufijo in setOf("", "m", "7", "m7", "maj7", "5", "sus4", "sus2", "dim") }

    /** Nombre exacto de un grupo de notas que suenan juntas (null si no forma acorde). */
    fun nombrar(midis: List<Int>): Acorde? {
        if (midis.size < 2) return null
        val pcs = midis.map { ((it % 12) + 12) % 12 }.toSet()
        if (pcs.size < 2) return null
        val bajo = ((midis.min() % 12) + 12) % 12
        var mejor: Pair<Tipo, Int>? = null; var puntos = -1.0
        for (raiz in pcs) for (tipo in TIPOS) {
            val inter = pcs.map { (it - raiz + 12) % 12 }.toSet()
            val exacto = inter == tipo.intervalos
            // acordes de 4 notas sin la quinta (muy comunes en guitarra)
            val sinQuinta = !exacto && tipo.intervalos.size == 4 && 7 in tipo.intervalos && inter == tipo.intervalos - 7
            if (!exacto && !sinQuinta) continue
            val p = tipo.prioridad + (if (raiz == bajo) 0.5 else 0.0) - (if (sinQuinta) 0.2 else 0.0)
            if (p > puntos) { puntos = p; mejor = tipo to raiz }
        }
        val (tipo, raiz) = mejor ?: return null
        // un intervalo de dos notas solo cuenta si es una quinta (power chord)
        if (pcs.size == 2 && tipo.sufijo != "5") return null
        return armar(tipo, raiz, bajo, midis)
    }

    private fun armar(tipo: Tipo, raiz: Int, bajo: Int, midis: List<Int>): Acorde {
        var s = LETRA[raiz] + tipo.sufijo
        var n = NOTA[raiz] + " " + tipo.dicho
        if (bajo != raiz && tipo.intervalos.contains((bajo - raiz + 12) % 12)) { s += "/" + LETRA[bajo]; n += " con bajo en " + NOTA[bajo] }
        return Acorde(s, n, midis.distinct().sorted())
    }

    /**
     * El acorde que mejor explica un tramo de notas sueltas. [pesos]: clase de nota (0–11) → cuántas veces suena
     * (el bajo cuenta doble). Pide al menos 3 notas distintas, o una quinta clara.
     */
    fun estimar(pesos: Map<Int, Double>, bajo: Int, midis: List<Int>): Acorde? {
        val distintas = pesos.filter { it.value > 0 }.keys
        if (distintas.size < 2) return null
        val total = pesos.values.sum()
        var mejor: Pair<Tipo, Int>? = null; var puntos = -1e9
        for (raiz in 0 until 12) for (tipo in COMUNES) {
            val dentro = tipo.intervalos.map { (raiz + it) % 12 }.toSet()
            if (raiz !in distintas) continue
            val cubre = pesos.filterKeys { it in dentro }.values.sum()
            val fuera = total - cubre
            val faltan = dentro.count { (pesos[it] ?: 0.0) <= 0.0 }
            var p = cubre - 0.7 * fuera - 0.6 * faltan * (total / distintas.size) + tipo.prioridad * 0.3
            if (raiz == bajo) p += total * 0.15
            if (p > puntos) { puntos = p; mejor = tipo to raiz }
        }
        val (tipo, raiz) = mejor ?: return null
        val dentro = tipo.intervalos.map { (raiz + it) % 12 }.toSet()
        val cubre = pesos.filterKeys { it in dentro }.values.sum()
        // tiene que explicar casi todo lo que suena y tener sus notas (salvo la quinta)
        if (cubre < total * 0.75) return null
        val faltan = dentro.filter { (pesos[it] ?: 0.0) <= 0.0 }.map { (it - raiz + 12) % 12 }
        if (faltan.any { it != 7 }) return null
        if (tipo.sufijo == "5" && distintas.size > 2) return null
        // en un arpegio el bajo cambia mucho: sin "/bajo"
        return armar(tipo, raiz, raiz, midis)
    }

    /**
     * Para toda la canción: en qué golpe (índice en [golpes]) se escribe cada nombre de acorde.
     * [midiDe] convierte cuerda y traste en nota.
     */
    fun etiquetas(golpes: List<Tablatura.GolpeVista>, midiDe: (Int, Int) -> Int): Map<Int, Acorde> {
        val out = LinkedHashMap<Int, Acorde>()
        var ultimo: String? = null
        var i = 0
        while (i < golpes.size) {
            val g = golpes[i]
            val ms = g.cuerdas.map { (c, tr) -> midiDe(c, tr) }
            if (ms.size >= 3) {
                // rasgueo: su propio nombre
                val a = nombrar(ms)
                if (a != null && a.simbolo != ultimo) { out[i] = a; ultimo = a.simbolo }
                if (a != null) ultimo = a.simbolo
                i++; continue
            }
            // tramo de notas sueltas: hasta 1,6 s, 8 golpes o el próximo rasgueo
            var j = i
            val todas = ArrayList<Int>()
            while (j < golpes.size && j - i < 8 && golpes[j].t - g.t < 1.6) {
                val mj = golpes[j].cuerdas.map { (c, tr) -> midiDe(c, tr) }
                if (j > i && mj.size >= 3) break
                todas.addAll(mj); j++
            }
            if (j == i) j = i + 1
            val bajo = todas.minOrNull()
            val a = if (bajo != null) {
                val pesos = HashMap<Int, Double>()
                for (m in todas) pesos[m % 12] = (pesos[m % 12] ?: 0.0) + 1.0
                pesos[bajo % 12] = (pesos[bajo % 12] ?: 0.0) + 1.0
                if (todas.size >= 3) estimar(pesos, bajo % 12, todas) else nombrar(todas)
            } else null
            if (a != null && a.simbolo != ultimo) { out[i] = a; ultimo = a.simbolo }
            i = j
        }
        return out
    }
}
