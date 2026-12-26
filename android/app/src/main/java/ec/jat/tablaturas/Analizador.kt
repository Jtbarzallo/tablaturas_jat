package ec.jat.tablaturas

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import android.os.Process
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.abs

/**
 * Lee la guitarra separada, la pasa por Basic Pitch (Spotify, Apache 2.0; el mismo modelo nmp.onnx
 * del Reproductor JAT) y arma la tablatura. Trabaja en el hilo que lo llame (con prioridad baja).
 * JanOceans · JAT – Jorge Andrés Toledo · Cuenca, Ecuador · Dic 2026
 */
class Analizador(private val ctx: Context) {

    companion object {
        const val SR = 22050
        private const val N = 43844                 // ~2 s por ventana (lo que pide el modelo)
        private const val OLAP = 30                 // cuadros encimados entre ventanas
        private const val OLEN = OLAP * 256
        private const val PASO = N - OLEN
        private const val CUADROS = 172             // cuadros que devuelve cada ventana
    }

    class Resultado(val golpes: List<Tablatura.Golpe>, val posiciones: List<Tablatura.Posicion>, val notas: Int)

    fun analizar(uri: Uri, avance: (Double, String) -> Unit, cancelado: () -> Boolean): Resultado {
        Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND)
        avance(0.0, "Leyendo la guitarra…")
        val audio = leerMono22050(uri, cancelado)
        if (audio.size < SR) throw Exception("La guitarra está vacía o es muy corta.")
        val (suena, ataque) = modelo(audio, avance, cancelado); val nT = audio.size / 256

