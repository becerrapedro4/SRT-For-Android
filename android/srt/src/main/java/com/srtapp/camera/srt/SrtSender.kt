package com.srtapp.camera.srt

import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaFormat
import java.nio.ByteBuffer
import java.util.concurrent.ArrayBlockingQueue
import java.util.concurrent.TimeUnit

/**
 * Fuente SRT de salida (vídeo H.264 + audio AAC dentro de MPEG-TS).
 *
 * Las fuentes de la app entregan RGBA y PCM flotante; acá se codifican con
 * MediaCodec y el puente nativo los mete en MPEG-TS y los manda por el socket
 * SRT. La dirección sale de [SrtConfig], así que cámara, pantalla, multimedia y
 * cámara USB publican en el mismo sitio.
 */
class SrtSender(
    val name: String,
    val url: String = SrtConfig.url
) {

    private val handle: Long = SrtNative.senderCreate(url)

    @Volatile
    private var closed = false

    private var video: SrtVideoEncoder? = null
    private var audio: SrtAudioEncoder? = null
    private var videoWidth = 0
    private var videoHeight = 0

    val isValid: Boolean
        get() = handle != 0L

    init {
        if (handle != 0L && SrtConfig.isListener(url)) {
            SrtNative.advertise(name, SrtConfig.port(url))
        }
    }

    @Synchronized
    fun sendVideo(rgba: ByteArray, width: Int, height: Int, fps: Int) {
        if (closed || handle == 0L || width <= 0 || height <= 0) return
        if (rgba.size < width * height * 4) return
        val current = video
        if (current == null || width != videoWidth || height != videoHeight) {
            current?.close()
            video = null
            if (handle != 0L) {
                video = SrtVideoEncoder(handle, width, height, fps.coerceIn(1, 120))
                videoWidth = width
                videoHeight = height
            }
        }
        video?.submit(rgba)
    }

    @Synchronized
    fun sendAudio(pcm: FloatArray, samples: Int, channels: Int, sampleRate: Int) {
        if (closed || handle == 0L || samples <= 0 || channels <= 0) return
        if (audio == null) {
            audio = SrtAudioEncoder(handle, sampleRate, channels)
        }
        audio?.submit(pcm, samples, channels)
    }

    fun connections(): Int {
        if (closed || handle == 0L) return 0
        return SrtNative.senderConnections(handle)
    }

    /** [bytesPorSegundo, rttMs, pérdidaPorMil]. */
    fun stats(): IntArray {
        if (closed || handle == 0L) return intArrayOf(0, 0, 0)
        return SrtNative.senderStats(handle)?.copyOfRange(2, 5) ?: intArrayOf(0, 0, 0)
    }

    @Synchronized
    fun close() {
        if (closed) return
        closed = true
        video?.close()
        video = null
        audio?.close()
        audio = null
        if (handle != 0L) {
            if (SrtConfig.isListener(url)) SrtNative.stopAdvertise(name)
            SrtNative.senderDestroy(handle)
        }
    }
}

/** Reloj común de audio y vídeo: mantiene el sincronismo entre pistas. */
internal object SrtClock {
    private val startNs = System.nanoTime()
    fun nowUs(): Long = (System.nanoTime() - startNs) / 1000
}

