package ec.jat.tablaturas

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Cómo suena cada nota: grabaciones reales de guitarra, nota por nota (FreePats):
 *   acero → assets/acero (GPL 3 con excepción para sonidos; ver readme.txt), Mi grave (40) a 84
 *   nylon → assets/nylon (CC0, dominio público), 38 a 84 (6 notas que faltaban salen de la vecina, subida un semitono)
 * - tocar(midi): suena una nota (al tocar un número de la tablatura).
 * - tocarTablatura(): toca la tablatura sola, a la velocidad elegida, y dice en qué segundo va.
 * JanOceans · JAT – Jorge Andrés Toledo · Cuenca, Ecuador · Dic 2026
 */
class Sonido(private val ctx: Context) {

    companion object {
        const val SR = 22050

        /**
         * Arma el sonido de toda la tablatura. [velocidad] 1.0 = normal, 0.5 = a la mitad (el tono no cambia:
         * solo se separan más las notas). Cuando una cuerda vuelve a sonar, la nota anterior de esa cuerda se apaga.
         */
        fun mezclar(golpes: List<Tablatura.GolpeVista>, velocidad: Double, cuenta: Int = 0, pulso: Double = 0.6,
                    muestra: (Int) -> ShortArray?): ShortArray {
            if (golpes.isEmpty()) return ShortArray(0)
            // con cuenta de entrada (1-2-3-4) la mezcla empieza [cuenta] pulsos antes del primer golpe
            val t0 = golpes.first().t - cuenta * pulso
            val total = ((golpes.last().t - t0) / velocidad * SR).toInt() + SR * 3
            val mezcla = FloatArray(total)
            for (k in 0 until cuenta) {
                val ini = ((k * pulso) / velocidad * SR).toInt()
                val c = clic(k == 0)
                for (i in c.indices) if (ini + i < total) mezcla[ini + i] += c[i]
            }
            // cuándo vuelve a sonar cada cuerda (para apagar la anterior)
            data class N(val ini: Int, val cuerda: Int, val midi: Int)   // cada guitarra tiene sus 6 cuerdas
            val ns = golpes.flatMap { g -> g.cuerdas.map { (c, tr) -> N(((g.t - t0) / velocidad * SR).toInt(), g.voz * 6 + c, Tablatura.alAire(c) + tr) } }
            // (de atrás hacia adelante: así se sabe al vuelo, sin buscar en toda la lista)
            val prox = IntArray((golpes.maxOf { it.voz } + 1) * 6) { Int.MAX_VALUE }
            for (n in ns.asReversed()) {
                val sig = prox[n.cuerda]; prox[n.cuerda] = n.ini
                val m = muestra(n.midi) ?: continue
                val fin = minOf(m.size, sig - n.ini, total - n.ini)
                val apagar = (SR * 0.015).toInt()
                for (i in 0 until fin) {
                    var v = m[i] / 32768f * 0.45f
                    if (sig != Int.MAX_VALUE && i > fin - apagar) v *= (fin - i).toFloat() / apagar
                    mezcla[n.ini + i] += v
                }
            }
            return ShortArray(total) { (mezcla[it].coerceIn(-1f, 1f) * 32767).toInt().toShort() }
        }

        /** Un "tic" de metrónomo (el primero más agudo). */
        fun clic(fuerte: Boolean): FloatArray {
            val n = (SR * 0.05).toInt()
            val f = if (fuerte) 1760.0 else 1175.0
            return FloatArray(n) { i -> (Math.sin(2 * Math.PI * f * i / SR) * Math.exp(-i / (SR * 0.012)) * 0.6).toFloat() }
        }
    }

    private val cache = HashMap<String, ShortArray>()

    /** "acero" o "nylon" (se recuerda entre usos). */
    var guitarra: String
        get() = ctx.getSharedPreferences("ajustes", Context.MODE_PRIVATE).getString("guitarra", "acero") ?: "acero"
        set(v) { ctx.getSharedPreferences("ajustes", Context.MODE_PRIVATE).edit().putString("guitarra", v).apply() }

    /** La grabación de una nota (MIDI 38–84); las de fuera se suben o bajan de octava. */
    fun muestra(midi: Int): ShortArray? {
        var m = midi
        while (m < 38) m += 12
        while (m > 84) m -= 12
        val tipo = guitarra
        return cache.getOrPut("$tipo/$m") {
            // la de acero no tiene grabados Re y Re# graves: se hacen bajando el Mi
            if (m < 40 && tipo == "acero") {
                val e = muestra(40) ?: return null
                val r = Math.pow(2.0, (m - 40) / 12.0)
                return ShortArray(e.size) { e[(it * r).toInt()] }.also { cache["$tipo/$m"] = it }
            }
            try {
                val b = ctx.assets.open("$tipo/$m.pcm").use { it.readBytes() }
                val sb = ByteBuffer.wrap(b).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
                ShortArray(sb.remaining()).also { sb.get(it) }
            } catch (e: Exception) { return null }
        }
    }

