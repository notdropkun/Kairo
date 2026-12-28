package com.kairos.app.focus

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.app.ForegroundServiceStartNotAllowedException
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.ComposeView
import androidx.core.app.NotificationCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.kairos.app.KairosApplication
import com.kairos.app.MainActivity
import com.kairos.app.notifications.StudyReminderScheduler
import com.kairos.app.R
import com.kairos.app.data.local.FocusMode
import com.kairos.app.data.preferences.UserPreferences
import com.kairos.app.domain.StudyDayCalculator
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.hypot
import kotlin.math.roundToInt

class FocusTimerService : LifecycleService(), ViewModelStoreOwner, SavedStateRegistryOwner {

    private val store = ViewModelStore()
    private val savedStateController = SavedStateRegistryController.create(this)

    override val viewModelStore: ViewModelStore get() = store
    override val savedStateRegistry: SavedStateRegistry get() = savedStateController.savedStateRegistry

    private lateinit var notificationManager: NotificationManager
    private lateinit var windowManager: WindowManager

    private var pillHost: SmoothDragOverlayHost? = null
    private var pillParams: WindowManager.LayoutParams? = null
    private var restView: ComposeView? = null
    private var lastNotificationUpdateMs = 0L

    override fun onCreate() {
        super.onCreate()
        savedStateController.performRestore(null)
        notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        createNotificationChannels()
        observeCoordinator()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        val coordinator = (application as KairosApplication).container.focusCoordinator

        // A sticky restart can recreate the service after the process died with no live
        // session. Never leave a foreground notification behind for an idle coordinator.
        if (coordinator.state.value.phase == FocusPhase.IDLE &&
            intent?.action != ACTION_STOP
        ) {
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        when (intent?.action) {
            ACTION_PAUSE -> coordinator.pauseFocus()
            ACTION_RESUME -> {
                val state = coordinator.state.value
                if (state.studyMethod == StudyMethod.FOCUS_53_17 &&
                    (state.phase == FocusPhase.RESTING || state.phase == FocusPhase.REST_OVER)
                ) coordinator.skipRestAndContinue()
                else coordinator.resumeFocus()
            }
            ACTION_FINISH -> coordinator.finishSessionAndOpenReflection()
            ACTION_FINISH_STARTER -> coordinator.finishFiveMinuteStart()
            ACTION_STOP -> {
                removeOverlays()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            else -> {
                val notification = buildFocusNotification(coordinator.state.value)
                try {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                        startForeground(
                            NOTIF_ID,
                            notification,
                            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                        )
                    } else {
                        startForeground(NOTIF_ID, notification)
                    }
                } catch (_: SecurityException) {
                    stopSelf()
                    return START_NOT_STICKY
                } catch (e: RuntimeException) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && e is ForegroundServiceStartNotAllowedException) {
                        stopSelf()
                        return START_NOT_STICKY
                    }
                    throw e
                }
            }
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent): IBinder? = super.onBind(intent)

    override fun onDestroy() {
        removeOverlays()
        stopForeground(STOP_FOREGROUND_REMOVE)
        store.clear()
        super.onDestroy()
    }

