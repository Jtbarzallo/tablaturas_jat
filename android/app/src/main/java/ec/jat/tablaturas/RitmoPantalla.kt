package ec.jat.tablaturas

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** Dibuja la flecha de un golpe: baja (verde), sube (azul), mute (rojo) o un punto si la mano pasa sin tocar. */
fun dibujarMano(c: Canvas, p: Paint, m: Char, x: Float, y1: Float, y2: Float, grueso: Float) {
    val h = y2 - y1; val r = h * .3f
    p.style = Paint.Style.STROKE; p.strokeCap = Paint.Cap.ROUND; p.strokeWidth = grueso
    p.color = Color.parseColor(when (m) { 'a' -> "#14703F"; 's' -> "#1565C0"; 'x' -> "#C62828"; 'r' -> "#8E24AA"; 'b', 'c' -> "#B3121D"; else -> "#9AA0A6" })
    when (m) {
        'a' -> { c.drawLine(x, y1, x, y2, p); c.drawLine(x - r, y2 - r, x, y2, p); c.drawLine(x + r, y2 - r, x, y2, p) }
        's' -> { c.drawLine(x, y1, x, y2, p); c.drawLine(x - r, y1 + r, x, y1, p); c.drawLine(x + r, y1 + r, x, y1, p) }
        'x' -> { val y = (y1 + y2) / 2; c.drawLine(x - r, y - r, x + r, y + r, p); c.drawLine(x - r, y + r, x + r, y - r, p) }
        'b', 'c' -> { p.style = Paint.Style.FILL; c.drawCircle(x, if (m == 'b') y2 - r else (y1 + y2) / 2, r, p) }
        'r' -> for (q in -1..1) { val z = x + q * r * .8f; c.drawLine(z, y1, z, y2, p); c.drawLine(z - r * .4f, y2 - r * .4f, z, y2, p); c.drawLine(z + r * .4f, y2 - r * .4f, z, y2, p) }
        else -> c.drawPoint(x, (y1 + y2) / 2, p)
    }
    p.style = Paint.Style.FILL
}

/** El ritmo en grande: una casilla por medio tiempo, con su cuenta (1 y 2 y…). Al tocar una casilla cambia. */
@SuppressLint("ViewConstructor")
class CasillasRitmo(ctx: Context, private var patron: String, private val alCambiar: (String) -> Unit) : View(ctx) {
    private val d = resources.displayMetrics.density; private val p = Paint(Paint.ANTI_ALIAS_FLAG); private val r = RectF()
    var ahora = -1; set(v) { if (field != v) { field = v; invalidate() } }
    private var pasos = Ritmo.cuerpo(patron)
    fun poner(q: String) { patron = q; pasos = Ritmo.cuerpo(q); contentDescription = "Casillas del ritmo: " + pasos.map { Ritmo.signo(it) }.joinToString(" "); invalidate() }
    init { poner(patron) }
    /** Qué cuerda toca el pulgar en «b» y en «c» con el acorde de práctica. */
    var bajos = mapOf('b' to "", 'c' to ""); set(v) { field = v; invalidate() }
    private fun cuenta(i: Int) = if (pasos.length == 12 && pasos[0] == 'R') (if (i == 0) "12" else "$i") else if (pasos.length == 16) (if (i % 4 == 0) "${i / 4 + 1}" else "") else if (Ritmo.rapido(patron)) "${i + 1}" else if (i % 2 == 0) "${i / 2 + 1}" else "y"
    override fun onMeasure(w: Int, h: Int) = setMeasuredDimension(MeasureSpec.getSize(w), (118 * d).toInt())
    override fun onDraw(c: Canvas) {
        val w = width / pasos.length.toFloat()
        for ((i, m) in pasos.withIndex()) {
            r.set(i * w + 2 * d, 2 * d, (i + 1) * w - 2 * d, 84 * d)
            p.style = Paint.Style.FILL; p.color = Color.parseColor(if (i == ahora) "#FFD84D" else if (i % 2 == 0) "#E1F5EE" else "#F1F2F4"); c.drawRoundRect(r, 8 * d, 8 * d, p)
            val cu = bajos[m.lowercaseChar()]; if (!cu.isNullOrEmpty()) { p.color = Color.parseColor("#B3121D"); p.textAlign = Paint.Align.CENTER; p.typeface = Typeface.DEFAULT_BOLD; p.textSize = (if (pasos.length > 8) 15 else 22) * d; c.drawText(cu, r.centerX(), 52 * d, p) }
            else dibujarMano(c, p, m.lowercaseChar(), r.centerX(), (if (m.isUpperCase()) 12 else 24) * d, (if (m.isUpperCase()) 74 else 62) * d, (if (m.isUpperCase()) 7f else if (pasos.length > 8) 3.5f else 5f) * d)
            p.color = Color.parseColor("#1F2328"); p.textAlign = Paint.Align.CENTER; p.typeface = Typeface.DEFAULT_BOLD; p.textSize = (if (pasos.length > 8) 15 else 20) * d
            c.drawText(cuenta(i), r.centerX(), 108 * d, p)
        }
    }
    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.action == MotionEvent.ACTION_UP) { val i = (e.x / width * pasos.length).toInt().coerceIn(pasos.indices); val q = "aAsSxbcr-"
            val n = (if (Ritmo.rapido(patron)) "2" else "") + StringBuilder(pasos).also { it.setCharAt(i, q[(q.indexOf(pasos[i]).coerceAtLeast(0) + 1) % q.length]) }
            if (Ritmo.valido(n)) { poner(n); alCambiar(n) } }
        return true
    }
}

