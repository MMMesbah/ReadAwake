package com.readawake.app.service

import android.annotation.SuppressLint
import android.app.ForegroundServiceStartNotAllowedException
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.readawake.app.MainActivity
import com.readawake.app.R
import com.readawake.app.data.AwakeMode
import com.readawake.app.data.KeepAwakeController
import com.readawake.app.data.ScreenWakeMode

/**
 * Foreground service that holds either a bright or dim [PowerManager.WakeLock] while active
 * and automatically stops when timed presets expire or when toggled off.
 */
class KeepAwakeService : Service() {

    private var wakeLock: PowerManager.WakeLock? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    private var autoStopRunnable: Runnable? = null
    private var isForegroundActive = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null) {
            stopSelf()
            return START_NOT_STICKY
        }

        val controller = KeepAwakeController.getInstance(applicationContext)

        if (intent.action == ACTION_STOP) {
            stopKeepAwake()
            return START_NOT_STICKY
        }

        if (intent.action == ACTION_WIDGET_TOGGLE && controller.state.value.isActive) {
            if (!isForegroundActive) {
                val currentState = controller.state.value
                if (!startForegroundSafe(buildNotification(currentState.selectedMode))) {
                    stopKeepAwake()
                    return START_NOT_STICKY
                }
                isForegroundActive = true
            }
            stopKeepAwake()
            return START_NOT_STICKY
        }

        val currentState = controller.state.value
        val mode = intent.getStringExtra(EXTRA_MODE)
            ?.let(AwakeMode::fromStorageKey)
            ?: currentState.selectedMode
        val wakeMode = intent.getStringExtra(EXTRA_WAKE_MODE)
            ?.let(ScreenWakeMode::fromStorageKey)
            ?: currentState.screenWakeMode

        val overrideDurationMs = if (intent.hasExtra(EXTRA_OVERRIDE_DURATION_MS)) {
            intent.getLongExtra(EXTRA_OVERRIDE_DURATION_MS, -1L).takeIf { it > 0L }
        } else {
            null
        }
        val effectiveDurationMs = overrideDurationMs ?: mode.durationMs

        if (!startForegroundSafe(buildNotification(mode))) {
            stopKeepAwake()
            return START_NOT_STICKY
        }
        isForegroundActive = true

        if (!acquireWakeLock(wakeMode, effectiveDurationMs)) {
            stopKeepAwake()
            return START_NOT_STICKY
        }

        controller.onServiceStarted(
            mode = mode,
            wakeMode = wakeMode,
            effectiveDurationMs = effectiveDurationMs
        )
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        cancelAutoStopTimer()
        releaseWakeLock()
        isForegroundActive = false
        KeepAwakeController.getInstance(applicationContext).onServiceStopped()
        super.onDestroy()
    }

    private fun startForegroundSafe(notification: Notification): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            true
        } catch (e: Exception) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                e is ForegroundServiceStartNotAllowedException
            ) {
                false
            } else {
                throw e
            }
        }
    }

    private fun acquireWakeLock(wakeMode: ScreenWakeMode, durationMs: Long?): Boolean {
        cancelAutoStopTimer()
        releaseWakeLock()

        val powerManager = getSystemService(PowerManager::class.java) ?: return false

        @Suppress("DEPRECATION")
        val wakeLockLevel = when (wakeMode) {
            ScreenWakeMode.KEEP_BRIGHT -> PowerManager.SCREEN_BRIGHT_WAKE_LOCK
            ScreenWakeMode.ALLOW_DIM -> PowerManager.SCREEN_DIM_WAKE_LOCK
        }

        val lock = powerManager.newWakeLock(wakeLockLevel, WAKE_LOCK_TAG).apply {
            setReferenceCounted(false)
        }

        if (durationMs != null) {
            lock.acquire(durationMs)
            scheduleAutoStop(durationMs)
        } else {
            acquireIndefinitely(lock)
        }

        wakeLock = lock
        return true
    }

    @SuppressLint("WakelockTimeout")
    private fun acquireIndefinitely(lock: PowerManager.WakeLock) {
        lock.acquire()
    }

    private fun scheduleAutoStop(durationMs: Long) {
        val runnable = Runnable { stopKeepAwake() }
        autoStopRunnable = runnable
        mainHandler.postDelayed(runnable, durationMs)
    }

    private fun cancelAutoStopTimer() {
        autoStopRunnable?.let { mainHandler.removeCallbacks(it) }
        autoStopRunnable = null
    }

    private fun releaseWakeLock() {
        val lock = wakeLock ?: return
        try {
            if (lock.isHeld) {
                lock.release()
            }
        } catch (_: RuntimeException) {
            // WakeLock may already have been released by the system.
        } finally {
            wakeLock = null
        }
    }

    private fun stopKeepAwake() {
        cancelAutoStopTimer()
        releaseWakeLock()
        if (isForegroundActive) {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            isForegroundActive = false
        }
        KeepAwakeController.getInstance(applicationContext).onServiceStopped()
        stopSelf()
    }

    private fun ensureNotificationChannel() {
        val notificationManager = getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.notification_channel_description)
            setShowBadge(false)
            enableLights(false)
            enableVibration(false)
            setSound(null, null)
        }
        notificationManager.createNotificationChannel(channel)
    }

    private fun buildNotification(mode: AwakeMode): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        val openAppPendingIntent = PendingIntent.getActivity(
            this,
            REQUEST_CODE_OPEN_APP,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = createStopIntent(this)
        val stopPendingIntent = PendingIntent.getService(
            this,
            REQUEST_CODE_STOP,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val contentText = if (mode == AwakeMode.INDEFINITE) {
            getString(R.string.notification_text_indefinite)
        } else {
            getString(R.string.notification_text_timed_format, getString(mode.labelRes))
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_tile_read_awake_on)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(contentText)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(openAppPendingIntent)
            .addAction(
                0,
                getString(R.string.notification_turn_off),
                stopPendingIntent
            )
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "read_awake_service_channel"
        private const val NOTIFICATION_ID = 101
        private const val REQUEST_CODE_OPEN_APP = 2001
        private const val REQUEST_CODE_STOP = 2002
        private const val WAKE_LOCK_TAG = "ReadAwake:KeepScreenOn"
        private const val EXTRA_MODE = "extra_mode"
        private const val EXTRA_WAKE_MODE = "extra_wake_mode"
        private const val EXTRA_OVERRIDE_DURATION_MS = "extra_override_duration_ms"

        const val ACTION_START = "com.readawake.app.action.START"
        const val ACTION_STOP = "com.readawake.app.action.STOP"
        const val ACTION_WIDGET_TOGGLE = "com.readawake.app.action.WIDGET_TOGGLE"

        fun createStartIntent(
            context: Context,
            mode: AwakeMode,
            wakeMode: ScreenWakeMode,
            overrideDurationMs: Long? = null
        ): Intent {
            return Intent(context, KeepAwakeService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_MODE, mode.name)
                putExtra(EXTRA_WAKE_MODE, wakeMode.name)
                if (overrideDurationMs != null && overrideDurationMs > 0L) {
                    putExtra(EXTRA_OVERRIDE_DURATION_MS, overrideDurationMs)
                }
            }
        }

        fun createStopIntent(context: Context): Intent {
            return Intent(context, KeepAwakeService::class.java).apply {
                action = ACTION_STOP
            }
        }

        fun createWidgetToggleIntent(context: Context): Intent {
            return Intent(context, KeepAwakeService::class.java).apply {
                action = ACTION_WIDGET_TOGGLE
            }
        }
    }
}