    private fun observeCoordinator() {
        val container = (application as KairosApplication).container
        val coordinator = container.focusCoordinator

        lifecycleScope.launch {
            var previousPhase = FocusPhase.IDLE
            coordinator.state.collect { state ->
                if (previousPhase == FocusPhase.STARTER_COMPLETE && state.phase != FocusPhase.STARTER_COMPLETE) {
                    notificationManager.cancel(STARTER_ALERT_NOTIF_ID)
                }
                if ((previousPhase == FocusPhase.RESTING || previousPhase == FocusPhase.REST_OVER) &&
                    state.phase != FocusPhase.RESTING && state.phase != FocusPhase.REST_OVER
                ) notificationManager.cancel(LONG_FOCUS_ALERT_NOTIF_ID)
                previousPhase = state.phase
                if (state.phase == FocusPhase.IDLE || state.phase == FocusPhase.REFLECTION_PENDING) {
                    removeOverlays()
                    if (state.phase == FocusPhase.IDLE) {
                        stopForeground(STOP_FOREGROUND_REMOVE)
                        stopSelf()
                    }
                    return@collect
                }

                val now = SystemClock.elapsedRealtime()
                if (now - lastNotificationUpdateMs >= 1000L || state.phase != FocusPhase.FOCUSING) {
                    lastNotificationUpdateMs = now
                    try {
                        notificationManager.notify(NOTIF_ID, buildFocusNotification(state))
                    } catch (_: SecurityException) {
                        // Notification permission may have been revoked while running
                    }
                }

                if (Settings.canDrawOverlays(this@FocusTimerService)) {
                    val showRestOverlay = state.studyMethod == StudyMethod.CUSTOM &&
                        (state.phase == FocusPhase.RESTING || state.phase == FocusPhase.REST_OVER)
                    if (showRestOverlay) {
                        removePillOverlay()
                        ensureRestOverlay()
                    } else {
                        removeRestOverlay()
                        if (state.mode == FocusMode.YOUTUBE) {
                            ensurePillOverlay()
                        } else {
                            removePillOverlay()
                        }
                    }
                }
            }
        }

        lifecycleScope.launch {
            coordinator.haptics.collect { event ->
                when (event) {
                    FocusHapticEvent.BlockCompleteRestStart -> {
                        requestTransientAudioFocusPause()
                        vibratePulse(longArrayOf(0, 45, 65, 45, 65, 45, 65, 45, 65, 45))
                        if (coordinator.state.value.studyMethod == StudyMethod.FOCUS_53_17) {
                            postMilestoneAlert("Time for a break", "Take a 17-minute break.", LONG_FOCUS_ALERT_NOTIF_ID)
                        } else postMilestoneAlert("Rest time", "Step back for a 10-minute reset.")
                    }
                    FocusHapticEvent.StarterComplete -> {
                        vibratePulse(longArrayOf(0, 90, 60, 90))
                        postMilestoneAlert("Five minutes done", "Keep studying or finish for now.", STARTER_ALERT_NOTIF_ID)
                    }
                    FocusHapticEvent.RestComplete -> {
                        vibratePulse(longArrayOf(0, 45, 65, 45, 65, 45, 65, 45, 65, 45))
                        if (coordinator.state.value.studyMethod == StudyMethod.FOCUS_53_17) {
                            postMilestoneAlert("Break complete", "Start another focus block when you're ready.", LONG_FOCUS_ALERT_NOTIF_ID)
                        } else postMilestoneAlert("Rest complete", "Continue your lecture when ready.")
                    }
                    FocusHapticEvent.StillStudyingCheckIn -> {
                        vibratePulse(longArrayOf(0, 90, 60, 90))
                    }
                    FocusHapticEvent.NoteSaved -> {
                        vibratePulse(longArrayOf(0, 45))
                    }
                }
            }
        }
    }

    private fun ensurePillOverlay() {
        if (pillHost != null) return
        val container = (application as KairosApplication).container
        val coordinator = container.focusCoordinator
        val displayMetrics = resources.displayMetrics

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (displayMetrics.widthPixels * 0.18f).roundToInt()
            y = (44 * displayMetrics.density).roundToInt()
        }

        val host = SmoothDragOverlayHost(
            context = this,
            windowManager = windowManager,
            layoutParams = params,
            onPositionSettled = { xFrac, yDp ->
                lifecycleScope.launch {
                    container.preferencesRepository.savePillPosition(xFrac, yDp)
                }
            }
        ).apply {
            setViewTreeLifecycleOwner(this@FocusTimerService)
            setViewTreeViewModelStoreOwner(this@FocusTimerService)
            setViewTreeSavedStateRegistryOwner(this@FocusTimerService)
        }

        lifecycleScope.launch {
            val prefs = container.preferencesRepository.preferencesFlow.first()
            val usableW = (displayMetrics.widthPixels - (220 * displayMetrics.density)).coerceAtLeast(100f)
            params.x = (usableW * prefs.pillXFraction).roundToInt().coerceAtLeast(16)
            params.y = (prefs.pillYDp * displayMetrics.density).roundToInt().coerceAtLeast(36)
            runCatching { windowManager.updateViewLayout(host, params) }
        }

