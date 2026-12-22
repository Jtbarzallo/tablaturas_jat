package ec.jat.tablaturas

import kotlin.math.abs
import kotlin.math.max

/**
 * Arreglo automático: convierte una partitura de piano (u otra que no cabe en la guitarra) en algo que
 * se toca con UNA guitarra clásica. Sin nada de Android (se prueba en la computadora).
 *
 * 1) Papeles: melodía (nunca se quita), bajo, segunda voz y acompañamiento.
 * 2) Octavas por secciones: la melodía baja o sube octavas enteras, cambiando lo menos posible.
 * 3) Tono: se queda en el original salvo que otro sea claramente más cómodo (se prueban los 12, y la 6ª en Mi o en Re).
 * 4) Digitación: cuerda y traste de cada nota siguiendo la mano (máximo 5 trastes, 4 dedos, cejilla),
 *    con la melodía sostenida; si algo no cabe se quita el acompañamiento, luego la segunda voz y al final el bajo.
 *
 * JanOceans · JAT – Jorge Andrés Toledo · Cuenca, Ecuador · Dic 2026
 */
object Arreglo {
    /** [mano]: 0 = derecha (melodía), 1 = izquierda, -1 = no se sabe. */
    data class Nota(val t: Double, val dur: Double, val midi: Int, val mano: Int)
    enum class Nivel(val nombre: String) { FACIL("Fácil"), MEDIO("Medio"), COMPLETO("Completo") }
    class Resultado(val golpes: List<Tablatura.GolpeVista>, val tono: Int, val sextaRe: Boolean, val octavas: Boolean,
                    val quitadas: Int, val bajosSubidos: Int, val trasteMax: Int, val total: Int) {
        /** Qué se cambió, en palabras simples. */
        fun resumen(): List<String> = listOfNotNull(
            if (sextaRe) "Baja la 6ª cuerda de Mi a Re antes de tocar" else null,
            if (tono == 0) "Tono: el original" else "Tono: ${abs(tono) / 2.0} tonos más ${if (tono > 0) "arriba" else "abajo"}, porque así es más cómoda".replace(".0 ", " ").replace("1 tonos", "1 tono").replace("0.5 tonos", "medio tono"),
            if (octavas) "La melodía cambia de octava donde no se alcanzaba" else null,
            "Traste más alto: $trasteMax",
            if (quitadas > 0) "Quedan ${100 - quitadas * 100 / total} de cada 100 notas; se quitó acompañamiento" else null,
            if (bajosSubidos > 0) "Bajos subidos una octava: $bajosSubidos (en naranja)" else null)
    }

    /** Une varias pistas (p. ej. las dos manos de un piano en MIDI): la más aguda en promedio lleva la melodía. */
    fun juntar(pistas: List<List<Nota>>): List<Nota> {
        val ps = pistas.filter { it.isNotEmpty() }
        if (ps.size < 2) return ps.flatten()
        val alta = ps.indices.maxByOrNull { i -> ps[i].sumOf { it.midi }.toDouble() / ps[i].size }
        return ps.flatMapIndexed { i, p -> p.map { if (it.mano >= 0) it else it.copy(mano = if (i == alta) 0 else 1) } }
    }

    private const val JUNTOS = 0.03
    private const val TECHO = 77             // Fa5 = traste 13 de la 1ª cuerda
    private const val TRASTES = 13
    private const val M = 0; private const val m = 1; private const val B = 2; private const val A = 3
    private val QUITAR = doubleArrayOf(1e6, 6.0, 9.0, 3.0)

    private class N(val midi: Int, val dur: Double, val papel: Int, val doblada: Boolean)
    private class G(val t: Double, val ns: List<N>)

    /** ¿Esta música necesita arreglo? (notas fuera de la guitarra o dos manos muy separadas) */
    fun conviene(ns: List<Nota>): Boolean = ns.isNotEmpty() && (ns.any { it.midi > 83 || it.midi < 38 } || ns.any { it.mano == 1 })