/** Codificador H.264 con entrada YUV420 flexible y salida Annex-B. */
internal class SrtVideoEncoder(
    private val handle: Long,
    private val width: Int,
    private val height: Int,
    private val fps: Int
) {

    private class Frame(val rgba: ByteArray, val ptsUs: Long)

    private val queue = ArrayBlockingQueue<Frame>(2)
    private val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)

    @Volatile
    private var running = true

    private val thread: Thread

    init {
        val bitrate = (width.toLong() * height * fps / 12).toInt()
            .coerceIn(1_500_000, 24_000_000)
        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height)
        format.setInteger(
            MediaFormat.KEY_COLOR_FORMAT,
            MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible
        )
        format.setInteger(MediaFormat.KEY_BIT_RATE, bitrate)
        format.setInteger(MediaFormat.KEY_FRAME_RATE, fps)
        format.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
        format.setInteger(MediaFormat.KEY_BITRATE_MODE, MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_VBR)
        codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        codec.start()
        thread = Thread { loop() }.apply {
            name = "srt-video-encoder"
            isDaemon = true
            start()
        }
    }

    fun submit(rgba: ByteArray) {
        val frame = Frame(rgba.copyOf(width * height * 4), SrtClock.nowUs())
        if (!queue.offer(frame)) {
            queue.poll()
            queue.offer(frame)
        }
    }

    private fun loop() {
        val info = MediaCodec.BufferInfo()
        while (running) {
            val frame = runCatching { queue.poll(20, TimeUnit.MILLISECONDS) }.getOrNull()
            if (frame != null) {
                encode(frame)
            }
            drain(info)
        }
    }

    private fun encode(frame: Frame) {
        val index = codec.dequeueInputBuffer(10_000)
        if (index < 0) return
        val image = codec.getInputImage(index)
        if (image == null) {
            codec.queueInputBuffer(index, 0, 0, frame.ptsUs, 0)
            return
        }
        val yPlane = image.planes[0]
        val uPlane = image.planes[1]
        val vPlane = image.planes[2]
        val yBuffer = yPlane.buffer
        val uBuffer = uPlane.buffer
        val vBuffer = vPlane.buffer
        val rgba = frame.rgba
        for (y in 0 until height) {
            val yRow = y * yPlane.rowStride
            val uvRow = (y / 2) * uPlane.rowStride
            var pixel = y * width * 4
            for (x in 0 until width) {
                val r = rgba[pixel].toInt() and 0xFF
                val g = rgba[pixel + 1].toInt() and 0xFF
                val b = rgba[pixel + 2].toInt() and 0xFF
                val luminance = ((66 * r + 129 * g + 25 * b + 128) shr 8) + 16
                yBuffer.put(yRow + x * yPlane.pixelStride, luminance.toByte())
                if ((y and 1) == 0 && (x and 1) == 0) {
                    val uvAt = uvRow + (x / 2) * uPlane.pixelStride
                    val u = ((-38 * r - 74 * g + 112 * b + 128) shr 8) + 128
                    val v = ((112 * r - 94 * g - 18 * b + 128) shr 8) + 128
                    uBuffer.put(uvAt, u.toByte())
                    vBuffer.put(uvRow + (x / 2) * vPlane.pixelStride, v.toByte())
                }
                pixel += 4
            }
        }
        codec.queueInputBuffer(index, 0, width * height * 3 / 2, frame.ptsUs, 0)
    }

    private fun drain(info: MediaCodec.BufferInfo) {
        while (true) {
            val index = codec.dequeueOutputBuffer(info, 0)
            if (index < 0) break
            val buffer = codec.getOutputBuffer(index)
            if (buffer != null && info.size > 0) {
                buffer.position(info.offset)
                buffer.limit(info.offset + info.size)
                val data = ByteArray(info.size)
                buffer.get(data)
                if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0) {
                    runCatching {
                        SrtNative.sendVideo(handle, data, data.size, info.presentationTimeUs, false)
                    }
                } else {
                    // SPS/PPS aparte: el puente los guarda y los antepone al keyframe.
                    runCatching {
                        SrtNative.sendVideo(handle, data, data.size, info.presentationTimeUs, true)
                    }
                }
            }
            codec.releaseOutputBuffer(index, false)
        }
    }

    fun close() {
        running = false
        runCatching { thread.join(500) }
        runCatching { codec.stop() }
        runCatching { codec.release() }
    }
}

/** Codificador AAC-LC con entrada PCM flotante y salida ADTS listo para el TS. */
internal class SrtAudioEncoder(
    private val handle: Long,
    private val sampleRate: Int,
    private val channels: Int
) {

    private class Chunk(val pcm: FloatArray, val samples: Int, val ptsUs: Long)

    private val queue = ArrayBlockingQueue<Chunk>(12)
    private val codec = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)

    @Volatile
    private var running = true

    private val thread: Thread

    init {
        val format = MediaFormat.createAudioFormat(
            MediaFormat.MIMETYPE_AUDIO_AAC,
            sampleRate,
            channels
        )
        format.setInteger(
            MediaFormat.KEY_AAC_PROFILE,
            MediaCodecInfo.CodecProfileLevel.AACObjectLC
        )
        format.setInteger(MediaFormat.KEY_BIT_RATE, 128_000)
        format.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16_384)
        codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
        codec.start()
        SrtNative.senderAudioFormat(handle, sampleRate, channels)
        thread = Thread { loop() }.apply {
            name = "srt-audio-encoder"
            isDaemon = true
            start()
        }
    }

    fun submit(pcm: FloatArray, samples: Int, channels: Int) {
        if (channels != this.channels) return
        val copy = pcm.copyOf(samples * channels)
        val chunk = Chunk(copy, samples, SrtClock.nowUs())
        if (!queue.offer(chunk)) {
            queue.poll()
            queue.offer(chunk)
        }
    }

    private fun loop() {
        val info = MediaCodec.BufferInfo()
        while (running) {
            val chunk = runCatching { queue.poll(20, TimeUnit.MILLISECONDS) }.getOrNull()
            if (chunk != null) encode(chunk)
            drain(info)
        }
    }

    private fun encode(chunk: Chunk) {
        val index = codec.dequeueInputBuffer(10_000)
        if (index < 0) return
        val buffer = codec.getInputBuffer(index) ?: return
        buffer.clear()
        val short = ByteBuffer.allocate(chunk.samples * channels * 2)
        for (i in 0 until chunk.samples * channels) {
            val value = (chunk.pcm[i].coerceIn(-1f, 1f) * 32767f).toInt().toShort()
            short.putShort(value)
        }
        short.flip()
        buffer.put(short)
        codec.queueInputBuffer(index, 0, short.limit(), chunk.ptsUs, 0)
    }

    private fun drain(info: MediaCodec.BufferInfo) {
        while (true) {
            val index = codec.dequeueOutputBuffer(info, 0)
            if (index < 0) break
            val buffer = codec.getOutputBuffer(index)
            if (buffer != null && info.size > 0 &&
                info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0
            ) {
                buffer.position(info.offset)
                buffer.limit(info.offset + info.size)
                val data = ByteArray(info.size)
                buffer.get(data)
                runCatching {
                    SrtNative.sendAudio(handle, data, data.size, info.presentationTimeUs)
                }
            }
            codec.releaseOutputBuffer(index, false)
        }
    }

    fun close() {
        running = false
        runCatching { thread.join(500) }
        runCatching { codec.stop() }
        runCatching { codec.release() }
    }
}
