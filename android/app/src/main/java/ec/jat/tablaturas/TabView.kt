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
 *  - el nombre del acorde encima (Am, C, G7…); al tocarlo suena y se dice "La menor",
 *  - la línea de tiempo (raya roja) que avanza con la música,
 *  - la nota que toca ahora iluminada en amarillo y las ya tocadas en verde claro,
 *  - si se elige, cada cuerda con su color (para no confundir líneas).
 * [tam] = tamaño de letra (sp). Al tocar un número, avisa con [alTocar] (para que suene esa nota).
 * JanOceans · JAT – Jorge Andrés Toledo · Cuenca, Ecuador · Dic 2026
 */
@SuppressLint("ViewConstructor")
class TabView(
    ctx: Context,
    val bloque: Tablatura.Bloque,
    tam: Float,
    private val colores: Boolean,
    /** índice del golpe en este renglón → acorde que empieza ahí */
    private val acordes: Map<Int, Acordes.Acorde>,
    private val alTocar: (Tablatura.GolpeVista, Int?) -> Unit,
    private val alTocarAcorde: (Acordes.Acorde) -> Unit,
) : View(ctx) {

    companion object {
        /** Color de cada cuerda (0 = 6ª Mi grave … 5 = 1ª Mi agudo), oscuros para que se lean sobre blanco. */
        /** Notas arregladas al unir guitarras. */
        val NARANJA = Color.parseColor("#E8590C")
        val COLOR_CUERDA = intArrayOf(
            Color.parseColor("#C62828"),   // 6ª Mi grave: rojo
            Color.parseColor("#A66A00"),   // 5ª La: mostaza
            Color.parseColor("#1565C0"),   // 4ª Re: azul
            Color.parseColor("#D2560B"),   // 3ª Sol: naranja
            Color.parseColor("#2E7D32"),   // 2ª Si: verde
            Color.parseColor("#6A1B9A"),   // 1ª Mi agudo: morado
        )
    }

    private fun sp(v: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v, resources.displayMetrics)
    private fun dp(v: Float) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, resources.displayMetrics)

    private val letra = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.MONOSPACE; textSize = sp(tam); color = Color.parseColor("#1F2328") }
    private val negrita = Paint(letra).apply { typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD) }
    private val pAcorde = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.DEFAULT_BOLD; textSize = sp(tam); color = Color.parseColor("#0B5E8E") }
    private val fondoAcorde = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#E6F1FB") }
    private val cuerda = Paint().apply { color = Color.parseColor("#B4B2A9"); strokeWidth = dp(1.2f) }
    private val raya = Paint().apply { color = Color.parseColor("#E24B4A"); strokeWidth = dp(2f); alpha = 90 }
    private val amarillo = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FFD84D") }
    private val bordeAmarillo = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#E0A800"); style = Paint.Style.STROKE; strokeWidth = dp(2f) }
    private val tocado = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#E1F5EE") }
    private val fondo = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val fondoActivo = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FFFBEA") }
    private val bordeBucle = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#14786E"); style = Paint.Style.STROKE; strokeWidth = dp(3f) }

    private val ancho = letra.measureText("-")
    private val alto = sp(tam) * 1.45f
    private val margen = dp(8f)
    /** Espacio arriba para los nombres de acordes (solo si este renglón tiene alguno). */
    private val altoAcordes = if (acordes.isNotEmpty()) alto * 1.1f else 0f
    /** Fila de flechas de la mano (↓ ↑ ✕), solo si este renglón tiene rasgueos. */
    private val conMano = bloque.golpes.any { it.mano != null }
    private val arriba = altoAcordes + if (conMano) alto * 1.15f else 0f
    private val pMano = Paint(Paint.ANTI_ALIAS_FLAG)
    private val nombres = charArrayOf('e', 'B', 'G', 'D', 'A', 'E')   // renglón 0 = 1ª cuerda
    private val renglones = bloque.dibujo.split('\n')
    private val zonasAcorde = ArrayList<Pair<RectF, Acordes.Acorde>>()

    /** Segundo actual de la canción (null = no suena). */
    var tiempo: Double? = null
        set(v) { field = v; invalidate() }
    /** Golpe elegido a mano (al tocar un número). */
    var elegido: Int = -1
        set(v) { field = v; invalidate() }
    /** La bolita salta en la nota elegida: espera a que la toques. */
    var salta = false
        set(v) { field = v; invalidate() }
    /** La nota elegida sonó mal: se pinta de rojo. */
    var malo = false
        set(v) { field = v; invalidate() }
    private val rb = alto * .27f
    private val bola = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = android.graphics.RadialGradient(-rb * .35f, -rb * .4f, rb * 1.5f, intArrayOf(Color.parseColor("#FFB199"), Color.parseColor("#E8390E"), Color.parseColor("#8E1B02")), floatArrayOf(0f, .5f, 1f), android.graphics.Shader.TileMode.CLAMP) }
    private val sombra = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x33000000 }
    private val rojo = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FF9E99") }
    private val bordeRojo = Paint(bordeAmarillo).apply { color = Color.parseColor("#C62828") }
    init { outlineProvider = object : android.view.ViewOutlineProvider() { override fun getOutline(v: View, o: android.graphics.Outline) = o.setRoundRect(0, 0, v.width, v.height, dp(10f)) }; elevation = dp(3f) }
    private fun xNota(g: Tablatura.GolpeVista) = xCol(g.col) + ancho * (if (g.mano == 'x') 1 else g.cuerdas.values.maxOf { it.toString().length }) / 2
    private fun yNota(g: Tablatura.GolpeVista) = yRenglon(5 - g.cuerdas.keys.max()) - alto * .42f - rb
    private fun pelota(c: Canvas, x: Float, y: Float, piso: Float) { c.drawOval(RectF(x - rb * .8f, piso + rb * .8f, x + rb * .8f, piso + rb * 1.15f), sombra); c.save(); c.translate(x, maxOf(rb + 1, y)); c.drawCircle(0f, 0f, rb, bola); c.restore() }
    /** Este renglón está dentro del pedazo que se repite. */
    var enBucle = false
        set(v) { field = v; invalidate() }

    /** Golpe que suena en el segundo [t] (el último que ya empezó). */
    fun golpeEn(t: Double): Int {
        var k = -1
        for ((i, g) in bloque.golpes.withIndex()) if (g.t <= t + 0.03) k = i
        return k
    }

    private fun xCol(col: Int) = margen + col * ancho
    private fun yRenglon(r: Int) = margen + arriba + alto * (r + 0.5f)

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val largo = renglones.maxOf { it.length }
        setMeasuredDimension(maxOf(MeasureSpec.getSize(widthMeasureSpec), (margen * 2 + largo * ancho).toInt()), (margen * 2 + arriba + alto * 6).toInt())
    }

    override fun onDraw(c: Canvas) {
        val t = tiempo
        val activo = t != null && bloque.golpes.isNotEmpty() && t >= bloque.golpes.first().t - 0.05
        val caja = RectF(0f, 0f, width.toFloat(), height.toFloat())
        c.drawRoundRect(caja, dp(8f), dp(8f), if (activo) fondoActivo else fondo)
        if (enBucle) c.drawRoundRect(RectF(dp(1.5f), dp(1.5f), width - dp(1.5f), height - dp(1.5f)), dp(8f), dp(8f), bordeBucle)
        val fm = letra.fontMetrics
        val base = -(fm.ascent + fm.descent) / 2
        // nombres de acordes
        zonasAcorde.clear()
        val orden = acordes.keys.sorted()
        for ((n, i) in orden.withIndex()) {
            val a = acordes.getValue(i)
            val g = bloque.golpes.getOrNull(i) ?: continue
            val x = xCol(g.col) - dp(2f)
            // si el acorde siguiente está muy cerca, la letra se angosta para que no se corte el nombre
            pAcorde.textScaleX = 1f
            val hay = orden.getOrNull(n + 1)?.let { bloque.golpes.getOrNull(it) }?.let { xCol(it.col) - x - dp(9f) } ?: (width - x - dp(5f))
            val nombre = if (hay < pAcorde.measureText(a.simbolo) * 0.65f) a.simbolo.substringBefore('/') else a.simbolo   // sin espacio: sin el bajo
            pAcorde.textScaleX = (hay / pAcorde.measureText(nombre)).coerceIn(0.5f, 1f)
            val w = pAcorde.measureText(nombre)
            val r = RectF(x - dp(4f), margen * 0.4f, x + w + dp(4f), margen * 0.4f + alto)
            c.drawRoundRect(r, dp(6f), dp(6f), fondoAcorde)
            c.drawText(nombre, x, r.centerY() + base, pAcorde)
            zonasAcorde.add(r to a)
        }
        // cuerdas
        val largo = renglones.maxOf { it.length }
        for (r in 0 until 6) {
            val y = yRenglon(r)
            val col = if (colores) COLOR_CUERDA[5 - r] else Color.parseColor("#1F2328")
            negrita.color = col
            c.drawText(nombres[r].toString(), margen, y + base, negrita)
            cuerda.color = if (colores) (col and 0x00FFFFFF) or 0x66000000 else Color.parseColor("#B4B2A9")
            c.drawLine(xCol(2), y, xCol(largo), y, cuerda)
        }
        val actual = if (t != null) golpeEn(t) else -1
        // números
        for ((i, g) in bloque.golpes.withIndex()) {
            g.mano?.let { m ->
                val x = xCol(g.col) + ancho / 2; val y = margen + altoAcordes
                if (i == actual || i == elegido) c.drawRoundRect(RectF(x - ancho, y - dp(1f), x + ancho, y + alto), dp(6f), dp(6f), amarillo)
                if (m == 'b') { pMano.style = Paint.Style.FILL; pMano.color = Color.parseColor("#B3121D"); pMano.textAlign = Paint.Align.CENTER; pMano.typeface = Typeface.DEFAULT_BOLD; pMano.textSize = alto * .8f; c.drawText("${6 - g.cuerdas.keys.first()}ª", x, y + alto * .8f, pMano) }      // el pulgar: qué cuerda gruesa toca
                else dibujarMano(c, pMano, m, x, y + alto * .14f, y + alto * .86f, dp(2.6f))
            }
            for ((cu, tr) in g.cuerdas) {
                val r = 5 - cu
                val txt = if (g.mano == 'x') "x" else tr.toString()
                val x = xCol(g.col); val y = yRenglon(r)
                val w = ancho * txt.length
                val rect = RectF(x - dp(3f), y - alto * 0.45f, x + w + dp(3f), y + alto * 0.45f)
                when {
                    i == actual || i == elegido -> { c.drawRoundRect(rect, dp(9f), dp(9f), if (malo) rojo else amarillo); c.drawRoundRect(rect, dp(9f), dp(9f), if (malo) bordeRojo else bordeAmarillo) }
                    actual >= 0 && i < actual -> c.drawRoundRect(rect, dp(9f), dp(9f), tocado)
                    else -> c.drawRect(rect.left + dp(2f), y - dp(2f), rect.right - dp(2f), y + dp(2f), fondo)   // tapar la cuerda bajo el número
                }
                negrita.color = if (g.nota != null) NARANJA else if (colores) COLOR_CUERDA[cu] else Color.parseColor("#1F2328")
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
            c.drawLine(x, arriba + dp(2f), x, height - dp(2f), raya)
            // la bolita: cae en cada nota justo cuando suena; si la siguiente demora, rebota en su sitio y después salta
            val y0 = yNota(g); val falta = (sig?.t ?: 1e9) - t; val alta = alto * 1.25f; val x0 = xNota(g)
            if (sig != null && (sig.t - g.t <= 1.2 || falta < .8)) { val f = (if (sig.t - g.t <= 1.2) (t - g.t) / (sig.t - g.t) else 1 - falta / .8).coerceIn(0.0, 1.0).toFloat(); val y1 = yNota(sig); val piso = y0 + (y1 - y0) * f
                pelota(c, x0 + (xNota(sig) - x0) * f, piso - 4 * f * (1 - f) * alta, piso) }
            else pelota(c, x0, y0 - Math.abs(Math.sin(Math.PI * (t - g.t).coerceAtLeast(0.0) / .6)).toFloat() * alta * .45f, y0)
        } else if (salta) bloque.golpes.getOrNull(elegido)?.let { g ->
            pelota(c, xNota(g), yNota(g) - Math.abs(Math.sin(android.os.SystemClock.uptimeMillis() / 230.0)).toFloat() * alto * .6f, yNota(g)); postInvalidateDelayed(30) }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.action == MotionEvent.ACTION_DOWN) return true
        if (e.action != MotionEvent.ACTION_UP) return super.onTouchEvent(e)
        // ¿tocó el nombre de un acorde?
        zonasAcorde.firstOrNull { it.first.contains(e.x, e.y) }?.let { alTocarAcorde(it.second); performClick(); return true }
        if (e.y < arriba) return true
        // golpe más cercano a donde tocó
        var mejor = -1; var dist = Float.MAX_VALUE
        for ((i, g) in bloque.golpes.withIndex()) {
            val d = kotlin.math.abs(e.x - (xCol(g.col) + ancho))
            if (d < dist) { dist = d; mejor = i }
        }
        if (mejor < 0 || dist > ancho * 3) return true
        // cuerda tocada (si en esa cuerda hay número, suena solo esa nota; si no, todo el golpe)
        val r = ((e.y - margen - arriba) / alto).toInt().coerceIn(0, 5)
        val cu = 5 - r
        val g = bloque.golpes[mejor]
        elegido = mejor
        alTocar(g, if (g.cuerdas.containsKey(cu)) cu else null)
        performClick()
        return true
    }

    override fun performClick(): Boolean { super.performClick(); return true }
}
