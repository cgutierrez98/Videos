# Videos

Reproductor y biblioteca local de video para Android con diseño editorial oscuro de alto contraste (`#111112` obsidian, `#1A1D19` dark olive-charcoal, `#D2FF00` electric lime y tipografía monoespaciada para telemetría) y motor dual **MediaPlayer nativo + LibVLC**.

## Funciones principales

### Biblioteca editorial
- **Hero Card `CONTINUAR VIENDO`**: reanuda el último video en progreso con un toque o descarta el progreso.
- **Vistas y ordenación**: cuadrícula / lista con transición suave en miniaturas, orden por nombre, más reciente, duración o tamaño.
- **Búsqueda ampliada**: filtra por título, carpeta y formato (`MP4`, `MKV`, `AVI`, etc.).
- **Listas de reproducción personalizadas**: creación, renombrado, eliminación, adición múltiple y avance automático.
- **Selección múltiple**: acciones por lotes para añadir a lista, favoritos, compartir, ocultar o eliminar.
- **Carpeta privada**: protección mediante biometría/credencial del dispositivo o PIN de 4 dígitos con bloqueo automático al salir de la app y sin registrar historial.
- **Telemetría de almacenamiento**: desglose porcentual por carpetas, filtro rápido de videos pesados (`>100 MB`) y detector de posibles duplicados.
- **Copia de seguridad `.json`**: exporta e importa listas, favoritos, marcadores, historial de streams y ajustes mediante el selector de archivos del sistema (SAF).
- **Tema claro / oscuro / sistema** con contraste adaptado en ambos modos.

### Reproductor Pro
- **Doble motor**: `VideoView` nativo con cambio automático a **LibVLC 3.6.5** para formatos avanzados (`.mkv`, `.avi`, `.ts`, `.flv`, `.wmv`, `.m3u8`, etc.).
- **Streams de red**: reproducción directa de enlaces `HTTP`, `HTTPS`, `RTSP` y `HLS (.m3u8)` con historial reciente.
- **Gestos avanzados**:
  - Doble toque para avanzar/retroceder según el intervalo configurado (`5`, `10`, `15` o `30 s`).
  - Deslizamiento vertical para brillo y volumen (intercambiables en Ajustes).
  - **Mantener pulsado para `2x`** temporal (`Hold to 2x`).
  - **Pinch-to-Zoom (`1.0x`–`3.0x`) y paneo**.
- **Vista previa en `SeekBar`**: miniatura flotante y marca de tiempo monoespaciada al arrastrar la barra.
- **Audio avanzado**: ecualizador de 5 bandas con presets, **amplificador de volumen (`100%`–`200%`)**, sincronización de audio/subtítulos (`±50 ms`) y audio en segundo plano con notificación multimedia.
- **PiP interactivo**: controles `RemoteAction` en la ventana Picture-in-Picture y opción de entrada automática al salir.
- **Extras**: **Chromecast** vía LibVLC, marcadores personales por marca de tiempo, bucle simple y **bucle A-B**, temporizador de apagado, subtítulos externos (`.srt`/`.vtt`), captura de fotogramas y bloqueo de controles.

## Requisitos técnicos

- **Android**: `minSdk 36` (Android 16) · `targetSdk 37` · `compileSdk 37`
- **Arquitectura ABI**: `arm64-v8a` (configurada en `app/build.gradle.kts` para reducir el tamaño del APK con LibVLC)
- **JDK**: Java 17
- **Dependencias principales**:
  - `androidx.appcompat:appcompat:1.6.1`
  - `androidx.core:core-ktx:1.10.1`
  - `com.google.android.material:material:1.10.0`
  - `org.videolan.android:libvlc-all:3.6.5`

## Estructura del código (`app/src/main/java/com/carlos/videos/`)

