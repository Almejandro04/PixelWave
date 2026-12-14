package ec.pixelwave.spike

import android.app.Activity
import android.app.AlertDialog
import android.app.NotificationManager
import android.animation.ObjectAnimator
import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.StateListDrawable
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import ec.pixelwave.spike.gesture.LightCoverState
import ec.pixelwave.spike.gesture.PalmGestureProfile
import ec.pixelwave.spike.gesture.TiltDirection
import ec.pixelwave.spike.media.CommandStatus
import ec.pixelwave.spike.media.AutoSessionCandidate
import ec.pixelwave.spike.media.AutoSessionChoice
import ec.pixelwave.spike.media.MediaSessionAutoSelector
import ec.pixelwave.spike.media.MediaCommand
import ec.pixelwave.spike.media.MediaCommandTracker
import ec.pixelwave.spike.media.SessionPlaybackKind
import ec.pixelwave.spike.ui.SucoSpriteView
import ec.pixelwave.spike.ui.StageGeometry

class MainActivity : Activity() {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val proximityDetector = PalmGestureProfile.proximity()
    private val lightDetector = PalmGestureProfile.light()
    private val tiltDetector = PalmGestureProfile.tilt()
    private val commandTracker = MediaCommandTracker(timeoutMillis = COMMAND_TIMEOUT_MS)
    private val rotationMatrix = FloatArray(9)
    private val orientationValues = FloatArray(3)

    private lateinit var modeButton: Button
    private lateinit var sessionButton: Button
    private lateinit var gestureButton: Button
    private lateinit var sensorMethodButton: Button
    private lateinit var calibrateButton: Button
    private lateinit var invertTiltButton: Button
    private lateinit var previousButton: Button
    private lateinit var playPauseButton: Button
    private lateinit var nextButton: Button
    private lateinit var modeText: TextView
    private lateinit var permissionText: TextView
    private lateinit var sessionText: TextView
    private lateinit var playbackText: TextView
    private lateinit var commandText: TextView
    private lateinit var sensorInfoText: TextView
    private lateinit var proximityText: TextView
    private lateinit var lightText: TextView
    private lateinit var tiltText: TextView
    private lateinit var screenHost: FrameLayout
    private lateinit var albumTitleText: TextView
    private lateinit var albumArtistText: TextView
    private lateinit var albumModeText: TextView
    private lateinit var albumCover: ImageView
    private lateinit var progressBar: ProgressBar
    private lateinit var progressTimeText: TextView
    private lateinit var artworkControls: FrameLayout
    private lateinit var artworkImage: ImageView
    private lateinit var ambientRain: View
    private lateinit var ambientLamp: View
    private lateinit var ambientVinyl: View
    private lateinit var centerGlyphButton: ArtworkButton
    private lateinit var sourceStatusText: TextView
    private lateinit var settingsSessionButton: Button
    private lateinit var sensorManager: SensorManager
    private lateinit var mediaSessionManager: MediaSessionManager
    private lateinit var notificationManager: NotificationManager

    private var demoMode = true
    private var demoExplicitlyChosen = false
    private var gesturesEnabled = false
    private var playPauseGestureMethod = PlayPauseGestureMethod.PROXIMITY
    private var invertTiltDirection = false
    private var selectedController: MediaController? = null
    private var selectedCallback: MediaController.Callback? = null
    private var selectedCallbackGeneration = 0L
    private var activeSessionsCallback: MediaSessionManager.OnActiveSessionsChangedListener? = null
    private var activeSessionsGeneration = 0L
    private var activeSessionCount = 0
    private var playbackState: PlaybackState? = null
    private var metadata: MediaMetadata? = null
    private var demoTrackIndex = 0
    private var demoPlaying = false
    private var currentScreen = Screen.PLAYER
    private var ambientAnimationsEnabled = true
    private var reduceMotion = false
    private var ambientAnimators = emptyList<ObjectAnimator>()
    private var mascotView: View? = null
    private var playerMascot: SucoSpriteView? = null
    private var spriteAtlasBitmap: Bitmap? = null
    private var ambientVinylWasPlaying = false
    private var sessionUnavailableMessage: String? = null
    private var connectReturnScreen: Screen? = null
    private var systemBackCallback: Any? = null
    private var sessionRetryCount = 0
    private var ambiguitySignature: String? = null
    private var sessionPickerDialog: AlertDialog? = null
    private val progressTick = object : Runnable {
        override fun run() = updateProgressUi()
    }
    private val sessionDiscoveryRetry = object : Runnable {
        override fun run() {
            if (!resumed || demoMode || selectedController != null || !hasNotificationAccess()) return
            refreshSessions()
            scheduleSessionDiscoveryRetry()
        }
    }
    private var proximitySensor: Sensor? = null
    private var lightSensor: Sensor? = null
    private var rotationSensor: Sensor? = null
    private var sensorsRegistered = false
    private var rotationSensorRegistered = false
    private var resumed = false
    private var proximityGestureCount = 0
    private var lightGestureCount = 0
    private var leftTiltCount = 0
    private var rightTiltCount = 0
    private var proximityStatus = "Esperando lectura FAR/NEAR."
    private var lightStatus = "Esperando ambiente suficientemente iluminado."
    private var tiltStatus = "Neutral sin calibrar."
    private var latestProximityValue: Float? = null
    private var latestProximityMaxRange: Float? = null
    private var latestLux: Float? = null
    private var latestRollDegrees: Float? = null
    private var lastProximityUiUpdate: Long? = null
    private var lastLightUiUpdate: Long? = null
    private var lastTiltUiUpdate: Long? = null
    private var lastTiltLogAt: Long? = null
    private var scheduledLightCoverStartMillis: Long? = null
    private var scheduledLightCooldownDeadlineMillis: Long? = null

    private val permissionComponent by lazy {
        ComponentName(this, PixelWaveNotificationListener::class.java)
    }

    private val lightCoverageTimeout = Runnable {
        scheduledLightCoverStartMillis = null
        advanceLightTime()
    }

    private val lightCooldownRefresh = Runnable {
        scheduledLightCooldownDeadlineMillis = null
        advanceLightTime()
    }

    private val listenerConnection: (Boolean) -> Unit = { connected ->
        runOnUiThread {
            val accessGranted = hasNotificationAccess()
            permissionText.text = notificationAccessDescription(accessGranted, connected)
            if (!accessGranted && !demoMode) {
                unregisterActiveSessionsListener()
                showUnavailableSession(
                    "Permiso revocado; selecciona una sesión después de concederlo.",
                    "Comando desconocido: permiso revocado."
                )

            }
            if (connected && !demoMode && resumed) {
                beginSessionDiscovery(resetRetries = true)
            }
        }
    }

