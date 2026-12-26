package com.srtapp.camera.srt

/**
 * Enlace con el puente nativo de SRT.
 *
 * SRT transporta MPEG-TS (H.264 + AAC) entre la app y cualquier receptor:
 * FFmpeg, VLC, OBS con el plugin de SRT, un decodificador de hardware o esta
 * misma app. SRT no tiene descubrimiento: cada extremo se conecta con la
 * dirección `srt://host:puerto?mode=caller|listener`.
 */
object SrtNative {

    init {
        System.loadLibrary("srt_app")
    }

    external fun init(): Boolean

    external fun version(): String

    external fun lastError(): String

    external fun senderCreate(url: String): Long

    external fun senderAudioFormat(handle: Long, sampleRate: Int, channels: Int)

    external fun sendVideo(handle: Long, data: ByteArray, length: Int, ptsUs: Long, key: Boolean)

    external fun sendAudio(handle: Long, data: ByteArray, length: Int, ptsUs: Long)

    external fun senderStats(handle: Long): IntArray?

    external fun senderConnections(handle: Long): Int

    external fun senderDestroy(handle: Long)

    external fun recvCreate(url: String): Long

    /**
     * Devuelve [tipo, bytes, ptsMs] donde tipo es 1 = vídeo, 2 = audio,
     * 0 = sin datos. El audio llega como cuadro ADTS completo; el vídeo, como
     * unidad de acceso Annex-B (con SPS/PPS delante de cada keyframe).
     */
    external fun recvRead(handle: Long, data: ByteArray, timeoutMs: Int): IntArray?

    /** [conectado, rttMs, pérdidaPorMil, kbps]. */
    external fun recvStats(handle: Long): IntArray?

    external fun recvError(handle: Long): String

    external fun recvDestroy(handle: Long)

    /** Nombre legible del SDK, para la pantalla de ajustes. */
    fun sdkVersion(): String = runCatching { version() }.getOrDefault("")
}
