package ec.jat.tablaturas

import android.app.Activity
import android.graphics.Color
import android.media.MediaPlayer
import android.net.Uri
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

/**
 * 🎵 Solo los acordes: para acompañar la canción antes de saberse cada nota. Primero la forma de cada acorde, después cambiar
 * de uno a otro y al final tocarlos con la canción. [ritmo]: el rasgueo elegido; [bpm]: golpes por minuto, si se saben.
 * JanOceans · JAT – Jorge Andrés Toledo · Cuenca, Ecuador · Dic 2026
 */
class AcordesPaso(a: Activity, private val titulo: String, gs: List<Tablatura.GolpeVista>, private val audio: Uri?, sonido: Sonido, private val av: Acompanar.Avance,
                  ritmo: String?, bpmTab: Double?, private val oidos: Oido.Oidos?, private val banda: (((Double) -> Unit, () -> Boolean) -> java.io.File)?, private val guardar: (Acompanar.Avance) -> Unit, private val notaANota: () -> Unit, private val salir: () -> Unit) : Hoja(a, sonido) {
    private val todos = gs.filter { it.voz == 0 && it.cuerdas.isNotEmpty() }; private val ts = oidos?.tramos ?: Acompanar.tramos(todos, Tablatura::alAire); private val bpm = oidos?.bpm ?: bpmTab
    private val claro = oidos != null || ts.isNotEmpty() && Acompanar.seguro(todos, ts, Tablatura::alAire) >= Acompanar.MINIMO
    private val lista = Acompanar.lista(ts); private val cambios = Acompanar.cambios(ts, lista); private val sugerido = Acompanar.capo(ts)
    private val pasos = ritmo ?: "a-a-a-a-"; private val corchea = 30.0 / (bpm?.takeIf { it in 50.0..220.0 } ?: 100.0)
    private val capo get() = maxOf(0, av.capo); private val total get() = lista.size + cambios.size
    private var mp: MediaPlayer? = null; private var vel = .75; private var tocando = false
    /** Lo que suena en «Con la canción»: la banda sin la guitarra, la guitarra grabada o los acordes rasgueados. */
    private val fuentes = listOfNotNull(if (banda != null) "banda" else null, if (audio != null) "guitarra" else null, "rasgueo")
    private var suenaQue = prefs.getString("suenaQue", "guitarra").let { if (it in fuentes) it!! else fuentes.last { f -> f != "rasgueo" || fuentes.size == 1 } }; private var pista: Uri? = null; private var vuelta = 0
    private val PLOMO = Color.parseColor("#EEEFF1")

    /** El acorde como se pisa (con el capo puesto) y cómo suena. */
    private fun pisa(ac: Int) = Acompanar.conCapo(ac, capo)
    private fun forma(ac: Int) = Acompanar.forma(pisa(ac)).let { f -> if (Tablatura.sextaRe) Acompanar.Forma(f.cuerdas - 0, f.dedos - 0, f.dificil) else f }
    private fun suena(ac: Int) = forma(ac).cuerdas.mapValues { it.value + capo }
    private fun letra(ac: Int) = Acompanar.letra(pisa(ac)); private fun nombre(ac: Int) = Acompanar.nombre(pisa(ac))
    private fun clave(c: Pair<Int, Int>) = Acompanar.letra(c.first) + "-" + Acompanar.letra(c.second)
    private fun oir(ac: Int) = sonido.tocarGolpe(Tablatura.GolpeVista(0.0, 0, suena(ac), mano = 'a'))
    private fun brazo(ac: Int) = Diapason(a).apply { equis = true; ver(this, ac) }
    private fun ver(b: Diapason, ac: Int) { val f = forma(ac); val t = f.cuerdas.values.filter { it > 0 }; b.poner(f.cuerdas, f.dedos, if (t.max() <= 5) 1 else t.min()) }
    private fun grande(t: String) = cuerpo.addView(texto(t, 20f), abajo(12))
    private fun hechos() = lista.count { it in av.acordes } + cambios.count { clave(it) in av.cambios }

    override fun callar() { super.callar(); tocando = false; vuelta++; try { mp?.release() } catch (e: Exception) {}; mp = null }
    override fun atras() { if (vista == "plan" || vista == "no" || vista == "intro") { cerrar(); salir() } else plan() }
    private var vista = ""

    fun abrir() {
        a.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); Log.i("TABJAT", "ACORDES ${lista.map { Acompanar.letra(it) }} capo $sugerido claro $claro tramos ${ts.size}")
        if (!claro) noHay() else if (!prefs.getBoolean("sabeAcordes", false)) intro(0) else inicio()
    }
    private fun inicio() { if (sugerido > 0 && av.capo < 0) pregCapo() else plan() }

    private fun noHay() {
        vista = "no"; pantalla("🎤 Solo los acordes", titulo, -1, 1); cuerpo.addView(texto("Esta guitarra puntea", 24f, negrita = true), abajo(16))
        grande("En esta grabación la guitarra toca una melodía, nota por nota. Con notas sueltas no puedo saber qué acordes van debajo, y prefiero no inventarlos."); grande("Si separas esta canción en el Separador de Pistas, busco los acordes en el piano y el bajo."); grande("Mientras tanto, apréndela tocando cada nota.")
        pie.addView(boton("🎓 Aprenderla nota por nota", VERDE) { cerrar(); notaANota() }, abajo(8)); pie.addView(boton("Volver", PLOMO, TEXTO) { atras() }, abajo(8))
    }

    private fun intro(p: Int) {
        callar(); vista = "intro"; pantalla("❓ Qué es un acorde", "Paso ${p + 1} de 2", -1, 1); val am = Diapason(a).apply { equis = true; val f = Acompanar.forma(21); poner(f.cuerdas, f.dedos, 1) }
        val oye = boton("🔊 Oír este acorde", CLARO, OSCURO) { sonido.tocarGolpe(Tablatura.GolpeVista(0.0, 0, Acompanar.forma(21).cuerdas, mano = 'a')) }
        if (p == 0) { grande("Un acorde son varias cuerdas que suenan juntas. Pones los dedos en una forma y pasas la otra mano por las cuerdas."); cuerpo.addView(am, abajo(10))
            grande("Sirve para acompañar: tú tocas los acordes y alguien canta, o suena la canción. Es más fácil que tocar cada nota, porque una canción usa pocos acordes y se repiten."); pie.addView(oye, abajo(8)); pie.addView(boton("Entendí, siguiente ▶", VERDE) { intro(1) }, abajo(8)) }
        else { cuerpo.addView(am, abajo(10)); grande("• Círculo con número: pisa ahí. El número es el dedo: 1 índice, 2 medio, 3 anular, 4 meñique."); grande("• 0: la cuerda suena sin pisarla."); grande("• ✕ roja: esa cuerda no se toca."); grande("Cada acorde tiene una letra. Este es Am, que se lee «La menor». Una «m» quiere decir menor.")
            pie.addView(oye, abajo(8)); pie.addView(boton("Ver los acordes de mi canción ▶", VERDE) { prefs.edit().putBoolean("sabeAcordes", true).apply(); inicio() }, abajo(8)) }
    }

    private fun pregCapo() {
        callar(); vista = "capo"; pantalla("🗜 ¿Tienes un capo?", titulo, -1, 1)
        grande("El capo (o cejilla) es una pinza que se pone en el brazo y aprieta todas las cuerdas. Sirve para tocar esta canción con acordes más fáciles, y suena igual.")
        for ((t, c) in listOf("Sin capo:" to 0, "Con el capo en el traste $sugerido:" to sugerido)) { cuerpo.addView(texto(t, 18f, GRIS), abajo(14)); cuerpo.addView(texto(lista.joinToString("   ") { Acompanar.letra(Acompanar.conCapo(it, c)) }, 30f, if (c > 0) VERDE else TEXTO, true), abajo(2)) }
        pie.addView(boton("✔ Sí, tengo capo", VERDE) { av.capo = sugerido; guardar(av); plan() }, abajo(8)); pie.addView(boton("No tengo", PLOMO, TEXTO) { av.capo = 0; guardar(av); plan() }, abajo(8))
    }

    // ---------------- Los tres pasos ----------------
    private fun plan() {
        callar(); vista = "plan"; pantalla("🎤 Solo los acordes", titulo, hechos(), total)
        if (sugerido > 0) cuerpo.addView(boton(if (capo > 0) "🗜 Pon el capo en el traste $capo  (cambiar)" else "🗜 Sin capo  (cambiar)", PLOMO, TEXTO) { pregCapo() }, abajo(8))
        if (oidos != null) cuerpo.addView(texto("👂 Acordes oídos en el piano, el bajo y la guitarra." + if (oidos.claro < .95) " En esta canción no se oyen muy claros: confía en tu oído." else "", 16f, GRIS), abajo(8))
        var n = 0; fun paso(t: String, para: String) { cuerpo.addView(texto("${++n}. $t", 21f, negrita = true), abajo(16)); cuerpo.addView(texto(para, 16f, GRIS), abajo(2)) }
        fun fichas(l: List<Triple<String, Boolean, () -> Unit>>, por: Int) { for (f in l.chunked(por)) cuerpo.addView(fila(*(f.map { (t, si, h) -> boton(if (si) "$t ✔" else t, if (si) VERDE else CLARO, if (si) Color.WHITE else OSCURO, h).apply { textSize = 24f } as View } + List(por - f.size) { View(a) }).toTypedArray()), abajo(8)) }
        paso("Aprende cada acorde", if (lista.size == 1) "La canción usa uno solo. Tócalo para ver dónde van los dedos." else "Son ${lista.size}. Toca uno para ver dónde van los dedos."); fichas(lista.mapIndexed { i, x -> Triple(letra(x), x in av.acordes) { acorde(i) } }, 3)
        if (cambios.isNotEmpty()) { paso("Practica los cambios", "Pasar de un acorde a otro sin parar. Es lo que más cuesta."); fichas(cambios.mapIndexed { i, c -> Triple(letra(c.first) + " ↔ " + letra(c.second), clave(c) in av.cambios) { cambio(i) } }, 2) }
        paso("Toca con la canción", "Te avisa qué acorde va y cuándo cambiar.")
        val i = lista.indexOfFirst { it !in av.acordes }; val j = cambios.indexOfFirst { clave(it) !in av.cambios }
        pie.addView(fila(boton("🎧 La canción", CLARO, OSCURO) { cancion() }.apply { contentDescription = "Tocar con la canción" }, boton(if (hechos() == 0) "Empezar ▶" else "Seguir ▶", VERDE) { if (i >= 0) acorde(i) else if (j >= 0) cambio(j) else cancion() }), abajo(8))
    }

    private fun acorde(i: Int) {
        callar(); vista = "acorde"; val ac = lista[i]; val f = forma(ac); pantalla("Acorde ${i + 1} de ${lista.size}", titulo, hechos(), total)
        cuerpo.addView(LinearLayout(a).apply { gravity = Gravity.CENTER_VERTICAL; addView(texto(letra(ac), 52f, VERDE, true)); addView(texto("  «${nombre(ac)}»", 22f, negrita = true)) }, abajo(2)); val b = brazo(ac); cuerpo.addView(b, abajo(6))
        val ceja = f.dedos.entries.groupBy { it.value }.filter { it.value.size > 1 }.keys.firstOrNull(); val mudas = (0..5).filter { it !in f.cuerdas }.map { 6 - it }.sortedDescending()
        val dice = Leccion.decir(Tablatura.GolpeVista(0.0, 0, f.cuerdas), f.dedos).asReversed() + listOfNotNull(ceja?.let { "Acuesta el dedo $it: pisa varias cuerdas a la vez" }, if (mudas.isEmpty()) "Se tocan las 6 cuerdas" else if (mudas.size == 1) "No toques la cuerda ${mudas[0]}" else "No toques las cuerdas ${mudas.joinToString(" y ")}")
        val t = texto(dice.joinToString("\n"), 19f); cuerpo.addView(t, abajo(10)); cuerpo.addView(texto("Para saber si está bien: toca «Una por una» y compara con tu guitarra. Si una cuerda suena apagada, aprieta más o endereza ese dedo.", 16f, GRIS), abajo(10))
        pie.addView(fila(boton("🔊 Oír", CLARO, OSCURO) { callar(); b.pista = null; b.invalidate(); oir(ac) }.apply { contentDescription = "Oír el acorde" }, boton("🔎 Una por una", CLARO, OSCURO) { callar(); unaPorUna(b, ac, 0) }.apply { contentDescription = "Cuerda por cuerda" }, boton("🗣 Díctame", CLARO, OSCURO) { callar(); hablar(nombre(ac) + ". " + dice.joinToString(". ")) { oir(ac) } }.apply { contentDescription = "Que me dicte el acorde" }).also { for (q in 0 until it.childCount) (it.getChildAt(q) as TextView).textSize = 16f }, abajo(6))
        pie.addView(fila(boton("◀ Lista", PLOMO, TEXTO) { plan() }, boton("✔ Ya me sale", VERDE) { av.acordes.add(ac); guardar(av); Log.i("TABJAT", "ACORDE listo ${letra(ac)}"); val s = lista.indexOfFirst { it !in av.acordes }; if (s >= 0) acorde(s) else if (cambios.any { clave(it) !in av.cambios }) cambio(cambios.indexOfFirst { clave(it) !in av.cambios }) else plan() }), abajo(8))
    }
    private fun unaPorUna(b: Diapason, ac: Int, k: Int) {
        val cs = suena(ac).toList().sortedBy { it.first }; val (c, tr) = cs.getOrNull(k) ?: run { b.pista = null; b.invalidate(); oir(ac); return }
        b.pista = c to tr - capo; b.invalidate(); sonido.tocar(listOf(Tablatura.alAire(c) + tr)); main.postDelayed({ unaPorUna(b, ac, k + 1) }, 1300)
    }

    private fun cambio(i: Int) {
        callar(); vista = "cambio"; val (x, y) = cambios[i]; val fx = forma(x); val fy = forma(y); pantalla("Cambio ${i + 1} de ${cambios.size}", titulo, hechos(), total)
        val ahora = texto(letra(x), 52f, VERDE, true); val sigue = texto("  después: ${letra(y)}", 24f, GRIS, true); cuerpo.addView(LinearLayout(a).apply { gravity = Gravity.CENTER_VERTICAL; addView(ahora); addView(sigue) }, abajo(2)); val b = brazo(x); cuerpo.addView(b, abajo(6))
        val quietos = fx.dedos.filter { (c, d) -> fy.dedos[c] == d && fy.cuerdas[c] == fx.cuerdas[c] }.values.distinct().sorted()
        grande(if (quietos.isEmpty()) "Truco: levanta todos los dedos juntos y piensa en la forma del que sigue antes de bajar." else "Truco: no levantes ${if (quietos.size == 1) "el dedo ${quietos[0]}" else "los dedos " + quietos.joinToString(" y ")}. En los dos acordes está en el mismo sitio.")
        grande("Cuatro bajadas en ${letra(x)}, cuatro en ${letra(y)}, y así. Empieza en lento.")
        fun tocar(v: Double) { callar(); tocando = true; val g = Acompanar.practica(suena(x), suena(y), 4, .6); sonido.tocarTablatura(g, v, 4, .6) { main.post { tocando = false; ver(b, x); ahora.text = letra(x); sigue.text = "  después: ${letra(y)}" } }; var u = -1
            main.post(object : Runnable { override fun run() { if (!tocando) return; sonido.segundoActual()?.let { t -> val n = if (t < 0) 0 else (t / .6 + .05).toInt().coerceAtMost(31); val q = n / 4 % 2; val falta = 4 - n % 4
                if (q != u) { u = q; ver(b, if (q == 0) x else y); ahora.text = letra(if (q == 0) x else y) }; sigue.text = if (t < -.05) "  prepárate…" else "  en $falta: ${letra(if (q == 0) y else x)}" }; main.postDelayed(this, 40) } }) }
        pie.addView(texto("▶ Tócalo conmigo (suenan 4 tics y empieza):", 15f, GRIS), abajo(6)); pie.addView(fila(boton("🐢 Lento", CLARO, OSCURO) { tocar(.5) }, boton("🚶 Medio", CLARO, OSCURO) { tocar(.75) }, boton("🏃 Normal", CLARO, OSCURO) { tocar(1.0) }), abajo(4))
        pie.addView(fila(boton("◀ Lista", PLOMO, TEXTO) { plan() }, boton("✔ Ya me sale", VERDE) { av.cambios.add(clave(cambios[i])); guardar(av); Log.i("TABJAT", "CAMBIO listo ${clave(cambios[i])}"); val s = cambios.indexOfFirst { clave(it) !in av.cambios }; if (s >= 0) cambio(s) else cancion() }), abajo(8))
    }

    // ---------------- 3. Con la canción ----------------
    /** 🎤 Qué se canta en ese segundo (null: antes de empezar). */
    var canto: (Double?) -> String = { "" }
    private fun cancion() {
        callar(); vista = "cancion"; pantalla("🎧 Con la canción", titulo, hechos(), total)
        val ahora = texto(letra(ts[0].ac), 64f, VERDE, true); val sigue = texto("", 24f, TEXTO, true); val b = brazo(ts[0].ac); val barra = android.widget.ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal).apply { max = 1000 }
        cuerpo.addView(LinearLayout(a).apply { gravity = Gravity.CENTER_VERTICAL; addView(ahora); addView(sigue.apply { setPadding(dp(14), 0, 0, 0) }) }, abajo(0)); cuerpo.addView(barra, abajo(0)); val tc = texto(canto(null).substringBefore(". Toca aquí"), 19f, Color.parseColor("#B3121D"), true).apply { minLines = 2 }; if (tc.text.isNotEmpty()) cuerpo.addView(tc, abajo(4)); cuerpo.addView(b, abajo(6))
        if (capo > 0) cuerpo.addView(texto("🗜 Capo en el traste $capo", 17f, GRIS, true), abajo(4))
        cuerpo.addView(texto("Fácil: una sola bajada cuando cambia el acorde. Cuando te salga, baja en cada tiempo o usa tu ritmo.", 17f, GRIS), abajo(8))
        fun pinta(k: Int, falta: Double?) { val s = ts.getOrNull(k + 1); ahora.text = letra(ts[k].ac); sigue.text = if (s == null) "último" else "sigue ${letra(s.ac)}" + (falta?.let { "\nen ${maxOf(1, Math.ceil(it).toInt())}" } ?: ""); ver(b, ts[k].ac) }
        pinta(0, null); lateinit var bs: List<View>; lateinit var bp: TextView
        fun quieto() { callar(); bp.text = "▶ Empezar"; barra.progress = 0 }
        fun acabo() { if (!tocando) return; quieto(); Log.i("TABJAT", "CANCION acompañada"); vista = "fin"; pantalla("🎉 ¡La acompañaste!", titulo, hechos(), total); cuerpo.addView(texto("Llegaste hasta el final.", 24f, VERDE, true), abajo(20)); grande("Si te perdiste en un cambio, no pares: espera el siguiente acorde y entra ahí. Así se practica."); pie.addView(boton(if (vel < 1) "Otra vez, más rápido" else "Otra vez", CLARO, OSCURO) { vel = if (vel < .7) .75 else 1.0; cancion() }, abajo(8)); pie.addView(boton("Volver a la lista", VERDE) { plan() }, abajo(8)) }
        fun empieza() {
            callar(); tocando = true; bp.text = "⏹ Parar"; val t0 = ts[0].t; val fin = ts.last().fin; var donde: () -> Double? = { null }
            if (suenaQue == "banda" && pista == null) {                              // la primera vez se prepara: unos segundos
                val mia = vuelta; sigue.text = "Preparando\nla banda…"
                Thread { val f = try { banda!!({ p -> main.post { if (vuelta == mia) { barra.progress = (p * 1000).toInt(); sigue.text = "Preparando la\nbanda: ${(p * 100).toInt()} %" } } }, { vuelta != mia }) } catch (e: Throwable) { if (vuelta == mia) Log.w("TABJAT", "BANDA", e); null }
                    main.post { if (f != null) pista = Uri.fromFile(f); if (vuelta == mia) { if (f != null) empieza() else { quieto(); pinta(0, null); Toast.makeText(a, "No se pudo preparar la banda. Prueba con la guitarra.", Toast.LENGTH_LONG).show() } } } }.start(); return }
            val cual = if (suenaQue == "banda") pista else if (suenaQue == "guitarra") audio else null
            if (cual != null) { try { val m = MediaPlayer().apply { setDataSource(a, cual); prepare(); seekTo(maxOf(0, ((t0 - .1) * 1000).toInt())); setOnCompletionListener { main.post { acabo() } } }; mp = m
                sonido.tocarClics(4, corchea * 2 / vel); main.postDelayed({ if (mp === m) try { m.playbackParams = m.playbackParams.setSpeed(vel.toFloat()); if (!m.isPlaying) m.start() } catch (e: Exception) { quieto() } }, (corchea * 8000 / vel).toLong()); // en lento o medio, el reloj de Android avanza a saltos: este va parejo y se corrige de a poco
                var mio = -1.0; var antes = 0L
                donde = { try { if (mp === m && m.isPlaying) { val real = m.currentPosition / 1000.0; val ya = System.nanoTime(); val sigueMio = mio + (ya - antes) / 1e9 * vel; antes = ya
                    mio = if (mio < 0 || Math.abs(real - sigueMio) > .6) real else sigueMio + (real - sigueMio) * .03; mio } else null } catch (e: Exception) { null } } } catch (e: Exception) { quieto(); Toast.makeText(a, "No se pudo abrir la música", Toast.LENGTH_SHORT).show(); return } }
            else { val g = ts.flatMap { t -> val d = t.fin - t.t; Ritmo.practica(suena(t.ac), pasos, (d / corchea / pasos.length).toInt() + 1, corchea).filter { it.t < d - .06 }.map { it.copy(t = it.t + t.t) } }; sonido.tocarTablatura(g, vel, 4, corchea * 2) { main.post { acabo() } }; donde = { sonido.segundoActual() } }
            var k = -1; main.post(object : Runnable { override fun run() { if (!tocando) return
                val t = donde(); if (t != null) canto(t).let { if (tc.text.toString() != it) tc.text = it }; if (t == null || t < t0 - .15) { if (k < 0) sigue.text = "prepárate…" } else { var q = ts.indexOfLast { it.t <= t + .06 }.coerceAtLeast(0); if (q < k && t > ts[k].t - .5) q = k      /* el reloj del reproductor a veces retrocede una pizca: sin parpadear */
                    if (q != k) { k = q; Log.i("TABJAT", "AHORA ${letra(ts[q].ac)} %.1f".format(t)); pinta(q, null) }
                    ts.getOrNull(q + 1)?.let { sigue.text = "sigue ${letra(it.ac)}\nen ${maxOf(1, Math.ceil((it.t - t) / corchea / 2 - .1).toInt())}" }; barra.progress = ((t - t0) / (fin - t0) * 1000).toInt(); if (t >= fin) { acabo(); return } }
                main.postDelayed(this, 40) } })
        }
        fun marca() { for ((q, v) in bs.withIndex()) { val si = vel == listOf(.5, .75, 1.0)[q]; (v as TextView).setTextColor(if (si) Color.WHITE else OSCURO); (v.background as android.graphics.drawable.GradientDrawable).setColor(if (si) AZUL else CLARO) } }
        bs = listOf("🐢 Lento" to .5, "🚶 Medio" to .75, "🏃 Normal" to 1.0).map { (t, v) -> boton(t, CLARO, OSCURO) { val iba = tocando; vel = v; marca(); if (iba) empieza() } }; marca()
        if (fuentes.size > 1) {
            val para = mapOf("banda" to "Suena todo menos la guitarra: el guitarrista eres tú.", "guitarra" to "Suena la guitarra grabada: para aprender cómo va.", "rasgueo" to "Suenan los acordes rasgueados: para copiar el golpe."); val que = texto("", 16f, GRIS)
            val bf = fuentes.map { q -> boton(mapOf("banda" to "🎤 La banda", "guitarra" to "🎧 Guitarra", "rasgueo" to "🎸 Rasgueo")[q]!!, CLARO, OSCURO) {}.apply { textSize = 16f } }
            fun marcaF() { que.text = para[suenaQue]; for ((q, v) in bf.withIndex()) { val si = fuentes[q] == suenaQue; v.setTextColor(if (si) Color.WHITE else OSCURO); (v.background as android.graphics.drawable.GradientDrawable).setColor(if (si) AZUL else CLARO) } }
            for ((q, v) in bf.withIndex()) v.setOnClickListener { val iba = tocando; suenaQue = fuentes[q]; prefs.edit().putString("suenaQue", suenaQue).apply(); marcaF(); if (iba) empieza() }
            marcaF(); pie.addView(que, abajo(4)); pie.addView(fila(*bf.toTypedArray()), abajo(4))
        }
        pie.addView(fila(*bs.toTypedArray()), abajo(6)); bp = boton("▶ Empezar", VERDE) { if (tocando) { quieto(); pinta(0, null) } else empieza() }
        pie.addView(fila(boton("◀ Lista", PLOMO, TEXTO) { plan() }, bp), abajo(8))
    }
}

