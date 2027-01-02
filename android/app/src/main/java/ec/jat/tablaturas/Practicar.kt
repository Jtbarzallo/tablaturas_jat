package ec.jat.tablaturas

/**
 * 🪜 La escalera para practicar antes de tocar: saca de la tablatura las posturas de la mano, las parte en estrofas
 * y busca qué escala usa la canción. Sin nada de Android: se prueba en la PC.
 * JanOceans · JAT – Jorge Andrés Toledo · Cuenca, Ecuador · Ene 2027
 */
object Practicar {
    /** Una postura: los dedos puestos de una vez, que sirven para varias notas seguidas. Cuerda (0 = 6ª) → traste. */
    class Postura(val cuerdas: Map<Int, Int>, val dedos: Map<Int, Int>, val acorde: Acordes.Acorde?) { val clave = clave(cuerdas) }
    /** Un pedazo de la canción. [orden]: las posturas como van saliendo (números de [posturas]). */
    class Parte(val golpes: List<Tablatura.GolpeVista>, val posturas: List<Postura>, val orden: List<Int>) { val de = golpes.first().t; val a = golpes.last().t }
    /** Los dedos de cada golpe, los mismos que se practicaron en su postura: así la mano no tiene que volver a aprender. */
    fun dedos(gs: List<Tablatura.GolpeVista>, ps: List<Postura>): List<Map<Int, Int>> { val otros = Leccion.dedos(gs); return gs.mapIndexed { i, g ->
        ps.firstOrNull { p -> g.cuerdas.all { p.cuerdas[it.key] == it.value } }?.dedos?.filterKeys { it in g.cuerdas } ?: otros[i] } }
    fun clave(c: Map<Int, Int>) = (0..5).joinToString(".") { c[it]?.toString() ?: "x" }

    /** ¿La mano puede tener puesto todo esto a la vez? Cuatro trastes y cuatro dedos (o cejilla). */
    private fun cabe(c: Map<Int, Int>): Boolean { val p = c.values.filter { it > 0 }; if (p.isEmpty()) return true; val m = p.min()
        return p.max() - m <= (if (m >= 5) 4 else 3) && (p.size <= 4 || p.count { it == m } >= 2 && p.count { it > m } <= 3 && c.values.none { it == 0 }) }

    private class Mano(val cuerdas: Map<Int, Int>, val golpes: List<Tablatura.GolpeVista>)
    private fun manos(gs: List<Tablatura.GolpeVista>): List<Mano> {
        val out = ArrayList<Mano>(); var i = 0
        while (i < gs.size) { val c = HashMap(gs[i].cuerdas); var k = i + 1
            while (k < gs.size && gs[k].t - gs[i].t < 3.0 && gs[k].cuerdas.all { (cu, tr) -> c[cu] == null || c[cu] == tr } && cabe(c + gs[k].cuerdas)) { c.putAll(gs[k].cuerdas); k++ }
            out.add(Mano(c.toSortedMap(), gs.subList(i, k))); i = k }
        return out
    }

    fun partes(todos: List<Tablatura.GolpeVista>): List<Parte> {
        val gs = todos.filter { it.voz == 0 && it.cuerdas.isNotEmpty() && it.mano != 'x' }; if (gs.isEmpty()) return emptyList()
        val out = ArrayList<Parte>(); var hoy = ArrayList<Mano>()
        fun cierra() { if (hoy.isEmpty()) return
            val buenas = hoy.map { it.cuerdas }.filter { c -> c.size >= 2 && c.values.any { it > 0 } }.distinct()
            // una postura que está dentro de otra es la misma, con un dedo menos
            val solas = buenas.filter { c -> buenas.none { q -> q !== c && q.size > c.size && c.all { q[it.key] == it.value } } }
            val orden = ArrayList<Int>(); for (m in hoy) { val k = solas.indexOfFirst { q -> m.cuerdas.size >= 2 && m.cuerdas.all { q[it.key] == it.value } }; if (k >= 0 && orden.lastOrNull() != k) orden.add(k) }
            out.add(Parte(hoy.flatMap { it.golpes }, solas.map { c -> Postura(c, Leccion.dedos(listOf(Tablatura.GolpeVista(0.0, 0, c)))[0], if (c.size >= 3) Acordes.nombrar(c.map { Tablatura.alAire(it.key) + it.value }) else null) }, orden)); hoy = ArrayList() }
        for (m in manos(gs)) {
            if (hoy.isNotEmpty()) { val dura = m.golpes[0].t - hoy[0].golpes[0].t; val calla = m.golpes[0].t - hoy.last().golpes.last().t; val van = hoy.map { it.cuerdas }.filter { c -> c.size >= 2 && c.values.any { it > 0 } }.distinct().size
                if (dura > 24 || van >= 6 || hoy.sumOf { it.golpes.size } + m.golpes.size > 36 || dura > 9 && calla > 1.3) cierra() }
            hoy.add(m) }
        cierra(); if (out.size > 1 && out.last().golpes.size < 4) { val u = out.removeAt(out.size - 1); val p = out.removeAt(out.size - 1); hoy = ArrayList(manos(p.golpes + u.golpes)); cierra() }
        return out
    }

