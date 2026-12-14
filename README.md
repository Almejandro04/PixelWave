# PixelWave · Midnight Records

Aplicación Android nativa (Kotlin y Views) para controlar un reproductor de música mediante controles táctiles y sensores, con Suco, un ratón DJ animado.

## Características

- Conexión automática con sesiones multimedia compatibles de Android después de conceder el acceso a notificaciones.
- Reproducción/pausa, pista anterior y siguiente; búsqueda de reproductor al volver a la app.
- Gestos de inclinación, proximidad o luz; calibración e inversión desde Ajustes.
- Escenario de pantalla completa, información de la canción y controles integrados.
- Suco camina hasta el botón, lo pulsa, regresa y baila o descansa según la reproducción. En conexión y espera se queda sentado con respiración suave.
- Modo demo sin audio y opción de reducir movimiento.

## Compilar

Requisitos: Android Studio con Android Gradle Plugin 9.5.3, Gradle Wrapper 9.6.0, SDK Platform 37 y JDK compatible (probado con JBR 25). Android 9 (API 28) como mínimo.

1. Clonar este repositorio y abrirlo en Android Studio.
2. Sincronizar Gradle e instalar los componentes SDK requeridos.
3. Conectar un dispositivo o iniciar un emulador y pulsar Run.

Desde PowerShell:

```powershell
.\gradlew.bat assembleDebug testDebugUnitTest lintDebug
```

APK de depuración: `app/build/outputs/apk/debug/app-debug.apk`.

## Uso y privacidad

Concede manualmente acceso a notificaciones, abre un reproductor compatible y vuelve a PixelWave. La app usa MediaSession para consultar la sesión activa y enviar controles; no inspecciona ni almacena el contenido de notificaciones. No incluye streaming propio ni acceso a red. Los gestos se pueden desactivar o calibrar en Ajustes. Los reproductores y los sensores pueden presentar diferencias según el modelo de teléfono.

## Versión 0.2.4

65 pruebas unitarias superadas sin fallos; lint sin errores. Animaciones revisadas en el emulador. APK instalado y abierto en Samsung Galaxy S23+ y Realme 7 (14 de diciembre de 2026). El usuario confirmó la versión para entrega. Los sensores conservan el código previamente validado en los dos teléfonos; no se registra una nueva medición exhaustiva de cada gesto en esta versión.

Las fuentes DM Sans y Pixelify Sans incluyen sus licencias OFL en app/src/main/assets/licenses.