        val composeView = ComposeView(this).apply {
            setViewTreeLifecycleOwner(this@FocusTimerService)
            setViewTreeViewModelStoreOwner(this@FocusTimerService)
            setViewTreeSavedStateRegistryOwner(this@FocusTimerService)
            setContent {
                val state by coordinator.state.collectAsState()
                val prefs by container.preferencesRepository.preferencesFlow.collectAsState(
                    initial = UserPreferences()
                )
                com.kairos.app.ui.theme.KairosTheme(
                    themeMode = prefs.themeMode,
                    darkAccent = prefs.darkAccent,
                    lightAccent = prefs.lightAccent,
                    hapticsEnabled = prefs.hapticsEnabled
                ) {
                    FloatingDynamicPill(
                        state = state,
                        waitPromptMinutes = prefs.waitPromptMinutes,
                        onRequestInputFocus = { needsKeyboard ->
                            val p = pillParams ?: return@FloatingDynamicPill
                            val base = WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
                            p.flags = if (needsKeyboard) base else (base or WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE)
                            runCatching { windowManager.updateViewLayout(host, p) }
                                .onFailure { android.util.Log.e("KairosPill", "updateViewLayout failed", it) }
                        },
                        onPause = { coordinator.pauseFocus() },
                        onResume = { coordinator.resumeFocus() },
                        onWaitSolving = { mins -> coordinator.enterSolvingWaitMode(mins) },
                        onAddTimePacket = { mins -> coordinator.addTimePacket(mins) },
                        onSaveNote = { text -> coordinator.saveTimestampNote(text) },
                        onFinish = {
                            coordinator.finishSessionAndOpenReflection()
                            openMainApp()
                        }
                    )
                }
            }
        }