    // ---------------- 🎼 Escalas ----------------
    /** [raiz] 0 = Do. [parte]: cuántas notas de cada 100 de la canción son de esta escala. */
    class Escala(val raiz: Int, val modo: Int, val parte: Int) { val notas = MODOS[modo].map { (raiz + it) % 12 }; private val escritas = escribir(raiz, MODOS[modo]); val nombre = escritas[0] + " " + DICHO[modo]; val clave = "$raiz-$modo"
        fun dichas() = escritas
        fun nota(m: Int) = notas.indexOf(m % 12).let { if (it >= 0) escritas[it] else notaDe(m) } }
    private val NOTA = arrayOf("Do", "Do sostenido", "Re", "Mi bemol", "Mi", "Fa", "Fa sostenido", "Sol", "La bemol", "La", "Si bemol", "Si")
    private val MODOS = arrayOf(intArrayOf(0, 2, 4, 5, 7, 9, 11), intArrayOf(0, 2, 3, 5, 7, 8, 10), intArrayOf(0, 2, 3, 5, 7, 8, 11), intArrayOf(0, 1, 4, 5, 7, 8, 10))
    private val LETRAS = arrayOf("Do", "Re", "Mi", "Fa", "Sol", "La", "Si"); private val BLANCAS = intArrayOf(0, 2, 4, 5, 7, 9, 11); private val SIGNO = arrayOf(" doble bemol", " bemol", "", " sostenido", " doble sostenido")
    /** Las siete notas con su nombre correcto: una letra para cada una (Mi mayor lleva Sol sostenido, no La bemol). */
    private fun escribir(raiz: Int, m: IntArray): List<String> = (0..6).mapNotNull { l0 -> val out = ArrayList<String>(); var costo = 0
        for (i in 0..6) { val l = (l0 + i) % 7; val d = ((raiz + m[i] - BLANCAS[l]) % 12 + 18) % 12 - 6; if (d !in -2..2 || i == 0 && d !in -1..1) return@mapNotNull null; costo += d * d; out.add(LETRAS[l] + SIGNO[d + 2]) }; costo to out }.minByOrNull { it.first }!!.second
    private val DICHO = arrayOf("mayor", "menor", "menor armónica", "flamenca")
    fun notaDe(m: Int) = NOTA[m % 12]

    private fun puntajes(gs: List<Tablatura.GolpeVista>): List<Pair<Escala, Double>> {
        val w = DoubleArray(12); val bajos = DoubleArray(12); var s = 0.0; var b = 0.0
        gs.forEachIndexed { i, g -> val dura = ((gs.getOrNull(i + 1)?.t ?: (g.t + .5)) - g.t).coerceIn(.1, 1.0); val ms = g.cuerdas.map { Tablatura.alAire(it.key) + it.value }
            for (m in ms) { w[m % 12] += .3 + dura; s += .3 + dura }; if (ms.min() < 56) { bajos[ms.min() % 12] += .3 + dura; b += .3 + dura } }
        val fin = gs.last().cuerdas.minOf { Tablatura.alAire(it.key) + it.value } % 12; val ini = gs.first().cuerdas.minOf { Tablatura.alAire(it.key) + it.value } % 12
        return (0 until 48).map { q -> val r = q % 12; val m = q / 12; val dentro = MODOS[m].sumOf { w[(r + it) % 12] } / s; val tercera = w[(r + MODOS[m][2]) % 12] / s
            Escala(r, m, Math.round(dentro * 100).toInt()) to dentro * 2.2 + .35 * (w[r] / s) + .12 * (w[(r + 7) % 12] / s) + .1 * tercera + (if (b > 0) .25 * bajos[r] / b else 0.0) + (if (fin == r) .07 else 0.0) + (if (ini == r) .02 else 0.0) - (if (m >= 2) .08 else 0.0) }.sortedByDescending { it.second }
    }
    /** Las escalas que usa la canción: la principal y, si en un buen trozo cambia, la otra. */
    fun escalas(todos: List<Tablatura.GolpeVista>, ps: List<Parte>): List<Escala> {
        val gs = todos.filter { it.voz == 0 && it.cuerdas.isNotEmpty() && it.mano != 'x' }; if (gs.size < 8) return emptyList()
        val casa = puntajes(gs)[0].first; val otras = HashMap<String, Pair<Escala, Int>>()
        for (p in ps) if (p.golpes.size >= 12) { val l = puntajes(p.golpes); val aqui = l.first { it.first.clave == casa.clave }; val m = l[0]
            if (m.first.parte - aqui.first.parte >= 8) otras[m.first.clave] = m.first to (otras[m.first.clave]?.second ?: 0) + p.golpes.size }
        return listOf(casa) + otras.values.filter { it.second >= gs.size * .15 }.sortedByDescending { it.second }.take(1).map { it.first }
    }

