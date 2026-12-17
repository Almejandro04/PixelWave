package ec.pixelwave.spike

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
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioManager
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
import android.view.HapticFeedbackConstants
import android.view.KeyEvent
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.Button
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import android.window.OnBackInvokedCallback
import android.window.OnBackInvokedDispatcher
import ec.pixelwave.spike.gesture.LightCoverState
import ec.pixelwave.spike.gesture.PalmGestureProfile
import ec.pixelwave.spike.gesture.TiltDirection
import ec.pixelwave.spike.media.AutoSessionCandidate
import ec.pixelwave.spike.media.AutoSessionChoice
import ec.pixelwave.spike.media.PendingSeek
import ec.pixelwave.spike.media.CommandStatus
import ec.pixelwave.spike.media.MediaCommand
import ec.pixelwave.spike.media.MediaCommandTracker
import ec.pixelwave.spike.media.MediaSessionAutoSelector
import ec.pixelwave.spike.media.SessionPlaybackKind
import ec.pixelwave.spike.ui.Glyph
import ec.pixelwave.spike.ui.Palette
import ec.pixelwave.spike.ui.StageMood
import ec.pixelwave.spike.ui.StageView
import ec.pixelwave.spike.ui.TransportButton
import ec.pixelwave.spike.ui.column
import ec.pixelwave.spike.ui.dp
import ec.pixelwave.spike.ui.iconButton
import ec.pixelwave.spike.ui.label
import ec.pixelwave.spike.ui.primaryButton
import ec.pixelwave.spike.ui.row
import ec.pixelwave.spike.ui.secondaryButton
import ec.pixelwave.spike.ui.singleLine
import ec.pixelwave.spike.ui.styleSegment
import ec.pixelwave.spike.ui.switchRow
import ec.pixelwave.spike.ui.textButton
import ec.pixelwave.spike.ui.title
import kotlin.math.abs
import kotlin.math.asin

class MainActivity : Activity() {
    private val mainHandler = Handler(Looper.getMainLooper())
    private val proximityDetector = PalmGestureProfile.proximity()
    private val lightDetector = PalmGestureProfile.light()
    private val tiltDetector = PalmGestureProfile.tilt()
    private val commandTracker = MediaCommandTracker(timeoutMillis = COMMAND_TIMEOUT_MS)
    private val rotationMatrix = FloatArray(9)

    private lateinit var screenHost: FrameLayout
    private lateinit var sensorManager: SensorManager
    private lateinit var mediaSessionManager: MediaSessionManager
    private lateinit var notificationManager: NotificationManager

    // Optional per-screen view references (null when that screen is not mounted).
    private var stage: StageView? = null
    private var sourceButton: Button? = null
    private var albumTitleText: TextView? = null
    private var albumArtistText: TextView? = null
    private var albumCover: ImageView? = null
    private var progressBar: SeekBar? = null
    private var elapsedText: TextView? = null
    private var durationText: TextView? = null
    private var previousButton: TransportButton? = null
    private var playPauseButton: TransportButton? = null
    private var nextButton: TransportButton? = null
    private var gestureHintText: TextView? = null

    private var noSessionStatusText: TextView? = null
    private var noSessionPickButton: Button? = null

    private var sourceStatusText: TextView? = null
    private var settingsExternalButton: Button? = null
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

    private var seeking = false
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
    private var resumed = false

    private var proximityGestureCount = 0
    private var lightGestureCount = 0
    private var leftTiltCount = 0
    private var rightTiltCount = 0
    private var proximityStatus = "Listo para detectar el paso de la mano."
    private var lightStatus = "Esperando un ambiente iluminado."
    private var tiltStatus = "Posición inicial sin calibrar."
    private var latestProximityValue: Float? = null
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
                    demoTrackIndex = (demoTrackIndex + 1) % DEMO_TRACKS.size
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

    private val clearFeedback = Runnable {
        lastCommandFeedback = null
        refreshPlayerHudControls()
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
        updateStage()
        lastObservedListenerConnected = PixelWaveNotificationListener.connected
        PixelWaveNotificationListener.addConnectionListener(listenerConnection)

        val grantedNow = hasNotificationAccess()
        if (grantedNow) sessionUnavailableMessage = null
        else awaitingPermissionGrant = false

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
        mainHandler.removeCallbacks(clearFeedback)
        lastCommandFeedback = null
        super.onPause()
    }