        avance(0.92, "Armando la tablatura…")
        val notas = Tablatura.notas(suena, ataque, nT)
        val golpes = Tablatura.golpes(notas)
        val pos = Tablatura.tablatura(golpes)
        avance(1.0, "Lista")
        return Resultado(golpes, pos, notas.size)
    }

    /**
     * 👂 Los acordes de la canción completa, con el archivo de pistas del Separador (tres pares: voz y bajo, batería y teclado,
     * guitarra y otros). La voz no se usa: adorna mucho y confunde.
     */
    fun acordes(uri: Uri, avance: (Double, String) -> Unit, cancelado: () -> Boolean): Oido.Oidos {
        Process.setThreadPriority(Process.THREAD_PRIORITY_BACKGROUND)
        fun leer(par: Int, canal: Int, p: Double, que: String): FloatArray { avance(p, "Leyendo $que…"); return leerMono22050(uri, cancelado, par, canal) }
        fun sumar(a: FloatArray, b: FloatArray, por: Float) { for (i in 0 until minOf(a.size, b.size)) a[i] += b[i] * por }
        val x = leer(0, 1, .0, "el bajo"); if (x.size < SR * 5) throw Exception("La canción es muy corta.")
        sumar(x, leer(1, 1, .04, "el piano"), 1f); sumar(x, leer(2, -1, .08, "la guitarra"), 2f)
        val b = leer(1, 0, .12, "la batería").let { bat -> avance(.16, "Buscando el ritmo…"); sumar(bat, x, 1f); Oido.pulso(bat) }
        val m = x.maxOf { abs(it) }; if (m < 1e-3f) throw Exception("No se oye el piano ni el bajo."); for (i in x.indices) x[i] *= .7f / m
        val suena = modelo(x, { p, _ -> avance(.2 + .8 * p, "Escuchando los acordes…") }, cancelado).first
        return Oido.acordes(suena, b) ?: throw Exception("No encontré acordes claros en esta canción.")
    }

    /** 🎤 Dónde se canta, según la pista de la voz. Rápido: solo mide qué tan fuerte suena. */
    fun cantos(uri: Uri, cancelado: () -> Boolean): List<Letra.Canto> { var sr = 0; val (x, n) = crudo(uri, cancelado, 0, 0) { sr = it }; return Letra.cantos(x, n, sr) }

    /** Pasa el sonido por el modelo: qué suena y qué empieza, 88 teclas por cuadro. */
    private fun modelo(audio: FloatArray, avance: (Double, String) -> Unit, cancelado: () -> Boolean): Pair<FloatArray, FloatArray> {
        val n0 = audio.size; val nT = n0 / 256
        val suena = FloatArray(nT * 88)
        val ataque = FloatArray(nT * 88)

        val env = OrtEnvironment.getEnvironment()
        val modelo = ctx.assets.open("nmp.onnx").use { it.readBytes() }
        val opciones = OrtSession.SessionOptions().apply { setIntraOpNumThreads(2) }
        val ses = env.createSession(modelo, opciones)
        try {
            val entrada = ses.inputNames.first()
            // salidas del modelo: ":1" = qué suena, ":2" = ataques (comprobado con el modelo en la computadora)
            val nombreSuena = ses.outputNames.first { it.endsWith(":1") }
            val nombreAtaque = ses.outputNames.first { it.endsWith(":2") }
            val ven = FloatArray(N)
            val ys = FloatArray(CUADROS * 88); val ya = FloatArray(CUADROS * 88)
            var i = 0
            val total = n0 + OLEN / 2
            while (i < total) {
                if (cancelado()) throw InterruptedException("cancelado")
                for (j in 0 until N) { val k = i + j - OLEN / 2; ven[j] = if (k in 0 until n0) audio[k] else 0f }
                OnnxTensor.createTensor(env, FloatBuffer.wrap(ven), longArrayOf(1, N.toLong(), 1)).use { t ->
                    ses.run(mapOf(entrada to t), setOf(nombreSuena, nombreAtaque)).use { res ->
                        (res.get(nombreSuena).get() as OnnxTensor).floatBuffer.get(ys)
                        (res.get(nombreAtaque).get() as OnnxTensor).floatBuffer.get(ya)
                    }
                }
                // cada cuadro va en SU segundo real de la canción. (Antes se ponían seguidos: cada ventana da
                // 142 cuadros pero solo avanza 141,27 → las notas se corrían ~1 s cada 4 minutos y se perdía el final.)
                for (f in OLAP / 2 until CUADROS - OLAP / 2) {
                    val g = Math.round((i - OLEN / 2 + f * 256) / 256.0).toInt()
                    if (g < 0 || g >= nT) continue
                    System.arraycopy(ys, f * 88, suena, g * 88, 88)
                    System.arraycopy(ya, f * 88, ataque, g * 88, 88)
                }
                i += PASO
                avance(0.05 + 0.85 * minOf(1.0, i.toDouble() / total), "Escuchando las notas…")
            }
        } finally { ses.close() }
        return suena to ataque
    }

    /**
     * 🎤 La canción sin la guitarra: voz, bajo, batería, teclado y otros en un .wav temporal (no es de guardar: sale otra vez de las pistas).
     * Se dejan las tres últimas canciones.
     */
    fun banda(uri: Uri, clave: String, avance: (Double) -> Unit, cancelado: () -> Boolean): File {
        val d = File(ctx.cacheDir, "banda").apply { mkdirs() }; val f = File(d, "$clave.wav"); if (f.length() > 1000) { f.setLastModified(System.currentTimeMillis()); return f }
        avance(.02); var sr = 0; val (x, n) = crudo(uri, cancelado, 0, -1) { sr = it }; for (i in 0 until n) x[i] *= 2f                      // voz y bajo
        for ((k, canal) in listOf(1 to -1, 2 to 1)) { avance(.32 * k); val (y, m) = crudo(uri, cancelado, k, canal) {}; val por = if (canal < 0) 2f else 1f; for (i in 0 until minOf(n, m)) x[i] += y[i] * por }
        avance(.93); var pico = 1f; var e = 0.0; for (i in 0 until n) { pico = maxOf(pico, abs(x[i])); e += x[i] * x[i] }
        val tmp = File(d, "$clave.tmp"); val b = ByteBuffer.allocate(1 shl 16).order(ByteOrder.LITTLE_ENDIAN)
        try { tmp.outputStream().use { o ->
            b.put("RIFF".toByteArray()).putInt(36 + n * 2).put("WAVEfmt ".toByteArray()).putInt(16).putShort(1).putShort(1).putInt(sr).putInt(sr * 2).putShort(2).putShort(16).put("data".toByteArray()).putInt(n * 2)
            for (i in 0 until n) { if (b.remaining() < 2) { o.write(b.array(), 0, b.position()); b.clear(); if (cancelado()) throw InterruptedException("cancelado") }; b.putShort((x[i] / pico * 32767).toInt().toShort()) }
            o.write(b.array(), 0, b.position()) }; tmp.renameTo(f) } finally { tmp.delete() }
        d.listFiles()?.sortedByDescending { it.lastModified() }?.drop(3)?.forEach { it.delete() }
        android.util.Log.i("TABJAT", "BANDA ${"%.1f".format(n / sr.toDouble())} s, nivel ${"%.4f".format(Math.sqrt(e / n))}"); return f
    }

    /** Decodifica el audio (la pista de sonido número [par]; un solo [canal] o los dos) a mono, sin cambiarle la velocidad: las muestras y cuántas son. */
    private inline fun crudo(uri: Uri, cancelado: () -> Boolean, par: Int, canal: Int, velocidad: (Int) -> Unit): Pair<FloatArray, Int> {
        val ex = MediaExtractor()
        ex.setDataSource(ctx, uri, null)
        val pista = (0 until ex.trackCount).filter { ex.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true }.getOrElse(par) { -1 }
        if (pista < 0) throw Exception("No encontré el sonido de este archivo.")
        ex.selectTrack(pista)
        val fmt = ex.getTrackFormat(pista)
        val dec = MediaCodec.createDecoderByType(fmt.getString(MediaFormat.KEY_MIME)!!)
        dec.configure(fmt, null, null, 0)
        dec.start()
        var sr = fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        var ch = fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        var flotante = false
        val info = MediaCodec.BufferInfo()
        var finEntrada = false
        var mono = FloatArray(maxOf(1 shl 20, if (fmt.containsKey(MediaFormat.KEY_DURATION)) ((fmt.getLong(MediaFormat.KEY_DURATION) / 1e6 + 1) * sr).toInt() else 0)); var n = 0
        try {
            while (true) {
                if (!finEntrada) {
                    val ii = dec.dequeueInputBuffer(10000)
                    if (ii >= 0) {
                        val buf = dec.getInputBuffer(ii)!!
                        val k = ex.readSampleData(buf, 0)
                        if (k < 0) { dec.queueInputBuffer(ii, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); finEntrada = true }
                        else { dec.queueInputBuffer(ii, 0, k, ex.sampleTime, 0); ex.advance() }
                    }
                }
                val oi = dec.dequeueOutputBuffer(info, 10000)
                if (oi == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val f = dec.outputFormat
                    sr = f.getInteger(MediaFormat.KEY_SAMPLE_RATE); ch = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    flotante = f.containsKey(MediaFormat.KEY_PCM_ENCODING) && f.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
                } else if (oi >= 0) {
                    val buf = dec.getOutputBuffer(oi)!!.order(ByteOrder.LITTLE_ENDIAN)
                    buf.position(info.offset); buf.limit(info.offset + info.size)
                    val cuadros = info.size / (if (flotante) 4 else 2) / ch
                    if (n + cuadros > mono.size) mono = mono.copyOf(maxOf(mono.size * 2, n + cuadros))
                    for (i in 0 until cuadros) {
                        var s = 0f
                        for (c in 0 until ch) { val v = if (flotante) buf.getFloat() else buf.getShort() / 32768f; if (canal < 0 || c == canal) s += v }
                        mono[n++] = if (canal < 0) s / ch else s
                    }
                    dec.releaseOutputBuffer(oi, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break
                }
                if (cancelado()) throw InterruptedException("cancelado")
            }
        } finally {
            try { dec.stop() } catch (e: Exception) {}
            dec.release(); ex.release()
        }
        velocidad(sr); return mono to n
    }

    /** Lo mismo a 22 050 muestras por segundo (lo que usa el modelo). */
    private fun leerMono22050(uri: Uri, cancelado: () -> Boolean, par: Int = 0, canal: Int = -1): FloatArray {
        var sr = 0; val (mono, n) = crudo(uri, cancelado, par, canal) { sr = it }
        // a 22 050: promedio cerca de cada punto (igual que el Reproductor JAT)
        val n2 = (n.toLong() * SR / sr).toInt()
        val out = FloatArray(n2)
        val paso = sr.toDouble() / SR
        val r = maxOf(0, (paso / 2).toInt())
        for (i in 0 until n2) {
            val c = (i * paso).toInt()
            var s = 0f; var k = 0
            for (j in c - r..c + r) if (j in 0 until n) { s += mono[j]; k++ }
            out[i] = if (k > 0) s / k else 0f
        }
        return out
    }
}