    /** Un sitio del brazo donde se pisa una nota de la escala. */
    class Sitio(val cuerda: Int, val traste: Int, val dedo: Int) { val midi get() = Tablatura.alAire(cuerda) + traste }
    /** La escala en la zona del brazo donde la canción toca más; la mano no se mueve. */
    fun dibujo(e: Escala, todos: List<Tablatura.GolpeVista>): List<Sitio> {
        val usa = todos.filter { it.voz == 0 }.flatMap { it.cuerdas.values }
        // junto a la cabeza es lo más fácil: solo se va arriba si ahí casi no se toca
        val p = (listOf(0) + (2..12)).maxByOrNull { q -> usa.count { it in q..q + 4 } * (if (q == 0) 1.25 else 1.0) - q * .001 }!!
        return (0..5).flatMap { c -> val hasta = if (c == 5) p + 4 else minOf(if (p == 0) 5 else p + 4, p + Tablatura.alAire(c + 1) - Tablatura.alAire(c) - 1)
            (p..hasta).filter { (Tablatura.alAire(c) + it) % 12 in e.notas }.map { Sitio(c, it, if (it == 0) 0 else if (p == 0) minOf(4, it) else minOf(4, it - p + 1)) } }.sortedBy { it.midi }
    }
    /** Corta: desde la nota que le da nombre, ocho notas. Completa: todo el dibujo, de ida y vuelta. */
    fun recorrido(l: List<Sitio>, e: Escala, completa: Boolean): List<Sitio> {
        val raices = l.indices.filter { l[it].midi % 12 == e.raiz }; val i = raices.firstOrNull { l.getOrNull(it + 7)?.midi == l[it].midi + 12 } ?: raices.firstOrNull() ?: 0; if (!completa) return l.drop(i).take(8)
        return l + l.dropLast(1).asReversed()
    }

    /** Un paso del ejercicio intercalado: una nota de la escala o un rasgueo ([acorde] como en [Acompanar]: 0–11 mayor, 12–23 menor). */
    class Toque(val sitio: Sitio?, val acorde: Int)
    /** 🔀 Cuatro notas de la escala y un rasgueo, de subida y de bajada, con los acordes que salen de esa misma escala. */
    fun intercalado(l: List<Sitio>, e: Escala): List<Toque> { val r = e.raiz; val M = { x: Int -> (r + x) % 12 }; val m = { x: Int -> 12 + (r + x) % 12 }
        val ac = when (e.modo) { 0 -> listOf(M(0), M(5), M(7), M(0)); 1 -> listOf(m(0), m(5), M(10), m(0)); 2 -> listOf(m(0), m(5), M(7), m(0)); else -> listOf(M(0), M(1), M(1), M(0)) }
        val corta = recorrido(l, e, false); return (corta + corta.asReversed()).chunked(4).flatMapIndexed { i, q -> q.map { Toque(it, -1) } + Toque(null, ac[i % 4]) } }