/**
 * ↓↑ Ritmo del rasgueo: enseña cuándo baja la mano, cuándo sube y cuándo es mute; se practica con un acorde y se usa en la canción.
 * JanOceans · JAT – Jorge Andrés Toledo · Cuenca, Ecuador · Dic 2026
 */
class RitmoPantalla(private val a: Activity, private val acorde: Map<Int, Int>?, private val nombre: String, private val sonido: Sonido, private val puesto: String?, private val propio: String?, private val parecido: String?, private var llena: Boolean?, private val alLlenar: (Boolean) -> Unit, private val otras: List<Pair<String, String>>, private val guia: List<Pair<String, Map<Int, Int>>>,
                    private val firma: View, private val usar: (String?) -> Unit, private val salir: () -> Unit) {
    private val main = Handler(Looper.getMainLooper()); private var abierta = true
    private var pasos = puesto ?: propio ?: Ritmo.LISTA[2].pasos; private var vel = 0.0
    private lateinit var casillas: CasillasRitmo; private lateinit var que: TextView; private lateinit var parar: Button; private val botones = ArrayList<Pair<Button, String>>()
    private val VERDE = Color.parseColor("#1B9E5A"); private val CLARO = Color.parseColor("#E1F5EE"); private val OSCURO = Color.parseColor("#085041"); private val TEXTO = Color.parseColor("#1F2328"); private val GRISF = Color.parseColor("#EEEFF1")
    private fun dp(v: Int) = (v * a.resources.displayMetrics.density).toInt()
    private fun texto(t: String, sp: Float, negrita: Boolean = false) = TextView(a).apply { text = t; textSize = sp; setTextColor(TEXTO); if (negrita) typeface = Typeface.DEFAULT_BOLD }
    private fun fondo(f: Int) = GradientDrawable().apply { setColor(f); cornerRadius = dp(12).toFloat() }
    private fun boton(t: String, f: Int, c: Int, h: () -> Unit) = Button(a).apply { text = t; isAllCaps = false; textSize = 17f; setTextColor(c); typeface = Typeface.DEFAULT_BOLD; background = fondo(f); setPadding(dp(8), dp(10), dp(8), dp(10)); stateListAnimator = null; setOnClickListener { h() } }
    private fun abajo(m: Int) = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(m) }
    private fun fila(vararg v: View) = LinearLayout(a).apply { v.forEachIndexed { i, x -> addView(x, LinearLayout.LayoutParams(0, -1, 1f).apply { if (i > 0) marginStart = dp(8) }) } }

    fun abrir() {
        val raiz = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(Color.parseColor("#FBFBFC")); setPadding(dp(14), dp(12), dp(14), dp(4)) }
        raiz.addView(texto("Ritmo del rasgueo", 24f, true))
        casillas = CasillasRitmo(a, pasos) { elegir(it, false) }; (acorde ?: mapOf(1 to 0, 2 to 2, 3 to 2, 4 to 1, 5 to 0)).let { g -> casillas.bajos = mapOf('b' to Ritmo.decirBajo(Ritmo.bajo(g, false)).take(2), 'c' to Ritmo.decirBajo(Ritmo.bajo(g, true)).take(2)) }; raiz.addView(casillas, abajo(8))
        que = texto("", 19f, true); raiz.addView(que, abajo(4))
        raiz.addView(fila(boton("🐢 Lento", CLARO, OSCURO) { tocar(.6) }, boton("🏃 Normal", CLARO, OSCURO) { tocar(1.0) }, boton("⏹ Parar", GRISF, TEXTO) { callar() }.also { parar = it }), abajo(6))
        val cu = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
        if (propio != null) { val b = boton("⭐ El de esta canción   ${Ritmo.cuerpo(propio).map { Ritmo.signo(it) }.joinToString(" ")}\nLo saqué de la grabación" + (if (parecido != null) ". Se parece a: $parecido" else ""), GRISF, TEXTO) { elegir(propio, true) }; botones += b to propio; cu.addView(b, abajo(10)) }
        bPulgar = boton("", GRISF, TEXTO) { if (!pulgar) { pulgar = true; elegir(sinPulgar, true) } else { pulgar = false; elegir(if (Ritmo.conPulgar(sinPulgar)) "a-as-sas" else sinPulgar, true) } }; pintarPulgar(); cu.addView(bPulgar, abajo(10)); cu.addView(texto("El pulgar toca las cuerdas gruesas mientras los dedos rasguean: suena más profesional.", 16f), abajo(4))
        if (guia.isNotEmpty()) { cu.addView(texto("Qué cuerda toca el pulgar", 20f, true), abajo(12)); cu.addView(texto("Primero la de la izquierda; en la mitad del compás, la otra.", 16f), abajo(2))
            for ((n, f) in guia) cu.addView(texto("$n:  ${Ritmo.decirBajo(Ritmo.bajo(f, false))}  →  ${Ritmo.decirBajo(Ritmo.bajo(f, true))}", 19f, true), abajo(4)) }
        if (llena != null) { lateinit var b: Button; fun p() { b.text = if (llena == true) "🔊 Llenar los silencios: SÍ" else "🔇 Llenar los silencios: NO"; b.background = fondo(if (llena == true) CLARO else GRISF); b.setTextColor(if (llena == true) OSCURO else TEXTO) }
            b = boton("", CLARO, OSCURO) { llena = !llena!!; alLlenar(llena!!); p() }; p(); cu.addView(b, abajo(10)); cu.addView(texto("Donde la guitarra se calla, la app rasguea suave el acorde que suena en ese momento.", 16f), abajo(4)) }
        cu.addView(texto("↓  la mano baja, hacia el piso\n↑  la mano sube, solo roza las cuerdas delgadas\n✕  mute: apoya la mano sobre las cuerdas y golpea; suena seco, sin nota\n●  el pulgar toca una cuerda gruesa; los otros dedos rasguean las delgadas\n⇊  rasgueado flamenco: se abren los dedos uno tras otro\n·   la mano pasa por el aire, sin tocar\nFlecha más grande: ese golpe va más fuerte", 17f), abajo(10))
        cu.addView(texto("Truco: la mano nunca se detiene. Baja en los números y sube en las «y».", 17f), abajo(6))
        cu.addView(texto("Elige un ritmo", 20f, true), abajo(12))
        for (r in Ritmo.LISTA) { val b = boton("${r.nombre}   ${Ritmo.cuerpo(r.pasos).map { Ritmo.signo(it) }.joinToString(" ")}\n${r.para}", GRISF, TEXTO) { elegir(r.pasos, true) }; botones += b to r.pasos; cu.addView(b, abajo(6)) }
        if (otras.isNotEmpty()) { cu.addView(texto("De tus otras canciones", 20f, true), abajo(12))
            for ((t, q) in otras.take(30)) { val b = boton("$t\n${Ritmo.cuerpo(q).map { Ritmo.signo(it) }.joinToString(" ")}", GRISF, TEXTO) { elegir(q, true) }; botones += b to q; cu.addView(b, abajo(6)) } }
        cu.addView(texto("¿Tu canción lleva otro? Toca las casillas de arriba para cambiar cada golpe y arma el tuyo.", 17f), abajo(10))
        raiz.addView(ScrollView(a).apply { addView(cu) }, LinearLayout.LayoutParams(-1, 0, 1f))
        if (acorde != null) {
            raiz.addView(boton("✔ Usar este ritmo en la canción", VERDE, Color.WHITE) { callar(); usar(pasos); cerrar(); salir() }, abajo(6))
            if (puesto != null) raiz.addView(boton("↩ Dejarla como la grabación", GRISF, TEXTO) { callar(); usar(null); cerrar(); salir() }, abajo(6))
        } else raiz.addView(texto("Esta canción es de punteo, sin acordes rasgueados: aquí puedes practicar con La menor.", 16f), abajo(6))
        raiz.addView(firma); a.setContentView(raiz); pintar(); decir(-1)
    }
    private fun pintar() { for ((b, p) in botones) { b.background = fondo(if (p == pasos || p == sinPulgar) CLARO else GRISF); b.setTextColor(if (p == pasos || p == sinPulgar) OSCURO else TEXTO) } }
    private fun decir(i: Int) { que.text = if (i < 0) "Acorde: $nombre. Toca 🐢 Lento para practicar" else Ritmo.cuerpo(pasos)[i].let { if (it == '-') "· Pasa sin tocar" else Ritmo.decir(it) } }
    private var pulgar = Ritmo.conPulgar(pasos); private var sinPulgar = pasos; private lateinit var bPulgar: Button
    private fun pintarPulgar() { bPulgar.text = if (pulgar) "Bajos con el pulgar: SÍ" else "Bajos con el pulgar: NO"; bPulgar.background = fondo(if (pulgar) CLARO else GRISF); bPulgar.setTextColor(if (pulgar) OSCURO else TEXTO) }
    private fun elegir(p0: String, suena: Boolean) { sinPulgar = p0; val p = if (pulgar) Ritmo.ponerPulgar(p0) else p0; if (Ritmo.conPulgar(p) && !pulgar) { pulgar = true }; pintarPulgar(); pasos = p; casillas.poner(p); pintar(); if (suena || vel > 0) tocar(if (vel > 0) vel else .6) }
    private fun tocar(v: Double) {
        vel = v; a.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); val p = pasos
        val gs = Ritmo.practica(acorde ?: mapOf(1 to 0, 2 to 2, 3 to 2, 4 to 1, 5 to 0), p, 24); val u = Ritmo.pasoDe(p); val n = Ritmo.cuerpo(p).length; val primero = Ritmo.cuerpo(p).indexOfFirst { it != '-' }
        sonido.tocarTablatura(gs, v, 0, .6) { main.post { if (abierta && vel == v && pasos == p) callar() } }
        main.removeCallbacksAndMessages(null)
        main.post(object : Runnable { override fun run() { if (!abierta || vel == 0.0) return
            sonido.segundoActual()?.let { t -> val i = Math.floorMod(Math.floor(t / u + .05).toInt(), n); if (t < 0 || primero < 0) return@let; casillas.ahora = i; decir(i) }
            main.postDelayed(this, 30) } })
    }
    fun callar() { vel = 0.0; main.removeCallbacksAndMessages(null); sonido.detener(); casillas.ahora = -1; decir(-1) }
    fun cerrar() { if (abierta) { callar(); abierta = false } }
    fun atras() { cerrar(); salir() }
}
