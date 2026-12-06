package ec.jat.tablaturas

import android.Manifest
import android.app.Activity
import android.content.ContentUris
import android.content.ContentValues
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.MediaPlayer
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.text.SpannableString
import android.text.Spanned
import android.text.style.ForegroundColorSpan
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.io.File

/**
 * Tablaturas JAT
 * Toma la guitarra que separó «Separador de Pistas JAT» (Descargas/ReproductorJAT/Guitarras),
 * escucha sus notas con Basic Pitch y arma la tablatura (cuerda y traste).
 * La tablatura se guarda en Descargas/ReproductorJAT/Tablaturas como .txt (respaldo: queda aunque
 * se desinstale la app, y se puede abrir con «📂 Abrir guardada»).
 *
 * JanOceans · JAT – Jorge Andrés Toledo · Cuenca, Ecuador · Dic 2026
 */
class MainActivity : Activity() {

    data class Guitarra(val uri: Uri, val clave: String, val titulo: String)

    companion object {
        const val CARPETA_G = "Download/ReproductorJAT/Guitarras/"
        const val CARPETA_T = "Download/ReproductorJAT/Tablaturas/"
        private const val REQ_PERMISO = 1
        private const val REQ_AUDIO = 2
        private const val REQ_TXT = 3
    }

    private val main = Handler(Looper.getMainLooper())
    private val VERDE = Color.parseColor("#1B9E5A")
    private val AZUL = Color.parseColor("#14786E")
    private val TEXTO = Color.parseColor("#1F2328")
    private val GRIS = Color.parseColor("#5F6670")
    private val FONDO = Color.parseColor("#FBFBFC")

