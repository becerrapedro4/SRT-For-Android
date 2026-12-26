package com.srtapp.camera.srt

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.util.Log
import java.text.Normalizer
import java.util.concurrent.ConcurrentHashMap

/**
 * Enlace con el puente nativo de SRT.
 *
 * SRT transporta MPEG-TS (H.264 + AAC) entre la app y cualquier receptor:
 * FFmpeg, VLC, OBS con el plugin de SRT, un decodificador de hardware o esta
 * misma app. SRT no tiene descubrimiento propio, así que las fuentes de la app
 * se anuncian por DNS-SD con el tipo `_srt._udp`; la dirección manual
 * `srt://host:puerto` siempre sirve para equipos que no se anuncian.
 */
object SrtNative {

    init {
        System.loadLibrary("srt_app")
    }

    private const val TAG = "SrtNative"
    private const val SERVICE_TYPE = "_srt._udp"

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
     * Devuelve [tipo, bytes, ptsMs, esVídeo] donde tipo es 1 = vídeo, 2 = audio,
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

    // ------------------------------------------------------------ anuncio --

    fun advertise(name: String, port: Int) {
        if (port <= 0) return
        Nsd.publish(normalizeName(name), port)
    }

    fun stopAdvertise(name: String) {
        Nsd.unpublish(normalizeName(name))
    }

    private fun normalizeName(raw: String): String {
        var clean = Normalizer.normalize(raw, Normalizer.Form.NFD)
            .replace(Regex("\\p{M}+"), "")
            .replace(Regex("[^A-Za-z0-9 ()._-]"), "_")
            .trim()
        if (clean.isEmpty()) clean = "SRT"
        if (!clean.contains('(') || !clean.contains(')')) clean = "$clean (SRT)"
        return if (clean.length > 60) clean.take(56) + "SRT)" else clean
    }

    // ------------------------------------------------------ descubrimiento --

    fun findCreate(extraIps: String): Long {
        // SRT no consulta servidores de descubrimiento: el anuncio va por
        // DNS-SD. Se acepta el argumento para no cambiar la interfaz del monitor.
        Nsd.startDiscovery()
        return 1L
    }

    fun findSources(handle: Long, timeoutMs: Int): Array<String>? {
        Nsd.startDiscovery()
        return Nsd.snapshot(timeoutMs)
    }

    fun findDestroy(handle: Long) {
        // El descubrimiento es compartido por monitor y router.
    }

    fun attach(context: Context) {
        Nsd.attach(context.applicationContext)
    }

    private object Nsd {

        private var manager: NsdManager? = null

        @Volatile
        private var discovering = false

        private val registrations = ConcurrentHashMap<String, NsdManager.RegistrationListener>()

        private val services = LinkedHashMap<String, String>()

        private val lock = Object()
        private val resolving = HashSet<String>()

        fun attach(context: Context) {
            if (manager == null) {
                manager = context.getSystemService(Context.NSD_SERVICE) as? NsdManager
            }
        }

        fun publish(name: String, port: Int) {
            val nsd = manager ?: return
            unpublish(name)
            val info = NsdServiceInfo().apply {
                serviceName = name
                serviceType = SERVICE_TYPE
                setPort(port)
            }
            val listener = object : NsdManager.RegistrationListener {
                override fun onServiceRegistered(registered: NsdServiceInfo) {
                    Log.i(TAG, "Anunciada «${registered.serviceName}» en $port/$SERVICE_TYPE")
                }

                override fun onRegistrationFailed(info: NsdServiceInfo, errorCode: Int) {
                    Log.w(TAG, "No se pudo anunciar «$name»: $errorCode")
                }

                override fun onServiceUnregistered(info: NsdServiceInfo) = Unit

                override fun onUnregistrationFailed(info: NsdServiceInfo, errorCode: Int) = Unit
            }
            registrations[name] = listener
            runCatching { nsd.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener) }
                .onFailure { Log.w(TAG, "registerService falló: ${it.message}") }
        }

        fun unpublish(name: String) {
            val nsd = manager ?: return
            val listener = registrations.remove(name) ?: return
            runCatching { nsd.unregisterService(listener) }
        }

        fun startDiscovery() {
            val nsd = manager ?: return
            if (discovering) return
            discovering = true
            val listener = object : NsdManager.DiscoveryListener {
                override fun onDiscoveryStarted(serviceType: String) {
                    Log.i(TAG, "Buscando fuentes SRT")
                }

                override fun onServiceFound(info: NsdServiceInfo) {
                    resolve(info)
                }

                override fun onServiceLost(info: NsdServiceInfo) {
                    synchronized(lock) {
                        services.remove(info.serviceName)
                        lock.notifyAll()
                    }
                }

                override fun onDiscoveryStopped(serviceType: String) {
                    discovering = false
                }

                override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                    discovering = false
                    Log.w(TAG, "Descubrimiento falló: $errorCode")
                }

                override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {
                    discovering = false
                }
            }
            runCatching { nsd.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener) }
                .onFailure {
                    discovering = false
                    Log.w(TAG, "discoverServices falló: ${it.message}")
                }
        }

        private fun resolve(info: NsdServiceInfo) {
            val nsd = manager ?: return
            val key = info.serviceName ?: return
            synchronized(resolving) {
                if (!resolving.add(key)) return
            }
            @Suppress("DEPRECATION")
            nsd.resolveService(info, object : NsdManager.ResolveListener {
                override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                    synchronized(resolving) { resolving.remove(key) }
                }

                override fun onServiceResolved(resolved: NsdServiceInfo) {
                    synchronized(resolving) { resolving.remove(key) }
                    val host = resolved.host?.hostAddress ?: return
                    // Un receptor se conecta como caller; el emisor escucha.
                    val address = "srt://$host:${resolved.port}?mode=caller"
                    synchronized(lock) {
                        services[resolved.serviceName ?: key] = address
                        lock.notifyAll()
                    }
                }
            })
        }

        fun snapshot(timeoutMs: Int): Array<String>? {
            val deadline = System.currentTimeMillis() + timeoutMs
            synchronized(lock) {
                while (services.isEmpty()) {
                    val left = deadline - System.currentTimeMillis()
                    if (left <= 0) break
                    runCatching { lock.wait(left) }
                }
                return services.map { (name, url) -> "$name\t$url" }.toTypedArray()
            }
        }
    }
}
