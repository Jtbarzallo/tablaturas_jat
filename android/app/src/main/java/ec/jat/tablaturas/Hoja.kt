package ec.jat.tablaturas

import android.app.Activity
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.util.Locale

/** Lo que comparten las lecciones: la hoja con su cabecera, los botones grandes y la voz que dicta. */
abstract class Hoja(protected val a: Activity, protected val sonido: Sonido) {
    protected val main = Handler(Looper.getMainLooper()); protected val prefs = a.getSharedPreferences("ajustes", Context.MODE_PRIVATE)
    protected lateinit var cuerpo: LinearLayout; protected lateinit var pie: LinearLayout; @Volatile protected var abierta = true
    private var voz: TextToSpeech? = null; private var vozLista = false

    protected val TEXTO = Color.parseColor("#1F2328"); protected val GRIS = Color.parseColor("#5F6670"); protected val VERDE = Color.parseColor("#1B9E5A"); protected val AZUL = Color.parseColor("#14786E"); protected val CLARO = Color.parseColor("#E1F5EE"); protected val OSCURO = Color.parseColor("#085041")
    protected fun dp(v: Int) = (v * a.resources.displayMetrics.density).toInt()
    protected fun texto(t: String, sp: Float, c: Int = TEXTO, negrita: Boolean = false) = TextView(a).apply { text = t; textSize = sp; setTextColor(c); if (negrita) typeface = Typeface.DEFAULT_BOLD }
    protected fun boton(t: String, f: Int, c: Int = Color.WHITE, h: () -> Unit) = Button(a).apply { text = t; isAllCaps = false; textSize = 18f; setTextColor(c); typeface = Typeface.DEFAULT_BOLD; background = GradientDrawable().apply { setColor(f); cornerRadius = dp(12).toFloat() }; setPadding(dp(8), dp(12), dp(8), dp(12)); stateListAnimator = null; setOnClickListener { h() } }
    protected fun abajo(m: Int) = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(m) }
    protected fun fila(vararg v: View) = LinearLayout(a).apply { v.forEachIndexed { i, x -> addView(x, LinearLayout.LayoutParams(0, -1, 1f).apply { if (i > 0) marginStart = dp(8) }) } }

    abstract fun atras()
    open fun callar() { main.removeCallbacksAndMessages(null); voz?.stop(); sonido.detener() }
    fun cerrar() { abierta = false; callar(); voz?.shutdown(); voz = null }

    protected fun pantalla(cab: String, sub: String, avance: Int, total: Int) {
        val raiz = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(Color.parseColor("#FBFBFC")); setPadding(dp(14), dp(10), dp(14), dp(10)) }
        raiz.addView(LinearLayout(a).apply { gravity = Gravity.CENTER_VERTICAL
            addView(boton("←", Color.parseColor("#EEEFF1"), TEXTO) { atras() }.apply { contentDescription = "Salir de la lección" }, LinearLayout.LayoutParams(dp(54), -2))
            addView(LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(10), 0, 0, 0); addView(texto(cab, 21f, negrita = true)); addView(texto(sub, 15f, GRIS).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }) }, LinearLayout.LayoutParams(0, -2, 1f)) })
        if (avance >= 0) raiz.addView(ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal).apply { max = total; progress = avance }, abajo(4))
        cuerpo = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }; pie = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
        raiz.addView(ScrollView(a).apply { addView(cuerpo) }, LinearLayout.LayoutParams(-1, 0, 1f)); raiz.addView(pie)
        a.setContentView(raiz)
    }

    /** Lo dice en voz alta y después hace [despues]. */
    protected fun hablar(t: String, despues: () -> Unit) {
        if (voz == null) { voz = TextToSpeech(a) { r -> main.post { if (!abierta) return@post; vozLista = r == TextToSpeech.SUCCESS && (voz?.setLanguage(Locale("es", "US")) ?: -2) >= 0
            if (vozLista) hablar(t, despues) else Toast.makeText(a, "Tu celular no tiene voz en español. Actívala en Ajustes → Texto a voz.", Toast.LENGTH_LONG).show() } }; return }
        if (!vozLista) return
        voz!!.setSpeechRate(.9f); voz!!.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(u: String?) {}
            @Deprecated("Deprecated in Java") override fun onError(u: String?) {}
            override fun onDone(u: String?) { main.post { if (abierta) despues() } }
        }); voz!!.speak(t.replace("(", "").replace(")", ""), TextToSpeech.QUEUE_FLUSH, null, "h")
    }
}