    // ---------------- avance, dentro del .txt de la tablatura (así tiene respaldo) ----------------
    /** [escalas]: clave → mejor resultado (0–100). [partes]: estrofa → estrellas (1–3). [vel]: a qué velocidad va (30–100). */
    class Avance(val posturas: MutableSet<String> = HashSet(), val cambios: MutableSet<Int> = HashSet(), val partes: MutableMap<Int, Int> = HashMap(), val escalas: MutableMap<String, Int> = HashMap(), var puntos: Int = 0, var vel: Int = 50, /** postura → cuánto cuesta */ val cuestan: MutableMap<String, Int> = HashMap())
    fun leer(txt: String): Avance { val l = Regex("(?m)^Escalera de práctica: (.*)$").find(txt.replace("\r", ""))?.groupValues?.get(1)?.split(';')?.map { it.trim().substringAfter(' ', "").split(' ').filter { x -> x.isNotEmpty() } } ?: return Avance()
        fun pares(i: Int) = l.getOrNull(i)?.mapNotNull { x -> x.split('=').takeIf { it.size == 2 }?.let { q -> q[1].toIntOrNull()?.let { q[0] to it } } } ?: emptyList()
        return Avance(l[0].toHashSet(), l.getOrNull(1)?.mapNotNull { it.toIntOrNull()?.minus(1) }?.toHashSet() ?: HashSet(), pares(2).mapNotNull { (k, v) -> k.toIntOrNull()?.let { it - 1 to v.coerceIn(1, 3) } }.toMap(HashMap()), pares(3).toMap(HashMap()),
            l.getOrNull(4)?.firstOrNull()?.toIntOrNull() ?: 0, l.getOrNull(5)?.firstOrNull()?.toIntOrNull()?.coerceIn(30, 100) ?: 50, pares(6).toMap(HashMap())) }
    fun poner(txt: String, a: Avance): String { val l = txt.replace(Regex("(?m)^Escalera de práctica: .*\\n"), ""); val i = l.indexOf('\n') + 1
        return l.substring(0, i) + "Escalera de práctica: posturas " + a.posturas.sorted().joinToString(" ") + "; cambios " + a.cambios.sorted().joinToString(" ") { "${it + 1}" } + "; partes " + a.partes.entries.sortedBy { it.key }.joinToString(" ") { "${it.key + 1}=${it.value}" } + "; escalas " + a.escalas.entries.sortedBy { it.key }.joinToString(" ") { "${it.key}=${it.value}" } + "; puntos ${a.puntos}; velocidad ${a.vel}; cuestan " + a.cuestan.entries.sortedBy { it.key }.joinToString(" ") { "${it.key}=${it.value}" } + "\n" + l.substring(i) }

