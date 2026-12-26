package com.srtapp.camera.router

import com.srtapp.camera.srt.SrtReceiverController
import com.srtapp.camera.srt.SrtSender
import com.srtapp.camera.srt.SrtSource
import kotlinx.coroutines.CoroutineScope
import kotlin.math.roundToInt

/**
 * Una salida del router: toma un flujo SRT de la red y lo vuelve a emitir en su
 * propia dirección SRT, sin pasar por el visor.
 *
 * SRT no tiene un modo "pasar sin tocar": el flujo se decodifica a RGBA y se
 * recodifica a H.264/AAC en la salida, así que la salida puede usar otro puerto,
 * otra latencia y otro códec de hardware que la entrada.
 */
class SrtRoute(private val scope: CoroutineScope) {

    private val receiver = SrtReceiverController()

    private var sender: SrtSender? = null

    /** Nombre con el que la salida se anuncia en la red. */
    var outputName: String = ""
        private set

    /** Dirección donde la salida escucha (o a la que se conecta). */
    var outputUrl: String = ""
        private set

    /** Fuente que se está reemitiendo. */
    var source: SrtSource? = null
        private set

    @Volatile
    private var fps = 30

    /** Medidas del flujo que pasa por la salida; se entregan en el hilo principal. */
    var onStats: ((fps: Float, mbps: Float, width: Int, height: Int) -> Unit)? = null

    val isRunning: Boolean
        get() = sender != null

    /** Pone la salida al aire con [source]. Devuelve false si SRT no la creó. */
    fun start(outputName: String, outputUrl: String, source: SrtSource): Boolean {
        stop()
        val created = SrtSender(outputName, outputUrl)
        if (!created.isValid) return false
        sender = created
        this.outputName = outputName
        this.outputUrl = outputUrl
        this.source = source

        receiver.onRgbaFrame = { rgba, width, height ->
            created.sendVideo(rgba, width, height, fps.coerceIn(1, 120))
        }
        receiver.start(
            scope = scope,
            source = source,
            // El router no reproduce el audio en el teléfono: sólo lo reenvía.
            audioEnabled = { false },
            onAudio = { pcm, samples, channels, rate ->
                created.sendAudio(pcm, samples, channels, rate)
            },
            onStats = { stats ->
                if (stats.fps > 1f) fps = stats.fps.roundToInt().coerceIn(1, 120)
                onStats?.invoke(stats.fps, stats.mbps, stats.width, stats.height)
            }
        )
        return receiver.isRunning
    }

    /** Receptores SRT conectados a esta salida. */
    fun connections(): Int = sender?.connections() ?: 0

    fun stop() {
        receiver.onRgbaFrame = null
        receiver.stop()
        sender?.close()
        sender = null
        source = null
    }
}
