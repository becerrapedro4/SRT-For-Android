# SRT For Android

Suite de herramientas **SRT** para Android con launcher propio. Convierte el
teléfono o la tablet en un emisor SRT (cámara, pantalla, archivos multimedia,
cámara USB, micrófono y audio del sistema), trae un monitor SRT con
herramientas de campo (guías, medidor de nivel, estadísticas del enlace, modo
proxy y vista limpia a pantalla completa) y un router que reemite cualquier
flujo SRT en su propia dirección.

El acento de la interfaz es naranja. Todo el transporte usa **SRT**
([Haivision/srt](https://github.com/Haivision/srt)): el vídeo H.264 y el audio
AAC se codifican con MediaCodec, viajan en MPEG-TS sobre SRT y se pueden recibir
en VLC, FFmpeg, OBS con salida SRT, un decodificador de hardware o en esta misma
app.

## Contenido del repositorio

* `android/srt/`: la app Android (Kotlin + Compose, puente JNI con SRT).
* `android/srt/src/main/cpp/srt/`: código fuente de libsrt 1.5.4 (MPL-2.0),
  vendorizado y compilado por CMake con el NDK.
* `android/srt/src/main/cpp/srt_bridge.cpp`: puente nativo. Multiplexa y
  demultiplexa MPEG-TS y mueve las unidades de acceso por el socket SRT.
* `web/`: página de descarga.
* `deploy/`: Worker de Cloudflare que sirve la página.

## Cómo funciona

* **Emisión**: la fuente entrega RGBA y PCM. `SrtSender` los codifica con
  MediaCodec (H.264 y AAC-LC) y el puente nativo los mete en MPEG-TS y los envía
  por SRT. La dirección por defecto es
  `srt://0.0.0.0:9000?mode=listener&latency=120` y se cambia en **Red SRT**.
  Están soportados `mode=listener`, `mode=caller`, `latency`, `passphrase`
  (sólo si se compila SRT con cifrado) y `streamid`.
* **Recepción**: el monitor abre un socket SRT (`mode=caller`), el puente
  demultiplexa el TS y `MediaCodec` decodifica H.264 y AAC. Las estadísticas
  (fps, Mb/s, RTT y pérdida de paquetes) salen de `srt_bstats`.
* **Descubrimiento**: SRT no trae descubrimiento. Las instancias de la app se
  anuncian entre sí por DNS-SD (`_srt._udp`); para equipos que no se anuncian se
  agrega la dirección `srt://IP:PUERTO?mode=caller` a mano.
* **Router**: decodifica el flujo de entrada y lo recodifica en su propia salida
  SRT, con su puerto y su nombre.

## Requisitos para compilar

* JDK 17.
* Android SDK (compileSdk/targetSdk 34) y NDK r27 con CMake 3.22.1.
* No hay dependencias propietarias: SRT viaja en el repositorio y se compila con
  `ENABLE_ENCRYPTION=OFF`, así que no hace falta OpenSSL.

## Compilar

```shell
cd android
./gradlew :srt:assembleRelease      # APK
./gradlew :srt:bundleRelease        # AAB para Google Play
```

El APK queda en `android/srt/build/outputs/apk/release/srt-release.apk`.
La versión publicada se firma con la clave de depuración; para Google Play hay
que crear un keystore de release y configurar la firma.

## Licencia

Código propio bajo licencia MIT (ver [LICENSE](LICENSE)). Las dependencias
mantienen sus licencias:

* **SRT** (libsrt 1.5.4): Mozilla Public License 2.0, ver
  `android/srt/src/main/cpp/srt/LICENSE`.
* AndroidX, CameraX y Compose: Apache License 2.0.
* **UVCAndroid 1.0.13** (`android/srt/libs/UVCAndroid-1.0.13-feedwatch.aar`):
  captura UVC a través de libuvc (Apache License 2.0; incluye libuvc BSD,
  libjpeg-turbo y libyuv BSD, y libusb 1.0 bajo LGPL 2.1).

SRT es un proyecto open source de Haivision. Este proyecto no está afiliado ni
respaldado por Haivision.
