package ec.jat.tablaturas

import android.annotation.SuppressLint
import android.app.Activity
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

/** 🎤 El micrófono: le pasa a la [Oreja] lo que entra y avisa en la pantalla. [cinta]: lo que se graba en «Al ritmo», para oírse. */
class Microfono(private val avisa: (Oreja.Oido) -> Unit) {
    val oreja = Oreja(); private val main = Handler(Looper.getMainLooper()); @Volatile private var hilo: Thread? = null; @Volatile private var turno = 0
    @Volatile var cinta: java.io.ByteArrayOutputStream? = null
    val prendido get() = hilo != null
    /** [termina]: el toque que ya se está oyendo se juzga con lo de antes (al ritmo). Devuelve el número del pedido. */
    fun poner(ms: List<Int>, termina: Boolean = false): Int { turno++; desdeTurno = if (termina) desdeTurno else turno; oreja.poner(ms, turno, termina); return turno }
    @Volatile private var desdeTurno = 0; var alMorir: () -> Unit = {}
    @SuppressLint("MissingPermission") fun empezar(): Boolean {
        if (hilo != null) return true
        val sr = Oreja.SR * 2; val min = AudioRecord.getMinBufferSize(sr, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        // el modo «reconocer voz» no le sube ni baja el volumen solo: la guitarra llega como es
        val r = try { AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, sr, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, maxOf(min, Oreja.H * 8)) } catch (e: Exception) { return false }
        if (r.state != AudioRecord.STATE_INITIALIZED) { r.release(); return false }
        try { r.startRecording() } catch (e: Exception) { r.release(); return false }
        hilo = Thread { val yo = Thread.currentThread(); val a = ShortArray(Oreja.H * 2); val b = ShortArray(Oreja.H)
            try { while (hilo === yo) { var n = 0; while (n < a.size && hilo === yo) { val q = r.read(a, n, a.size - n); if (q <= 0) return@Thread; n += q }
                for (i in b.indices) b[i] = ((a[2 * i] + a[2 * i + 1]) / 2).toShort(); cinta?.let { c -> val x = ByteArray(b.size * 2); java.nio.ByteBuffer.wrap(x).order(java.nio.ByteOrder.LITTLE_ENDIAN).asShortBuffer().put(b); c.write(x) }; oreja.oir(b)?.let { o -> main.post { if (o.id >= desdeTurno && hilo === yo) avisa(o) } } } }
            catch (e: Exception) { Log.w("TABJAT", "MICROFONO", e) } finally { try { r.stop() } catch (e: Exception) {}; r.release(); if (hilo === yo) { hilo = null; main.post { alMorir() } } } }
        oreja.taparse(300); hilo!!.start(); return true
    }
    fun parar() { turno++; desdeTurno = turno; val h = hilo; hilo = null; try { h?.join(250) } catch (e: Exception) {} }
}