    /** [mismoTono]: sin cambiar de tono ni de afinación (para tocar encima de la canción original). */
    fun arreglar(notas: List<Nota>, nivel: Nivel, mismoTono: Boolean = false): Resultado {
        val ns = notas.filter { it.midi in 12..120 }.sortedWith(compareBy<Nota> { it.t }.thenBy { it.midi })
        if (ns.isEmpty()) return Resultado(emptyList(), 0, false, false, 0, 0, 0, 0)
        // ---- tono y afinación: se comparan con un pedazo (rápido) y gana el original si la diferencia es chica
        val base = papeles(ns)
        val prueba = base.subList(max(0, base.size / 2 - 60), minOf(base.size, base.size / 2 + 60))
        val final = base.last().minOf { it.midi } % 12       // la nota donde descansa la pieza
        var tono = 0; var re = false; var mejor = Double.MAX_VALUE
        if (!mismoTono) for (k in intArrayOf(0, -1, 1, -2, 2, -3, 3, -4, 4, -5, 5, 6)) for (r in booleanArrayOf(false, true)) {
            val piso = if (r) 38 else 40
            var c = digitar(escribir(base.take(60), k, piso, Nivel.COMPLETO).first, r, 16).costo + digitar(escribir(prueba, k, piso, Nivel.COMPLETO).first, r, 16).costo
            if (k != 0) c = c * 1.35 + 10          // cambiar de tono solo si vale la pena
            // 6ª en Re: cuesta reafinar, pero en piezas en Re es lo que usan los guitarristas (bajo al aire)
            if (r) c = if ((final + k + 24) % 12 == 2) c * 0.7 else c * 1.03 + 4
            if (c < mejor) { mejor = c; tono = k; re = r }
        }
        val (gs, movio) = escribir(base, tono, if (re) 38 else 40, nivel)
        val d = digitar(gs, re, 90)
        var maxT = 0
        val puestas = d.golpes.sumOf { g -> g.cuerdas.values.forEach { maxT = max(maxT, it) }; g.cuerdas.size }
        return Resultado(d.golpes, tono, re, movio, (ns.size - puestas).coerceAtLeast(0), d.subidos, maxT, ns.size)
    }

    // ---------------- 1) Papeles ----------------

    private class P(val t: Double, val dur: Double, val midi: Int, val papel: Int, val derecha: Boolean)

    private fun papeles(ns: List<Nota>): List<List<P>> {
        val grupos = ArrayList<List<Nota>>()
        var i = 0
        while (i < ns.size) { var j = i; while (j < ns.size && ns[j].t - ns[i].t <= JUNTOS) j++; grupos.add(ns.subList(i, j)); i = j }
        fun der(n: Nota) = if (n.mano >= 0) n.mano == 0 else n.midi >= 60
        val izq = ns.filter { !der(it) }
        var a = 0
        var finM = -1.0; var altoM = 0
        return grupos.map { g ->
            val t = g[0].t
            while (a < izq.size && izq[a].t < t - 0.45) a++
            var bajoCerca = 999; var b = a
            while (b < izq.size && izq[b].t < t + 0.45) { bajoCerca = minOf(bajoCerca, izq[b].midi); b++ }
            val top = g.filter { der(it) }.maxByOrNull { it.midi }
            val esMel = top != null && !(finM > t + 0.05 && altoM > top.midi + 2)
            if (esMel) { finM = t + top!!.dur; altoM = top.midi }
            g.distinctBy { it.midi }.map { n ->
                val papel = when {
                    esMel && n.midi == top!!.midi -> M
                    der(n) -> m
                    n.midi <= bajoCerca -> B
                    else -> A
                }
                P(t, n.dur, n.midi, papel, der(n))
            }
        }
    }

    // ---------------- 2) Octavas, bajo y nivel ----------------