    private fun pista(modo: Int, bytes: Int): AudioTrack = AudioTrack.Builder()
        .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
        .setAudioFormat(AudioFormat.Builder().setSampleRate(SR).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
        .setTransferMode(modo).setBufferSizeInBytes(bytes).build()

    // ---------------- Una nota ----------------

    private var nota: AudioTrack? = null

    /** Toca una nota (o varias juntas, como un acorde). */
    fun tocar(midis: List<Int>) {
        val m = midis.mapNotNull { muestra(it) }
        if (m.isEmpty()) return
        val largo = m.maxOf { it.size }
        val datos = ShortArray(largo) { i -> (m.sumOf { s -> if (i < s.size) s[i].toInt() else 0 } * 0.6).toInt().coerceIn(-32768, 32767).toShort() }
        try { nota?.release() } catch (e: Exception) {}
        val t = pista(AudioTrack.MODE_STATIC, datos.size * 2)
        t.write(datos, 0, datos.size)
        t.play()
        nota = t
    }

    // ---------------- Toda la tablatura ----------------

    private var todo: AudioTrack? = null
    private var hilo: Thread? = null
    @Volatile private var desde = 0.0
    @Volatile private var vel = 1.0
    @Volatile private var parar = false
    /** Cada vez que se pide tocar sube en uno: un hilo viejo que todavía arma su mezcla ya no suena. */
    @Volatile private var turno = 0

    /** Mientras se arma la mezcla todavía no suena, pero ya está "en marcha" (la línea de tiempo no debe soltarse). */
    @Volatile var preparando = false
        private set

    val sonando: Boolean get() = preparando || todo?.playState == AudioTrack.PLAYSTATE_PLAYING

    /**
     * Toca la tablatura desde el primer golpe de [golpes]; [alTerminar] avisa cuando acaba.
     * [cuenta] tics de metrónomo antes de empezar, separados [pulso] segundos (de la canción).
     */
    fun tocarTablatura(golpes: List<Tablatura.GolpeVista>, velocidad: Double, cuenta: Int = 0, pulso: Double = 0.6, alTerminar: () -> Unit) {
        detener()
        if (golpes.isEmpty()) return
        desde = golpes.first().t - cuenta * pulso; vel = velocidad; parar = false
        preparando = true
        val mio = ++turno
        hilo = Thread {
            val datos = try { mezclar(golpes, velocidad, cuenta, pulso) { muestra(it) } } catch (e: Throwable) { if (turno == mio) preparando = false; return@Thread }
            if (parar || turno != mio) { if (turno == mio) preparando = false; return@Thread }
            val min = AudioTrack.getMinBufferSize(SR, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
            val t = pista(AudioTrack.MODE_STREAM, maxOf(min, SR))
            todo = t
            t.play()
            preparando = false
            var i = 0
            while (i < datos.size && !parar && turno == mio) {
                val n = minOf(4096, datos.size - i)
                val w = t.write(datos, i, n)
                if (w <= 0) break
                i += w
            }
            if (!parar && turno == mio) {
                // esperar a que termine de sonar lo último
                val fin = datos.size
                while (!parar && turno == mio && t.playbackHeadPosition < fin - 64) Thread.sleep(50)
            }
            try { t.stop() } catch (e: Exception) {}
            if (!parar && turno == mio) alTerminar()
        }.also { it.start() }
    }

    /** Toca varias pistas a la vez desde [seg]; [suena] se consulta al vuelo: silenciar una se oye al instante. */
    fun tocarPistas(pistas: List<List<Tablatura.GolpeVista>>, seg: Double, suena: (Int) -> Boolean, alTerminar: () -> Unit) {
        detener()
        desde = seg; vel = 1.0; parar = false
        preparando = true
        val mio = ++turno
        hilo = Thread {
            try {
                val m = Mezclador(pistas, seg, SR) { muestra(it) }
                if (parar || turno != mio) return@Thread
                val min = AudioTrack.getMinBufferSize(SR, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT)
                val t = pista(AudioTrack.MODE_STREAM, maxOf(min, SR / 2))
                todo = t
                t.play()
                preparando = false
                val b = ShortArray(1024); var escrito = 0
                while (!parar && turno == mio && m.llenar(b, suena)) { if (t.write(b, 0, b.size) <= 0) break; escrito += b.size }
                while (!parar && turno == mio && t.playbackHeadPosition < escrito - 64) Thread.sleep(50)
                try { t.stop() } catch (e: Exception) {}
                if (!parar && turno == mio) alTerminar()
            } catch (e: Throwable) {} finally { if (turno == mio) preparando = false }
        }.also { it.start() }
    }

    /** En qué segundo de la canción va la tablatura que está sonando (null si no suena). */
    fun segundoActual(): Double? {
        val t = todo ?: return null
        if (t.playState != AudioTrack.PLAYSTATE_PLAYING) return null
        return desde + t.playbackHeadPosition.toDouble() / SR * vel
    }

    /** Solo los tics (cuenta de entrada antes de la guitarra grabada). */
    fun tocarClics(n: Int, separacion: Double) {
        val largo = (separacion * SR * n).toInt() + SR / 10
        val datos = ShortArray(largo)
        for (k in 0 until n) {
            val ini = (k * separacion * SR).toInt(); val c = clic(k == 0)
            for (i in c.indices) if (ini + i < largo) datos[ini + i] = (c[i] * 32767).toInt().toShort()
        }
        try { nota?.release() } catch (e: Exception) {}
        val t = pista(AudioTrack.MODE_STATIC, datos.size * 2)
        t.write(datos, 0, datos.size); t.play(); nota = t
    }

    fun detener() {
        parar = true
        preparando = false
        try { hilo?.join(300) } catch (e: Exception) {}
        try { todo?.stop() } catch (e: Exception) {}
        try { todo?.release() } catch (e: Exception) {}
        todo = null; hilo = null
    }

    fun liberar() {
        detener()
        try { nota?.release() } catch (e: Exception) {}
        nota = null
    }
}
