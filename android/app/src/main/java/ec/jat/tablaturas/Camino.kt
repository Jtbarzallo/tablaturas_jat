package ec.jat.tablaturas

import android.app.Activity
import android.graphics.Color
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ProgressBar

/** Una canción guardada, con lo fácil o difícil que es y lo que ya se sabe de ella. [acordes]: los aprendidos en «Solo acordes». */
class Cancion(val titulo: String, val nivel: Int, val estrofas: Int, val av: Practicar.Avance, val acordes: List<String>, val sabe: List<String>, val cuesta: List<Pair<String, Int>>, val abrir: () -> Unit) {
    val estrellas get() = av.partes.filterKeys { it < estrofas }.values.sum(); val lista get() = estrofas > 0 && av.partes.keys.count { it < estrofas } == estrofas; val empezada get() = av.partes.isNotEmpty() || av.posturas.isNotEmpty() || acordes.isNotEmpty() }

/**
 * 🧭 Ruta: tus canciones de la más fácil a la más difícil, para saber cuál sigue. 📈 Progreso: lo que ya dominas y lo que te cuesta.
 * JanOceans · JAT – Jorge Andrés Toledo · Cuenca, Ecuador · Ene 2027
 */
class Camino(a: Activity, sonido: Sonido, private val dias: Set<Long>, private val leer: () -> List<Cancion>, private val salir: () -> Unit) : Hoja(a, sonido) {
    private var cs: List<Cancion>? = null
    override fun atras() { cerrar(); salir() }
    fun abrir(progreso: Boolean) { pantalla(if (progreso) "📈 Mi progreso" else "🧭 Mi ruta", "Mirando tus canciones…", -1, 1); cuerpo.addView(ProgressBar(a), abajo(40))
        Thread { val l = leer().sortedBy { it.nivel }; main.post { if (abierta) { cs = l; android.util.Log.i("TABJAT", "RUTA ${l.map { it.titulo.take(20) + " " + it.nivel }}"); if (progreso) progreso() else ruta() } } }.start() }

