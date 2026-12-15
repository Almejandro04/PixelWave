package ec.pixelwave.spike

import android.animation.ObjectAnimator
import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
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
import android.text.TextUtils
import android.util.Log
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.LinearInterpolator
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
import ec.pixelwave.spike.media.AutoSessionCandidate
import ec.pixelwave.spike.media.AutoSessionChoice
import ec.pixelwave.spike.media.CommandStatus
import ec.pixelwave.spike.media.MediaCommand
import ec.pixelwave.spike.media.MediaCommandTracker
import ec.pixelwave.spike.media.MediaSessionAutoSelector
import ec.pixelwave.spike.media.SessionPlaybackKind
import ec.pixelwave.spike.ui.StageGeometry
import ec.pixelwave.spike.ui.SucoSpriteView
import kotlin.math.abs

class MainActivity : Activity() {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val proximityDetector = PalmGestureProfile.proximity()
    private val lightDetector = PalmGestureProfile.light()
    private val tiltDetector = PalmGestureProfile.tilt()
    private val commandTracker = MediaCommandTracker(timeoutMillis = COMMAND_TIMEOUT_MS)
    private val rotationMatrix = FloatArray(9)
    private val orientationValues = FloatArray(3)

    private lateinit var screenHost: FrameLayout
    private lateinit var sensorManager: SensorManager
    private lateinit var mediaSessionManager: MediaSessionManager
    private lateinit var notificationManager: NotificationManager

    // Optional per-screen view references (null when that screen is not mounted).
    private var albumTitleText: TextView? = null
    private var albumArtistText: TextView? = null
    private var albumModeText: TextView? = null
    private var albumCover: ImageView? = null
    private var progressBar: ProgressBar? = null
    private var progressTimeText: TextView? = null
    private var artworkControls: FrameLayout? = null
    private var artworkImage: ImageView? = null
    private var ambientRain: MidnightRain? = null
    private var ambientLamp: MidnightLamp? = null
    private var ambientVinyl: MidnightVinyl? = null
    private var previousButton: ArtworkButton? = null
    private var playPauseButton: ArtworkButton? = null
    private var nextButton: ArtworkButton? = null
    private var hudGestureToggleButton: Button? = null
    private var hudCalibrateButton: Button? = null
    private var hudStatusText: TextView? = null
    private var sourceActionChip: Button? = null

    private var noSessionStatusText: TextView? = null
    private var connectStatusText: TextView? = null

    private var sourceStatusText: TextView? = null
    private var settingsExternalButton: Button? = null
    private var settingsGoPlayerButton: Button? = null
    private var settingsCalibrateButton: Button? = null
    private var settingsMethodProximityBtn: Button? = null
    private var settingsMethodLightBtn: Button? = null
    private var settingsMethodNoteText: TextView? = null
    private var settingsSourceDemoBtn: Button? = null
    private var settingsSourceExternalBtn: Button? = null
    private var sensorInfoText: TextView? = null
    private var proximityText: TextView? = null
    private var lightText: TextView? = null
    private var tiltText: TextView? = null
    private var diagnosticsPanel: LinearLayout? = null
    private var diagnosticsToggleButton: Button? = null

    private var demoMode = false
    private var demoExplicitlyChosen = false
    private var gesturesEnabled = true
    private var playPauseGestureMethod = PlayPauseGestureMethod.PROXIMITY
    private var invertTiltDirection = false
    private var ambientAnimationsEnabled = true
    private var reduceMotion = false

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
    private var demoPositionMs = 0L

    private var currentScreen = Screen.CONNECT
    private var settingsReturnScreen = Screen.PLAYER
    private var connectReturnScreen: Screen? = null
    private var awaitingPermissionGrant = false
    private var lastObservedListenerConnected = false
    private var settingsDiagnosticsVisible = false

    private var ambientAnimators = emptyList<ObjectAnimator>()
    private var mascotView: View? = null
    private var playerMascot: SucoSpriteView? = null
    private var spriteAtlasBitmap: Bitmap? = null
    private var ambientVinylWasPlaying = false
    private var sessionUnavailableMessage: String? = null
    private var lastCommandFeedback: String? = null
    private var systemBackCallback: Any? = null
    private var sessionRetryCount = 0
    private var ambiguitySignature: String? = null
    private var sessionPickerDialog: AlertDialog? = null

    private var proximitySensor: Sensor? = null
    private var lightSensor: Sensor? = null
    private var rotationSensor: Sensor? = null
    private var sensorsRegistered = false
    private var rotationSensorRegistered = false
    private var sensorMonitorMode = false
    private var resumed = false

    private var proximityGestureCount = 0
    private var lightGestureCount = 0
    private var leftTiltCount = 0
    private var rightTiltCount = 0
    private var proximityStatus = "Listo para detectar el paso de la mano."
    private var lightStatus = "Esperando un ambiente iluminado."
    private var tiltStatus = "Posición inicial sin calibrar."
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

    private val progressTick = object : Runnable {
        override fun run() {
            if (demoMode && demoPlaying && resumed && currentScreen == Screen.PLAYER) {
                demoPositionMs += 1_000L
                if (demoPositionMs >= DEMO_TRACK_DURATION_MS) {
                    demoPositionMs = 0L
                    demoTrackIndex = (demoTrackIndex + 1) % DEMO_TRACK_COUNT
                    renderStatus()
                    return
                }
            }
            updateProgressUi()
        }
    }