    fun nombreEscala(clave: String): String? { val (r, m) = clave.split('-').mapNotNull { it.toIntOrNull() }.takeIf { it.size == 2 } ?: return null; return if (r in 0..11 && m in 0..3) Escala(r, m, 0).nombre else null }
    /** El nombre corto de una postura guardada (Am, G…), o null si no forma un acorde con nombre. */
    fun nombreDe(clave: String, re: Boolean): String? { val c = clave.split('.').mapIndexedNotNull { i, x -> x.toIntOrNull()?.let { Tablatura.AFINACION.getOrNull(i)?.plus(it)?.minus(if (i == 0 && re) 2 else 0) } }; return if (c.size >= 3) Acordes.nombrar(c)?.simbolo?.substringBefore('/') else null }
    /** Qué tan difícil es una canción, de 1 a 100: rapidez, posturas distintas, lo que se estira la mano, cejillas y cuánto salta por el brazo. */
    fun nivel(todos: List<Tablatura.GolpeVista>, ps: List<Parte>): Int {
        val gs = todos.filter { it.voz == 0 && it.cuerdas.isNotEmpty() }; if (gs.size < 2) return 1
        val saltos = gs.zipWithNext { a, b -> b.t - a.t }.filter { it in .03..2.0 }.sorted(); val rapido = if (saltos.isEmpty()) 0.0 else (1 / saltos[saltos.size / 4]).coerceIn(1.0, 9.0).let { (it - 1) / 8 }
        val po = ps.flatMap { it.posturas }.distinctBy { it.clave }; val muchas = (po.size / 40.0).coerceAtMost(1.0)
        val estira = if (po.isEmpty()) 0.0 else po.map { p -> val t = p.cuerdas.values.filter { it > 0 }; (t.max() - t.min()) / 4.0 * .5 + (if (t.size > 3) .25 else 0.0) + (if (t.size > 4) .25 else 0.0) }.average()
        val alto = gs.flatMap { it.cuerdas.values }.sorted().let { it[it.size * 9 / 10] / 12.0 }.coerceAtMost(1.0); val mano = gs.mapNotNull { g -> g.cuerdas.values.filter { it > 0 }.minOrNull() }.zipWithNext { a, b -> Math.abs(a - b) }; val salta = if (mano.isEmpty()) 0.0 else (mano.count { it > 3 } * 6.0 / mano.size).coerceAtMost(1.0)
        return Math.round(1 + 99 * (rapido * .38 + muchas * .2 + estira * .17 + alto * .13 + salta * .12)).toInt().coerceIn(1, 100) }
    /** Cómo pasar de [a] a [b]: [ancla] son los dedos que no se levantan; [guia], los que resbalan por la misma cuerda sin soltarla. */
    class Traslado(val ancla: List<Int>, val guia: List<Int>) { val consejo get() = when {
        ancla.isNotEmpty() -> "⚓ Ancla (anillo celeste): no levantes ${los(ancla)}. Los demás giran alrededor."
        guia.isNotEmpty() -> "↔ Guía: resbala ${los(guia)} por la misma cuerda, sin soltarla. Los demás lo siguen."
        else -> "✋ Levanta todos los dedos juntos y bájalos a la vez, como un bloque, no uno por uno." }
        private fun los(l: List<Int>) = if (l.size == 1) "el dedo ${l[0]} (${Leccion.DEDOS[l[0]]})" else "los dedos " + l.dropLast(1).joinToString(", ") + " y ${l.last()}" }
    fun traslado(a: Postura, b: Postura): Traslado { val quietos = a.dedos.filter { (c, d) -> b.dedos[c] == d && b.cuerdas[c] == a.cuerdas[c] }.values.distinct().sorted()
        return Traslado(quietos, a.dedos.filter { (c, d) -> b.dedos[c] == d && b.cuerdas[c] != a.cuerdas[c] }.values.distinct().filter { it !in quietos }.sorted()) }
    private val PROPIAS = Regex("(?:Escalera de práctica|Acordes aprendidos|Pedazos aprendidos|Canto|Letra \\d+\\.\\d+|Rasgueo|Silencios|Acordes de la canción): .*")
    /** Al abrir otra vez el mismo archivo no se pierde nada: lo aprendido, la letra y el ritmo pasan a la tablatura nueva. */
    fun heredar(viejo: String, nuevo: String): String { fun que(l: String) = l.split(' ').let { if (it[0] == "Acordes") it[0] + it.getOrNull(1) else it[0].trimEnd(':') }
        val v = viejo.replace("\r", "").split('\n').filter { PROPIAS.matches(it) }; if (v.isEmpty()) return nuevo; val hay = v.map { que(it) }.toSet()
        val l = nuevo.replace("\r", "").split('\n').filter { !PROPIAS.matches(it) || que(it) !in hay }; return (l.take(1) + v + l.drop(1)).joinToString("\n") }
    /** Al rehacer la tablatura cambian las estrofas de número: quedan los puntos, las posturas y las escalas. */
    fun rehecha(viejo: String, nuevo: String): String { val a = leer(viejo); val c = Letra.leerCantos(viejo); val l = Letra.leer(viejo); val n = if (l.isEmpty()) nuevo else Letra.poner(Letra.ponerCantos(nuevo, c), l); return if (a.puntos == 0 && a.posturas.isEmpty() && a.escalas.isEmpty()) n else poner(n, Avance(a.posturas, escalas = a.escalas, puntos = a.puntos, vel = a.vel, cuestan = a.cuestan)) }
    fun nombreNivel(n: Int) = if (n < 25) "Fácil" else if (n < 42) "Intermedio" else if (n < 60) "Difícil" else "Avanzado"
    /** Estrellas según cuántas notas de cada 100 salieron a la primera. */
    fun estrellas(p: Int) = if (p >= 90) 3 else if (p >= 70) 2 else 1
    fun dibujoEstrellas(n: Int) = "★".repeat(n) + "☆".repeat(3 - n)
    /** La velocidad sube sola cuando sale bien y baja cuando cuesta; en el medio se queda. */
    fun velocidad(v: Int, p: Int) = (if (p >= 85) v + 10 else if (p < 50) v - 10 else v).coerceIn(30, 100)
    /** Días seguidos tocando. Si hoy todavía no toca, la racha de ayer sigue viva. [dias]: número de día. */
    fun racha(dias: Set<Long>, hoy: Long): Int { var d = if (hoy in dias) hoy else hoy - 1; var n = 0; while (d in dias) { n++; d-- }; return n }
    /** Los pedacitos difíciles: la nota que falló con la de antes y la de después; si se tocan, van juntos. */
    fun dificiles(fallas: Set<Int>, n: Int): List<IntRange> { val out = ArrayList<IntRange>()
        for (f in fallas.sorted()) { val r = maxOf(0, f - 1)..minOf(n - 1, f + 1); val u = out.lastOrNull(); if (u != null && r.first <= u.last && r.last - u.first < 7) out[out.size - 1] = u.first..r.last else out.add(r) }; return out }
}
