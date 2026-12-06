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
    private var vistasBloques = listOf<Pair<Double, TextView>>()
    private var scroll: ScrollView? = null
    private var enLista = true

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = FONDO
        @Suppress("DEPRECATION")
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR
        if (tienePermiso()) mostrarLista() else { mostrarLista(); pedirPermisos() }
    }

    override fun onDestroy() { pararMusica(); cancelar = true; super.onDestroy() }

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
                val caja = LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.VERTICAL; setPadding(dp(12), dp(10), dp(12), dp(10))
                    background = GradientDrawable().apply { setColor(Color.WHITE); cornerRadius = dp(12).toFloat(); setStroke(dp(1), Color.parseColor("#E3E5E8")) }
                }
                caja.addView(texto(g.titulo, 19f, negrita = true))
                caja.addView(boton(if (hecha) "🎼 Ver tablatura ✔" else "🎼 Crear tablatura", if (hecha) Color.parseColor("#E1F5EE") else VERDE,
                    if (hecha) Color.parseColor("#085041") else Color.WHITE).apply {
                    setOnClickListener { if (hecha) verGuardada(g) else crear(g) }
                }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) })
                if (hecha) caja.addView(boton("↻ Hacerla de nuevo", Color.parseColor("#EEEFF1"), TEXTO).apply { setOnClickListener { crear(g) } },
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

    // ---------------- Pantalla 2: ver la tablatura ----------------

    private fun ver(titulo: String, audio: Uri?, bloques: List<Tablatura.Bloque>) {
        enLista = false
        pararMusica()
        lateinit var btnPlay: Button
        val vistas = ArrayList<Pair<Double, TextView>>()
        pantalla("Tablaturas JAT") {
            addView(texto(titulo, 20f, negrita = true))
            val fila = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(8), 0, dp(8)) }
            fila.addView(boton("← Lista", Color.parseColor("#EEEFF1"), TEXTO).apply { setOnClickListener { pararMusica(); mostrarLista() } })
            if (audio != null) {
                btnPlay = boton("▶ Escuchar la guitarra", VERDE).apply { setOnClickListener { alternarMusica(audio, this) } }
                fila.addView(btnPlay, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(8) })
            }
            addView(fila)
            addView(texto("Arriba la 1ª cuerda (Mi agudo), abajo la 6ª (Mi grave). El número es el traste; 0 = al aire.", 14f, GRIS).apply { setPadding(0, 0, 0, dp(8)) })
            for (b in bloques) {
                addView(texto(Tablatura.tiempo(b.segundo), 15f, AZUL, true).apply { setPadding(dp(4), dp(8), 0, dp(2)) })
                val tv = TextView(this@MainActivity).apply {
                    text = b.dibujo; typeface = Typeface.MONOSPACE; textSize = 18f; setTextColor(TEXTO)
                    setPadding(dp(6), dp(6), dp(6), dp(6))
                    background = GradientDrawable().apply { setColor(Color.WHITE); cornerRadius = dp(8).toFloat() }
                    setHorizontallyScrolling(true)
                }
                addView(tv)
                vistas.add(b.segundo to tv)
            }
        }
        vistasBloques = vistas
    }

    private fun alternarMusica(uri: Uri, b: Button) {
        val r = reproductor
        if (r != null && r.isPlaying) { r.pause(); b.text = "▶ Escuchar la guitarra"; return }
        if (r != null) { r.start(); b.text = "⏸ Pausa"; seguir(); return }
        try {
            reproductor = MediaPlayer().apply {
                setDataSource(this@MainActivity, uri); prepare(); start()
                setOnCompletionListener { b.text = "▶ Escuchar la guitarra" }
            }
            b.text = "⏸ Pausa"
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            seguir()
        } catch (e: Exception) { toast("No se pudo reproducir la guitarra") }
    }

    /** Mientras suena, marca el renglón que se está tocando y lo deja a la vista. */
    private var marcado = -1
    private fun seguir() {
        val r = reproductor ?: return
        if (!r.isPlaying) return
        val t = r.currentPosition / 1000.0
        var k = -1
        for ((i, p) in vistasBloques.withIndex()) if (p.first <= t + 0.05) k = i
        if (k != marcado) {
            vistasBloques.getOrNull(marcado)?.second?.background = GradientDrawable().apply { setColor(Color.WHITE); cornerRadius = dp(8).toFloat() }
            vistasBloques.getOrNull(k)?.second?.let { v ->
                v.background = GradientDrawable().apply { setColor(Color.parseColor("#FFF4CC")); cornerRadius = dp(8).toFloat(); setStroke(dp(2), Color.parseColor("#E0A800")) }
                scroll?.smoothScrollTo(0, maxOf(0, v.top - dp(60)))
            }
            marcado = k
        }
        main.postDelayed({ seguir() }, 200)
    }

    private fun pararMusica() {
        try { reproductor?.release() } catch (e: Exception) {}
        reproductor = null; marcado = -1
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
