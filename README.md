# PixelWave · Midnight Records

Aplicación Android nativa (Kotlin y Views) para controlar un reproductor de música mediante controles táctiles y sensores, con Suco, un ratón DJ en pixel art.

![Pantallas de PixelWave: inicio, reproducción, inclinación a la derecha y sensor cubierto](docs/capturas.png)

*Inicio, reproducción, inclinar para cambiar de pista y tapar el sensor para pausar.*

## Características

- **Inclinar cambia de pista.** Suco camina hacia la flecha mientras inclinas el teléfono; al llegar (30°) cambia la canción. Funciona con el teléfono plano o en alto, sin calibrar.
- **Tapar el sensor reproduce o pausa.** La tienda se oscurece mientras la mano cubre el sensor y la acción ocurre al retirarla.
- **La escena muestra el estado.** Luz tenue sin música, media luz en pausa, luz completa y Suco bailando al reproducir.
- Botones de anterior, reproducir/pausar y siguiente, más barra de avance, para usar la app sin gestos.
- Detección automática de Spotify, YouTube Music y otros reproductores compatibles con MediaSession.
- Demo sin sonido, reducción de movimiento y lecturas de los sensores en vivo en Ajustes.

### Sensores

| Sensor de Android | Uso en PixelWave |
|---|---|
| `TYPE_GAME_ROTATION_VECTOR` (fusiona giroscopio y acelerómetro) | Medir la inclinación lateral y cambiar de pista |
| `TYPE_PROXIMITY` | Control por gestos: pasar la mano para reproducir o pausar |
| `TYPE_LIGHT` | Alternativa a la proximidad, elegible en Ajustes |

Si falta el vector de rotación de juego se usa `TYPE_ROTATION_VECTOR`. Los sensores solo se registran con el reproductor o el monitor a la vista, y se liberan en `onPause`.

## Instalar

Requiere Android 9 o superior.

1. Descarga `PixelWave-v0.3.0.apk` desde [Releases](https://github.com/Almejandro04/PixelWave/releases) y ábrelo en el teléfono.
2. Si ya tenías la 0.2.4, desinstálala antes: cada APK de depuración se firmó en un equipo distinto y Android no permite actualizar entre firmas diferentes.
3. Abre PixelWave, pulsa **Dar acceso**, activa PixelWave en la lista y vuelve atrás.
4. Reproduce una canción en tu app de música. Para probar sin música, pulsa **Probar sin música**.

En Android 13 o superior, el sistema puede bloquear el paso 3 si el APK no se instaló desde una tienda. En ese caso abre la información de la app, menú ⋮, **Permitir ajustes restringidos**, y repite el paso.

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

## Organización del código

Paquete `ec.pixelwave.spike`, en `app/src/main/java`:

| Ruta | Contenido |
|---|---|
| `MainActivity.kt` | Pantallas, ciclo de vida, registro de sensores y sesión multimedia |
| `gesture/` | Detectores de inclinación, proximidad y luz, sin dependencias de Android |
| `media/` | Elección del reproductor y confirmación de cada orden |
| `ui/StageView.kt`, `ui/StageModel.kt` | Dibujo de la escena y reglas de Suco (pose, posición, luz) |
| `ui/Kit.kt` | Paleta, textos, botones e interruptores comunes |

Las pruebas unitarias de `app/src/test` cubren los detectores, el control multimedia y las reglas de la escena.

## Uso y privacidad

Concede acceso a notificaciones para PixelWave en Ajustes de Android y regresa a la app para detectar tu reproductor. La app usa MediaSession para consultar la sesión activa y enviar controles; no inspecciona ni almacena el contenido de notificaciones. No incluye streaming propio ni acceso a red. Los gestos se apagan desde el reproductor; en Ajustes se invierten o se centran en otra postura. Los reproductores y los sensores pueden presentar diferencias según el modelo de teléfono.

## Versión 0.3.0

Corrige el cierre al abrir en Android 15 y anteriores. Escena y Suco comparten la misma rejilla de píxeles y una paleta menos saturada, los controles salen de la ilustración y los gestos responden en vivo. Icono nuevo con la cara de Suco.

Verificado con 69 pruebas unitarias y `lintDebug` sin errores. En un Xiaomi con Android 15 se comprobaron la apertura, los botones en la demo y los ajustes. El control de YouTube Music con gestos se probó en emulador con sensores simulados; falta comprobar los gestos a mano en teléfonos reales.

Las fuentes DM Sans y Pixelify Sans incluyen sus licencias OFL en app/src/main/assets/licenses.