    private fun caja(borde: Int, f: Int = Color.WHITE, h: (() -> Unit)? = null) = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; background = Relieve.tarjeta(a, f, borde, 2); elevation = dp(3).toFloat(); setPadding(dp(12), dp(9), dp(12), dp(9)); if (h != null) setOnClickListener { h() } }
    private val ORO = Color.parseColor("#B7791F"); private val ROJO = Color.parseColor("#C2410C")

    private fun ruta() {
        val l = cs!!; pantalla("🧭 Mi ruta", "De la más fácil a la más difícil", l.count { it.lista }, maxOf(1, l.size))
        if (l.isEmpty()) cuerpo.addView(texto("Todavía no tienes canciones guardadas. Abre una partitura o una guitarra separada y aparecerá aquí, en su lugar.", 19f), abajo(14))
        val sigue = l.firstOrNull { !it.lista && it.empezada } ?: l.firstOrNull { !it.lista }
        if (sigue != null) pie.addView(boton("▶ Seguir con «${sigue.titulo.take(26)}»", VERDE) { cerrar(); sigue.abrir() }.apply { contentDescription = "Seguir la ruta" }, abajo(8))
        for ((i, c) in l.withIndex()) cuerpo.addView(caja(if (c === sigue) VERDE else Color.parseColor("#CFDAD5"), if (c.lista) CLARO else Color.WHITE) { cerrar(); c.abrir() }.apply {
            addView(texto((if (c.lista) "✔ " else "${i + 1}. ") + c.titulo, 18f, negrita = true).apply { maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.END })
            addView(LinearLayout(a).apply { val n = Practicar.nombreNivel(c.nivel); val k = when (n) { "Fácil" -> VERDE; "Intermedio" -> ORO; "Difícil" -> ROJO; else -> Color.parseColor("#9B1C1C") }; addView(texto("● $n ${c.nivel}", 16f, k, true), LinearLayout.LayoutParams(0, -2, 1f)); addView(texto(if (c.estrofas > 0) "★ ${c.estrellas} de ${c.estrofas * 3}" else "", 16f, ORO, true)) })
            if (c === sigue) addView(texto(if (c.empezada) "Vas por aquí" else "Te toca esta", 16f, VERDE, true)) }, abajo(9))
        if (l.isNotEmpty()) cuerpo.addView(texto("El número va de 1 a 100: mira qué tan rápido van las notas, cuántas posturas lleva y cuánto se estira la mano.", 15f, GRIS), abajo(10))
    }

    private fun progreso() {
        val l = cs!!; val hoy = java.time.LocalDate.now(); pantalla("📈 Mi progreso", "Todas tus canciones juntas", -1, 1); val r = Practicar.racha(dias, hoy.toEpochDay())
        fun dato(t: String, d: String, c: Int): View = caja(Color.parseColor("#CFDAD5")).apply { gravity = Gravity.CENTER; addView(texto(t, 26f, c, true).apply { gravity = Gravity.CENTER }); addView(texto(d, 14f, GRIS).apply { gravity = Gravity.CENTER }) }
        cuerpo.addView(fila(dato("⭐ ${l.sumOf { it.av.puntos }}", "puntos", ORO), dato("★ ${l.sumOf { it.estrellas }}", "estrellas", ORO), dato("🔥 $r", if (r == 1) "día seguido" else "días seguidos", ROJO)), abajo(8))
        cuerpo.addView(caja(Color.parseColor("#CFDAD5")).apply { addView(texto("Últimos 14 días", 17f, negrita = true)); for (s in 1 downTo 0) addView(LinearLayout(a).apply { for (q in 6 downTo 0) { val d = hoy.minusDays((s * 7 + q).toLong()); val si = d.toEpochDay() in dias
            addView(texto("${d.dayOfMonth}", 15f, if (si) Color.WHITE else GRIS, true).apply { gravity = Gravity.CENTER; setPadding(0, dp(6), 0, dp(6)); background = Relieve.tarjeta(a, if (si) VERDE else Color.parseColor("#EEF2F0")) }, LinearLayout.LayoutParams(0, -2, 1f).apply { setMargins(dp(2), dp(3), dp(2), 0) }) } }) }, abajo(10))
        fun lista(t: String, x: List<String>, vacio: String, c: Int) = cuerpo.addView(caja(Color.parseColor("#CFDAD5")).apply { addView(texto(t, 18f, c, true)); addView(texto(if (x.isEmpty()) vacio else x.joinToString("  ·  "), if (x.isEmpty()) 16f else 20f, if (x.isEmpty()) GRIS else TEXTO)) }, abajo(10))
        val sabe = l.flatMap { it.sabe + it.acordes }.distinct(); val cuesta = l.flatMap { it.cuesta }.groupBy({ it.first }, { it.second }).mapValues { it.value.sum() }.entries.sortedByDescending { it.value }
        lista("✔ Ya dominas (${sabe.size})", sabe, "Aquí saldrán los acordes y posturas que aprendas en «🪜 Practicar».", VERDE)
        lista("💪 Te cuestan", cuesta.take(8).map { it.key }, if (sabe.isEmpty()) "Cuando practiques con el micrófono te diré cuáles repetir." else "Ninguno por ahora. ¡Bien!", ROJO)
        val es = l.flatMap { it.av.escalas.entries }.groupBy { it.key }.mapValues { x -> x.value.maxOf { it.value } }.mapNotNull { (k, v) -> Practicar.nombreEscala(k)?.let { it to v } }.sortedByDescending { it.second }
        cuerpo.addView(caja(Color.parseColor("#CFDAD5")).apply { addView(texto("🎼 Escalas", 18f, AZUL, true)); if (es.isEmpty()) addView(texto("Todavía ninguna.", 16f, GRIS)); for ((n, v) in es) { addView(texto(if (v > 0) "$n: $v de 100" else "$n ✔", 17f)); addView(ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal).apply { max = 100; progress = if (v > 0) v else 100 }) } }, abajo(10))
        cuerpo.addView(texto("Canciones terminadas: ${l.count { it.lista }} de ${l.size}", 17f, negrita = true), abajo(12)); pie.addView(boton("🧭 Qué canción sigue", VERDE) { ruta() }, abajo(8))
    }
}