        host.addView(composeView)
        pillParams = params
        pillHost = host
        runCatching {
            windowManager.addView(host, params)
            android.util.Log.i("KairosPill", "Added floating pill overlay at x=${params.x}, y=${params.y}")
        }.onFailure { err ->
            android.util.Log.e("KairosPill", "Failed adding floating pill overlay", err)
            pillHost = null
            pillParams = null
        }
    }

    private fun ensureRestOverlay() {
        if (restView != null) return
        val coordinator = (application as KairosApplication).container.focusCoordinator
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT
        ).apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                flags = flags or WindowManager.LayoutParams.FLAG_BLUR_BEHIND
                blurBehindRadius = 92
            }
        }
        val view = ComposeView(this).apply {
            setViewTreeLifecycleOwner(this@FocusTimerService)
            setViewTreeViewModelStoreOwner(this@FocusTimerService)
            setViewTreeSavedStateRegistryOwner(this@FocusTimerService)
            setContent {
                val state by coordinator.state.collectAsState()
                val prefs by (application as KairosApplication).container.preferencesRepository
                    .preferencesFlow.collectAsState(initial = UserPreferences())
                com.kairos.app.ui.theme.KairosTheme(
                    themeMode = prefs.themeMode,
                    darkAccent = prefs.darkAccent,
                    lightAccent = prefs.lightAccent,
                    hapticsEnabled = prefs.hapticsEnabled
                ) {
                    FullScreenRestOverlay(
                        state = state,
                        onAddPacket = { mins -> coordinator.addTimePacket(mins) },
                        onAddExtraRest = { mins -> coordinator.addExtraRestMinutes(mins) },
                        onContinueLecture = { coordinator.skipRestAndContinue() },
                        onFinishSession = {
                            coordinator.finishSessionAndOpenReflection()
                            openMainApp()
                        }
                    )
                }
            }
        }
        restView = view
        runCatching {
            windowManager.addView(view, params)
            android.util.Log.i("KairosPill", "Added full-screen rest overlay")
        }.onFailure { err ->
            android.util.Log.e("KairosPill", "Failed adding rest overlay", err)
            restView = null
        }
    }

    private fun removePillOverlay() {
        pillHost?.let {
            it.cancelAnimations()
            runCatching { windowManager.removeView(it) }
        }
        pillHost = null
        pillParams = null
    }

    private fun removeRestOverlay() {
        restView?.let { runCatching { windowManager.removeView(it) } }
        restView = null
    }

    private fun removeOverlays() {
        removePillOverlay()
        removeRestOverlay()
    }

    private fun buildFocusNotification(state: FocusRuntimeState): Notification {
        val starterComplete = state.phase == FocusPhase.STARTER_COMPLETE
        val longBreak = state.studyMethod == StudyMethod.FOCUS_53_17 &&
            (state.phase == FocusPhase.RESTING || state.phase == FocusPhase.REST_OVER)
        val openAppIntent = PendingIntent.getActivity(
            this,
            0,
            if (state.studyMethod == StudyMethod.CUSTOM) Intent(this, MainActivity::class.java)
            else StudyReminderScheduler.openStudyMethods(this),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val isRunning = state.phase == FocusPhase.FOCUSING || state.phase == FocusPhase.WAITING_SOLVING
        val toggleActionIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, FocusTimerService::class.java).apply {
                action = if (isRunning) ACTION_PAUSE else ACTION_RESUME
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val finishActionIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, FocusTimerService::class.java).apply {
                action = if (starterComplete) ACTION_FINISH_STARTER else ACTION_FINISH
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = when (state.phase) {
            FocusPhase.STARTER_COMPLETE -> "Five minutes done"
            FocusPhase.ARMED_WAIT_LECTURE -> "Pick a lecture in YouTube"
            FocusPhase.RESTING -> "Rest • ${StudyDayCalculator.formatDurationHms(state.restRemainingMs)}"
            FocusPhase.REST_OVER -> "Rest complete — Ready to continue"
            FocusPhase.PAUSED -> "Paused • ${state.subjectName}"
            FocusPhase.WAITING_SOLVING -> "Solving problem • ${state.subjectName}"
            else -> state.currentLecture?.title ?: state.subjectName
        }

        val subtitle = when {
            starterComplete -> "Keep studying or finish for now."
            longBreak -> if (state.phase == FocusPhase.RESTING) "Break time" else "Start another block when you're ready."
            state.phase == FocusPhase.ARMED_WAIT_LECTURE ->
                "Timer starts automatically when lecture plays"
            state.mode == FocusMode.YOUTUBE && state.currentLecture != null ->
                "${state.currentLecture.channelName} • Active ${StudyDayCalculator.formatDurationHms(state.activeStudyMs)}"
            state.useStopwatch ->
                "Stopwatch • ${StudyDayCalculator.formatDurationHms(state.activeStudyMs)}"
            else ->
                "Focus • ${StudyDayCalculator.formatDurationHms(state.blockRemainingMs)} remaining"
        }

        val builder = NotificationCompat.Builder(this, CHANNEL_FOCUS)
            .setSmallIcon(R.drawable.ic_kairos_notif)
            .setContentTitle(title)
            .setContentText(subtitle)
            .setContentIntent(openAppIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_STOPWATCH)
            .addAction(0, when {
                starterComplete -> "Keep studying"
                longBreak -> "Start next block"
                isRunning -> "Pause"
                else -> "Resume"
            }, toggleActionIntent)
            .addAction(0, if (starterComplete) "Finish for now" else "Finish", finishActionIntent)

        if (isRunning && state.phase != FocusPhase.RESTING) {
            if (state.useStopwatch) {
                builder.setUsesChronometer(true)
                    .setWhen(System.currentTimeMillis() - state.activeStudyMs)
            } else {
                builder.setUsesChronometer(true)
                    .setChronometerCountDown(true)
                    .setWhen(System.currentTimeMillis() + state.blockRemainingMs)
            }
        } else if (state.phase == FocusPhase.RESTING) {
            builder.setUsesChronometer(true)
                .setChronometerCountDown(true)
                .setWhen(System.currentTimeMillis() + state.restRemainingMs)
        }

        return builder.build()
    }

    private fun postMilestoneAlert(title: String, body: String, alertId: Int = ALERT_NOTIF_ID) {
        val openIntent = PendingIntent.getActivity(
            this,
            3,
            if (alertId == ALERT_NOTIF_ID) Intent(this, MainActivity::class.java)
            else StudyReminderScheduler.openStudyMethods(this),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val alert = NotificationCompat.Builder(this, CHANNEL_ALERTS)
            .setSmallIcon(R.drawable.ic_kairos_notif)
            .setContentTitle(title)
            .setContentText(body)
            .setContentIntent(openIntent)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        try {
            notificationManager.notify(alertId, alert)
        } catch (_: SecurityException) {
            // Notification permission may have been revoked while running.
        }
    }

    private fun createNotificationChannels() {
        val focusChannel = NotificationChannel(
            CHANNEL_FOCUS,
            "Active Focus Timer",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Persistent live timer in your notification panel"
        }
        val alertChannel = NotificationChannel(
            CHANNEL_ALERTS,
            "Rest & Check-in Alerts",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Notifications when a focus block or rest period ends"
        }
        notificationManager.createNotificationChannel(focusChannel)
        notificationManager.createNotificationChannel(alertChannel)
    }

    private fun requestTransientAudioFocusPause() {
        val am = getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            .build()
        am.requestAudioFocus(req)
        am.abandonAudioFocusRequest(req)
    }

    private suspend fun vibratePulse(pattern: LongArray) {
        val prefs = (application as KairosApplication).container.preferencesRepository.preferencesFlow.first()
        if (!prefs.hapticsEnabled || Settings.System.getInt(contentResolver, Settings.System.HAPTIC_FEEDBACK_ENABLED, 0) == 0) return
        val filter = getSystemService(NotificationManager::class.java)?.currentInterruptionFilter
        if (filter == NotificationManager.INTERRUPTION_FILTER_NONE || filter == NotificationManager.INTERRUPTION_FILTER_ALARMS) return
        val effect = VibrationEffect.createWaveform(pattern, -1)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val vm = getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vm?.defaultVibrator?.vibrate(effect)
        } else {
            @Suppress("DEPRECATION")
            val vib = getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            vib?.vibrate(effect)
        }
    }

    private fun openMainApp() {
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        startActivity(intent)
    }

    companion object {
        const val ACTION_START = "com.kairos.app.action.START"
        const val ACTION_STOP = "com.kairos.app.action.STOP"
        const val ACTION_PAUSE = "com.kairos.app.action.PAUSE"
        const val ACTION_RESUME = "com.kairos.app.action.RESUME"
        const val ACTION_FINISH = "com.kairos.app.action.FINISH"
        private const val ACTION_FINISH_STARTER = "com.kairos.app.action.FINISH_STARTER"

        private const val CHANNEL_FOCUS = "kairos_focus_channel"
        private const val CHANNEL_ALERTS = "kairos_alerts_channel"
        private const val NOTIF_ID = 4101
        private const val ALERT_NOTIF_ID = 4102
        private const val STARTER_ALERT_NOTIF_ID = 4106
        private const val LONG_FOCUS_ALERT_NOTIF_ID = 4107
    }
}