    private val sensorListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            if (!resumed || !gesturesEnabled || currentScreen != Screen.PLAYER) return
            val timestampMillis = event.timestamp / 1_000_000L
            when (event.sensor.type) {
                Sensor.TYPE_PROXIMITY -> if (
                    playPauseGestureMethod == PlayPauseGestureMethod.PROXIMITY
                ) handleProximity(event, timestampMillis)
                Sensor.TYPE_LIGHT -> if (playPauseGestureMethod == PlayPauseGestureMethod.LIGHT) {
                    handleLight(event, timestampMillis)
                }
                Sensor.TYPE_GAME_ROTATION_VECTOR, Sensor.TYPE_ROTATION_VECTOR ->
                    if (event.sensor.type == rotationSensor?.type) {
                        handleRotation(event, timestampMillis)
                    }
            }
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    private val timeoutTick = object : Runnable {
        override fun run() {
            when (commandTracker.checkTimeout(SystemClock.elapsedRealtime())) {
                CommandStatus.UNKNOWN -> {
                    commandText.text = timeoutDescription()
                    mainHandler.removeCallbacks(this)
                }
                CommandStatus.SENT -> mainHandler.postDelayed(this, 100L)
                else -> mainHandler.removeCallbacks(this)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        mediaSessionManager = getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
        notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        proximitySensor = sensorManager.getDefaultSensor(Sensor.TYPE_PROXIMITY)
        lightSensor = sensorManager.getDefaultSensor(Sensor.TYPE_LIGHT)
        rotationSensor = sensorManager.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
            ?: sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        val preferences = getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
        demoExplicitlyChosen = preferences.getBoolean(PREFERENCE_DEMO_EXPLICIT, false)
        demoMode = demoExplicitlyChosen
        currentScreen = when {
            demoMode -> Screen.PLAYER
            hasNotificationAccess() -> Screen.NO_SESSION
            else -> Screen.CONNECT
        }
        if (savedInstanceState != null) {
            demoExplicitlyChosen = savedInstanceState.getBoolean(
                STATE_DEMO_EXPLICIT,
                demoExplicitlyChosen
            )
            demoMode = demoExplicitlyChosen
            val savedMethod = savedInstanceState.getString(STATE_GESTURE_METHOD)
            playPauseGestureMethod = PlayPauseGestureMethod.values()
                .firstOrNull { it.name == savedMethod } ?: PlayPauseGestureMethod.PROXIMITY
            invertTiltDirection = savedInstanceState.getBoolean(STATE_INVERT_TILT, false)
            ambientAnimationsEnabled = savedInstanceState.getBoolean(STATE_AMBIENT, true)
            reduceMotion = savedInstanceState.getBoolean(STATE_REDUCE_MOTION, false)
            currentScreen = if (demoMode) {
                val savedScreen = savedInstanceState.getString(STATE_SCREEN)
                Screen.values().firstOrNull { it.name == savedScreen } ?: Screen.PLAYER
            } else {
                val savedScreen = savedInstanceState.getString(STATE_SCREEN)
                val savedDestination = Screen.values().firstOrNull { it.name == savedScreen }
                if (!hasNotificationAccess()) Screen.CONNECT
                else if (savedDestination == Screen.SETTINGS || savedDestination == Screen.GUIDE) savedDestination
                else Screen.NO_SESSION
            }
            gesturesEnabled = false
        }
        buildScreen()
        renderMode()
        renderSensors()
        renderStatus()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean(STATE_DEMO_EXPLICIT, demoExplicitlyChosen)
        outState.putString(STATE_GESTURE_METHOD, playPauseGestureMethod.name)
        outState.putBoolean(STATE_INVERT_TILT, invertTiltDirection)
        outState.putBoolean(STATE_AMBIENT, ambientAnimationsEnabled)
        outState.putBoolean(STATE_REDUCE_MOTION, reduceMotion)
        outState.putString(STATE_SCREEN, currentScreen.name)
        super.onSaveInstanceState(outState)
    }

    override fun onResume() {
        super.onResume()
        resumed = true
        startAmbientAnimations()
        updateMascotMotionPreferences()
        (mascotView as? SucoSpriteView)?.setAnimationActive(true)
        PixelWaveNotificationListener.addConnectionListener(listenerConnection)
        updatePermissionStatus()
        if (demoMode && !demoExplicitlyChosen &&
            currentScreen == Screen.CONNECT && connectReturnScreen != null &&
            hasNotificationAccess()
        ) {
            activateExternalMode(keepSettings = connectReturnScreen == Screen.SETTINGS)
        } else if (!demoMode && !hasNotificationAccess()) {
            if (connectReturnScreen == null) {
                connectReturnScreen = if (currentScreen == Screen.SETTINGS || currentScreen == Screen.GUIDE) currentScreen else Screen.NO_SESSION
            }
            if (currentScreen != Screen.CONNECT) navigateTo(Screen.CONNECT)
        } else if (!demoMode) {
            if (currentScreen == Screen.CONNECT) {
                val destination = connectReturnScreen ?: Screen.NO_SESSION
                connectReturnScreen = null
                navigateTo(destination)
            }
            beginSessionDiscovery(resetRetries = true)
        }
        try {
            selectedController?.let { controller ->
                playbackState = controller.playbackState
                metadata = controller.metadata
                renderStatus()
            }
            registerSelectedCallback()
        } catch (_: SecurityException) {
            unregisterActiveSessionsListener()
            updatePermissionStatus()
            showUnavailableSession(
                "Acceso revocado; selecciona una sesión después de concederlo.",
                "Comando desconocido: permiso revocado."
            )
        }
        startSensorsIfEligible()
    }

    override fun onPause() {
        resumed = false
        stopAmbientAnimations()
        (mascotView as? SucoSpriteView)?.setAnimationActive(false)
        sessionPickerDialog?.dismiss()
        mainHandler.removeCallbacks(progressTick)
        if (commandTracker.status == CommandStatus.SENT) {
            commandText.text =
                "Comando interrumpido al salir; resultado desconocido y confirmación no garantizada."
            commandTracker.reset()
        }
        stopSensorsAndReset()
        cancelSessionDiscoveryRetries()
        proximityStatus = "Desarmado al salir de la app."
        tiltStatus = "Neutral reiniciado al salir de la app."
        renderSensorPanels(force = true)
        unregisterSelectedCallback()
        unregisterActiveSessionsListener()
        PixelWaveNotificationListener.removeConnectionListener(listenerConnection)
        mainHandler.removeCallbacks(timeoutTick)
        super.onPause()
    }

    override fun onDestroy() {
        cancelLightCallbacks()
        cancelSessionDiscoveryRetries()
        stopAmbientAnimations()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Api33Back.unregister(this)
        }
        clearSelectedController()
        super.onDestroy()
    }

    // API 28–32 fallback; API 33+ uses OnBackInvokedCallback outside the player.
    @SuppressLint("GestureBackNavigation")
    @Deprecated("Deprecated in Android")
    override fun onBackPressed() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU && currentScreen != Screen.PLAYER) {
            handleBackNavigation()
        }
        else super.onBackPressed()
    }

    private fun handleBackNavigation() {
        when (currentScreen) {
            Screen.PLAYER -> finish()
            Screen.CONNECT -> {
                val destination = connectReturnScreen
                    ?: if (demoMode) Screen.PLAYER else Screen.NO_SESSION
                connectReturnScreen = null
                navigateTo(destination)
            }
            Screen.NO_SESSION -> navigateTo(Screen.SETTINGS)
            Screen.GUIDE -> navigateTo(Screen.SETTINGS)
            Screen.SETTINGS -> when {
                !demoMode && !hasNotificationAccess() -> {
                    connectReturnScreen = Screen.SETTINGS
                    navigateTo(Screen.CONNECT)
                }
                !demoMode && selectedController == null -> navigateTo(Screen.NO_SESSION)
                else -> navigateTo(Screen.PLAYER)
            }
        }
    }

    private fun buildScreen() {
        window.statusBarColor = color(BG)
        window.navigationBarColor = color(BG)
        screenHost = FrameLayout(this).apply {
            setBackgroundColor(color(BG))
            setOnApplyWindowInsetsListener { view, insets ->
                @Suppress("DEPRECATION")
                val left = insets.systemWindowInsetLeft
                @Suppress("DEPRECATION")
                val top = insets.systemWindowInsetTop
                @Suppress("DEPRECATION")
                val right = insets.systemWindowInsetRight
                @Suppress("DEPRECATION")
                val bottom = insets.systemWindowInsetBottom
                view.setPadding(left, top, right, bottom)
                insets
            }
        }
        setContentView(screenHost)
        renderScreen()
        window.decorView.requestApplyInsets()
    }

    private fun renderScreen() {
        stopAmbientAnimations()
        mascotView = null
        playerMascot = null
        screenHost.removeAllViews()
        if (currentScreen == Screen.PLAYER) {
            buildPlayerScreen(screenHost)
        } else {
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            clipToPadding = false
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
        }
        val content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(10), dp(20), dp(18))
        }
        scroll.addView(content)
        screenHost.addView(scroll, FrameLayout.LayoutParams(-1, -1))
        when (currentScreen) {
            Screen.PLAYER -> Unit
            Screen.NO_SESSION -> buildNoSessionScreen(content)
            Screen.CONNECT -> buildConnectScreen(content)
            Screen.GUIDE -> buildGuideScreen(content)
            Screen.SETTINGS -> buildSettingsScreen(content)
        }
        }
        renderMode()
        renderStatus()
        renderSensors()
        renderSensorPanels(force = true)
        updateProgressUi()
        if (resumed) startAmbientAnimations()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Api33Back.update(this)
        }
    }

    private fun createWaitingMascot(fallbackDrawable: Int, connecting: Boolean): View {
        val atlas = loadSpriteAtlas()
        if (atlas != null) {
            return SucoSpriteView(
                this,
                atlas,
                baseX = 160f,
                baseY = 205f,
                spriteSize = 176f,
                stageCoordinates = false,
                connecting = connecting
            ).apply {
                mascotView = this
                contentDescription = "Suco sentado, respirando tranquilamente"
                setMotionPreferences(reduceMotion, systemAnimationScale())
            }
        }
        return ImageView(this).apply {
            mascotView = this
            setImageResource(fallbackDrawable)
            scaleType = ImageView.ScaleType.FIT_CENTER
            contentDescription = if (connecting) "Suco listo para conectar tu música" else
                "Suco está sentado esperando"
        }
    }

    private fun drawableId(name: String): Int =
        resources.getIdentifier(name, "drawable", packageName)

    private fun loadSpriteAtlas(): Bitmap? {
        spriteAtlasBitmap?.let { return it }
        val atlasId = drawableId("suco_sheet")
        if (atlasId == 0) return null
        val options = BitmapFactory.Options().apply { inScaled = false }
        val decoded = BitmapFactory.decodeResource(resources, atlasId, options) ?: return null
        if (decoded.width < 4 || decoded.height < 2) {
            decoded.recycle()
            return null
        }
        spriteAtlasBitmap = decoded
        return decoded
    }

    private fun systemAnimationScale(): Float =
        if (android.animation.ValueAnimator.areAnimatorsEnabled()) {
            Settings.Global.getFloat(
                contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            )
        } else 0f

    private fun updateMascotMotionPreferences() {
        val scale = systemAnimationScale()
        (mascotView as? SucoSpriteView)?.setMotionPreferences(reduceMotion, scale)
    }

    private fun observedPlayback(): Boolean =
        if (demoMode) demoPlaying else playbackState?.state == PlaybackState.STATE_PLAYING

    private fun updateMascotPlayback() {
        (mascotView as? SucoSpriteView)?.setObservedPlayback(observedPlayback())
    }

    private fun animateAcceptedCommand(command: MediaCommand) {
        val feedback = if (demoMode) {
            "Acción simulada: $command."
        } else {
            "Comando enviado a la sesión seleccionada."
        }
        // The animation is decorative; the accessible command status remains available.
        commandText.announceForAccessibility(feedback)
        val targetX = when (command) {
            MediaCommand.PREVIOUS -> StageGeometry.PREVIOUS_X
            MediaCommand.NEXT -> StageGeometry.NEXT_X
            else -> StageGeometry.PLAY_X
        }
        playerMascot?.commandAccepted(targetX)
    }

    private fun buildPlayerScreen(content: FrameLayout) {
        val overlay = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(6), dp(16), 0)
        }
        val header = horizontalRow().apply { gravity = Gravity.CENTER_VERTICAL }
        header.addView(text("PixelWave", 23f, true, pixelFont()).apply {
            gravity = Gravity.CENTER_VERTICAL
        }, LinearLayout.LayoutParams(0, dp(48), 1f))
        val settings = button("Ajustes") { navigateTo(Screen.SETTINGS) }.apply {
            minWidth = dp(80)
            contentDescription = "Abrir ajustes"
            background = StateListDrawable().apply {
                fun chip(focused: Boolean, pressed: Boolean) = GradientDrawable().apply {
                    setColor(colorWithAlpha(if (pressed) SECONDARY else INK, 228))
                    cornerRadius = dp(16).toFloat()
                    setStroke(dp(if (focused) 2 else 1), colorWithAlpha(AMBER, if (focused || pressed) 255 else 110))
                }
                addState(intArrayOf(android.R.attr.state_pressed), chip(false, true))
                addState(intArrayOf(android.R.attr.state_focused), chip(true, false))
                addState(intArrayOf(), chip(false, false))
            }
        }
        header.addView(settings, LinearLayout.LayoutParams(dp(80), dp(48)))
        overlay.addView(header)
        overlay.addView(space(5))

        val albumCard = horizontalRow().apply {
            background = GradientDrawable().apply {
                setColor(colorWithAlpha(INK, 222))
                cornerRadius = dp(15).toFloat()
                setStroke(dp(1), colorWithAlpha(AMBER, 85))
            }
            setPadding(dp(10), dp(10), dp(10), dp(10))
            gravity = Gravity.CENTER_VERTICAL
        }
        albumCover = ImageView(this).apply {
            if (demoMode) setImageResource(R.drawable.demo_cover)
            scaleType = ImageView.ScaleType.CENTER_CROP
            contentDescription = if (demoMode) "Carátula de demostración" else "Carátula de la sesión"
        }
        albumCard.addView(albumCover, LinearLayout.LayoutParams(dp(64), dp(64)))
        val details = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(10), 0, 0, 0)
        }
        albumModeText = text("", 10f, true, bodyFont()).apply { setTextColor(color(AMBER)) }
        albumTitleText = text("", 17f, true, bodyFont()).apply {
            setTextColor(color(CREAM))
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        }
        albumArtistText = text("", 13f, false, bodyFont()).apply {
            setTextColor(color(LAVENDER))
            maxLines = 1
            ellipsize = android.text.TextUtils.TruncateAt.END
        }
        listOf(albumModeText, albumTitleText, albumArtistText).forEach {
            it.setPadding(0, 0, 0, 0)
            details.addView(it, LinearLayout.LayoutParams(-1, -2))
        }
        albumCard.addView(details, LinearLayout.LayoutParams(0, -2, 1f))
        overlay.addView(albumCard, LinearLayout.LayoutParams(-1, -2))

        progressBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 1000
            progressTintList = ColorStateList.valueOf(color(LAVENDER))
            indeterminateTintList = ColorStateList.valueOf(color(LAVENDER))
            progressBackgroundTintList = ColorStateList.valueOf(color(BORDER))
            isIndeterminate = true
            contentDescription = "Progreso de reproducción"
        }
        val progressParams = LinearLayout.LayoutParams(-1, dp(8)).apply {
            topMargin = dp(8)
        }
        details.addView(progressBar, progressParams)
        progressTimeText = text("", 12f, false, bodyFont()).apply {
            setTextColor(color(MUTED))
            setPadding(0, dp(3), 0, 0)
        }
        details.addView(progressTimeText)

        artworkControls = FrameLayout(this).apply {
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        val stageDrawable = drawableId("midnight_stage")
        val atlas = loadSpriteAtlas()
        artworkImage = ResponsiveStageImage().apply {
            setImageResource(
                if (atlas != null && stageDrawable != 0) stageDrawable else R.drawable.midnight_store
            )
            scaleType = ImageView.ScaleType.FIT_CENTER
            contentDescription = "Escena Midnight Records con Suco"
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
        }
        artworkControls.addView(artworkImage, FrameLayout.LayoutParams(-1, -1))
        if (atlas != null && stageDrawable != 0) {
            playerMascot = SucoSpriteView(
                this,
                atlas,
                baseX = 170f,
                baseY = 410f,
                spriteSize = 110f,
                stageCoordinates = true,
                onPressChanged = { target ->
                    if (::previousButton.isInitialized) (previousButton as? ArtworkButton)?.mascotPress = target == StageGeometry.PREVIOUS_X
                    if (::playPauseButton.isInitialized) (playPauseButton as? ArtworkButton)?.mascotPress = target == StageGeometry.PLAY_X
                    if (::nextButton.isInitialized) (nextButton as? ArtworkButton)?.mascotPress = target == StageGeometry.NEXT_X
                }
            ).apply {
                setMotionPreferences(reduceMotion, systemAnimationScale())
                setObservedPlayback(observedPlayback())
            }
            mascotView = playerMascot
        }
        ambientRain = MidnightRain(this).apply { alpha = 0f; importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO }
        ambientLamp = MidnightLamp(this).apply { alpha = 0f; importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO }
        ambientVinyl = MidnightVinyl(this).apply { alpha = 0f; importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO }
        artworkControls.addView(ambientRain, FrameLayout.LayoutParams(0, 0))
        artworkControls.addView(ambientLamp, FrameLayout.LayoutParams(0, 0))
        artworkControls.addView(ambientVinyl, FrameLayout.LayoutParams(0, 0))
        previousButton = artworkButton("Anterior", Icon.PREVIOUS) {
            sendCommand(MediaCommand.PREVIOUS, "botón anterior", fromGesture = false)
        }
        playPauseButton = artworkButton("Play / pausa", Icon.PLAY) {
            sendToggleCommand("botón play/pausa", fromGesture = false)
        }
        centerGlyphButton = playPauseButton as ArtworkButton
        nextButton = artworkButton("Siguiente", Icon.NEXT) {
            sendCommand(MediaCommand.NEXT, "botón siguiente", fromGesture = false)
        }
        artworkControls.addView(previousButton, FrameLayout.LayoutParams(0, 0))
        artworkControls.addView(playPauseButton, FrameLayout.LayoutParams(0, 0))
        artworkControls.addView(nextButton, FrameLayout.LayoutParams(0, 0))
        playerMascot?.let {
            // The paw must appear in front of the raised keys, including their glyphs.
            it.translationZ = dp(12).toFloat()
            artworkControls.addView(it, FrameLayout.LayoutParams(-1, -1))
        }
        content.addView(artworkControls, FrameLayout.LayoutParams(-1, -1))
        // A soft top scrim makes title and settings legible without framing the scene.
        val scrim = View(this).apply {
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(colorWithAlpha(INK, 240), colorWithAlpha(INK, 110), Color.TRANSPARENT))
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        content.addView(scrim, FrameLayout.LayoutParams(-1, dp(220), Gravity.TOP))
        content.addView(overlay, FrameLayout.LayoutParams(-1, -2, Gravity.TOP))
        artworkControls.addOnLayoutChangeListener { _, left, top, right, bottom, _, _, _, _ ->
            layoutArtworkOverlays(right - left, bottom - top)
            updateControlAvailability()
        }

        commandText = text("", 12f, false, bodyFont()).apply {
            setTextColor(color(LAVENDER))
            textSize = 1f
            alpha = 0.01f
            isFocusable = true
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
            contentDescription = "Estado de comando"
        }
        content.addView(commandText, FrameLayout.LayoutParams(dp(1), dp(1), Gravity.BOTTOM))
        sessionText = text("")
        playbackText = text("")
        modeText = text("")
        permissionText = text("")
        sensorInfoText = text("")
        proximityText = text("")
        lightText = text("")
        tiltText = text("")
        updateControlAvailability()
    }

    private fun buildNoSessionScreen(content: LinearLayout) {
        addPageHeader(content, "Sin sesión")
        content.addView(
            createWaitingMascot(R.drawable.suco_seated, connecting = false),
            centeredParams(252)
        )
        content.addView(text("Suco está esperando", 28f, true, pixelFont()).apply {
            setTextColor(color(CREAM))
            gravity = Gravity.CENTER
            setPadding(0, dp(12), 0, dp(4))
        })
        content.addView(text("Abre un reproductor de música. PixelWave buscará una sesión compatible y la conectará cuando esté disponible.", 16f).apply {
            setTextColor(color(MUTED))
            gravity = Gravity.CENTER
        })
        val details = text("", 14f).apply {
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = panelBackground(PANEL, BORDER, 16)
        }
        sessionText = details
        content.addView(details, LinearLayout.LayoutParams(-1, dp(72)).apply {
            topMargin = dp(12)
            bottomMargin = dp(12)
        })
        content.addView(button("Volver a comprobar") {
            if (!hasNotificationAccess()) {
                connectReturnScreen = Screen.NO_SESSION
                navigateTo(Screen.CONNECT)
            } else beginSessionDiscovery(resetRetries = true)
        }, fullButtonParams())
        content.addView(button("Elegir sesión manualmente") { showSessionPicker() }, fullButtonParams())
        content.addView(button("Probar modo demo", primary = true) {
            useDemoMode()
            navigateTo(Screen.PLAYER)
        }, fullButtonParams(primary = true))
        content.addView(text("Sin audio propio · sin red · gestos desactivados por defecto.", 13f).apply {
            setTextColor(color(MUTED))
            gravity = Gravity.CENTER
            setPadding(0, dp(10), 0, 0)
        })
        playbackText = text("")
        commandText = text("")
        modeText = text("")
        permissionText = text("")
    }

    private fun buildConnectScreen(content: LinearLayout) {
        addPageHeader(content, "Conectar música")
        content.addView(
            createWaitingMascot(R.drawable.suco_seated, connecting = true),
            centeredParams(232)
        )
        content.addView(text("Tu música, con Suco", 27f, true, pixelFont()).apply {
            setTextColor(color(CREAM))
            gravity = Gravity.CENTER
            setPadding(0, dp(12), 0, dp(4))
        })
        content.addView(text("Android requiere el acceso amplio de notificaciones para mostrar las sesiones multimedia activas. PixelWave no inspecciona ni almacena el contenido de notificaciones.", 16f).apply {
            setTextColor(color(MUTED))
            gravity = Gravity.CENTER
        })
        content.addView(button("Abrir ajustes de Android", primary = true) {
            if (connectReturnScreen == null) connectReturnScreen = Screen.NO_SESSION
            try {
                startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
            } catch (_: ActivityNotFoundException) {
                Toast.makeText(this, "Ajustes de acceso no disponibles.", Toast.LENGTH_LONG).show()
            }
        }, fullButtonParams(primary = true))
        content.addView(button("Comprobar acceso y continuar") {
            if (hasNotificationAccess()) {
                activateExternalMode(keepSettings = connectReturnScreen == Screen.SETTINGS)
            } else {
                permissionText.text = notificationAccessDescription(false, false)
                Toast.makeText(this, "Concede el acceso manualmente en Ajustes.", Toast.LENGTH_LONG).show()
            }
        }, fullButtonParams())
        content.addView(button("Continuar en modo demo") {
            connectReturnScreen = null
            useDemoMode()
            navigateTo(Screen.PLAYER)
        }, fullButtonParams())
        content.addView(text("Puedes revocar el acceso cuando quieras en Ajustes de Android → Acceso a notificaciones.", 13f).apply {
            setTextColor(color(MUTED))
            gravity = Gravity.CENTER
            setPadding(0, dp(10), 0, 0)
        })
        sessionText = text("")
        playbackText = text("")
        commandText = text("")
        modeText = text("")
        permissionText = text("")
    }

    private fun buildGuideScreen(content: LinearLayout) {
        addPageHeader(content, "Guía de gestos")
        content.addView(text("Gestos experimentales, siempre opcionales. Los controles manuales del reproductor siguen disponibles.", 15f).apply {
            setTextColor(color(MUTED))
        })
        listOf(
            Triple("Izquierda", "Inclina 30° a la izquierda desde la posición calibrada", "PREVIOUS · solo si la sesión permite anterior."),
            Triple("Centro", "Cubrir bien el sensor, esperar 0,3–1,6 s y descubrirlo", "Play/Pausa con proximidad o luz experimental; mantén el teléfono quieto; las sombras aún pueden imitar una mano."),
            Triple("Derecha", "Inclina 30° a la derecha desde la posición calibrada", "NEXT · solo si la sesión permite siguiente.")
        ).forEach { (title, body, action) ->
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(14), dp(12), dp(14), dp(12))
                background = panelBackground(SECONDARY, BORDER, 16)
            }
            card.addView(text(title, 18f, true, pixelFont()).apply { setTextColor(color(CREAM)) })
            card.addView(text(body, 15f).apply { setTextColor(color(LAVENDER)) })
            card.addView(text(action, 13f).apply { setTextColor(color(MUTED)) })
            card.minimumHeight = dp(112)
            content.addView(card, LinearLayout.LayoutParams(-1, -2).apply {
                topMargin = dp(8)
            })
        }
        content.addView(text("Practica primero en modo demo. La lectura de luz es experimental y no distingue una mano de una sombra.", 14f).apply {
            setTextColor(color(MUTED))
            setPadding(0, dp(12), 0, dp(4))
        })
        content.addView(button("Practicar en modo demo", primary = true) {
            useDemoMode()
            navigateTo(Screen.PLAYER)
        }, fullButtonParams(primary = true))
    }

    private fun buildSettingsScreen(content: LinearLayout) {
        addPageHeader(content, "Ajustes")
        content.addView(sectionTitle("Fuente de música"))
        sourceStatusText = text("", 14f).apply {
            setTextColor(color(MUTED))
        }
        content.addView(sourceStatusText)
        content.addView(button("Elegir fuente") { showMusicSourcePicker() }, fullButtonParams())
        settingsSessionButton = button("Elegir sesión externa") { showSessionPicker() }
        content.addView(settingsSessionButton, fullButtonParams())
        refreshSettingsSourceUi()

        content.addView(sectionTitle("Gestos"))
        val gestureSwitch = configuredSwitch("Activar gestos (opcional)", gesturesEnabled).apply {
            contentDescription = "Activar o desactivar gestos"
            setOnCheckedChangeListener { _, checked ->
                if (gesturesEnabled != checked) toggleGestures()
            }
        }
        content.addView(gestureSwitch, switchParams())
        sensorMethodButton = button(sensorMethodLabel()) { showGestureMethodPicker() }
        content.addView(sensorMethodButton, fullButtonParams())
        content.addView(text("Proximidad usa el sensor seleccionado; luz es experimental y sensible a sombras. No se garantiza detección fiable en todos los dispositivos.", 13f).apply {
            setTextColor(color(MUTED))
        })
        calibrateButton = button("Calibrar posición neutral") { beginCalibrationFromSettings() }
        calibrateButton.isEnabled = canCalibrateFromCurrentSource()
        content.addView(calibrateButton, fullButtonParams())
        invertTiltButton = button(if (invertTiltDirection) "Invertir tilt: sí" else "Invertir tilt: no") {
            toggleTiltDirection()
        }
        content.addView(invertTiltButton, fullButtonParams())

        val diagnostics = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(8), dp(12), dp(8))
            background = panelBackground(PANEL, BORDER, 14)
            visibility = View.GONE
        }
        sensorInfoText = text("", 13f)
        proximityText = text("", 13f)
        lightText = text("", 13f)
        tiltText = text("", 13f)
        listOf(sensorInfoText, proximityText, lightText, tiltText).forEach { diagnostic ->
            diagnostic.setTextColor(color(MUTED))
            diagnostics.addView(diagnostic)
        }
        val diagnosticsButton = button("Estado de sensores · ver detalles") {
            diagnostics.visibility = if (diagnostics.visibility == View.VISIBLE) View.GONE else View.VISIBLE
        }
        content.addView(diagnosticsButton, fullButtonParams())
        content.addView(diagnostics, LinearLayout.LayoutParams(-1, -2))
        content.addView(text("Esta pantalla no escucha ni dispara gestos; las lecturas solo se habilitan con gestos activados y la app visible.", 13f).apply {
            setTextColor(color(MUTED))
        })
        content.addView(button("Abrir guía de gestos") { navigateTo(Screen.GUIDE) }, fullButtonParams())

        content.addView(sectionTitle("Apariencia"))
        val ambientSwitch = configuredSwitch("Animaciones ambientales", ambientAnimationsEnabled).apply {
            setOnCheckedChangeListener { _, checked ->
                ambientAnimationsEnabled = checked
                if (checked && !reduceMotion) startAmbientAnimations() else stopAmbientAnimations()
            }
        }
        content.addView(ambientSwitch, switchParams())
        val reduceSwitch = configuredSwitch("Reducir movimiento", reduceMotion).apply {
            setOnCheckedChangeListener { _, checked ->
                reduceMotion = checked
                if (checked) stopAmbientAnimations() else startAmbientAnimations()
                updateMascotMotionPreferences()
            }
        }
        content.addView(reduceSwitch, switchParams())
        content.addView(text("Las animaciones respetan esta opción y el ajuste de escala de animación del sistema.", 13f).apply {
            setTextColor(color(MUTED))
        })
    }

    private fun addPageHeader(content: LinearLayout, title: String) {
        val header = horizontalRow().apply { gravity = Gravity.CENTER_VERTICAL }
        val back = button("‹") {
            handleBackNavigation()
        }.apply {
            contentDescription = "Volver"
            textSize = 30f
            minWidth = dp(48)
        }
        header.addView(back, LinearLayout.LayoutParams(dp(48), dp(48)))
        header.addView(text(title, 21f, true, pixelFont()).apply {
            setTextColor(color(CREAM))
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), 0, 0, 0)
        }, LinearLayout.LayoutParams(0, dp(48), 1f))
        content.addView(header)
        content.addView(space(8))
    }

    private fun navigateTo(screen: Screen) {
        if (screen != currentScreen && currentScreen == Screen.PLAYER) stopSensorsAndReset()
        if (screen != Screen.PLAYER) mainHandler.removeCallbacks(progressTick)
        if (currentScreen == Screen.CONNECT && screen != Screen.CONNECT) connectReturnScreen = null
        currentScreen = screen
        renderScreen()
        if (screen == Screen.PLAYER) startSensorsIfEligible()
    }

    private fun showMusicSourcePicker() {
        AlertDialog.Builder(this)
            .setTitle("Fuente de música")
            .setSingleChoiceItems(arrayOf("Demo offline", "Sesión multimedia externa"), if (demoMode) 0 else 1) { dialog, which ->
                dialog.dismiss()
                if (which == 0) {
                    useDemoMode()
                    refreshSettingsSourceUi()
                } else if (hasNotificationAccess()) {
                    if (demoMode) activateExternalMode(keepSettings = true)
                    else {
                        beginSessionDiscovery(resetRetries = true)
                        refreshSettingsSourceUi()
                    }
                } else {
                    demoExplicitlyChosen = false
                    getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
                        .edit()
                        .putBoolean(PREFERENCE_DEMO_EXPLICIT, false)
                        .apply()
                    connectReturnScreen = Screen.SETTINGS
                    navigateTo(Screen.CONNECT)
                }
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun showGestureMethodPicker() {
        AlertDialog.Builder(this)
            .setTitle("Método de play/pausa")
            .setSingleChoiceItems(arrayOf("Proximidad", "Luz experimental"), if (playPauseGestureMethod == PlayPauseGestureMethod.PROXIMITY) 0 else 1) { dialog, which ->
                dialog.dismiss()
                val requested = if (which == 0) PlayPauseGestureMethod.PROXIMITY else PlayPauseGestureMethod.LIGHT
                if (requested != playPauseGestureMethod) togglePlayPauseGestureMethod()
            }
            .setNegativeButton("Cancelar", null)
            .show()
    }

    private fun activateExternalMode(keepSettings: Boolean = false) {
        if (!hasNotificationAccess()) {
            connectReturnScreen = if (currentScreen == Screen.SETTINGS) Screen.SETTINGS else Screen.NO_SESSION
            navigateTo(Screen.CONNECT)
            return
        }
        val returnToSettings = keepSettings || connectReturnScreen == Screen.SETTINGS
        demoExplicitlyChosen = false
        getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(PREFERENCE_DEMO_EXPLICIT, false)
            .apply()
        demoMode = false
        sessionUnavailableMessage = null
        clearSelectedController()
        resetForContextChange()
        renderMode()
        if (returnToSettings) navigateTo(Screen.SETTINGS)
        else navigateTo(Screen.NO_SESSION)
        beginSessionDiscovery(resetRetries = true)
        refreshSettingsSourceUi()
    }

    private fun useDemoMode() {
        demoExplicitlyChosen = true
        getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(PREFERENCE_DEMO_EXPLICIT, true)
            .apply()
        if (!demoMode) {
            sessionPickerDialog?.dismiss()
            cancelSessionDiscoveryRetries()
            unregisterActiveSessionsListener()
            demoMode = true
            sessionUnavailableMessage = null
            clearSelectedController()
            resetForContextChange()
        }
        renderMode()
        renderStatus()
        refreshSettingsSourceUi()
    }

    private fun refreshSettingsSourceUi() {
        if (!::sourceStatusText.isInitialized || currentScreen != Screen.SETTINGS) return
        sourceStatusText.text = if (demoMode) {
            "Demo offline · sin audio real"
        } else {
            "Sesión externa · ${selectedController?.packageName ?: "ninguna seleccionada"}"
        }
        settingsSessionButton.visibility = if (demoMode) View.GONE else View.VISIBLE
    }

    private fun configuredSwitch(label: String, checked: Boolean): Switch = Switch(this).apply {
        text = label
        isChecked = checked
        setTextColor(color(CREAM))
        trackDrawable = getDrawable(R.drawable.gesture_toggle_track)
        thumbDrawable = getDrawable(R.drawable.gesture_toggle_thumb)
        trackTintList = null
        thumbTintList = null
        isSingleLine = false
        maxLines = 2
        minHeight = dp(52)
        background = panelBackground(PANEL, BORDER, 14)
        setPadding(dp(12), dp(8), dp(12), dp(8))
    }

    private fun switchParams(): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(-1, -2).apply {
            topMargin = dp(4)
        }

    private fun startAmbientAnimations() {
        if (!resumed || !ambientAnimationsEnabled || reduceMotion || ambientAnimators.isNotEmpty()) return
        if (!android.animation.ValueAnimator.areAnimatorsEnabled()) return
        fun animated(target: View, property: String, from: Float, to: Float, durationMs: Long, reverse: Boolean = false): ObjectAnimator =
            ObjectAnimator.ofFloat(target, property, from, to).apply {
                duration = durationMs
                repeatCount = ObjectAnimator.INFINITE
                repeatMode = if (reverse) ObjectAnimator.REVERSE else ObjectAnimator.RESTART
                interpolator = if (reverse) android.view.animation.AccelerateDecelerateInterpolator() else android.view.animation.LinearInterpolator()
                start()
            }
        if (currentScreen == Screen.NO_SESSION || currentScreen == Screen.CONNECT) {
            if (mascotView is SucoSpriteView) {
                (mascotView as SucoSpriteView).setAnimationActive(true)
                return
            }
            mascotView?.let {
                ambientAnimators = listOf(animated(it, "translationY", 0f, -dp(3).toFloat(), 2000L, true))
            }
            return
        }
        if (currentScreen != Screen.PLAYER || !::ambientLamp.isInitialized) return
        ambientRain.alpha = 1f
        ambientLamp.alpha = .25f
        ambientVinylWasPlaying = (demoMode && demoPlaying) ||
            (!demoMode && playbackState?.state == PlaybackState.STATE_PLAYING)
        val animations = mutableListOf(
            animated(ambientRain, "phase", 0f, 1f, 3100L),
            animated(ambientLamp, "alpha", .25f, .65f, 2200L, true)
        )
        if (ambientVinylWasPlaying) {
            ambientVinyl.alpha = 1f
            animations.add(animated(ambientVinyl, "phase", 0f, 1f, 2600L))
        }
        ambientAnimators = animations
    }

    private fun stopAmbientAnimations() {
        ambientAnimators.forEach { it.cancel() }
        ambientAnimators = emptyList()
        mascotView?.translationY = 0f
        if (::ambientLamp.isInitialized) ambientLamp.alpha = 0f
        if (::ambientRain.isInitialized) ambientRain.alpha = 0f
        if (::ambientVinyl.isInitialized) ambientVinyl.alpha = 0f
    }

    private fun updateProgressUi() {
        if (!::progressBar.isInitialized || currentScreen != Screen.PLAYER) return
        mainHandler.removeCallbacks(progressTick)
        if (demoMode) {
            progressBar.isIndeterminate = false
            progressBar.progress = 0
            progressTimeText.text = "Demo · sin audio real"
            return
        }
        val duration = metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L
        val state = playbackState
        val position = state?.position ?: PlaybackState.PLAYBACK_POSITION_UNKNOWN
        if (duration <= 0L || position < 0L) {
            progressBar.isIndeterminate = false
            progressBar.progress = 0
            progressTimeText.text = "Progreso no disponible"
            return
        }
        val actualState = state ?: run {
            progressBar.isIndeterminate = false
            progressBar.progress = 0
            progressTimeText.text = "Progreso no disponible"
            return
        }
        progressBar.isIndeterminate = false
        val adjustedPosition = if (actualState.state == PlaybackState.STATE_PLAYING) {
            val updatedAt = actualState.lastPositionUpdateTime
            val elapsed = if (updatedAt > 0L) {
                (SystemClock.elapsedRealtime() - updatedAt).coerceAtLeast(0L)
            } else 0L
            position + (elapsed * actualState.playbackSpeed).toLong()
        } else position
        val bounded = adjustedPosition.coerceIn(0L, duration)
        progressBar.progress = ((bounded.toDouble() / duration) * 1000).toInt()
        progressTimeText.text = "${formatTime(bounded)} / ${formatTime(duration)}"
        if (resumed && actualState.state == PlaybackState.STATE_PLAYING) {
            mainHandler.postDelayed(progressTick, 1_000L)
        }
    }

    private fun formatTime(timeMillis: Long): String {
        val totalSeconds = (timeMillis / 1000L).coerceAtLeast(0L)
        return "%d:%02d".format(totalSeconds / 60L, totalSeconds % 60L)
    }

    private fun updateControlAvailability() {
        if (!::previousButton.isInitialized || currentScreen != Screen.PLAYER) return
        val state = playbackState
        previousButton.isEnabled = demoMode ||
            ((state?.actions ?: 0L) and PlaybackState.ACTION_SKIP_TO_PREVIOUS) != 0L
        nextButton.isEnabled = demoMode ||
            ((state?.actions ?: 0L) and PlaybackState.ACTION_SKIP_TO_NEXT) != 0L
        val isPlaying = if (demoMode) demoPlaying else state?.state == PlaybackState.STATE_PLAYING
        playPauseButton.contentDescription = when {
            isPlaying -> "Pausar"
            state != null && state.actions and PlaybackState.ACTION_PLAY_PAUSE != 0L &&
                state.state == PlaybackState.STATE_NONE ->
                "Play o pausa; estado desconocido"
            else -> "Reproducir o pausar"
        }
        playPauseButton.isEnabled = demoMode || state != null &&
            (state.actions and (PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE) != 0L)
        centerGlyphButton.icon = if (isPlaying) Icon.PAUSE else Icon.PLAY
    }

    private fun toggleMode() {
        if (demoMode) {
            navigateTo(Screen.CONNECT)
        } else {
            useDemoMode()
            navigateTo(Screen.PLAYER)
        }
    }

    private fun toggleGestures() {
        gesturesEnabled = !gesturesEnabled
        if (::gestureButton.isInitialized) {
            gestureButton.text = if (gesturesEnabled) "Deshabilitar gestos" else "Habilitar gestos"
        }
        if (::calibrateButton.isInitialized) calibrateButton.isEnabled = canCalibrateFromCurrentSource()
        proximityStatus = if (gesturesEnabled) "Esperando una transición FAR→NEAR→FAR estable." else
            "Gestos deshabilitados."
        tiltStatus = if (gesturesEnabled) "Calibra neutral antes de usar tilt." else
            "Gestos deshabilitados."
        stopSensorsAndReset()
        startSensorsIfEligible()
        renderSensorPanels(force = true)
    }

    private fun beginTiltCalibration() {
        if (!gesturesEnabled || rotationSensor == null) return
        if (!rotationSensorRegistered) {
            tiltStatus = "Calibración pendiente: vuelve al reproductor para registrar el sensor de rotación."
            renderSensorPanels(force = true)
            return
        }
        tiltDetector.beginCalibration()
        tiltStatus = "Calibrando explícitamente: quietud ±3° durante ≥250 ms y ≥8 muestras."
        renderSensorPanels(force = true)
    }

    private fun beginCalibrationFromSettings() {
        if (!canCalibrateFromCurrentSource()) return
        navigateTo(Screen.PLAYER)
        if (rotationSensorRegistered) {
            beginTiltCalibration()
        } else {
            tiltStatus = "No se pudo registrar la rotación; calibración no iniciada."
            renderSensorPanels(force = true)
        }
    }

    private fun canCalibrateFromCurrentSource(): Boolean =
        gesturesEnabled && rotationSensor != null &&
            (demoMode || hasNotificationAccess() && selectedController != null)

    private fun togglePlayPauseGestureMethod() {
        val nextMethod = if (playPauseGestureMethod == PlayPauseGestureMethod.PROXIMITY) {
            PlayPauseGestureMethod.LIGHT
        } else {
            PlayPauseGestureMethod.PROXIMITY
        }
        val nextSensor = if (nextMethod == PlayPauseGestureMethod.PROXIMITY) {
            proximitySensor
        } else {
            lightSensor
        }
        if (nextSensor == null) {
            lightStatus = if (nextMethod == PlayPauseGestureMethod.LIGHT) {
                "Luz experimental no disponible: este dispositivo no tiene TYPE_LIGHT."
            } else {
                "Proximidad no disponible: este dispositivo no tiene TYPE_PROXIMITY."
            }
            renderSensorPanels(force = true)
            return
        }

        playPauseGestureMethod = nextMethod
        stopSensorsAndReset()
        proximityStatus = if (nextMethod == PlayPauseGestureMethod.PROXIMITY) {
            "Método seleccionado; esperando una lectura FAR para fijar baseline."
        } else {
            "En pausa: luz experimental seleccionada."
        }
        lightStatus = if (nextMethod == PlayPauseGestureMethod.LIGHT) {
            "Luz experimental seleccionada; necesita ambiente suficientemente iluminado."
        } else {
            "En pausa: proximidad seleccionada."
        }
        if (::sensorMethodButton.isInitialized) sensorMethodButton.text = sensorMethodLabel()
        startSensorsIfEligible()
        renderSensors()
        renderSensorPanels(force = true)
    }

    private fun sensorMethodLabel(): String =
        "Play/pausa · " +
            if (playPauseGestureMethod == PlayPauseGestureMethod.PROXIMITY) {
                "Proximidad"
            } else {
                "Luz experimental"
            }

    private fun toggleTiltDirection() {
        invertTiltDirection = !invertTiltDirection
        if (::invertTiltButton.isInitialized) {
            invertTiltButton.text = if (invertTiltDirection) "Invertir tilt: sí" else "Invertir tilt: no"
        }
        tiltStatus = "Signo ${if (invertTiltDirection) "invertido" else "provisional"}; neutral conservado."
        renderSensorPanels(force = true)
    }

    private fun renderMode() {
        if (::modeText.isInitialized) modeText.text = if (demoMode) {
            "Demo offline: no hay audio propio, red ni permiso requerido."
        } else {
            "Sesión externa: solo se controla la selección manual."
        }
        if (::sessionButton.isInitialized) sessionButton.isEnabled = !demoMode
        if (::permissionText.isInitialized) {
            if (demoMode) permissionText.text = "El permiso no se usa en demo."
            else updatePermissionStatus()
        }
    }

    private fun notificationAccessDescription(accessGranted: Boolean, connected: Boolean): String =
        when {
            !accessGranted ->
                "Acceso especial amplio no concedido. Android puede entregar notificaciones al servicio; el spike no las inspecciona ni guarda."
            connected ->
                "Acceso especial amplio concedido y servicio conectado; el spike no procesa notificaciones."
            else ->
                "Acceso especial amplio concedido; esperando listener. Android puede entregar notificaciones, que el spike no inspecciona ni guarda."
        }

    private fun updatePermissionStatus() {
        if (!::permissionText.isInitialized || demoMode) return
        permissionText.text = notificationAccessDescription(
            hasNotificationAccess(),
            PixelWaveNotificationListener.connected
        )
    }

    private fun hasNotificationAccess(): Boolean {
        return try {
            notificationManager.isNotificationListenerAccessGranted(permissionComponent)
        } catch (_: SecurityException) {
            false
        }
    }

    private fun showSessionPicker() {
        if (demoMode) return
        val sessions = queryActiveSessions() ?: return
        showSessionPicker(sessions)
    }

    private fun showSessionPicker(sessions: List<MediaController>) {
        if (demoMode || !hasNotificationAccess()) return
        activeSessionCount = sessions.size
        if (sessions.isEmpty()) {
            if (::sessionText.isInitialized && currentScreen == Screen.NO_SESSION) {
                sessionText.text = "No hay sesiones activas visibles."
            }
            return
        }
        if (sessionPickerDialog?.isShowing == true) return
        val labels = try {
            sessions.map { controller ->
                val state = controller.playbackState?.let { playbackLabel(it.state) } ?: "desconocido"
                val actions = controller.playbackState?.actions ?: 0L
                "${controller.packageName} · $state · ${supportedActions(actions)}"
            }.toTypedArray()
        } catch (_: SecurityException) {
            updatePermissionStatus()
            showUnavailableSession(
                "Acceso revocado durante la consulta; estado desconocido.",
                "Comando desconocido: permiso revocado."
            )
            return
        }
        sessionPickerDialog = AlertDialog.Builder(this)
            .setTitle("Elige un reproductor")
            .setItems(labels) { _, index ->
                ambiguitySignature = null
                selectSession(sessions[index])
            }
            .setNegativeButton("Cancelar", null)
            .create().apply {
                setOnDismissListener { if (sessionPickerDialog === this) sessionPickerDialog = null }
                show()
            }
    }

    private fun selectSession(controller: MediaController) {
        if (!hasNotificationAccess()) {
            showUnavailableSession(
                "Permiso revocado; no hay sesión seleccionada.",
                "Comando desconocido: permiso revocado."
            )
            return
        }
        val stillActive = try {
            mediaSessionManager.getActiveSessions(permissionComponent)
                .any { it.sessionToken == controller.sessionToken }
        } catch (_: SecurityException) {
            false
        }
        if (!stillActive) {
            showUnavailableSession(
                "La sesión ya no está activa; vuelve a comprobar las sesiones.",
                "No se envió ningún comando."
            )
            return
        }
        val returnToSettings = currentScreen == Screen.SETTINGS
        cancelSessionDiscoveryRetries()
        ambiguitySignature = null
        clearSelectedController()
        stopSensorsAndReset()
        try {
            selectedController = controller
            playbackState = controller.playbackState
            metadata = controller.metadata
            registerSelectedCallback()
        } catch (_: SecurityException) {
            showUnavailableSession(
                "Acceso revocado durante la selección; elige una sesión después de concederlo.",
                "Comando desconocido: permiso revocado."
            )
            return
        }
        sessionUnavailableMessage = null
        sessionPickerDialog?.dismiss()
        connectReturnScreen = null
        commandText.text = "Sin comando pendiente."
        proximityStatus = "Sesión nueva; esperando FAR para fijar baseline."
        tiltStatus = "Sesión nueva; calibra neutral antes de usar tilt."
        renderSensorPanels(force = true)
        renderStatus()
        navigateTo(if (returnToSettings) Screen.SETTINGS else Screen.PLAYER)
        startSensorsIfEligible()
    }

    private fun refreshSessions() {
        if (!resumed || demoMode || !::mediaSessionManager.isInitialized) return
        if (!hasNotificationAccess()) {
            updatePermissionStatus()
            unregisterActiveSessionsListener()
            showUnavailableSession(
                "Permiso revocado; no hay sesión seleccionada.",
                "Comando desconocido: permiso revocado."
            )
            return
        }
        val activeSessions = queryActiveSessions() ?: return
        handleActiveSessionsChanged(activeSessions)
    }

    private fun queryActiveSessions(): List<MediaController>? {
        if (demoMode || !hasNotificationAccess()) {
            updatePermissionStatus()
            unregisterActiveSessionsListener()
            showUnavailableSession(
                "Permiso revocado; concede el acceso para consultar sesiones.",
                "Comando desconocido: permiso revocado."
            )
            return null
        }
        return try {
            mediaSessionManager.getActiveSessions(permissionComponent)
        } catch (_: SecurityException) {
            updatePermissionStatus()
            unregisterActiveSessionsListener()
            showUnavailableSession(
                "No se puede consultar la sesión hasta conceder el acceso.",
                "Comando desconocido: permiso revocado."
            )
            null
        }
    }

    private fun beginSessionDiscovery(resetRetries: Boolean) {
        if (!resumed || demoMode || demoExplicitlyChosen) return
        if (!hasNotificationAccess()) {
            connectReturnScreen = if (currentScreen == Screen.SETTINGS) Screen.SETTINGS else Screen.NO_SESSION
            navigateTo(Screen.CONNECT)
            return
        }
        registerActiveSessionsListener()
        refreshSessions()
        if (selectedController == null) {
            if (resetRetries) sessionRetryCount = 0
            scheduleSessionDiscoveryRetry()
        }
    }

    private fun scheduleSessionDiscoveryRetry() {
        mainHandler.removeCallbacks(sessionDiscoveryRetry)
        if (!resumed || demoMode || selectedController != null || !hasNotificationAccess()) return
        val delays = SESSION_DISCOVERY_RETRY_DELAYS_MS
        if (sessionRetryCount >= delays.size) return
        mainHandler.postDelayed(sessionDiscoveryRetry, delays[sessionRetryCount++])
    }

    private fun cancelSessionDiscoveryRetries() {
        mainHandler.removeCallbacks(sessionDiscoveryRetry)
        sessionRetryCount = 0
    }

    private fun registerActiveSessionsListener() {
        if (!resumed || demoMode || activeSessionsCallback != null || !hasNotificationAccess()) return
        val generation = ++activeSessionsGeneration
        val callback = MediaSessionManager.OnActiveSessionsChangedListener { sessions ->
            if (resumed && !demoMode && generation == activeSessionsGeneration) {
                handleActiveSessionsChanged(sessions.orEmpty())
            }
        }
        try {
            mediaSessionManager.addOnActiveSessionsChangedListener(
                callback,
                permissionComponent,
                mainHandler
            )
            activeSessionsCallback = callback
        } catch (_: SecurityException) {
            updatePermissionStatus()
            showUnavailableSession(
                "Permiso revocado; no se reciben cambios de sesiones.",
                "Comando desconocido: permiso revocado."
            )
        }
    }

    private fun unregisterActiveSessionsListener() {
        activeSessionsGeneration++
        val callback = activeSessionsCallback ?: return
        activeSessionsCallback = null
        try {
            mediaSessionManager.removeOnActiveSessionsChangedListener(callback)
        } catch (_: SecurityException) {
            // Permission may be revoked while the listener is being removed.
        }
    }

    private fun handleActiveSessionsChanged(sessions: List<MediaController>) {
        if (!resumed || demoMode) return
        if (!hasNotificationAccess()) {
            updatePermissionStatus()
            unregisterActiveSessionsListener()
            showUnavailableSession(
                "Permiso revocado; no hay sesión seleccionada.",
                "Comando desconocido: permiso revocado."
            )
            return
        }
        activeSessionCount = sessions.size
        val selected = selectedController
        val lostSelected = selected != null && sessions.none { it.sessionToken == selected.sessionToken }
        if (lostSelected) {
            showUnavailableSession(
                "La sesión seleccionada terminó; buscando otra sesión compatible.",
                "Comando desconocido: sesión no disponible."
            )
        }
        if (selectedController == null && !demoExplicitlyChosen) {
            attemptAutomaticSessionSelection(sessions)
            if (lostSelected && selectedController == null) {
                cancelSessionDiscoveryRetries()
                scheduleSessionDiscoveryRetry()
            }
        } else if (selectedController != null) {
            cancelSessionDiscoveryRetries()
            renderStatus()
        }
    }

    private fun attemptAutomaticSessionSelection(sessions: List<MediaController>) {
        if (!resumed || demoMode || demoExplicitlyChosen || !hasNotificationAccess()) return
        if (sessionPickerDialog?.isShowing == true) return
        val choice = try { MediaSessionAutoSelector.choose(sessions.map { controller ->
            val state = controller.playbackState
            val actions = state?.actions ?: 0L
            val musicControlMask = PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or
                PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_SKIP_TO_NEXT or
                PlaybackState.ACTION_SKIP_TO_PREVIOUS
            AutoSessionCandidate(
                value = controller,
                playbackKind = when (state?.state) {
                    PlaybackState.STATE_PLAYING -> SessionPlaybackKind.PLAYING
                    PlaybackState.STATE_BUFFERING, PlaybackState.STATE_CONNECTING -> SessionPlaybackKind.STARTING
                    PlaybackState.STATE_PAUSED -> SessionPlaybackKind.PAUSED
                    else -> SessionPlaybackKind.OTHER
                },
                hasMetadata = controller.metadata != null,
                supportsMusicControls = actions and musicControlMask != 0L
            )
        }) } catch (_: SecurityException) {
            updatePermissionStatus()
            if (!hasNotificationAccess()) revokeSessionAccess()
            return
        }
        when (choice) {
            AutoSessionChoice.None -> {
                ambiguitySignature = null
                if (::sessionText.isInitialized) renderStatus()
            }
            is AutoSessionChoice.Selected -> {
                ambiguitySignature = null
                selectSession(choice.candidate.value)
            }
            is AutoSessionChoice.Ambiguous -> {
                val candidates = choice.candidates.map { it.value }
                val signature = candidates.map { it.sessionToken.hashCode() }
                    .sorted()
                    .joinToString(":")
                if (ambiguitySignature != signature) {
                    ambiguitySignature = signature
                    showSessionPicker(candidates)
                }
            }
        }
    }

    private fun registerSelectedCallback() {
        val controller = selectedController ?: return
        if (selectedCallback != null) return
        val generation = ++selectedCallbackGeneration
        val callback = object : MediaController.Callback() {
            private fun isCurrent(): Boolean =
                selectedController === controller && generation == selectedCallbackGeneration

            override fun onPlaybackStateChanged(state: PlaybackState?) {
                if (!isCurrent()) return
                playbackState = state
                updateCommandObservation()
                renderStatus()
            }

            override fun onMetadataChanged(newMetadata: MediaMetadata?) {
                if (!isCurrent()) return
                metadata = newMetadata
                updateCommandObservation()
                renderStatus()
            }

            override fun onSessionDestroyed() {
                if (!isCurrent()) return
                showUnavailableSession(
                    "La sesión seleccionada terminó.",
                    "Comando desconocido: sesión terminada."
                )
                if (resumed && !demoMode) {
                    cancelSessionDiscoveryRetries()
                    scheduleSessionDiscoveryRetry()
                }
            }
        }
        selectedCallback = callback
        try {
            controller.registerCallback(callback, mainHandler)
        } catch (error: SecurityException) {
            selectedCallback = null
            throw error
        }
    }

    private fun unregisterSelectedCallback() {
        selectedCallbackGeneration++
        val callback = selectedCallback ?: return
        selectedCallback = null
        try {
            selectedController?.unregisterCallback(callback)
        } catch (_: SecurityException) {
            // Permission may have been revoked while the callback was being removed.
        }
    }

    private fun clearSelectedController() {
        unregisterSelectedCallback()
        selectedController = null
        ambiguitySignature = null
        playbackState = null
        metadata = null
        commandTracker.reset()
        mainHandler.removeCallbacks(timeoutTick)
    }

    private fun showUnavailableSession(message: String, commandMessage: String) {
        clearSelectedController()
        sessionUnavailableMessage = message
        resetForContextChange()
        if (::sessionText.isInitialized) sessionText.text = message
        if (::playbackText.isInitialized) playbackText.text = "Estado: desconocido"
        if (::commandText.isInitialized) commandText.text = commandMessage
        if (!demoMode) {
            if (!hasNotificationAccess()) {
                connectReturnScreen = if (currentScreen == Screen.SETTINGS) {
                    Screen.SETTINGS
                } else {
                    Screen.NO_SESSION
                }
                navigateTo(Screen.CONNECT)
            }
            else if (currentScreen == Screen.PLAYER) navigateTo(Screen.NO_SESSION)
        }
        refreshSettingsSourceUi()
    }

    private fun resetForContextChange() {
        stopSensorsAndReset()
        commandTracker.reset()
        mainHandler.removeCallbacks(timeoutTick)
        if (::commandText.isInitialized) commandText.text = "Sin comando pendiente."
        proximityStatus = "Desarmado por cambio de contexto."
        tiltStatus = "Neutral sin calibrar; recalibra explícitamente."
        renderSensorPanels(force = true)
        startSensorsIfEligible()
    }

    private fun renderStatus() {
        if (!::sessionText.isInitialized) return
        if (demoMode) {
            sessionText.text = "Demo local · pista ${demoTrackIndex + 1} de 3"
            playbackText.text = "Estado simulado: ${if (demoPlaying) "reproduciendo" else "pausado"}"
            if (::albumModeText.isInitialized && currentScreen == Screen.PLAYER) {
                albumModeText.text = "MODO DEMO · SIN AUDIO"
                albumTitleText.text = listOf("Lluvia de medianoche", "Luces del barrio", "Vinilo al amanecer")[demoTrackIndex]
                albumArtistText.text = "Midnight Sessions · muestra"
                albumCover.setImageResource(R.drawable.demo_cover)
                albumCover.contentDescription = "Carátula de demostración"
            }
        } else {
            val controller = selectedController
            if (controller == null) {
                sessionText.text = sessionUnavailableMessage
                    ?: "Buscando un reproductor compatible. Abre tu música y vuelve aquí."
                playbackText.text = "Sesiones visibles: $activeSessionCount."
            } else {
                sessionText.text = "Paquete seleccionado: ${controller.packageName}"
                val state = playbackState
                playbackText.text = "Estado observado: ${state?.let { playbackLabel(it.state) } ?: "desconocido"}" +
                    "\nAcciones soportadas: ${supportedActions(state?.actions ?: 0L)}"
                if (::albumModeText.isInitialized && currentScreen == Screen.PLAYER) {
                    albumModeText.text = try {
                val info = packageManager.getApplicationInfo(controller.packageName, 0)
                packageManager.getApplicationLabel(info).toString()
            } catch (_: android.content.pm.PackageManager.NameNotFoundException) {
                "Música conectada"
            } catch (_: SecurityException) {
                "Música conectada"
            }
                    albumTitleText.text = metadata?.getString(MediaMetadata.METADATA_KEY_TITLE)
                        ?.takeIf { it.isNotBlank() } ?: "Título no disponible"
                    albumArtistText.text = metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST)
                        ?.takeIf { it.isNotBlank() } ?: "Artista no disponible"
                    val artwork = metadata?.getBitmap(MediaMetadata.METADATA_KEY_ART)
                        ?: metadata?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
                    if (artwork == null) {
                        albumCover.setImageDrawable(null)
                        albumCover.setBackgroundColor(color(PANEL))
                        albumCover.contentDescription = "Carátula no disponible"
                    } else {
                        albumCover.setBackgroundColor(Color.TRANSPARENT)
                        albumCover.setImageBitmap(artwork)
                        albumCover.contentDescription = "Carátula de ${albumTitleText.text}"
                    }
                }
            }
        }
        if (::commandText.isInitialized && commandTracker.status == CommandStatus.IDLE) {
            if (commandText.text.isNullOrBlank()) commandText.text = "Sin comando pendiente."
        }
        updateControlAvailability()
        updateProgressUi()
        updateMascotPlayback()
        refreshSettingsSourceUi()
        val vinylPlaying = demoMode && demoPlaying ||
            !demoMode && playbackState?.state == PlaybackState.STATE_PLAYING
        if (resumed && currentScreen == Screen.PLAYER &&
            ambientAnimators.isNotEmpty() && vinylPlaying != ambientVinylWasPlaying
        ) {
            stopAmbientAnimations()
            startAmbientAnimations()
        }
    }

    private fun handleProximity(event: SensorEvent, timestampMillis: Long) {
        val value = event.values[0]
        val maximum = event.sensor.maximumRange
        latestProximityValue = value
        latestProximityMaxRange = maximum
        if (gesturesEnabled && proximityDetector.update(value, maximum, timestampMillis)) {
            proximityGestureCount++
            proximityStatus =
                "Ciclo FAR→NEAR→FAR #$proximityGestureCount; play/pausa solicitado."
            sendToggleCommand("proximidad", fromGesture = true)
        }
        renderProximityPanel(timestampMillis)
    }

    private fun handleLight(event: SensorEvent, timestampMillis: Long) {
        if (event.values.isEmpty()) return
        val lux = event.values[0]
        latestLux = lux
        val previousTimestamp = lightDetector.lastInputTimestampMillis
        val detected = lightDetector.update(lux, timestampMillis)
        if (lux.isFinite() && lux >= 0f && timestampMillis >= 0L &&
            previousTimestamp != null && timestampMillis < previousTimestamp
        ) {
            cancelLightCallbacks()
        } else {
            syncLightCallbacks()
        }
        if (detected) {
            lightGestureCount++
            refreshLightStatus(detected = true)
            sendToggleCommand("luz experimental", fromGesture = true)
        } else {
            refreshLightStatus()
        }
        if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) {
            Log.d(
                LIGHT_LOG_TAG,
                "lux=$lux baseline=${lightDetector.baselineLux ?: "n/a"} " +
                    "tMs=$timestampMillis state=${lightDetector.state} detected=$detected"
            )
        }
        renderLightPanel(timestampMillis, force = true)
    }

    private fun handleRotation(event: SensorEvent, timestampMillis: Long) {
        for (value in event.values) {
            if (!value.isFinite()) {
                tiltDetector.update(Float.NaN, timestampMillis)
                tiltStatus = "Muestra no finita; calibración reiniciada."
                renderTiltPanel(timestampMillis)
                return
            }
        }
        if (resources.configuration.orientation != Configuration.ORIENTATION_PORTRAIT) {
            tiltDetector.reset()
            latestRollDegrees = null
            tiltStatus = "Roll requiere la interfaz en retrato; neutral reiniciado."
            renderTiltPanel(timestampMillis)
            return
        }

        SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
        SensorManager.getOrientation(rotationMatrix, orientationValues)
        val rollDegrees = Math.toDegrees(orientationValues[2].toDouble()).toFloat()
        if (!rollDegrees.isFinite()) {
            tiltDetector.update(Float.NaN, timestampMillis)
            tiltStatus = "Roll no finito; calibración reiniciada."
            renderTiltPanel(timestampMillis)
            return
        }
        latestRollDegrees = rollDegrees
        val detected = if (gesturesEnabled) tiltDetector.update(rollDegrees, timestampMillis) else null
        val relativeRoll = tiltDetector.relativeRollDegrees(rollDegrees)
        if (playPauseGestureMethod == PlayPauseGestureMethod.LIGHT && relativeRoll != null &&
            kotlin.math.abs(relativeRoll) > PalmGestureProfile.LIGHT_MOTION_GUARD_DEGREES
        ) {
            val wasCovered = lightDetector.isActive
            lightDetector.suppressForMotion(timestampMillis, PalmGestureProfile.LIGHT_MOTION_QUIET_MS)
            if (wasCovered) {
                syncLightCallbacks()
                refreshLightStatus()
            }
        }
        if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) {
            val previousLog = lastTiltLogAt
            if (detected != null || previousLog == null ||
                timestampMillis >= previousLog && timestampMillis - previousLog >= TILT_LOG_INTERVAL_MS
            ) {
                Log.d(
                    TILT_LOG_TAG,
                    "tMs=$timestampMillis rawRoll=$rollDegrees relative=${relativeRoll ?: "n/a"} " +
                        "armed=${tiltDetector.isArmed} calibrated=${tiltDetector.isCalibrated} " +
                        "direction=${detected?.name ?: "none"}"
                )
                lastTiltLogAt = timestampMillis
            }
        }
        if (detected != null) {
            val direction = if (invertTiltDirection) {
                if (detected == TiltDirection.LEFT) TiltDirection.RIGHT else TiltDirection.LEFT
            } else detected
            when (direction) {
                TiltDirection.LEFT -> {
                    leftTiltCount++
                    tiltStatus = "Tilt izquierdo #$leftTiltCount detectado; PREVIOUS solicitado."
                    sendCommand(MediaCommand.PREVIOUS, "tilt izquierdo", fromGesture = true)
                }
                TiltDirection.RIGHT -> {
                    rightTiltCount++
                    tiltStatus = "Tilt derecho #$rightTiltCount detectado; NEXT solicitado."
                    sendCommand(MediaCommand.NEXT, "tilt derecho", fromGesture = true)
                }
            }
        } else if (gesturesEnabled && !tiltDetector.isCalibrated) {
            tiltStatus = "Calibrando: quietud ±3° por ≥250 ms y ≥8 muestras."
        } else if (gesturesEnabled && tiltDetector.isArmed) {
            tiltStatus = "LISTO: umbral sostenido 30°/180 ms."
        } else if (gesturesEnabled && tiltDetector.isCalibrated) {
            tiltStatus =
                "Vuelve al centro y espera: cooldown 950 ms + 400 ms en ±10° (variación ≤3°)."
        }
        renderTiltPanel(timestampMillis)
    }

    private fun renderProximityPanel(timestampMillis: Long, force: Boolean = false) {
        if (!::proximityText.isInitialized) return
        val previous = lastProximityUiUpdate
        if (!force && previous != null && timestampMillis - previous < SENSOR_UI_INTERVAL_MS) return
        lastProximityUiUpdate = timestampMillis
        val raw = latestProximityValue?.toString() ?: "sin muestras"
        val range = latestProximityMaxRange?.toString() ?: "—"
        proximityText.text =
            "Detecciones: $proximityGestureCount · $proximityStatus\nValor crudo: $raw · maxRange: $range\nDebounce experimental: 160 ms; ventana NEAR hasta 1,8 s."
    }

    private fun renderTiltPanel(timestampMillis: Long, force: Boolean = false) {
        if (!::tiltText.isInitialized) return
        val previous = lastTiltUiUpdate
        if (!force && previous != null && timestampMillis - previous < SENSOR_UI_INTERVAL_MS) return
        lastTiltUiUpdate = timestampMillis
        val roll = latestRollDegrees?.let { "${formatDegrees(it)}°" } ?: "sin muestras"
        val relative = latestRollDegrees?.let { tiltDetector.relativeRollDegrees(it) }
            ?.let { "${formatDegrees(it)}°" } ?: "sin calibrar"
        val readiness = when {
            !tiltDetector.isCalibrated -> "CALIBRANDO"
            tiltDetector.isArmed -> "LISTO"
            else -> "Vuelve al centro y espera"
        }
        tiltText.text =
            "Izquierdo: $leftTiltCount · derecho: $rightTiltCount\nEstado: $readiness · $tiltStatus" +
                "\nRoll crudo: $roll · relativo a calibración: $relative · signo positivo = derecha provisional" +
                "${if (invertTiltDirection) " (invertido)" else ""}."
    }

    private fun renderLightPanel(timestampMillis: Long, force: Boolean = false) {
        if (!::lightText.isInitialized) return
        val previous = lastLightUiUpdate
        if (!force && previous != null && timestampMillis - previous < SENSOR_UI_INTERVAL_MS) return
        lastLightUiUpdate = timestampMillis
        val lux = latestLux?.let { "$it lux" } ?: "sin muestras"
        val baseline = lightDetector.baselineLux?.let { "$it lux" } ?: "sin calibrar"
        lightText.text =
            "Detecciones: $lightGestureCount · $lightStatus\nÚltimo lux: $lux · baseline: $baseline" +
                "\nCalibración: ${if (lightDetector.isCalibrated) "lista" else "esperando luz"}" +
                " · activo: ${if (lightDetector.isActive) "sí" else "no"} · estado: ${lightDetector.state}"
    }

    private fun refreshLightStatus(detected: Boolean = false) {
        lightStatus = if (detected) {
            "Ciclo cubrir→descubrir #$lightGestureCount; play/pausa solicitado."
        } else {
            when (lightDetector.state) {
                LightCoverState.WAITING_FOR_LIGHT ->
                    "Esperando ambiente suficientemente iluminado (baseline ≥15 lux)."
                LightCoverState.READY ->
                    "LISTO: cubrir hasta ≤33% del baseline y descubrir hasta ≥82%."
                LightCoverState.COVERED ->
                    "Cubierto; esperando recuperar luz suficiente (duración 260–1650 ms)."
                LightCoverState.COOLDOWN -> "Cooldown de luz experimental: 1250 ms."
            }
        }
    }

    private fun advanceLightTime() {
        if (!resumed || !gesturesEnabled ||
            playPauseGestureMethod != PlayPauseGestureMethod.LIGHT
        ) {
            cancelLightCallbacks()
            return
        }
        val now = SystemClock.elapsedRealtime()
        lightDetector.advanceTime(now)
        refreshLightStatus()
        syncLightCallbacks()
        renderLightPanel(now, force = true)
    }

    private fun syncLightCallbacks() {
        val coverStartedAt = lightDetector.coverStartedAtMillis
        if (coverStartedAt == null) {
            mainHandler.removeCallbacks(lightCoverageTimeout)
            scheduledLightCoverStartMillis = null
        } else if (scheduledLightCoverStartMillis != coverStartedAt) {
            mainHandler.removeCallbacks(lightCoverageTimeout)
            scheduledLightCoverStartMillis = coverStartedAt
            val deadline = coverStartedAt + LIGHT_COVER_TIMEOUT_MS
            mainHandler.postDelayed(
                lightCoverageTimeout,
                (deadline - SystemClock.elapsedRealtime()).coerceAtLeast(0L)
            )
        }

        val cooldownDeadline = if (lightDetector.state == LightCoverState.COOLDOWN) {
            lightDetector.cooldownDeadlineMillis
        } else {
            null
        }
        if (cooldownDeadline == null) {
            mainHandler.removeCallbacks(lightCooldownRefresh)
            scheduledLightCooldownDeadlineMillis = null
        } else if (scheduledLightCooldownDeadlineMillis != cooldownDeadline) {
            mainHandler.removeCallbacks(lightCooldownRefresh)
            scheduledLightCooldownDeadlineMillis = cooldownDeadline
            mainHandler.postDelayed(
                lightCooldownRefresh,
                (cooldownDeadline - SystemClock.elapsedRealtime()).coerceAtLeast(0L)
            )
        }
    }

    private fun cancelLightCallbacks() {
        mainHandler.removeCallbacks(lightCoverageTimeout)
        mainHandler.removeCallbacks(lightCooldownRefresh)
        scheduledLightCoverStartMillis = null
        scheduledLightCooldownDeadlineMillis = null
    }

    private fun renderSensorPanels(force: Boolean = false) {
        val now = SystemClock.elapsedRealtime()
        renderProximityPanel(now, force)
        renderLightPanel(now, force)
        renderTiltPanel(now, force)
    }

    private fun startSensorsIfEligible() {
        if (!resumed || currentScreen != Screen.PLAYER || !gesturesEnabled ||
            sensorsRegistered || !::sensorManager.isInitialized
        ) return
        if (!demoMode && (!hasNotificationAccess() || selectedController == null)) {
            sensorInfoText.text =
                "Sensores desarmados: en modo externo hace falta permiso y una sesión seleccionada."
            return
        }
        val playPauseSensor = when (playPauseGestureMethod) {
            PlayPauseGestureMethod.PROXIMITY -> proximitySensor
            PlayPauseGestureMethod.LIGHT -> lightSensor
        }
        if (playPauseSensor == null) {
            if (playPauseGestureMethod == PlayPauseGestureMethod.LIGHT) {
                lightStatus = "Luz experimental no disponible: este dispositivo no tiene TYPE_LIGHT."
            } else {
                proximityStatus = "Proximidad no disponible: este dispositivo no tiene TYPE_PROXIMITY."
            }
        }
        val rotation = rotationSensor
        if (playPauseSensor == null && rotation == null) {
            sensorInfoText.text = "Método seleccionado y rotación: sensores ausentes."
            proximityStatus = "No disponible."
            lightStatus = "No disponible."
            tiltStatus = "No disponible."
            renderSensorPanels(force = true)
            return
        }
        val playPauseRegistered = playPauseSensor?.let {
            sensorManager.registerListener(sensorListener, it, SensorManager.SENSOR_DELAY_GAME)
        } ?: false
        val rotationRegistered = rotation?.let {
            sensorManager.registerListener(sensorListener, it, SensorManager.SENSOR_DELAY_GAME)
        } ?: false
        rotationSensorRegistered = rotationRegistered
        sensorsRegistered = playPauseRegistered || rotationRegistered
        renderSensors()
        if (!sensorsRegistered) {
            proximityStatus = "Registro del sensor no disponible."
            lightStatus = "Registro del sensor no disponible."
            tiltStatus = "Registro del sensor no disponible."
        }
        renderSensorPanels(force = true)
    }

    private fun renderSensors() {
        if (!::sensorInfoText.isInitialized) return
        sensorInfoText.text = buildString {
            append("Método Play/Pausa seleccionado: ")
            append(
                when (playPauseGestureMethod) {
                    PlayPauseGestureMethod.PROXIMITY ->
                        proximitySensor?.let { "proximidad disponible, maxRange=${it.maximumRange}" }
                            ?: "proximidad ausente"
                    PlayPauseGestureMethod.LIGHT ->
                        lightSensor?.let { "luz experimental disponible (${it.name})" }
                            ?: "luz experimental ausente"
                }
            )
            append("\nProximidad: ")
            append(proximitySensor?.let { "disponible, maxRange=${it.maximumRange}" } ?: "ausente")
            append("\nLuz: ")
            append(lightSensor?.let { "disponible (${it.name})" } ?: "ausente")
            append("\nRotación: ")
            append(rotationSensor?.let { "${it.name}, maxRange=${it.maximumRange}" } ?: "ausente")
            append("\nMuestreo: ")
            append(if (sensorsRegistered) "activo mientras la app está visible" else "detenido")
        }
    }

    private fun stopSensorsAndReset() {
        cancelLightCallbacks()
        if (::sensorManager.isInitialized && sensorsRegistered) {
            sensorManager.unregisterListener(sensorListener)
        }
        sensorsRegistered = false
        rotationSensorRegistered = false
        proximityDetector.reset()
        lightDetector.reset()
        tiltDetector.reset()
        latestLux = null
        lastLightUiUpdate = null
        lightStatus = if (gesturesEnabled) {
            "Detector reiniciado; esperando ambiente suficientemente iluminado."
        } else {
            "Gestos deshabilitados."
        }
        if (::sensorInfoText.isInitialized) {
            renderSensors()
        }
        renderSensorPanels(force = true)
    }

    private fun sendToggleCommand(source: String, fromGesture: Boolean) {
        if (demoMode) {
            val command = if (demoPlaying) MediaCommand.PAUSE else MediaCommand.PLAY
            sendCommand(command, source, fromGesture)
            return
        }
        if (commandTracker.status == CommandStatus.SENT) {
            commandText.text = waitingDescription()
            return
        }
        val controller = selectedController
        if (controller == null || !hasNotificationAccess()) {
            commandText.text = "No enviado: requiere permiso vigente y una sesión seleccionada."
            if (!hasNotificationAccess()) revokeSessionAccess()
            return
        }

        val state = playbackState?.state
        val actions = playbackState?.actions ?: 0L
        val desiredCommand = when (state) {
            PlaybackState.STATE_PLAYING -> MediaCommand.PAUSE
            PlaybackState.STATE_PAUSED, PlaybackState.STATE_STOPPED -> MediaCommand.PLAY
            else -> null
        }
        val requiredFlag = when (desiredCommand) {
            MediaCommand.PLAY -> PlaybackState.ACTION_PLAY
            MediaCommand.PAUSE -> PlaybackState.ACTION_PAUSE
            else -> 0L
        }
        when {
            desiredCommand != null && actions and requiredFlag != 0L ->
                sendCommand(desiredCommand, source, fromGesture)
            actions and PlaybackState.ACTION_PLAY_PAUSE != 0L ->
                sendPlayPauseMediaKey(controller, source, fromGesture)
            else -> commandText.text =
                "No enviado: estado desconocido o sin flag PLAY_PAUSE; no se elige play/pause arbitrariamente."
        }
    }

    private fun sendCommand(
        command: MediaCommand,
        source: String,
        fromGesture: Boolean
    ) {
        if (fromGesture && !gesturesEnabled) {
            commandText.text = "Detectado por $source; no enviado: gestos deshabilitados."
            return
        }
        if (demoMode) {
            when (command) {
                MediaCommand.PLAY -> demoPlaying = true
                MediaCommand.PAUSE -> demoPlaying = false
                MediaCommand.PLAY_PAUSE -> demoPlaying = !demoPlaying
                MediaCommand.NEXT -> demoTrackIndex = (demoTrackIndex + 1) % DEMO_TRACK_COUNT
                MediaCommand.PREVIOUS ->
                    demoTrackIndex = (demoTrackIndex + DEMO_TRACK_COUNT - 1) % DEMO_TRACK_COUNT
            }
            commandText.text = "Demo simulada: $command; no audio real ni comando externo."
            animateAcceptedCommand(command)
            renderStatus()
            return
        }
        if (command == MediaCommand.PLAY_PAUSE) {
            sendToggleCommand(source, fromGesture)
            return
        }
        if (commandTracker.status == CommandStatus.SENT) {
            commandText.text = waitingDescription()
            return
        }
        val controller = selectedController
        if (controller == null || !hasNotificationAccess()) {
            commandText.text = "No enviado: requiere permiso vigente y una sesión seleccionada."
            if (!hasNotificationAccess()) revokeSessionAccess()
            return
        }

        val state = playbackState
        val actions = state?.actions ?: 0L
        val requiredFlag = when (command) {
            MediaCommand.PLAY -> PlaybackState.ACTION_PLAY
            MediaCommand.PAUSE -> PlaybackState.ACTION_PAUSE
            MediaCommand.NEXT -> PlaybackState.ACTION_SKIP_TO_NEXT
            MediaCommand.PREVIOUS -> PlaybackState.ACTION_SKIP_TO_PREVIOUS
            MediaCommand.PLAY_PAUSE -> PlaybackState.ACTION_PLAY_PAUSE
        }
        if (actions and requiredFlag == 0L) {
            commandText.text = "${commandOrigin(source, fromGesture)}; no enviado: $command no está soportado."
            return
        }
        if (!commandTracker.begin(command, SystemClock.elapsedRealtime(), state?.state, metadataKey(metadata))) {
            commandText.text = waitingDescription()
            return
        }
        try {
            when (command) {
                MediaCommand.PLAY -> controller.transportControls.play()
                MediaCommand.PAUSE -> controller.transportControls.pause()
                MediaCommand.NEXT -> controller.transportControls.skipToNext()
                MediaCommand.PREVIOUS -> controller.transportControls.skipToPrevious()
                MediaCommand.PLAY_PAUSE -> return
            }
            commandText.text = sentDescription(source, command.name, fromGesture)
            scheduleCommandTimeout()
            animateAcceptedCommand(command)
        } catch (_: SecurityException) {
            commandTracker.reset()
            commandText.text = "Envío bloqueado por revocación del permiso."
            revokeSessionAccess()
        } catch (_: IllegalStateException) {
            commandTracker.reset()
            showUnavailableSession(
                "La sesión dejó de estar disponible; elige otra manualmente.",
                "Resultado desconocido; sesión no disponible."
            )
        }
    }

    private fun sendPlayPauseMediaKey(
        controller: MediaController,
        source: String,
        fromGesture: Boolean
    ) {
        if (fromGesture && !gesturesEnabled) {
            commandText.text = "Detectado por $source; no enviado: gestos deshabilitados."
            return
        }
        if (commandTracker.status == CommandStatus.SENT) {
            commandText.text = waitingDescription()
            return
        }
        if (selectedController !== controller || !hasNotificationAccess()) {
            commandText.text = "No enviado: requiere permiso vigente y la sesión elegida."
            if (!hasNotificationAccess()) revokeSessionAccess()
            return
        }
        val actions = playbackState?.actions ?: 0L
        if (actions and PlaybackState.ACTION_PLAY_PAUSE == 0L) {
            commandText.text = "No enviado: la sesión no declara ACTION_PLAY_PAUSE."
            return
        }
        if (!commandTracker.begin(
                MediaCommand.PLAY_PAUSE,
                SystemClock.elapsedRealtime(),
                playbackState?.state,
                metadataKey(metadata)
            )
        ) {
            commandText.text = waitingDescription()
            return
        }

        var downAccepted = false
        try {
            val downTime = SystemClock.uptimeMillis()
            downAccepted = controller.dispatchMediaButtonEvent(
                KeyEvent(downTime, downTime, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, 0)
            )
            if (!downAccepted) {
                commandTracker.reset()
                commandText.text = "El media key no fue aceptado por la sesión."
                return
            }
            val upTime = SystemClock.uptimeMillis()
            val upAccepted = controller.dispatchMediaButtonEvent(
                KeyEvent(downTime, upTime, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, 0)
            )
            commandText.text = sentDescription(
                source,
                "PLAY_PAUSE dirigido (down aceptado, up ${if (upAccepted) "aceptado" else "sin confirmación"})",
                fromGesture
            )
            scheduleCommandTimeout()
            if (upAccepted) animateAcceptedCommand(MediaCommand.PLAY_PAUSE)
        } catch (_: SecurityException) {
            if (downAccepted) {
                commandText.text = "Media key pudo llegar a la sesión; permiso revocado, resultado desconocido."
                revokeSessionAccess()
            } else {
                commandTracker.reset()
                commandText.text = "Media key bloqueado por revocación del permiso."
                revokeSessionAccess()
            }
        } catch (_: IllegalStateException) {
            if (downAccepted) {
                showUnavailableSession(
                    "La sesión terminó durante el media key.",
                    "Resultado desconocido; la sesión terminó."
                )
            } else {
                commandTracker.reset()
                showUnavailableSession(
                    "La sesión ya no está disponible.",
                    "Resultado desconocido; sesión no disponible."
                )
            }
        }
    }

    private fun revokeSessionAccess() {
        updatePermissionStatus()
        unregisterActiveSessionsListener()
        showUnavailableSession(
            "Permiso revocado o sesión no disponible; selecciona de nuevo tras concederlo.",
            "Comando desconocido; permiso revocado."
        )
    }

    private fun scheduleCommandTimeout() {
        mainHandler.removeCallbacks(timeoutTick)
        mainHandler.postDelayed(timeoutTick, 100L)
    }

    private fun sentDescription(source: String, command: String, fromGesture: Boolean): String =
        "${commandOrigin(source, fromGesture)}; $command enviado a la sesión elegida. Espera máx. 2 s; la confirmación no está garantizada."

    private fun commandOrigin(source: String, fromGesture: Boolean): String =
        if (fromGesture) "Gesto detectado por $source" else "Acción manual desde $source"

    private fun waitingDescription(): String =
        "Hay un comando pendiente; espera su observación o timeout de 2 s. No se reemplaza."

    private fun timeoutDescription(): String =
        "Timeout de 2 s: estado desconocido; la confirmación no está garantizada."

    private fun updateCommandObservation() {
        val status = commandTracker.observe(
            playbackState?.state,
            metadataKey(metadata),
            SystemClock.elapsedRealtime()
        )
        when (status) {
            CommandStatus.CONFIRMED -> {
                commandText.text =
                    "Cambio compatible observado en estado/metadata; no prueba causalidad ni garantiza éxito."
                mainHandler.removeCallbacks(timeoutTick)
            }
            CommandStatus.UNKNOWN -> {
                commandText.text = timeoutDescription()
                mainHandler.removeCallbacks(timeoutTick)
            }
            else -> Unit
        }
    }

    private fun metadataKey(value: MediaMetadata?): String? =
        value?.getString(MediaMetadata.METADATA_KEY_MEDIA_ID)
            ?: value?.getString(MediaMetadata.METADATA_KEY_TITLE)

    private fun playbackLabel(state: Int): String = when (state) {
        PlaybackState.STATE_PLAYING -> "reproduciendo"
        PlaybackState.STATE_PAUSED -> "pausado"
        PlaybackState.STATE_STOPPED -> "detenido"
        PlaybackState.STATE_BUFFERING -> "cargando"
        PlaybackState.STATE_NONE -> "sin estado"
        else -> "desconocido ($state)"
    }

    private fun supportedActions(actions: Long): String {
        val names = mutableListOf<String>()
        if (actions and PlaybackState.ACTION_PLAY != 0L) names.add("play")
        if (actions and PlaybackState.ACTION_PAUSE != 0L) names.add("pause")
        if (actions and PlaybackState.ACTION_PLAY_PAUSE != 0L) names.add("play/pause")
        if (actions and PlaybackState.ACTION_SKIP_TO_NEXT != 0L) names.add("next")
        if (actions and PlaybackState.ACTION_SKIP_TO_PREVIOUS != 0L) names.add("previous")
        return names.takeIf { it.isNotEmpty() }?.joinToString() ?: "ninguna informada"
    }

    private fun formatDegrees(value: Float): String = String.format("%.1f", value)

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun color(value: Int): Int = Color.rgb(
        value shr 16 and 0xff,
        value shr 8 and 0xff,
        value and 0xff
    )

    private fun colorWithAlpha(value: Int, alpha: Int): Int =
        Color.argb(
            alpha.coerceIn(0, 255),
            value shr 16 and 0xff,
            value shr 8 and 0xff,
            value and 0xff
        )

    private fun pixelFont(): Typeface = resources.getFont(R.font.pixelify_sans)

    private fun bodyFont(): Typeface = resources.getFont(R.font.dm_sans)

    private fun text(
        value: String,
        size: Float = 16f,
        bold: Boolean = false,
        font: Typeface = bodyFont()
    ): TextView = TextView(this).apply {
        text = value
        textSize = size
        typeface = if (bold) Typeface.create(font, Typeface.BOLD) else font
        setTextColor(color(CREAM))
        setPadding(0, dp(7), 0, dp(7))
        gravity = Gravity.START
    }

    private fun sectionTitle(value: String): TextView = text(value, 18f, true, pixelFont()).apply {
        setTextColor(color(CREAM))
        setPadding(0, dp(18), 0, dp(4))
    }

    private fun horizontalRow(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
    }

    private fun space(heightDp: Int): View = View(this).apply {
        layoutParams = LinearLayout.LayoutParams(1, dp(heightDp))
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    private fun centeredParams(height: Int): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(-1, dp(height)).apply { gravity = Gravity.CENTER_HORIZONTAL }

    private fun fullButtonParams(primary: Boolean = false): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(-1, -2).apply {
            topMargin = dp(6)
            if (primary) bottomMargin = dp(4)
        }

    private fun panelBackground(fill: Int, stroke: Int, radiusDp: Int): GradientDrawable =
        GradientDrawable().apply {
            setColor(color(fill))
            cornerRadius = dp(radiusDp).toFloat()
            setStroke(dp(1), color(stroke))
        }

    private fun button(label: String, primary: Boolean = false, action: () -> Unit): Button =
        Button(this).apply {
            text = label
            textSize = 14f
            typeface = bodyFont()
            setTextColor(color(CREAM))
            isAllCaps = false
            minHeight = dp(52)
            setPadding(dp(10), dp(8), dp(10), dp(8))
            background = StateListDrawable().apply {
                addState(
                    intArrayOf(android.R.attr.state_pressed),
                    panelBackground(if (primary) CREAM else SECONDARY, AMBER, 14)
                )
                addState(
                    intArrayOf(android.R.attr.state_focused),
                    panelBackground(if (primary) AMBER else PANEL, AMBER, 14)
                )
                addState(
                    intArrayOf(),
                    panelBackground(if (primary) AMBER else PANEL, if (primary) AMBER else BORDER, 14)
                )
            }
            if (primary) setTextColor(color(INK))
            setOnClickListener { action() }
        }

    private fun ambientOverlay(tint: Int, isOval: Boolean): View = View(this).apply {
        background = GradientDrawable().apply {
            shape = if (isOval) GradientDrawable.OVAL else GradientDrawable.RECTANGLE
            setColor(tint)
        }
        alpha = 0f
        isClickable = false
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    private fun layoutArtworkOverlays(width: Int, height: Int) {
        if (width <= 0 || height <= 0) return
        val g = StageGeometry(width.toFloat(), height.toFloat())
        positionArtElement(ambientRain, 220, 5, 110, 297, g)
        positionArtElement(ambientLamp, 132, 65, 76, 70, g)
        positionArtElement(ambientVinyl, 45, 273, 75, 22, g)
        positionArtElement(previousButton, 4, 410, 108, 58, g)
        positionArtElement(playPauseButton, 116, 410, 108, 58, g)
        positionArtElement(nextButton, 228, 410, 108, 58, g)
    }

    private fun positionArtElement(view: View, x: Int, y: Int, w: Int, h: Int, g: StageGeometry) {
        val left = g.x(x.toFloat()).toInt()
        val top = g.y(y.toFloat()).toInt()
        val right = g.x((x + w).toFloat()).toInt()
        val bottom = g.y((y + h).toFloat()).toInt()
        view.layoutParams = FrameLayout.LayoutParams(right - left, bottom - top, Gravity.TOP or Gravity.LEFT).apply {
            leftMargin = left
            topMargin = top
        }
    }

    private fun artworkButton(
        label: String,
        icon: Icon,
        action: () -> Unit
    ): Button = ArtworkButton(label, icon).apply {
        contentDescription = label
        setOnClickListener { action() }
        setOnFocusChangeListener { _, _ -> invalidate() }
    }

    /** Draws full bleed, extending only the scenery above the counter. */
    private inner class ResponsiveStageImage : ImageView(this@MainActivity) {
        private val artPaint = Paint().apply { isFilterBitmap = false }
        override fun onDraw(canvas: Canvas) {
            val bitmap = (drawable as? android.graphics.drawable.BitmapDrawable)?.bitmap
            if (bitmap == null) { super.onDraw(canvas); return }
            val g = StageGeometry(width.toFloat(), height.toFloat())
            val split = (bitmap.height * g.split / 510f).toInt()
            val dstSplit = g.y(g.split).toInt().toFloat()
            canvas.drawColor(color(BG))
            canvas.drawBitmap(bitmap, android.graphics.Rect(0, 0, bitmap.width, split),
                android.graphics.RectF(g.x(0f), 0f, g.x(340f), dstSplit), artPaint)
            canvas.drawBitmap(bitmap, android.graphics.Rect(0, split, bitmap.width, bitmap.height),
                android.graphics.RectF(g.x(0f), dstSplit, g.x(340f), height.toFloat()), artPaint)
        }
    }

    private inner class ArtworkButton(
        private val label: String,
        initialIcon: Icon
    ) : Button(this@MainActivity) {
        var icon: Icon = initialIcon
            set(value) {
                if (field != value) {
                    field = value
                    invalidate()
                }
            }

        var mascotPress: Boolean = false
            set(value) { if (field != value) { field = value; invalidate() } }

        private val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }

        init {
            text = ""
            minWidth = 0
            minHeight = 0
            setPadding(0, 0, 0, 0)
            background = StateListDrawable().apply {
                addState(
                    intArrayOf(android.R.attr.state_pressed),
                    GradientDrawable().apply {
                        setColor(colorWithAlpha(if (icon == Icon.PLAY || icon == Icon.PAUSE) INK else CREAM, 30))
                        cornerRadius = dp(12).toFloat()
                        setStroke(dp(1), colorWithAlpha(AMBER, 210))
                    }
                )
                addState(
                    intArrayOf(android.R.attr.state_focused),
                    GradientDrawable().apply {
                        setColor(Color.TRANSPARENT)
                        cornerRadius = dp(12).toFloat()
                        setStroke(dp(2), color(AMBER))
                    }
                )
                addState(intArrayOf(), GradientDrawable().apply {
                    setColor(Color.TRANSPARENT)
                    cornerRadius = dp(12).toFloat()
                })
            }
            isFocusable = true
            isClickable = true
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
            contentDescription = label
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val scale = width / 108f * 1.25f
            val centerX = width / 2f
            val centerY = height / 2f - width * (7f / 108f) + if (mascotPress) width * 0.025f else 0f
            if (mascotPress) {
                iconPaint.color = colorWithAlpha(AMBER, 165)
                iconPaint.style = Paint.Style.STROKE
                iconPaint.strokeWidth = dp(2).toFloat()
                canvas.drawRoundRect(width * .09f, height * .08f, width * .91f, height * .79f,
                    dp(12).toFloat(), dp(12).toFloat(), iconPaint)
                iconPaint.style = Paint.Style.FILL
            }
            canvas.save()
            canvas.translate(centerX, centerY)
            canvas.scale(scale, scale)
            iconPaint.color = if (icon == Icon.PLAY || icon == Icon.PAUSE) color(INK) else color(CREAM)
            iconPaint.alpha = if (isEnabled) 255 else 150
            when (icon) {
                Icon.PREVIOUS -> {
                    canvas.drawRect(-9f, -10f, -6f, 10f, iconPaint)
                    canvas.drawPath(Path().apply {
                        moveTo(10f, -11f)
                        lineTo(-5f, 0f)
                        lineTo(10f, 11f)
                        close()
                    }, iconPaint)
                }
                Icon.PLAY -> canvas.drawPath(Path().apply {
                    moveTo(-7f, -12f)
                    lineTo(14f, 0f)
                    lineTo(-7f, 12f)
                    close()
                }, iconPaint)
                Icon.PAUSE -> {
                    canvas.drawRoundRect(-9f, -11f, -3f, 11f, 1.5f, 1.5f, iconPaint)
                    canvas.drawRoundRect(3f, -11f, 9f, 11f, 1.5f, 1.5f, iconPaint)
                }
                Icon.NEXT -> {
                    canvas.drawPath(Path().apply {
                        moveTo(-10f, -11f)
                        lineTo(5f, 0f)
                        lineTo(-10f, 11f)
                        close()
                    }, iconPaint)
                    canvas.drawRect(6f, -10f, 9f, 10f, iconPaint)
                }
            }
            canvas.restore()
        }
    }

    companion object {
        private const val BG = 0x221D32
        private const val PANEL = 0x34283F
        private const val BORDER = 0x624B66
        private const val SECONDARY = 0x483451
        private const val CREAM = 0xF8E3CB
        private const val AMBER = 0xF8B66B
        private const val LAVENDER = 0xAAA0D8
        private const val MUTED = 0xC4B4CF
        private const val INK = 0x261C2C
        private const val COMMAND_TIMEOUT_MS = 2_000L
        private const val DEMO_TRACK_COUNT = 3
        private const val LIGHT_COVER_TIMEOUT_MS = PalmGestureProfile.LIGHT_MAX_COVER_MS + 1L
        private const val SENSOR_UI_INTERVAL_MS = 150L
        private const val LIGHT_LOG_TAG = "PixelWaveLight"
        private const val TILT_LOG_TAG = "PixelWaveTilt"
        private const val TILT_LOG_INTERVAL_MS = 50L
        private const val PREFERENCES_NAME = "pixelwave_preferences"
        private const val PREFERENCE_DEMO_EXPLICIT = "demo_explicitly_chosen"
        private const val STATE_DEMO_EXPLICIT = "ui_demo_explicit"
        private const val STATE_GESTURE_METHOD = "ui_gesture_method"
        private const val STATE_INVERT_TILT = "ui_invert_tilt"
        private const val STATE_AMBIENT = "ui_ambient"
        private const val STATE_REDUCE_MOTION = "ui_reduce_motion"
        private const val STATE_SCREEN = "ui_screen"
        private val SESSION_DISCOVERY_RETRY_DELAYS_MS = longArrayOf(300L, 800L, 1_600L)
    }

    private enum class PlayPauseGestureMethod {
        PROXIMITY,
        LIGHT
    }

    private enum class Screen {
        PLAYER,
        NO_SESSION,
        CONNECT,
        GUIDE,
        SETTINGS
    }

    private enum class Icon {
        PREVIOUS,
        PLAY,
        PAUSE,
        NEXT
    }

    @SuppressLint("NewApi")
    private object Api33Back {
        fun update(activity: MainActivity) {
            val registered = activity.systemBackCallback as? OnBackInvokedCallback
            if (activity.currentScreen == Screen.PLAYER) {
                if (registered != null) {
                    activity.onBackInvokedDispatcher.unregisterOnBackInvokedCallback(registered)
                    activity.systemBackCallback = null
                }
            } else if (registered == null) {
                val callback = OnBackInvokedCallback { activity.handleBackNavigation() }
                activity.systemBackCallback = callback
                activity.onBackInvokedDispatcher.registerOnBackInvokedCallback(
                    OnBackInvokedDispatcher.PRIORITY_DEFAULT,
                    callback
                )
            }
        }

        @SuppressLint("NewApi")
        fun unregister(activity: MainActivity) {
            val registered = activity.systemBackCallback as? OnBackInvokedCallback ?: return
            activity.onBackInvokedDispatcher.unregisterOnBackInvokedCallback(registered)
            activity.systemBackCallback = null
        }
    }
}
