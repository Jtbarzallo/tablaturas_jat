package ec.jat.tablaturas

import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.MediaPlayer
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import java.util.Locale

/** 🎸 El brazo de la guitarra, puesto igual que la tablatura (arriba la cuerda más delgada). Los círculos dicen dónde pisar y con qué dedo. */
@SuppressLint("ViewConstructor")
class Diapason(ctx: Context, private val alTocar: ((Int, Int) -> Unit)? = null) : View(ctx) {
    private val d = resources.displayMetrics.density; private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    var ini = 1; var cuerdas: Map<Int, Int> = emptyMap(); var dedos: Map<Int, Int> = emptyMap(); var pista: Pair<Int, Int>? = null
    fun poner(c: Map<Int, Int>, de: Map<Int, Int>, desde: Int) { cuerdas = c; dedos = de; ini = desde; contentDescription = "Brazo de la guitarra: " + c.entries.joinToString { "cuerda ${6 - it.key} traste ${it.value}" }; invalidate() }
    private val izq get() = 62 * d
    private val casilla get() = (width - izq - 6 * d) / 5
    private val fila get() = (height - 30 * d) / 6
    override fun onMeasure(w: Int, h: Int) = setMeasuredDimension(MeasureSpec.getSize(w), (222 * d).toInt())
    override fun onDraw(c: Canvas) {
        val alto = fila * 6
        p.style = Paint.Style.FILL; p.color = Color.parseColor("#EBD9BF"); c.drawRect(izq, 0f, izq + casilla * 5, alto, p)
        for (f in 0..5) { p.color = Color.parseColor(if (f == 0 && ini == 1) "#2B2B2B" else "#9A8466"); p.strokeWidth = (if (f == 0 && ini == 1) 7 else 2.5f.toInt()) * d; c.drawLine(izq + f * casilla, 0f, izq + f * casilla, alto, p) }
        p.textAlign = Paint.Align.CENTER; p.typeface = Typeface.DEFAULT_BOLD
        for (f in 0 until 5) { p.color = Color.parseColor("#1F2328"); p.textSize = 17 * d; c.drawText("${ini + f}", izq + (f + .5f) * casilla, height - 8 * d, p) }
        for (r in 0 until 6) { val cu = 5 - r; val y = (r + .5f) * fila; val toca = cu in cuerdas
            p.color = if (toca) TabView.COLOR_CUERDA[cu] else Color.parseColor("#A79F92"); p.strokeWidth = (1.4f + r * .55f) * d; c.drawLine(izq, y, izq + casilla * 5, y, p)
            p.textSize = 16 * d; p.color = if (toca) TabView.COLOR_CUERDA[cu] else Color.parseColor("#8A8F96"); c.drawText("${r + 1}", 11 * d, y + 6 * d, p) }
        for ((cu, tr) in cuerdas) { val y = (5 - cu + .5f) * fila; val r = minOf(fila * .47f, 17 * d); p.color = TabView.COLOR_CUERDA[cu]
            if (tr == 0) { p.style = Paint.Style.STROKE; p.strokeWidth = 3 * d; c.drawCircle(40 * d, y, r * .85f, p); p.style = Paint.Style.FILL; p.textSize = 17 * d; c.drawText("0", 40 * d, y + 6 * d, p) }
            else if (tr - ini in 0..4) { val x = izq + (tr - ini + .5f) * casilla; c.drawCircle(x, y, r, p); p.color = Color.WHITE; p.textSize = 19 * d; c.drawText("${dedos[cu] ?: ""}", x, y + 7 * d, p) } }
        pista?.let { (cu, tr) -> p.style = Paint.Style.STROKE; p.strokeWidth = 4 * d; p.color = Color.parseColor("#C62828"); val x = if (tr == 0) 40 * d else izq + (tr - ini + .5f) * casilla; c.drawCircle(x, (5 - cu + .5f) * fila, 15 * d, p); p.style = Paint.Style.FILL }
    }
    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(e: MotionEvent): Boolean {
        val f = alTocar ?: return false
        if (e.action == MotionEvent.ACTION_UP) { val r = (e.y / fila).toInt(); if (r in 0..5) f(5 - r, if (e.x < izq) 0 else ini + ((e.x - izq) / casilla).toInt().coerceIn(0, 4)) }
        return true
    }
}

