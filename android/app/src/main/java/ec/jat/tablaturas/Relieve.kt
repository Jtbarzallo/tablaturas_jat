package ec.jat.tablaturas

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.StateListDrawable

/**
 * El relieve de la app, dibujado por código: botones que se hunden al tocarlos y fondo con luz desde arriba.
 * JanOceans · JAT – Jorge Andrés Toledo · Cuenca, Ecuador · Ene 2027
 */
object Relieve {
    /** Mezcla [c] con blanco (f > 0) o con negro (f < 0). */
    fun tono(c: Int, f: Float): Int { val a = if (f > 0) 255 else 0; val k = Math.abs(f); fun m(x: Int): Int { return (x + (a - x) * k).toInt() }
        return Color.rgb(m(Color.red(c)), m(Color.green(c)), m(Color.blue(c))) }
    private fun cara(c: Int, r: Float, arriba: Float) = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(tono(c, arriba), c)).apply { cornerRadius = r }
    fun boton(x: Context, c: Int): Drawable { val d = x.resources.displayMetrics.density; val r = 13 * d; val alto = (3.5f * d).toInt(); val canto = tono(c, if (Color.luminance(c) > .6f) -.17f else -.32f)
        fun capa(cara: GradientDrawable, up: Int) = LayerDrawable(arrayOf(GradientDrawable().apply { setColor(canto); cornerRadius = r }, cara)).apply { setLayerInset(0, 0, alto, 0, 0); setLayerInset(1, 0, up, 0, alto - up) }
        return StateListDrawable().apply { addState(intArrayOf(android.R.attr.state_pressed), capa(cara(tono(c, -.06f), r, 0f), alto)); addState(intArrayOf(), capa(cara(c, r, if (Color.luminance(c) > .6f) .75f else .2f), 0)) } }
    fun tarjeta(x: Context, c: Int = Color.WHITE, borde: Int = Color.parseColor("#DCE5E1"), ancho: Int = 1) = cara(c, 14 * x.resources.displayMetrics.density, .5f).apply { setStroke((ancho * x.resources.displayMetrics.density).toInt(), borde) }
    fun fondo() = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(Color.parseColor("#FAFCFB"), Color.parseColor("#DFEBE6")))
}