/** Una pantalla que puede pedir el micrófono. */
abstract class ConOido(a: Activity, sonido: Sonido) : Hoja(a, sonido) {
    protected val mic = Microfono { oido(it) }.also { m -> m.alMorir = { if (abierta) { Toast.makeText(a, "Otra app tomó el micrófono. Toca «🎤 Escúchame» para seguir.", Toast.LENGTH_LONG).show(); cambioMic() } } }
    protected var quiere: Boolean get() = prefs.getBoolean("oido", false); set(v) { prefs.edit().putBoolean("oido", v).apply() }
    private fun permitido() = a.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED
    protected abstract fun oido(o: Oreja.Oido)
    protected abstract fun cambioMic()
    /** Prende el micrófono si ya se dio permiso. */
    protected fun escucha(): Boolean = quiere && permitido() && mic.empezar()
    protected fun tocarMic() { if (mic.prendido) { quiere = false; mic.parar(); cambioMic() } else { quiere = true; if (permitido()) { if (!escucha()) Toast.makeText(a, "Otra app está usando el micrófono", Toast.LENGTH_LONG).show(); cambioMic() } else a.requestPermissions(arrayOf(android.Manifest.permission.RECORD_AUDIO), PERMISO) } }
    fun permiso() { if (!abierta) return; if (!permitido()) { quiere = false
        if (!a.shouldShowRequestPermissionRationale(android.Manifest.permission.RECORD_AUDIO)) android.app.AlertDialog.Builder(a).setTitle("🎤 Falta el permiso").setMessage("Para escucharte, toca «Abrir ajustes», después «Permisos», «Micrófono» y «Permitir».").setNegativeButton("Ahora no", null).setPositiveButton("Abrir ajustes") { _, _ -> quiere = true; try { a.startActivity(android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:" + a.packageName))) } catch (e: Exception) {} }.show()
        else Toast.makeText(a, "Sin el micrófono no te puedo escuchar.", Toast.LENGTH_LONG).show() } else escucha(); cambioMic() }
    /** Cómo volver a esperar lo que se pedía, y qué pausar, cuando la app se va al fondo (una llamada, la pantalla apagada). */
    protected var rearmar: (() -> Unit)? = null; protected var alDormir: (() -> Unit)? = null; private var dormida = false
    override fun dormir() { alDormir?.invoke(); val r = rearmar; val d = alDormir; callar(); rearmar = r; alDormir = d; dormida = true }
    fun reanudar() { if (!abierta) return; val volvio = dormida; dormida = false; val prende = !mic.prendido && escucha(); if (volvio) rearmar?.invoke(); if (volvio || prende) cambioMic() }
    override fun callar() { super.callar(); mic.parar(); rearmar = null; alDormir = null }
    /** La app hace sonar algo: mientras tanto no se escucha a sí misma. */
    protected fun suena(ms: Int = 1500, f: () -> Unit) { mic.oreja.taparse(ms); f() }
    companion object { const val PERMISO = 7 }
}

/**
 * 🪜 La escalera: antes de tocar una estrofa se practican sus posturas, los cambios, la escala de la canción y por último la estrofa,
 * que espera en cada nota. Lo que suena bien se pone verde y avanza solo; lo que no, rojo, y dice qué sonó.
 * JanOceans · JAT – Jorge Andrés Toledo · Cuenca, Ecuador · Ene 2027
 */
class Practica(a: Activity, private val titulo: String, gs: List<Tablatura.GolpeVista>, sonido: Sonido, private val av: Practicar.Avance, private val dias: MutableSet<Long>,
               private val guardar: (Practicar.Avance) -> Unit, private val guardarDias: (Set<Long>) -> Unit, private val audio: android.net.Uri?, private val guardarCinta: (Int, ByteArray) -> Unit, private val cinta: (Int) -> java.io.File?, private val afinar: () -> Unit, private val salir: () -> Unit) : ConOido(a, sonido) {
    private val todos = gs.filter { it.voz == 0 && it.cuerdas.isNotEmpty() && it.mano != 'x' }; private val ps = Practicar.partes(todos); private val escalas = Practicar.escalas(todos, ps)
    private var k = ps.indices.firstOrNull { it !in av.partes } ?: 0; private val parte get() = ps[k]
    private var vista = ""; private val PLOMO = Color.parseColor("#EEEFF1"); private val ROJO = Color.parseColor("#C62828"); private val ORO = Color.parseColor("#B7791F")
    private val hoy get() = java.time.LocalDate.now().toEpochDay()
    private lateinit var brazo: Diapason; private lateinit var estado: TextView; private lateinit var bMic: TextView; private lateinit var marcador: TextView
    /** Qué hacer cuando suena lo pedido, y las notas que se esperan ahora. */
    private var alBien: (() -> Unit)? = null; private var alMal: ((Int) -> Unit)? = null; private var pide = listOf<Int>(); private var aviso = ""
    private var malas = 0; private var aprimera = 0; private var vistas = 0; private var ganados = 0

    /** Lo ganado que todavía no se guarda. */
    private var pendiente = false; private var alMic: (() -> Unit)? = null; private var alRitmo: ((Oreja.Oido) -> Unit)? = null
    override fun callar() { if (pendiente) hecho(); super.callar(); llama = Practicar::notaDe; alMic = null; alRitmo = null; mic.cinta = null; callaCinta(); alBien = null; alMal = null }
    override fun atras() { if (vista == "plan") { cerrar(); salir() } else if (vista == "vaiven") postura(true) else if (vista == "mezcla" && escalas.isNotEmpty()) escala(escalas[0], false) else plan() }
    override fun dormir() { val q = alRitmo; val m = alMic; super.dormir(); alRitmo = q; alMic = m }
    /** Cómo se llama una nota: en la escala, con el nombre que esa escala le da. */
    private var llama: (Int) -> String = Practicar::notaDe
    private fun midis(c: Map<Int, Int>) = c.map { (cu, t) -> Tablatura.alAire(cu) + t }
    private fun grande(t: String, c: Int = TEXTO) = cuerpo.addView(texto(t, 19f, c), abajo(10))

    fun abrir() {
        a.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        Log.i("TABJAT", "PRACTICA ${ps.size} estrofas, posturas ${ps.map { it.posturas.size }}, escalas ${escalas.map { it.nombre + " " + it.parte }}"); plan()
    }

    // ---------------- Lo que oye ----------------
    override fun oido(o: Oreja.Oido) { val q = alRitmo; if (q != null) q(o) else if (o.bien) alBien?.invoke() else alMal?.invoke(o.oyo) }
    private fun pinta(t: String, c: Int, f: Int) { estado.text = t; estado.setTextColor(c); estado.background = Relieve.tarjeta(a, f, Relieve.tono(f, -.18f), 2) }
    private fun gris(t: String) = pinta(t, TEXTO, Color.parseColor("#FFF4CC")); private fun verde(t: String) = pinta(t, Color.parseColor("#0B5D33"), Color.parseColor("#C9F2D9")); private fun rojo(t: String) = pinta(t, Color.parseColor("#8E0F18"), Color.parseColor("#FFD9D6"))
    private fun puntos(n: Int) { av.puntos += n; pendiente = true; ganados += n; if (::marcador.isInitialized) marcador.text = "⭐ ${av.puntos}" }
    /** Espera que suene [ms]. [dice]: qué tocar. */
    private fun espera(ms: List<Int>, dice: String, bien: (Boolean) -> Unit) {
        pide = ms; aviso = dice; malas = 0; gris((if (mic.prendido) "👂 " else "👉 ") + dice); mic.poner(ms)
        alBien = { alBien = null; alMal = null; mic.poner(emptyList()); val si = malas == 0; vistas++; if (si) aprimera++; puntos(if (si) 10 else 5); verde(if (si) "✔ ¡Bien!  +10" else "✔ Ahora sí  +5"); bien(si) }
        alMal = { m -> malas++; val cerca = ms.minByOrNull { Math.abs(it - m) }!!; val dif = m - cerca
            rojo("✖ Sonó ${llama(m)}" + (if (ms.size == 1) " y debe ser ${llama(ms[0])}." else ". Falta alguna cuerda.") + "\n" + (if (ms.size == 1 && ms[0] in (0..5).map { Tablatura.alAire(it) } && Math.abs(dif) in 1..2) "Si tocaste esa cuerda al aire, está desafinada: usa el afinador." else if (malas % 4 == 0) "Si no tocaste nada, hay mucho ruido o voces cerca." else dice)); alMalo?.invoke() }
    }
    private var alMalo: (() -> Unit)? = null
    override fun cambioMic() { if (::bMic.isInitialized) { bMic.text = if (mic.prendido) "👂 Te escucho" else "🎤 Escúchame"; bMic.background = Relieve.boton(a, if (mic.prendido) VERDE else AZUL) }
        alMic?.invoke(); if (vista == "ritmo" || vista == "vaiven") return; if (alBien != null && ::estado.isInitialized) { gris((if (mic.prendido) "👂 " else "👉 ") + aviso); mic.poner(pide) } }

    /** La parte de arriba y el botón del micrófono, iguales en toda la escalera. */
    private fun hoja(cab: String, sub: String, hecho: Int, total: Int) { callar(); pantalla(cab, sub, hecho, total); marcador = texto("⭐ ${av.puntos}", 20f, ORO, true).apply { gravity = Gravity.END }
        estado = texto("", 19f, TEXTO, true).apply { setPadding(dp(12), dp(9), dp(12), dp(9)); minLines = 2; gravity = Gravity.CENTER_VERTICAL }
        bMic = boton("", AZUL) { tocarMic() }.apply { contentDescription = "Prender o apagar el micrófono" } }
    private fun hecho() { pendiente = false; if (dias.add(hoy)) guardarDias(dias); guardar(av) }

    // ---------------- La escalera ----------------
    private fun listas() = parte.posturas.count { it.clave in av.posturas }
    private fun plan() {
        callar(); vista = "plan"; val r = Practicar.racha(dias, hoy); pantalla("🪜 Practicar", titulo, -1, 1)
        if (ps.isEmpty()) { grande("Esta canción no tiene notas para practicar."); return }
        cuerpo.addView(LinearLayout(a).apply { addView(texto("⭐ ${av.puntos} puntos", 19f, ORO, true), LinearLayout.LayoutParams(0, -2, 1f)); addView(texto(if (r > 1) "🔥 $r días seguidos" else if (r == 1) "🔥 1 día" else "🔥 Empieza hoy", 19f, Color.parseColor("#C2410C"), true)) }, abajo(8))
        cuerpo.addView(LinearLayout(a).apply { gravity = Gravity.CENTER_VERTICAL
            addView(boton("◀", PLOMO, TEXTO) { if (k > 0) { k--; plan() } }.apply { contentDescription = "Estrofa anterior"; alpha = if (k > 0) 1f else .35f }, LinearLayout.LayoutParams(dp(54), -2))
            addView(LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; addView(texto("Estrofa ${k + 1} de ${ps.size}", 21f, negrita = true).apply { gravity = Gravity.CENTER }); addView(texto("${Tablatura.tiempo(parte.de)} a ${Tablatura.tiempo(parte.a)}  ${Practicar.dibujoEstrellas(av.partes[k] ?: 0)}", 19f, ORO, true).apply { gravity = Gravity.CENTER }) }, LinearLayout.LayoutParams(0, -2, 1f))
            addView(boton("▶", PLOMO, TEXTO) { if (k + 1 < ps.size) { k++; plan() } }.apply { contentDescription = "Estrofa siguiente"; alpha = if (k + 1 < ps.size) 1f else .35f }, LinearLayout.LayoutParams(dp(54), -2)) }, abajo(8))
        var n = 0; val pasos = ArrayList<Pair<Boolean, () -> Unit>>()
        fun peldano(t: String, para: String, listo: Boolean, h: () -> Unit) { n++; pasos.add(listo to h)
            cuerpo.addView(LinearLayout(a).apply { gravity = Gravity.CENTER_VERTICAL; background = Relieve.tarjeta(a, if (listo) CLARO else Color.WHITE, if (listo) VERDE else Color.parseColor("#CFDAD5"), 2); elevation = dp(3).toFloat(); setPadding(dp(10), dp(9), dp(10), dp(9)); contentDescription = "Peldaño $n"; setOnClickListener { h() }
                addView(texto(if (listo) "✔" else "$n", 26f, if (listo) VERDE else AZUL, true).apply { gravity = Gravity.CENTER }, LinearLayout.LayoutParams(dp(36), -2))
                addView(LinearLayout(a).apply { orientation = LinearLayout.VERTICAL; addView(texto(t, 19f, negrita = true)); addView(texto(para, 15f, GRIS)) }, LinearLayout.LayoutParams(0, -2, 1f)) }, abajo(9)) }
        if (parte.posturas.isNotEmpty()) peldano("✋ Posturas de la mano", "Dónde va cada dedo, una por una. Ya sabes ${listas()} de ${parte.posturas.size}.", listas() == parte.posturas.size) { posturas(parte.posturas.indices.filter { parte.posturas[it].clave !in av.posturas }.ifEmpty { parte.posturas.indices.toList() }, false) }
        if (parte.orden.size > 1) peldano("🔄 Los cambios", "Pasar de una postura a otra, en el orden de la canción.", k in av.cambios) { posturas(parte.orden.take(14), true) }
        for ((i, e) in escalas.withIndex()) peldano("🎼 Escala de ${e.nombre}", (if (i == 0) "Aprende esta escala y la tocarás mejor: " else "Un trozo cambia a esta: ") + "${e.parte} de cada 100 notas salen de ella." + (av.escalas[e.clave]?.let { if (it > 0) " Tu mejor: $it de 100." else "" } ?: ""), e.clave in av.escalas) { escala(e, false) }
        peldano("🎸 Tocar la estrofa", "Te espera en cada nota. Después, al ritmo.", k in av.partes) { estrofa() }
        pie.addView(fila(boton("🎯 Afinar", CLARO, OSCURO) { cerrar(); afinar() }, boton(if (pasos.all { it.first }) "Repasar ▶" else "Seguir ▶", VERDE) { (pasos.firstOrNull { !it.first } ?: pasos.last()).second() }), abajo(8))
    }

    // ---------------- 1 y 2: posturas y cambios ----------------
    private var cola = ArrayList<Int>(); private var van = 0; private val costo = HashMap<Int, Int>()
    private fun posturas(l: List<Int>, cambios: Boolean) { cola = ArrayList(l); van = 0; aprimera = 0; vistas = 0; ganados = 0; costo.clear(); postura(cambios) }
    private fun postura(cambios: Boolean) {
        if (van >= cola.size) { if (cambios) av.cambios.add(k); hecho(); fin(if (cambios) "¡Ya cambias de postura!" else "¡Te sabes las posturas!", "Cuando salgan en la canción, tu mano ya sabe a dónde ir."); return }
        val p = parte.posturas[cola[van]]; val cs = p.cuerdas.keys.sorted(); vista = "postura"
        hoja(if (cambios) "🔄 Cambio ${van + 1} de ${cola.size}" else "✋ Postura ${van + 1} de ${cola.size}", p.acorde?.let { "Se llama ${it.simbolo} (${it.nombre}), pero no hace falta saberlo" } ?: titulo, van, cola.size); cuerpo.addView(marcador); cuerpo.addView(estado, abajo(2))
        brazo = Diapason(a) { c, t -> if (p.cuerdas[c] == t || t == 0 && p.cuerdas[c] != null) suena { sonido.tocar(listOf(Tablatura.alAire(c) + p.cuerdas[c]!!)) } }.apply { val t = p.cuerdas.values.filter { it > 0 }; equis = true; poner(p.cuerdas, p.dedos, if (t.max() <= 5) 1 else t.min()) }; cuerpo.addView(brazo, abajo(8))
        if (van == 0) cuerpo.addView(texto("Pon los dedos y toca cuerda por cuerda, sin apuro: yo espero. El número del círculo es el dedo (1 índice, 2 medio, 3 anular, 4 meñique); 0 es al aire y ✕ no se toca.", 16f, GRIS), abajo(8))
        if (cambios && van > 0) { val antes = parte.posturas[cola[van - 1]]; val m = Practicar.traslado(antes, p); brazo.vieneDe(antes.cuerdas, antes.dedos, m.ancla); cuerpo.addView(texto(m.consejo, 18f, OSCURO, true), abajo(8)); cuerpo.addView(boton("🔁 Ida y vuelta, 1 minuto", CLARO, OSCURO) { vaiven(antes, p) }.apply { contentDescription = "Ida y vuelta" }, abajo(8)) }
        fun sigue(si: Boolean) { val q = cola[van]; if (!cambios) { if (si) av.posturas.add(p.clave) }; if (si) { (av.cuestan[p.clave] ?: 0).let { if (it > 1) av.cuestan[p.clave] = it - 1 else av.cuestan.remove(p.clave) } } else av.cuestan[p.clave] = minOf(9, (av.cuestan[p.clave] ?: 0) + 2); hecho()
            // lo que costó vuelve a salir un poco más adelante (dos veces como mucho)
            if (!si && (costo[q] ?: 0) < 2) { costo[q] = (costo[q] ?: 0) + 1; cola.add(minOf(cola.size, van + 3), q) } else if (!si) { av.posturas.add(p.clave); hecho() }; van++; postura(cambios) }
        var fallas = 0; var en = 0; val ok = HashSet<Int>()
        fun cuerda(i: Int) { en = i; if (i >= cs.size) { verde("✔ ¡Postura lista!"); sonidoDe(p.cuerdas); main.postDelayed({ sigue(fallas < 2) }, 1100); return }
            val c = cs[i]; val t = p.cuerdas[c]!!; brazo.pista = c to t; brazo.invalidate(); alMalo = { fallas++; brazo.mal = true; brazo.invalidate() }
            espera(listOf(Tablatura.alAire(c) + t), "Toca la cuerda ${6 - c}" + if (t == 0) " al aire" else " (traste $t, dedo ${p.dedos[c]})") { ok.add(c); brazo.mal = false; brazo.listas = ok.toSet(); brazo.pista = null; brazo.invalidate(); en = i + 1; main.postDelayed({ cuerda(i + 1) }, 260) } }
        pie.addView(fila(boton("🔊 Oír", CLARO, OSCURO) { suena(1800) { sonidoDe(p.cuerdas) } }.apply { contentDescription = "Oír la postura" }, boton("🖐 Mano", CLARO, OSCURO) { verMano(p) }.apply { contentDescription = "Ver la mano" }, bMic).also { f -> for (q in 0 until f.childCount) (f.getChildAt(q) as TextView).textSize = 16f }, abajo(6))
        pie.addView(fila(boton("◀ Escalera", PLOMO, TEXTO) { plan() }, boton("✔ Ya me salió", VERDE) { sigue(true) }), abajo(8)); escucha(); cambioMic(); cuerda(0); rearmar = { cuerda(en) }
    }
    /** 🔁 De una postura a la otra y de vuelta, durante un minuto. Con micrófono cambia cuando suena bien; sin él, marca el paso. */
    private fun vaiven(x: Practicar.Postura, y: Practicar.Postura) {
        vista = "vaiven"; val m = Practicar.traslado(x, y); var va = false; var n = 0; var queda = 60; var aqui = x; lateinit var b: TextView; hoja("🔁 Ida y vuelta", "Despacito: primero limpio, después rápido", 0, 60); cuerpo.addView(marcador); cuerpo.addView(estado, abajo(2)); brazo = Diapason(a).apply { equis = true }; cuerpo.addView(brazo, abajo(8)); cuerpo.addView(texto(m.consejo, 18f, OSCURO, true), abajo(8))
        fun pinta(p: Practicar.Postura) { aqui = p; val o = if (p === x) y else x; val t = (p.cuerdas.values + o.cuerdas.values).filter { it > 0 }; val u = p.cuerdas.values.filter { it > 0 }; brazo.poner(p.cuerdas, p.dedos, if (t.max() <= 5) 1 else if (t.max() - t.min() <= 4) t.min() else if (u.max() <= 5) 1 else u.min()); brazo.vieneDe(o.cuerdas, o.dedos, m.ancla) }
        fun dice() = "${queda} s  ·  $n ${if (n == 1) "cambio" else "cambios"}\nRasga las cuerdas marcadas"
        fun cambia() { if (!va) return; n++; pinta(if (aqui === x) y else x); gris(dice()) }
        fun pide() { if (!va || !mic.prendido) return; mic.poner(midis(aqui.cuerdas)); alBien = { alBien = null; mic.poner(emptyList()); puntos(2); verde("✔ ¡Limpio!  ${n + 1}"); main.postDelayed({ cambia(); pide() }, 250) }; alMal = { rojo("✖ Algo sonó apagado o fuera de sitio.\nRevisa los dedos y rasga otra vez") } }
        fun acaba() { va = false; alBien = null; alMal = null; mic.poner(emptyList()); main.removeCallbacksAndMessages(null); b.text = "▶ Otra vez"; if (n > 0) hecho(); verde("🎉 $n ${if (n == 1) "cambio" else "cambios"} en un minuto" + if (mic.prendido) "" else " de práctica"); Log.i("TABJAT", "VAIVEN $n") }
        fun reloj() { if (!va) return; queda--; if (queda <= 0) { acaba(); return }; if (!mic.prendido && queda % 4 == 0) { cambia(); sonidoDe(aqui.cuerdas) } else if (alBien != null || !mic.prendido) { if (estado.text.startsWith("✖").not()) gris(dice()) }; main.postDelayed({ reloj() }, 1000) }
        b = boton("▶ Empezar", VERDE) { if (va) { va = false; alBien = null; alMal = null; mic.poner(emptyList()); main.removeCallbacksAndMessages(null); b.text = "▶ Seguir"; gris("⏸ En pausa. Quedan $queda s") } else { if (queda <= 0 || b.text == "▶ Otra vez") { queda = 60; n = 0 }; va = true; b.text = "⏸ Pausa"; gris(dice()); pide(); reloj() } }.apply { contentDescription = "Empezar o pausar" }
        pie.addView(fila(boton("◀ Volver", PLOMO, TEXTO) { postura(true) }, bMic), abajo(6)); pie.addView(b, abajo(8)); pinta(x); escucha(); cambioMic(); alMic = { pide() }; alDormir = { if (va) b.performClick() }; gris("Las flechas dicen a dónde va cada dedo. Toca ▶.")
    }
    /** 🖐 La mano baja dedo por dedo sobre el dibujo y dice dónde va cada uno. */
    private fun verMano(p: Practicar.Postura) { val orden = p.dedos.values.distinct().sorted(); val b = brazo; val t0 = SystemClock.uptimeMillis(); val antes = aviso; var dicho = -1; b.ordenMano = orden
        main.post(object : Runnable { override fun run() { if (brazo !== b || vista != "postura") return; val t = (SystemClock.uptimeMillis() - t0) / 1000f; val fin = orden.size * 1.3f + 2.6f
            if (t > fin) { b.mano = -1f; b.invalidate(); if (alBien != null) gris((if (mic.prendido) "👂 " else "👉 ") + antes); return }
            b.mano = t / 1.3f; b.invalidate(); val k = (t / 1.3f).toInt(); if (k != dicho && alBien != null) { dicho = k; if (k < orden.size) { val d = orden[k]; val cs = p.dedos.filterValues { it == d }.keys.sortedDescending(); gris("🖐 Dedo $d (${Leccion.DEDOS[d]}): " + (if (cs.size > 1) "acostado, cuerdas " + cs.joinToString(", ") { "${6 - it}" } else "cuerda ${6 - cs[0]}") + ", traste ${p.cuerdas[cs[0]]}") } else gris("🖐 Así queda la mano. Dedos curvos, apretando junto al metal.") }
            main.postDelayed(this, 30) } }) }
    private fun sonidoDe(c: Map<Int, Int>) = sonido.tocarGolpe(Tablatura.GolpeVista(0.0, 0, c, mano = 'a'))

    private fun fin(t: String, d: String) {
        callar(); vista = "fin"; pantalla("🎉 $t", titulo, -1, 1); val p = if (vistas > 0) 100 * aprimera / vistas else -1
        if (p >= 0) { cuerpo.addView(texto("$aprimera de $vistas a la primera", 24f, VERDE, true).apply { gravity = Gravity.CENTER }, abajo(20)); cuerpo.addView(texto("+$ganados puntos  ·  ⭐ ${av.puntos}", 21f, ORO, true).apply { gravity = Gravity.CENTER }, abajo(6)) }
        Practicar.racha(dias, hoy).let { if (it > 1) cuerpo.addView(texto("🔥 $it días seguidos", 21f, Color.parseColor("#C2410C"), true).apply { gravity = Gravity.CENTER }, abajo(6)) }
        grande(d); pie.addView(boton("Siguiente peldaño ▶", VERDE) { plan() }, abajo(8))
    }

    // ---------------- 3: la escala ----------------
    private fun escala(e: Practicar.Escala, completa: Boolean) {
        val l = Practicar.dibujo(e, todos); val rec = Practicar.recorrido(l, e, completa); vista = "escala"; aprimera = 0; vistas = 0; ganados = 0
        hoja("🎼 ${e.nombre}", if (completa) "Completa: sube y baja" else "Corta: ocho notas", 0, rec.size); cuerpo.addView(marcador); cuerpo.addView(estado, abajo(2)); val t = l.map { it.traste }.filter { it > 0 }
        brazo = Diapason(a) { c, tr -> l.firstOrNull { it.cuerda == c && it.traste == tr }?.let { s -> suena { sonido.tocar(listOf(s.midi)) } } }.apply { puntos = l; raiz = e.raiz; poner(emptyMap(), emptyMap(), if (t.max() <= 5) 1 else t.min()) }; cuerpo.addView(brazo, abajo(8))
        cuerpo.addView(texto("Sus notas: ${e.dichas().joinToString(", ")}. Los círculos oscuros son ${e.dichas()[0]}, la nota que le da nombre.", 16f, GRIS), abajo(8))
        cuerpo.addView(fila(boton(if (completa) "Ver la corta" else "Ver la completa", PLOMO, TEXTO) { escala(e, !completa) }.apply { textSize = 16f }, boton("🔀 Con rasgueo", CLARO, OSCURO) { intercalado(e) }.apply { textSize = 16f; contentDescription = "Intercalar con rasgueo" }), abajo(8))
        var i = 0; var oye = false; lateinit var bOir: TextView
        fun marca(s: Practicar.Sitio) { brazo.pista = s.cuerda to s.traste; brazo.mal = false; brazo.invalidate() }
        fun dice(s: Practicar.Sitio) = "Nota ${i + 1} de ${rec.size}: cuerda ${6 - s.cuerda}, " + if (s.traste == 0) "al aire" else "traste ${s.traste}, dedo ${s.dedo}"
        fun toca() { if (i >= rec.size) { val p = 100 * aprimera / rec.size; val antes = av.escalas[e.clave] ?: 0; av.escalas[e.clave] = maxOf(antes, p); hecho(); fin(if (p >= 90) "¡Escala dominada!" else "¡Terminaste la escala!", (if (antes in 1 until p) "Mejoraste: antes $antes de 100, ahora $p. " else "") + if (!completa) "Cuando te salga fácil, prueba la completa: sube y baja." else "Ahora búscala en la canción: la melodía camina por estas notas."); return }
            val s = rec[i]; marca(s); alMalo = { brazo.mal = true; brazo.invalidate() }; espera(listOf(s.midi), dice(s)) { brazo.hechas = rec.take(i + 1).map { it.cuerda to it.traste }.toSet(); brazo.invalidate(); i++; main.postDelayed({ toca() }, 130) } }
        fun para() { oye = false; mic.oreja.taparse(450); main.removeCallbacksAndMessages(null); bOir.text = "▶ Óyela"; toca() }
        fun camina(q: Int) { if (!oye) return; if (q >= rec.size) { i = 0; para(); return }; val s = rec[q]; i = q; marca(s); gris("🔊 " + dice(s)); sonido.tocar(listOf(s.midi)); main.postDelayed({ camina(q + 1) }, (45000L / av.vel).coerceAtLeast(300)) }
        bOir = boton("▶ Óyela", CLARO, OSCURO) { if (oye) para() else { oye = true; alBien = null; alMal = null; mic.poner(emptyList()); main.removeCallbacksAndMessages(null); bOir.text = "⏸ Pausa"; camina(if (i >= rec.size) 0 else i) } }.apply { contentDescription = "Oír la escala" }
        cuerpo.addView(velocidad(), abajo(8))
        pie.addView(fila(bOir, bMic), abajo(6)); pie.addView(fila(boton("◀ Escalera", PLOMO, TEXTO) { plan() }, boton("✔ Ya me sale", VERDE) { av.escalas[e.clave] = av.escalas[e.clave] ?: 0; hecho(); plan() }), abajo(8)); llama = e::nota; escucha(); cambioMic(); toca(); rearmar = { para() }
    }
    /** 🔀 Cuatro notas de la escala y un rasgueo: las dos manos trabajan, como en una canción. */
    private fun intercalado(e: Practicar.Escala) {
        val l = Practicar.dibujo(e, todos); val rec = Practicar.intercalado(l, e); vista = "mezcla"; aprimera = 0; vistas = 0; ganados = 0; val tr = l.map { it.traste }.filter { it > 0 }; val ini = if (tr.max() <= 5) 1 else tr.min()
        hoja("🔀 Escala y rasgueo", e.nombre, 0, rec.size); cuerpo.addView(marcador); cuerpo.addView(estado, abajo(2)); brazo = Diapason(a); cuerpo.addView(brazo, abajo(8))
        cuerpo.addView(texto("Punteas cuatro notas y rasgas un acorde. Los acordes salen de la misma escala, por eso suenan bien juntos.", 16f, GRIS), abajo(8)); cuerpo.addView(velocidad(), abajo(8)); var i = 0; var oye = false; lateinit var b: TextView
        fun forma(ac: Int) = Acompanar.forma(ac).let { f -> if (Tablatura.sextaRe) Acompanar.Forma(f.cuerdas - 0, f.dedos - 0, f.dificil) else f }
        fun muestra(q: Int): Pair<List<Int>, String> { val x = rec[q]; brazo.mal = false; val s = x.sitio
            return if (s != null) { brazo.puntos = l; brazo.raiz = e.raiz; brazo.equis = false; brazo.poner(emptyMap(), emptyMap(), ini); brazo.pista = s.cuerda to s.traste; listOf(s.midi) to "${q + 1} de ${rec.size}: cuerda ${6 - s.cuerda}, " + if (s.traste == 0) "al aire" else "traste ${s.traste}, dedo ${s.dedo}" }
            else { val f = forma(x.acorde); val t = f.cuerdas.values.filter { it > 0 }; brazo.puntos = emptyList(); brazo.pista = null; brazo.equis = true; brazo.poner(f.cuerdas, f.dedos, if (t.max() <= 5) 1 else t.min()); midis(f.cuerdas) to "${q + 1} de ${rec.size}: ↓ rasga este acorde hacia abajo (${Acompanar.letra(x.acorde)}, ${Acompanar.nombre(x.acorde)})" } }
        fun sonar(q: Int) { val x = rec[q]; if (x.sitio != null) sonido.tocar(listOf(x.sitio.midi)) else sonidoDe(forma(x.acorde).cuerdas) }
        fun toca() { if (i >= rec.size) { hecho(); fin("¡Las dos manos juntas!", "Repítelo un poco más rápido cada vez, sin perder la limpieza."); return }; val (ms, t) = muestra(i); alMalo = { brazo.mal = true; brazo.invalidate() }; espera(ms, t) { i++; main.postDelayed({ toca() }, 180) } }
        fun para() { oye = false; mic.oreja.taparse(450); main.removeCallbacksAndMessages(null); b.text = "▶ Óyelo"; toca() }
        fun camina(q: Int) { if (!oye) return; if (q >= rec.size) { i = 0; para(); return }; i = q; gris("🔊 " + muestra(q).second); sonar(q); main.postDelayed({ camina(q + 1) }, (45000L / av.vel).coerceAtLeast(300) * if (rec[q].sitio == null) 2 else 1) }
        b = boton("▶ Óyelo", CLARO, OSCURO) { if (oye) para() else { oye = true; alBien = null; alMal = null; mic.poner(emptyList()); main.removeCallbacksAndMessages(null); b.text = "⏸ Pausa"; camina(if (i >= rec.size) 0 else i) } }.apply { contentDescription = "Oír el ejercicio" }
        pie.addView(fila(b, bMic), abajo(6)); pie.addView(fila(boton("◀ Escala", PLOMO, TEXTO) { escala(e, false) }, boton("✔ Ya me salió", VERDE) { main.removeCallbacksAndMessages(null); if (oye) para() else { i++; toca() } }), abajo(8)); llama = e::nota; escucha(); cambioMic(); toca(); rearmar = { para() }
    }
    /** − y + para ir más lento o más rápido; se recuerda en cada canción. */
    private fun velocidad(alCambiar: () -> Unit = {}): View { val t = texto("", 18f, TEXTO, true).apply { gravity = Gravity.CENTER }; fun p() { t.text = "Velocidad ${av.vel} %" }; p()
        fun b(s: String, d: Int, n: String) = boton(s, PLOMO, TEXTO) { av.vel = (av.vel + d).coerceIn(30, 100); p(); guardar(av); alCambiar() }.apply { contentDescription = n }
        return LinearLayout(a).apply { gravity = Gravity.CENTER_VERTICAL; addView(b("−", -10, "Más lento"), LinearLayout.LayoutParams(dp(64), -2)); addView(t, LinearLayout.LayoutParams(0, -2, 1f)); addView(b("+", 10, "Más rápido"), LinearLayout.LayoutParams(dp(64), -2)) } }

    // ---------------- 4: la estrofa ----------------
    private var tab: TabView? = null; private var bloques = listOf<Tablatura.Bloque>(); private var golpes = listOf<Tablatura.GolpeVista>(); private var dedos = listOf<Map<Int, Int>>(); private lateinit var cajaTab: LinearLayout
    private fun ponerGolpes(g: List<Tablatura.GolpeVista>) { golpes = g; dedos = Practicar.dedos(g, parte.posturas); val ancho = ((a.resources.displayMetrics.widthPixels - dp(44)) / (Paint().apply { typeface = Typeface.MONOSPACE; textSize = 25f * a.resources.displayMetrics.scaledDensity }.measureText("-"))).toInt(); bloques = Tablatura.bloquesDe(g, ancho, Tablatura.sextaRe); tab = null }
    /** Muestra el renglón donde está el golpe [i] y su dibujo en el brazo. */
    private fun mostrar(i: Int, t: Double? = null) { val g = golpes[i]; val b = bloques.last { it.golpes.first().t <= g.t + .0001 }
        val v = tab?.takeIf { it.bloque === b } ?: TabView(a, b, 25f, true, emptyMap(), { x, _ -> suena { sonido.tocar(midis(x.cuerdas)) } }, {}).also { cajaTab.removeAllViews(); cajaTab.addView(it); tab = it }
        if (t == null) { v.tiempo = null; v.elegido = b.golpes.indexOfFirst { it.t == g.t }; v.salta = true } else { v.salta = false; v.elegido = -1; v.tiempo = t }
        val w = golpes.subList(maxOf(0, i - 3), minOf(golpes.size, i + 4)).flatMap { it.cuerdas.values }.filter { it > 0 }; val p = g.cuerdas.values.filter { it > 0 }
        val ini = if ((w + p).all { it <= 5 }) 1 else if (p.isEmpty()) w.min() else maxOf(1, minOf(p.min(), maxOf(w.min(), p.max() - 4))); if (brazo.cuerdas != g.cuerdas || brazo.ini != ini) brazo.poner(g.cuerdas, dedos[i], ini) }
    private fun base(cab: String, sub: String) { hoja(cab, sub, 0, golpes.size.coerceAtLeast(1)); cuerpo.addView(marcador); cuerpo.addView(estado, abajo(2)); cajaTab = LinearLayout(a).apply { orientation = LinearLayout.VERTICAL }; cuerpo.addView(cajaTab, abajo(8)); brazo = Diapason(a); cuerpo.addView(brazo, abajo(8)) }

    private val fallas = HashSet<Int>()
    /** Nota por nota: no avanza hasta que suene. */
    private fun estrofa() {
        ponerGolpes(parte.golpes); vista = "estrofa"; aprimera = 0; vistas = 0; ganados = 0; fallas.clear(); var i = 0; base("🎸 Estrofa ${k + 1}", "Te espero en cada nota")
        fun sigue() { if (i >= golpes.size) { val p = 100 * aprimera / golpes.size; val mano = vistas == 0; val e = Practicar.estrellas(p); av.partes[k] = maxOf(av.partes[k] ?: 0, e); hecho(); Log.i("TABJAT", "ESTROFA ${k + 1} $p de 100, $e estrellas"); finEstrofa(p, e, mano); return }
            mostrar(i); alMalo = { fallas.add(i); tab?.malo = true }; espera(midis(golpes[i].cuerdas), "${i + 1} de ${golpes.size}: " + corto(i)) { tab?.malo = false; i++; main.postDelayed({ sigue() }, 90) } }
        pie.addView(fila(boton("🔊 Oír", CLARO, OSCURO) { suena { sonido.tocar(midis(golpes[minOf(i, golpes.size - 1)].cuerdas)) } }.apply { contentDescription = "Oír la nota" }, bMic, boton("🏃 Al ritmo", CLARO, OSCURO) { ritmo() }).also { f -> for (q in 0 until f.childCount) (f.getChildAt(q) as TextView).textSize = 16f }, abajo(6))
        pie.addView(fila(boton("◀ Escalera", PLOMO, TEXTO) { plan() }, boton("✔ Ya me salió", VERDE) { main.removeCallbacksAndMessages(null); tab?.malo = false; i++; sigue() }), abajo(8)); escucha(); cambioMic(); sigue(); rearmar = { sigue() }
    }
    private fun corto(i: Int) = golpes[i].cuerdas.toList().sortedByDescending { it.first }.joinToString(" · ") { (c, t) -> "cuerda ${6 - c} " + if (t == 0) "al aire" else "traste $t, dedo ${dedos[i][c]}" }

    private fun finEstrofa(p: Int, e: Int, mano: Boolean) {
        callar(); vista = "fin"; pantalla("🎉 Estrofa ${k + 1}", titulo, -1, 1); cuerpo.addView(texto(Practicar.dibujoEstrellas(e), 60f, Color.parseColor("#E0A100"), true).apply { gravity = Gravity.CENTER; contentDescription = "$e estrellas" }, abajo(12))
        cuerpo.addView(texto(if (mano) "Llegaste al final" else "$p de cada 100 notas a la primera", 21f, VERDE, true).apply { gravity = Gravity.CENTER }, abajo(4)); if (ganados > 0) cuerpo.addView(texto("+$ganados puntos  ·  ⭐ ${av.puntos}", 21f, ORO, true).apply { gravity = Gravity.CENTER }, abajo(6))
        Practicar.racha(dias, hoy).let { cuerpo.addView(texto(if (it > 1) "🔥 $it días seguidos" else "🔥 Hoy ya tocaste", 20f, Color.parseColor("#C2410C"), true).apply { gravity = Gravity.CENTER }, abajo(6)) }
        val d = Practicar.dificiles(fallas, golpes.size)
        if (mano) grande("Con el micrófono prendido te cuento los aciertos y ganas más estrellas.") else if (e < 3) grande("Con 90 de cada 100 ganas las tres estrellas.")
        if (d.isNotEmpty()) pie.addView(boton("🔁 Repetir lo difícil (${d.size} ${if (d.size == 1) "pedacito" else "pedacitos"})", Color.parseColor("#C2410C")) { dificil(parte.golpes, d, 0) }.apply { contentDescription = "Repetir lo difícil" }, abajo(8))
        pie.addView(boton("🏃 Tocarla al ritmo", AZUL) { ritmo() }, abajo(8)); pie.addView(boton(if (k + 1 < ps.size) "Estrofa siguiente ▶" else "Volver a la escalera", VERDE) { if (k + 1 < ps.size) k++; plan() }, abajo(8))
    }

    /** 🔁 Solo el pedacito que falló: lo oyes lento y lo tocas hasta que salga limpio dos veces seguidas. */
    private fun dificil(g: List<Tablatura.GolpeVista>, l: List<IntRange>, n: Int) {
        if (n >= l.size) { hecho(); fin("¡Lo difícil ya sale!", "Toca la estrofa otra vez: ahora van a salir más estrellas."); return }
        ponerGolpes(g.subList(l[n].first, l[n].last + 1)); vista = "dificil"; if (n == 0) { aprimera = 0; vistas = 0; ganados = 0 }; var limpias = 0; var i = 0; var mal = false; base("🔁 Pedacito ${n + 1} de ${l.size}", "Dos veces seguidas sin fallar")
        fun sigue() { if (i >= golpes.size) { limpias = if (mal) 0 else limpias + 1; i = 0; mal = false; if (limpias >= 2) { verde("✔ ¡Ya te sale!"); puntos(20); main.postDelayed({ dificil(g, l, n + 1) }, 900); return }; if (limpias == 1) Toast.makeText(a, "¡Bien! Una vez más", Toast.LENGTH_SHORT).show() }
            mostrar(i); alMalo = { mal = true; tab?.malo = true }; espera(midis(golpes[i].cuerdas), "Vez ${limpias + 1} de 2 · " + corto(i)) { tab?.malo = false; i++; main.postDelayed({ sigue() }, 90) } }
        fun oirlo() { alBien = null; alMal = null; mic.poner(emptyList()); main.removeCallbacksAndMessages(null); gris("🔊 Óyelo lento"); fun nota(q: Int) { if (q >= golpes.size) { main.postDelayed({ i = 0; mal = false; sigue() }, 900); return }; mostrar(q); sonido.tocar(midis(golpes[q].cuerdas)); val falta = (golpes.getOrNull(q + 1)?.t ?: (golpes[q].t + .5)) - golpes[q].t; main.postDelayed({ nota(q + 1) }, (falta * 2000).toLong().coerceIn(450, 1800)) }; nota(0) }
        pie.addView(fila(boton("🔊 Óyelo lento", CLARO, OSCURO) { oirlo() }, bMic), abajo(6)); pie.addView(fila(boton("◀ Escalera", PLOMO, TEXTO) { plan() }, boton("✔ Ya me salió", VERDE) { main.removeCallbacksAndMessages(null); dificil(g, l, n + 1) }), abajo(8)); escucha(); cambioMic(); rearmar = { i = 0; mal = false; sigue() }; oirlo()
    }

    /** 🏃 Al ritmo: la bolita marca el paso. Si sale bien, la velocidad sube sola; si cuesta, baja. */
    private fun ritmo() {
        ponerGolpes(parte.golpes); vista = "ritmo"; base("🏃 Al ritmo", "La bolita salta de nota en nota: síguela"); var v = av.vel / 100.0; var t0 = 0L; var va = false; var guia = false; var desde = golpes[0].t; val bien = HashSet<Int>(); var pedido = -1; val cual = HashMap<Int, Int>(); var resto: java.io.ByteArrayOutputStream? = null; lateinit var bPlay: TextView; val tic = .6
        // solo se califica lo que va con espacio: en notas muy pegadas el micrófono no alcanza a distinguir
        fun cuenta(i: Int) = (golpes.getOrNull(i + 1)?.let { it.t - golpes[i].t } ?: 1.0) / v >= .45 && (i == 0 || (golpes[i].t - golpes[i - 1].t) / v >= .45) && (golpes[i].cuerdas.size == 1 || (golpes.getOrNull(i + 1)?.let { it.t - golpes[i].t } ?: 1.0) / v >= .6)
        fun ahora() = if (guia) sonido.segundoActual() else desde - 4 * tic + (SystemClock.uptimeMillis() - t0) / 1000.0 * v
        fun listo() { mic.cinta?.let { c -> if (!guia && c.size() > Oreja.SR * 4) guardarCinta(k, c.toByteArray()) }; mic.cinta = null; resto = null; va = false; bPlay.text = "▶ Tocar"; desde = golpes[0].t; mic.poner(emptyList()); alBien = null; alMal = null }
        fun resultado() { val son = golpes.indices.filter { cuenta(it) }; val p = if (!guia && mic.prendido && son.size >= 4) 100 * son.count { it in bien } / son.size else -1; listo(); hecho()
            if (p >= 0) { val n = Practicar.velocidad(av.vel, p); val d = n - av.vel; av.vel = n; puntos(p / 2); guardar(av); Log.i("TABJAT", "RITMO $p de 100, velocidad $n"); ritmo(); (if (p >= 85) ::verde else if (p < 50) ::rojo else ::gris)("$p de cada 100 a tiempo. " + if (d > 0) "¡Subo la velocidad a $n %!" else if (d < 0) "Bajo la velocidad a $n % para que salga." else "Otra vez a la misma velocidad.") }
            else if (guia) gris("Ahora tú: toca ▶ y sigue la bolita.") else { gris("¿Te salió bien a esta velocidad?"); pie.removeAllViews(); pie.addView(fila(boton("😅 Todavía no", PLOMO, TEXTO) { av.vel = Practicar.velocidad(av.vel, 0); guardar(av); ritmo() }, boton("👍 Me salió", VERDE) { av.vel = Practicar.velocidad(av.vel, 100); guardar(av); ritmo() }), abajo(8)) } }
        val paso = object : Runnable { override fun run() { if (!va) return; val t = ahora()
            if (t == null) { if (guia && !sonido.sonando) { resultado(); return } }
            else { val i = golpes.indexOfLast { it.t <= t + .03 }; if (!guia && mic.prendido && mic.cinta == null && t > desde - .3) mic.cinta = resto ?: java.io.ByteArrayOutputStream(); if (t > golpes.last().t + .9 * v) { sonido.detener(); resultado(); return }
                mostrar(maxOf(0, i), t); if (i < 0) gris("Prepárate…")
                if (guia) { if (i >= 0) gris("🔊 " + corto(i)) } else { val q = if (i < 0) 0 else if (i + 1 < golpes.size && t - .07 * v > (golpes[i].t + golpes[i + 1].t) / 2) i + 1 else i      // desde la mitad del camino ya se espera la que viene
                    if (mic.prendido && q != pedido) { pedido = q; tab?.malo = false; if (cuenta(q)) cual[mic.poner(midis(golpes[q].cuerdas), true)] = q else mic.poner(emptyList(), true); if (i >= 0) gris("👉 " + corto(q)) } else if (!mic.prendido && i >= 0) gris("👉 " + corto(i)) } }
            main.postDelayed(this, 25) } }
        fun pausa() { va = false; val t = ahora(); resto = mic.cinta ?: resto; mic.cinta = null; sonido.detener(); main.removeCallbacksAndMessages(null); mic.poner(emptyList()); desde = golpes.lastOrNull { it.t <= (t ?: desde) + .03 }?.t ?: golpes[0].t; bPlay.text = "▶ Seguir"; gris("⏸ En pausa") }
        fun empieza(conGuia: Boolean) { if (va) { pausa(); return }; callaCinta(); mic.cinta = null; if (desde == golpes[0].t || conGuia) resto = null; guia = conGuia; v = av.vel / 100.0; va = true; pedido = -1; if (desde == golpes[0].t) bien.clear(); bPlay.text = "⏸ Pausa"
            if (guia) sonido.tocarTablatura(golpes.filter { it.t >= desde - .001 }, v, 4, tic) {} else { mic.oreja.taparse((4 * tic / v * 1000 - 350).toInt().coerceAtLeast(0)); sonido.tocarClics(4, tic / v); t0 = SystemClock.uptimeMillis() }; main.post(paso) }
        cuerpo.addView(velocidad { if (va) pausa() }, abajo(8)); comparar()?.let { cuerpo.addView(texto("Tu última grabación de esta estrofa:", 16f, GRIS), abajo(8)); cuerpo.addView(it, abajo(4)) }; bPlay = boton("▶ Tocar", VERDE) { empieza(false) }.apply { textSize = 22f; contentDescription = "Tocar o pausar" }
        pie.addView(fila(boton("🔊 Óyela", CLARO, OSCURO) { empieza(true) }, bMic), abajo(6)); pie.addView(fila(boton("◀ Escalera", PLOMO, TEXTO) { plan() }, bPlay), abajo(8)); escucha(); cambioMic(); mostrar(0); alDormir = { if (va) pausa() }
        alRitmo = { o -> if (va && !guia) cual[o.id]?.let { q -> if (o.bien) { if (bien.add(q)) puntos(2); tab?.malo = false; verde("✔ ¡A tiempo!") } else if (q !in bien) { if (q == pedido) tab?.malo = true; rojo("✖ Sonó ${Practicar.notaDe(o.oyo)}") } } }
        gris(if (mic.prendido) "Toca ▶. Suenan 4 tics y empiezas." else "Toca ▶ y sigue la bolita. Con el micrófono, la velocidad sube sola cuando te sale.")
    }

    // ---------------- 🔴 Oírse y comparar con la canción ----------------
    private var mp: android.media.MediaPlayer? = null
    private fun callaCinta() { try { mp?.release() } catch (e: Exception) {}; mp = null }
    private fun comparar(): View? { val f = cinta(k) ?: return null
        fun pon(si: TextView, que: String, h: (android.media.MediaPlayer) -> Unit, hasta: Double) { val sonaba = mp != null; val era = si.text.startsWith("⏹"); callaCinta(); sonido.detener(); main.removeCallbacksAndMessages("cinta"); if (sonaba && era) { si.text = que; return }
            try { val m = android.media.MediaPlayer(); h(m); m.prepare(); mp = m; si.text = "⏹ Parar"; m.setOnCompletionListener { callaCinta(); si.text = que }; if (hasta > 0) { m.seekTo((parte.de * 1000).toInt()); main.postDelayed({ if (mp === m) { callaCinta(); si.text = que } }, ((hasta - parte.de) * 1000).toLong()) }; m.start() } catch (e: Exception) { callaCinta(); Toast.makeText(a, "No se pudo abrir la grabación", Toast.LENGTH_SHORT).show() } }
        lateinit var yo: TextView; lateinit var ella: TextView; yo = boton("🔴 Oírme", CLARO, OSCURO) { ella.text = "🎧 La original"; pon(yo, "🔴 Oírme", { it.setDataSource(f.path) }, 0.0) }.apply { contentDescription = "Oír mi grabación" }
        ella = boton("🎧 La original", CLARO, OSCURO) { yo.text = "🔴 Oírme"; if (audio != null) pon(ella, "🎧 La original", { it.setDataSource(a, audio) }, parte.a + 1.0) else { callaCinta(); if (sonido.sonando) { sonido.detener(); ella.text = "🎧 La original" } else { ella.text = "⏹ Parar"; sonido.tocarTablatura(parte.golpes, 1.0) { main.post { ella.text = "🎧 La original" } } } } }
        return fila(yo, ella) }
}

/** 🎯 Afinador: la aguja dice si hay que apretar o aflojar la clavija. */
class Afinador(a: Activity, sonido: Sonido, private val salir: () -> Unit) : ConOido(a, sonido) {
    private var fija = -1; private var bien = 0; private val afinadas = HashSet<Int>(); private lateinit var aguja: Aguja; private lateinit var t: TextView; private lateinit var bMic: TextView; private lateinit var bs: List<TextView>; private val ult = ArrayList<Double>(); private var actual = -1; private var mudo = 0L
    private val NOMBRE = arrayOf("Mi", "La", "Re", "Sol", "Si", "Mi")
    private fun nombre(c: Int) = if (c == 0 && Tablatura.sextaRe) "Re" else NOMBRE[c]
    override fun atras() { cerrar(); salir() }
    override fun oido(o: Oreja.Oido) {}
    override fun cambioMic() { bMic.text = if (mic.prendido) "👂 Te escucho" else "🎤 Escúchame"; bMic.background = Relieve.boton(a, if (mic.prendido) VERDE else AZUL); if (!mic.prendido) t.text = "Toca «🎤 Escúchame» y después una cuerda" else if (ult.isEmpty()) t.text = "Toca una cuerda al aire" }
    fun abrir() {
        a.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); pantalla("🎯 Afinador", "Toca una cuerda sola, al aire", -1, 1); aguja = Aguja(a); cuerpo.addView(aguja, abajo(8)); t = texto("", 24f, TEXTO, true).apply { gravity = Gravity.CENTER; minLines = 2 }; cuerpo.addView(t, abajo(8))
        bs = (0..5).map { c -> boton("${6 - c}ª\n${nombre(c)}", CLARO, OSCURO) { fija = if (fija == c) -1 else c; mudo = SystemClock.uptimeMillis() + 3300; sonido.tocar(listOf(Tablatura.alAire(c))); pintar() }.apply { contentDescription = "Cuerda ${6 - c}" } }
        cuerpo.addView(fila(*bs.take(3).toTypedArray()), abajo(8)); cuerpo.addView(fila(*bs.drop(3).toTypedArray()), abajo(8))
        cuerpo.addView(texto("La app reconoce sola qué cuerda tocas. Si está muy desafinada, toca primero su botón: la oyes y se queda en esa. La 6ª es la más gruesa.", 16f, GRIS), abajo(10))
        bMic = boton("", AZUL) { tocarMic() }.apply { contentDescription = "Prender o apagar el micrófono" }; pie.addView(fila(boton("◀ Volver", Color.parseColor("#EEEFF1"), TEXTO) { atras() }, bMic), abajo(8)); pintar(); quiere = true; if (!escucha()) tocarMic(); cambioMic(); mirar(); rearmar = { mirar() }
    }
    private fun pintar() { for ((c, b) in bs.withIndex()) { b.background = Relieve.boton(a, if (c in afinadas) VERDE else if (c == fija || fija < 0 && c == actual) Color.parseColor("#FFD84D") else CLARO); b.setTextColor(if (c in afinadas) Color.WHITE else OSCURO) } }
    override fun callar() { super.callar(); ult.clear() }
    private fun mirar() { main.postDelayed(object : Runnable { override fun run() { if (!abierta) return
        if (mic.prendido && SystemClock.uptimeMillis() > mudo) { val f = mic.oreja.tono(); if (f == null) { bien = 0 } else { ult.add(69 + 12 * Math.log(f / 440) / Math.log(2.0)); if (ult.size > 5) ult.removeAt(0); val m = ult.sorted()[ult.size / 2]
            val c = if (fija >= 0) fija else (0..5).minByOrNull { Math.abs(Tablatura.alAire(it) - m) }!!; if (c != actual) { actual = c; bien = 0; ult.clear(); pintar() } else { val d = ((m - Tablatura.alAire(c)) * 100).toInt(); aguja.poner(d); val n = "Cuerda ${6 - c} (${nombre(c)})\n"
                if (Math.abs(d) <= 6) { bien++; t.setTextColor(VERDE); t.text = n + "✔ Afinada"; if (bien == 5 && afinadas.add(c)) { pintar(); if (afinadas.size == 6) Toast.makeText(a, "🎉 ¡Guitarra afinada!", Toast.LENGTH_LONG).show() } }
                else { bien = 0; if (Math.abs(d) > 15 && afinadas.remove(c)) pintar(); t.setTextColor(Color.parseColor("#C62828")); t.text = n + if (d < 0) "⬆ Aprieta la clavija${if (d < -40) "" else " un poquito"}" else "⬇ Afloja la clavija${if (d > 40) "" else " un poquito"}" } } } }
        main.postDelayed(this, 90) } }, 90) }

    private class Aguja(x: android.content.Context) : View(x) { private val p = Paint(Paint.ANTI_ALIAS_FLAG); private val d = resources.displayMetrics.density; private var v = 0f; private var hay = false
        fun poner(c: Int) { v = if (hay) v * .5f + c.coerceIn(-50, 50) * .5f else c.coerceIn(-50, 50).toFloat(); hay = true; invalidate() }
        override fun onMeasure(w: Int, h: Int) = setMeasuredDimension(MeasureSpec.getSize(w), (170 * d).toInt())
        override fun onDraw(c: android.graphics.Canvas) { val cx = width / 2f; val cy = height - 18 * d; val r = minOf(width / 2f - 14 * d, height - 40 * d); val caja = android.graphics.RectF(cx - r, cy - r, cx + r, cy + r)
            p.style = Paint.Style.STROKE; p.strokeWidth = 16 * d; p.strokeCap = Paint.Cap.BUTT; for ((de, a, col) in listOf(Triple(200f, 50f, "#E57373"), Triple(250f, 12f, "#FFD54F"), Triple(262f, 16f, "#43A047"), Triple(278f, 12f, "#FFD54F"), Triple(290f, 50f, "#E57373"))) { p.color = Color.parseColor(col); c.drawArc(caja, de, a, false, p) }
            p.style = Paint.Style.FILL; p.textAlign = Paint.Align.CENTER; p.typeface = Typeface.DEFAULT_BOLD; p.textSize = 17 * d; p.color = Color.parseColor("#5F6670"); c.drawText("floja", cx - r * .62f, cy + 4 * d, p); c.drawText("apretada", cx + r * .6f, cy + 4 * d, p)
            val g = Math.toRadians(270.0 + v * 1.4); p.strokeWidth = 6 * d; p.strokeCap = Paint.Cap.ROUND; p.color = if (!hay) Color.parseColor("#B0B7BC") else if (Math.abs(v) <= 6) Color.parseColor("#1B9E5A") else Color.parseColor("#1F2328"); c.drawLine(cx, cy, cx + (Math.cos(g) * r * .84).toFloat(), cy + (Math.sin(g) * r * .84).toFloat(), p); c.drawCircle(cx, cy, 10 * d, p) } }
}