    private fun escribir(gr: List<List<P>>, tono: Int, piso: Int, nivel: Nivel): Pair<List<G>, Boolean> {
        // melodía: qué octava usar en cada momento (programación dinámica; cambiar cuesta, menos después de una pausa)
        val mel = gr.indices.mapNotNull { i -> gr[i].firstOrNull { it.papel == M }?.let { i to it } }
        val OCT = intArrayOf(-48, -36, -24, -12, 0, 12, 24)
        val oct = IntArray(gr.size) { Int.MIN_VALUE }
        if (mel.isNotEmpty()) {
            fun c(x: Int) = when { x > TECHO -> 500.0 + x; x < piso -> 500.0 - x; x > 74 -> (x - 74) * 0.12; x < 50 -> (50 - x) * 0.3; else -> 0.0 }
            var costo = DoubleArray(OCT.size) { c(mel[0].second.midi + tono + OCT[it]) + abs(OCT[it]) * 0.02 }
            val prev = Array(mel.size) { IntArray(OCT.size) }
            for (k in 1 until mel.size) {
                val x = mel[k].second; val y = mel[k - 1].second
                val pausa = x.t - y.t
                val nuevo = DoubleArray(OCT.size)
                for (o in OCT.indices) {
                    var best = Double.MAX_VALUE; var cual = 0
                    for (p in OCT.indices) {
                        // el cambio se nota menos con pausa, o si acorta un salto que ya era grande
                        val salto = abs(x.midi - y.midi + OCT[o] - OCT[p])
                        val cam = if (o == p) 0.0 else abs(o - p) * (if (pausa >= 0.5) 5.0 else 12.0) + salto * 0.3 - minOf(abs(x.midi - y.midi), 24) * 0.3
                        val v = costo[p] + max(cam, if (o == p) 0.0 else 3.0)
                        if (v < best) { best = v; cual = p }
                    }
                    nuevo[o] = best + c(x.midi + tono + OCT[o]) + abs(OCT[o]) * 0.02; prev[k][o] = cual
                }
                costo = nuevo
            }
            var o = costo.indices.minByOrNull { costo[it] }!!
            for (k in mel.indices.reversed()) { oct[mel[k].first] = OCT[o]; o = prev[k][o] }
        }
        var ult = oct.firstOrNull { it != Int.MIN_VALUE } ?: 0
        for (i in oct.indices) if (oct[i] == Int.MIN_VALUE) oct[i] = ult else ult = oct[i]

        // acompañamiento: por tramos (de un bajo al siguiente), se baja si choca con la melodía
        val octB = IntArray(gr.size)
        var i = 0; var antes = 0
        val sonando = IntArray(gr.size); var fin = -1.0; var alto = 0
        for (k in gr.indices) {
            gr[k].firstOrNull { it.papel == M }?.let { fin = it.t + it.dur; alto = it.midi + tono + oct[k] }
            sonando[k] = if (fin > gr[k][0].t + 0.02) alto else 999
        }
        while (i < gr.size) {
            var j = i + 1
            while (j < gr.size && gr[j].none { it.papel == B }) j++
            var best = Double.MAX_VALUE; var cual = 0
            for (o in intArrayOf(0, -12, 12, -24, 24)) {
                var c = abs(o) * 0.05 + (if (o != antes) 0.8 else 0.0)
                for (k in i until j) for (p in gr[k]) if (!p.derecha) {
                    val x = p.midi + tono + o
                    if (x < piso) c += 5.0 else if (x >= sonando[k]) c += 3.0
                    if (x < 45 && p.papel == A) c += 0.6
                    if (x > 64) c += 0.3
                }
                if (c < best) { best = c; cual = o }
            }
            for (k in i until j) octB[k] = cual
            antes = cual; i = j
        }

        val out = ArrayList<G>(gr.size); var ultA = -9.0; var movio = false
        for (k in gr.indices) {
            val t = gr[k][0].t
            val hayMel = gr[k].any { it.papel == M }
            val v = ArrayList<N>(6)
            for (p in gr[k].sortedBy { it.papel }) {
                var x = p.midi + tono + if (p.derecha) oct[k] else octB[k]
                val doblada = x < piso          // no existe en la guitarra: sube de octava
                while (x < piso) x += 12
                while (x > TECHO) x -= 12
                if (v.size >= 6 || v.any { it.midi == x }) continue
                if (p.papel != M && x >= sonando[k]) continue
                when (p.papel) {
                    M -> if (oct[k] != 0) movio = true
                    m -> if (nivel == Nivel.FACIL || v.count { it.papel == m } >= 2) continue
                    B -> ultA = t
                    else -> {
                        if (nivel == Nivel.FACIL || v.count { it.papel == A } >= 2) continue
                        if (hayMel && (nivel == Nivel.MEDIO || t - ultA < 0.3)) continue   // con la melodía rápida, menos acompañamiento
                        ultA = t
                    }
                }
                v.add(N(x, p.dur, p.papel, doblada))
            }
            if (v.isNotEmpty()) out.add(G(t, v.sortedBy { it.midi }))
        }
        return out to movio
    }

    // ---------------- 3) Digitación ----------------

    /** Una forma de tocar un golpe: traste por cuerda (-1 = no se toca). */
    private class Op(val tr: IntArray, val costo: Double, val quito: Int, val subio: Boolean, val fin: DoubleArray) {
        val lo = tr.filter { it > 0 }.minOrNull() ?: 0
        val hi = tr.maxOrNull()!!.coerceAtLeast(0)
    }
    private class Est(val costo: Double, val pos: Int, val tr: IntArray, val fin: DoubleArray, val antes: Est?, val op: Op?)
    private class Dig(val golpes: List<Tablatura.GolpeVista>, val costo: Double, val subidos: Int)

    private fun opciones(g: G, afin: IntArray): List<Op> {
        val res = ArrayList<Op>()
        val techoBajo = g.ns.firstOrNull { it.papel == M }?.midi ?: 99
        val tr = IntArray(6) { -1 }; val fin = DoubleArray(6)
        fun poner(i: Int, costo: Double, quito: Int, subio: Boolean) {
            if (res.size >= 600) return
            if (i == g.ns.size) { if (tr.any { it >= 0 }) res.add(Op(tr.copyOf(), costo, quito, subio, fin.copyOf())); return }
            val n = g.ns[i]
            for (s in 0..(if (n.papel == B) 1 else 0)) {
                val x = n.midi + 12 * s
                if (s == 1 && (x >= techoBajo || g.ns.any { it.midi == x })) continue
                for (c in 0 until 6) {
                    val f = x - afin[c]
                    if (tr[c] >= 0 || f < 0 || f > TRASTES) continue
                    if (f > 0 && tr.any { it > 0 && abs(it - f) > 4 }) continue
                    tr[c] = f; fin[c] = if (n.papel == M) g.t + n.dur - 0.02 else -1.0
                    poner(i + 1, costo + 4.0 * s + (if (n.doblada && n.papel == B) 1.5 else 0.0), quito, subio || s == 1)
                    tr[c] = -1; fin[c] = 0.0
                }
            }
            if (n.papel != M) poner(i + 1, costo + QUITAR[n.papel], quito + 1, subio)
        }
        poner(0, 0.0, 0, false)
        return res
    }