    private lateinit var contenido: LinearLayout
    @Volatile private var cancelar = false
    @Volatile private var trabajando = false
    private var reproductor: MediaPlayer? = null
    private var scroll: ScrollView? = null
    private var enLista = true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = FONDO
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
        if (tienePermiso()) mostrarLista() else { mostrarLista(); pedirPermisos() }
    }

    override fun onDestroy() { pararMusica(); try { sonido.liberar() } catch (e: Exception) {}; cancelar = true; super.onDestroy() }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (!enLista && !trabajando) { pararMusica(); mostrarLista() } else @Suppress("DEPRECATION") super.onBackPressed()
    }

    // ---------------- Ayudas de pantalla ----------------

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun boton(texto: String, fondo: Int, letra: Int = Color.WHITE): Button = Button(this).apply {
        text = texto; isAllCaps = false; textSize = 17f; setTextColor(letra); typeface = Typeface.DEFAULT_BOLD
        background = GradientDrawable().apply { setColor(fondo); cornerRadius = dp(12).toFloat() }
        setPadding(dp(12), dp(10), dp(12), dp(10))
    }

    private fun texto(t: String, tam: Float, color: Int = TEXTO, negrita: Boolean = false) = TextView(this).apply {
        text = t; textSize = tam; setTextColor(color); if (negrita) typeface = Typeface.DEFAULT_BOLD
    }

    private fun pantalla(titulo: String, cuerpo: LinearLayout.() -> Unit) {
        val raiz = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(FONDO); setPadding(dp(14), dp(14), dp(14), dp(4)) }
        raiz.addView(texto(titulo, 25f, negrita = true))
        contenido = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val sc = ScrollView(this).apply { addView(contenido); isFillViewport = true }
        scroll = sc
        contenido.cuerpo()
        raiz.addView(sc, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        raiz.addView(firma())
        setContentView(raiz)
    }

    /** Firma JanOceans: olas verdes · "Jan" en verde · autor, ciudad y fecha. */
    private fun firma(): View = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; setPadding(0, dp(6), 0, dp(6))
        addView(texto("〰〰〰", 14f, VERDE).apply { gravity = Gravity.CENTER })
        addView(TextView(this@MainActivity).apply {
            val s = SpannableString("JanOceans")
            s.setSpan(ForegroundColorSpan(VERDE), 0, 3, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            s.setSpan(ForegroundColorSpan(Color.parseColor("#37474F")), 3, 9, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            text = s; textSize = 18f; typeface = Typeface.DEFAULT_BOLD; gravity = Gravity.CENTER
        })
        addView(texto("JAT – Jorge Andrés Toledo · Cuenca, Ecuador · diciembre 2026", 12f, GRIS).apply { gravity = Gravity.CENTER })
    }

    private fun toast(t: String) = Toast.makeText(this, t, Toast.LENGTH_LONG).show()

    // ---------------- Pantalla 1: guitarras separadas ----------------

    private fun mostrarLista() {
        enLista = true
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        pantalla("Tablaturas JAT") {
            addView(texto("Elige una guitarra separada y la app arma su tablatura. Es aproximada: revísala con el oído.", 16f, GRIS).apply { setPadding(0, dp(4), 0, dp(10)) })
            val fila = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.HORIZONTAL }
            fila.addView(boton("🎵 Otro audio", AZUL).apply { setOnClickListener { elegir(REQ_AUDIO, "audio/*") } },
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8) })
            fila.addView(boton("📂 Abrir guardada", Color.parseColor("#E1F5EE"), Color.parseColor("#085041")).apply { setOnClickListener { elegir(REQ_TXT, "text/plain") } },
                LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            addView(fila)
            addView(texto("🎸 Guitarras separadas", 19f, negrita = true).apply { setPadding(0, dp(14), 0, dp(6)) })
            if (!tienePermiso()) { addView(texto("Necesito permiso para ver tu música.", 16f, GRIS)); return@pantalla }
            val gs = guitarras()
            if (gs.isEmpty()) {
                addView(texto("Todavía no hay guitarras separadas. Sepáralas con la app «Separador de Pistas JAT» (botón 🎸 Guitarra) y vuelve aquí.", 16f, GRIS))
                addView(boton("Abrir Separador de Pistas", VERDE).apply {
                    setOnClickListener { packageManager.getLaunchIntentForPackage("ec.jat.separadorpistas")?.let { startActivity(it) } ?: toast("Instala «Separador de Pistas JAT»") }
                })
            }
            for (g in gs) {
                val hecha = archivoInterno(g.clave).exists()
                val vieja = hecha && !archivoInterno(g.clave).readText().contains(Tablatura.MARCA_VERSION)
                val caja = LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.VERTICAL; setPadding(dp(12), dp(10), dp(12), dp(10))
                    background = GradientDrawable().apply { setColor(Color.WHITE); cornerRadius = dp(12).toFloat(); setStroke(dp(1), Color.parseColor("#E3E5E8")) }
                }
                caja.addView(texto(g.titulo, 19f, negrita = true))
                caja.addView(boton(if (hecha) "🎼 Ver tablatura ✔" else "🎼 Crear tablatura", if (hecha) Color.parseColor("#E1F5EE") else VERDE,
                    if (hecha) Color.parseColor("#085041") else Color.WHITE).apply {
                    setOnClickListener { if (hecha) verGuardada(g) else crear(g) }
                }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) })
                if (hecha) caja.addView(boton(if (vieja) "⚠ Rehacer: tiene notas corridas" else "↻ Hacerla de nuevo",
                    if (vieja) Color.parseColor("#B26A00") else Color.parseColor("#EEEFF1"), if (vieja) Color.WHITE else TEXTO).apply { setOnClickListener { crear(g) } },
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(6) })
                addView(caja, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
            }
        }
    }

    /** Guitarras que guardó el Separador: "Guitarra <clave> - <canción>.m4a". */
    private fun guitarras(): List<Guitarra> {
        val out = ArrayList<Guitarra>()
        if (Build.VERSION.SDK_INT < 29) return out
        try {
            contentResolver.query(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME),
                "${MediaStore.MediaColumns.RELATIVE_PATH} = ?", arrayOf(CARPETA_G),
                MediaStore.MediaColumns.DATE_ADDED + " DESC")?.use { c ->
                while (c.moveToNext()) {
                    val nombre = c.getString(1) ?: continue
                    val m = Regex("^Guitarra ([0-9a-f]{8}) - (.*)\\.[^.]+$").find(nombre)
                    val clave = m?.groupValues?.get(1) ?: nombre.hashCode().toUInt().toString(16)
                    val titulo = m?.groupValues?.get(2) ?: nombre.substringBeforeLast('.')
                    out.add(Guitarra(ContentUris.withAppendedId(MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, c.getLong(0)), clave, titulo))
                }
            }
        } catch (e: Exception) {}
        return out
    }

    // ---------------- Crear la tablatura ----------------

    private fun anchoEnLetras(): Int {
        val p = Paint().apply { typeface = Typeface.MONOSPACE; textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, 18f, resources.displayMetrics) }
        val disponible = resources.displayMetrics.widthPixels - dp(14) * 2 - dp(16)
        return (disponible / p.measureText("-")).toInt().coerceIn(20, 80)
    }

    private fun crear(g: Guitarra) {
        if (trabajando) return
        enLista = false; trabajando = true; cancelar = false
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        lateinit var barra: ProgressBar; lateinit var estado: TextView
        pantalla("Tablaturas JAT") {
            addView(texto(g.titulo, 20f, negrita = true))
            estado = texto("Empezando…", 17f, GRIS).apply { setPadding(0, dp(10), 0, dp(6)) }
            addView(estado)
            barra = ProgressBar(this@MainActivity, null, android.R.attr.progressBarStyleHorizontal).apply { max = 1000 }
            addView(barra)
            addView(texto("Tarda más o menos lo que dura la canción. Deja la pantalla prendida.", 15f, GRIS).apply { setPadding(0, dp(8), 0, dp(8)) })
            addView(boton("✕ Cancelar", Color.parseColor("#B3261E")).apply { setOnClickListener { cancelar = true } })
        }
        val ancho = anchoEnLetras()
        Thread {
            try {
                val r = Analizador(this).analizar(g.uri, { p, t -> main.post { barra.progress = (p * 1000).toInt(); estado.text = t } }, { cancelar })
                if (r.golpes.isEmpty()) throw Exception("No encontré notas claras en esta guitarra.")
                val bloques = Tablatura.bloques(r.golpes, r.posiciones, ancho)
                val txt = Tablatura.texto(g.titulo, bloques)
                archivoInterno(g.clave).writeText(txt)
                val guardada = guardarEnDescargas(g, txt)
                main.post {
                    trabajando = false
                    toast(if (guardada) "Tablatura guardada en Descargas/ReproductorJAT/Tablaturas" else "Tablatura lista (no se pudo copiar a Descargas)")
                    ver(g.titulo, g.uri, bloques)
                }
            } catch (e: Throwable) {
                main.post {
                    trabajando = false
                    if (e !is InterruptedException) toast("⚠ " + (if (e is OutOfMemoryError) "El celular se quedó sin memoria." else e.message ?: "No se pudo"))
                    mostrarLista()
                }
            }
        }.start()
    }

    private fun archivoInterno(clave: String) = File(File(filesDir, "tablaturas").apply { mkdirs() }, "$clave.txt")

    /** Respaldo: copia la tablatura en Descargas/ReproductorJAT/Tablaturas (queda aunque se desinstale la app). */
    private fun guardarEnDescargas(g: Guitarra, txt: String): Boolean {
        if (Build.VERSION.SDK_INT < 29) return false
        return try {
            val nombre = "Tablatura ${g.clave} - ${g.titulo.replace(Regex("[\\\\/:*?\"<>|]"), " ").take(80)}.txt"
            // si ya había una de esta app, se reemplaza
            contentResolver.query(MediaStore.Downloads.EXTERNAL_CONTENT_URI, arrayOf(MediaStore.MediaColumns._ID),
                "${MediaStore.MediaColumns.RELATIVE_PATH} = ? AND ${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ?",
                arrayOf(CARPETA_T, "Tablatura ${g.clave} %"), null)?.use { c ->
                while (c.moveToNext()) try { contentResolver.delete(ContentUris.withAppendedId(MediaStore.Downloads.EXTERNAL_CONTENT_URI, c.getLong(0)), null, null) } catch (e: Exception) {}
            }
            val v = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, nombre)
                put(MediaStore.MediaColumns.MIME_TYPE, "text/plain")
                put(MediaStore.MediaColumns.RELATIVE_PATH, CARPETA_T)
            }
            val u = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v) ?: return false
            contentResolver.openOutputStream(u)!!.use { it.write(txt.toByteArray(Charsets.UTF_8)) }
            true
        } catch (e: Exception) { false }
    }

    private fun verGuardada(g: Guitarra) {
        val bs = Tablatura.leer(archivoInterno(g.clave).readText())
        if (bs.isEmpty()) { crear(g); return }
        ver(g.titulo, g.uri, bs)
    }

    // ---------------- Pantalla 2: ver la tablatura (con línea de tiempo) ----------------

    private var tabs = listOf<TabView>()
    private var audioActual: Uri? = null
    private var velocidad = 1.0
    private var bloqueActivo = -1
    private lateinit var txtAhora: TextView
    private var btnGuitarra: Button? = null
    private lateinit var btnNotas: Button

    private fun ver(titulo: String, audio: Uri?, bloques: List<Tablatura.Bloque>) {
        enLista = false
        pararMusica()
        audioActual = audio
        val raiz = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setBackgroundColor(FONDO); setPadding(dp(12), dp(12), dp(12), dp(4)) }
        // ---- arriba, fijo: título, botones, velocidad y "Ahora" ----
        raiz.addView(texto(titulo, 20f, negrita = true))
        val fila = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(8), 0, dp(4)) }
        fila.addView(boton("←", Color.parseColor("#EEEFF1"), TEXTO).apply { setOnClickListener { pararMusica(); mostrarLista() } })
        val lp = { LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(8) } }
        if (audio != null) {
            btnGuitarra = boton("▶ Guitarra", VERDE).apply { setOnClickListener { alternarGuitarra() } }
            fila.addView(btnGuitarra, lp())
        } else btnGuitarra = null
        btnNotas = boton("🎸 Solo las notas", AZUL).apply { setOnClickListener { alternarNotas() } }
        fila.addView(btnNotas, lp())
        raiz.addView(fila)
        // sonido de las notas: guitarra de acero o de nylon (grabaciones reales)
        val filaTipo = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(2), 0, dp(4)) }
        lateinit var bAcero: Button; lateinit var bNylon: Button
        fun pintarTipo() {
            val acero = sonido.guitarra == "acero"
            bAcero.background = GradientDrawable().apply { setColor(if (acero) VERDE else Color.parseColor("#EEEFF1")); cornerRadius = dp(12).toFloat() }
            bAcero.setTextColor(if (acero) Color.WHITE else TEXTO)
            bNylon.background = GradientDrawable().apply { setColor(if (!acero) VERDE else Color.parseColor("#EEEFF1")); cornerRadius = dp(12).toFloat() }
            bNylon.setTextColor(if (!acero) Color.WHITE else TEXTO)
        }
        fun elegirTipo(t: String) {
            sonido.guitarra = t; pintarTipo()
            if (sonido.sonando) { sonido.detener(); alternarNotas() }
            sonido.tocar(listOf(52, 55, 59, 64))   // un acorde para oír cómo suena
        }
        bAcero = boton("Guitarra de acero", VERDE).apply { setOnClickListener { elegirTipo("acero") } }
        bNylon = boton("Guitarra de nylon", VERDE).apply { setOnClickListener { elegirTipo("nylon") } }
        filaTipo.addView(bAcero, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8) })
        filaTipo.addView(bNylon, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        pintarTipo()
        raiz.addView(filaTipo)
        // velocidad 50 % – 100 %
        val filaVel = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val txtVel = texto("Velocidad 100 %", 15f, GRIS)
        filaVel.addView(txtVel)
        filaVel.addView(android.widget.SeekBar(this).apply {
            max = 10; progress = ((velocidad - 0.5) / 0.05).toInt()
            setOnSeekBarChangeListener(object : android.widget.SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: android.widget.SeekBar?, p: Int, deUsuario: Boolean) {
                    velocidad = 0.5 + p * 0.05; txtVel.text = "Velocidad ${(velocidad * 100).toInt()} %"
                }
                override fun onStartTrackingTouch(sb: android.widget.SeekBar?) {}
                override fun onStopTrackingTouch(sb: android.widget.SeekBar?) { aplicarVelocidad() }
            })
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        txtVel.text = "Velocidad ${(velocidad * 100).toInt()} %"
        raiz.addView(filaVel)
        txtAhora = texto("Toca un número para oír esa nota.", 17f).apply {
            setPadding(dp(10), dp(8), dp(10), dp(8))
            background = GradientDrawable().apply { setColor(Color.parseColor("#FFF4CC")); cornerRadius = dp(8).toFloat() }
        }
        raiz.addView(txtAhora, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(4); bottomMargin = dp(4) })
        // ---- la tablatura, con desplazamiento ----
        val lista = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        lista.addView(texto("Arriba la 1ª cuerda (Mi agudo), abajo la 6ª (Mi grave). El número es el traste; 0 = al aire.", 14f, GRIS).apply { setPadding(0, dp(4), 0, dp(4)) })
        val vs = ArrayList<TabView>()
        for (b in bloques) {
            lista.addView(texto(Tablatura.tiempo(b.segundo), 15f, AZUL, true).apply { setPadding(dp(4), dp(8), 0, dp(2)) })
            val tv = TabView(this, b) { g, cuerda -> tocarNota(g, cuerda) }
            lista.addView(tv)
            vs.add(tv)
        }
        tabs = vs
        val sc = ScrollView(this).apply { addView(lista) }
        scroll = sc
        raiz.addView(sc, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        raiz.addView(firma())
        setContentView(raiz)
    }

    private fun midiDe(c: Int, tr: Int) = Tablatura.AFINACION[c] + tr

    /** Describe un golpe: "2ª cuerda (Si), traste 3 = Re". */
    private fun describir(g: Tablatura.GolpeVista, solo: Int? = null): String {
        val cs = if (solo != null) listOf(solo to g.cuerdas[solo]!!) else g.cuerdas.toList().sortedByDescending { it.first }
        return cs.joinToString("\n") { (c, tr) ->
            Tablatura.nombreCuerda(c) + ", " + (if (tr == 0) "al aire" else "traste $tr") + " = " + Tablatura.nombreNota(midiDe(c, tr)).replace(Regex("-?\\d+$"), "")
        }
    }

    private fun tocarNota(g: Tablatura.GolpeVista, cuerda: Int?) {
        val midis = if (cuerda != null) listOf(midiDe(cuerda, g.cuerdas[cuerda]!!)) else g.cuerdas.map { (c, tr) -> midiDe(c, tr) }
        sonido.tocar(midis)
        txtAhora.text = "🔊 " + describir(g, cuerda)
        for (t in tabs) if (t.bloque.golpes.none { it === g }) t.elegido = -1
    }

    private val sonido by lazy { Sonido(this) }

    // ---- ▶ guitarra (la grabación separada) ----
    private fun alternarGuitarra() {
        val uri = audioActual ?: return
        if (sonido.sonando) { sonido.detener(); btnNotas.text = "🎸 Solo las notas" }
        val r = reproductor
        if (r != null && r.isPlaying) { r.pause(); btnGuitarra?.text = "▶ Guitarra"; return }
        try {
            val mp = r ?: MediaPlayer().apply {
                setDataSource(this@MainActivity, uri); prepare()
                setOnCompletionListener { btnGuitarra?.text = "▶ Guitarra" }
            }
            reproductor = mp
            try { mp.playbackParams = mp.playbackParams.setSpeed(velocidad.toFloat()) } catch (e: Exception) {}
            mp.start()
            btnGuitarra?.text = "⏸ Pausa"
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            seguir()
        } catch (e: Exception) { toast("No se pudo reproducir la guitarra") }
    }

    // ---- 🎸 solo las notas (la tablatura tocada con muestras reales de guitarra) ----
    private fun alternarNotas() {
        if (sonido.sonando) { sonido.detener(); btnNotas.text = "🎸 Solo las notas"; return }
        reproductor?.let { if (it.isPlaying) { it.pause(); btnGuitarra?.text = "▶ Guitarra" } }
        val golpes = tabs.flatMap { it.bloque.golpes }
        if (golpes.isEmpty()) return
        btnNotas.text = "⏹ Parar notas"
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        sonido.tocarTablatura(golpes, velocidad) { main.post { btnNotas.text = "🎸 Solo las notas" } }
        seguir()
    }

    private fun aplicarVelocidad() {
        val r = reproductor
        if (r != null && r.isPlaying) try { r.playbackParams = r.playbackParams.setSpeed(velocidad.toFloat()) } catch (e: Exception) {}
        if (sonido.sonando) { sonido.detener(); alternarNotas() }   // se vuelve a armar a la nueva velocidad
    }

    /** Cada ~40 ms: mueve la línea de tiempo, ilumina la nota y deja a la vista el renglón que suena. */
    private var siguiendo = false
    private fun seguir() {
        if (siguiendo) return
        siguiendo = true
        val paso = object : Runnable {
            override fun run() {
                val r = reproductor
                val t = when {
                    r != null && r.isPlaying -> r.currentPosition / 1000.0
                    else -> sonido.segundoActual()
                }
                if (t == null) {
                    // en pausa: se deja la raya donde quedó; si ya nada suena, se suelta el bucle
                    if (!sonido.sonando && (r == null || !r.isPlaying)) { siguiendo = false; return }
                } else marcar(t)
                main.postDelayed(this, 40)
            }
        }
        main.post(paso)
    }

    private fun marcar(t: Double) {
        var k = -1
        for ((i, v) in tabs.withIndex()) if (v.bloque.golpes.isNotEmpty() && v.bloque.golpes.first().t <= t + 0.05) k = i
        if (k != bloqueActivo) {
            tabs.getOrNull(bloqueActivo)?.tiempo = null
            bloqueActivo = k
            tabs.getOrNull(k)?.let { v -> scroll?.smoothScrollTo(0, maxOf(0, v.top - dp(40))) }
        }
        val v = tabs.getOrNull(k) ?: return
        v.tiempo = t
        val g = v.bloque.golpes.getOrNull(v.golpeEn(t))
        if (g != null) txtAhora.text = "Ahora: " + describir(g)
    }

    private fun pararMusica() {
        try { reproductor?.release() } catch (e: Exception) {}
        reproductor = null
        try { sonido.detener() } catch (e: Exception) {}
        tabs.forEach { it.tiempo = null }
        bloqueActivo = -1
    }

    // ---------------- Abrir archivos ----------------

    private fun elegir(req: Int, tipo: String) {
        if (trabajando) return
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(tipo)
        try { startActivityForResult(i, req) } catch (e: Exception) { toast("No se pudo abrir el selector de archivos") }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        val u = data?.data ?: return
        if (resultCode != RESULT_OK) return
        val nombre = nombreDe(u)
        if (requestCode == REQ_AUDIO) {
            try { contentResolver.takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (e: Exception) {}
            crear(Guitarra(u, u.toString().hashCode().toUInt().toString(16).padStart(8, '0'), nombre.substringBeforeLast('.')))
        } else if (requestCode == REQ_TXT) {
            val txt = try { contentResolver.openInputStream(u)!!.use { it.readBytes().toString(Charsets.UTF_8) } } catch (e: Exception) { "" }
            val bs = Tablatura.leer(txt)
            if (bs.isEmpty()) { toast("Ese archivo no es una tablatura de Tablaturas JAT"); return }
            // si es de una guitarra que sigue en el celular, se puede escuchar
            val clave = Regex("^Tablatura ([0-9a-f]{8}) - ").find(nombre)?.groupValues?.get(1)
            val g = clave?.let { c -> guitarras().firstOrNull { it.clave == c } }
            if (g != null) archivoInterno(g.clave).writeText(txt)
            ver(txt.lineSequence().firstOrNull() ?: nombre, g?.uri, bs)
        }
    }

    private fun nombreDe(u: Uri): String = try {
        contentResolver.query(u, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
    } catch (e: Exception) { null } ?: "Audio"

    // ---------------- Permisos ----------------

    private fun tienePermiso(): Boolean {
        val p = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE
        return checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED
    }

    private fun pedirPermisos() {
        requestPermissions(arrayOf(if (Build.VERSION.SDK_INT >= 33) Manifest.permission.READ_MEDIA_AUDIO else Manifest.permission.READ_EXTERNAL_STORAGE), REQ_PERMISO)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (enLista) mostrarLista()
    }
}