/** 👂 Mientras la app escucha la canción completa para sacar los acordes. Se hace una sola vez. */
class EscuchaPaso(a: Activity, private val titulo: String, sonido: Sonido, private val hacer: ((Double, String) -> Unit, () -> Boolean) -> Oido.Oidos, private val lista: (Oido.Oidos?) -> Unit, private val salir: () -> Unit) : Hoja(a, sonido) {
    override fun atras() { cerrar(); salir() }
    fun abrir() {
        a.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); pantalla("👂 Buscando los acordes", titulo, -1, 1)
        cuerpo.addView(texto("Escucho el piano, el bajo y la guitarra que separó el Separador de Pistas, para saber qué acorde va en cada momento.", 20f), abajo(16))
        val que = texto("Empezando…", 20f, VERDE, true); val barra = android.widget.ProgressBar(a, null, android.R.attr.progressBarStyleHorizontal).apply { max = 1000 }; cuerpo.addView(que, abajo(20)); cuerpo.addView(barra, abajo(4))
        cuerpo.addView(texto("Tarda más o menos lo que dura la canción. Es una sola vez: queda guardado. Deja la pantalla prendida.", 17f, GRIS), abajo(16))
        pie.addView(boton("Seguir solo con la guitarra", PLOMO_, TEXTO) { cerrar(); lista(null) }, abajo(8))
        Thread {
            val r = try { hacer({ p, t -> a.runOnUiThread { if (abierta) { barra.progress = (p * 1000).toInt(); que.text = "$t ${(p * 100).toInt()} %" } } }, { !abierta }) } catch (e: Throwable) { Log.w("TABJAT", "OIDO", e); if (abierta) a.runOnUiThread { Toast.makeText(a, (if (e is OutOfMemoryError) "Faltó memoria." else e.message ?: "No se pudo.") + " Sigo con la guitarra.", Toast.LENGTH_LONG).show() }; null }
            a.runOnUiThread { if (abierta) { cerrar(); lista(r) } }
        }.start()
    }
    private val PLOMO_ = Color.parseColor("#EEEFF1")
}
