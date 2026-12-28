# Mochi Tube

YouTube para Android **sin anuncios y con SponsorBlock**, con una interfaz pensada para el teléfono.

- Sin anuncios, y salta solo los patrocinios, intros y recordatorios marcados en [SponsorBlock](https://sponsor.ajay.app).
- Reproducción en segundo plano y con la pantalla apagada, con controles en la notificación y en la pantalla de bloqueo.
- Inicio, Shorts, Suscripciones, Buscar, listas, canales, directos y capítulos.
- Calidad hasta 4K/60, velocidad, subtítulos, audio original o doblado, Me gusta y No me gusta (Return YouTube Dislike).
- Vertical y horizontal, con mini reproductor y pantalla completa.
- Se vincula a tu cuenta con un código en `yt.be/activate`, como en una tele: la app nunca ve tu contraseña.
- Se actualiza sola desde las releases de este repositorio.

## Instalar

1. Baja el APK de la [última release](../../releases/latest).
2. Ábrelo en el teléfono y permite «instalar apps desconocidas» si Android lo pide.
3. Las actualizaciones siguientes las avisa la misma app (Ajustes › Acerca de).

Requiere Android 8.0 o más nuevo.

## Cómo está hecha

- Kotlin + Jetpack Compose. El reproductor es Media3 (ExoPlayer).
- Por dentro usa el motor de [SmartTube](https://github.com/yuliskov/SmartTube) (MediaServiceCore y SharedModules, de
  yuliskov). `nucleo/fuentes.sh` lo baja en commits fijos y `nucleo/` lo compila como módulos; no se guarda en el repo.
- `app/src/main/java/com/mochi/tube/data/Yt.kt` es la única puerta al motor.

### Compilar

```sh
./nucleo/fuentes.sh          # baja el motor de SmartTube
gradle :app:assembleRelease  # Gradle 9.9.1, JDK 21, Android SDK 35
```

### Versiones

- `main` → release oficial (`v<versión>-b<compilación>`), la que reciben todos.
- `desarrollo` → prerelease `prueba-…`, solo para quien activa «Versiones de prueba» en la app.
- Cada noche un workflow revisa si cambió el motor de SmartTube y, si cambió, lo actualiza y compila.

## Créditos

- Motor: [SmartTube](https://github.com/yuliskov/SmartTube), de yuliskov (licencia MIT).
- Lector del formato nuevo de YouTube (`sabr/`): el de SmartTube, sobre el módulo DASH de ExoPlayer (Apache 2.0), pasado a Media3.
- Diseño basado en [Mochy Music](https://github.com/realidkroo/mochy-music), de realidkroo: se tomó el aspecto, los
  gestos y las animaciones, no su código.
- [SponsorBlock](https://sponsor.ajay.app) y [Return YouTube Dislike](https://returnyoutubedislike.com).
- [Media3 ExoPlayer](https://developer.android.com/media/media3), de Google (Apache 2.0).

Mochi Tube no está afiliada a YouTube ni a Google.