/**
 * Hardware-smooth raw-screen-coordinate drag host for WindowManager overlays.
 * Eliminates the classic View-relative coordinate feedback jitter in Jetpack Compose overlays.
 */
@SuppressLint("ViewConstructor")
private class SmoothDragOverlayHost(
    context: Context,
    private val windowManager: WindowManager,
    private val layoutParams: WindowManager.LayoutParams,
    private val onPositionSettled: (xFraction: Float, yDp: Float) -> Unit
) : FrameLayout(context) {

    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
    private var downRawX = 0f
    private var downRawY = 0f
    private var startX = 0
    private var startY = 0
    private var dragging = false
    private var snapAnimator: ValueAnimator? = null

    fun cancelAnimations() {
        snapAnimator?.cancel()
        snapAnimator = null
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                cancelAnimations()
                downRawX = ev.rawX
                downRawY = ev.rawY
                startX = layoutParams.x
                startY = layoutParams.y
                dragging = false
            }
            MotionEvent.ACTION_MOVE -> {
                val dist = hypot(ev.rawX - downRawX, ev.rawY - downRawY)
                if (dist > touchSlop) {
                    dragging = true
                    return true
                }
            }
        }
        return false
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val dm = resources.displayMetrics
        val (minY, bottomInset) = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val insets = windowManager.currentWindowMetrics.windowInsets
                .getInsetsIgnoringVisibility(
                    android.view.WindowInsets.Type.systemBars() or android.view.WindowInsets.Type.displayCutout()
                )
            insets.top to insets.bottom
        } else {
            (24 * dm.density).roundToInt() to 0
        }
        val maxX = (dm.widthPixels - width.coerceAtLeast(180)).coerceAtLeast(0)
        val maxY = (dm.heightPixels - bottomInset - height.coerceAtLeast(120)).coerceAtLeast(minY)

        when (event.actionMasked) {
            MotionEvent.ACTION_MOVE -> {
                layoutParams.x = (startX + (event.rawX - downRawX).roundToInt()).coerceIn(0, maxX)
                layoutParams.y = (startY + (event.rawY - downRawY).roundToInt()).coerceIn(minY, maxY)
                runCatching { windowManager.updateViewLayout(this, layoutParams) }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                dragging = false
                snapToEdgeOrCenter(maxX, dm.density)
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun snapToEdgeOrCenter(maxX: Int, density: Float) {
        val margin = (14 * density).roundToInt()
        val leftX = margin.coerceAtMost(maxX)
        val centerX = (maxX / 2).coerceAtLeast(0)
        val rightX = (maxX - margin).coerceAtLeast(0)

        val currentX = layoutParams.x
        val targetX = listOf(leftX, centerX, rightX).minByOrNull { kotlin.math.abs(it - currentX) } ?: currentX

        snapAnimator?.cancel()
        snapAnimator = ValueAnimator.ofInt(currentX, targetX).apply {
            duration = 220L
            interpolator = DecelerateInterpolator(2.2f)
            addUpdateListener { anim ->
                layoutParams.x = anim.animatedValue as Int
                runCatching { windowManager.updateViewLayout(this@SmoothDragOverlayHost, layoutParams) }
            }
            start()
        }
        val denom = maxX.coerceAtLeast(1).toFloat()
        onPositionSettled((targetX / denom).coerceIn(0f, 1f), (layoutParams.y / density).coerceAtLeast(8f))
    }
}
