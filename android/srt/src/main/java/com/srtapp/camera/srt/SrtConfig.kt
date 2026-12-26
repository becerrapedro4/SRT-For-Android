package com.srtapp.camera.srt

import android.content.Context

/**
 * Salida SRT de la app: la dirección donde escucha el emisor, el puerto, el modo
 * (listener o caller) y la latencia que comparten cámara, pantalla, multimedia,
 * audio y cámara USB.
 */
object SrtConfig {

    const val DEFAULT_HOST = "0.0.0.0"
    const val DEFAULT_PORT = 9000
    const val DEFAULT_LATENCY = 120
    const val DEFAULT_URL = "srt://0.0.0.0:9000?mode=listener&latency=120"

    private const val PREFS = "srt_output"

    @Volatile
    var url: String = DEFAULT_URL
        private set

    @Volatile
    var host: String = DEFAULT_HOST
        private set

    @Volatile
    var port: Int = DEFAULT_PORT
        private set

    @Volatile
    var listener: Boolean = true
        private set

    @Volatile
    var latencyMs: Int = DEFAULT_LATENCY
        private set

    fun attach(context: Context) {
        val prefs = context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        applyText(prefs.getString("url", DEFAULT_URL).orEmpty().ifBlank { DEFAULT_URL })
    }

    fun set(context: Context, value: String) {
        val clean = normalize(value)
        applyText(clean)
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString("url", clean)
            .putInt("latency", latencyMs)
            .apply()
    }

    /** Arma la dirección SRT con los campos de la pantalla «Red SRT». */
    fun set(context: Context, host: String, port: Int, listener: Boolean, latencyMs: Int) {
        set(context, buildUrl(host, port, listener, latencyMs))
    }

    private fun applyText(value: String) {
        url = value
        host = hostOf(value)
        port = port(value)
        listener = isListener(value)
        latencyMs = latencyOf(value)
    }

    /** Dirección SRT armada con host, puerto, modo y latencia. */
    fun buildUrl(host: String, port: Int, listener: Boolean, latencyMs: Int): String {
        val cleanHost = host.trim().ifEmpty { if (listener) DEFAULT_HOST else "127.0.0.1" }
        val cleanPort = port.coerceIn(1, 65535)
        val mode = if (listener) "listener" else "caller"
        val latency = latencyMs.coerceIn(20, 8000)
        return "srt://$cleanHost:$cleanPort?mode=$mode&latency=$latency"
    }

    /** Dirección válida: `srt://host:puerto` con parámetros opcionales. */
    fun normalize(value: String): String {
        var text = value.trim()
        if (text.isEmpty()) return DEFAULT_URL
        if (!text.startsWith("srt://")) text = "srt://$text"
        if (!text.contains(':')) return text
        val hostAndPort = text.substringAfter("srt://").substringBefore('?').substringBefore('/')
        if (hostAndPort.substringAfterLast(':', "").toIntOrNull() !in 1..65535) {
            // Sin puerto válido se usa el 9000, el puerto de SRT por convención.
            val base = text.substringBeforeLast(':').substringBefore('?')
            val query = text.substringAfter('?', "")
            text = "$base:9000" + if (query.isNotEmpty()) "?$query" else ""
        }
        return text
    }

    /** Dirección de recepción: siempre como caller, salvo que ya lo indique. */
    fun receiverUrl(value: String): String {
        val text = normalize(value)
        if (text.contains("mode=")) return text
        return text + (if (text.contains('?')) "&" else "?") + "mode=caller"
    }

    /** Host de la dirección, sin el esquema ni los parámetros. */
    fun hostOf(value: String = url): String {
        val host = value.substringAfter("srt://").substringBefore('?').substringBefore('/')
        return host.substringBeforeLast(':', if (host.contains(':')) host else "")
            .ifBlank { DEFAULT_HOST }
    }

    /** Sólo el puerto de la dirección. */
    fun port(value: String = url): Int {
        val host = value.substringAfter("srt://").substringBefore('?').substringBefore('/')
        return host.substringAfterLast(':', "").toIntOrNull()?.coerceIn(1, 65535) ?: DEFAULT_PORT
    }

    fun isListener(value: String = url): Boolean {
        val query = value.substringAfter('?', "")
        return query.split('&').any {
            it.startsWith("mode=") &&
                it.substringAfter('=').equals("listener", true)
        }
    }

    fun latencyOf(value: String = url): Int {
        val query = value.substringAfter('?', "")
        return query.split('&').firstOrNull { it.startsWith("latency=") }
            ?.substringAfter('=')?.toIntOrNull()?.coerceIn(20, 8000) ?: DEFAULT_LATENCY
    }
}