/**
 * 🎓 Aprender paso a paso: la canción en pedazos de cuatro golpes. Primero nota por nota, después el pedazo junto y lento, y al final normal.
 * No hace falta saber leer nada: empieza explicando la tablatura desde cero, con una práctica.
 * JanOceans · JAT – Jorge Andrés Toledo · Cuenca, Ecuador · Dic 2026
 */
class Paso(private val a: Activity, private val titulo: String, gs: List<Tablatura.GolpeVista>, private val audio: Uri?, private val sonido: Sonido, avance: Set<Int>,
           private val guardar: (Set<Int>) -> Unit, private val salir: () -> Unit) {
    private val main = Handler(Looper.getMainLooper()); private val prefs = a.getSharedPreferences("ajustes", Context.MODE_PRIVATE)
    private val todos = gs.filter { it.voz == 0 && it.cuerdas.isNotEmpty() }; private val ps = Leccion.pedazos(todos); private val dedos = Leccion.dedos(todos)
    private val inicio = IntArray(ps.size).also { var n = 0; for (i in ps.indices) { it[i] = n; n += ps[i].golpes.size } }
    private val sabe = HashSet(avance.filter { it in ps.indices }); private var k = ps.indices.firstOrNull { !sabido(it) } ?: 0; private var n = 0
    private var vista = ""; private var abierta = true; private var mp: MediaPlayer? = null; private var tabs = listOf<TabView>(); private var fin = 0.0
    private lateinit var brazo: Diapason; private lateinit var frase: TextView; private lateinit var cuerpo: LinearLayout; private lateinit var pie: LinearLayout
    private var voz: TextToSpeech? = null; private var vozLista = false; private var dicta = false

    private val TEXTO = Color.parseColor("#1F2328"); private val GRIS = Color.parseColor("#5F6670"); private val VERDE = Color.parseColor("#1B9E5A"); private val AZUL = Color.parseColor("#14786E"); private val CLARO = Color.parseColor("#E1F5EE"); private val OSCURO = Color.parseColor("#085041")
    private fun dp(v: Int) = (v * a.resources.displayMetrics.density).toInt()
    private fun texto(t: String, sp: Float, c: Int = TEXTO, negrita: Boolean = false) = TextView(a).apply { text = t; textSize = sp; setTextColor(c); if (negrita) typeface = Typeface.DEFAULT_BOLD }
    private fun boton(t: String, f: Int, c: Int = Color.WHITE, h: () -> Unit) = Button(a).apply { text = t; isAllCaps = false; textSize = 18f; setTextColor(c); typeface = Typeface.DEFAULT_BOLD; background = GradientDrawable().apply { setColor(f); cornerRadius = dp(12).toFloat() }; setPadding(dp(8), dp(12), dp(8), dp(12)); stateListAnimator = null; setOnClickListener { h() } }
    private fun abajo(m: Int) = LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(m) }
    private fun fila(vararg v: View) = LinearLayout(a).apply { v.forEachIndexed { i, x -> addView(x, LinearLayout.LayoutParams(0, -1, 1f).apply { if (i > 0) marginStart = dp(8) }) } }
    private fun sabido(i: Int): Boolean = i in sabe || ps[i].igualA in sabe
    private fun midis(g: Tablatura.GolpeVista) = g.cuerdas.map { (c, t) -> Tablatura.alAire(c) + t }
    private fun ventana(gs: List<Tablatura.GolpeVista>, g: Tablatura.GolpeVista): Int { val t = gs.flatMap { it.cuerdas.values }.filter { it > 0 }; if (t.isEmpty() || t.max() <= 5) return 1; if (t.max() - t.min() <= 4) return t.min(); val q = g.cuerdas.values.filter { it > 0 }; return if (q.isEmpty() || q.max() <= 5) 1 else q.min() }

    fun abrir() { a.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); if (!prefs.getBoolean("sabeLeer", false)) explicar(0) else pedazo() }
    /** Atrás del celular. */
    fun atras() { cerrar(); salir() }
    fun cerrar() { abierta = false; callar(); voz?.shutdown(); voz = null }
    fun callar() { dicta = false; main.removeCallbacksAndMessages(null); voz?.stop(); sonido.detener(); try { mp?.release() } catch (e: Exception) {}; mp = null; for (t in tabs) t.tiempo = null }

    private fun pantalla(cab: String, sub: String, avance: Int = -1) {
        val raiz = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(Color.parseColor("#FBFBFC")); setPadding(dp(14), dp(10), dp(14), dp(10)) }
        raiz.addView(LinearLayout(a).apply { gravity = Gravity.CENTER_VERTICAL
            addView(boton("←", Color.parseColor("#EEEFF1"), TEXTO) { atras() }.apply { contentDescription = "Salir de la lección" }, LinearLayout.LayoutParams(dp(54), -2))
            addView(LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(10), 0, 0, 0); addView(texto(cab, 21f, negrita = true)); addView(texto(sub, 15f, GRIS).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END }) }, LinearLayout.LayoutParams(0, -2, 1f)) })
        if (avance >= 0) raiz.addView(ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal).apply { max = ps.size; progress = avance }, abajo(4))
        cuerpo = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }; pie = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }
        raiz.addView(ScrollView(a).apply { addView(cuerpo) }, LinearLayout.LayoutParams(-1, 0, 1f)); raiz.addView(pie)
        a.setContentView(raiz)
    }

    // ---------------- ❓ Cómo se lee una tablatura ----------------

    private val EJ = listOf(Tablatura.GolpeVista(0.0, 0, mapOf(4 to 3)), Tablatura.GolpeVista(.6, 0, mapOf(5 to 0)), Tablatura.GolpeVista(1.2, 0, mapOf(3 to 2)))
    private fun dibujo(gs: List<Tablatura.GolpeVista>, elegido: Int, tam: Float = 26f): TabView { val b = Tablatura.bloquesDe(gs, 60)[0].let { x -> x.copy(dibujo = x.dibujo.split('\n').joinToString("\n") { l -> l.padEnd(16, '-') }) }; return TabView(a, b, tam, true, emptyMap(), { g, _ -> sonido.tocar(midis(g)) }, {}).apply { this.elegido = elegido } }

    private fun explicar(p: Int) {
        callar(); vista = "leer"; pantalla("❓ Cómo se lee", "Paso ${p + 1} de 5")
        fun sigue(t: String = "Entendí, siguiente ▶") = pie.addView(boton(t, VERDE) { explicar(p + 1) }, abajo(8))
        fun grande(t: String) = cuerpo.addView(texto(t, 20f), abajo(12))
        when (p) {
            0 -> { grande("Una tablatura es un dibujo de las 6 cuerdas de tu guitarra. Sirve para tocar sin saber leer notas."); cuerpo.addView(dibujo(listOf(EJ[1]), -1), abajo(12))
                grande("Cada raya es una cuerda:"); grande("• La raya de ARRIBA es la cuerda 1, la más delgada."); grande("• La raya de ABAJO es la cuerda 6, la más gruesa."); grande("Parece al revés, pero es lo que ves si te acuestas la guitarra en las piernas."); grande("Las letras de la izquierda son el nombre de cada cuerda. No hace falta aprenderlas: fíjate en el color y en contar las rayas."); sigue() }
            1 -> { grande("El número dice en qué traste pisas esa cuerda. Los trastes son los espacios entre las barritas de metal; el 1 es el que está junto a la cabeza de la guitarra."); cuerpo.addView(dibujo(listOf(EJ[0]), 0), abajo(12))
                grande("Aquí: el 3 está en la segunda raya. Pisa la cuerda 2 en el traste 3, donde está el círculo:"); cuerpo.addView(Diapason(a).apply { poner(mapOf(4 to 3), emptyMap(), 1) }, abajo(8)); pie.addView(boton("🔊 Oír cómo suena", CLARO, OSCURO) { sonido.tocar(midis(EJ[0])) }, abajo(8)); sigue() }
            2 -> { grande("El 0 significa «al aire»: tocas la cuerda sin pisar nada."); cuerpo.addView(dibujo(listOf(EJ[1]), 0), abajo(12)); cuerpo.addView(Diapason(a).apply { poner(mapOf(5 to 0), emptyMap(), 1) }, abajo(8)); pie.addView(boton("🔊 Oír cómo suena", CLARO, OSCURO) { sonido.tocar(midis(EJ[1])) }, abajo(8)); sigue() }
            3 -> { grande("Se lee de izquierda a derecha, como un texto. Primero este número, después el que sigue."); cuerpo.addView(dibujo(EJ, 0), abajo(12)); grande("Si hay números uno encima de otro, se tocan todos juntos: es un acorde."); cuerpo.addView(dibujo(listOf(Tablatura.GolpeVista(0.0, 0, mapOf(1 to 0, 2 to 2, 3 to 2, 4 to 1, 5 to 0))), 0), abajo(12))
                grande("En las lecciones, el dibujo del brazo trae un número dentro del círculo: es el DEDO con que pisas. 1 índice, 2 medio, 3 anular, 4 meñique."); cuerpo.addView(Diapason(a).apply { poner(mapOf(1 to 0, 2 to 2, 3 to 2, 4 to 1, 5 to 0), mapOf(2 to 2, 3 to 3, 4 to 1), 1) }, abajo(8)); sigue("Entendí, quiero practicar ▶") }
            else -> practicar(0)
        }
    }

    private fun practicar(q: Int) {
        val g = listOf(mapOf(4 to 3), mapOf(5 to 0), mapOf(3 to 2)).getOrNull(q)
        if (g == null) { prefs.edit().putBoolean("sabeLeer", true).apply(); pantalla("🎉 ¡Ya sabes leerla!", "Paso 5 de 5"); cuerpo.addView(texto("Eso es todo lo que hay que saber. Ahora la canción, de a poquito.", 21f), abajo(20)); pie.addView(boton("Empezar la canción ▶", VERDE) { pedazo() }, abajo(8)); return }
        vista = "leer"; pantalla("✋ Te toca a ti", "Pregunta ${q + 1} de 3")
        cuerpo.addView(texto("¿Dónde se toca este número?", 20f, negrita = true), abajo(10)); cuerpo.addView(dibujo(listOf(Tablatura.GolpeVista(0.0, 0, g)), 0), abajo(8))
        cuerpo.addView(texto("Tócalo en el brazo de la guitarra. Si es al aire, toca a la izquierda.", 17f, GRIS), abajo(10))
        val r = texto("", 20f, negrita = true); val (c, t) = g.entries.first()
        lateinit var br: Diapason; br = Diapason(a) { cu, tr ->
            if (cu == c && tr == t) { br.pista = null; br.poner(g, emptyMap(), 1); sonido.tocar(listOf(Tablatura.alAire(c) + t)); r.setTextColor(VERDE); r.text = "✔ ¡Eso es! Cuerda ${6 - c}, ${if (t == 0) "al aire" else "traste $t"}."; pie.removeAllViews(); pie.addView(boton("Siguiente ▶", VERDE) { practicar(q + 1) }, abajo(8)) }
            else if (br.cuerdas.isEmpty()) { br.pista = cu to tr; br.invalidate(); r.setTextColor(Color.parseColor("#B3261E")); r.text = if (cu != c) "Ahí es la cuerda ${6 - cu}. Cuenta las rayas desde arriba: el número está en la raya ${6 - c}." else "La cuerda está bien. Fíjate en el número: dice $t." } }
        br.contentDescription = "Brazo para responder"; cuerpo.addView(br, abajo(8)); cuerpo.addView(r, abajo(8))
    }

    // ---------------- 🎓 Un pedazo: nota por nota ----------------

    private fun cabeza() = "Pedazo ${k + 1} de ${ps.size}"
    private fun sub() = "Ya sabes ${ps.indices.count { sabido(it) }} · $titulo"
    private fun ponerTab(gs: List<Tablatura.GolpeVista>) { val ancho = ((a.resources.displayMetrics.widthPixels - dp(44)) / (Paint().apply { typeface = Typeface.MONOSPACE; textSize = 23f * a.resources.displayMetrics.scaledDensity }.measureText("-"))).toInt()
        tabs = Tablatura.bloquesDe(gs, ancho, Tablatura.sextaRe).map { b -> TabView(a, b, 23f, true, emptyMap(), { g, _ -> val i = ps[k].golpes.indexOfFirst { it.t == g.t }; if (vista == "nota" && i >= 0) { n = i; mostrar(true) } else sonido.tocar(midis(g)) }, {}).also { cuerpo.addView(it, abajo(8)) } } }

    private fun pedazo() {
        callar(); n = 0; vista = "nota"; if (ps.isEmpty()) { a.finish(); return }
        val p = ps[k]
        if (p.igualA >= 0 && p.igualA in sabe) { vista = "igual"; pantalla(cabeza(), sub(), sabe.size); cuerpo.addView(texto("😀 Este ya te lo sabes", 24f, VERDE, true), abajo(16)); cuerpo.addView(texto("Es igual al pedazo ${p.igualA + 1}. No hay nada nuevo que aprender.", 20f), abajo(8)); ponerTab(p.golpes)
            pie.addView(boton("Practicarlo otra vez", CLARO, OSCURO) { nota() }, abajo(6)); pie.addView(boton(if (k + 1 < ps.size) "Siguiente pedazo ▶" else "Terminar ▶", VERDE) { otro() }.apply { contentDescription = "Siguiente pedazo" }, abajo(8)); return }
        nota()
    }
    private fun nota() {
        vista = "nota"; n = 0; pantalla(cabeza(), sub(), ps.indices.count { sabido(it) }); ponerTab(ps[k].golpes)
        frase = texto("", 20f, negrita = true); cuerpo.addView(frase, abajo(10)); brazo = Diapason(a); cuerpo.addView(brazo, abajo(8))
        cuerpo.addView(texto("El número del círculo es el dedo. Toca la cuerda con la otra mano.", 15f, GRIS), abajo(6))
        cuerpo.addView(boton("❓ ¿Cómo se lee esto?", Color.parseColor("#EEEFF1"), TEXTO) { explicar(0) }, abajo(8))
        pie.addView(fila(boton("🔊 Oír", CLARO, OSCURO) { callar(); mostrar(true) }.apply { contentDescription = "Oír la nota" }, boton("🗣 Díctame", CLARO, OSCURO) { if (dicta) callar() else dictar() }.apply { contentDescription = "Que me dicte" }), abajo(6))
        pie.addView(fila(boton("◀ Anterior", Color.parseColor("#EEEFF1"), TEXTO) { callar(); if (n > 0) { n--; mostrar(true) } }, boton("Siguiente ▶", VERDE) { callar(); if (n + 1 < ps[k].golpes.size) { n++; mostrar(true) } else junto() }), abajo(8))
        mostrar(false)
    }
    private fun mostrar(suena: Boolean) {
        val gs = ps[k].golpes; val g = gs[n]; val de = dedos[inicio[k] + n]; for (t in tabs) t.elegido = t.bloque.golpes.indexOfFirst { it.t == g.t }
        val ac = if (g.cuerdas.size >= 3) Acordes.nombrar(midis(g)) else null
        frase.text = "Nota ${n + 1} de ${gs.size}" + (if (g.cuerdas.size > 1) " (${g.cuerdas.size} cuerdas juntas)" else "") + (ac?.let { "\nAcorde ${it.simbolo} (${it.nombre})" } ?: "") + "\n" + Leccion.decir(g, de).joinToString("\n")
        brazo.poner(g.cuerdas, de, ventana(gs, g)); if (suena) sonido.tocar(midis(g))
    }

    /** 🗣 Manos libres: dice qué pisar, hace sonar la nota, espera y pasa a la siguiente. */
    private fun dictar() {
        if (voz == null) { voz = TextToSpeech(a) { r -> vozLista = r == TextToSpeech.SUCCESS && (voz?.setLanguage(Locale("es", "US")) ?: -2) >= 0; main.post { if (!abierta) return@post; if (vozLista) dictar() else { android.widget.Toast.makeText(a, "Tu celular no tiene voz en español. Actívala en Ajustes → Texto a voz.", android.widget.Toast.LENGTH_LONG).show() } } }; return }
        if (!vozLista) return
        voz!!.setSpeechRate(.9f); dicta = true; android.util.Log.i("TABJAT", "DICTA empieza")
        voz!!.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(u: String?) {}
            @Deprecated("Deprecated in Java") override fun onError(u: String?) {}
            override fun onDone(u: String?) { main.post { if (!dicta) return@post; sonido.tocar(midis(ps[k].golpes[n])); main.postDelayed({ if (dicta) { if (n + 1 < ps[k].golpes.size) { n++; dicho() } else { n = 0; mostrar(false); callar(); voz?.speak("Ese es el pedazo. Ahora júntalo.", TextToSpeech.QUEUE_FLUSH, null, "fin") } } }, 4500) } }
        }); dicho()
    }
    private fun dicho() { mostrar(false); android.util.Log.i("TABJAT", "DICTA nota ${n + 1}"); val g = ps[k].golpes[n]; voz?.speak(Leccion.decir(g, dedos[inicio[k] + n]).joinToString(". ") { it.replace("(", "").replace(")", "") }, TextToSpeech.QUEUE_FLUSH, null, "n$n") }

    // ---------------- 🎵 El pedazo junto ----------------

    private fun junto() {
        callar(); vista = "junto"; pantalla(cabeza(), sub(), ps.indices.count { sabido(it) }); val gs = ps[k].golpes
        cuerpo.addView(texto("Ahora todo junto", 22f, negrita = true), abajo(8)); cuerpo.addView(texto("Óyelo y tócalo al mismo tiempo. Empieza en lento. La raya roja te dice por dónde va.", 18f, GRIS), abajo(4)); ponerTab(gs); brazo = Diapason(a); cuerpo.addView(brazo, abajo(8)); brazo.poner(gs[0].cuerdas, dedos[inicio[k]], ventana(gs, gs[0]))
        if (audio != null) cuerpo.addView(boton("🎧 Oír la guitarra de la canción", CLARO, OSCURO) { original() }, abajo(8))
        if (k > 0) cuerpo.addView(boton("🔗 Juntarlo con el pedazo anterior", CLARO, OSCURO) { tocar(k - 1, .75) }, abajo(8))
        pie.addView(texto("▶ Tócalo conmigo (suenan 4 tics y empieza):", 15f, GRIS), abajo(6))
        pie.addView(fila(boton("🐢 Lento", CLARO, OSCURO) { tocar(k, .5) }, boton("🚶 Medio", CLARO, OSCURO) { tocar(k, .75) }, boton("🏃 Normal", CLARO, OSCURO) { tocar(k, 1.0) }), abajo(4))
        pie.addView(fila(boton("↩ Nota a nota", Color.parseColor("#EEEFF1"), TEXTO) { callar(); nota() }, boton("✔ Ya me sale", VERDE) { sabe.add(if (ps[k].igualA >= 0) ps[k].igualA else k); guardar(sabe); otro() }), abajo(8))
    }
    private fun tocar(desde: Int, v: Double) { callar(); val gs = (desde..k).flatMap { ps[it].golpes }; if (desde != k) { for (t in tabs) cuerpo.removeView(t); val i = 2; val antes = cuerpo.childCount; ponerTab(gs); val nuevas = (antes until cuerpo.childCount).map { cuerpo.getChildAt(it) }; nuevas.forEach { cuerpo.removeView(it) }; nuevas.forEachIndexed { q, x -> cuerpo.addView(x, i + q) } }
        fin = gs.last().t + 1.2; sonido.tocarTablatura(gs, v, 4, .6) { main.post { for (t in tabs) t.tiempo = null } }; seguir { sonido.segundoActual() } }
    private fun original() { callar(); val gs = ps[k].golpes; val hasta = (ps.getOrNull(k + 1)?.golpes?.first()?.t ?: (gs.last().t + 1.0)) + .1
        try { mp = MediaPlayer().apply { setDataSource(a, audio!!); prepare(); seekTo(maxOf(0, ((gs[0].t - .2) * 1000).toInt())); start() }; fin = hasta; seguir { val m = mp; if (m == null || !m.isPlaying) null else { val t = m.currentPosition / 1000.0; if (t > hasta) { callar(); null } else t } } } catch (e: Exception) { android.widget.Toast.makeText(a, "No se pudo abrir la guitarra", android.widget.Toast.LENGTH_SHORT).show() } }
    private fun seguir(donde: () -> Double?) { main.post(object : Runnable { override fun run() { val t = donde(); if (t != null) { for ((i, v) in tabs.withIndex()) v.tiempo = if (v.bloque.golpes.first().t <= t + .05 && (tabs.getOrNull(i + 1)?.bloque?.golpes?.first()?.t ?: 1e9) > t + .05) t else null
            val q = todos.indexOfLast { it.t <= t + .03 }; if (q >= 0 && t < fin && q >= inicio[maxOf(0, k - 1)]) brazo.poner(todos[q].cuerdas, dedos[q], ventana(ps[k].golpes, todos[q])) }; if (t != null || sonido.sonando) main.postDelayed(this, 40) } }) }

    private fun otro() {
        callar(); if (k + 1 < ps.size) { k++; android.util.Log.i("TABJAT", "PEDAZO ${k + 1} de ${ps.size}, sabe ${ps.indices.count { sabido(it) }}"); pedazo(); return }
        vista = "fin"; val faltan = ps.indices.filter { !sabido(it) }; pantalla(if (faltan.isEmpty()) "🎉 ¡Te sabes la canción!" else "Llegaste al final", sub(), ps.indices.count { sabido(it) })
        cuerpo.addView(texto(if (faltan.isEmpty()) "Ahora tócala completa en la tablatura, con la guitarra de fondo." else "Te faltan ${faltan.size} pedazos.", 21f), abajo(20))
        if (faltan.isNotEmpty()) pie.addView(boton("Ir al que falta ▶", VERDE) { k = faltan[0]; pedazo() }, abajo(8)); pie.addView(boton("Ver la tablatura completa", CLARO, OSCURO) { atras() }, abajo(8))
    }
}
