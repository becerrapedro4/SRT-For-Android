package com.srtapp.camera

import android.app.Application
import com.srtapp.camera.srt.SrtConfig

/** Deja la dirección de salida SRT disponible para todas las fuentes. */
class SrtApp : Application() {
    override fun onCreate() {
        super.onCreate()
        SrtConfig.attach(this)
    }
}
