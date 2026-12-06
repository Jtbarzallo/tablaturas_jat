package ec.jat.tablaturas

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.util.TypedValue
import android.view.MotionEvent
import android.view.View

/**
 * Dibuja un renglón de tablatura con:
 *  - la línea de tiempo (raya roja) que avanza con la música,
 *  - la nota que toca ahora iluminada en amarillo,
 *  - las notas ya tocadas en gris.
 * Al tocar un número, avisa con [alTocar] (para que suene esa nota).
 * JanOceans · JAT – Jorge Andrés Toledo · Cuenca, Ecuador · Dic 2026
 */
@SuppressLint("ViewConstructor")
class TabView(ctx: Context, val bloque: Tablatura.Bloque, private val alTocar: (Tablatura.GolpeVista, Int?) -> Unit) : View(ctx) {

    private fun sp(v: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, resources.displayMetrics)
    private fun dp(v: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, resources.displayMetrics)

    private val letra = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.MONOSPACE; textSize = sp(18f); color = Color.parseColor("#1F2328") }
    private val negrita = Paint(letra).apply { typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD) }
    private val cuerda = Paint().apply { color = Color.parseColor("#B4B2A9"); strokeWidth = dp(1.2f) }
    private val raya = Paint().apply { color = Color.parseColor("#E24B4A"); strokeWidth = dp(3f) }
    private val amarillo = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FFD84D") }
    private val bordeAmarillo = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#E0A800"); style = Paint.Style.STROKE; strokeWidth = dp(2f) }
    private val tocado = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#E1F5EE") }
    private val fondo = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val fondoActivo = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FFFBEA") }

    private val ancho = letra.measureText("-")
    private val alto = sp(18f) * 1.45f
    private val margen = dp(8f)
    private val nombres = charArrayOf('e', 'B', 'G', 'D', 'A', 'E')   // renglón 0 = 1ª cuerda
    private val renglones = bloque.dibujo.split('\n')

    /** Segundo actual de la canción (null = no suena). */
    var tiempo: Double? = null
        set(v) { field = v; invalidate() }
    /** Golpe elegido a mano (al tocar un número). */
    var elegido: Int = -1
        set(v) { field = v; invalidate() }

    /** ¿Este renglón es el que está sonando? */
    fun contiene(t: Double, siguiente: Double?): Boolean =
        bloque.golpes.isNotEmpty() && t >= bloque.golpes.first().t - 0.05 && (siguiente == null || t < siguiente - 0.05)

    /** Golpe que suena en el segundo [t] (el último que ya empezó). */
    fun golpeEn(t: Double): Int {
        var k = -1
        for ((i, g) in bloque.golpes.withIndex()) if (g.t <= t + 0.03) k = i
        return k
    }

    private fun xCol(col: Int) = margen + col * ancho
    private fun yRenglon(r: Int) = margen + alto * (r + 0.5f)

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val largo = renglones.maxOf { it.length }
        setMeasuredDimension(maxOf(MeasureSpec.getSize(widthMeasureSpec), (margen * 2 + largo * ancho).toInt()), (margen * 2 + alto * 6).toInt())
    }

    override fun onDraw(c: Canvas) {
        val t = tiempo
        val activo = t != null && bloque.golpes.isNotEmpty() && t >= bloque.golpes.first().t - 0.05
        c.drawRoundRect(RectF(0f, 0f, width.toFloat(), height.toFloat()), dp(8f), dp(8f), if (activo) fondoActivo else fondo)
        val fm = letra.fontMetrics
        val base = -(fm.ascent + fm.descent) / 2
        // cuerdas
        val largo = renglones.maxOf { it.length }
        for (r in 0 until 6) {
            val y = yRenglon(r)
            c.drawText(nombres[r].toString(), margen, y + base, negrita)
            c.drawLine(xCol(2), y, xCol(largo), y, cuerda)
        }
        val actual = if (t != null) golpeEn(t) else -1
        // números
        for ((i, g) in bloque.golpes.withIndex()) {
            for ((cu, tr) in g.cuerdas) {
                val r = 5 - cu
                val txt = tr.toString()
                val x = xCol(g.col); val y = yRenglon(r)
                val w = ancho * txt.length
                val rect = RectF(x - dp(3f), y - alto * 0.45f, x + w + dp(3f), y + alto * 0.45f)
                when {
                    i == actual || i == elegido -> { c.drawRoundRect(rect, dp(9f), dp(9f), amarillo); c.drawRoundRect(rect, dp(9f), dp(9f), bordeAmarillo) }
                    actual >= 0 && i < actual -> c.drawRoundRect(rect, dp(9f), dp(9f), tocado)
                    else -> c.drawRect(rect.left + dp(2f), y - dp(2f), rect.right - dp(2f), y + dp(2f), fondo)   // tapar la cuerda bajo el número
                }
                c.drawText(txt, x, y + base, negrita)
            }
        }
        // línea de tiempo: entre el golpe actual y el siguiente, según el segundo
        if (t != null && activo && actual >= 0) {
            val g = bloque.golpes[actual]
            val sig = bloque.golpes.getOrNull(actual + 1)
            val x = if (sig != null && sig.t > g.t) {
                val f = ((t - g.t) / (sig.t - g.t)).coerceIn(0.0, 1.0).toFloat()
                xCol(g.col) + ancho / 2 + (xCol(sig.col) - xCol(g.col)) * f
            } else xCol(g.col) + ancho / 2
            c.drawLine(x, dp(2f), x, height - dp(2f), raya)
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.action == MotionEvent.ACTION_DOWN) return true
        if (e.action != MotionEvent.ACTION_UP) return super.onTouchEvent(e)
        // golpe más cercano a donde tocó
        var mejor = -1; var dist = Float.MAX_VALUE
        for ((i, g) in bloque.golpes.withIndex()) {
            val d = kotlin.math.abs(e.x - (xCol(g.col) + ancho))
            if (d < dist) { dist = d; mejor = i }
        }
        if (mejor < 0 || dist > ancho * 3) return true
        // cuerda tocada (si en esa cuerda hay número, suena solo esa nota; si no, todo el golpe)
        val r = ((e.y - margen) / alto).toInt().coerceIn(0, 5)
        val cu = 5 - r
        val g = bloque.golpes[mejor]
        elegido = mejor
        alTocar(g, if (g.cuerdas.containsKey(cu)) cu else null)
        performClick()
        return true
    }

    override fun performClick(): Boolean { super.performClick(); return true }
}