    override fun onDestroy() {
        cancelLightCallbacks()
        cancelSessionDiscoveryRetries()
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
        screenHost = FrameLayout(this).apply {
            setBackgroundColor(Palette.NIGHT)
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
        // Window.getInsetsController() crashes on Android 15 and earlier until the DecorView exists.
        configureSystemBars()
        renderScreen()
        window.decorView.requestApplyInsets()
    }

    private fun configureSystemBars() {
        @Suppress("DEPRECATION")
        run {
            window.statusBarColor = Palette.NIGHT
            window.navigationBarColor = Palette.NIGHT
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
        stage = null
        sourceButton = null
        albumTitleText = null
        albumArtistText = null
        albumCover = null
        progressBar = null
        elapsedText = null
        durationText = null
        seeking = false
        previousButton = null
        playPauseButton = null
        nextButton = null
        gestureHintText = null
        noSessionStatusText = null
        noSessionPickButton = null
        sourceStatusText = null
        settingsExternalButton = null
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
    }

    private fun renderScreen() {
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
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Api33Back.update(this)
        }
    }

    private fun buildPlayerScreen(rootHost: FrameLayout) {
        val root = column()

        val header = row().apply { setPadding(dp(4), 0, dp(4), 0) }
        val source = textButton("") {
            if (demoMode) exitDemoToConnect() else showSessionPicker()
        }.apply { singleLine() }
        sourceButton = source
        // The frame takes the free width so a long app name never pushes Settings out.
        header.addView(FrameLayout(this).apply {
            addView(source, FrameLayout.LayoutParams(-2, -2))
        }, LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(settingsButton(Screen.PLAYER))
        root.addView(header, LinearLayout.LayoutParams(-1, dp(56)))

        root.addView(createStage(), LinearLayout.LayoutParams(-1, 0, 1f))

        val panel = column().apply { setPadding(dp(20), dp(16), dp(20), dp(8)) }
        panel.addView(buildTrackInfo())
        panel.addView(buildProgress(), LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) })
        panel.addView(buildTransport(), LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(4) })
        val hint = label(currentHudMessage(), 13f, color = Palette.LILAC).apply {
            // Reserve the wrapped height at large font sizes so the scene does not jump.
            minLines = if (resources.configuration.fontScale > 1.1f) 2 else 1
            maxLines = 2
        }
        gestureHintText = hint
        panel.addView(switchRow("Gestos", hint, gesturesEnabled) { checked ->
            if (gesturesEnabled != checked) toggleGestures()
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(12) })
        root.addView(panel, LinearLayout.LayoutParams(-1, -2))
        rootHost.addView(root, FrameLayout.LayoutParams(-1, -1))
    }

    private fun buildTrackInfo(): View = row().apply {
        val cover = ImageView(context).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            clipToOutline = true
            outlineProvider = object : android.view.ViewOutlineProvider() {
                override fun getOutline(view: View, outline: android.graphics.Outline) {
                    outline.setRoundRect(0, 0, view.width, view.height, dp(8).toFloat())
                }
            }
        }
        albumCover = cover
        addView(cover, LinearLayout.LayoutParams(dp(52), dp(52)).apply { marginEnd = dp(14) })
        val title = label("", 18f, bold = true).singleLine()
        val artist = label("", 14f, color = Palette.LILAC).singleLine()
        albumTitleText = title
        albumArtistText = artist
        addView(column().apply {
            addView(title)
            addView(artist)
        }, LinearLayout.LayoutParams(0, -2, 1f))
    }

    private fun buildProgress(): View = column().apply {
        val bar = SeekBar(context).apply {
            max = PROGRESS_MAX
            progressTintList = ColorStateList.valueOf(Palette.AMBER)
            progressBackgroundTintList = ColorStateList.valueOf(Palette.LILAC)
            thumbTintList = ColorStateList.valueOf(Palette.AMBER)
            splitTrack = false
            minimumHeight = dp(40)
            setPadding(dp(8), dp(10), dp(8), dp(10))
            contentDescription = "Posición de la pista"
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(bar: SeekBar, value: Int, fromUser: Boolean) {
                    if (!fromUser) return
                    elapsedText?.text = formatTime(trackDurationMs() * value / PROGRESS_MAX)
                    // Keyboard and TalkBack changes arrive without a touch to finish.
                    if (!seeking) seekTo(trackDurationMs() * value / PROGRESS_MAX)
                }

                override fun onStartTrackingTouch(bar: SeekBar) {
                    seeking = true
                }

                override fun onStopTrackingTouch(bar: SeekBar) {
                    seeking = false
                    seekTo(trackDurationMs() * bar.progress / PROGRESS_MAX)
                }
            })
        }
        progressBar = bar
        addView(bar, LinearLayout.LayoutParams(-1, -2))
        val elapsed = label("", 12f, color = Palette.LILAC)
        val duration = label("", 12f, color = Palette.LILAC)
        elapsedText = elapsed
        durationText = duration
        addView(row().apply {
            addView(elapsed, LinearLayout.LayoutParams(0, -2, 1f))
            addView(duration)
        })
    }

    private fun buildTransport(): View = row().apply {
        gravity = Gravity.CENTER
        val previous = transportButton(Glyph.PREVIOUS, "Pista anterior") { sendCommand(MediaCommand.PREVIOUS, false) }
        val play = transportButton(Glyph.PLAY, "Reproducir", primary = true) { sendToggleCommand(false) }
        val next = transportButton(Glyph.NEXT, "Pista siguiente") { sendCommand(MediaCommand.NEXT, false) }
        previousButton = previous
        playPauseButton = play
        nextButton = next
        addView(previous, LinearLayout.LayoutParams(dp(72), dp(56)))
        addView(play, LinearLayout.LayoutParams(dp(88), dp(72)).apply {
            marginStart = dp(24)
            marginEnd = dp(24)
        })
        addView(next, LinearLayout.LayoutParams(dp(72), dp(56)))
    }

    private fun transportButton(
        glyph: Glyph,
        description: String,
        primary: Boolean = false,
        action: () -> Unit
    ): TransportButton = TransportButton(this, glyph, primary).apply {
        contentDescription = description
        setOnClickListener { action() }
    }

    private fun createStage(): StageView = StageView(this).also {
        stage = it
        updateStage()
    }

    /** The scene is a status display: light follows playback, Suco follows the tilt. */
    private fun updateStage() {
        stage?.apply {
            mood = when {
                currentScreen != Screen.PLAYER -> StageMood.WAITING
                observedPlayback() -> StageMood.PLAYING
                else -> StageMood.PAUSED
            }
            showTiltCues = currentScreen == Screen.PLAYER && gesturesEnabled && rotationSensor != null
            moving = !reduceMotion && android.animation.ValueAnimator.areAnimatorsEnabled()
            ambient = ambientAnimationsEnabled
        }
    }

    private fun settingsButton(returnTo: Screen): View =
        iconButton(R.drawable.ic_settings, "Ajustes") {
            settingsReturnScreen = returnTo
            navigateTo(Screen.SETTINGS)
        }.apply { layoutParams = LinearLayout.LayoutParams(dp(48), dp(48)) }

    /** Shared layout of the screens shown before there is music to control. */
    private fun buildWelcome(content: LinearLayout, heading: String, body: String): LinearLayout {
        val header = row().apply { setPadding(dp(4), 0, dp(4), 0) }
        if (currentScreen == Screen.CONNECT && connectReturnScreen != null) header.addView(backButton())
        header.addView(title("PixelWave"), LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(16) })
        header.addView(settingsButton(currentScreen))
        content.addView(header, LinearLayout.LayoutParams(-1, dp(56)))
        content.addView(createStage(), LinearLayout.LayoutParams(-1, 0, 1f))
        val panel = column().apply { setPadding(dp(20), dp(20), dp(20), dp(12)) }
        panel.addView(title(heading))
        panel.addView(label(body, 15f, color = Palette.LILAC), LinearLayout.LayoutParams(-1, -2).apply {
            topMargin = dp(6)
            bottomMargin = dp(14)
        })
        content.addView(panel)
        return panel
    }

    private fun buildNoSessionScreen(content: LinearLayout) {
        val panel = buildWelcome(
            content,
            "Pon una canción",
            "Reproduce algo en Spotify, YouTube Music u otra app y vuelve aquí. Suco la detecta solo."
        )
        val status = label("", 14f).apply { setPadding(0, 0, 0, dp(12)) }
        noSessionStatusText = status
        panel.addView(status)
        panel.addView(primaryButton("Abrir mi app de música") { openMusicApp() }, wideParams())
        val pick = secondaryButton("Elegir reproductor") { showSessionPicker() }
        noSessionPickButton = pick
        panel.addView(pick, wideParams())
        panel.addView(textButton("Probar sin música") { startDemo() }, wideParams())
    }

    private fun buildConnectScreen(content: LinearLayout) {
        val panel = buildWelcome(
            content,
            "Conecta tu música",
            "Activa PixelWave en la pantalla que se abre y vuelve atrás. El acceso a notificaciones sirve para " +
                "detectar tu reproductor; su contenido no se lee ni se guarda."
        )
        panel.addView(primaryButton("Dar acceso") {
            awaitingPermissionGrant = true
            openNotificationAccessSettings()
        }, wideParams())
        panel.addView(textButton("Probar sin música") { startDemo() }, wideParams())
    }

    private fun startDemo() {
        awaitingPermissionGrant = false
        connectReturnScreen = null
        useDemoMode()
        navigateTo(Screen.PLAYER)
    }

    private fun openMusicApp() {
        try {
            startActivity(
                Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, Intent.CATEGORY_APP_MUSIC)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (_: ActivityNotFoundException) {
            noSessionStatusText?.apply {
                text = "No encontré una app de música. Ábrela desde tu pantalla de inicio."
                visibility = View.VISIBLE
            }
        }
    }

    private fun buildGuideScreen(content: LinearLayout) {
        addSubPageHeader(content, "Cómo se usa")
        val page = pageColumn(content)
        listOf(
            "Cambiar de pista" to
                "Inclina el teléfono hacia un lado, como un volante. Suco camina hacia esa flecha y, al llegar, " +
                "cambia la pista: derecha para la siguiente, izquierda para la anterior. Enderézalo para repetir.",
            "Reproducir o pausar" to
                "Tapa con la mano la parte de arriba de la pantalla. Cuando la tienda se oscurezca, retírala.",
            "Si no responde" to
                "Deja libre la parte superior del teléfono. Si lo usas recostado, entra en Ajustes y centra la " +
                "inclinación en tu postura."
        ).forEach { (heading, body) ->
            page.addView(label(heading, 17f, bold = true), LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(20) })
            page.addView(label(body, 15f, color = Palette.LILAC), LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(4) })
        }
    }

    private fun buildSettingsScreen(content: LinearLayout) {
        addSubPageHeader(content, "Ajustes")
        val page = pageColumn(content)
        buildMusicSettings(page)
        buildGestureSettings(page)

        page.addView(sectionTitle("Escena"))
        page.addView(switchRow("Lluvia y tocadiscos", note("Animaciones del fondo"), ambientAnimationsEnabled) {
            ambientAnimationsEnabled = it
            savePreferences()
        })
        page.addView(switchRow("Reducir movimiento", note("Suco y la escena se quedan quietos"), reduceMotion) {
            reduceMotion = it
            savePreferences()
        })

        page.addView(sectionTitle("Sensores en vivo"))
        page.addView(buildSensorMonitor())

        refreshSettingsSourceUi()
        refreshSettingsCalibrationState()
        refreshMethodSelectorUi()
    }

    private fun buildMusicSettings(page: LinearLayout) {
        page.addView(sectionTitle("Música"))
        val external = secondaryButton("Mi reproductor") { switchToExternalSourceFromSettings() }
        val demo = secondaryButton("Demo") {
            useDemoMode()
            refreshSettingsSourceUi()
            refreshSettingsCalibrationState()
        }
        settingsSourceExternalBtn = external
        settingsSourceDemoBtn = demo
        page.addView(segments(external, demo))
        val sourceStatus = note()
        sourceStatusText = sourceStatus
        page.addView(sourceStatus)
        val change = secondaryButton("") {
            if (hasNotificationAccess()) showSessionPicker()
            else {
                awaitingPermissionGrant = true
                connectReturnScreen = Screen.SETTINGS
                openNotificationAccessSettings()
            }
        }
        settingsExternalButton = change
        page.addView(change, wideParams())
    }

    private fun buildGestureSettings(page: LinearLayout) {
        page.addView(sectionTitle("Gestos"))
        page.addView(switchRow("Usar gestos", note("Inclinar y tapar para controlar la música"), gesturesEnabled) {
            if (gesturesEnabled != it) toggleGestures()
        })
        page.addView(switchRow("Invertir inclinación", note("La izquierda pasa a la siguiente pista"), invertTiltDirection) {
            if (invertTiltDirection != it) toggleTiltDirection()
        })
        page.addView(label("Sensor para reproducir o pausar", 16f, bold = true).apply { setPadding(0, dp(12), 0, dp(8)) })
        val proximity = secondaryButton("Proximidad") { selectPlayPauseMethod(PlayPauseGestureMethod.PROXIMITY) }
        val light = secondaryButton("Luz") { selectPlayPauseMethod(PlayPauseGestureMethod.LIGHT) }
        settingsMethodProximityBtn = proximity
        settingsMethodLightBtn = light
        page.addView(segments(proximity, light))
        val methodNote = note()
        settingsMethodNoteText = methodNote
        page.addView(methodNote)
        val calibrate = secondaryButton("Centrar inclinación en mi postura") { beginCalibrationFromSettings() }
        settingsCalibrateButton = calibrate
        page.addView(calibrate, wideParams())
        page.addView(textButton("Cómo se usan los gestos") { navigateTo(Screen.GUIDE) }, wideParams())
    }

    private fun buildSensorMonitor(): View = column().apply {
        val readings = column().apply {
            visibility = if (settingsDiagnosticsVisible) View.VISIBLE else View.GONE
        }
        val info = note()
        val proximity = note()
        val light = note()
        val tilt = note()
        sensorInfoText = info
        proximityText = proximity
        lightText = light
        tiltText = tilt
        listOf(tilt, proximity, light, info).forEach { readings.addView(it) }
        fun toggleLabel() = if (settingsDiagnosticsVisible) "Ocultar lecturas" else "Ver lecturas"
        val toggle = secondaryButton(toggleLabel()) {}
        toggle.setOnClickListener {
            settingsDiagnosticsVisible = !settingsDiagnosticsVisible
            readings.visibility = if (settingsDiagnosticsVisible) View.VISIBLE else View.GONE
            toggle.text = toggleLabel()
            if (settingsDiagnosticsVisible) {
                startSensorsIfEligible()
                renderSensors()
                renderSensorPanels(force = true)
            } else {
                stopSensorsAndReset()
            }
        }
        addView(toggle, wideParams())
        addView(readings)
    }

    private fun backButton(): View = iconButton(R.drawable.ic_back, "Volver") { handleBackNavigation() }
        .apply { layoutParams = LinearLayout.LayoutParams(dp(48), dp(48)) }

    private fun addSubPageHeader(content: LinearLayout, heading: String) {
        content.addView(row().apply {
            setPadding(dp(4), 0, dp(4), 0)
            addView(backButton())
            addView(title(heading), LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(8) })
        }, LinearLayout.LayoutParams(-1, dp(56)))
    }

    private fun pageColumn(content: LinearLayout): LinearLayout = column().apply {
        setPadding(dp(20), 0, dp(20), dp(24))
        content.addView(this)
    }

    private fun sectionTitle(value: String): TextView = label(value, 20f, bold = true).apply {
        setPadding(0, dp(28), 0, dp(10))
        isAccessibilityHeading = true
    }

    private fun note(value: String = ""): TextView = label(value, 13f, color = Palette.LILAC).apply {
        setPadding(0, dp(2), 0, dp(2))
    }

    private fun segments(first: Button, second: Button): View = row().apply {
        addView(first, LinearLayout.LayoutParams(0, -1, 1f).apply { marginEnd = dp(8) })
        addView(second, LinearLayout.LayoutParams(0, -1, 1f))
    }

    private fun wideParams(): LinearLayout.LayoutParams =
        LinearLayout.LayoutParams(-1, -2).apply { topMargin = dp(8) }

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

    private fun observedPlayback(): Boolean =
        if (demoMode) demoPlaying else playbackState?.state == PlaybackState.STATE_PLAYING

    private fun animateConfirmedCommand(command: MediaCommand) {
        setCommandFeedback(
            when (command) {
                MediaCommand.PLAY -> "Reproduciendo"
                MediaCommand.PAUSE -> "En pausa"
                MediaCommand.PLAY_PAUSE -> "Reproducir o pausar"
                MediaCommand.NEXT -> "Pista siguiente"
                MediaCommand.PREVIOUS -> "Pista anterior"
            }
        )
        stage?.react(
            when (command) {
                MediaCommand.PREVIOUS -> -1
                MediaCommand.NEXT -> 1
                else -> 0
            }
        )
    }

    /** Lets people feel that a gesture landed without looking at the screen. */
    private fun confirmGesture() {
        screenHost.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
    }

    private fun trackDurationMs(): Long =
        if (demoMode) DEMO_TRACK_DURATION_MS
        else metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION)?.coerceAtLeast(0L) ?: 0L

    private fun trackPositionMs(): Long? {
        if (demoMode) return demoPositionMs
        val state = playbackState ?: return null
        if (state.position < 0L) return null
        if (state.state != PlaybackState.STATE_PLAYING || state.lastPositionUpdateTime <= 0L) return state.position
        val elapsed = (SystemClock.elapsedRealtime() - state.lastPositionUpdateTime).coerceAtLeast(0L)
        return state.position + (elapsed * state.playbackSpeed).toLong()
    }

    private var pendingSeek: PendingSeek? = null
    private val seekTimeout = Runnable {
        pendingSeek = null
        updateProgressUi()
        setCommandFeedback("El reproductor no confirmó el cambio de posición.")
    }

    private fun cancelSeek() {
        mainHandler.removeCallbacks(seekTimeout)
        pendingSeek = null
    }

    private fun seekTo(positionMs: Long) {
        cancelSeek()
        if (demoMode) {
            demoPositionMs = positionMs
        } else {
            val controller = selectedController ?: return
            try {
                pendingSeek = PendingSeek(positionMs, SystemClock.elapsedRealtime())
                controller.transportControls.seekTo(positionMs)
                mainHandler.postDelayed(seekTimeout, COMMAND_TIMEOUT_MS)
            } catch (_: SecurityException) {
                cancelSeek()
                revokeSessionAccess()
            } catch (_: IllegalStateException) {
                cancelSeek()
                setCommandFeedback("El reproductor no está disponible.")
            }
        }
        updateProgressUi()
    }

    private fun updateProgressUi() {
        val bar = progressBar ?: return
        if (currentScreen != Screen.PLAYER) return
        mainHandler.removeCallbacks(progressTick)
        val duration = trackDurationMs()
        val position = (pendingSeek?.target ?: trackPositionMs())?.coerceIn(0L, duration)?.takeIf { duration > 0L }
        bar.isEnabled = position != null &&
            (demoMode || ((playbackState?.actions ?: 0L) and PlaybackState.ACTION_SEEK_TO) != 0L)
        if (!seeking) {
            bar.progress = position?.let { (it * PROGRESS_MAX / duration).toInt() } ?: 0
            elapsedText?.text = position?.let { formatTime(it) }.orEmpty()
        }
        durationText?.text = if (position != null) formatTime(duration) else ""
        if (resumed && observedPlayback()) mainHandler.postDelayed(progressTick, 1_000L)
    }

    private fun updateControlAvailability() {
        if (currentScreen != Screen.PLAYER) return
        val actions = playbackState?.actions ?: 0L
        val toggleMask = PlaybackState.ACTION_PLAY_PAUSE or PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE
        previousButton?.isEnabled = demoMode || actions and PlaybackState.ACTION_SKIP_TO_PREVIOUS != 0L
        nextButton?.isEnabled = demoMode || actions and PlaybackState.ACTION_SKIP_TO_NEXT != 0L
        playPauseButton?.apply {
            val playing = observedPlayback()
            glyph = if (playing) Glyph.PAUSE else Glyph.PLAY
            contentDescription = if (playing) "Pausar" else "Reproducir"
            isEnabled = demoMode || actions and toggleMask != 0L
        }
    }

    private fun currentHudMessage(): String {
        lastCommandFeedback?.let { return it }
        if (!gesturesEnabled) return "Apagados. Usa los botones."
        val toggle = if (observedPlayback()) "pausar" else "reproducir"
        val playPauseSensor =
            if (playPauseGestureMethod == PlayPauseGestureMethod.PROXIMITY) proximitySensor else lightSensor
        return when {
            rotationSensor == null && playPauseSensor == null -> "Este teléfono no tiene los sensores necesarios."
            stage?.covered == true -> "Retira la mano para $toggle"
            rotationSensor == null -> "Tapa arriba para $toggle"
            !tiltDetector.isCalibrated -> "Mantén quieto el teléfono"
            tiltNeedsCentering() -> "Endereza el teléfono"
            playPauseSensor == null -> "Inclina para cambiar de pista"
            else -> "Inclina: otra pista. Tapa arriba: $toggle"
        }
    }

    private fun tiltNeedsCentering(): Boolean {
        val relative = latestRollDegrees?.let { tiltDetector.relativeRollDegrees(it) } ?: return false
        return !tiltDetector.isArmed && abs(relative) > CENTERED_DEGREES
    }

    private fun setCommandFeedback(message: String) {
        lastCommandFeedback = message
        refreshPlayerHudControls()
        gestureHintText?.announceForAccessibility(message)
        mainHandler.removeCallbacks(clearFeedback)
        mainHandler.postDelayed(clearFeedback, FEEDBACK_MS)
    }

    private fun refreshPlayerHudControls() {
        updateStage()
        if (currentScreen != Screen.PLAYER) return
        val message = currentHudMessage()
        gestureHintText?.let { if (it.text.toString() != message) it.text = message }
    }

    private fun refreshSourceButton() {
        val button = sourceButton ?: return
        val controller = selectedController
        if (demoMode || controller == null) {
            button.text = "Conectar mi música"
            button.contentDescription = "Salir de la demo y conectar mi música"
        } else {
            val app = appDisplayName(controller.packageName)
            button.text = app
            button.contentDescription = "Suena en $app. Cambiar de reproductor"
            button.setTextColor(Palette.CREAM)
            button.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, R.drawable.ic_expand, 0)
            button.compoundDrawablePadding = dp(4)
        }
    }

    private fun renderTrack() {
        refreshSourceButton()
        if (demoMode) {
            albumTitleText?.text = DEMO_TRACKS[demoTrackIndex]
            albumArtistText?.text = "Demo sin sonido"
            albumCover?.visibility = View.VISIBLE
            albumCover?.setImageResource(R.drawable.demo_cover)
            return
        }
        albumTitleText?.text = metadata?.getString(MediaMetadata.METADATA_KEY_TITLE)
            ?.takeIf { it.isNotBlank() } ?: "Pista sin título"
        albumArtistText?.text = metadata?.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?.takeIf { it.isNotBlank() } ?: "Artista desconocido"
        val artwork = metadata?.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: metadata?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
        albumCover?.setImageBitmap(artwork)
        albumCover?.visibility = if (artwork == null) View.GONE else View.VISIBLE
    }

    private fun renderStatus() {
        if (currentScreen == Screen.PLAYER) renderTrack()
        noSessionStatusText?.apply {
            text = sessionUnavailableMessage.orEmpty()
            visibility = if (sessionUnavailableMessage == null) View.GONE else View.VISIBLE
        }
        noSessionPickButton?.visibility = if (activeSessionCount > 0) View.VISIBLE else View.GONE
        updateControlAvailability()
        updateProgressUi()
        refreshPlayerHudControls()
        refreshSettingsSourceUi()
        refreshSettingsCalibrationState()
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
            "Tres pistas de muestra, sin sonido."
        } else if (!hasNotificationAccess()) {
            "Falta dar acceso a las notificaciones."
        } else {
            val ctrl = selectedController
            if (ctrl == null) {
                "No hay nada sonando ahora."
            } else {
                "Conectado a ${appDisplayName(ctrl.packageName)}."
            }
        }
        sourceStatusText?.text = sourceSummary

        settingsSourceDemoBtn?.let { it.styleSegment(demoMode, true) }
        settingsSourceExternalBtn?.let { it.styleSegment(!demoMode, true) }

        settingsExternalButton?.apply {
            if (demoMode) {
                visibility = View.GONE
            } else {
                visibility = View.VISIBLE
                text = if (hasNotificationAccess()) "Elegir reproductor" else "Dar acceso"
            }
        }
    }

    private fun refreshSettingsCalibrationState() {
        if (currentScreen != Screen.SETTINGS) return
        settingsCalibrateButton?.isEnabled = canCalibrateFromCurrentSource()
    }

    private fun refreshMethodSelectorUi() {
        if (currentScreen != Screen.SETTINGS) return
        settingsMethodProximityBtn?.let {
            it.styleSegment(
                playPauseGestureMethod == PlayPauseGestureMethod.PROXIMITY,
                proximitySensor != null
            )
        }
        settingsMethodLightBtn?.let {
            it.styleSegment(
                playPauseGestureMethod == PlayPauseGestureMethod.LIGHT,
                lightSensor != null
            )
        }
        settingsMethodNoteText?.text = when {
            proximitySensor == null && lightSensor == null ->
                "Este teléfono no tiene sensor de proximidad ni de luz."
            playPauseGestureMethod == PlayPauseGestureMethod.PROXIMITY ->
                "Acerca la mano a la parte de arriba y retírala."
            else ->
                "Necesita un lugar iluminado. Una sombra puede activarlo."
        }
    }

    private fun formatTime(timeMillis: Long): String {
        val totalSeconds = (timeMillis / 1000L).coerceAtLeast(0L)
        return "%d:%02d".format(totalSeconds / 60L, totalSeconds % 60L)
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
        setCommandFeedback("Mantén quieto el teléfono")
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
            "Tu reproductor"
        } catch (_: SecurityException) {
            "Tu reproductor"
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
                if (state != null && pendingSeek != null) {
                    val speed = if (state.state == PlaybackState.STATE_PLAYING) state.playbackSpeed else 0f
                    if (pendingSeek?.matches(state.position, state.lastPositionUpdateTime, speed) == true) {
                        cancelSeek()
                        setCommandFeedback("Posición actualizada")
                    }
                }
                updateCommandObservation()
                renderStatus()
            }

            override fun onMetadataChanged(newMetadata: MediaMetadata?) {
                if (!isCurrent()) return
                if (metadataKey(metadata) != metadataKey(newMetadata)) cancelSeek()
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
        cancelSeek()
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

    private fun handleProximity(
        event: SensorEvent,
        sensorTimestampMs: Long,
        uiNowMs: Long,
        dispatchCommands: Boolean
    ) {
        val value = event.values[0]
        val maximum = event.sensor.maximumRange
        latestProximityValue = value
        if (proximityDetector.update(value, maximum, sensorTimestampMs)) {
            proximityGestureCount++
            proximityStatus = "Gesto #$proximityGestureCount detectado: reproducir o pausar."
            if (dispatchCommands) {
                confirmGesture()
                sendToggleCommand(fromGesture = true)
            }
        }
        if (dispatchCommands) showCovered(proximityDetector.isNear == true)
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
                confirmGesture()
                sendToggleCommand(fromGesture = true)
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
        if (dispatchCommands) showCovered(lightDetector.state == LightCoverState.COVERED)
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
        // Elevation of the phone's X axis: same meaning flat or upright, unlike getOrientation's roll.
        val rollDegrees = Math.toDegrees(asin(-rotationMatrix[6].coerceIn(-1f, 1f)).toDouble()).toFloat()
        if (!rollDegrees.isFinite()) {
            tiltDetector.update(Float.NaN, sensorTimestampMs)
            tiltStatus = "Lectura no válida; calibración reiniciada."
            renderTiltPanel(uiNowMs)
            return
        }
        latestRollDegrees = rollDegrees

        val detected = tiltDetector.update(rollDegrees, sensorTimestampMs)
        val relativeRoll = tiltDetector.relativeRollDegrees(rollDegrees)
        if (dispatchCommands) showLean(relativeRoll)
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
                        confirmGesture()
                        sendCommand(MediaCommand.PREVIOUS, fromGesture = true)
                    }
                }
                TiltDirection.RIGHT -> {
                    rightTiltCount++
                    tiltStatus = "Inclinación derecha #$rightTiltCount; siguiente pista."
                    if (dispatchCommands) {
                        confirmGesture()
                        sendCommand(MediaCommand.NEXT, fromGesture = true)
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

    private fun showLean(relativeRoll: Float?) {
        val amount = (relativeRoll ?: 0f) / PalmGestureProfile.TILT_TRIGGER_DEGREES
        val visible = if (abs(amount) < LEAN_DEAD_ZONE) 0f else amount.coerceIn(-1f, 1f)
        stage?.lean = if (invertTiltDirection) -visible else visible
    }

    private fun showCovered(covered: Boolean) {
        stage?.covered = covered
        refreshPlayerHudControls()
    }

    private fun renderProximityPanel(timestampMillis: Long, force: Boolean = false) {
        val target = proximityText ?: return
        val previous = lastProximityUiUpdate
        if (!force && previous != null && timestampMillis - previous < SENSOR_UI_INTERVAL_MS) return
        lastProximityUiUpdate = timestampMillis
        val raw = latestProximityValue?.let { "${formatDegrees(it)} cm" } ?: "sin lecturas"
        target.text = "Proximidad: $raw\n$proximityStatus"
    }

    private fun renderTiltPanel(timestampMillis: Long, force: Boolean = false) {
        val target = tiltText ?: return
        val previous = lastTiltUiUpdate
        if (!force && previous != null && timestampMillis - previous < SENSOR_UI_INTERVAL_MS) return
        lastTiltUiUpdate = timestampMillis
        val angle = latestRollDegrees?.let { tiltDetector.relativeRollDegrees(it) }
            ?.let { "${formatDegrees(it)}°" } ?: "sin lecturas"
        target.text = "Inclinación: $angle\n$tiltStatus"
    }

    private fun renderLightPanel(timestampMillis: Long, force: Boolean = false) {
        val target = lightText ?: return
        val previous = lastLightUiUpdate
        if (!force && previous != null && timestampMillis - previous < SENSOR_UI_INTERVAL_MS) return
        lastLightUiUpdate = timestampMillis
        val lux = latestLux?.let { "${formatDegrees(it)} lux" } ?: "sin lecturas"
        target.text = "Luz: $lux\n$lightStatus"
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
        val names = listOfNotNull(rotationSensor, proximitySensor, lightSensor).map { it.name }
        target.text = if (names.isEmpty()) "Este teléfono no tiene estos sensores."
        else "Sensores de este teléfono: ${names.joinToString()}"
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
        tiltDetector.pause()
        latestRollDegrees = null
        stage?.lean = 0f
        stage?.covered = false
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

    // Apple Music 7.1 may ignore direct external transport calls. Use Android's
    // media-key route only when the selected session is the exact current target.
    // Never retry an action via a second route, as it could skip twice.
    private fun sendAppleMediaKey(controller: MediaController, command: MediaCommand): Boolean {
        if (controller.packageName != "com.apple.android.music") return false
        // Before API 33 Android cannot tell us which session will receive a global key.
        if (Build.VERSION.SDK_INT >= 33 && !try {
                mediaSessionManager.mediaKeyEventSession == controller.sessionToken
            } catch (_: SecurityException) { false }) {
            setCommandFeedback("Abre Apple Music y reproduce una pista para activar su control multimedia.")
            return true
        }
        val state = controller.playbackState
        val currentMetadata = controller.metadata
        val code = when (command) {
            MediaCommand.PLAY -> KeyEvent.KEYCODE_MEDIA_PLAY
            MediaCommand.PAUSE -> KeyEvent.KEYCODE_MEDIA_PAUSE
            MediaCommand.NEXT -> KeyEvent.KEYCODE_MEDIA_NEXT
            MediaCommand.PREVIOUS -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
            MediaCommand.PLAY_PAUSE -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
        }
        if (!commandTracker.begin(command, SystemClock.elapsedRealtime(), state?.state, metadataKey(currentMetadata), state?.position)) return true
        try {
            val down = SystemClock.uptimeMillis()
            val press = KeyEvent(down, down, KeyEvent.ACTION_DOWN, code, 0)
            fun release() = KeyEvent(down, SystemClock.uptimeMillis(), KeyEvent.ACTION_UP, code, 0)
            if (Build.VERSION.SDK_INT >= 33) {
                val audio = getSystemService(Context.AUDIO_SERVICE) as AudioManager
                audio.dispatchMediaKeyEvent(press)
                audio.dispatchMediaKeyEvent(release())
            } else {
                if (!controller.dispatchMediaButtonEvent(press)) {
                    commandTracker.reset()
                    setCommandFeedback("Apple Music no aceptó el control multimedia.")
                    return true
                }
                controller.dispatchMediaButtonEvent(release())
            }
            scheduleCommandTimeout()
        } catch (_: SecurityException) {
            commandTracker.reset()
            setCommandFeedback("Android no permitió el control multimedia.")
        } catch (_: IllegalStateException) {
            commandTracker.reset()
            setCommandFeedback("El reproductor no está disponible.")
        }
        return true
    }
    private fun sendToggleCommand(fromGesture: Boolean) {
        if (demoMode) {
            val command = if (demoPlaying) MediaCommand.PAUSE else MediaCommand.PLAY
            sendCommand(command, fromGesture)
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
                sendCommand(desiredCommand, fromGesture)
            actions and PlaybackState.ACTION_PLAY_PAUSE != 0L ->
                sendPlayPauseMediaKey(controller, fromGesture)
            else -> setCommandFeedback("Este reproductor no admite alternar reproducción desde aquí.")
        }
    }

    private fun sendCommand(
        command: MediaCommand,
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
                    demoTrackIndex = (demoTrackIndex + 1) % DEMO_TRACKS.size
                    demoPositionMs = 0L
                }
                MediaCommand.PREVIOUS -> {
                    demoTrackIndex = (demoTrackIndex + DEMO_TRACKS.size - 1) % DEMO_TRACKS.size
                    demoPositionMs = 0L
                }
            }
            animateConfirmedCommand(command)
            renderStatus()
            return
        }
        if (command == MediaCommand.PLAY_PAUSE) {
            sendToggleCommand(fromGesture)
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
            setCommandFeedback("Este reproductor no permite esa acción.")
            return
        }
        if (sendAppleMediaKey(controller, command)) return
        if (!commandTracker.begin(command, SystemClock.elapsedRealtime(), state?.state, metadataKey(metadata), state?.position)) {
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
            scheduleCommandTimeout()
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
        if (sendAppleMediaKey(controller, MediaCommand.PLAY_PAUSE)) return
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
            controller.dispatchMediaButtonEvent(
                KeyEvent(downTime, upTime, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, 0)
            )
            scheduleCommandTimeout()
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
        unregisterActiveSessionsListener()
        showUnavailableSession(
            "Permiso retirado o reproductor no disponible.",
            "Acción sin confirmar: falta el permiso de acceso."
        )
    }

    private fun scheduleCommandTimeout() {
        setCommandFeedback(waitingDescription())
        mainHandler.removeCallbacks(timeoutTick)
        mainHandler.postDelayed(timeoutTick, 100L)
    }

    private fun waitingDescription(): String =
        "Esperando respuesta del reproductor..."

    private fun timeoutDescription(): String =
        "El reproductor no respondió. Inténtalo otra vez."

    private fun updateCommandObservation() {
        if (commandTracker.status != CommandStatus.SENT) return
        val status = commandTracker.observe(
            playbackState?.state,
            metadataKey(metadata),
            SystemClock.elapsedRealtime(),
            playbackState?.position
        )
        when (status) {
            CommandStatus.CONFIRMED -> {
                commandTracker.command?.let(::animateConfirmedCommand)
                Log.d("PixelWaveRoute", "observed confirmed state=${playbackState?.state}")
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

    companion object {
        private const val COMMAND_TIMEOUT_MS = 2_000L
        private val DEMO_TRACKS = listOf("Lluvia de medianoche", "Luces del barrio", "Vinilo al amanecer")
        private const val PROGRESS_MAX = 1_000
        private const val FEEDBACK_MS = 2_200L
        private const val CENTERED_DEGREES = 10f
        private const val LEAN_DEAD_ZONE = 0.15f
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