    private val sessionDiscoveryRetry = object : Runnable {
        override fun run() {
            if (!resumed || demoMode || selectedController != null || !hasNotificationAccess()) return
            refreshSessions()
            scheduleSessionDiscoveryRetry()
        }
    }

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
            val wasConnected = lastObservedListenerConnected
            lastObservedListenerConnected = connected
            val accessGranted = hasNotificationAccess()
            updateConnectStatusText(accessGranted, connected)
            if (!accessGranted && !demoMode) {
                unregisterActiveSessionsListener()
                showUnavailableSession(
                    "Falta el permiso de notificaciones. Actívalo para detectar tu reproductor.",
                    "Acción sin confirmar: falta el permiso de acceso."
                )
            }
            if (connected && !wasConnected && !demoMode && resumed) {
                sessionUnavailableMessage = null
                beginSessionDiscovery(resetRetries = true)
            }
        }
    }

    private val sensorListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            if (!resumed) return
            val inPlayer = currentScreen == Screen.PLAYER && gesturesEnabled
            val inMonitor = currentScreen == Screen.SETTINGS && settingsDiagnosticsVisible
            if (!inPlayer && !inMonitor) return

            val sensorTimestampMs = event.timestamp / 1_000_000L
            val uiNowMs = SystemClock.elapsedRealtime()
            when (event.sensor.type) {
                Sensor.TYPE_PROXIMITY -> if (inMonitor || playPauseGestureMethod == PlayPauseGestureMethod.PROXIMITY) {
                    handleProximity(event, sensorTimestampMs, uiNowMs, dispatchCommands = inPlayer)
                }
                Sensor.TYPE_LIGHT -> if (inMonitor || playPauseGestureMethod == PlayPauseGestureMethod.LIGHT) {
                    handleLight(event, uiNowMs, dispatchCommands = inPlayer)
                }
                Sensor.TYPE_GAME_ROTATION_VECTOR, Sensor.TYPE_ROTATION_VECTOR ->
                    if (event.sensor.type == rotationSensor?.type) {
                        handleRotation(event, sensorTimestampMs, uiNowMs, dispatchCommands = inPlayer)
                    }
            }
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    private val timeoutTick = object : Runnable {
        override fun run() {
            when (commandTracker.checkTimeout(SystemClock.elapsedRealtime())) {
                CommandStatus.UNKNOWN -> {
                    setCommandFeedback(timeoutDescription())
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
        gesturesEnabled = preferences.getBoolean(PREFERENCE_GESTURES_ENABLED, true)
        val savedMethodPref = preferences.getString(PREFERENCE_GESTURE_METHOD, null)
        playPauseGestureMethod = PlayPauseGestureMethod.values()
            .firstOrNull { it.name == savedMethodPref }
            ?: if (proximitySensor != null) PlayPauseGestureMethod.PROXIMITY else PlayPauseGestureMethod.LIGHT
        if (playPauseGestureMethod == PlayPauseGestureMethod.PROXIMITY && proximitySensor == null && lightSensor != null) {
            playPauseGestureMethod = PlayPauseGestureMethod.LIGHT
        }
        invertTiltDirection = preferences.getBoolean(PREFERENCE_INVERT_TILT, false)
        ambientAnimationsEnabled = preferences.getBoolean(PREFERENCE_AMBIENT_ANIMATIONS, true)
        reduceMotion = preferences.getBoolean(PREFERENCE_REDUCE_MOTION, false)

        demoMode = demoExplicitlyChosen
        currentScreen = when {
            demoMode -> Screen.PLAYER
            hasNotificationAccess() -> Screen.NO_SESSION
            else -> Screen.CONNECT
        }

        if (savedInstanceState != null) {
            demoExplicitlyChosen = savedInstanceState.getBoolean(STATE_DEMO_EXPLICIT, demoExplicitlyChosen)
            demoMode = demoExplicitlyChosen
            gesturesEnabled = savedInstanceState.getBoolean(STATE_GESTURES_ENABLED, gesturesEnabled)
            val savedMethod = savedInstanceState.getString(STATE_GESTURE_METHOD)
            playPauseGestureMethod = PlayPauseGestureMethod.values()
                .firstOrNull { it.name == savedMethod } ?: playPauseGestureMethod
            invertTiltDirection = savedInstanceState.getBoolean(STATE_INVERT_TILT, invertTiltDirection)
            ambientAnimationsEnabled = savedInstanceState.getBoolean(STATE_AMBIENT, ambientAnimationsEnabled)
            reduceMotion = savedInstanceState.getBoolean(STATE_REDUCE_MOTION, reduceMotion)
            settingsReturnScreen = Screen.values()
                .firstOrNull { it.name == savedInstanceState.getString(STATE_SETTINGS_RETURN) }
                ?: Screen.PLAYER
            connectReturnScreen = savedInstanceState.getString(STATE_CONNECT_RETURN)?.let { name ->
                Screen.values().firstOrNull { it.name == name }
            }
            awaitingPermissionGrant = savedInstanceState.getBoolean(STATE_AWAITING_PERMISSION, false)
            val savedScreen = Screen.values()
                .firstOrNull { it.name == savedInstanceState.getString(STATE_SCREEN) }
            currentScreen = if (demoMode) {
                savedScreen ?: Screen.PLAYER
            } else {
                when {
                    !hasNotificationAccess() -> if (savedScreen == Screen.SETTINGS || savedScreen == Screen.GUIDE) savedScreen else Screen.CONNECT
                    savedScreen == Screen.SETTINGS || savedScreen == Screen.GUIDE -> savedScreen
                    else -> Screen.NO_SESSION
                }
            }
        }

        buildScreen()
        renderSensors()
        renderStatus()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putBoolean(STATE_DEMO_EXPLICIT, demoExplicitlyChosen)
        outState.putBoolean(STATE_GESTURES_ENABLED, gesturesEnabled)
        outState.putString(STATE_GESTURE_METHOD, playPauseGestureMethod.name)
        outState.putBoolean(STATE_INVERT_TILT, invertTiltDirection)
        outState.putBoolean(STATE_AMBIENT, ambientAnimationsEnabled)
        outState.putBoolean(STATE_REDUCE_MOTION, reduceMotion)
        outState.putString(STATE_SCREEN, currentScreen.name)
        outState.putString(STATE_SETTINGS_RETURN, settingsReturnScreen.name)
        outState.putString(STATE_CONNECT_RETURN, connectReturnScreen?.name)
        outState.putBoolean(STATE_AWAITING_PERMISSION, awaitingPermissionGrant)
        super.onSaveInstanceState(outState)
    }

    override fun onResume() {
        super.onResume()
        resumed = true
        startAmbientAnimations()
        updateMascotMotionPreferences()
        (mascotView as? SucoSpriteView)?.setAnimationActive(true)
        lastObservedListenerConnected = PixelWaveNotificationListener.connected
        PixelWaveNotificationListener.addConnectionListener(listenerConnection)

        val grantedNow = hasNotificationAccess()
        if (grantedNow) sessionUnavailableMessage = null
        else awaitingPermissionGrant = false
        updateConnectStatusText(grantedNow, PixelWaveNotificationListener.connected)

        if (awaitingPermissionGrant && grantedNow) {
            awaitingPermissionGrant = false
            val targetWasSettings = connectReturnScreen == Screen.SETTINGS
            activateExternalMode(keepSettings = targetWasSettings)
        } else if (demoMode && !demoExplicitlyChosen && currentScreen == Screen.CONNECT && grantedNow) {
            activateExternalMode(keepSettings = connectReturnScreen == Screen.SETTINGS)
        } else if (!demoMode && !grantedNow) {
            if (currentScreen != Screen.CONNECT && currentScreen != Screen.SETTINGS && currentScreen != Screen.GUIDE) {
                connectReturnScreen = null
                navigateTo(Screen.CONNECT)
            }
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
            updateConnectStatusText(hasNotificationAccess(), PixelWaveNotificationListener.connected)
            showUnavailableSession(
                "Acceso retirado. Concede el permiso para buscar tu reproductor.",
                "Acción sin confirmar: falta el permiso de acceso."
            )
        }
        startSensorsIfEligible()
        updateProgressUi()
    }

    override fun onPause() {
        resumed = false
        stopAmbientAnimations()
        (mascotView as? SucoSpriteView)?.setAnimationActive(false)
        sessionPickerDialog?.dismiss()
        mainHandler.removeCallbacks(progressTick)
        if (commandTracker.status == CommandStatus.SENT) {
            setCommandFeedback("Acción interrumpida al salir de la app.")
            commandTracker.reset()
        }
        stopSensorsAndReset()
        cancelSessionDiscoveryRetries()
        proximityStatus = "En pausa al salir de la app."
        tiltStatus = "Posición inicial reiniciada al salir de la app."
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

    private fun isRootScreen(): Boolean = when (currentScreen) {
        Screen.PLAYER -> true
        Screen.NO_SESSION -> true
        Screen.CONNECT -> connectReturnScreen == null
        Screen.SETTINGS, Screen.GUIDE -> false
    }

    // API 28-32 fallback; API 33+ uses OnBackInvokedCallback only on non-root screens.
    @SuppressLint("GestureBackNavigation")
    @Deprecated("Deprecated in Android")
    override fun onBackPressed() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU && !isRootScreen()) {
            handleBackNavigation()
        } else {
            super.onBackPressed()
        }
    }

    private fun handleBackNavigation() {
        when (currentScreen) {
            Screen.PLAYER, Screen.NO_SESSION -> finish()
            Screen.CONNECT -> {
                val destination = connectReturnScreen
                connectReturnScreen = null
                if (destination != null) navigateTo(destination) else finish()
            }
            Screen.GUIDE -> navigateTo(Screen.SETTINGS)
            Screen.SETTINGS -> {
                val target = when (settingsReturnScreen) {
                    Screen.PLAYER -> when {
                        demoMode -> Screen.PLAYER
                        !hasNotificationAccess() -> Screen.CONNECT
                        selectedController == null -> Screen.NO_SESSION
                        else -> Screen.PLAYER
                    }
                    Screen.NO_SESSION -> if (demoMode) Screen.PLAYER else if (hasNotificationAccess()) Screen.NO_SESSION else Screen.CONNECT
                    Screen.CONNECT -> if (demoMode) Screen.PLAYER else if (hasNotificationAccess()) Screen.NO_SESSION else Screen.CONNECT
                    else -> Screen.PLAYER
                }
                if (target == Screen.CONNECT) connectReturnScreen = null
                navigateTo(target)
            }
        }
    }

    private fun savePreferences() {
        getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(PREFERENCE_DEMO_EXPLICIT, demoExplicitlyChosen)
            .putBoolean(PREFERENCE_GESTURES_ENABLED, gesturesEnabled)
            .putString(PREFERENCE_GESTURE_METHOD, playPauseGestureMethod.name)
            .putBoolean(PREFERENCE_INVERT_TILT, invertTiltDirection)
            .putBoolean(PREFERENCE_AMBIENT_ANIMATIONS, ambientAnimationsEnabled)
            .putBoolean(PREFERENCE_REDUCE_MOTION, reduceMotion)
            .apply()
    }

    private fun buildScreen() {
        configureSystemBars()
        screenHost = FrameLayout(this).apply {
            setBackgroundColor(color(BG))
            setOnApplyWindowInsetsListener { view, insets ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    val bars = insets.getInsets(
                        WindowInsets.Type.systemBars() or WindowInsets.Type.displayCutout()
                    )
                    view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
                } else {
                    @Suppress("DEPRECATION")
                    view.setPadding(
                        insets.systemWindowInsetLeft,
                        insets.systemWindowInsetTop,
                        insets.systemWindowInsetRight,
                        insets.systemWindowInsetBottom
                    )
                }
                insets
            }
        }
        setContentView(screenHost)
        renderScreen()
        window.decorView.requestApplyInsets()
    }

    private fun configureSystemBars() {
        @Suppress("DEPRECATION")
        run {
            window.statusBarColor = color(BG)
            window.navigationBarColor = color(BG)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.insetsController?.setSystemBarsAppearance(
                0,
                WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS or
                    WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS
            )
        }
    }

    private fun clearViewRefs() {
        albumTitleText = null
        albumArtistText = null
        albumModeText = null
        albumCover = null
        progressBar = null
        progressTimeText = null
        artworkControls = null
        artworkImage = null
        ambientRain = null
        ambientLamp = null
        ambientVinyl = null
        previousButton = null
        playPauseButton = null
        nextButton = null
        hudGestureToggleButton = null
        hudCalibrateButton = null
        hudStatusText = null
        sourceActionChip = null
        noSessionStatusText = null
        connectStatusText = null
        sourceStatusText = null
        settingsExternalButton = null
        settingsGoPlayerButton = null
        settingsCalibrateButton = null
        settingsMethodProximityBtn = null
        settingsMethodLightBtn = null
        settingsMethodNoteText = null
        settingsSourceDemoBtn = null
        settingsSourceExternalBtn = null
        sensorInfoText = null
        proximityText = null
        lightText = null
        tiltText = null
        diagnosticsPanel = null
        diagnosticsToggleButton = null
        mascotView = null
        playerMascot = null
    }

    private fun renderScreen() {
        stopAmbientAnimations()
        clearViewRefs()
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
                setPadding(dp(20), dp(10), dp(20), dp(22))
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

        renderStatus()
        renderSensors()
        renderSensorPanels(force = true)
        updateProgressUi()
        if (resumed) startAmbientAnimations()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Api33Back.update(this)
        }
    }

    private fun buildPlayerScreen(rootHost: FrameLayout) {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(color(BG))
        }

        // 1. Dedicated top panel: brand header + Now Playing card + live sensor HUD.
        val topPanel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(color(BG))
            setPadding(dp(16), dp(8), dp(16), dp(10))
        }

        val header = horizontalRow().apply {
            gravity = Gravity.CENTER_VERTICAL
        }
        val brandTitle = text("PixelWave", 20f, true, pixelFont()).apply {
            setTextColor(color(TEXT_PRIMARY))
            gravity = Gravity.CENTER_VERTICAL
            maxLines = 1
            setAutoSizeTextTypeUniformWithConfiguration(
                14,
                20,
                1,
                android.util.TypedValue.COMPLEX_UNIT_SP
            )
            setPadding(0, 0, dp(8), 0)
        }
        header.addView(brandTitle, LinearLayout.LayoutParams(0, -2, 1f))

        val sourceChip = chipButton(
            if (demoMode) "Conectar" else "Reproductores",
            accent = demoMode
        ) {
            if (demoMode) exitDemoToConnect() else showSessionPicker()
        }.apply {
            contentDescription = if (demoMode) {
                "Salir del modo demo y conectar tu reproductor de música"
            } else {
                "Cambiar aplicación de música"
            }
        }
        sourceActionChip = sourceChip
        header.addView(sourceChip, LinearLayout.LayoutParams(-2, -2).apply {
            marginEnd = dp(8)
        })

        val settingsBtn = chipButton("Ajustes", accent = false) {
            settingsReturnScreen = Screen.PLAYER
            navigateTo(Screen.SETTINGS)
        }.apply {
            contentDescription = "Abrir ajustes"
        }
        header.addView(settingsBtn, LinearLayout.LayoutParams(-2, -2))
        topPanel.addView(header)
        topPanel.addView(space(8))

        // Now Playing Card
        val albumCard = horizontalRow().apply {
            background = panelBackground(SURFACE, BORDER, 12)
            setPadding(dp(10), dp(10), dp(10), dp(10))
            gravity = Gravity.CENTER_VERTICAL
        }
        val cover = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            clipToOutline = true
            outlineProvider = object : android.view.ViewOutlineProvider() {
                override fun getOutline(view: View, outline: android.graphics.Outline) {
                    outline.setRoundRect(0, 0, view.width, view.height, dp(8).toFloat())
                }
            }
        }
        albumCover = cover
        albumCard.addView(cover, LinearLayout.LayoutParams(dp(56), dp(56)))

        val details = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), 0, 0, 0)
        }
        val modeLbl = text("", 12f, true, bodyFont()).apply {
            setTextColor(color(AMBER))
            setPadding(0, 0, 0, dp(1))
        }
        val titleLbl = text("", 16f, true, bodyFont()).apply {
            setTextColor(color(TEXT_PRIMARY))
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, 0, 0, dp(1))
        }
        val artistLbl = text("", 14f, false, bodyFont()).apply {
            setTextColor(color(TEXT_SECONDARY))
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, 0, 0, 0)
        }
        val bar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 1000
            progressTintList = ColorStateList.valueOf(color(AMBER))
            progressBackgroundTintList = ColorStateList.valueOf(color(BORDER))
            isIndeterminate = false
            contentDescription = "Progreso de reproducción"
        }
        val timeLbl = text("", 12f, false, bodyFont()).apply {
            setTextColor(color(TEXT_SECONDARY))
            setPadding(0, dp(3), 0, 0)
        }
        albumModeText = modeLbl
        albumTitleText = titleLbl
        albumArtistText = artistLbl
        progressBar = bar
        progressTimeText = timeLbl

        details.addView(modeLbl, LinearLayout.LayoutParams(-1, -2))
        details.addView(titleLbl, LinearLayout.LayoutParams(-1, -2))
        details.addView(artistLbl, LinearLayout.LayoutParams(-1, -2))
        details.addView(bar, LinearLayout.LayoutParams(-1, dp(6)).apply { topMargin = dp(6) })
        details.addView(timeLbl, LinearLayout.LayoutParams(-1, -2))
        albumCard.addView(details, LinearLayout.LayoutParams(0, -2, 1f))
        topPanel.addView(albumCard, LinearLayout.LayoutParams(-1, -2))

        // Live Sensor HUD bar
        val hudRow = horizontalRow().apply {
            background = panelBackground(SURFACE, BORDER, 12)
            setPadding(dp(8), dp(6), dp(8), dp(6))
            gravity = Gravity.CENTER_VERTICAL
        }
        val gestureChip = chipButton(gestureChipLabel(), accent = false) {
            toggleGestures()
        }.apply {
            contentDescription = if (gesturesEnabled) {
                "Gestos con sensores activos. Toca para pausar"
            } else {
                "Gestos con sensores en pausa. Toca para activar"
            }
        }
        hudGestureToggleButton = gestureChip
        hudRow.addView(gestureChip, LinearLayout.LayoutParams(-2, -2).apply { marginEnd = dp(8) })

        val hudStatus = text(currentHudMessage(), 12f, false, bodyFont()).apply {
            setTextColor(color(TEXT_SECONDARY))
            maxLines = 2
            ellipsize = TextUtils.TruncateAt.END
            setPadding(0, 0, dp(6), 0)
        }
        hudStatusText = hudStatus
        hudRow.addView(hudStatus, LinearLayout.LayoutParams(0, -2, 1f))

        val calBtn = chipButton("Calibrar", accent = false) {
            beginTiltCalibration()
        }.apply {
            contentDescription = "Calibrar posición inicial del teléfono"
            visibility = if (gesturesEnabled && rotationSensor != null) View.VISIBLE else View.GONE
        }
        hudCalibrateButton = calBtn
        hudRow.addView(calBtn, LinearLayout.LayoutParams(-2, -2))
        topPanel.addView(hudRow, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })

        root.addView(topPanel, LinearLayout.LayoutParams(-1, -2))

        // 2. Proportional 1:1 Midnight Records stage (never stretched vertically!)
        val stageFrame = FrameLayout(this).apply {
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        }
        artworkControls = stageFrame

        val stageDrawable = drawableId("midnight_stage")
        val atlas = loadSpriteAtlas()
        val stageImg = ResponsiveStageImage().apply {
            setImageResource(
                if (atlas != null && stageDrawable != 0) stageDrawable else R.drawable.midnight_store
            )
            contentDescription = "Escenario Midnight Records con Suco"
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
        }
        artworkImage = stageImg
        stageFrame.addView(stageImg, FrameLayout.LayoutParams(-1, -1))

        if (atlas != null && stageDrawable != 0) {
            val mascot = SucoSpriteView(
                this,
                atlas,
                baseX = 170f,
                baseY = 410f,
                spriteSize = 110f,
                stageCoordinates = true,
                onPressChanged = { target ->
                    previousButton?.mascotPress = target == StageGeometry.PREVIOUS_X
                    playPauseButton?.mascotPress = target == StageGeometry.PLAY_X
                    nextButton?.mascotPress = target == StageGeometry.NEXT_X
                }
            ).apply {
                setMotionPreferences(reduceMotion, systemAnimationScale())
                setObservedPlayback(observedPlayback())
            }
            playerMascot = mascot
            mascotView = mascot
        }

        val rain = MidnightRain(this).apply { alpha = 0f; importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO }
        val lamp = MidnightLamp(this).apply { alpha = 0f; importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO }
        val vinyl = MidnightVinyl(this).apply { alpha = 0f; importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO }
        ambientRain = rain
        ambientLamp = lamp
        ambientVinyl = vinyl
        stageFrame.addView(rain, FrameLayout.LayoutParams(0, 0))
        stageFrame.addView(lamp, FrameLayout.LayoutParams(0, 0))
        stageFrame.addView(vinyl, FrameLayout.LayoutParams(0, 0))

        val prevBtn = artworkButton("Anterior", Icon.PREVIOUS) {
            sendCommand(MediaCommand.PREVIOUS, "botón anterior", fromGesture = false)
        }
        val playBtn = artworkButton("Reproducir o pausar", Icon.PLAY) {
            sendToggleCommand("botón reproducir o pausar", fromGesture = false)
        }
        val nxtBtn = artworkButton("Siguiente", Icon.NEXT) {
            sendCommand(MediaCommand.NEXT, "botón siguiente", fromGesture = false)
        }
        previousButton = prevBtn
        playPauseButton = playBtn
        nextButton = nxtBtn
        stageFrame.addView(prevBtn, FrameLayout.LayoutParams(0, 0))
        stageFrame.addView(playBtn, FrameLayout.LayoutParams(0, 0))
        stageFrame.addView(nxtBtn, FrameLayout.LayoutParams(0, 0))

        playerMascot?.let {
            it.translationZ = dp(12).toFloat()
            stageFrame.addView(it, FrameLayout.LayoutParams(-1, -1))
        }

        stageFrame.addOnLayoutChangeListener { _, left, top, right, bottom, _, _, _, _ ->
            layoutArtworkOverlays(right - left, bottom - top)
            updateControlAvailability()
        }

        root.addView(stageFrame, LinearLayout.LayoutParams(-1, 0, 1f))
        rootHost.addView(root, FrameLayout.LayoutParams(-1, -1))
        updateControlAvailability()
        refreshPlayerHudControls()
    }

    private fun buildNoSessionScreen(content: LinearLayout) {
        addRootTopBar(content, "Sin reproductor") {
            settingsReturnScreen = Screen.NO_SESSION
            navigateTo(Screen.SETTINGS)
        }
        content.addView(
            createWaitingMascot(R.drawable.suco_seated, connecting = false),
            centeredParams(220)
        )
        content.addView(text("Suco está esperando tu música", 18f, true, bodyFont()).apply {
            setTextColor(color(TEXT_PRIMARY))
            gravity = Gravity.CENTER
            setPadding(0, dp(10), 0, dp(4))
        })
        content.addView(text(
            "Abre Spotify, YouTube Music u otro reproductor en tu teléfono. PixelWave lo detectará automáticamente.",
            14f
        ).apply {
            setTextColor(color(TEXT_SECONDARY))
            gravity = Gravity.CENTER
        })

        val statusBox = text("", 14f).apply {
            setTextColor(color(TEXT_PRIMARY))
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = panelBackground(SURFACE, BORDER, 12)
        }
        noSessionStatusText = statusBox
        content.addView(statusBox, LinearLayout.LayoutParams(-1, -2).apply {
            topMargin = dp(12)
            bottomMargin = dp(10)
        })

        content.addView(button("Buscar reproductor activo", primary = true) {
            if (!hasNotificationAccess()) {
                connectReturnScreen = Screen.NO_SESSION
                navigateTo(Screen.CONNECT)
            } else {
                beginSessionDiscovery(resetRetries = true)
            }
        }, fullButtonParams())

        content.addView(button("Elegir reproductor de una lista") {
            showSessionPicker()
        }, fullButtonParams())

        content.addView(button("Probar en Modo Demo") {
            useDemoMode()
            navigateTo(Screen.PLAYER)
        }, fullButtonParams())

        content.addView(text(
            "Sin sonido propio, sin acceso a red y con control táctil o por sensores.",
            12f
        ).apply {
            setTextColor(color(TEXT_SECONDARY))
            gravity = Gravity.CENTER
            setPadding(0, dp(12), 0, 0)
        })
    }

    private fun buildConnectScreen(content: LinearLayout) {
        if (connectReturnScreen != null) {
            addSubPageHeader(content, "Conectar música") { handleBackNavigation() }
        } else {
            addRootTopBar(content, "Conectar música") {
                settingsReturnScreen = Screen.CONNECT
                navigateTo(Screen.SETTINGS)
            }
        }
        content.addView(
            createWaitingMascot(R.drawable.suco_seated, connecting = true),
            centeredParams(220)
        )
        content.addView(text("Tu música, con Suco", 18f, true, bodyFont()).apply {
            setTextColor(color(TEXT_PRIMARY))
            gravity = Gravity.CENTER
            setPadding(0, dp(10), 0, dp(4))
        })
        content.addView(text(
            "Android pide acceso a notificaciones para detectar qué música está sonando. PixelWave no lee ni guarda tus notificaciones.",
            14f
        ).apply {
            setTextColor(color(TEXT_SECONDARY))
            gravity = Gravity.CENTER
        })

        val statusCard = text("", 13f).apply {
            setTextColor(color(TEXT_SECONDARY))
            setPadding(dp(14), dp(10), dp(14), dp(10))
            background = panelBackground(SURFACE, BORDER, 12)
        }
        connectStatusText = statusCard
        content.addView(statusCard, LinearLayout.LayoutParams(-1, -2).apply {
            topMargin = dp(12)
            bottomMargin = dp(6)
        })
        updateConnectStatusText(hasNotificationAccess(), PixelWaveNotificationListener.connected)

        content.addView(button("Activar acceso en Android", primary = true) {
            awaitingPermissionGrant = true
            openNotificationAccessSettings()
        }, fullButtonParams())

        content.addView(button("Probar en Modo Demo") {
            awaitingPermissionGrant = false
            connectReturnScreen = null
            useDemoMode()
            navigateTo(Screen.PLAYER)
        }, fullButtonParams())

        content.addView(text(
            "Activa el interruptor de PixelWave y pulsa Atrás para conectar tu música enseguida. Puedes desactivarlo cuando quieras en Ajustes de Android.",
            12f
        ).apply {
            setTextColor(color(TEXT_SECONDARY))
            gravity = Gravity.CENTER
            setPadding(0, dp(12), 0, 0)
        })
    }

    private fun buildGuideScreen(content: LinearLayout) {
        addSubPageHeader(content, "Guía de gestos") { handleBackNavigation() }
        content.addView(text(
            "Puedes controlar la música moviendo el teléfono o usando los botones de la mesa de Suco.",
            14f
        ).apply {
            setTextColor(color(TEXT_SECONDARY))
            setPadding(0, 0, 0, dp(6))
        })

        listOf(
            Triple(
                "Pista anterior",
                "Inclina el teléfono unos 30° a la izquierda desde tu postura normal.",
                "Regresa a la posición central para preparar el siguiente gesto."
            ),
            Triple(
                "Reproducir o pausar",
                "Cubre el sensor superior con tu mano entre 0,3 y 1,6 s y retírala.",
                "Funciona con el sensor de proximidad o con luz ambiental."
            ),
            Triple(
                "Siguiente pista",
                "Inclina el teléfono unos 30° a la derecha desde tu postura normal.",
                "Disponible cuando tu reproductor admite avanzar de pista."
            )
        ).forEach { (title, body, detail) ->
            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(dp(14), dp(12), dp(14), dp(12))
                background = panelBackground(SURFACE, BORDER, 12)
            }
            card.addView(text(title, 16f, true, bodyFont()).apply {
                setTextColor(color(AMBER))
                setPadding(0, 0, 0, dp(4))
            })
            card.addView(text(body, 14f).apply {
                setTextColor(color(TEXT_PRIMARY))
                setPadding(0, 0, 0, dp(4))
            })
            card.addView(text(detail, 12f).apply {
                setTextColor(color(TEXT_SECONDARY))
                setPadding(0, 0, 0, 0)
            })
            content.addView(card, LinearLayout.LayoutParams(-1, -2).apply {
                topMargin = dp(10)
            })
        }

        content.addView(text(
            "Consejo: si el gesto por luz responde a sombras, cambia al sensor de proximidad en Ajustes.",
            12f
        ).apply {
            setTextColor(color(TEXT_SECONDARY))
            setPadding(0, dp(14), 0, dp(6))
        })

        val hasPlayablePlayer = demoMode || (hasNotificationAccess() && selectedController != null)
        content.addView(button(
            if (hasPlayablePlayer) "Volver al reproductor" else "Practicar en Modo Demo",
            primary = true
        ) {
            if (!hasPlayablePlayer) useDemoMode()
            navigateTo(Screen.PLAYER)
        }, fullButtonParams())
    }

    private fun buildSettingsScreen(content: LinearLayout) {
        addSubPageHeader(content, "Ajustes") { handleBackNavigation() }

        // Card 1: Music Source
        val sourceCard = settingsCard("Fuente de música")
        val sourceSegment = horizontalRow().apply { gravity = Gravity.CENTER_VERTICAL }
        val extBtn = segmentButton("Reproductor", !demoMode) {
            switchToExternalSourceFromSettings()
        }
        val demoBtn = segmentButton("Modo Demo", demoMode) {
            useDemoMode()
            refreshSettingsSourceUi()
            refreshSettingsCalibrationState()
        }
        settingsSourceExternalBtn = extBtn
        settingsSourceDemoBtn = demoBtn
        sourceSegment.addView(extBtn, LinearLayout.LayoutParams(0, -1, 1f).apply { marginEnd = dp(8) })
        sourceSegment.addView(demoBtn, LinearLayout.LayoutParams(0, -1, 1f))
        sourceCard.addView(sourceSegment, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })

        val srcStatus = text("", 13f).apply {
            setTextColor(color(TEXT_SECONDARY))
            setPadding(0, dp(10), 0, dp(4))
        }
        sourceStatusText = srcStatus
        sourceCard.addView(srcStatus)

        val extActionBtn = button("Cambiar reproductor") {
            if (hasNotificationAccess()) showSessionPicker()
            else {
                awaitingPermissionGrant = true
                connectReturnScreen = Screen.SETTINGS
                openNotificationAccessSettings()
            }
        }
        settingsExternalButton = extActionBtn
        sourceCard.addView(extActionBtn, fullButtonParams())

        val goPlayerBtn = button("Ir al reproductor", primary = true) {
            navigateTo(Screen.PLAYER)
        }
        settingsGoPlayerButton = goPlayerBtn
        sourceCard.addView(goPlayerBtn, fullButtonParams())
        content.addView(sourceCard, cardParams())

        // Card 2: Sensor Gestures
        val gestureCard = settingsCard("Control por sensores")
        gestureCard.addView(switchRow(
            title = "Gestos con sensores",
            subtitle = "Inclinación lateral y mano sobre el teléfono",
            checked = gesturesEnabled
        ) { checked ->
            if (gesturesEnabled != checked) toggleGestures()
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6) })

        gestureCard.addView(text("Gesto de reproducir o pausar", 14f, true, bodyFont()).apply {
            setTextColor(color(TEXT_PRIMARY))
            setPadding(0, dp(12), 0, dp(6))
        })

        val methodSegment = horizontalRow().apply { gravity = Gravity.CENTER_VERTICAL }
        val proxBtn = segmentButton(
            "Proximidad",
            playPauseGestureMethod == PlayPauseGestureMethod.PROXIMITY,
            enabled = proximitySensor != null
        ) {
            selectPlayPauseMethod(PlayPauseGestureMethod.PROXIMITY)
        }
        val lightBtn = segmentButton(
            "Luz ambiental",
            playPauseGestureMethod == PlayPauseGestureMethod.LIGHT,
            enabled = lightSensor != null
        ) {
            selectPlayPauseMethod(PlayPauseGestureMethod.LIGHT)
        }
        settingsMethodProximityBtn = proxBtn
        settingsMethodLightBtn = lightBtn
        methodSegment.addView(proxBtn, LinearLayout.LayoutParams(0, -1, 1f).apply { marginEnd = dp(8) })
        methodSegment.addView(lightBtn, LinearLayout.LayoutParams(0, -1, 1f))
        gestureCard.addView(methodSegment)

        val methodNote = text("", 12f).apply {
            setTextColor(color(TEXT_SECONDARY))
            setPadding(0, dp(6), 0, dp(4))
        }
        settingsMethodNoteText = methodNote
        gestureCard.addView(methodNote)

        gestureCard.addView(switchRow(
            title = "Invertir inclinación",
            subtitle = "Intercambia izquierda y derecha",
            checked = invertTiltDirection
        ) { checked ->
            if (invertTiltDirection != checked) toggleTiltDirection()
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })

        val gestureActionsRow = horizontalRow().apply { gravity = Gravity.CENTER_VERTICAL }
        val calBtn = button("Calibrar centro") {
            beginCalibrationFromSettings()
        }
        settingsCalibrateButton = calBtn
        val guideBtn = button("Guía de uso") {
            navigateTo(Screen.GUIDE)
        }
        gestureActionsRow.addView(calBtn, LinearLayout.LayoutParams(0, -1, 1f).apply { marginEnd = dp(8) })
        gestureActionsRow.addView(guideBtn, LinearLayout.LayoutParams(0, -1, 1f))
        gestureCard.addView(gestureActionsRow, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) })

        // Live Sensor Monitor Accordion
        val diagContainer = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = panelBackground(BG, BORDER, 10)
            visibility = if (settingsDiagnosticsVisible) View.VISIBLE else View.GONE
        }
        diagnosticsPanel = diagContainer

        val sInfo = text("", 12f)
        val pText = text("", 12f)
        val lText = text("", 12f)
        val tText = text("", 12f)
        sensorInfoText = sInfo
        proximityText = pText
        lightText = lText
        tiltText = tText
        listOf(sInfo, pText, lText, tText).forEach { diag ->
            diag.setTextColor(color(TEXT_SECONDARY))
            diag.setPadding(0, dp(4), 0, dp(4))
            diagContainer.addView(diag)
        }

        val diagBtn = button(
            if (settingsDiagnosticsVisible) "Ocultar monitor de sensores" else "Monitor de sensores en vivo"
        ) {
            settingsDiagnosticsVisible = !settingsDiagnosticsVisible
            diagContainer.visibility = if (settingsDiagnosticsVisible) View.VISIBLE else View.GONE
            diagnosticsToggleButton?.text = if (settingsDiagnosticsVisible) {
                "Ocultar monitor de sensores"
            } else {
                "Monitor de sensores en vivo"
            }
            if (settingsDiagnosticsVisible) {
                startSensorsIfEligible()
                renderSensors()
                renderSensorPanels(force = true)
            } else {
                stopSensorsAndReset()
            }
        }
        diagnosticsToggleButton = diagBtn
        gestureCard.addView(diagBtn, fullButtonParams())
        gestureCard.addView(diagContainer, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
        content.addView(gestureCard, cardParams())

        // Card 3: Stage and Accessibility
        val appearanceCard = settingsCard("Escenario y movimiento")
        appearanceCard.addView(switchRow(
            title = "Efectos ambientales",
            subtitle = "Lluvia, luz de lámpara y brillo de vinilo",
            checked = ambientAnimationsEnabled
        ) { checked ->
            ambientAnimationsEnabled = checked
            savePreferences()
            if (checked && !reduceMotion) startAmbientAnimations() else stopAmbientAnimations()
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(6) })

        appearanceCard.addView(switchRow(
            title = "Reducir movimiento",
            subtitle = "Mantiene quietos a Suco y la escena",
            checked = reduceMotion
        ) { checked ->
            reduceMotion = checked
            savePreferences()
            if (checked) stopAmbientAnimations() else startAmbientAnimations()
            updateMascotMotionPreferences()
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
        content.addView(appearanceCard, cardParams())

        refreshSettingsSourceUi()
        refreshSettingsCalibrationState()
        refreshMethodSelectorUi()
    }

    private fun switchToExternalSourceFromSettings() {
        if (!demoMode) {
            if (hasNotificationAccess()) {
                beginSessionDiscovery(resetRetries = true)
                refreshSettingsSourceUi()
            } else {
                awaitingPermissionGrant = true
                connectReturnScreen = Screen.SETTINGS
                openNotificationAccessSettings()
            }
            return
        }
        if (hasNotificationAccess()) {
            activateExternalMode(keepSettings = true)
        } else {
            demoExplicitlyChosen = false
            demoPlaying = false
            demoMode = false
            savePreferences()
            connectReturnScreen = Screen.SETTINGS
            navigateTo(Screen.CONNECT)
        }
    }

    private fun exitDemoToConnect() {
        demoExplicitlyChosen = false
        demoPlaying = false
        savePreferences()
        if (hasNotificationAccess()) {
            activateExternalMode(keepSettings = false)
        } else {
            demoMode = false
            connectReturnScreen = null
            navigateTo(Screen.CONNECT)
        }
    }

    private fun settingsCard(title: String): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(14), dp(14), dp(14), dp(14))
        background = panelBackground(SURFACE, BORDER, 12)
        addView(text(title, 16f, true, bodyFont()).apply {
            setTextColor(color(TEXT_PRIMARY))
            setPadding(0, 0, 0, dp(2))
        })
    }

    private fun cardParams(): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) }

    private fun switchRow(
        title: String,
        subtitle: String,
        checked: Boolean,
        onToggle: (Boolean) -> Unit
    ): LinearLayout {
        val row = horizontalRow().apply {
            background = panelBackground(SURFACE_ALT, BORDER, 10)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(56)
            isClickable = true
            isFocusable = false
        }
        val labels = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, 0, dp(10), 0)
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        }
        labels.addView(text(title, 14f, true, bodyFont()).apply {
            setTextColor(color(TEXT_PRIMARY))
            setPadding(0, 0, 0, dp(2))
        })
        labels.addView(text(subtitle, 12f, false, bodyFont()).apply {
            setTextColor(color(TEXT_SECONDARY))
            setPadding(0, 0, 0, 0)
        })
        row.addView(labels, LinearLayout.LayoutParams(0, -2, 1f))

        val sw = Switch(this).apply {
            isChecked = checked
            text = ""
            contentDescription = "$title. $subtitle"
            trackDrawable = getDrawable(R.drawable.gesture_toggle_track)
            thumbDrawable = getDrawable(R.drawable.gesture_toggle_thumb)
            trackTintList = null
            thumbTintList = null
            minWidth = dp(52)
            minHeight = dp(48)
            setOnCheckedChangeListener { _, isChecked -> onToggle(isChecked) }
        }
        row.setOnClickListener { sw.toggle() }
        row.addView(sw, LinearLayout.LayoutParams(-2, -2))
        return row
    }

    private fun addRootTopBar(content: LinearLayout, title: String, onSettings: () -> Unit) {
        val header = horizontalRow().apply {
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(48)
        }
        header.addView(text(title, 20f, true, pixelFont()).apply {
            setTextColor(color(TEXT_PRIMARY))
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, dp(8), 0)
        }, LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(chipButton("Ajustes", accent = false, onClick = onSettings).apply {
            contentDescription = "Abrir ajustes"
        }, LinearLayout.LayoutParams(-2, -2))
        content.addView(header)
        content.addView(space(10))
    }

    private fun addSubPageHeader(content: LinearLayout, title: String, onBack: () -> Unit) {
        val header = horizontalRow().apply {
            gravity = Gravity.CENTER_VERTICAL
            minimumHeight = dp(48)
        }
        val back = button("‹") { onBack() }.apply {
            contentDescription = "Volver"
            textSize = 24f
            minWidth = dp(48)
            minHeight = dp(48)
        }
        header.addView(back, LinearLayout.LayoutParams(-2, -2))
        header.addView(text(title, 20f, true, pixelFont()).apply {
            setTextColor(color(TEXT_PRIMARY))
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), 0, 0, 0)
        }, LinearLayout.LayoutParams(0, -2, 1f))
        content.addView(header)
        content.addView(space(10))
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
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
                contentDescription = if (connecting) {
                    "Suco sentado esperando para conectar tu música"
                } else {
                    "Suco sentado descansando"
                }
                setMotionPreferences(reduceMotion, systemAnimationScale())
            }
        }
        return ImageView(this).apply {
            mascotView = this
            setImageResource(fallbackDrawable)
            scaleType = ImageView.ScaleType.FIT_CENTER
            contentDescription = if (connecting) {
                "Suco listo para conectar tu música"
            } else {
                "Suco está sentado esperando"
            }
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
        val label = mediaCommandLabel(command)
        val feedback = if (demoMode) "Demo: $label." else "Enviado: $label."
        setCommandFeedback(feedback)
        val targetX = when (command) {
            MediaCommand.PREVIOUS -> StageGeometry.PREVIOUS_X
            MediaCommand.NEXT -> StageGeometry.NEXT_X
            else -> StageGeometry.PLAY_X
        }
        playerMascot?.commandAccepted(targetX)
    }

    private fun navigateTo(screen: Screen) {
        if (screen != currentScreen &&
            (currentScreen == Screen.PLAYER || currentScreen == Screen.SETTINGS)
        ) {
            stopSensorsAndReset()
        }
        if (screen != Screen.PLAYER) mainHandler.removeCallbacks(progressTick)
        if (currentScreen == Screen.CONNECT && screen != Screen.CONNECT) connectReturnScreen = null
        currentScreen = screen
        renderScreen()
        if (screen == Screen.PLAYER || (screen == Screen.SETTINGS && settingsDiagnosticsVisible)) {
            startSensorsIfEligible()
        }
    }

    private fun openNotificationAccessSettings() {
        val detailIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).apply {
                putExtra(
                    Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME,
                    permissionComponent.flattenToString()
                )
            }
        } else null

        if (detailIntent != null) {
            try {
                startActivity(detailIntent)
                return
            } catch (_: ActivityNotFoundException) {
                // Fall back to general Notification Listener settings below.
            } catch (_: SecurityException) {
                // Fall back to general Notification Listener settings below.
            }
        }
        try {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        } catch (_: ActivityNotFoundException) {
            awaitingPermissionGrant = false
            Toast.makeText(
                this,
                "Abre Ajustes del teléfono y busca Acceso a notificaciones para activar PixelWave.",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun activateExternalMode(keepSettings: Boolean = false) {
        if (!hasNotificationAccess()) {
            connectReturnScreen = if (currentScreen == Screen.SETTINGS) Screen.SETTINGS else Screen.NO_SESSION
            navigateTo(Screen.CONNECT)
            return
        }
        val returnToSettings = keepSettings || connectReturnScreen == Screen.SETTINGS
        demoExplicitlyChosen = false
        demoPlaying = false
        demoMode = false
        savePreferences()
        sessionUnavailableMessage = null
        clearSelectedController()
        resetForContextChange()
        if (returnToSettings) navigateTo(Screen.SETTINGS)
        else navigateTo(Screen.NO_SESSION)
        beginSessionDiscovery(resetRetries = true)
        refreshSettingsSourceUi()
    }

    private fun useDemoMode() {
        demoExplicitlyChosen = true
        savePreferences()
        if (!demoMode) {
            sessionPickerDialog?.dismiss()
            cancelSessionDiscoveryRetries()
            unregisterActiveSessionsListener()
            demoMode = true
            sessionUnavailableMessage = null
            clearSelectedController()
            resetForContextChange()
        }
        renderStatus()
        refreshSettingsSourceUi()
        refreshSettingsCalibrationState()
    }

    private fun refreshSettingsSourceUi() {
        if (currentScreen != Screen.SETTINGS) return
        val sourceSummary = if (demoMode) {
            "Activo: Modo Demo (3 pistas de muestra sin audio real)."
        } else if (!hasNotificationAccess()) {
            "Falta conceder el permiso de notificaciones en Android."
        } else {
            val ctrl = selectedController
            if (ctrl == null) {
                "Activo: Reproductores del teléfono (ninguno conectado ahora)."
            } else {
                "Conectado a ${appDisplayName(ctrl.packageName)}."
            }
        }
        sourceStatusText?.text = sourceSummary

        settingsSourceDemoBtn?.let { styleSegmentButton(it, demoMode, true) }
        settingsSourceExternalBtn?.let { styleSegmentButton(it, !demoMode, true) }

        settingsExternalButton?.apply {
            if (demoMode) {
                visibility = View.GONE
            } else {
                visibility = View.VISIBLE
                text = if (hasNotificationAccess()) "Elegir reproductor" else "Activar acceso en Android"
            }
        }
        settingsGoPlayerButton?.visibility =
            if (demoMode || (hasNotificationAccess() && selectedController != null)) View.VISIBLE else View.GONE
    }

    private fun refreshSettingsCalibrationState() {
        if (currentScreen != Screen.SETTINGS) return
        settingsCalibrateButton?.isEnabled = canCalibrateFromCurrentSource()
    }

    private fun refreshMethodSelectorUi() {
        if (currentScreen != Screen.SETTINGS) return
        settingsMethodProximityBtn?.let {
            styleSegmentButton(
                it,
                playPauseGestureMethod == PlayPauseGestureMethod.PROXIMITY,
                proximitySensor != null
            )
        }
        settingsMethodLightBtn?.let {
            styleSegmentButton(
                it,
                playPauseGestureMethod == PlayPauseGestureMethod.LIGHT,
                lightSensor != null
            )
        }
        settingsMethodNoteText?.text = when {
            proximitySensor == null && lightSensor == null ->
                "Este teléfono no incluye sensor de proximidad ni de luz ambiental."
            playPauseGestureMethod == PlayPauseGestureMethod.PROXIMITY ->
                "Usa el sensor superior: pasa la mano cerca y retírala."
            else ->
                "Usa el sensor de luz (experimental): cubre bien el frente del teléfono y descúbrelo. Las sombras pueden activarlo."
        }
    }

    private fun startAmbientAnimations() {
        if (!resumed || !ambientAnimationsEnabled || reduceMotion || ambientAnimators.isNotEmpty()) return
        if (!android.animation.ValueAnimator.areAnimatorsEnabled()) return
        fun animated(
            target: View,
            property: String,
            from: Float,
            to: Float,
            durationMs: Long,
            reverse: Boolean = false
        ): ObjectAnimator = ObjectAnimator.ofFloat(target, property, from, to).apply {
            duration = durationMs
            repeatCount = ObjectAnimator.INFINITE
            repeatMode = if (reverse) ObjectAnimator.REVERSE else ObjectAnimator.RESTART
            interpolator = if (reverse) AccelerateDecelerateInterpolator() else LinearInterpolator()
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
        val lamp = ambientLamp ?: return
        val rain = ambientRain ?: return
        val vinyl = ambientVinyl ?: return
        if (currentScreen != Screen.PLAYER) return

        rain.alpha = 1f
        lamp.alpha = .25f
        ambientVinylWasPlaying = observedPlayback()
        val animations = mutableListOf(
            animated(rain, "phase", 0f, 1f, 3100L),
            animated(lamp, "alpha", .25f, .65f, 2200L, true)
        )
        if (ambientVinylWasPlaying) {
            vinyl.alpha = 1f
            animations.add(animated(vinyl, "phase", 0f, 1f, 2600L))
        }
        ambientAnimators = animations
    }

    private fun stopAmbientAnimations() {
        ambientAnimators.forEach { it.cancel() }
        ambientAnimators = emptyList()
        mascotView?.translationY = 0f
        ambientLamp?.alpha = 0f
        ambientRain?.alpha = 0f
        ambientVinyl?.alpha = 0f
    }

    private fun updateProgressUi() {
        val bar = progressBar ?: return
        val timeLbl = progressTimeText ?: return
        if (currentScreen != Screen.PLAYER) return
        mainHandler.removeCallbacks(progressTick)

        if (demoMode) {
            bar.isIndeterminate = false
            bar.progress = ((demoPositionMs.toDouble() / DEMO_TRACK_DURATION_MS) * 1000).toInt()
                .coerceIn(0, 1000)
            timeLbl.text = "${formatTime(demoPositionMs)} / ${formatTime(DEMO_TRACK_DURATION_MS)} · Muestra visual"
            if (resumed && demoPlaying) {
                mainHandler.postDelayed(progressTick, 1_000L)
            }
            return
        }

        val duration = metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L
        val state = playbackState
        val position = state?.position ?: PlaybackState.PLAYBACK_POSITION_UNKNOWN
        if (duration <= 0L || position < 0L || state == null) {
            bar.isIndeterminate = false
            bar.progress = 0
            timeLbl.text = "Tiempo no informado por el reproductor"
            return
        }
        bar.isIndeterminate = false
        val adjustedPosition = if (state.state == PlaybackState.STATE_PLAYING) {
            val updatedAt = state.lastPositionUpdateTime
            val elapsed = if (updatedAt > 0L) {
                (SystemClock.elapsedRealtime() - updatedAt).coerceAtLeast(0L)
            } else 0L
            position + (elapsed * state.playbackSpeed).toLong()
        } else position
        val bounded = adjustedPosition.coerceIn(0L, duration)
        bar.progress = ((bounded.toDouble() / duration) * 1000).toInt()
        timeLbl.text = "${formatTime(bounded)} / ${formatTime(duration)}"
        if (resumed && state.state == PlaybackState.STATE_PLAYING) {
            mainHandler.postDelayed(progressTick, 1_000L)
        }
    }

    private fun formatTime(timeMillis: Long): String {
        val totalSeconds = (timeMillis / 1000L).coerceAtLeast(0L)
        return "%d:%02d".format(totalSeconds / 60L, totalSeconds % 60L)
    }

    private fun updateControlAvailability() {
        if (currentScreen != Screen.PLAYER) return
        val prev = previousButton ?: return
        val playBtn = playPauseButton ?: return
        val next = nextButton ?: return
        val state = playbackState

        prev.isEnabled = demoMode ||
            ((state?.actions ?: 0L) and PlaybackState.ACTION_SKIP_TO_PREVIOUS) != 0L
        next.isEnabled = demoMode ||
            ((state?.actions ?: 0L) and PlaybackState.ACTION_SKIP_TO_NEXT) != 0L
        val isPlaying = observedPlayback()
        playBtn.contentDescription = if (isPlaying) "Pausar" else "Reproducir"
        playBtn.isEnabled = demoMode || state != null &&
            (state.actions and (PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE) != 0L)
        playBtn.icon = if (isPlaying) Icon.PAUSE else Icon.PLAY
    }

    private fun toggleGestures() {
        gesturesEnabled = !gesturesEnabled
        savePreferences()
        proximityStatus = if (gesturesEnabled) {
            "Listo: acerca y retira la mano sobre el sensor."
        } else {
            "Gestos en pausa."
        }
        tiltStatus = if (gesturesEnabled) {
            "Calibra tu posición inicial o mantén el teléfono quieto."
        } else {
            "Gestos en pausa."
        }
        stopSensorsAndReset()
        startSensorsIfEligible()
        refreshPlayerHudControls()
        refreshSettingsCalibrationState()
        renderSensorPanels(force = true)
    }

    private fun beginTiltCalibration() {
        if (!gesturesEnabled || rotationSensor == null) return
        if (!rotationSensorRegistered) {
            tiltStatus = "Esperando lectura del sensor de inclinación."
            refreshPlayerHudControls()
            renderSensorPanels(force = true)
            return
        }
        tiltDetector.beginCalibration()
        tiltStatus = "Calibrando: mantén el teléfono quieto un instante."
        setCommandFeedback("Calibrando posición central...")
        refreshPlayerHudControls()
        renderSensorPanels(force = true)
    }

    private fun beginCalibrationFromSettings() {
        if (!canCalibrateFromCurrentSource()) return
        navigateTo(Screen.PLAYER)
        if (rotationSensorRegistered) {
            beginTiltCalibration()
        } else {
            tiltStatus = "No se pudo activar el sensor de inclinación."
            refreshPlayerHudControls()
            renderSensorPanels(force = true)
        }
    }

    private fun canCalibrateFromCurrentSource(): Boolean =
        gesturesEnabled && rotationSensor != null &&
            (demoMode || (hasNotificationAccess() && selectedController != null))

    private fun selectPlayPauseMethod(requested: PlayPauseGestureMethod) {
        if (requested == playPauseGestureMethod) return
        val nextSensor = if (requested == PlayPauseGestureMethod.PROXIMITY) proximitySensor else lightSensor
        if (nextSensor == null) {
            refreshMethodSelectorUi()
            return
        }
        playPauseGestureMethod = requested
        savePreferences()
        stopSensorsAndReset()
        proximityStatus = if (requested == PlayPauseGestureMethod.PROXIMITY) {
            "Proximidad activa; esperando mano cerca del sensor."
        } else {
            "En pausa: se eligió luz ambiental."
        }
        lightStatus = if (requested == PlayPauseGestureMethod.LIGHT) {
            "Luz ambiental activa; requiere ambiente iluminado."
        } else {
            "En pausa: se eligió proximidad."
        }
        startSensorsIfEligible()
        refreshMethodSelectorUi()
        renderSensors()
        renderSensorPanels(force = true)
    }

    private fun toggleTiltDirection() {
        invertTiltDirection = !invertTiltDirection
        savePreferences()
        tiltStatus = "Dirección ${if (invertTiltDirection) "invertida" else "estándar"}; calibración conservada."
        renderSensorPanels(force = true)
    }

    private fun gestureChipLabel(): String =
        if (gesturesEnabled) "● Gestos ON" else "○ Gestos OFF"

    private fun currentHudMessage(): String {
        val feedback = lastCommandFeedback
        if (!feedback.isNullOrBlank()) return feedback
        if (!gesturesEnabled) return "Sensores en pausa · toca Gestos para activar"
        return when {
            rotationSensor != null && !tiltDetector.isCalibrated ->
                "Calibrando: mantén quieto..."
            rotationSensor != null && tiltDetector.isArmed ->
                "Listo: inclina o cubre arriba"
            rotationSensor != null && tiltDetector.isCalibrated ->
                "Vuelve al centro un segundo"
            else ->
                "Cubre arriba para pausar"
        }
    }

    private fun setCommandFeedback(message: String) {
        lastCommandFeedback = message
        refreshPlayerHudControls()
        hudStatusText?.announceForAccessibility(message)
    }

    private fun refreshPlayerHudControls() {
        if (currentScreen != Screen.PLAYER) return
        hudGestureToggleButton?.apply {
            text = gestureChipLabel()
            setTextColor(color(if (gesturesEnabled) MINT else TEXT_SECONDARY))
            contentDescription = if (gesturesEnabled) {
                "Gestos con sensores activos. Toca para pausar"
            } else {
                "Gestos con sensores en pausa. Toca para activar"
            }
        }
        hudCalibrateButton?.visibility =
            if (gesturesEnabled && rotationSensor != null) View.VISIBLE else View.GONE
        hudStatusText?.text = currentHudMessage()
        sourceActionChip?.apply {
            text = if (demoMode) "Conectar" else "Reproductores"
            styleChipButton(this, accent = demoMode)
        }
    }

    private fun updateConnectStatusText(accessGranted: Boolean, connected: Boolean) {
        connectStatusText?.text = notificationAccessDescription(accessGranted, connected)
    }

    private fun notificationAccessDescription(accessGranted: Boolean, connected: Boolean): String =
        when {
            !accessGranted ->
                "Permiso pendiente. PixelWave no lee ni guarda tus notificaciones."
            connected ->
                "Permiso activo y servicio conectado."
            else ->
                "Permiso concedido; esperando conexión del sistema."
        }

    private fun hasNotificationAccess(): Boolean {
        return try {
            notificationManager.isNotificationListenerAccessGranted(permissionComponent)
        } catch (_: SecurityException) {
            false
        }
    }

    private fun appDisplayName(packageName: String): String {
        return try {
            val info = packageManager.getApplicationInfo(packageName, 0)
            packageManager.getApplicationLabel(info).toString()
        } catch (_: PackageManager.NameNotFoundException) {
            packageName
        } catch (_: SecurityException) {
            packageName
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
            noSessionStatusText?.text = "No hay reproductores activos ahora. Abre uno y vuelve aquí."
            if (currentScreen == Screen.PLAYER || currentScreen == Screen.SETTINGS) {
                Toast.makeText(this, "No se detectaron otros reproductores activos.", Toast.LENGTH_SHORT).show()
            }
            return
        }
        if (sessionPickerDialog?.isShowing == true) return
        val labels = try {
            sessions.map { controller ->
                val appName = appDisplayName(controller.packageName)
                val state = controller.playbackState?.let { playbackLabel(it.state) } ?: "en espera"
                val title = controller.metadata?.getString(MediaMetadata.METADATA_KEY_TITLE)
                    ?.takeIf { it.isNotBlank() }
                if (title != null) "$appName ($state) · $title" else "$appName ($state)"
            }.toTypedArray()
        } catch (_: SecurityException) {
            updateConnectStatusText(hasNotificationAccess(), PixelWaveNotificationListener.connected)
            showUnavailableSession(
                "Acceso retirado durante la búsqueda.",
                "Acción sin confirmar: falta el permiso de acceso."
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
                "Falta el permiso de notificaciones; no hay reproductor seleccionado.",
                "Acción sin confirmar: falta el permiso de acceso."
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
                "Ese reproductor ya no está activo. Intenta buscar de nuevo.",
                "No se envió ninguna acción."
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
                "Acceso retirado al conectar. Concede el permiso e intenta otra vez.",
                "Acción sin confirmar: falta el permiso de acceso."
            )
            return
        }
        sessionUnavailableMessage = null
        sessionPickerDialog?.dismiss()
        connectReturnScreen = null
        lastCommandFeedback = null
        proximityStatus = "Conectado; listo para detectar el paso de la mano."
        tiltStatus = "Conectado; calibrando posición inicial."
        renderSensorPanels(force = true)
        renderStatus()
        navigateTo(if (returnToSettings) Screen.SETTINGS else Screen.PLAYER)
        startSensorsIfEligible()
    }

    private fun refreshSessions() {
        if (!resumed || demoMode || !::mediaSessionManager.isInitialized) return
        if (!hasNotificationAccess()) {
            updateConnectStatusText(false, PixelWaveNotificationListener.connected)
            unregisterActiveSessionsListener()
            showUnavailableSession(
                "Permiso retirado; concede el acceso para buscar reproductores.",
                "Acción sin confirmar: falta el permiso de acceso."
            )
            return
        }
        val activeSessions = queryActiveSessions() ?: return
        handleActiveSessionsChanged(activeSessions)
    }

    private fun queryActiveSessions(): List<MediaController>? {
        if (demoMode || !hasNotificationAccess()) {
            updateConnectStatusText(hasNotificationAccess(), PixelWaveNotificationListener.connected)
            unregisterActiveSessionsListener()
            showUnavailableSession(
                "Permiso pendiente; concede el acceso para consultar reproductores.",
                "Acción sin confirmar: falta el permiso de acceso."
            )
            return null
        }
        return try {
            mediaSessionManager.getActiveSessions(permissionComponent)
        } catch (_: SecurityException) {
            updateConnectStatusText(false, PixelWaveNotificationListener.connected)
            unregisterActiveSessionsListener()
            showUnavailableSession(
                "No se puede detectar la música hasta conceder el acceso.",
                "Acción sin confirmar: falta el permiso de acceso."
            )
            null
        }
    }

    private fun beginSessionDiscovery(resetRetries: Boolean) {
        if (!resumed || demoMode || demoExplicitlyChosen) return
        if (!hasNotificationAccess()) {
            connectReturnScreen = if (currentScreen == Screen.SETTINGS) Screen.SETTINGS else null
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
            updateConnectStatusText(false, PixelWaveNotificationListener.connected)
            showUnavailableSession(
                "Permiso retirado; no se reciben cambios de reproductores.",
                "Acción sin confirmar: falta el permiso de acceso."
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
            updateConnectStatusText(false, PixelWaveNotificationListener.connected)
            unregisterActiveSessionsListener()
            showUnavailableSession(
                "Permiso retirado; concede el acceso para continuar.",
                "Acción sin confirmar: falta el permiso de acceso."
            )
            return
        }
        activeSessionCount = sessions.size
        val selected = selectedController
        val lostSelected = selected != null && sessions.none { it.sessionToken == selected.sessionToken }
        if (lostSelected) {
            showUnavailableSession(
                "El reproductor anterior se cerró; buscando otro activo.",
                "El reproductor dejó de estar disponible."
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
        val choice = try {
            MediaSessionAutoSelector.choose(sessions.map { controller ->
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
            })
        } catch (_: SecurityException) {
            updateConnectStatusText(hasNotificationAccess(), PixelWaveNotificationListener.connected)
            if (!hasNotificationAccess()) revokeSessionAccess()
            return
        }
        when (choice) {
            AutoSessionChoice.None -> {
                ambiguitySignature = null
                renderStatus()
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
                    "El reproductor seleccionado se cerró.",
                    "El reproductor dejó de estar disponible."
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
        noSessionStatusText?.text = message
        setCommandFeedback(commandMessage)
        if (!demoMode) {
            if (!hasNotificationAccess()) {
                connectReturnScreen = if (currentScreen == Screen.SETTINGS) Screen.SETTINGS else null
                navigateTo(Screen.CONNECT)
            } else if (currentScreen == Screen.PLAYER) {
                navigateTo(Screen.NO_SESSION)
            }
        }
        refreshSettingsSourceUi()
        refreshSettingsCalibrationState()
    }

    private fun resetForContextChange() {
        stopSensorsAndReset()
        commandTracker.reset()
        mainHandler.removeCallbacks(timeoutTick)
        lastCommandFeedback = null
        proximityStatus = "Reiniciado al cambiar de reproductor."
        tiltStatus = "Posición inicial sin calibrar."
        refreshPlayerHudControls()
        renderSensorPanels(force = true)
        startSensorsIfEligible()
    }

    private fun renderStatus() {
        if (demoMode) {
            if (currentScreen == Screen.PLAYER) {
                albumModeText?.apply {
                    text = "MODO DEMO · SIN AUDIO REAL"
                    setTextColor(color(AMBER))
                }
                albumTitleText?.text = listOf(
                    "Lluvia de medianoche",
                    "Luces del barrio",
                    "Vinilo al amanecer"
                )[demoTrackIndex]
                albumArtistText?.text = "Midnight Sessions · pista ${demoTrackIndex + 1} de 3"
                albumCover?.apply {
                    setBackgroundColor(Color.TRANSPARENT)
                    setImageResource(R.drawable.demo_cover)
                    contentDescription = "Carátula de demostración"
                }
            }
        } else {
            val controller = selectedController
            if (controller == null) {
                noSessionStatusText?.text = sessionUnavailableMessage
                    ?: if (activeSessionCount == 0) {
                        "No se detectó ningún reproductor activo. Inicia una canción en tu app favorita."
                    } else {
                        "Reproductores detectados: $activeSessionCount. Elige uno para conectarlo."
                    }
            } else if (currentScreen == Screen.PLAYER) {
                val appName = appDisplayName(controller.packageName)
                albumModeText?.apply {
                    text = "CONECTADO · $appName"
                    setTextColor(color(MINT))
                }
                albumTitleText?.text = metadata?.getString(MediaMetadata.METADATA_KEY_TITLE)
                    ?.takeIf { it.isNotBlank() } ?: "Título no disponible"
                albumArtistText?.text = metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST)
                    ?.takeIf { it.isNotBlank() } ?: "Artista no disponible"
                val artwork = metadata?.getBitmap(MediaMetadata.METADATA_KEY_ART)
                    ?: metadata?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
                albumCover?.apply {
                    if (artwork == null) {
                        setImageDrawable(null)
                        setBackgroundColor(color(SURFACE_ALT))
                        contentDescription = "Carátula no disponible"
                    } else {
                        setBackgroundColor(Color.TRANSPARENT)
                        setImageBitmap(artwork)
                        contentDescription = "Carátula de ${albumTitleText?.text}"
                    }
                }
            }
        }
        updateControlAvailability()
        updateProgressUi()
        updateMascotPlayback()
        refreshPlayerHudControls()
        refreshSettingsSourceUi()
        refreshSettingsCalibrationState()

        val vinylPlaying = observedPlayback()
        if (resumed && currentScreen == Screen.PLAYER &&
            ambientAnimators.isNotEmpty() && vinylPlaying != ambientVinylWasPlaying
        ) {
            stopAmbientAnimations()
            startAmbientAnimations()
        }
    }

    private fun handleProximity(
        event: SensorEvent,
        sensorTimestampMs: Long,
        uiNowMs: Long,
        dispatchCommands: Boolean
    ) {
        val value = event.values[0]
        val maximum = event.sensor.maximumRange
        latestProximityValue = value
        latestProximityMaxRange = maximum
        if (proximityDetector.update(value, maximum, sensorTimestampMs)) {
            proximityGestureCount++
            proximityStatus = "Gesto #$proximityGestureCount detectado: reproducir o pausar."
            if (dispatchCommands) {
                sendToggleCommand("proximidad", fromGesture = true)
            }
        }
        renderProximityPanel(uiNowMs)
    }

    private fun handleLight(event: SensorEvent, uiNowMs: Long, dispatchCommands: Boolean) {
        if (event.values.isEmpty()) return
        val lux = event.values[0]
        latestLux = lux
        val previousTimestamp = lightDetector.lastInputTimestampMillis
        val detected = lightDetector.update(lux, uiNowMs)
        if (lux.isFinite() && lux >= 0f && uiNowMs >= 0L &&
            previousTimestamp != null && uiNowMs < previousTimestamp
        ) {
            cancelLightCallbacks()
        } else {
            syncLightCallbacks()
        }
        if (detected) {
            lightGestureCount++
            refreshLightStatus(detected = true)
            if (dispatchCommands) {
                sendToggleCommand("luz ambiental", fromGesture = true)
            }
        } else {
            refreshLightStatus()
        }
        if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) {
            Log.d(
                LIGHT_LOG_TAG,
                "lux=$lux baseline=${lightDetector.baselineLux ?: "n/a"} " +
                    "tMs=$uiNowMs state=${lightDetector.state} detected=$detected"
            )
        }
        renderLightPanel(uiNowMs, force = true)
    }

    private fun handleRotation(
        event: SensorEvent,
        sensorTimestampMs: Long,
        uiNowMs: Long,
        dispatchCommands: Boolean
    ) {
        for (value in event.values) {
            if (!value.isFinite()) {
                tiltDetector.update(Float.NaN, sensorTimestampMs)
                tiltStatus = "Lectura no válida; calibración reiniciada."
                renderTiltPanel(uiNowMs)
                return
            }
        }
        if (resources.configuration.orientation != Configuration.ORIENTATION_PORTRAIT) {
            tiltDetector.reset()
            latestRollDegrees = null
            tiltStatus = "La inclinación funciona en vertical; calibración reiniciada."
            renderTiltPanel(uiNowMs)
            return
        }

        SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
        SensorManager.getOrientation(rotationMatrix, orientationValues)
        val rollDegrees = Math.toDegrees(orientationValues[2].toDouble()).toFloat()
        if (!rollDegrees.isFinite()) {
            tiltDetector.update(Float.NaN, sensorTimestampMs)
            tiltStatus = "Lectura no válida; calibración reiniciada."
            renderTiltPanel(uiNowMs)
            return
        }
        latestRollDegrees = rollDegrees

        val detected = tiltDetector.update(rollDegrees, sensorTimestampMs)
        val relativeRoll = tiltDetector.relativeRollDegrees(rollDegrees)
        if (playPauseGestureMethod == PlayPauseGestureMethod.LIGHT && relativeRoll != null &&
            abs(relativeRoll) > PalmGestureProfile.LIGHT_MOTION_GUARD_DEGREES
        ) {
            val wasCovered = lightDetector.isActive
            lightDetector.suppressForMotion(uiNowMs, PalmGestureProfile.LIGHT_MOTION_QUIET_MS)
            if (wasCovered) {
                syncLightCallbacks()
                refreshLightStatus()
            }
        }
        if (applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) {
            val previousLog = lastTiltLogAt
            if (detected != null || previousLog == null ||
                (sensorTimestampMs >= previousLog && sensorTimestampMs - previousLog >= TILT_LOG_INTERVAL_MS)
            ) {
                Log.d(
                    TILT_LOG_TAG,
                    "tMs=$sensorTimestampMs rawRoll=$rollDegrees relative=${relativeRoll ?: "n/a"} " +
                        "armed=${tiltDetector.isArmed} calibrated=${tiltDetector.isCalibrated} " +
                        "direction=${detected?.name ?: "none"}"
                )
                lastTiltLogAt = sensorTimestampMs
            }
        }
        if (detected != null) {
            val direction = if (invertTiltDirection) {
                if (detected == TiltDirection.LEFT) TiltDirection.RIGHT else TiltDirection.LEFT
            } else detected
            when (direction) {
                TiltDirection.LEFT -> {
                    leftTiltCount++
                    tiltStatus = "Inclinación izquierda #$leftTiltCount; pista anterior."
                    if (dispatchCommands) {
                        sendCommand(MediaCommand.PREVIOUS, "inclinación izquierda", fromGesture = true)
                    }
                }
                TiltDirection.RIGHT -> {
                    rightTiltCount++
                    tiltStatus = "Inclinación derecha #$rightTiltCount; siguiente pista."
                    if (dispatchCommands) {
                        sendCommand(MediaCommand.NEXT, "inclinación derecha", fromGesture = true)
                    }
                }
            }
        } else if (!tiltDetector.isCalibrated) {
            tiltStatus = "Calibrando: mantén el teléfono quieto un instante."
        } else if (tiltDetector.isArmed) {
            tiltStatus = "Listo: inclina 30° a la izquierda o derecha."
        } else {
            tiltStatus = "Vuelve al centro y espera un instante."
        }
        if (dispatchCommands) refreshPlayerHudControls()
        renderTiltPanel(uiNowMs)
    }

    private fun renderProximityPanel(timestampMillis: Long, force: Boolean = false) {
        val target = proximityText ?: return
        val previous = lastProximityUiUpdate
        if (!force && previous != null && timestampMillis - previous < SENSOR_UI_INTERVAL_MS) return
        lastProximityUiUpdate = timestampMillis
        val raw = latestProximityValue?.let { "${formatDegrees(it)} cm" } ?: "sin lecturas"
        val range = latestProximityMaxRange?.let { "${formatDegrees(it)} cm" } ?: "sin rango"
        target.text = "Proximidad ($proximityGestureCount gestos): $proximityStatus\n" +
            "Distancia actual: $raw · alcance máx.: $range"
    }

    private fun renderTiltPanel(timestampMillis: Long, force: Boolean = false) {
        val target = tiltText ?: return
        val previous = lastTiltUiUpdate
        if (!force && previous != null && timestampMillis - previous < SENSOR_UI_INTERVAL_MS) return
        lastTiltUiUpdate = timestampMillis
        val roll = latestRollDegrees?.let { "${formatDegrees(it)}°" } ?: "sin lecturas"
        val relative = latestRollDegrees?.let { tiltDetector.relativeRollDegrees(it) }
            ?.let { "${formatDegrees(it)}°" } ?: "sin calibrar"
        val readiness = when {
            !sensorsRegistered -> "Sin calibrar"
            !tiltDetector.isCalibrated -> "Calibrando"
            tiltDetector.isArmed -> "Listo"
            else -> "Centrando"
        }
        target.text = "Inclinación ($readiness): izq. $leftTiltCount, der. $rightTiltCount\n" +
            "Ángulo: $roll · respecto al centro: $relative" +
            if (invertTiltDirection) " (dirección invertida)" else ""
    }

    private fun renderLightPanel(timestampMillis: Long, force: Boolean = false) {
        val target = lightText ?: return
        val previous = lastLightUiUpdate
        if (!force && previous != null && timestampMillis - previous < SENSOR_UI_INTERVAL_MS) return
        lastLightUiUpdate = timestampMillis
        val lux = latestLux?.let { "${formatDegrees(it)} lux" } ?: "sin lecturas"
        val baseline = lightDetector.baselineLux?.let { "${formatDegrees(it)} lux" } ?: "sin referencia"
        val stateLabel = when (lightDetector.state) {
            LightCoverState.WAITING_FOR_LIGHT -> "esperando luz"
            LightCoverState.READY -> "listo"
            LightCoverState.COVERED -> "cubierto"
            LightCoverState.COOLDOWN -> "en pausa"
        }
        target.text = "Luz ambiental ($lightGestureCount gestos · $stateLabel): $lux\n" +
            "Referencia: $baseline · $lightStatus"
    }

    private fun refreshLightStatus(detected: Boolean = false) {
        lightStatus = if (detected) {
            "Gesto #$lightGestureCount detectado: reproducir o pausar."
        } else {
            when (lightDetector.state) {
                LightCoverState.WAITING_FOR_LIGHT ->
                    "Esperando un lugar más iluminado (mínimo 15 lux)."
                LightCoverState.READY ->
                    "Listo: cubre bien el sensor y vuelve a descubrirlo."
                LightCoverState.COVERED ->
                    "Sensor cubierto; descúbrelo tras una pausa breve (0,3-1,6 s)."
                LightCoverState.COOLDOWN ->
                    "Pausa breve entre gestos de luz."
            }
        }
    }

    private fun advanceLightTime() {
        if (!resumed || !gesturesEnabled || playPauseGestureMethod != PlayPauseGestureMethod.LIGHT) {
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
        } else null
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
        if (!resumed || sensorsRegistered || !::sensorManager.isInitialized) return
        val inPlayer = currentScreen == Screen.PLAYER && gesturesEnabled
        val inMonitor = currentScreen == Screen.SETTINGS && settingsDiagnosticsVisible
        if (!inPlayer && !inMonitor) return

        if (inPlayer && !demoMode && (!hasNotificationAccess() || selectedController == null)) {
            sensorInfoText?.text = "Sensores en pausa: falta permiso y elegir un reproductor."
            return
        }

        sensorMonitorMode = inMonitor
        if (inMonitor) {
            val pReg = proximitySensor?.let {
                sensorManager.registerListener(sensorListener, it, SensorManager.SENSOR_DELAY_UI)
            } ?: false
            val lReg = lightSensor?.let {
                sensorManager.registerListener(sensorListener, it, SensorManager.SENSOR_DELAY_UI)
            } ?: false
            val rReg = rotationSensor?.let {
                sensorManager.registerListener(sensorListener, it, SensorManager.SENSOR_DELAY_UI)
            } ?: false
            rotationSensorRegistered = rReg
            sensorsRegistered = pReg || lReg || rReg
            renderSensors()
            renderSensorPanels(force = true)
            return
        }

        val playPauseSensor = when (playPauseGestureMethod) {
            PlayPauseGestureMethod.PROXIMITY -> proximitySensor
            PlayPauseGestureMethod.LIGHT -> lightSensor
        }
        if (playPauseSensor == null) {
            if (playPauseGestureMethod == PlayPauseGestureMethod.LIGHT) {
                lightStatus = "Este teléfono no tiene sensor de luz ambiental."
            } else {
                proximityStatus = "Este teléfono no tiene sensor de proximidad."
            }
        }
        val rotation = rotationSensor
        if (playPauseSensor == null && rotation == null) {
            sensorInfoText?.text = "Sensores de gestos no disponibles en este dispositivo."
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
            proximityStatus = "No se pudo activar el sensor."
            lightStatus = "No se pudo activar el sensor."
            tiltStatus = "No se pudo activar el sensor."
        }
        renderSensorPanels(force = true)
    }

    private fun renderSensors() {
        val target = sensorInfoText ?: return
        target.text = buildString {
            append("Proximidad: ")
            append(proximitySensor?.let { "disponible (alcance ${formatDegrees(it.maximumRange)} cm)" } ?: "no disponible")
            append("\nLuz ambiental: ")
            append(lightSensor?.let { "disponible (${it.name})" } ?: "no disponible")
            append("\nInclinación: ")
            append(rotationSensor?.let { "disponible (${it.name})" } ?: "no disponible")
            append("\nLectura actual: ")
            append(
                when {
                    sensorsRegistered && sensorMonitorMode -> "activa en modo monitor (solo lectura)"
                    sensorsRegistered -> "activa en reproductor"
                    else -> "detenida"
                }
            )
        }
    }

    private fun stopSensorsAndReset() {
        cancelLightCallbacks()
        if (::sensorManager.isInitialized && sensorsRegistered) {
            sensorManager.unregisterListener(sensorListener)
        }
        sensorsRegistered = false
        rotationSensorRegistered = false
        sensorMonitorMode = false
        proximityDetector.reset()
        lightDetector.reset()
        tiltDetector.reset()
        latestLux = null
        lastLightUiUpdate = null
        lightStatus = if (gesturesEnabled) {
            "Esperando un ambiente iluminado."
        } else {
            "Gestos en pausa."
        }
        renderSensors()
        renderSensorPanels(force = true)
    }

    private fun sendToggleCommand(source: String, fromGesture: Boolean) {
        if (demoMode) {
            val command = if (demoPlaying) MediaCommand.PAUSE else MediaCommand.PLAY
            sendCommand(command, source, fromGesture)
            return
        }
        if (commandTracker.status == CommandStatus.SENT) {
            setCommandFeedback(waitingDescription())
            return
        }
        val controller = selectedController
        if (controller == null || !hasNotificationAccess()) {
            setCommandFeedback("Falta permiso o elegir un reproductor.")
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
            else -> setCommandFeedback("Este reproductor no admite alternar reproducción desde aquí.")
        }
    }

    private fun sendCommand(
        command: MediaCommand,
        source: String,
        fromGesture: Boolean
    ) {
        if (fromGesture && !gesturesEnabled) {
            setCommandFeedback("Gesto ignorado: los sensores están en pausa.")
            return
        }
        if (demoMode) {
            when (command) {
                MediaCommand.PLAY -> demoPlaying = true
                MediaCommand.PAUSE -> demoPlaying = false
                MediaCommand.PLAY_PAUSE -> demoPlaying = !demoPlaying
                MediaCommand.NEXT -> {
                    demoTrackIndex = (demoTrackIndex + 1) % DEMO_TRACK_COUNT
                    demoPositionMs = 0L
                }
                MediaCommand.PREVIOUS -> {
                    demoTrackIndex = (demoTrackIndex + DEMO_TRACK_COUNT - 1) % DEMO_TRACK_COUNT
                    demoPositionMs = 0L
                }
            }
            animateAcceptedCommand(command)
            renderStatus()
            return
        }
        if (command == MediaCommand.PLAY_PAUSE) {
            sendToggleCommand(source, fromGesture)
            return
        }
        if (commandTracker.status == CommandStatus.SENT) {
            setCommandFeedback(waitingDescription())
            return
        }
        val controller = selectedController
        if (controller == null || !hasNotificationAccess()) {
            setCommandFeedback("Falta permiso o elegir un reproductor.")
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
            setCommandFeedback("Este reproductor no admite ${mediaCommandLabel(command)}.")
            return
        }
        if (!commandTracker.begin(command, SystemClock.elapsedRealtime(), state?.state, metadataKey(metadata))) {
            setCommandFeedback(waitingDescription())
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
            setCommandFeedback(sentDescription(source, mediaCommandLabel(command), fromGesture))
            scheduleCommandTimeout()
            animateAcceptedCommand(command)
        } catch (_: SecurityException) {
            commandTracker.reset()
            setCommandFeedback("Envío bloqueado porque se retiró el permiso.")
            revokeSessionAccess()
        } catch (_: IllegalStateException) {
            commandTracker.reset()
            showUnavailableSession(
                "El reproductor dejó de estar disponible; elige otro.",
                "El reproductor ya no responde."
            )
        }
    }

    private fun sendPlayPauseMediaKey(
        controller: MediaController,
        source: String,
        fromGesture: Boolean
    ) {
        if (fromGesture && !gesturesEnabled) {
            setCommandFeedback("Gesto ignorado: los sensores están en pausa.")
            return
        }
        if (commandTracker.status == CommandStatus.SENT) {
            setCommandFeedback(waitingDescription())
            return
        }
        if (selectedController !== controller || !hasNotificationAccess()) {
            setCommandFeedback("Falta permiso o elegir un reproductor.")
            if (!hasNotificationAccess()) revokeSessionAccess()
            return
        }
        val actions = playbackState?.actions ?: 0L
        if (actions and PlaybackState.ACTION_PLAY_PAUSE == 0L) {
            setCommandFeedback("Este reproductor no permite reproducir o pausar desde aquí.")
            return
        }
        if (!commandTracker.begin(
                MediaCommand.PLAY_PAUSE,
                SystemClock.elapsedRealtime(),
                playbackState?.state,
                metadataKey(metadata)
            )
        ) {
            setCommandFeedback(waitingDescription())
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
                setCommandFeedback("El reproductor no aceptó el control multimedia.")
                return
            }
            val upTime = SystemClock.uptimeMillis()
            val upAccepted = controller.dispatchMediaButtonEvent(
                KeyEvent(downTime, upTime, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, 0)
            )
            setCommandFeedback(sentDescription(source, "reproducir o pausar", fromGesture))
            scheduleCommandTimeout()
            if (upAccepted) animateAcceptedCommand(MediaCommand.PLAY_PAUSE)
        } catch (_: SecurityException) {
            if (downAccepted) {
                setCommandFeedback("Permiso retirado durante la acción; resultado sin confirmar.")
                revokeSessionAccess()
            } else {
                commandTracker.reset()
                setCommandFeedback("Acción bloqueada porque se retiró el permiso.")
                revokeSessionAccess()
            }
        } catch (_: IllegalStateException) {
            if (downAccepted) {
                showUnavailableSession(
                    "El reproductor se cerró durante la acción.",
                    "Resultado sin confirmar; el reproductor se cerró."
                )
            } else {
                commandTracker.reset()
                showUnavailableSession(
                    "El reproductor ya no está disponible.",
                    "Resultado sin confirmar; el reproductor no está disponible."
                )
            }
        }
    }

    private fun revokeSessionAccess() {
        updateConnectStatusText(hasNotificationAccess(), PixelWaveNotificationListener.connected)
        unregisterActiveSessionsListener()
        showUnavailableSession(
            "Permiso retirado o reproductor no disponible.",
            "Acción sin confirmar: falta el permiso de acceso."
        )
    }

    private fun scheduleCommandTimeout() {
        mainHandler.removeCallbacks(timeoutTick)
        mainHandler.postDelayed(timeoutTick, 100L)
    }

    private fun mediaCommandLabel(command: MediaCommand): String = when (command) {
        MediaCommand.PLAY -> "reproducir"
        MediaCommand.PAUSE -> "pausar"
        MediaCommand.PLAY_PAUSE -> "reproducir o pausar"
        MediaCommand.NEXT -> "siguiente pista"
        MediaCommand.PREVIOUS -> "pista anterior"
    }

    private fun sentDescription(source: String, actionLabel: String, fromGesture: Boolean): String =
        if (fromGesture) "Gesto ($source): $actionLabel" else "Control ($source): $actionLabel"

    private fun waitingDescription(): String =
        "Esperando respuesta del reproductor..."

    private fun timeoutDescription(): String =
        "El reproductor tardó en responder; verifica si aplicó el cambio."

    private fun updateCommandObservation() {
        val status = commandTracker.observe(
            playbackState?.state,
            metadataKey(metadata),
            SystemClock.elapsedRealtime()
        )
        when (status) {
            CommandStatus.CONFIRMED -> {
                setCommandFeedback("El reproductor respondió correctamente.")
                mainHandler.removeCallbacks(timeoutTick)
            }
            CommandStatus.UNKNOWN -> {
                setCommandFeedback(timeoutDescription())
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
        else -> "en espera"
    }

    private fun formatDegrees(value: Float): String =
        String.format(java.util.Locale.forLanguageTag("es-EC"), "%.1f", value)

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
        size: Float = 14f,
        bold: Boolean = false,
        font: Typeface = bodyFont()
    ): TextView = TextView(this).apply {
        text = value
        textSize = size
        typeface = if (bold) Typeface.create(font, Typeface.BOLD) else font
        setTextColor(color(TEXT_PRIMARY))
        setPadding(0, dp(4), 0, dp(4))
        gravity = Gravity.START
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

    private fun fullButtonParams(): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(10) }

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
            typeface = Typeface.create(bodyFont(), if (primary) Typeface.BOLD else Typeface.NORMAL)
            isAllCaps = false
            minHeight = dp(48)
            setPadding(dp(14), dp(10), dp(14), dp(10))
            val enabledTextColor = color(if (primary) INK else TEXT_PRIMARY)
            val disabledTextColor = colorWithAlpha(if (primary) INK else TEXT_SECONDARY, 125)
            setTextColor(
                ColorStateList(
                    arrayOf(intArrayOf(-android.R.attr.state_enabled), intArrayOf()),
                    intArrayOf(disabledTextColor, enabledTextColor)
                )
            )
            background = StateListDrawable().apply {
                addState(
                    intArrayOf(-android.R.attr.state_enabled),
                    GradientDrawable().apply {
                        setColor(colorWithAlpha(SURFACE_ALT, 130))
                        cornerRadius = dp(10).toFloat()
                        setStroke(dp(1), colorWithAlpha(BORDER, 130))
                    }
                )
                addState(
                    intArrayOf(android.R.attr.state_pressed),
                    panelBackground(if (primary) TEXT_PRIMARY else SURFACE_ALT, AMBER, 10)
                )
                addState(
                    intArrayOf(android.R.attr.state_focused),
                    GradientDrawable().apply {
                        setColor(color(if (primary) AMBER else SURFACE_ALT))
                        cornerRadius = dp(10).toFloat()
                        setStroke(dp(2), color(if (primary) TEXT_PRIMARY else AMBER))
                    }
                )
                addState(
                    intArrayOf(),
                    panelBackground(if (primary) AMBER else SURFACE_ALT, if (primary) AMBER else BORDER, 10)
                )
            }
            setOnClickListener { action() }
        }

    private fun chipButton(label: String, accent: Boolean, onClick: () -> Unit): Button =
        Button(this).apply {
            text = label
            textSize = 12f
            typeface = Typeface.create(bodyFont(), Typeface.BOLD)
            isAllCaps = false
            minHeight = dp(48)
            minWidth = dp(48)
            setPadding(dp(10), dp(8), dp(10), dp(8))
            styleChipButton(this, accent)
            setOnClickListener { onClick() }
        }

    private fun styleChipButton(btn: Button, accent: Boolean) {
        btn.setTextColor(color(if (accent) INK else TEXT_PRIMARY))
        btn.background = StateListDrawable().apply {
            addState(
                intArrayOf(android.R.attr.state_pressed),
                panelBackground(if (accent) TEXT_PRIMARY else SURFACE_ALT, AMBER, 10)
            )
            addState(
                intArrayOf(android.R.attr.state_focused),
                panelBackground(if (accent) AMBER else SURFACE, AMBER, 10)
            )
            addState(
                intArrayOf(),
                panelBackground(if (accent) AMBER else SURFACE, if (accent) AMBER else BORDER, 10)
            )
        }
    }

    private fun segmentButton(
        label: String,
        selected: Boolean,
        enabled: Boolean = true,
        onClick: () -> Unit
    ): Button = Button(this).apply {
        text = label
        textSize = 14f
        isAllCaps = false
        minHeight = dp(48)
        setPadding(dp(10), dp(10), dp(10), dp(10))
        isEnabled = enabled
        styleSegmentButton(this, selected, enabled)
        setOnClickListener { onClick() }
    }

    private fun styleSegmentButton(btn: Button, selected: Boolean, enabled: Boolean) {
        btn.isEnabled = enabled
        btn.typeface = Typeface.create(bodyFont(), if (selected) Typeface.BOLD else Typeface.NORMAL)
        btn.setTextColor(
            when {
                !enabled -> colorWithAlpha(TEXT_SECONDARY, 120)
                selected -> color(INK)
                else -> color(TEXT_PRIMARY)
            }
        )
        btn.background = when {
            !enabled -> GradientDrawable().apply {
                setColor(colorWithAlpha(SURFACE_ALT, 110))
                cornerRadius = dp(10).toFloat()
                setStroke(dp(1), colorWithAlpha(BORDER, 110))
            }
            selected -> panelBackground(AMBER, AMBER, 10)
            else -> panelBackground(SURFACE_ALT, BORDER, 10)
        }
    }

    private fun layoutArtworkOverlays(width: Int, height: Int) {
        if (width <= 0 || height <= 0) return
        val g = StageGeometry(width.toFloat(), height.toFloat())
        ambientRain?.let { positionArtElement(it, 220f, 5f, 110f, 297f, g) }
        ambientLamp?.let { positionArtElement(it, 132f, 65f, 76f, 70f, g) }
        ambientVinyl?.let { positionArtElement(it, 45f, 273f, 75f, 22f, g) }
        // Centers remain at 58, 170, 282 while keeping >= 12 stage units (~14dp) gap between targets.
        previousButton?.let { positionArtElement(it, 8f, 410f, 100f, 58f, g) }
        playPauseButton?.let { positionArtElement(it, 120f, 410f, 100f, 58f, g) }
        nextButton?.let { positionArtElement(it, 232f, 410f, 100f, 58f, g) }
    }

    private fun positionArtElement(view: View, x: Float, y: Float, w: Float, h: Float, g: StageGeometry) {
        val left = g.x(x).toInt()
        val top = g.y(y).toInt()
        val right = g.x(x + w).toInt()
        val bottom = g.y(y + h).toInt()
        val targetW = if (view is ArtworkButton) (right - left).coerceAtLeast(dp(48)) else (right - left).coerceAtLeast(1)
        val targetH = if (view is ArtworkButton) (bottom - top).coerceAtLeast(dp(48)) else (bottom - top).coerceAtLeast(1)
        view.layoutParams = FrameLayout.LayoutParams(targetW, targetH, Gravity.TOP or Gravity.LEFT).apply {
            leftMargin = left
            topMargin = top
        }
    }

    private fun artworkButton(
        label: String,
        icon: Icon,
        action: () -> Unit
    ): ArtworkButton = ArtworkButton(label, icon).apply {
        contentDescription = label
        setOnClickListener { action() }
        setOnFocusChangeListener { _, _ -> invalidate() }
    }

    /** Draws the Midnight Records stage with uniform 1:1 proportions (no vertical stretch). */
    private inner class ResponsiveStageImage : ImageView(this@MainActivity) {
        private val artPaint = Paint().apply { isFilterBitmap = false }
        private val framePaint = Paint().apply {
            style = Paint.Style.STROKE
            strokeWidth = dp(1).toFloat()
            color = color(BORDER)
        }
        override fun onDraw(canvas: Canvas) {
            val bitmap = (drawable as? android.graphics.drawable.BitmapDrawable)?.bitmap
            if (bitmap == null) {
                super.onDraw(canvas)
                return
            }
            val g = StageGeometry(width.toFloat(), height.toFloat())
            val dst = RectF(
                g.x(0f),
                g.y(0f),
                g.x(StageGeometry.STAGE_WIDTH),
                g.y(StageGeometry.STAGE_HEIGHT)
            )
            canvas.drawColor(color(BG))
            canvas.drawBitmap(bitmap, Rect(0, 0, bitmap.width, bitmap.height), dst, artPaint)
            canvas.drawRect(dst, framePaint)
        }
    }

    private inner class ArtworkButton(
        label: String,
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
            set(value) {
                if (field != value) {
                    field = value
                    invalidate()
                }
            }

        private val pixelPaint = Paint().apply {
            isAntiAlias = false
            style = Paint.Style.FILL
        }

        init {
            text = ""
            minWidth = 0
            minHeight = dp(48)
            setPadding(0, 0, 0, 0)
            background = StateListDrawable().apply {
                addState(
                    intArrayOf(android.R.attr.state_pressed),
                    GradientDrawable().apply {
                        setColor(colorWithAlpha(if (icon == Icon.PLAY || icon == Icon.PAUSE) INK else TEXT_PRIMARY, 36))
                        cornerRadius = dp(10).toFloat()
                        setStroke(dp(1), colorWithAlpha(AMBER, 220))
                    }
                )
                addState(
                    intArrayOf(android.R.attr.state_focused),
                    GradientDrawable().apply {
                        setColor(Color.TRANSPARENT)
                        cornerRadius = dp(10).toFloat()
                        setStroke(dp(2), color(AMBER))
                    }
                )
                addState(intArrayOf(), GradientDrawable().apply {
                    setColor(Color.TRANSPARENT)
                    cornerRadius = dp(10).toFloat()
                })
            }
            isFocusable = true
            isClickable = true
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
            contentDescription = label
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val centerX = width / 2f
            val centerY = height / 2f - width * 0.055f + if (mascotPress) width * 0.025f else 0f
            if (mascotPress) {
                pixelPaint.color = colorWithAlpha(AMBER, 170)
                pixelPaint.style = Paint.Style.STROKE
                pixelPaint.strokeWidth = dp(2).toFloat()
                canvas.drawRoundRect(
                    width * .08f,
                    height * .08f,
                    width * .92f,
                    height * .79f,
                    dp(10).toFloat(),
                    dp(10).toFloat(),
                    pixelPaint
                )
                pixelPaint.style = Paint.Style.FILL
            }

            // Crisp 9x9 pixel-art transport glyphs matching Suco's pixel grid.
            val grid = when (icon) {
                Icon.PREVIOUS -> PIXEL_PREVIOUS
                Icon.PLAY -> PIXEL_PLAY
                Icon.PAUSE -> PIXEL_PAUSE
                Icon.NEXT -> PIXEL_NEXT
            }
            val unit = ((width / 100f) * 2.5f).coerceAtLeast(2f)
            val cols = grid[0].length
            val rows = grid.size
            val originX = centerX - (cols * unit) / 2f
            val originY = centerY - (rows * unit) / 2f

            pixelPaint.color = if (icon == Icon.PLAY || icon == Icon.PAUSE) color(INK) else color(TEXT_PRIMARY)
            pixelPaint.alpha = if (isEnabled) 255 else 135
            for (r in 0 until rows) {
                val line = grid[r]
                for (c in 0 until cols) {
                    if (line[c] == '#') {
                        val px = originX + c * unit
                        val py = originY + r * unit
                        canvas.drawRect(px, py, px + unit + 0.35f, py + unit + 0.35f, pixelPaint)
                    }
                }
            }
        }
    }

    companion object {
        private const val BG = 0x181424
        private const val SURFACE = 0x241E34
        private const val SURFACE_ALT = 0x302846
        private const val BORDER = 0x483D63
        private const val TEXT_PRIMARY = 0xFAF0E4
        private const val TEXT_SECONDARY = 0xD5CBE6
        private const val AMBER = 0xF8B66B
        private const val MINT = 0x7AD9A8
        private const val INK = 0x181424

        private const val COMMAND_TIMEOUT_MS = 2_000L
        private const val DEMO_TRACK_COUNT = 3
        private const val DEMO_TRACK_DURATION_MS = 30_000L
        private const val LIGHT_COVER_TIMEOUT_MS = PalmGestureProfile.LIGHT_MAX_COVER_MS + 1L
        private const val SENSOR_UI_INTERVAL_MS = 150L
        private const val LIGHT_LOG_TAG = "PixelWaveLight"
        private const val TILT_LOG_TAG = "PixelWaveTilt"
        private const val TILT_LOG_INTERVAL_MS = 50L

        private const val PREFERENCES_NAME = "pixelwave_preferences"
        private const val PREFERENCE_DEMO_EXPLICIT = "demo_explicitly_chosen"
        private const val PREFERENCE_GESTURES_ENABLED = "gestures_enabled"
        private const val PREFERENCE_GESTURE_METHOD = "gesture_method"
        private const val PREFERENCE_INVERT_TILT = "invert_tilt"
        private const val PREFERENCE_AMBIENT_ANIMATIONS = "ambient_animations"
        private const val PREFERENCE_REDUCE_MOTION = "reduce_motion"

        private const val STATE_DEMO_EXPLICIT = "ui_demo_explicit"
        private const val STATE_GESTURES_ENABLED = "ui_gestures_enabled"
        private const val STATE_GESTURE_METHOD = "ui_gesture_method"
        private const val STATE_INVERT_TILT = "ui_invert_tilt"
        private const val STATE_AMBIENT = "ui_ambient"
        private const val STATE_REDUCE_MOTION = "ui_reduce_motion"
        private const val STATE_SCREEN = "ui_screen"
        private const val STATE_SETTINGS_RETURN = "ui_settings_return"
        private const val STATE_CONNECT_RETURN = "ui_connect_return"
        private const val STATE_AWAITING_PERMISSION = "ui_awaiting_permission"

        private val SESSION_DISCOVERY_RETRY_DELAYS_MS = longArrayOf(300L, 800L, 1_600L)

        private val PIXEL_PLAY = arrayOf(
            "##.......",
            "####.....",
            "######...",
            "########.",
            "#########",
            "########.",
            "######...",
            "####.....",
            "##......."
        )
        private val PIXEL_PAUSE = arrayOf(
            "###...###",
            "###...###",
            "###...###",
            "###...###",
            "###...###",
            "###...###",
            "###...###",
            "###...###",
            "###...###"
        )
        private val PIXEL_PREVIOUS = arrayOf(
            "##.....##",
            "##....###",
            "##..#####",
            "##.######",
            "#########",
            "##.######",
            "##..#####",
            "##....###",
            "##.....##"
        )
        private val PIXEL_NEXT = arrayOf(
            "##.....##",
            "###....##",
            "#####..##",
            "######.##",
            "#########",
            "######.##",
            "#####..##",
            "###....##",
            "##.....##"
        )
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
            if (activity.isRootScreen()) {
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
