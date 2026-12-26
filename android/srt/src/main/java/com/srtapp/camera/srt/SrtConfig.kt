package com.srtapp.camera.srt

import android.content.Context

/**
 * Salida SRT de la app: la dirección donde escucha el emisor y que comparten
 * cámara, pantalla, multimedia, audio y cámara USB.
 */
object SrtConfig {

    const val DEFAULT_URL = "srt://0.0.0.0:9000?mode=listener&latency=120"

    private const val PREFS = "srt_output"

    @Volatile
    var url: String = DEFAULT_URL
        private set

    @Volatile
    var latencyMs: Int = 120
        private set

    fun attach(context: Context) {
        val prefs = context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        url = prefs.getString("url", DEFAULT_URL).orEmpty()
            .ifBlank { DEFAULT_URL }
        latencyMs = prefs.getInt("latency", 120)
    }

    fun set(context: Context, value: String) {
        val clean = normalize(value)
        url = clean
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString("url", clean)
            .putInt("latency", latencyOf(clean))
            .apply()
        latencyMs = latencyOf(clean)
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

    /** Sólo el puerto, para el anuncio DNS-SD. */
    fun port(value: String = url): Int {
        val host = value.substringAfter("srt://").substringBefore('?').substringBefore('/')
        return host.substringAfterLast(':', "").toIntOrNull() ?: 9000
    }

    fun isListener(value: String = url): Boolean {
        val query = value.substringAfter('?', "")
        return query.split('&').any {
            it.startsWith("mode=") && it.substringAfter('=').equals("listener", true)
        }
    }

    private fun latencyOf(value: String): Int {
        val query = value.substringAfter('?', "")
        return query.split('&').firstOrNull { it.startsWith("latency=") }
            ?.substringAfter('=')?.toIntOrNull()?.coerceIn(20, 8000) ?: 120
    }
}
