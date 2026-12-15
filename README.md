# PixelWave · Midnight Records

Aplicación Android nativa (Kotlin y Views) para controlar un reproductor de música mediante controles táctiles y sensores, con Suco, un ratón DJ en pixel art.

## Características

- Ícono adaptativo pixel-art y sprites definidos de Suco, junto con tema oscuro integrado.
- Conexión automática con sesiones multimedia compatibles de Android mediante acceso directo a la ficha de notificaciones de PixelWave.
- Reproducción/pausa, pista anterior y siguiente; salida directa del modo demo hacia la conexión de reproductores en todo momento.
- Gestos de inclinación, proximidad o luz ambiental (activados por defecto, con indicador y calibración directa en el reproductor) y persistencia de ajustes.
- Escenario Midnight Records proporcional 1:1 sin estiramiento, tarjeta Now Playing con barra de progreso y monitor de sensores en vivo en Ajustes.
- Suco camina hasta el botón, lo pulsa, regresa y baila o descansa según la reproducción. En conexión y espera se queda sentado con respiración suave.
- Modo demo sin audio con progreso visual simulado y opción de reducir movimiento.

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

Concede acceso a notificaciones para PixelWave en Ajustes de Android y regresa a la app para detectar tu reproductor. La app usa MediaSession para consultar la sesión activa y enviar controles; no inspecciona ni almacena el contenido de notificaciones. No incluye streaming propio ni acceso a red. Los gestos se pueden pausar, calibrar o invertir desde el reproductor o Ajustes. Los reproductores y los sensores pueden presentar diferencias según el modelo de teléfono.

## Versión 0.3.0

Rediseño integral UX/UI y pixel-art con tema oscuro unificado, ícono adaptativo, escenario proporcional 1:1, acceso rápido desde el reproductor para salir del modo demo o calibrar, persistencia de preferencias y monitor de sensores en tiempo real en Ajustes. Verificado con pruebas unitarias, `lintDebug` y capturas reales en emulador `Medium_Phone` (incluyendo escala tipográfica `1.3x`).

Las fuentes DM Sans y Pixelify Sans incluyen sus licencias OFL en app/src/main/assets/licenses.
