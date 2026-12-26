package com.srtapp.camera

import android.app.Application
import com.srtapp.camera.srt.SrtConfig
import com.srtapp.camera.srt.SrtNative

/** Deja el contexto disponible para el anuncio DNS-SD y la salida SRT. */
class SrtApp : Application() {
    override fun onCreate() {
        super.onCreate()
        SrtNative.attach(this)
        SrtConfig.attach(this)
    }
}