    private fun digitar(gs: List<G>, re: Boolean, haz: Int): Dig {
        if (gs.isEmpty()) return Dig(emptyList(), 0.0, 0)
        val afin = Tablatura.AFINACION.copyOf().also { if (re) it[0] = 38 }
        var estados = listOf(Est(0.0, 1, IntArray(6) { -1 }, DoubleArray(6), null, null))
        var tAnt = gs[0].t
        for (g in gs) {
            val ops = opciones(g, afin)
            val pausa = max(0.08, g.t - tAnt); tAnt = g.t
            val moverUno = 0.135 / pausa + 0.25
            val nuevos = HashMap<Long, Est>()
            for (vuelta in 0..1) {                       // si la nota sostenida estorba, en la 2ª vuelta se suelta
                for (e in estados) for (o in ops) {
                    var lo = if (o.lo == 0) 99 else o.lo; var hi = o.hi; var choca = false
                    var tiene = 0
                    if (vuelta == 0) for (c in 0 until 6) if (e.tr[c] >= 0 && e.fin[c] > g.t) {
                        if (o.tr[c] >= 0) { choca = true; break }
                        tiene = tiene or (1 shl c)
                        val f = e.tr[c]; if (f > 0) { if (f < lo) lo = f; if (f > hi) hi = f }
                    }
                    if (choca) continue
                    val q0 = if (hi == 0) e.pos else max(1, hi - 4); val q1 = if (hi == 0) e.pos else lo
                    for (q in q0..q1) {
                        if (hi > 0 && hi - q > (if (q >= 7) 4 else 3)) continue
                        var dedos = 0; var cej = 0
                        for (c in 0 until 6) {
                            val f = if (o.tr[c] >= 0) o.tr[c] else if (tiene and (1 shl c) != 0) e.tr[c] else 0
                            if (f > 0) { if (f == q) cej = 1 else dedos++ }
                        }
                        if (dedos + cej > 4) continue
                        val costo = e.costo + o.costo + abs(q - e.pos) * moverUno + (if (q != e.pos) 1.2 else 0.0) + 0.08 * q +
                            (if (hi - q > 3) 0.5 else 0.0) + vuelta * 2.0
                        var clave = q.toLong()
                        for (c in 0 until 6) { val f = if (o.fin[c] > g.t && o.tr[c] >= 0) o.tr[c] else if (tiene and (1 shl c) != 0) e.tr[c] else -1; clave = clave * 16 + f + 1 }
                        val ya = nuevos[clave]
                        if (ya != null && ya.costo <= costo) continue
                        val tr = IntArray(6); val fin = DoubleArray(6)
                        for (c in 0 until 6) when {
                            o.tr[c] >= 0 && o.fin[c] > g.t -> { tr[c] = o.tr[c]; fin[c] = o.fin[c] }
                            tiene and (1 shl c) != 0 -> { tr[c] = e.tr[c]; fin[c] = e.fin[c] }
                            else -> tr[c] = -1
                        }
                        nuevos[clave] = Est(costo, q, tr, fin, e, o)
                    }
                }
                if (nuevos.isNotEmpty()) break
            }
            if (nuevos.isEmpty()) continue
            estados = if (nuevos.size <= haz) nuevos.values.toList() else nuevos.values.sortedBy { it.costo }.take(haz)
        }
        val final = estados.minByOrNull { it.costo }!!
        val cadena = ArrayList<Op>(gs.size)
        var e: Est? = final
        while (e?.op != null) { cadena.add(e.op!!); e = e.antes }
        cadena.reverse()
        val golpes = ArrayList<Tablatura.GolpeVista>(gs.size)
        for ((i, o) in cadena.withIndex()) {
            val cs = HashMap<Int, Int>()
            for (c in 0 until 6) if (o.tr[c] >= 0) cs[c] = o.tr[c]
            val q = listOfNotNull("subí el bajo una octava".takeIf { o.subio },
                "quité una nota que la mano no alcanzaba".takeIf { o.quito > 0 })
            golpes.add(Tablatura.GolpeVista(gs[i].t, 0, cs, 0, q.joinToString("; ").ifEmpty { null }))
        }
        return Dig(golpes, final.costo, cadena.count { it.subio })
    }
}
