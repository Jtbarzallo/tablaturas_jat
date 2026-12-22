package ec.jat.tablaturas

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.MotionEvent
import android.view.View

/**
 * En qué partes de la canción toca una pista (barras más altas = más notas), con la raya que avanza.
 * Al tocarla, la canción sigue desde ahí.
 * JanOceans · JAT – Jorge Andrés Toledo · Cuenca, Ecuador · Dic 2026
 */
@SuppressLint("ViewConstructor")
class MiniPista(ctx: Context, golpes: List<Tablatura.GolpeVista>, private val total: Double, private val alTocar: (Double) -> Unit) : View(ctx) {
    private val barras = IntArray(90).also { b -> for (g in golpes) b[(g.t / total * b.size).toInt().coerceIn(b.indices)]++ }
    private val alta = barras.max().coerceAtLeast(1)
    private val fondo = Paint().apply { color = Color.parseColor("#F1F3F4") }
    private val tinta = Paint().apply { color = Color.parseColor("#14786E") }
    private val raya = Paint().apply { color = Color.parseColor("#E24B4A"); strokeWidth = 3 * resources.displayMetrics.density }

    /** Segundo que suena (-1 = nada). */
    var ahora = -1.0
        set(v) { if (field != v) { field = v; invalidate() } }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat() / barras.size; val h = height.toFloat()
        c.drawRect(0f, 0f, width.toFloat(), h, fondo)
        for ((i, n) in barras.withIndex()) if (n > 0) c.drawRect(i * w, h * (0.7f - 0.7f * n / alta), (i + 0.8f) * w, h, tinta)
        if (ahora >= 0) { val x = (ahora / total * width).toFloat(); c.drawLine(x, 0f, x, h, raya) }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.action == MotionEvent.ACTION_UP) { alTocar((e.x / width).coerceIn(0f, 0.99f) * total); performClick() }
        return true
    }

    override fun performClick(): Boolean { super.performClick(); return true }
}