| Paquete | Clases | Responsabilidad |
|---|---|---|
| `ui/theme/` | `Color.kt`, `Type.kt`, `Theme.kt` | Tema editorial **Jetpack Compose + Material 3** (`VideosTheme`). |
| `ui/library/` | `MainActivity.kt`, `LibraryScreen.kt`, `LibraryUiState.kt`, `LibraryDialogs.kt` | Biblioteca en **Kotlin + Compose**, animaciones, *Hero Card* y diálogos Material. |
| `ui/player/` | `VideoActivity.kt`, `PlayerScreen.kt`, `PlayerUiState.kt`, `PlayerDialogs.kt` | Reproductor dual en **Kotlin + Compose**, overlays unificados, *scrubber* con vista previa, PiP y Cast. |
| `player/` | `PlaybackEngine.kt`, `NativePlaybackEngine.kt`, `VlcPlaybackEngine.kt`, `PlayerGestureController.kt`, `AudioEqualizerController.kt`, `VolumeBoostController.kt`, `CastController.kt`, `BackgroundAudioService.kt` | Patrón Strategy del motor de reproducción, gestos, audio avanzado, Chromecast y servicio en segundo plano. |
| `media/` | `ThumbnailLoader.kt`, `SeekPreviewLoader.kt`, `FrameCaptureHelper.kt` | Miniaturas de biblioteca, vista previa al arrastrar y captura de fotogramas. |
| `data/` | `VideoItem.kt`, `VideoRepository.kt`, `LibraryPreferences.kt`, `PlaylistStore.kt`, `BookmarkAndStreamStore.kt`, `JsonBackupCodec.kt`, `LibraryFilterEngine.kt`, `StorageTelemetryAnalyzer.kt`, `GitHubUpdateChecker.kt` | Consultas `MediaStore`, persistencia, filtrado puro (State + Strategy), respaldo JSON, telemetría y actualizaciones. |
| `security/` | `PrivateVaultAuth.kt` | Autenticación biométrica y gestión del PIN de la carpeta privada. |
| `util/` | `VideoDurationFormatter.kt`, `SystemBarInsets.kt` | Utilidades compartidas de formato e insets de sistema. |

## Privacidad y copias de seguridad

- Los archivos de preferencias locales (`video_library.xml`, que contienen el hash del PIN privado y las rutas ocultas) están **excluidos** de `backup_rules.xml` y `data_extraction_rules.xml` para que no se suban al backup en la nube.
- El usuario controla manualmente sus copias de seguridad desde **Ajustes → Copia de seguridad (`.json`)**.

## Actualizaciones y GitHub Releases

El proyecto incluye un sistema de comprobación de actualizaciones en **Ajustes → Actualizaciones** ([`GitHubUpdateChecker.kt`](app/src/main/java/com/carlos/videos/data/GitHubUpdateChecker.kt)) y un flujo de CI/CD en [`.github/workflows/release.yml`](.github/workflows/release.yml):

1. Antes de publicar, cambia `REPO_OWNER` (y `REPO_NAME` si aplica) en `app/src/main/java/com/carlos/videos/data/GitHubUpdateChecker.kt`.
2. (Opcional, recomendado para APKs de producción) Añade estos *Secrets* en GitHub (**Settings → Secrets and variables → Actions**):
   - `KEYSTORE_BASE64`
   - `KEYSTORE_PASSWORD`
   - `KEY_ALIAS`
   - `KEY_PASSWORD`
   Si no están configurados, la Action genera y adjunta automáticamente el APK de depuración (`debug`) como *fallback*.
3. Para publicar una nueva versión:
   ```bash
   git tag v1.0.1
   git push origin v1.0.1
   ```
   La Action ejecuta los tests unitarios (`testDebugUnitTest`), compila el APK y crea la *Release* con el `.apk` adjunto y notas autogeneradas.

## Compilación

Abre el proyecto en Android Studio y compila/ejecuta la variante deseada desde un dispositivo o emulador `arm64-v8a` con API 36+.

## Licencia

Distribuido bajo licencia [MIT](LICENSE).
