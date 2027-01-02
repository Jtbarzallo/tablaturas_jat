package ec.jat.tablaturas

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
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
        private const val REQ_IMPORTAR = 4
    }

    private val main = Handler(Looper.getMainLooper())
    /** Los respaldos salen en fila, uno tras otro: nunca queda el viejo encima del nuevo. */
    private val cola = java.util.concurrent.Executors.newSingleThreadExecutor()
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
        mostrarInicio(); if (!tienePermiso()) pedirPermisos()
        manejarIntent(intent)
    }

    override fun onNewIntent(intent: Intent?) {
        super.onNewIntent(intent)
        manejarIntent(intent)
    }

    /** Archivos o texto que llegan con «Compartir → Tablaturas JAT» o «Abrir con». */
    private fun manejarIntent(i: Intent?) {
        i ?: return
        // desde el Separador: «Aprender con tablatura» de una canción
        i.getStringExtra("clave")?.let { c -> i.removeExtra("clave"); if (trabajando) return; val g = guitarras().firstOrNull { it.clave == c }
            if (g == null) toast("No encontré esa guitarra. Prepárala en el Separador de Pistas.") else { cerrarPaso(); if (archivoInterno(g.clave).exists()) verGuardada(g) else { alTerminar = true; crear(g) }; if (!alTerminar) aprender() }; return }
        when (i.action) {
            Intent.ACTION_VIEW -> i.data?.let { importarUri(it, i.getBooleanExtra("unir", false)) }      // «unir»: el Separador ya mandó solo los instrumentos elegidos
            Intent.ACTION_SEND -> {
                @Suppress("DEPRECATION")
                val u = i.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
                val txt = i.getStringExtra(Intent.EXTRA_TEXT)
                when {
                    u != null -> importarUri(u)
                    txt != null && enlaceMuseScore(txt) != null -> abrirChrome(enlaceMuseScore(txt)!!)
                    txt != null && txt.trim().startsWith("http") && !txt.contains('\n') ->
                        toast("Llegó solo el enlace. Abre la página, toca «Descargar» (Guitar Pro, MusicXML o MIDI) o copia la tablatura en texto y compártela aquí.")
                    txt != null -> importarBytes(txt.toByteArray(Charsets.UTF_8), i.getStringExtra(Intent.EXTRA_SUBJECT) ?: "Tablatura copiada")
                }
            }
        }
        i.action = null
    }

    // ---------------- 🎓 Aprender paso a paso ----------------
    private var paso: Hoja? = null
    private var alTerminar = false
    private var tituloActual = ""
    private var reabrir: () -> Unit = {}
    private fun cerrarPaso() { paso?.cerrar(); paso = null; pantRitmo?.cerrar(); pantRitmo = null }

    // ---------------- ↓↑ Ritmo del rasgueo ----------------
    private var pantRitmo: RitmoPantalla? = null
    /** Los golpes de la tablatura guardada, sin el ritmo elegido. */
    private var golpesBase = listOf<Tablatura.GolpeVista>()
    private var patron: String? = null
    /** El rasgueo sacado de la grabación, y si se llenan los silencios (null: no se sabe qué acordes suenan). */
    private var propio: Ritmo.Propio? = null; private var llena: Boolean? = null
    private val patronSinArchivo = HashMap<String, String?>()
    /** Pone el ritmo elegido (o deduce ↓ ↑ de la grabación) y los nombres de los acordes. */
    private fun ponerRitmo() {
        golpesTodos = patron?.let { Ritmo.aplicar(golpesBase, it, ritmoActual) } ?: Ritmo.auto(golpesBase, ritmoActual)
        val txt = archivoActual()?.let { try { it.readText() } catch (e: Exception) { null } } ?: ""; propio = Ritmo.deLaCancion(golpesBase)
        // una sola guitarra: donde se calla, rasguea el acorde que suena. Por defecto en lo que sale de una canción grabada; en partituras de internet los silencios suelen ser a propósito
        val oido = Oido.leer(txt); val tramos = if (golpesBase.any { it.voz > 0 }) emptyList() else oido?.tramos ?: Acompanar.tramos(golpesBase) { Tablatura.alAire(it) }
        llena = if (tramos.isEmpty()) null else Ritmo.silencios(txt) ?: (audioActual != null || " + " in tituloActual)
        var nuevos = emptyList<Tablatura.GolpeVista>()
        if (llena == true) { val p = propio; val antes = golpesTodos.toHashSet()
            golpesTodos = Ritmo.rellenar(golpesTodos, tramos, patron ?: p?.let { Ritmo.parecido(it)?.pasos ?: it.pasos } ?: "a-as-sas", p?.let { it.paso * if (Ritmo.rapido(it.pasos)) 4 else 2 } ?: (60 / (oido?.bpm ?: ritmoActual ?: 90.0)))
            nuevos = golpesTodos.filter { it !in antes }; android.util.Log.i("TABJAT", "SILENCIOS ${nuevos.size} rasgueos") }
        propio?.let { recordarRitmo(tituloLimpio(tituloActual), it.pasos) }
        val ac = LinkedHashMap<Double, Acordes.Acorde>(); val nom = Acordes.etiquetas(golpesBase) { c, tr -> midiDe(c, tr) }
        for ((i, a) in nom) golpesTodos.firstOrNull { it.t >= golpesBase[i].t - 0.001 }?.let { ac[it.t] = a }
        var ant: Tablatura.GolpeVista? = null      // el acorde de lo que se agregó en los silencios
        for (g in nuevos) { val u = ant; if (g.cuerdas.size >= 4 && g.mano != 's' && (u == null || g.t - u.t > 2.5 || g.cuerdas != u.cuerdas)) Acordes.nombrar(g.cuerdas.map { (c, tr) -> midiDe(c, tr) })?.let { ac[g.t] = it }; if (g.cuerdas.size >= 4 && g.mano != 's') ant = g }
        acordesPorT = ac
    }
    private fun abrirRitmo() {
        pararMusica(); val f = archivoActual(); val t = tituloActual
        val es = Ritmo.acordes(golpesBase); val i = golpesBase.indices.firstOrNull { es[it] && golpesBase[it].cuerdas.size >= 4 } ?: es.indexOfFirst { it }
        val g = golpesBase.getOrNull(i); val nom = g?.let { x -> Acordes.nombrar(x.cuerdas.map { (c, tr) -> midiDe(c, tr) }) }
        pantRitmo = RitmoPantalla(this, g?.cuerdas, if (g == null) "La menor" else nom?.nombre ?: "el de tu canción", sonido, patron, propio?.pasos, propio?.let { Ritmo.parecido(it)?.nombre }, llena, { si ->
                if (f != null) { val x = Ritmo.ponerSilencios(f.readText(), si); f.writeText(x); cola.execute { guardarEnDescargas(f.nameWithoutExtension, t, x) } }; llena = si },
            ritmosDeCanciones().filter { it.first != tituloLimpio(t) }, golpesTodos.filter { it.cuerdas.size >= 4 && it.mano != 's' }.distinctBy { it.cuerdas }.mapNotNull { x -> Acordes.nombrar(x.cuerdas.map { (c, tr) -> midiDe(c, tr) })?.let { it.nombre to x.cuerdas } }.distinctBy { it.first }.take(10), firma(),
            { p -> if (f != null) { val txt = Ritmo.poner(f.readText(), p); f.writeText(txt); cola.execute { guardarEnDescargas(f.nameWithoutExtension, t, txt) } } else patronSinArchivo[t] = p },
            { pantRitmo = null; reabrir() }).also { it.abrir() }
    }
    /** La base de rasgueos: el de cada canción que se abre. Se guarda aquí y en Descargas («Mis rasgueos.txt»). */
    private fun ritmosDeCanciones(): List<Pair<String, String>> = try { File(filesDir, "rasgueos.txt").readLines().mapNotNull { l -> l.split('\t').takeIf { it.size == 2 && Ritmo.valido(it[1]) }?.let { it[0] to it[1] } } } catch (e: Exception) { emptyList() }
    private fun recordarRitmo(t: String, p: String) {
        val l = ritmosDeCanciones(); if (t to p in l) return
        val x = ((listOf(t to p) + l.filter { it.first != t }).take(500)).joinToString("\n") { "${it.first}\t${it.second}" } + "\n"
        File(filesDir, "rasgueos.txt").writeText(x); cola.execute { copiarADescargas("Mis rasgueos", "de mis canciones.txt", "text/plain", x.toByteArray()) }
    }
    /** El archivo de la tablatura que se está viendo (ahí se guarda el avance, y su copia en Descargas). */
    private var archivoAbierto: File? = null
    private fun archivoActual(): File? = archivoAbierto?.takeIf { it.exists() } ?: audioActual?.let { u -> guitarras().firstOrNull { it.uri == u }?.let { archivoInterno(it.clave) } }?.takeIf { it.exists() }
        ?: importadas().firstOrNull { f -> try { f.bufferedReader().use { it.readLine() } == tituloActual } catch (e: Exception) { false } }
    private fun aprender() {
        pararMusica(); if (golpesTodos.isEmpty()) return
        val f = archivoActual(); val t = tituloActual
        paso = Paso(this, tituloLimpio(t), Ritmo.auto(golpesBase, ritmoActual), audioActual, sonido, f?.let { Leccion.leerAvance(it.readText()) } ?: emptySet(),
            { s -> if (f != null) { val txt = Leccion.ponerAvance(f.readText(), s); f.writeText(txt); cola.execute { guardarEnDescargas(f.nameWithoutExtension, t, txt) } } }, { paso = null; reabrir() }).also { it.abrir() }
    }

    /** 🎤 Solo los acordes, para acompañar. Si el Separador ya sacó las 6 pistas, los busca en el piano y el bajo (una sola vez). */
    private fun acompanar() {
        pararMusica(); if (golpesBase.isEmpty()) return
        val f = archivoActual(); val t = tituloActual
        fun guarda(txt: String) { f!!.writeText(txt); cola.execute { guardarEnDescargas(f.nameWithoutExtension, t, txt) } }
        val o = f?.let { Oido.leer(it.readText()) }; val p = if (f != null) audioActual?.let { u -> guitarras().firstOrNull { it.uri == u } }?.let { pistasDe(it) } else null
        fun abre(o: Oido.Oidos?) { paso = AcordesPaso(this, tituloLimpio(t), golpesBase, audioActual, sonido, f?.let { Acompanar.leer(it.readText()) } ?: Acompanar.Avance(), patron, ritmoActual, o, p?.let { u -> { av, no -> Analizador(this).banda(u, f!!.nameWithoutExtension, av, no) } },
            { v -> if (f != null) guarda(Acompanar.poner(f.readText(), v)) }, { paso = null; aprender() }, { paso = null; reabrir() }).also { it.canto = { t -> Letra.guia(t, cantos, letra) }; it.abrir() } }
        if (p == null || o != null) abre(o) else paso = EscuchaPaso(this, tituloLimpio(t), sonido, { av, no -> Analizador(this).acordes(p, av, no) },
            { r -> if (r != null) { android.util.Log.i("TABJAT", "OIDO ${"%.1f".format(r.bpm)} por minuto, claro ${"%.2f".format(r.claro)}, ${r.tramos.size} tramos"); guarda(Oido.poner(f!!.readText(), r)) }; abre(r) }, { paso = null; reabrir() }).also { it.abrir() }
    }
    /** El archivo con las 6 pistas de la misma canción: mismo título y misma duración. */
    private fun pistasDe(g: Guitarra): Uri? {
        val base = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI; val col = arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.Audio.Media.DURATION)
        fun igual(t: String) = t.replace(Regex(" \\(\\d+\\)$"), "").trim().lowercase()
        return try {
            val dura = contentResolver.query(g.uri, arrayOf(MediaStore.Audio.Media.DURATION), null, null, null)?.use { if (it.moveToFirst()) it.getLong(0) else 0L } ?: 0L
            contentResolver.query(base, col, "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?", arrayOf("Download/JAT8D/Grabaciones separadas%"), null)?.use { c ->
                while (c.moveToNext()) { val m = Regex("^Pistas [0-9a-f]{12} - (.*)\\.[^.]+$").find(c.getString(1) ?: "") ?: continue
                    if (igual(m.groupValues[1]) == igual(g.titulo) && (dura == 0L || c.getLong(2) == 0L || Math.abs(dura - c.getLong(2)) < 2000)) return@use ContentUris.withAppendedId(base, c.getLong(0)) }
                null }
        } catch (e: Exception) { null }
    }

    override fun onStop() { super.onStop(); paso?.dormir(); pantRitmo?.callar() }

    override fun onDestroy() { cerrarPaso(); pararMusica(); try { sonido.liberar() } catch (e: Exception) {}; cancelar = true; super.onDestroy() }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (paso != null) paso!!.atras() else if (!enLista && pantRitmo == null && menuVer?.isAttachedToWindow == true && menuVer?.visibility == View.VISIBLE) abrirMenu(false) else if (pantRitmo != null) pantRitmo!!.atras() else if (!enLista && !trabajando) volver() else if (enLista && !enInicio && !trabajando) mostrarInicio() else @Suppress("DEPRECATION") super.onBackPressed()
    }

    // ---------------- Ayudas de pantalla ----------------

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun boton(texto: String, fondo: Int, letra: Int = Color.WHITE): Button = Button(this).apply {
        text = texto; isAllCaps = false; textSize = 17f; setTextColor(letra); typeface = Typeface.DEFAULT_BOLD
        background = Relieve.boton(this@MainActivity, fondo); stateListAnimator = null
        setPadding(dp(12), dp(10), dp(12), dp(10))
    }

    private fun texto(t: String, tam: Float, color: Int = TEXTO, negrita: Boolean = false) = TextView(this).apply {
        text = t; textSize = tam; setTextColor(color); if (negrita) typeface = Typeface.DEFAULT_BOLD
    }

    private fun pantalla(titulo: String, cuerpo: LinearLayout.() -> Unit) {
        val raiz = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = Relieve.fondo(); setPadding(dp(14), dp(14), dp(14), dp(4)) }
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
        addView(texto("JAT – Jorge Andrés Toledo · Cuenca, Ecuador · enero 2027", 12f, GRIS).apply { gravity = Gravity.CENTER })
    }

    /** Un aviso que no se va solo (el toast dura poco para leerlo). */
    private fun aviso(t: String) { if (!isFinishing) AlertDialog.Builder(this).setTitle("⚠ No se pudo abrir").setMessage(t).setPositiveButton("Entendido", null).show() }
    private fun toast(t: String) = Toast.makeText(this, t, Toast.LENGTH_LONG).show()

    // ---------------- Pantalla 1: guitarras separadas ----------------

    private var enInicio = false
    /** 🏠 Cuatro botones grandes; lo demás, en el menú. */
    private fun mostrarInicio() {
        mostrarLista(); enInicio = true; val dias = leerDias(); val r = Practicar.racha(dias, java.time.LocalDate.now().toEpochDay()); val ult = ultima()
        val raiz = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = Relieve.fondo(); setPadding(dp(14), dp(12), dp(14), dp(4)) }
        raiz.addView(LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; addView(texto("Tablaturas JAT", 25f, negrita = true), LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)); addView(boton("☰ Menú", Color.parseColor("#EEEFF1"), TEXTO).apply { contentDescription = "Menú principal"; setOnClickListener { menuPrincipal() } }) })
        if (r > 0) raiz.addView(texto("🔥 " + if (r == 1) "1 día tocando" else "$r días seguidos tocando", 18f, Color.parseColor("#C2410C"), true).apply { setPadding(0, dp(6), 0, 0) })
        fun grande(icono: String, t: String, para: String, c: Int, h: () -> Unit) = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; background = Relieve.boton(this@MainActivity, c); setPadding(dp(14), dp(6), dp(12), dp(10)); isClickable = true; contentDescription = t; setOnClickListener { h() }
            addView(texto(icono, 38f).apply { gravity = Gravity.CENTER }, LinearLayout.LayoutParams(dp(62), ViewGroup.LayoutParams.WRAP_CONTENT))
            addView(LinearLayout(this@MainActivity).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(8), 0, 0, 0); addView(texto(t, 25f, Color.WHITE, true)); addView(texto(para, 16f, Color.WHITE).apply { maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.END }) }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)) }
        for (v in listOf(
            grande("🧭", "Aprender", "Tu ruta: qué canción te toca, de fácil a difícil", VERDE) { camino(false) },
            grande("🪜", "Practicar", ult?.let { "«${tituloLimpio(it.first)}»: posturas, cambios y escalas" } ?: "Posturas, cambios, escalas y rasgueo", AZUL) { if (ult == null) camino(false) else { ult.second(); practicar() } },
            grande("🎸", "Tocar", "Tus canciones, con la bolita que salta", Color.parseColor("#9A3412")) { mostrarLista() },
            grande("📈", "Mi progreso", "Estrellas, días tocados y lo que ya dominas", Color.parseColor("#1F4E79")) { camino(true) }))
            raiz.addView(v, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f).apply { topMargin = dp(10) })
        raiz.addView(firma()); scroll = null; setContentView(raiz)
    }
    /** La última canción que se abrió y cómo volver a abrirla. */
    private fun ultima(): Pair<String, () -> Unit>? = try { val f = File(prefs.getString("ultima", "") ?: ""); if (!f.isFile) null else if (f.parentFile == carpetaImportadas()) f.bufferedReader().use { it.readLine() } to { verImportada(f) } else if (!tienePermiso()) null else guitarras().firstOrNull { archivoInterno(it.clave) == f }?.let { g -> g.titulo to { verGuardada(g) } } } catch (e: Exception) { null }
    private fun menuPrincipal() {
        val l = listOf<Pair<String, () -> Unit>>("➕ Agregar una canción" to { agregando = true; mostrarLista() }, "🎯 Afinador" to { enLista = false; Tablatura.sextaRe = false; afinar { mostrarInicio() } }, "⬇ Actualizar la app (tienes la ${versionMia()})" to { actualizar() })
        AlertDialog.Builder(this).setTitle("☰ Menú").setItems(l.map { it.first }.toTypedArray()) { _, i -> l[i].second() }.setNegativeButton("Cerrar", null).show()
    }
    private var agregando = false

    private fun mostrarLista() {
        enLista = true; enInicio = false; mesa = null; enMesa = false; deCarpeta = false; enCarpeta = false; deCatalogo = false; enCatalogo = false
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        pantalla("🎸 Mis canciones") {
            addView(boton("← Inicio", Color.parseColor("#EEEFF1"), TEXTO).apply { setOnClickListener { mostrarInicio() } }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(6) })
            val caja = LinearLayout(this@MainActivity).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(8), dp(2), 0, dp(6)); visibility = if (agregando) View.VISIBLE else View.GONE }
            fun puerta(t: String, para: String, c: Int, h: () -> Unit) { caja.addView(boton(t, c).apply { setOnClickListener { h() } }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) }); caja.addView(texto(para, 15f, GRIS).apply { setPadding(0, dp(3), 0, 0) }) }
            puerta("📁 Mis archivos XML", "Todas las partituras que tienes en el celular, también las recién bajadas.", VERDE) { misArchivos() }
            puerta("🎵 Carpetas de canciones", "Por artista o por canción, de la A a la Z.", VERDE) { mostrarCatalogo() }
            puerta("🔎 Buscar música en MuseScore", "Abre la página para bajar una partitura.", AZUL) { buscarMuseScore() }
            puerta("📥 Importar tablatura", "Un archivo Guitar Pro, MusicXML, MIDI o de texto.", AZUL) { elegir(REQ_IMPORTAR, "*/*") }
            puerta("📂 Abrir guardada", "Una tablatura que guardaste antes.", AZUL) { elegir(REQ_IMPORTAR, "*/*") }
            puerta("🎵 Otro audio", "Arma la tablatura de una guitarra sola grabada. Es aproximada.", AZUL) { elegir(REQ_AUDIO, "audio/*") }
            addView(boton("➕ Agregar una canción", VERDE).apply { textSize = 20f; setOnClickListener { agregando = caja.visibility != View.VISIBLE; caja.visibility = if (agregando) View.VISIBLE else View.GONE } }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) })
            addView(caja)
            val canciones = canciones()
            if (canciones.isNotEmpty()) {
                addView(texto("🎚 Canciones con sus pistas", 19f, negrita = true).apply { setPadding(0, dp(14), 0, dp(6)) })
                for (d in canciones) {
                    val l = File(d, "datos.txt").readLines()
                    addView(boton("🎚 ${l.getOrElse(1) { d.name }} · ${l.getOrElse(2) { "?" }} pistas", VERDE).apply {
                        gravity = Gravity.START or Gravity.CENTER_VERTICAL
                        setOnClickListener { abrirCancion(d, l[0]) }
                    }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) })
                }
            }
            val imps = importadas()
            if (imps.isNotEmpty()) {
                addView(texto("📥 Importadas", 19f, negrita = true).apply { setPadding(0, dp(14), 0, dp(6)) })
                for (f in imps) {
                    val titulo = try { f.bufferedReader().use { it.readLine() } ?: f.name } catch (e: Exception) { f.name }
                    addView(boton("🎼 $titulo", Color.parseColor("#E1F5EE"), Color.parseColor("#085041")).apply {
                        gravity = Gravity.START or Gravity.CENTER_VERTICAL
                        setOnClickListener { val txt = f.readText(); ver(titulo, null, Tablatura.leer(txt), Tablatura.ritmo(txt), Tablatura.voces(txt), Tablatura.esSextaRe(txt), f) }
                    }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) })
                }
            }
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
                if (hoja(g, false) != null) {
                    caja.addView(boton("🎚 Escoger instrumentos", AZUL).apply { setOnClickListener { abrirHoja(g) } }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(8) })
                    caja.addView(texto("Voz, guitarra, teclado… Elige cuáles quieres y haz una sola tablatura.", 15f, GRIS).apply { setPadding(0, dp(4), 0, 0) })
                }
                if (hecha) caja.addView(LinearLayout(this@MainActivity).apply {
                    addView(boton("🎓 Nota por nota", VERDE).apply { textSize = 16f; contentDescription = "Aprender paso a paso"; setOnClickListener { verGuardada(g); if (!trabajando) aprender() } }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply { marginEnd = dp(8) })
                    addView(boton("🎤 Solo acordes", VERDE).apply { textSize = 16f; setOnClickListener { verGuardada(g); if (!trabajando) acompanar() } }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f)) },
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(6) })
                if (hecha) caja.addView(boton(if (vieja) "⚠ Rehacer: tiene notas corridas" else "↻ Hacerla de nuevo",
                    if (vieja) Color.parseColor("#B26A00") else Color.parseColor("#EEEFF1"), if (vieja) Color.WHITE else TEXTO).apply { setOnClickListener { crear(g) } },
                    LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(6) })
                addView(caja, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
            }
        }
    }

    /** Las notas de todos los instrumentos que el Separador dejó al final del archivo de la guitarra: …<mxl>[largo]JATFINH1. Sin [todo], solo dice si están. */
    private fun hoja(g: Guitarra, todo: Boolean): ByteArray? = try { contentResolver.openFileDescriptor(g.uri, "r")!!.use { d -> java.io.FileInputStream(d.fileDescriptor).use { f ->
        val n = d.statSize; val pie = ByteArray(12); f.channel.position(n - 12); java.io.DataInputStream(f).readFully(pie)
        if (String(pie, 4, 8, Charsets.ISO_8859_1) != "JATFINH1") null else if (!todo) pie
        else { val k = java.nio.ByteBuffer.wrap(pie).int; if (k !in 1..5_000_000 || k > n - 12) null else ByteArray(k).also { f.channel.position(n - 12 - k); java.io.DataInputStream(f).readFully(it) } } } } } catch (e: Exception) { null }
    private fun abrirHoja(g: Guitarra) { Thread { val b = hoja(g, true); main.post { if (b == null) aviso("No pude leer los instrumentos de «${g.titulo}».") else importarBytes(b, "${g.titulo}.mxl") } }.start() }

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

    private fun anchoEnLetras(tam: Float = 18f): Int {
        val p = Paint().apply { typeface = Typeface.MONOSPACE; textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, tam, resources.displayMetrics) }
        val disponible = resources.displayMetrics.widthPixels - dp(14) * 2 - dp(16)
        return (disponible / p.measureText("-")).toInt().coerceIn(14, 80)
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
                val txt = Tablatura.texto(g.titulo, bloques).let { n -> archivoInterno(g.clave).let { if (it.exists()) it.readText().let { v -> Practicar.rehecha(v, Oido.heredar(v, n)) } else n } }
                archivoInterno(g.clave).writeText(txt)
                val guardada = guardarEnDescargas(g, txt)
                main.post {
                    trabajando = false
                    toast(if (guardada) "Tablatura guardada en Descargas/ReproductorJAT/Tablaturas" else "Tablatura lista (no se pudo copiar a Descargas)")
                    ver(g.titulo, g.uri, bloques, archivo = archivoInterno(g.clave)); if (alTerminar) { alTerminar = false; aprender() }
                }
            } catch (e: Throwable) {
                main.post {
                    trabajando = false; alTerminar = false
                    if (e !is InterruptedException) toast("⚠ " + (if (e is OutOfMemoryError) "El celular se quedó sin memoria." else e.message ?: "No se pudo"))
                    mostrarLista()
                }
            }
        }.start()
    }

    private fun archivoInterno(clave: String) = File(File(filesDir, "tablaturas").apply { mkdirs() }, "$clave.txt")

    /** Respaldo: copia la tablatura en Descargas/ReproductorJAT/Tablaturas (queda aunque se desinstale la app). */
    private fun guardarEnDescargas(g: Guitarra, txt: String): Boolean = guardarEnDescargas(g.clave, g.titulo, txt)

    private fun guardarEnDescargas(clave: String, titulo: String, txt: String) =
        copiarADescargas("Tablatura $clave", "$titulo.txt", "text/plain", txt.toByteArray(Charsets.UTF_8))

    /** Copia en Descargas/ReproductorJAT/Tablaturas; si ya había una con el mismo [inicio] de nombre, la reemplaza. */
    private fun copiarADescargas(inicio: String, resto: String, tipo: String, datos: ByteArray): Boolean {
        if (Build.VERSION.SDK_INT < 29) return false
        return try {
            val punto = resto.lastIndexOf('.').let { if (it < 0) resto.length else it }
            val nombre = "$inicio - ${resto.take(punto).replace(Regex("[\\\\/:*?\"<>|]"), " ").take(80)}${resto.drop(punto)}"
            contentResolver.query(MediaStore.Downloads.EXTERNAL_CONTENT_URI, arrayOf(MediaStore.MediaColumns._ID),
                "${MediaStore.MediaColumns.RELATIVE_PATH} = ? AND ${MediaStore.MediaColumns.DISPLAY_NAME} LIKE ?",
                arrayOf(CARPETA_T, "$inicio %"), null)?.use { c ->
                while (c.moveToNext()) try { contentResolver.delete(ContentUris.withAppendedId(MediaStore.Downloads.EXTERNAL_CONTENT_URI, c.getLong(0)), null, null) } catch (e: Exception) {}
            }
            val v = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, nombre)
                put(MediaStore.MediaColumns.MIME_TYPE, tipo)
                put(MediaStore.MediaColumns.RELATIVE_PATH, CARPETA_T)
            }
            val u = contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v) ?: return false
            contentResolver.openOutputStream(u)!!.use { it.write(datos) }
            true
        } catch (e: Exception) { false }
    }

    private fun verGuardada(g: Guitarra) {
        val txt = archivoInterno(g.clave).readText()
        val bs = Tablatura.leer(txt)
        if (bs.isEmpty()) { crear(g); return }
        ver(g.titulo, g.uri, bs, Tablatura.ritmo(txt), Tablatura.voces(txt), Tablatura.esSextaRe(txt), archivoInterno(g.clave))
    }

    // ---------------- Pantalla 2: ver la tablatura (con línea de tiempo) ----------------

    private var tabs = listOf<TabView>()
    private var audioActual: Uri? = null
    private var velocidad = 1.0
    private var bloqueActivo = -1
    private lateinit var txtAhora: TextView
    private lateinit var txtCanto: TextView
    private lateinit var btnPlay: Button
    private lateinit var txtVel: TextView
    private lateinit var barraVel: android.widget.SeekBar
    private lateinit var lista: LinearLayout
    private lateinit var cajaBucle: LinearLayout
    private lateinit var txtBucle: TextView
    /** Todos los golpes con su segundo (sirve para rearmar los renglones al cambiar la letra). */
    private var golpesTodos = listOf<Tablatura.GolpeVista>()
    /** Acorde que empieza en cada golpe (por su segundo, para que no dependa de cómo se parten los renglones). */
    private var acordesPorT = mapOf<Double, Acordes.Acorde>()
    private var ritmoActual: Double? = null
    /** Lo último que se tocó: "notas" o "guitarra" (para «▶ desde aquí»). */
    private var modo = "notas"
    /** Pedazo que se repite: desde el renglón [bucleA] hasta el [bucleB] (índices en [tabs]); -1 = sin repetir. */
    private var bucleA = -1
    private var bucleB = -1
    private val prefs by lazy { getSharedPreferences("ajustes", MODE_PRIVATE) }
    private var tamLetra: Float
        get() = prefs.getFloat("tamLetra", 22f)
        set(v) { prefs.edit().putFloat("tamLetra", v).apply() }
    private var colores: Boolean
        get() = prefs.getBoolean("colores", false)
        set(v) { prefs.edit().putBoolean("colores", v).apply() }
    private var cuentaEntrada: Boolean
        get() = prefs.getBoolean("cuenta", false)
        set(v) { prefs.edit().putBoolean("cuenta", v).apply() }
    private var subirVelocidad: Boolean
        get() = prefs.getBoolean("subirVel", false)
        set(v) { prefs.edit().putBoolean("subirVel", v).apply() }

    private fun chip(t: String, activo: Boolean = false) = boton(t, if (activo) AZUL else Color.parseColor("#EEEFF1"), if (activo) Color.WHITE else TEXTO).apply {
        textSize = 15f; setPadding(dp(6), dp(6), dp(6), dp(6))
    }

    private var voces = listOf<String>()
    private val silencio = HashSet<Int>()
    private fun ver(titulo: String, audio: Uri?, bloques: List<Tablatura.Bloque>, ritmo: Double? = null, nombres: List<String> = emptyList(), re: Boolean = false, archivo: File? = null) {
        enLista = false; enMesa = false; enCarpeta = false; enCatalogo = false; cerrarPaso()
        tituloActual = titulo; archivoAbierto = archivo; reabrir = { ver(titulo, audio, bloques, ritmo, nombres, re, archivo) }
        pararMusica()
        Tablatura.sextaRe = re
        audioActual = audio
        ritmoActual = ritmo
        bucleA = -1; bucleB = -1
        modo = if (audio != null) "guitarra" else "notas"
        golpesBase = bloques.flatMap { it.golpes }.sortedBy { it.t }
        patron = archivoActual()?.let { Ritmo.leer(it.readText()) } ?: patronSinArchivo[titulo]
        val nv = (golpesBase.maxOfOrNull { it.voz } ?: 0) + 1
        voces = List(nv) { nombres.getOrNull(it) ?: "Guitarra ${it + 1}" }; silencio.clear()
        val conCanto = archivoActual()?.let { try { it.readText() } catch (e: Exception) { null } } ?: ""; cantos = Letra.leerCantos(conCanto); letra = Letra.leer(conCanto)
        ponerRitmo(); archivoActual()?.let { prefs.edit().putString("ultima", it.path).apply() }
        val raiz = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = Relieve.fondo(); setPadding(dp(12), dp(12), dp(12), dp(4)) }
        // ---- arriba, fijo: título, botones, velocidad y "Ahora" ----
        val menu = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(2), 0, dp(2), dp(8)) }; val tapa = ScrollView(this).apply { addView(menu); visibility = View.GONE }; menuVer = tapa
        raiz.addView(LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL
            addView(boton("←", Color.parseColor("#EEEFF1"), TEXTO).apply { contentDescription = "Volver"; setOnClickListener { @Suppress("DEPRECATION") onBackPressed() } }, LinearLayout.LayoutParams(dp(52), ViewGroup.LayoutParams.WRAP_CONTENT))
            addView(texto(tituloLimpio(titulo), 18f, negrita = true).apply { maxLines = 2; ellipsize = android.text.TextUtils.TruncateAt.END; setPadding(dp(10), 0, dp(6), 0) }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
            btnMenu = boton("☰ Menú", AZUL).apply { contentDescription = "Menú de la canción"; setOnClickListener { abrirMenu(tapa.visibility != View.VISIBLE) } }; addView(btnMenu) })
        if (re) raiz.addView(texto("🎵 Antes de tocar, baja la 6ª cuerda de Mi a Re", 16f))
        fun rotulo(t: String, para: String = "") { menu.addView(texto(t, 18f, negrita = true).apply { setPadding(0, dp(12), 0, dp(4)) }); if (para.isNotEmpty()) menu.addView(texto(para, 14f, GRIS).apply { setPadding(0, 0, 0, dp(4)) }) }
        fun opciones(vararg l: Triple<String, String, () -> Unit>) { menu.addView(LinearLayout(this).apply { setPadding(0, dp(3), 0, dp(3)); l.forEachIndexed { i, x -> addView(boton(x.first, VERDE).apply { textSize = 16f; setPadding(dp(4), dp(11), dp(4), dp(11)); contentDescription = x.second; setOnClickListener { abrirMenu(false); x.third() } }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply { if (i > 0) marginStart = dp(8) }) } }) }
        rotulo("Aprender", "Nota por nota: igual que la grabación. Solo acordes: acompañar, más fácil. Ritmo: cómo mover la mano.")
        opciones(Triple("🎓 Nota por nota", "Aprender paso a paso", ::aprender), Triple("🎤 Solo acordes", "Solo acordes", ::acompanar))
        opciones(Triple("↓↑ Ritmo", "Ritmo del rasgueo", ::abrirRitmo), Triple("🎯 Afinador", "Afinador", { afinar { reabrir() } }))
        opciones(Triple("🗜 Cejilla", "Cejilla", ::cejilla), Triple("🎤 Letra", "Poner la letra", ::pedirLetra))
        if (audio != null) { rotulo("Qué suena al tocar"); opciones(Triple("🎧 La guitarra", "Oír la guitarra grabada", { pausaT = null; empezarGuitarra(0.0) }), Triple("🎸 Solo las notas", "Solo las notas", { pausaT = null; empezarNotas(maxOf(0, bucleA)) })) }
        else opciones(Triple("🎸 Solo las notas", "Solo las notas", { pausaT = null; empezarNotas(maxOf(0, bucleA)) }))
        rotulo("Sonido y vista")
        // sonido de las notas: guitarra de acero o de nylon (grabaciones reales)
        val filaTipo = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(2), 0, dp(4)) }
        lateinit var bAcero: Button; lateinit var bNylon: Button
        fun pintarTipo() {
            val acero = sonido.guitarra == "acero"
            bAcero.background = Relieve.boton(this, if (acero) VERDE else Color.parseColor("#EEEFF1"))
            bAcero.setTextColor(if (acero) Color.WHITE else TEXTO)
            bNylon.background = Relieve.boton(this, if (!acero) VERDE else Color.parseColor("#EEEFF1"))
            bNylon.setTextColor(if (!acero) Color.WHITE else TEXTO)
        }
        fun elegirTipo(t: String) {
            sonido.guitarra = t; pintarTipo()
            if (sonido.sonando) { pausar(); seguirTocando() }
            sonido.tocar(listOf(52, 55, 59, 64))   // un acorde para oír cómo suena
        }
        bAcero = boton("Guitarra de acero", VERDE).apply { setOnClickListener { elegirTipo("acero") } }
        bNylon = boton("Guitarra de nylon", VERDE).apply { setOnClickListener { elegirTipo("nylon") } }
        filaTipo.addView(bAcero, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8) })
        filaTipo.addView(bNylon, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        pintarTipo()
        menu.addView(filaTipo)
        // varias guitarras juntas: 🔊/🔇 para cada una
        if (nv > 1) {
            val filaV = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(2), 0, dp(4)) }
            for (v in 0 until nv) {
                lateinit var b: Button
                fun pintar() { b.text = (if (v in silencio) "🔇 " else "🔊 ") + voces[v]; pintarChip(b, v !in silencio) }
                b = chip("").apply { setOnClickListener {
                    if (!silencio.remove(v)) { if (silencio.size == nv - 1) { toast("Deja sonando al menos una guitarra"); return@setOnClickListener }; silencio.add(v) }
                    pintar(); for (t in tabs) t.alpha = if (t.bloque.golpes[0].voz in silencio) 0.35f else 1f
                    if (sonido.sonando) { sonido.detener(); empezarNotas(maxOf(0, bloqueActivo)) }
                } }
                pintar()
                filaV.addView(b, (if (nv > 3) LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT) else LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f)).apply { if (v < nv - 1) marginEnd = dp(6) })
            }
            menu.addView(if (nv > 3) android.widget.HorizontalScrollView(this).apply { addView(filaV) } else filaV)
        }
        // velocidad 50 % – 100 %
        val filaVel = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        txtVel = texto("Velocidad 100 %", 15f, GRIS)
        filaVel.addView(txtVel)
        barraVel = android.widget.SeekBar(this).apply {
            max = 10; progress = ((velocidad - 0.5) / 0.05).toInt()
            setOnSeekBarChangeListener(object : android.widget.SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: android.widget.SeekBar?, p: Int, deUsuario: Boolean) {
                    velocidad = 0.5 + p * 0.05; txtVel.text = "Velocidad ${Math.round(velocidad * 100)} %"
                }
                override fun onStartTrackingTouch(sb: android.widget.SeekBar?) {}
                override fun onStopTrackingTouch(sb: android.widget.SeekBar?) { aplicarVelocidad() }
            })
        }
        filaVel.addView(barraVel, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        txtVel.text = "Velocidad ${Math.round(velocidad * 100)} %"
        menu.addView(filaVel)
        // letra, colores y cuenta 1-2-3-4
        val filaAj = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(2), 0, dp(2)) }
        val lpc = { LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) } }
        filaAj.addView(chip("A−").apply { setOnClickListener { cambiarLetra(-2f) } }, lpc())
        filaAj.addView(chip("A+").apply { setOnClickListener { cambiarLetra(2f) } }, lpc())
        lateinit var bCol: Button; lateinit var bCuenta: Button
        bCol = chip("🎨 Colores", colores).apply { setOnClickListener { colores = !colores; armarLista() ; pintarChip(bCol, colores) } }
        bCuenta = chip("🥁 1-2-3-4", cuentaEntrada).apply { setOnClickListener { cuentaEntrada = !cuentaEntrada; pintarChip(bCuenta, cuentaEntrada)
            toast(if (cuentaEntrada) "Antes de empezar sonarán 4 tics para que entres a tiempo" else "Sin cuenta de entrada") } }
        filaAj.addView(bCol, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.6f).apply { marginEnd = dp(6) })
        filaAj.addView(bCuenta, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1.6f))
        menu.addView(filaAj)
        // pedazo que se repite
        cajaBucle = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(10), dp(6), dp(10), dp(6)); visibility = View.GONE
            background = GradientDrawable().apply { setColor(Color.parseColor("#E1F5EE")); cornerRadius = dp(8).toFloat() }
        }
        txtBucle = texto("", 16f, Color.parseColor("#085041"), true)
        cajaBucle.addView(txtBucle)
        val filaB = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        filaB.addView(android.widget.CheckBox(this).apply {
            text = "Subir 5 % cada vuelta"; textSize = 15f; isChecked = subirVelocidad
            setOnCheckedChangeListener { _, v -> subirVelocidad = v }
        }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        filaB.addView(chip("✕ Quitar").apply { setOnClickListener { quitarBucle() } })
        cajaBucle.addView(filaB)
        raiz.addView(cajaBucle, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(4) })
        txtAhora = texto("Toca un número para oír esa nota, o el nombre de un acorde.", 17f).apply {
            setPadding(dp(10), dp(8), dp(10), dp(8))
            background = GradientDrawable().apply { setColor(Color.parseColor("#FFF4CC")); cornerRadius = dp(8).toFloat() }
        }
        txtCanto = texto("", 19f, Color.parseColor("#8E0F18"), true).apply { setPadding(dp(10), dp(8), dp(10), dp(8)); minLines = 2; maxLines = 4; background = GradientDrawable().apply { setColor(Color.parseColor("#FDE8E4")); cornerRadius = dp(8).toFloat() }; contentDescription = null; setOnClickListener { pedirLetra() } }
        raiz.addView(txtCanto, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(4) }); mostrarCanto(null); buscarCanto()
        raiz.addView(txtAhora, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { topMargin = dp(4); bottomMargin = dp(4) })
        // ---- la tablatura, con desplazamiento ----
        lista = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val sc = ScrollView(this).apply { addView(lista) }
        scroll = sc
        armarLista()
        menu.addView(firma())
        raiz.addView(android.widget.FrameLayout(this).apply { addView(sc); addView(tapa) }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        // ---- abajo, siempre a la mano: desde el principio, tocar o pausar, y practicar ----
        btnPlay = boton("▶ Tocar", VERDE).apply { textSize = 24f; contentDescription = "Tocar o pausar la canción"; setPadding(dp(4), dp(13), dp(4), dp(13)); setOnClickListener { abrirMenu(false); if (suenaAlgo()) pausar() else seguirTocando() } }
        raiz.addView(LinearLayout(this).apply { setPadding(0, dp(6), 0, dp(4))
            addView(boton("⏮", Color.parseColor("#EEEFF1"), TEXTO).apply { textSize = 22f; contentDescription = "Desde el principio"; setOnClickListener { abrirMenu(false); pausaT = null; tocarDesde(maxOf(0, bucleA)) } }, LinearLayout.LayoutParams(dp(56), ViewGroup.LayoutParams.MATCH_PARENT))
            addView(btnPlay, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1.25f).apply { marginStart = dp(8) })
            addView(boton("🪜 Practicar", AZUL).apply { textSize = 18f; contentDescription = "Practicar antes de tocar"; setPadding(dp(4), dp(13), dp(4), dp(13)); setOnClickListener { practicar() } }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply { marginStart = dp(8) }) })
        setContentView(raiz)
    }
    private var menuVer: View? = null; private var btnMenu: Button? = null
    private fun abrirMenu(si: Boolean) { menuVer?.visibility = if (si) View.VISIBLE else View.GONE; scroll?.visibility = if (si) View.GONE else View.VISIBLE; btnMenu?.text = if (si) "✕ Cerrar" else "☰ Menú" }

    // ---------------- 🪜 Practicar, 🎯 afinar y 🗜 cejilla ----------------
    private fun practicar() {
        pararMusica(); pausaT = null; val f = archivoActual(); val t = tituloActual; val clave = f?.nameWithoutExtension ?: "sin"; fun cinta(k: Int) = File(File(filesDir, "grabaciones").apply { mkdirs() }, "$clave-$k.wav")
        paso = Practica(this, tituloLimpio(t), golpesBase, sonido, f?.let { Practicar.leer(it.readText()) } ?: Practicar.Avance(), leerDias(),
            { v -> if (f != null) { val x = Practicar.poner(f.readText(), v); f.writeText(x); cola.execute { guardarEnDescargas(f.nameWithoutExtension, t, x) } } },
            { d -> val x = "Días que toqué\n" + d.sorted().joinToString("\n") { java.time.LocalDate.ofEpochDay(it).toString() } + "\n"; File(filesDir, "dias.txt").writeText(x); cola.execute { copiarADescargas("Mi práctica", "días tocados.txt", "text/plain", x.toByteArray()) } },
            audioActual, { k, b -> val w = wav(b); cinta(k).writeBytes(w); cola.execute { copiarADescargas("Mi grabación $clave-${k + 1}", "${tituloLimpio(t)} estrofa ${k + 1}.wav", "audio/x-wav", w) } }, { k -> cinta(k).takeIf { it.exists() } },
            { paso = null; afinar { reabrir(); practicar() } }, { paso = null; reabrir() }).also { it.abrir() }
    }
    /** 🧭 📈 Todas las canciones guardadas, con su nivel y su avance. */
    private fun camino(progreso: Boolean) { enLista = false; window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        paso = Camino(this, sonido, leerDias(), { leerCanciones() }, { paso = null; mostrarInicio() }).also { it.abrir(progreso) } }
    private fun leerCanciones(): List<Cancion> { val gs = try { if (tienePermiso()) guitarras() else emptyList() } catch (e: Exception) { emptyList() }
        fun una(f: File, t: String, abre: () -> Unit): Cancion? = try { val txt = f.readText(); val b = Tablatura.leer(txt).flatMap { it.golpes }.sortedBy { it.t }; val ps = Practicar.partes(b); val av = Practicar.leer(txt); val re = Tablatura.esSextaRe(txt)
            if (ps.isEmpty()) null else Cancion(tituloLimpio(t), Practicar.nivel(b, ps), ps.size, av, Acompanar.leer(txt).acordes.map { Acompanar.letra(it) }, av.posturas.filter { it !in av.cuestan }.mapNotNull { Practicar.nombreDe(it, re) }.distinct(), av.cuestan.mapNotNull { (k, v) -> Practicar.nombreDe(k, re)?.let { it to v } }) { paso = null; abre() } } catch (e: Exception) { null }
        return gs.mapNotNull { g -> archivoInterno(g.clave).takeIf { it.exists() }?.let { f -> una(f, g.titulo) { verGuardada(g) } } } + importadas().mapNotNull { f -> val t = try { f.bufferedReader().use { it.readLine() } } catch (e: Exception) { null } ?: f.name; una(f, t) { verImportada(f) } } }
    private fun verImportada(f: File) { val txt = f.readText(); ver(txt.lineSequence().first(), null, Tablatura.leer(txt), Tablatura.ritmo(txt), Tablatura.voces(txt), Tablatura.esSextaRe(txt), f) }
    private fun leerDias(): MutableSet<Long> { val f = File(filesDir, "dias.txt")
        // si se reinstaló la app, los días vuelven desde la copia en Descargas
        val l = ArrayList<File>(); if (f.exists()) l.add(f); try { if (leeTodo()) File(android.os.Environment.getExternalStorageDirectory(), CARPETA_T).listFiles { q -> q.name.startsWith("Mi práctica") }?.let { l.addAll(it) } } catch (e: Exception) {}
        return l.flatMap { x -> try { x.readLines().mapNotNull { q -> try { java.time.LocalDate.parse(q.trim()).toEpochDay() } catch (e: Exception) { null } } } catch (e: Exception) { emptyList() } }.toHashSet() }
    private fun wav(b: ByteArray): ByteArray { val sr = Oreja.SR; val h = java.nio.ByteBuffer.allocate(44).order(java.nio.ByteOrder.LITTLE_ENDIAN); h.put("RIFF".toByteArray()).putInt(36 + b.size).put("WAVEfmt ".toByteArray()).putInt(16).putShort(1).putShort(1).putInt(sr).putInt(sr * 2).putShort(2).putShort(16).put("data".toByteArray()).putInt(b.size); return h.array() + b }
    private fun afinar(volver: () -> Unit) { pararMusica(); paso = Afinador(this, sonido) { paso = null; volver() }.also { it.abrir() } }
    /** Dónde poner la cejilla para que los acordes de la canción sean más fáciles. */
    private fun cejilla() {
        pararMusica(); val ts = Oido.leer(archivoActual()?.readText() ?: "")?.tramos ?: Acompanar.tramos(golpesBase.filter { it.voz == 0 && it.cuerdas.isNotEmpty() }) { Tablatura.alAire(it) }; val l = Acompanar.lista(ts); val c = if (l.isEmpty()) 0 else Acompanar.capo(ts)
        fun con(k: Int) = l.joinToString("   ") { Acompanar.letra(Acompanar.conCapo(it, k)) }
        val d = AlertDialog.Builder(this).setTitle(if (c > 0) "🗜 Ponla en el traste $c" else "🗜 No hace falta cejilla").setNegativeButton("Cerrar", null)
            .setMessage("La cejilla es una pinza que aprieta todas las cuerdas. Sirve para tocar los acordes con formas más fáciles, y suena igual.\n\n" + if (l.isEmpty()) "En esta canción no encuentro acordes claros." else if (c > 0) "Sin cejilla:  ${con(0)}\n\nCon la cejilla en el traste $c:  ${con(c)}\n\nVale para acompañar con acordes. Si tocas la tablatura nota por nota, tócala sin cejilla." else "Estos acordes ya son los más fáciles:  ${con(0)}")
        if (c > 0) d.setPositiveButton("Ver cómo se pisan") { _, _ -> acompanar() }; d.show()
    }

    /** «Sting__Shape_of_my_heart_1796699293318» → «Sting - Shape of my heart». */
    private fun tituloLimpio(t: String) = t.replace(Regex("_\\d{8,}$"), "").replace("__", " - ").replace('_', ' ').trim().ifEmpty { t }

    private fun pintarChip(b: Button, activo: Boolean) {
        b.background = Relieve.boton(this, if (activo) AZUL else Color.parseColor("#EEEFF1"))
        b.setTextColor(if (activo) Color.WHITE else TEXTO)
    }

    private fun cambiarLetra(d: Float) {
        val n = (tamLetra + d).coerceIn(14f, 34f)
        if (n == tamLetra) { toast(if (d > 0) "Ya está en la letra más grande" else "Ya está en la letra más pequeña"); return }
        tamLetra = n
        armarLista()
    }

    /** Arma los renglones con el tamaño de letra y los colores elegidos (sin parar la música). */
    private fun armarLista() {
        val tam = tamLetra
        val bloques = Tablatura.bloquesJuntas(golpesTodos, anchoEnLetras(tam), Tablatura.sextaRe)
        lista.removeAllViews()
        lista.addView(texto("Arriba la 1ª cuerda (Mi agudo), abajo la 6ª (Mi grave). El número es el traste; 0 = al aire. " +
            "Toca ▶ para empezar en ese renglón, ⏸ para pausarlo y 🔁 para repetirlo." + (if (golpesTodos.any { it.mano != null }) " Flechas: ↓ la mano baja hacia el piso, ↑ sube, ✕ mute (golpe seco)." else ""), 14f, GRIS).apply { setPadding(0, dp(4), 0, dp(4)) })
        val vs = ArrayList<TabView>(); val bf = ArrayList<Button>()
        for ((k, b) in bloques.withIndex()) {
            val cab = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL; setPadding(0, dp(8), 0, dp(2)) }
            cab.addView(chip("▶ " + Tablatura.tiempo(b.segundo)).apply { setTextColor(AZUL); setPadding(dp(14), dp(8), dp(14), dp(8)); setOnClickListener { botonFila(k) }; bf.add(this) })
            cab.addView(chip("🔁").apply { setOnClickListener { marcarBucle(k) } }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginStart = dp(8) })
            val v = b.golpes[0].voz
            if (voces.size > 1) cab.addView(texto("🎸 " + voces[v], 15f, if (v == 0) VERDE else AZUL, true).apply { setPadding(dp(10), 0, 0, 0) })
            lista.addView(cab)
            val hasta = bloques.drop(k + 1).firstOrNull { it.golpes[0].voz == v }?.golpes?.first()?.t ?: 1e9; val desde = if (k == 0) -1.0 else b.golpes.first().t
            var debajo: View? = null      // la letra va debajo de la tablatura, para cantar mientras se toca
            if (cantos.isNotEmpty() && v == 0) { val l = letra.filter { it.t >= desde && it.t < hasta }.map { "🎤 " + it.texto }; val aqui = cantos[0].de.let { it >= desde && it < hasta }
                if (aqui) lista.addView(texto("▼ Aquí empieza el canto (${Tablatura.tiempo(cantos[0].de)})", 17f, Color.parseColor("#8E0F18"), true).apply { setPadding(dp(4), 0, 0, dp(2)) })
                if (l.isNotEmpty()) debajo = texto(l.joinToString("\n"), 19f, Color.parseColor("#8E0F18"), true).apply { setPadding(dp(6), dp(6), 0, dp(2)) } }
            val ac = HashMap<Int, Acordes.Acorde>()
            for ((i, g) in b.golpes.withIndex()) acordesPorT[g.t]?.let { ac[i] = it }
            val tv = TabView(this, b, tam, colores, ac, { g, cuerda -> tocarNota(g, cuerda) }, { a -> tocarAcorde(a) })
            if (v in silencio) tv.alpha = 0.35f
            lista.addView(tv, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { setMargins(dp(3), dp(2), dp(3), dp(6)) }); debajo?.let { lista.addView(it) }
            vs.add(tv)
        }
        tabs = vs; botonesFila = bf; pintado = ""
        bloqueActivo = -1
        pintarBucle()
        txtAhora.textSize = tam * 0.95f
    }

    private fun midiDe(c: Int, tr: Int) = Tablatura.alAire(c) + tr

    /** Describe un golpe: "2ª cuerda (Si), traste 3 = Re". */
    private fun describir(g: Tablatura.GolpeVista, solo: Int? = null): String {
        val cs = if (solo != null) listOf(solo to g.cuerdas[solo]!!) else g.cuerdas.toList().sortedByDescending { it.first }
        return cs.joinToString("\n") { (c, tr) ->
            Tablatura.nombreCuerda(c) + ", " + (if (tr == 0) "al aire" else "traste $tr") + " = " + Tablatura.nombreNota(midiDe(c, tr)).replace(Regex("-?\\d+$"), "")
        }
    }

    /** Lo que va después, en corto: "Sigue: 3ª traste 2 · 2ª al aire". */
    private fun corto(g: Tablatura.GolpeVista): String = g.cuerdas.toList().sortedByDescending { it.first }
        .joinToString(" · ") { (c, tr) -> "${6 - c}ª " + if (tr == 0) "al aire" else "traste $tr" }

    private fun tocarNota(g: Tablatura.GolpeVista, cuerda: Int?) {
        val midis = if (cuerda != null) listOf(midiDe(cuerda, g.cuerdas[cuerda]!!)) else g.cuerdas.map { (c, tr) -> midiDe(c, tr) }
        if (cuerda == null || g.mano == 'x') sonido.tocarGolpe(g) else sonido.tocar(midis)
        txtAhora.text = "🔊 " + (g.mano?.let { Ritmo.decir(it) + "\n" } ?: "") + describir(g, cuerda) + (g.nota?.let { "\n✏ Arreglo: $it" } ?: "")
        for (t in tabs) if (t.bloque.golpes.none { it === g }) t.elegido = -1
    }

    private fun tocarAcorde(a: Acordes.Acorde) {
        sonido.tocar(a.midis)
        txtAhora.text = "🎵 ${a.simbolo} = ${a.nombre}"
    }

    private val sonido by lazy { Sonido(this) }

    /** Pulso para la cuenta de entrada: el ritmo del archivo, o 0,6 s si no se sabe. */
    private fun pulso() = ritmoActual?.let { 60.0 / it.coerceIn(30.0, 300.0) } ?: 0.6

    // ---- ▶ ⏸ tocar y pausar ----
    /** Dónde quedó en pausa (segundo de la canción); null = desde el principio. */
    private var pausaT: Double? = null; private var enCuenta = false; private var filaPedida = 0; private var inicioT = 0.0; private var turnoG = 0
    /** El renglón que acaba de terminar: si se toca justo cuando cambia, también pausa. */
    private var filaAntes = -1; private var cambioFila = 0L
    private var botonesFila = listOf<Button>(); private var pintado = ""
    private fun suenaAlgo() = enCuenta || sonido.sonando || try { reproductor?.isPlaying == true } catch (e: Exception) { false }
    private fun filaDe(t: Double) = tabs.indexOfLast { it.bloque.golpes.isNotEmpty() && it.bloque.golpes.first().t <= t + .05 && it.bloque.golpes[0].voz !in silencio }.coerceAtLeast(0)
    /** ▶ o ⏸ en el botón grande y en el renglón que suena. */
    private fun pintarPlay() {
        if (!::btnPlay.isInitialized) return; val suena = suenaAlgo(); val k = if (suena) (if (bloqueActivo < 0 || enCuenta || (sonido.segundoActual() ?: 1e9) < inicioT - .05) filaPedida else bloqueActivo) else pausaT?.let { filaDe(it) } ?: -1
        val x = "$suena $k ${botonesFila.size}"; if (x == pintado) return; pintado = x
        btnPlay.text = if (suena) "⏸ Pausa" else if (pausaT != null) "▶ Seguir" else "▶ Tocar"
        for ((i, b) in botonesFila.withIndex()) { val t = (if (i != k) "▶ " else if (suena) "⏸ " else "▶ Seguir ") + Tablatura.tiempo(tabs[i].bloque.segundo); if (b.text.toString() != t) { b.text = t; b.background = Relieve.boton(this, if (i == k) VERDE else Color.parseColor("#EEEFF1")); b.setTextColor(if (i == k) Color.WHITE else AZUL) } }
    }
    private fun pausar() {
        val r = reproductor; if (enCuenta || r?.isPlaying == true) { turnoG++; if (r?.isPlaying == true) { pausaT = r.currentPosition / 1000.0; r.pause() } else pausaT = inicioT; enCuenta = false }
        else if (sonido.sonando) { pausaT = maxOf(inicioT, sonido.segundoActual() ?: inicioT); sonido.detener() }
        pintado = ""; pintarPlay(); android.util.Log.i("TABJAT", "PAUSA en ${pausaT}")
    }
    private fun seguirTocando() { android.util.Log.i("TABJAT", "SIGUE desde $pausaT"); val t = pausaT; if (modo == "guitarra" && audioActual != null) empezarGuitarra(t ?: inicioBucle() ?: 0.0) else empezarNotas(if (t != null) filaDe(t) else maxOf(0, bucleA), t) }

    /** Empieza la guitarra grabada desde [seg], con cuenta de entrada si está elegida. */
    private fun empezarGuitarra(seg: Double) {
        val uri = audioActual ?: return
        modo = "guitarra"; if (sonido.sonando) sonido.detener()
        try {
            val mp = reproductor ?: MediaPlayer().apply {
                setDataSource(this@MainActivity, uri); prepare()
                setOnCompletionListener { pausaT = null; pintado = ""; pintarPlay() }
            }
            reproductor = mp; if (mp.isPlaying) mp.pause()
            mp.seekTo(maxOf(0, ((seg - 0.15) * 1000).toInt())); pausaT = null; inicioT = seg; filaPedida = filaDe(seg)
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); val mio = ++turnoG
            fun arranca() { if (reproductor !== mp || turnoG != mio) return; enCuenta = false; try { mp.playbackParams = mp.playbackParams.setSpeed(velocidad.toFloat()) } catch (e: Exception) {}; mp.start(); seguir(); pintado = ""; pintarPlay() }
            if (cuentaEntrada) { val sep = pulso() / velocidad; enCuenta = true; sonido.tocarClics(4, sep); main.postDelayed({ arranca() }, (sep * 4 * 1000).toLong()) } else arranca()
            pintado = ""; pintarPlay()
        } catch (e: Exception) { enCuenta = false; toast("No se pudo reproducir la guitarra") }
    }

    /** Toca las notas desde el renglón [k], o desde el segundo [t] si venía de una pausa (hasta el final, o hasta el fin del pedazo que se repite). */
    private fun empezarNotas(k: Int, t: Double? = null) {
        turnoG++; enCuenta = false; reproductor?.let { if (it.isPlaying) it.pause() }
        modo = "notas"; val enBucle = bucleA >= 0 && k in bucleA..bucleB
        val hasta = if (enBucle) bucleB else tabs.size - 1
        val todosG = (k..hasta).flatMap { tabs.getOrNull(it)?.bloque?.golpes ?: emptyList() }.filter { it.voz !in silencio }.sortedBy { it.t }
        val golpes = if (t == null) todosG else todosG.dropWhile { it.t < t - .25 }.ifEmpty { todosG }
        pausaT = null; if (golpes.isEmpty()) return
        inicioT = golpes[0].t; filaPedida = k
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        sonido.tocarTablatura(golpes, velocidad, if (cuentaEntrada) 4 else 0, pulso()) {
            main.post {
                if (enBucle && bucleA >= 0) { otraVuelta(); empezarNotas(bucleA) }   // se repite el pedazo
                else { pausaT = null; pintado = ""; pintarPlay() }
            }
        }
        seguir(); pintado = ""; pintarPlay()
    }

    /** Al terminar una vuelta del pedazo: sube 5 % la velocidad si está elegido (hasta 100 %). */
    private fun otraVuelta() {
        if (!subirVelocidad || velocidad >= 0.999) return
        velocidad = minOf(1.0, velocidad + 0.05)
        barraVel.progress = Math.round((velocidad - 0.5) / 0.05).toInt()
        txtVel.text = "Velocidad ${Math.round(velocidad * 100)} %"
        reproductor?.let { r -> if (r.isPlaying) try { r.playbackParams = r.playbackParams.setSpeed(velocidad.toFloat()) } catch (e: Exception) {} }
        toast("Bien: velocidad ${Math.round(velocidad * 100)} %")
    }

    /** El botón de un renglón: empieza ahí; si ese renglón ya suena, lo pausa; si está en pausa, sigue donde quedó. */
    private fun botonFila(k: Int) { val t = pausaT; if (suenaAlgo() && (botonesFila.getOrNull(k)?.text?.startsWith("⏸") == true || k == filaAntes && android.os.SystemClock.uptimeMillis() - cambioFila < 900)) pausar() else if (!suenaAlgo() && t != null && filaDe(t) == k) seguirTocando() else tocarDesde(k) }
    /** Empieza en el renglón [k], con la guitarra o con las notas (lo último que se usó). */
    private fun tocarDesde(k: Int) {
        val b = tabs.getOrNull(k)?.bloque ?: return
        if (bucleA >= 0 && k !in bucleA..bucleB) quitarBucle()
        if (modo == "guitarra" && audioActual != null) empezarGuitarra(b.golpes.firstOrNull()?.t ?: b.segundo) else empezarNotas(k)
    }

    // ---- 🔁 repetir un pedazo ----
    private fun marcarBucle(k: Int) {
        when {
            bucleA < 0 -> { bucleA = k; bucleB = k }
            k == bucleA && k == bucleB -> { quitarBucle(); return }
            k < bucleA -> bucleA = k
            else -> bucleB = k
        }
        pintarBucle()
        toast(if (bucleA == bucleB) "Se repetirá este renglón. Toca 🔁 en otro renglón para alargar el pedazo." else "Se repetirá de ${Tablatura.tiempo(tabs[bucleA].bloque.segundo)} a ${finBucle()?.let { Tablatura.tiempo(it) } ?: "el final"}")
        // si ya suena, salta al inicio del pedazo
        if (sonido.sonando) empezarNotas(bucleA)
        else reproductor?.let { if (it.isPlaying) it.seekTo(((inicioBucle() ?: 0.0) * 1000).toInt()) }
    }

    private fun quitarBucle() {
        bucleA = -1; bucleB = -1
        pintarBucle()
    }

    private fun inicioBucle(): Double? = tabs.getOrNull(bucleA)?.bloque?.golpes?.firstOrNull()?.t
    /** Fin del pedazo: cuando empieza el renglón siguiente (o un poco después del último golpe). */
    private fun finBucle(): Double? {
        if (bucleB < 0) return null
        val ult = (bucleA..bucleB).maxOf { tabs[it].bloque.segundo }
        return tabs.drop(bucleB + 1).map { it.bloque.segundo }.filter { it > ult + 0.001 }.minOrNull()
            ?: (bucleA..bucleB).maxOf { tabs[it].bloque.golpes.last().t } + 1.0
    }

    private fun pintarBucle() {
        for ((i, t) in tabs.withIndex()) t.enBucle = bucleA >= 0 && i in bucleA..bucleB
        if (!::cajaBucle.isInitialized) return
        if (bucleA < 0) { cajaBucle.visibility = View.GONE; return }
        cajaBucle.visibility = View.VISIBLE
        txtBucle.text = "🔁 Repitiendo de ${Tablatura.tiempo(tabs[bucleA].bloque.segundo)} a ${finBucle()?.let { Tablatura.tiempo(it) } ?: "el final"}"
    }

    private fun aplicarVelocidad() {
        val r = reproductor
        if (r != null && r.isPlaying) try { r.playbackParams = r.playbackParams.setSpeed(velocidad.toFloat()) } catch (e: Exception) {}
        if (sonido.sonando) {
            // se vuelve a armar a la nueva velocidad, desde el renglón que suena
            val k = maxOf(0, bloqueActivo)
            sonido.detener(); empezarNotas(if (bucleA >= 0 && k !in bucleA..bucleB) bucleA else k)
        }
    }

    /** Cada ~40 ms: mueve la línea de tiempo, ilumina la nota y deja a la vista el renglón que suena. */
    private var siguiendo = false
    private fun seguir() {
        if (siguiendo) return
        siguiendo = true
        val paso = object : Runnable {
            override fun run() {
                val r = reproductor
                val guitarraSuena = r != null && r.isPlaying
                val t = if (guitarraSuena) r!!.currentPosition / 1000.0 else sonido.segundoActual()
                // con la guitarra grabada, el pedazo que se repite vuelve al inicio aquí
                if (guitarraSuena && t != null && bucleA >= 0) {
                    val fin = finBucle(); val ini = inicioBucle()
                    if (fin != null && ini != null && t >= fin) { otraVuelta(); r!!.seekTo(maxOf(0, ((ini - 0.1) * 1000).toInt())) }
                }
                if (t == null) {
                    // en pausa o preparando las notas: se deja la raya donde quedó; si ya nada suena, se suelta el bucle
                    if (!sonido.sonando && !guitarraSuena && !enCuenta) { siguiendo = false; pintarPlay(); return }
                } else marcar(t)
                pintarPlay(); main.postDelayed(this, 40)
            }
        }
        main.post(paso)
    }

    // ---------------- 🎤 Cuándo se canta y la letra ----------------
    private var cantos = listOf<Letra.Canto>(); private var letra = listOf<Letra.Linea>()
    private fun mostrarCanto(t: Double?) { val x = Letra.guia(t, cantos, letra); if (txtCanto.text.toString() != x) txtCanto.text = x; val v = if (x.isEmpty()) View.GONE else View.VISIBLE; if (txtCanto.visibility != v) txtCanto.visibility = v }
    /** La primera vez que se abre una canción separada: mide la pista de la voz (unos segundos) y lo deja guardado. */
    private fun buscarCanto() {
        val u = audioActual ?: return; val f = archivoActual() ?: return; if (Letra.tieneCantos(f.readText())) return
        val g = guitarras().firstOrNull { it.uri == u } ?: return; val t = tituloActual
        Thread { try { val p = pistasDe(g) ?: return@Thread; val c = Analizador(this).cantos(p) { isDestroyed }
            main.post { if (f.exists()) { val x = Letra.ponerCantos(f.readText(), c); f.writeText(x); cola.execute { guardarEnDescargas(f.nameWithoutExtension, t, x) }; android.util.Log.i("TABJAT", "CANTO ${c.size} frases, empieza en ${c.firstOrNull()?.de}")
                if (tituloActual == t && !enLista) { cantos = c; mostrarCanto(null); armarLista() } } } } catch (e: Throwable) { android.util.Log.w("TABJAT", "CANTO", e) } }.start()
    }
    private fun pedirLetra() {
        val f = archivoActual() ?: return; pararMusica(); val t = tituloActual; if (golpesBase.isEmpty()) return; val cs = cantos.ifEmpty { listOf(Letra.Canto(golpesBase.first().t, golpesBase.last().t + 1)).also { toast("No sé cuándo se canta en esta canción: reparto la letra por igual. Si copias una con tiempos (formato LRC), queda exacta.") } }
        val e = android.widget.EditText(this).apply { hint = "Pega aquí la letra, una frase en cada línea"; textSize = 18f; minLines = 5; maxLines = 9; gravity = Gravity.TOP; setText(letra.joinToString("\n") { it.texto }) }
        val c = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(6), dp(20), 0) }
        c.addView(texto("1. Toca «Buscar» y copia la letra.\n2. Vuelve aquí y toca «Pegar».\n3. Toca «Listo»: la app pone cada línea donde se canta.", 17f))
        val fila = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(8), 0, dp(8)) }
        fila.addView(boton("🔎 Buscar", AZUL).apply { setOnClickListener { abrirChrome("https://www.google.com/search?q=" + Uri.encode("letra " + tituloLimpio(t).substringBefore(" · "))); prefs.edit().remove("enChrome").apply() } }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8) })
        fila.addView(boton("📋 Pegar", VERDE).apply { setOnClickListener { val x = (getSystemService(CLIPBOARD_SERVICE) as android.content.ClipboardManager).primaryClip?.getItemAt(0)?.coerceToText(this@MainActivity); if (x.isNullOrBlank()) toast("Primero copia la letra") else e.setText(x) } }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        c.addView(fila); c.addView(e)
        AlertDialog.Builder(this).setTitle("🎤 La letra").setView(ScrollView(this).apply { addView(c) }).setNegativeButton("Cancelar", null).setPositiveButton("Listo") { _, _ ->
            if (cantos.isEmpty() && e.text.isBlank()) return@setPositiveButton; cantos = cs; letra = Letra.repartir(e.text.toString(), cs); val x = Letra.poner(Letra.ponerCantos(f.readText(), cantos), letra); f.writeText(x); cola.execute { guardarEnDescargas(f.nameWithoutExtension, t, x) }; mostrarCanto(null); armarLista()
        }.show()
    }

    private fun marcar(t: Double) {
        mostrarCanto(t)
        // el renglón que suena de cada guitarra (con varias juntas, uno por guitarra)
        val act = IntArray(voces.size.coerceAtLeast(1)) { -1 }
        for ((i, v) in tabs.withIndex()) if (v.bloque.golpes.isNotEmpty() && v.bloque.golpes.first().t <= t + 0.05) act[v.bloque.golpes[0].voz.coerceIn(act.indices)] = i
        for ((i, v) in tabs.withIndex()) { val nt = if (i in act) t else null; if (v.tiempo != nt) v.tiempo = nt }
        val k = act.indices.firstOrNull { it !in silencio && act[it] >= 0 }?.let { act[it] } ?: act.firstOrNull { it >= 0 } ?: -1
        if (k != bloqueActivo) {
            filaAntes = bloqueActivo; cambioFila = android.os.SystemClock.uptimeMillis(); bloqueActivo = k
            tabs.getOrNull(k)?.let { v -> scroll?.smoothScrollTo(0, maxOf(0, v.top - dp(90))) }
        }
        val v = tabs.getOrNull(k)
        if (v == null) { txtAhora.text = "Prepárate…"; return }
        v.tiempo = t
        val i = v.golpeEn(t)
        val g = v.bloque.golpes.getOrNull(i) ?: return
        val sig = v.bloque.golpes.getOrNull(i + 1) ?: tabs.drop(k + 1).firstOrNull { it.bloque.golpes[0].voz == g.voz }?.bloque?.golpes?.firstOrNull()
        val acorde = acordeVigente(g.t)
        txtAhora.text = (if (acorde != null) "🎵 ${acorde.simbolo}   " else "") + (g.mano?.let { Ritmo.decir(it) + "\n" } ?: "Ahora: ") + (if (g.mano == 'x') "" else if (g.mano != null) corto(g) else describir(g)) + (if (sig != null) "\nSigue: " + (sig.mano?.let { Ritmo.signo(it) + " " } ?: "") + (if (sig.mano == 'x') "mute" else corto(sig)) else "")
    }

    /** El último acorde que empezó antes de [t]. */
    private fun acordeVigente(t: Double): Acordes.Acorde? = acordesPorT.entries.filter { it.key <= t + 0.001 }.maxByOrNull { it.key }?.value

    private fun pararMusica() {
        try { reproductor?.release() } catch (e: Exception) {}
        reproductor = null; turnoG++; enCuenta = false; pausaT = null; pintado = ""
        try { sonido.detener() } catch (e: Exception) {}
        tabs.forEach { it.tiempo = null }
        bloqueActivo = -1
    }

    // ---------------- ⬇ Actualizar (última versión de GitHub) ----------------

    private fun versionMia() = try { packageManager.getPackageInfo(packageName, 0).versionName ?: "?" } catch (e: Exception) { "?" }

    private fun actualizar() {
        toast("Buscando versión nueva…")
        Thread {
            try {
                val c = java.net.URL("https://api.github.com/repos/Jtbarzallo/tablaturas_jat/releases/latest").openConnection() as java.net.HttpURLConnection
                c.connectTimeout = 10000; c.readTimeout = 10000
                val j = org.json.JSONObject(c.inputStream.bufferedReader().use { it.readText() })
                val nueva = j.getString("tag_name").removePrefix("v")
                val url = j.getJSONArray("assets").getJSONObject(0).getString("browser_download_url")
                val num = { v: String -> v.split('.').map { it.toIntOrNull() ?: 0 } }
                val (a, b) = num(nueva) to num(versionMia())
                val mayor = (0 until maxOf(a.size, b.size)).firstOrNull { a.getOrElse(it) { 0 } != b.getOrElse(it) { 0 } }?.let { a.getOrElse(it) { 0 } > b.getOrElse(it) { 0 } } ?: false
                main.post {
                    if (!mayor) toast("Ya tienes la última versión (${versionMia()})")
                    else AlertDialog.Builder(this).setTitle("Hay una versión nueva: $nueva")
                        .setMessage("Tienes la ${versionMia()}. Tus tablaturas no se borran.")
                        .setPositiveButton("Descargar e instalar") { _, _ -> bajar(url, nueva) }.setNegativeButton("Ahora no", null).show()
                }
            } catch (e: Exception) { main.post { toast("No se pudo revisar. ¿Hay internet?") } }
        }.start()
    }

    private fun bajar(url: String, v: String) {
        if (!packageManager.canRequestPackageInstalls()) {
            toast("Activa «Permitir de esta fuente» y vuelve a tocar ⬇ Actualizar")
            try { startActivity(Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName"))) } catch (e: Exception) {}
            return
        }
        val dm = getSystemService(DOWNLOAD_SERVICE) as android.app.DownloadManager
        val id = dm.enqueue(android.app.DownloadManager.Request(Uri.parse(url)).setTitle("Tablaturas JAT $v")
            .setMimeType("application/vnd.android.package-archive").setDestinationInExternalFilesDir(this, null, "TablaturasJAT-$v.apk")
            .setNotificationVisibility(android.app.DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED))
        toast("Descargando la versión $v…")
        Thread {
            // se revisa cada segundo hasta que termine (sin receptores: más liviano)
            repeat(300) {
                Thread.sleep(1000)
                val est = dm.query(android.app.DownloadManager.Query().setFilterById(id))?.use { if (it.moveToFirst()) it.getInt(it.getColumnIndexOrThrow(android.app.DownloadManager.COLUMN_STATUS)) else -1 } ?: -1
                if (est == android.app.DownloadManager.STATUS_SUCCESSFUL) {
                    main.post { try { startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(dm.getUriForDownloadedFile(id), "application/vnd.android.package-archive")
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (e: Exception) { toast("Descargada: ábrela desde las notificaciones") } }
                    return@Thread
                }
                if (est == android.app.DownloadManager.STATUS_FAILED || est == -1) { main.post { toast("No se pudo descargar. Prueba otra vez.") }; return@Thread }
            }
        }.start()
    }

    // ---------------- 🔎 MuseScore (se abre en Chrome, donde Jorge ya tiene su cuenta) ----------------

    private fun enlaceMuseScore(t: String) = Regex("https?://(?:[a-z]+\\.)?musescore\\.com/\\S*").find(t)?.value

    private fun buscarMuseScore() {
        val campo = android.widget.EditText(this).apply { hint = "Nombre de la canción, o pega el enlace"; textSize = 19f; setSingleLine()
            inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES }
        val caja = LinearLayout(this).apply { setPadding(dp(20), dp(8), dp(20), 0)
            addView(campo, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)) }
        AlertDialog.Builder(this).setTitle("Buscar en MuseScore")
            .setMessage("En Chrome toca «Download» y elige MusicXML. Después vuelve aquí.")
            .setView(caja)
            .setPositiveButton("Abrir en Chrome") { _, _ ->
                val t = campo.text.toString().trim()
                abrirChrome(enlaceMuseScore(t) ?: if (t.isEmpty()) "https://musescore.com/sheetmusic" else "https://musescore.com/sheetmusic?text=" + Uri.encode(t))
            }.setNegativeButton("Cancelar", null).show()
    }

    /** Siempre en Chrome: la app de MuseScore no deja bajar MusicXML. */
    private fun abrirChrome(url: String) {
        pararMusica()
        val i = Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try { startActivity(Intent(i).setPackage("com.android.chrome")) }
        catch (e: Exception) { try { startActivity(i) } catch (e2: Exception) { toast("No encontré Chrome en el celular"); return } }
        prefs.edit().putString("enChrome", url).putLong("enChromeT", System.currentTimeMillis()).apply()
    }

    /** Al volver de Chrome: un toque para elegir lo que se bajó. */
    override fun onResume() {
        super.onResume(); (paso as? ConOido)?.reanudar()
        if (esperaPermiso) { esperaPermiso = false; if (leeTodo()) mostrarCarpeta() }
        val url = prefs.getString("enChrome", null) ?: return
        val hace = System.currentTimeMillis() - prefs.getLong("enChromeT", 0)
        if (hace < 1500) return                      // todavía se está abriendo Chrome
        prefs.edit().remove("enChrome").apply()
        if (hace > 3 * 3600_000L || trabajando) return
        AlertDialog.Builder(this).setTitle("¿Ya bajaste la música?")
            .setMessage(if (leeTodo()) "La que acabas de bajar sale primera en la lista." else "Se abrirá la carpeta Descargas. Toca el archivo que bajaste (termina en .mxl, .musicxml o .mid).")
            .setPositiveButton(if (leeTodo()) "Ver mis archivos" else "Elegir el archivo") { _, _ -> if (leeTodo()) mostrarCarpeta() else elegir(REQ_IMPORTAR, "*/*", true) }
            .setNeutralButton("Volver a Chrome") { _, _ -> abrirChrome(url) }
            .setNegativeButton("Cerrar", null).show()
    }

    // ---------------- 📁 Mis archivos XML: la app los encuentra sola ----------------

    /** Se está viendo una canción abierta desde «Mis archivos XML»: atrás vuelve ahí. */
    private var deCarpeta = false
    private var enCarpeta = false
    private var esperaPermiso = false
    private fun leeTodo() = if (Build.VERSION.SDK_INT >= 30) android.os.Environment.isExternalStorageManager() else tienePermiso()

    private fun misArchivos() {
        if (trabajando) return
        if (leeTodo()) { mostrarCarpeta(); return }
        if (Build.VERSION.SDK_INT < 30) { pedirPermisos(); return }
        AlertDialog.Builder(this).setTitle("Un permiso, una sola vez")
            .setMessage("Para encontrar sola tus partituras, la app necesita permiso para ver los archivos del celular. Solo los lee: no borra ni cambia nada, y no los envía a ningún lado.\n\n1. Toca «Dar permiso».\n2. Prende el interruptor de Tablaturas JAT.\n3. Regresa con la flecha de atrás.")
            .setPositiveButton("Dar permiso") { _, _ ->
                esperaPermiso = true
                try { startActivity(Intent(android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:$packageName"))) }
                catch (e: Exception) { try { startActivity(Intent(android.provider.Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)) } catch (e2: Exception) { esperaPermiso = false; toast("No pude abrir los permisos del celular") } }
            }.setNegativeButton("Ahora no", null).show()
    }

    private fun mostrarCarpeta() {
        pararMusica(); enLista = false; enMesa = false; mesa = null; deCarpeta = false; deCatalogo = false; enCatalogo = false
        pantalla("📁 Mis archivos XML") {
            addView(boton("← Volver", Color.parseColor("#EEEFF1"), TEXTO).apply { setOnClickListener { mostrarLista() } })
            addView(texto("Buscando en tu celular…", 17f, GRIS).apply { setPadding(0, dp(12), 0, dp(8)) })
        }
        val c = contenido; enCarpeta = true; val info = c.getChildAt(1) as TextView
        Thread {
            @Suppress("DEPRECATION") val l = Carpeta.buscar(android.os.Environment.getExternalStorageDirectory())
            val ya = yaImportados()
            main.post {
                if (!enCarpeta || contenido !== c) return@post      // ya se fue a otra pantalla
                info.text = if (l.isEmpty()) "No encontré partituras en el celular. Descarga una (MusicXML o MIDI) y vuelve a entrar aquí." else "${l.size} encontradas, la más nueva primero. Toca una para abrirla.\n✔ = ya la abriste y quedó guardada en la app."
                for (m in l) c.addView(boton("${if (sinClave(m.archivo.name) in ya) "✔" else "🎼"} ${m.titulo}", Color.parseColor("#E1F5EE"), Color.parseColor("#085041")).apply {
                    textSize = 19f; gravity = Gravity.START or Gravity.CENTER_VERTICAL
                    setOnClickListener { abrirDeCarpeta(m.archivo) }
                }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) })
            }
        }.start()
    }

    // ---------------- 🎵 Carpetas de canciones: por artista o por canción ----------------

    /** Se está viendo una canción abierta desde las carpetas: atrás vuelve ahí. */
    private var deCatalogo = false
    private var enCatalogo = false
    private fun mostrarCatalogo() {
        if (trabajando) return
        pararMusica(); enLista = false; enMesa = false; mesa = null; deCarpeta = false; enCarpeta = false; deCatalogo = false
        val ancho = { LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(6) } }
        val gris = Color.parseColor("#EEEFF1"); val claro = Color.parseColor("#E1F5EE"); val oscuro = Color.parseColor("#085041")
        pantalla("🎵 Carpetas de canciones") { addView(boton("← Volver", gris, TEXTO).apply { setOnClickListener { mostrarLista() } }, ancho()); addView(texto("Abriendo…", 17f, GRIS)) }
        val c = contenido; enCatalogo = true
        Thread {
            val mias = ArrayList<Catalogo.Mia>(); val ya = HashSet<String>()
            fun mia(t: String, f: () -> Unit) { val x = Carpeta.titulo("$t."); if (ya.add(Catalogo.llano(x))) mias.add(Catalogo.Mia(x, f)) }
            for (d in canciones()) try { val l = File(d, "datos.txt").readLines(); mia(l.getOrElse(1) { d.name }) { abrirCancion(d, l[0]); deCatalogo = true } } catch (e: Exception) {}
            for (f in importadas()) try { val t = f.bufferedReader().use { it.readLine() } ?: f.name; mia(t) { val x = f.readText(); ver(t, null, Tablatura.leer(x), Tablatura.ritmo(x), Tablatura.voces(x), Tablatura.esSextaRe(x), f); deCatalogo = true } } catch (e: Exception) {}
            @Suppress("DEPRECATION") if (leeTodo()) for (m in Carpeta.buscar(android.os.Environment.getExternalStorageDirectory())) mia(m.titulo) { abrirDeCarpeta(m.archivo); deCatalogo = true }
            val l = Catalogo.juntar(assets.open("pedidas.txt").bufferedReader().use { it.readText() }, mias)
            main.post {
                if (!enCatalogo || contenido !== c) return@post      // ya se fue a otra pantalla
                c.removeViewAt(1)
                var porArtista = prefs.getString("carpetas", "a") == "a"
                val dos = LinearLayout(this); val info = texto("", 16f, GRIS).apply { setPadding(0, dp(2), 0, dp(6)) }; val res = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
                val campo = android.widget.EditText(this).apply { hint = "🔎 Buscar artista o canción"; textSize = 19f; setSingleLine(); inputType = android.text.InputType.TYPE_CLASS_TEXT or android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS
                    imeOptions = android.view.inputmethod.EditorInfo.IME_ACTION_DONE or android.view.inputmethod.EditorInfo.IME_FLAG_NO_EXTRACT_UI; setPadding(dp(12), dp(10), dp(12), dp(10)); background = GradientDrawable().apply { setColor(Color.WHITE); cornerRadius = dp(12).toFloat(); setStroke(dp(2), GRIS) } }
                fun fila(x: Catalogo.Cancion, conArtista: Boolean) = boton("", if (x.abrir != null) claro else Color.WHITE, if (x.abrir != null) oscuro else TEXTO).apply {
                    val t = (if (x.abrir != null) "✔ " else "🔎 ") + x.titulo; val d = (if (conArtista && x.artista.isNotEmpty()) x.artista + " · " else "") + if (x.abrir != null) "guardada" else "buscar"
                    text = SpannableString("$t\n$d").apply { setSpan(android.text.style.RelativeSizeSpan(.82f), t.length, length, 0); setSpan(android.text.style.StyleSpan(Typeface.NORMAL), t.length, length, 0); setSpan(ForegroundColorSpan(GRIS), t.length, length, 0) }
                    typeface = Typeface.DEFAULT; if (x.abrir == null) background = GradientDrawable().apply { setColor(Color.WHITE); cornerRadius = dp(12).toFloat(); setStroke(dp(1), Color.parseColor("#C9CED3")) }
                    textSize = 18f; gravity = Gravity.START or Gravity.CENTER_VERTICAL; contentDescription = "$t, $d"
                    setOnClickListener { x.abrir?.invoke() ?: buscarGratis(x.titulo, x.artista) }
                }
                fun cuantas(n: Int) = "$n " + if (n == 1) "canción" else "canciones"
                // teléfono pequeño: al buscar, el teclado tapa media pantalla; se esconde la firma y el cuadro sube para que se vean las canciones
                val raiz = scroll?.parent as? ViewGroup; val pie = raiz?.getChildAt(raiz.childCount - 1); val sc = scroll
                fun sitio() { val busca = campo.hasFocus() || campo.text.isNotEmpty(); pie?.visibility = if (busca) View.GONE else View.VISIBLE; if (busca) sc?.postDelayed({ sc.scrollTo(0, campo.top) }, 300) }
                campo.setOnFocusChangeListener { _, _ -> sitio() }
                lateinit var bA: Button; lateinit var bC: Button
                fun pinta() {
                    for ((b, si) in listOf(bA to porArtista, bC to !porArtista)) { b.background = Relieve.boton(this, if (si) VERDE else gris); b.setTextColor(if (si) Color.WHITE else TEXTO) }
                    res.removeAllViews(); val q = campo.text.toString(); sitio()
                    if (q.isNotBlank()) { val r = Catalogo.buscar(l, q); info.text = if (r.isEmpty()) "No está en la lista. Puedes buscarla en internet:" else cuantas(r.size); for (x in r.take(120)) res.addView(fila(x, true), ancho()); if (r.isEmpty()) res.addView(boton("🔎 Buscar «${q.trim()}»", VERDE).apply { setOnClickListener { buscarGratis(q.trim(), "") } }, ancho()); return }
                    val cs = Catalogo.carpetas(l, porArtista); info.text = "${cuantas(l.size)} en ${cs.size} carpetas. ✔ = ya la tienes."
                    for ((nom, son) in cs) {
                        val n = son.count { it.abrir != null }; val pie = "  ${son.size}" + if (n > 0) " · ✔ $n" else ""
                        val dentro = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(18), 0, 0, 0); visibility = View.GONE }
                        res.addView(boton("📁 $nom$pie", claro, oscuro).apply { textSize = 19f; gravity = Gravity.START or Gravity.CENTER_VERTICAL; setOnClickListener {
                            val ab = dentro.visibility == View.GONE; if (ab && dentro.childCount == 0) for (x in son) dentro.addView(fila(x, !porArtista), ancho())
                            dentro.visibility = if (ab) View.VISIBLE else View.GONE; text = (if (ab) "📂" else "📁") + " $nom$pie" } }, ancho()); res.addView(dentro) }
                }
                fun modo(a: Boolean) { porArtista = a; prefs.edit().putString("carpetas", if (a) "a" else "c").apply(); if (campo.text.isNotEmpty()) campo.setText("") else pinta() }
                bA = boton("Por artista", VERDE).apply { setOnClickListener { modo(true) } }; bC = boton("Por canción", VERDE).apply { setOnClickListener { modo(false) } }
                dos.addView(bA, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(8) }); dos.addView(bC, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                campo.addTextChangedListener(object : android.text.TextWatcher { override fun afterTextChanged(e: android.text.Editable?) = pinta(); override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, d: Int) {}; override fun onTextChanged(s: CharSequence?, a: Int, b: Int, d: Int) {} })
                c.addView(dos, ancho()); c.addView(campo, ancho()); c.addView(info); c.addView(res)
                c.addView(texto("Las que no tienen ✔ tienen dueño y no vienen incluidas. Toca una y escoge dónde buscarla: primero MuseScore, con tu suscripción; las demás son gratis. Bájala en Guitar Pro, MusicXML o MIDI y vuelve.", 15f, GRIS).apply { setPadding(0, dp(8), 0, dp(20)) })
                pinta()
            }
        }.start()
    }

    /** Las mismas páginas de Piano JAT y Fingerstyle JAT (canciones/catalogo.js): primero MuseScore, que Jorge ya paga; las demás, gratis y sin cuenta. */
    private fun buscarGratis(titulo: String, artista: String) {
        val a = artista.substringBefore(" (").replace("La La Land", "").trim(); val todo = "$titulo $a".trim()
        val no = "musescore.com ultimate-guitar.com songsterr.com scribd.com musicnotes.com sheetmusicplus.com sheetmusicdirect.com virtualsheetmusic.com jellynote.com flat.io".split(' ').joinToString(" ") { "-site:$it" }
        val sitios = listOf("MuseScore (MusicXML)" to "https://musescore.com/sheetmusic?text=" + Uri.encode("$todo guitar"), "GProTab (Guitar Pro)" to "https://gprotab.net/en/search?q=" + Uri.encode(titulo), "BitMidi (MIDI)" to "https://bitmidi.com/search?q=" + Uri.encode(todo), "MIDI World (MIDI)" to "https://www.midiworld.com/search/?q=" + Uri.encode(titulo),
            "Google (revisa que sea gratis)" to "https://www.google.com/search?q=" + Uri.encode("$todo (\"guitar pro\" OR gp5 OR musicxml OR midi) gratis $no"))
        AlertDialog.Builder(this).setTitle("🔎 $titulo").setItems(sitios.map { it.first }.toTypedArray()) { _, i -> abrirChrome(sitios[i].second) }.setNegativeButton("Cerrar", null).show()
    }

    private fun sinClave(n: String) = n.replace(Regex("^Partitura [0-9a-f]{12} - "), "")
    private fun abrirDeCarpeta(f: File) {
        Thread {
            val b = try { if (f.length() > 20_000_000) null else f.readBytes() } catch (e: Exception) { null }
            main.post { if (b == null) aviso("No pude leer «${f.name}».") else { importarBytes(b, sinClave(f.name)); deCarpeta = true } }
        }.start()
    }

    /** Los nombres de los archivos que ya quedaron guardados en la app. */
    private fun yaImportados(): Set<String> = (canciones().mapNotNull { d -> try { File(d, "datos.txt").useLines { it.firstOrNull() } } catch (e: Exception) { null } } +
        importadas().mapNotNull { f -> try { f.useLines { ls -> ls.take(6).firstNotNullOfOrNull { Regex("Importada de «(.*?)» \\(").find(it)?.groupValues?.get(1) } } } catch (e: Exception) { null } }).toSet()

    // ---------------- Importar tablaturas de internet ----------------

    private fun carpetaImportadas() = File(filesDir, "importadas").apply { mkdirs() }

    /** Tablaturas importadas (copias internas; el respaldo está en Descargas/ReproductorJAT/Tablaturas). */
    private fun importadas(): List<File> = carpetaImportadas().listFiles { f -> f.name.endsWith(".txt") }?.sortedByDescending { it.lastModified() } ?: emptyList()

    private fun importarUri(u: Uri, unir: Boolean = false) {
        prefs.edit().remove("enChrome").apply(); deCarpeta = false; deCatalogo = false
        val nombre = sinClave(nombreDe(u))
        Thread {
            val bytes = try { contentResolver.openInputStream(u)!!.use { it.readBytes() } } catch (e: Exception) { null }
            main.post { if (bytes == null) aviso("Android no me dejó leer ese archivo.\n\nÁbrelo desde aquí: toca «📥 Importar tablatura» y elígelo en Descargas.") else importarBytes(bytes, nombre, unir) }
        }.start()
    }

    private fun importarBytes(bytes: ByteArray, nombre: String, unir: Boolean = false) {
        pararMusica(); mesa = null
        if (bytes.size > 20_000_000) { toast("Ese archivo es demasiado grande para una tablatura"); return }
        // ¿es una tablatura guardada por esta misma app? (trae sus tiempos exactos)
        val comoTexto = try { String(bytes, Charsets.UTF_8) } catch (e: Exception) { "" }
        if (comoTexto.contains("Tablaturas JAT") && comoTexto.contains("\n@ ")) {
            val bs = Tablatura.leer(comoTexto)
            if (bs.isNotEmpty()) {
                val clave = Regex("^Tablatura[ _]([0-9a-f]{8})[ _]-[ _]").find(nombre)?.groupValues?.get(1)
                val g = clave?.let { c -> guitarras().firstOrNull { it.clave == c } }
                if (g != null) archivoInterno(g.clave).writeText(comoTexto)
                else File(carpetaImportadas(), "${comoTexto.hashCode().toUInt().toString(16).padStart(8, '0')}.txt").writeText(comoTexto)
                ver(comoTexto.lineSequence().firstOrNull() ?: nombre, g?.uri, bs, Tablatura.ritmo(comoTexto), Tablatura.voces(comoTexto), Tablatura.esSextaRe(comoTexto))
                return
            }
        }
        toast("Leyendo la tablatura…")
        Thread {
            try {
                val r = Importar.leer(bytes, nombre)
                if (r.pistas.size > 1) {
                    val m = prepararMesa(r, nombre, guardarCancion(r, nombre, bytes))
                    main.post { mostrarMesa(m); if (unir) hacerFinal() }
                } else main.post { unaPista(r, r.pistas[0], nombre) }
            } catch (e: Throwable) {
                android.util.Log.e("TABJAT", "IMPORTAR $nombre", e)
                main.post { aviso(when (e) {
                    is Importar.NoSoportado -> e.message ?: ""
                    is OutOfMemoryError -> "El celular se quedó sin memoria."
                    else -> "No pude leer «$nombre». Prueba con un archivo .gp5, .gp4, .gp3, MusicXML o MIDI.\n\nSi le pides ayuda a Claude, mándale una captura de esto:\n${e.javaClass.simpleName}: ${e.message?.take(160)}"
                }) }
            }
        }.start()
    }

    /** Una sola pista: si no cabe en la guitarra (piano…), se ofrece arreglarla. */
    private fun unaPista(r: Importar.Resultado, p: Importar.Pista, nombre: String) {
        if (Arreglo.conviene(p.notas)) elegirNivel(r, listOf(p), nombre, p) else guardarImportada(r, p, nombre)
    }

    // ---------------- 🎚 Mesa de pistas: todas en una pantalla ----------------

    /** Una canción con varias pistas: qué se oye, qué está oculto y cuál lleva la melodía (se recuerda). */
    private class MesaAbierta(val r: Importar.Resultado, val nombre: String, val dir: File, val ps: List<Importar.Pista>,
                              val cabe: IntArray, val igualA: IntArray) {
        val mudas = java.util.concurrent.ConcurrentHashMap.newKeySet<Int>()
        val ocultas = java.util.concurrent.ConcurrentHashMap.newKeySet<Int>()
        @Volatile var sola = -1
        var melodia = -1
        var desde = 0.0
        var y = 0
        val fin = ps.maxOf { it.golpes.last().t } + 1.0
        /** Las que se van a usar: ni ocultas ni silenciadas. */
        fun quedan() = ps.indices.filter { it !in ocultas && it !in mudas }
        fun suena(v: Int) = if (sola >= 0) v == sola else v !in ocultas && v !in mudas
        fun guardar() = try { File(dir, "eleccion.txt").writeText("mudas=${mudas.joinToString(",")}\nocultas=${ocultas.joinToString(",")}\nmelodia=$melodia\n") } catch (e: Exception) {}
    }
    private var mesa: MesaAbierta? = null
    private var enMesa = false
    private var minis = listOf<MiniPista>()

    /** Atrás: de una tablatura a su mesa de pistas (si salió de ahí); si no, a la lista. */
    private fun volver() {
        pararMusica()
        val m = mesa
        if (m != null && !enMesa) mostrarMesa(m) else if (deCatalogo && !enCatalogo) mostrarCatalogo() else if (deCarpeta && !enCarpeta) mostrarCarpeta() else mostrarLista()
    }

    private fun canciones(): List<File> = File(filesDir, "canciones").listFiles { f -> File(f, "datos.txt").exists() && File(f, "original").exists() }
        ?.sortedByDescending { it.lastModified() } ?: emptyList()

    /** Guarda el archivo entero (para no volver a buscarlo) y su respaldo en Descargas. */
    private fun guardarCancion(r: Importar.Resultado, nombre: String, bytes: ByteArray): File {
        val clave = bytes.contentHashCode().toUInt().toString(16).padStart(8, '0')
        val d = File(filesDir, "canciones/$clave").apply { mkdirs() }
        File(d, "original").writeBytes(bytes)
        File(d, "datos.txt").writeText("$nombre\n${r.titulo?.replace('\n', ' ')?.takeIf { it.isNotBlank() && !nombre.startsWith(it.take(30)) } ?: nombre.substringBeforeLast('.')}\n${r.pistas.size}\n")
        d.setLastModified(System.currentTimeMillis())
        copiarADescargas("Pistas $clave", nombre, "application/octet-stream", bytes)
        return d
    }

    private fun abrirCancion(d: File, nombre: String) {
        toast("Abriendo las pistas…")
        Thread {
            try {
                val m = prepararMesa(Importar.leer(File(d, "original").readBytes(), nombre), nombre, d)
                main.post { if (enLista) mostrarMesa(m) }
            } catch (e: Throwable) { main.post { toast("⚠ No pude abrir «$nombre». Impórtala otra vez.") } }
        }.start()
    }

    private fun prepararMesa(r: Importar.Resultado, nombre: String, d: File): MesaAbierta {
        val ps = r.pistas.sortedByDescending { if (it.esGuitarra) 1 else 0 }
        val m = MesaAbierta(r, nombre, d, ps, IntArray(ps.size) { Mesa.cabe(ps[it]) }, Mesa.repetidas(ps))
        val e = try { File(d, "eleccion.txt").readLines().associate { it.substringBefore('=') to it.substringAfter('=') } } catch (x: Exception) { null }
        fun lista(k: String) = e?.get(k)?.split(',')?.mapNotNull { it.toIntOrNull() }?.filter { it in ps.indices } ?: emptyList()
        m.mudas += lista("mudas"); m.ocultas += lista("ocultas")
        if (e == null) for (i in ps.indices) if (m.igualA[i] >= 0) m.ocultas += i      // las repetidas empiezan ocultas
        m.melodia = e?.get("melodia")?.toIntOrNull()?.takeIf { it in ps.indices } ?: Mesa.melodia(ps)
        return m
    }

    private var hacerFinal: () -> Unit = {}
    private fun mostrarMesa(m: MesaAbierta) {
        pararMusica()
        enLista = false; enCarpeta = false; enCatalogo = false; enMesa = true; mesa = m; m.sola = -1
        val gris = Color.parseColor("#EEEFF1")
        val y = m.y
        val raiz = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = Relieve.fondo(); setPadding(dp(12), dp(12), dp(12), dp(8)) }
        raiz.addView(texto((m.r.titulo?.takeIf { it.isNotBlank() } ?: m.nombre.substringBeforeLast('.')), 21f, negrita = true).apply { maxLines = 2 })
        raiz.addView(texto("Escucha y oculta las que no te sirvan. Con las que queden haces tu pista.", 16f, GRIS))
        val ancho = ViewGroup.LayoutParams.MATCH_PARENT; val justo = ViewGroup.LayoutParams.WRAP_CONTENT
        val fila = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; setPadding(0, dp(8), 0, dp(8)) }
        fila.addView(boton("←", gris, TEXTO).apply { contentDescription = "Volver"; setOnClickListener { volver() } })
        val oir = boton("▶ Escuchar todas", AZUL)
        fila.addView(oir, LinearLayout.LayoutParams(0, justo, 1f).apply { marginStart = dp(8) })
        raiz.addView(fila)

        val lista = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val final = boton("", VERDE).apply { textSize = 19f }
        val juntas = boton("👁 Ver sus tablaturas juntas", Color.parseColor("#E1F5EE"), Color.parseColor("#085041"))
        val verOcultas = boton("", gris, TEXTO)
        val pintores = ArrayList<() -> Unit>()
        fun pintar() {
            pintores.forEach { it() }
            val n = m.quedan().size
            final.text = if (n == 1) "🎸 Hacer mi pista final (1 pista)" else "🎸 Hacer mi pista final ($n pistas)"
            verOcultas.text = "👁 Ocultas (${m.ocultas.size}): volver a mostrar"
            verOcultas.visibility = if (m.ocultas.isEmpty()) View.GONE else View.VISIBLE
            oir.text = if (sonido.sonando) (if (m.sola >= 0) "⏸ Parar «${m.ps[m.sola].nombre}»" else "⏸ Parar") else "▶ Escuchar todas"
        }
        fun tocar(seg: Double) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            m.desde = seg
            Tablatura.sextaRe = false
            sonido.tocarPistas(m.ps.map { it.golpes }, seg, { m.suena(it) }) { main.post { if (enMesa && mesa === m) { m.desde = 0.0; m.sola = -1; pintar(); minis.forEach { it.ahora = -1.0 } } } }
            pintar(); seguirMesa(m)
        }
        fun parar() { sonido.segundoActual()?.let { m.desde = it }; sonido.detener(); m.sola = -1; pintar() }
        oir.setOnClickListener {
            if (sonido.sonando) parar()
            else if (m.quedan().isEmpty()) toast("No queda ninguna pista sonando")
            else tocar(if (m.desde < m.fin - 1.5) m.desde else 0.0)
        }

        val vs = ArrayList<MiniPista>()
        for ((v, p) in m.ps.withIndex()) {
            val caja = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(10), dp(8), dp(10), dp(8)) }
            val arriba = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
            val mudo = boton("", gris, TEXTO).apply { textSize = 22f; setPadding(0, 0, 0, 0) }
            mudo.setOnClickListener {
                if (m.sola >= 0) m.sola = -1 else if (!m.mudas.remove(v)) m.mudas.add(v)
                m.guardar(); pintar()
            }
            arriba.addView(mudo, LinearLayout.LayoutParams(dp(60), dp(52)))
            val nombre = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(10), 0, 0, 0) }
            nombre.addView(texto((if (p.esGuitarra) "🎸 " else "🎵 ") + p.nombre, 20f, negrita = true))
            val c = m.cabe[v]
            val igual = m.igualA[v].takeIf { it >= 0 }
            nombre.addView(texto(when {
                igual != null -> "Repetida: es igual a otra «${m.ps[igual].nombre}»"
                c >= 90 -> "✔ Cabe bien en la guitarra"
                c >= 60 -> "Cabe con algunos cambios"
                else -> "⚠ Casi no cabe: hay que cambiarla mucho"
            }, 15f, if (igual == null && c >= 90) VERDE else GRIS))
            arriba.addView(nombre, LinearLayout.LayoutParams(0, justo, 1f))
            caja.addView(arriba)
            val mini = MiniPista(this, p.golpes, m.fin) { seg -> tocar(seg) }
            vs.add(mini)
            caja.addView(mini, LinearLayout.LayoutParams(ancho, dp(34)).apply { topMargin = dp(6); bottomMargin = dp(6) })
            val abajo = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
            val sola = chip("🎧 Sola").apply { setOnClickListener {
                if (m.sola == v && sonido.sonando) parar()
                else { m.sola = v; if (sonido.sonando) pintar() else tocar(p.golpes[0].t.let { t0 -> if (m.desde > t0 && m.desde < p.golpes.last().t) m.desde else t0 }) }
            } }
            val mel = chip("⭐ Melodía").apply { setOnClickListener { m.melodia = v; m.mudas.remove(v); m.guardar(); pintar(); toast("«${p.nombre}» lleva la melodía: esa no se quita") } }
            val ocultar = chip("✕ Ocultar").apply { setOnClickListener {
                m.ocultas.add(v); if (m.sola == v) m.sola = -1
                if (m.melodia == v) Mesa.melodia(m.ps, m.quedan()).let { if (it >= 0) m.melodia = it }
                if (m.quedan().isEmpty() && sonido.sonando) sonido.detener()
                m.guardar(); pintar()
            } }
            for ((k, b) in listOf(sola, mel, ocultar).withIndex()) abajo.addView(b, LinearLayout.LayoutParams(0, dp(48), 1f).apply { if (k < 2) marginEnd = dp(6) })
            caja.addView(abajo)
            nombre.setOnClickListener { parar(); unaPista(m.r, p, m.nombre) }
            lista.addView(caja, LinearLayout.LayoutParams(ancho, justo).apply { bottomMargin = dp(8) })
            pintores.add {
                val oye = m.suena(v)
                caja.visibility = if (v in m.ocultas) View.GONE else View.VISIBLE
                caja.background = GradientDrawable().apply { setColor(if (oye) Color.WHITE else gris); cornerRadius = dp(12).toFloat(); setStroke(dp(if (oye) 2 else 1), if (oye) VERDE else Color.parseColor("#D0D4D9")) }
                mudo.text = if (oye) "🔊" else "🔇"
                mudo.contentDescription = if (oye) "Silenciar ${p.nombre}" else "Hacer sonar ${p.nombre}"
                mudo.background = GradientDrawable().apply { setColor(if (oye) Color.parseColor("#E1F5EE") else Color.WHITE); cornerRadius = dp(12).toFloat() }
                mini.alpha = if (oye) 1f else 0.4f
                pintarChip(sola, m.sola == v); pintarChip(mel, m.melodia == v)
            }
        }
        minis = vs
        verOcultas.setOnClickListener {
            val o = m.ocultas.sorted()
            AlertDialog.Builder(this).setTitle("¿Cuál quieres volver a mostrar?")
                .setItems((o.map { m.ps[it].nombre } + "Mostrar todas").toTypedArray()) { _, i -> if (i == o.size) m.ocultas.clear() else m.ocultas.remove(o[i]); m.guardar(); pintar() }
                .setNegativeButton("Cancelar", null).show()
        }
        lista.addView(verOcultas, LinearLayout.LayoutParams(ancho, justo).apply { bottomMargin = dp(8) })
        lista.addView(juntas, LinearLayout.LayoutParams(ancho, justo))
        lista.addView(texto("Toca el nombre de una pista para ver solo su tablatura.", 15f, GRIS).apply { setPadding(0, dp(8), 0, 0) })
        lista.addView(firma())
        val sc = ScrollView(this).apply { addView(lista) }
        scroll = sc
        raiz.addView(sc, LinearLayout.LayoutParams(ancho, 0, 1f))
        raiz.addView(final, LinearLayout.LayoutParams(ancho, justo).apply { topMargin = dp(8) })

        juntas.setOnClickListener {
            val q = m.quedan()
            when {
                q.isEmpty() -> toast("No queda ninguna pista")
                q.size == 1 -> { parar(); unaPista(m.r, m.ps[q[0]], m.nombre) }
                q.size > 4 -> toast("Son ${q.size} pistas: no se leerían bien. Oculta o silencia hasta que queden 4.")
                else -> { parar(); guardarJuntas(m.r, q.map { m.ps[it] }, m.nombre) }
            }
        }
        hacerFinal = { final.performClick() }
        final.setOnClickListener {
            val q = m.quedan()
            when {
                q.isEmpty() -> toast("No queda ninguna pista para tu pista final")
                q.size == 1 -> { parar(); unaPista(m.r, m.ps[q[0]], m.nombre) }
                else -> {
                    parar()
                    val mel = if (m.melodia in q) m.melodia else Mesa.melodia(m.ps, q)
                    elegirNivel(m.r, q.map { m.ps[it] }, m.nombre, null, q.indexOf(mel))
                }
            }
        }
        setContentView(raiz)
        pintar()
        sc.post { sc.scrollTo(0, y); sc.setOnScrollChangeListener { _, _, ny, _, _ -> m.y = ny } }
    }

    /** Mueve la raya en todas las pistas mientras suenan. */
    private var siguiendoMesa = false
    private fun seguirMesa(m: MesaAbierta) {
        if (siguiendoMesa) return
        siguiendoMesa = true
        main.post(object : Runnable {
            override fun run() {
                if (!enMesa || mesa !== m || !sonido.sonando) { siguiendoMesa = false; return }
                sonido.segundoActual()?.let { t -> for (x in minis) if (x.isShown) x.ahora = t }
                main.postDelayed(this, 100)
            }
        })
    }

    /** Arreglo automático: se elige qué tan completo (la melodía va siempre). [tal]: la pista, para poder dejarla como está. */
    private fun elegirNivel(r: Importar.Resultado, ps: List<Importar.Pista>, nombre: String, tal: Importar.Pista?, melodia: Int = -1) {
        val op = listOf("🎸 Completo: melodía, bajo y acompañamiento", "🎸 Medio: con menos acompañamiento", "🎸 Fácil: solo melodía y bajo") +
            (if (tal != null) listOf("Dejar como está (sin arreglar)") else emptyList())
        AlertDialog.Builder(this).setTitle(if (melodia >= 0) "Melodía: «${ps[melodia].nombre}». ¿Cómo hago tu pista?" else "¿Cómo la arreglo para tu guitarra?")
            .setItems(op.toTypedArray()) { _, i ->
                if (i == 3) guardarImportada(r, tal!!, nombre)
                else guardarArreglo(r, ps, nombre, arrayOf(Arreglo.Nivel.COMPLETO, Arreglo.Nivel.MEDIO, Arreglo.Nivel.FACIL)[i], melodia)
            }.setNegativeButton("Cancelar", null).show()
    }

    private fun guardarArreglo(r: Importar.Resultado, ps: List<Importar.Pista>, nombre: String, nivel: Arreglo.Nivel, melodia: Int = -1) {
        val unida = melodia >= 0
        toast(if (unida) "Uniendo ${ps.size} pistas en una…" else "Arreglando para guitarra…")
        Thread {
            try {
                val a = Arreglo.arreglar(if (unida) Mesa.juntar(ps, melodia) else Arreglo.juntar(ps.map { it.notas }), nivel, mismoTono = unida)
                val titulo = (r.titulo?.takeIf { it.isNotBlank() } ?: nombre.substringBeforeLast('.')) + (if (unida) " · ${ps.joinToString(" + ") { it.nombre }.takeIf { it.length <= 40 } ?: "Mi pista final"} (${nivel.nombre})" else " · Guitarra (${nivel.nombre})")
                val resumen = (if (unida) listOf("Pistas: " + ps.joinToString(" + ") { it.nombre }, "Melodía: ${ps[melodia].nombre}") else emptyList()) + a.resumen()
                val origen = "Importada de «$nombre» (${r.formato}) por Tablaturas JAT · Arreglo automático ${nivel.nombre}: " + resumen.joinToString(" · ")
                val nuevo = conVoz(r, Tablatura.texto(titulo, Tablatura.bloquesDe(a.golpes, anchoEnLetras(), a.sextaRe), origen, r.ritmo, re = a.sextaRe))
                main.post {
                    val clave = (nombre + "|arreglo" + nivel.name + (if (unida) ps.joinToString("+") { it.nombre + it.golpes.size } + melodia else if (r.pistas.size > 1) ps[0].nombre else "")).hashCode().toUInt().toString(16).padStart(8, '0')
                    val txt = escribir(clave, nuevo)
                    val respaldo = guardarEnDescargas(clave, titulo, txt)
                    ver(titulo, null, Tablatura.leer(txt), r.ritmo, re = a.sextaRe, archivo = File(carpetaImportadas(), "$clave.txt"))
                    AlertDialog.Builder(this).setTitle(if (unida) "Tu pista final está lista" else "Lista para guitarra")
                        .setMessage(resumen.joinToString("\n") { "• $it" } + (if (respaldo) "\n\nGuardada en Descargas/ReproductorJAT/Tablaturas" else ""))
                        .setPositiveButton("Ver", null).show()
                }
            } catch (e: Throwable) { main.post { toast("⚠ No pude arreglar «$nombre»") } }
        }.start()
    }

    /** Si el archivo trae la voz (aunque no se haya elegido), se anota cuándo se canta. */
    private fun conVoz(r: Importar.Resultado, txt: String) = if (r.letra.size >= 6) Letra.deSilabas(r.letra).let { (l, c) -> Letra.poner(Letra.ponerCantos(txt, c), l) } else r.pistas.firstOrNull { Regex("\\bvo[zc]|vocal|cant[oa]").containsMatchIn(it.nombre.lowercase()) && it.notas.size >= 8 }?.let { Letra.ponerCantos(txt, Letra.deNotas(it.notas)) } ?: txt

    /** Varias pistas juntas: una debajo de otra, con 🔊/🔇 para cada una. */
    private fun guardarJuntas(r: Importar.Resultado, ps: List<Importar.Pista>, nombre: String) {
        toast("Preparando…")
        Thread {
            val gs = ps.flatMapIndexed { v, p -> p.golpes.map { it.copy(voz = v) } }.sortedBy { it.t }
            val titulo = (r.titulo?.takeIf { it.isNotBlank() } ?: nombre.substringBeforeLast('.')) + " · Juntas"
            val nombres = ps.map { it.nombre }
            val nuevo = Tablatura.texto(titulo, Tablatura.bloquesJuntas(gs, anchoEnLetras()),
                "Importada de «$nombre» (${r.formato}) por Tablaturas JAT · " + nombres.joinToString(" + "), r.ritmo, nombres)
            main.post {
                val clave = "$nombre|juntas".hashCode().toUInt().toString(16).padStart(8, '0')
                val txt = escribir(clave, nuevo)
                toast(if (guardarEnDescargas(clave, titulo, txt)) "Guardada en Descargas/ReproductorJAT/Tablaturas" else "Lista (no se pudo copiar a Descargas)")
                ver(titulo, null, Tablatura.leer(txt), r.ritmo, nombres, archivo = File(carpetaImportadas(), "$clave.txt"))
            }
        }.start()
    }

    /** Guarda la importada. Si ya estaba la misma canción (igual título y cantidad de notas), conserva lo aprendido, la letra y el ritmo. */
    private fun escribir(clave: String, nuevo: String): String { val f = File(carpetaImportadas(), "$clave.txt"); val viejo = try { if (f.exists()) f.readText() else null } catch (e: Exception) { null }
        fun notas(t: String): Int { return Tablatura.leer(t).sumOf { it.golpes.size } }
        val txt = if (viejo != null && viejo.lineSequence().first() == nuevo.lineSequence().first() && notas(viejo) == notas(nuevo)) Practicar.heredar(viejo, nuevo) else nuevo; f.writeText(txt); return txt }

    private fun guardarImportada(r: Importar.Resultado, p: Importar.Pista, nombre: String) {
        val base = r.titulo?.takeIf { it.isNotBlank() } ?: nombre.substringBeforeLast('.')
        val titulo = if (r.pistas.size > 1) "$base · ${p.nombre}" else base
        val bloques = Tablatura.bloquesDe(p.golpes, anchoEnLetras())
        val origen = "Importada de «$nombre» (${r.formato}) por Tablaturas JAT" + (p.aviso?.let { " · $it" } ?: "")
        val nuevo = conVoz(r, Tablatura.texto(titulo, bloques, origen, r.ritmo))
        val clave = (nombre + "|" + p.nombre).hashCode().toUInt().toString(16).padStart(8, '0')
        val txt = escribir(clave, nuevo)
        val respaldo = guardarEnDescargas(clave, titulo, txt)
        toast((p.aviso?.let { "$it\n" } ?: "") + if (respaldo) "Guardada en Descargas/ReproductorJAT/Tablaturas" else "Lista (no se pudo copiar a Descargas)")
        ver(titulo, null, Tablatura.leer(txt), r.ritmo, archivo = File(carpetaImportadas(), "$clave.txt"))
    }

    // ---------------- Abrir archivos ----------------

    private fun elegir(req: Int, tipo: String, descargas: Boolean = false) {
        if (trabajando) return
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(tipo)
        if (descargas) i.putExtra("android.provider.extra.INITIAL_URI", android.provider.DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", "primary:Download"))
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
        } else if (requestCode == REQ_IMPORTAR) {
            importarUri(u)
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
        if (requestCode == ConOido.PERMISO) { (paso as? ConOido)?.permiso(); return }
        if (enLista) { if (enInicio) mostrarInicio() else mostrarLista() }
    }
}
