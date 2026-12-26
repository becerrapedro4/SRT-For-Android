# Puente JNI de SRT: libsrt_app.so resuelve los métodos por nombre de símbolo
# (Java_com_srtapp_camera_srt_SrtNative_*), así que la clase y sus métodos no
# pueden renombrarse.
-keep class com.srtapp.camera.srt.SrtNative { *; }
-keepclassmembers class * {
    native <methods>;
}
