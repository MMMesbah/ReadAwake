package com.readawake.app.data

import android.app.ForegroundServiceStartNotAllowedException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Build
import android.os.SystemClock
import android.service.quicksettings.TileService
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import com.readawake.app.service.KeepAwakeService
import com.readawake.app.tile.ReadAwakeTileService
import com.readawake.app.widget.ReadAwakeWidgetProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Live state of [KeepAwakeService] and persisted user preferences.
 */
data class KeepAwakeState(
    val isActive: Boolean = false,
    val selectedMode: AwakeMode = AwakeMode.DEFAULT,
    val endsAtElapsedRealtimeMs: Long? = null,
    val themeMode: AppThemeMode = AppThemeMode.DEFAULT,
    val screenWakeMode: ScreenWakeMode = ScreenWakeMode.DEFAULT
)

sealed interface ServiceStartResult {
    data object Started : ServiceStartResult
    data object BackgroundStartBlocked : ServiceStartResult
    data object Failed : ServiceStartResult
}

sealed interface ToggleOutcome {
    data object Success : ToggleOutcome
    data object BackgroundStartBlocked : ToggleOutcome
    data object StartFailed : ToggleOutcome
}

interface KeepAwakeServiceLauncher {
    fun start(
        mode: AwakeMode,
        wakeMode: ScreenWakeMode,
        overrideDurationMs: Long? = null
    ): ServiceStartResult

    fun stop()
}

interface KeepAwakePreferencesStore {
    fun getSelectedMode(): AwakeMode
    fun setSelectedMode(mode: AwakeMode)
    fun getThemeMode(): AppThemeMode
    fun setThemeMode(themeMode: AppThemeMode)
    fun getScreenWakeMode(): ScreenWakeMode
    fun setScreenWakeMode(wakeMode: ScreenWakeMode)
    fun hasPromptedNotificationPermission(): Boolean
    fun setPromptedNotificationPermission(prompted: Boolean)
}

fun interface QuickSettingsTileNotifier {
    fun requestListeningState()
}

fun interface HomeWidgetNotifier {
    fun updateWidgets(state: KeepAwakeState)
}

/**
 * Single source of truth synchronizing [KeepAwakeService], the Compose UI,
 * [ReadAwakeTileService], and [ReadAwakeWidgetProvider] via a shared [StateFlow].
 */
class KeepAwakeController internal constructor(
    private val serviceLauncher: KeepAwakeServiceLauncher,
    private val preferencesStore: KeepAwakePreferencesStore,
    private val tileNotifier: QuickSettingsTileNotifier,
    private val widgetNotifier: HomeWidgetNotifier = HomeWidgetNotifier {},
    private val elapsedRealtimeClock: () -> Long = { SystemClock.elapsedRealtime() }
) {
    private val lock = Any()
    private val _state = MutableStateFlow(
        KeepAwakeState(
            isActive = false,
            selectedMode = preferencesStore.getSelectedMode(),
            endsAtElapsedRealtimeMs = null,
            themeMode = preferencesStore.getThemeMode(),
            screenWakeMode = preferencesStore.getScreenWakeMode()
        )
    )
    val state: StateFlow<KeepAwakeState> = _state.asStateFlow()

    fun hasPromptedNotificationPermission(): Boolean =
        preferencesStore.hasPromptedNotificationPermission()

    fun markNotificationPermissionPrompted() {
        preferencesStore.setPromptedNotificationPermission(true)
    }

    fun toggle(): ToggleOutcome = synchronized(lock) {
        if (_state.value.isActive) {
            turnOffLocked()
            ToggleOutcome.Success
        } else {
            turnOnLocked(_state.value.selectedMode, _state.value.screenWakeMode)
        }
    }

    fun turnOn(mode: AwakeMode = _state.value.selectedMode): ToggleOutcome = synchronized(lock) {
        turnOnLocked(mode, _state.value.screenWakeMode)
    }

    fun turnOff() = synchronized(lock) {
        turnOffLocked()
    }

    fun selectMode(mode: AwakeMode): ToggleOutcome = synchronized(lock) {
        preferencesStore.setSelectedMode(mode)
        if (_state.value.isActive) {
            return@synchronized turnOnLocked(mode, _state.value.screenWakeMode)
        }
        val updated = _state.value.copy(
            selectedMode = mode,
            endsAtElapsedRealtimeMs = null
        )
        _state.value = updated
        notifySurfaces(updated)
        ToggleOutcome.Success
    }

    fun selectThemeMode(themeMode: AppThemeMode) = synchronized(lock) {
        preferencesStore.setThemeMode(themeMode)
        _state.value = _state.value.copy(themeMode = themeMode)
    }

    fun selectScreenWakeMode(wakeMode: ScreenWakeMode): ToggleOutcome = synchronized(lock) {
        preferencesStore.setScreenWakeMode(wakeMode)
        val current = _state.value
        if (!current.isActive) {
            _state.value = current.copy(screenWakeMode = wakeMode)
            return@synchronized ToggleOutcome.Success
        }

        val remainingMs = current.endsAtElapsedRealtimeMs?.let { endTime ->
            (endTime - elapsedRealtimeClock()).coerceAtLeast(1_000L)
        }

        return@synchronized when (
            serviceLauncher.start(current.selectedMode, wakeMode, remainingMs)
        ) {
            ServiceStartResult.Started -> {
                val updated = current.copy(screenWakeMode = wakeMode)
                _state.value = updated
                notifySurfaces(updated)
                ToggleOutcome.Success
            }
            ServiceStartResult.BackgroundStartBlocked -> {
                val updated = current.copy(
                    isActive = false,
                    screenWakeMode = wakeMode,
                    endsAtElapsedRealtimeMs = null
                )
                _state.value = updated
                notifySurfaces(updated)
                ToggleOutcome.BackgroundStartBlocked
            }
            ServiceStartResult.Failed -> {
                val updated = current.copy(
                    isActive = false,
                    screenWakeMode = wakeMode,
                    endsAtElapsedRealtimeMs = null
                )
                _state.value = updated
                notifySurfaces(updated)
                ToggleOutcome.StartFailed
            }
        }
    }

    fun onServiceStarted(
        mode: AwakeMode,
        wakeMode: ScreenWakeMode,
        effectiveDurationMs: Long? = mode.durationMs
    ) = synchronized(lock) {
        preferencesStore.setSelectedMode(mode)
        preferencesStore.setScreenWakeMode(wakeMode)
        val updated = _state.value.copy(
            isActive = true,
            selectedMode = mode,
            screenWakeMode = wakeMode,
            endsAtElapsedRealtimeMs = effectiveDurationMs?.let { elapsedRealtimeClock() + it }
        )
        _state.value = updated
        notifySurfaces(updated)
    }

    fun onServiceStopped() = synchronized(lock) {
        val current = _state.value
        if (!current.isActive && current.endsAtElapsedRealtimeMs == null) {
            return@synchronized
        }
        val updated = current.copy(
            isActive = false,
            endsAtElapsedRealtimeMs = null
        )
        _state.value = updated
        notifySurfaces(updated)
    }

    private fun turnOnLocked(mode: AwakeMode, wakeMode: ScreenWakeMode): ToggleOutcome {
        preferencesStore.setSelectedMode(mode)
        return when (serviceLauncher.start(mode, wakeMode, null)) {
            ServiceStartResult.Started -> {
                val updated = _state.value.copy(
                    isActive = true,
                    selectedMode = mode,
                    screenWakeMode = wakeMode,
                    endsAtElapsedRealtimeMs = computeEndElapsedRealtime(mode)
                )
                _state.value = updated
                notifySurfaces(updated)
                ToggleOutcome.Success
            }
            ServiceStartResult.BackgroundStartBlocked -> {
                val updated = _state.value.copy(
                    isActive = false,
                    selectedMode = mode,
                    screenWakeMode = wakeMode,
                    endsAtElapsedRealtimeMs = null
                )
                _state.value = updated
                notifySurfaces(updated)
                ToggleOutcome.BackgroundStartBlocked
            }
            ServiceStartResult.Failed -> {
                val updated = _state.value.copy(
                    isActive = false,
                    selectedMode = mode,
                    screenWakeMode = wakeMode,
                    endsAtElapsedRealtimeMs = null
                )
                _state.value = updated
                notifySurfaces(updated)
                ToggleOutcome.StartFailed
            }
        }
    }

    private fun turnOffLocked() {
        serviceLauncher.stop()
        val updated = _state.value.copy(
            isActive = false,
            endsAtElapsedRealtimeMs = null
        )
        _state.value = updated
        notifySurfaces(updated)
    }

    private fun computeEndElapsedRealtime(mode: AwakeMode): Long? =
        mode.durationMs?.let { duration -> elapsedRealtimeClock() + duration }

    private fun notifySurfaces(state: KeepAwakeState) {
        try {
            tileNotifier.requestListeningState()
        } catch (_: Exception) {
            // System UI may be unavailable in unit tests or early process startup.
        }
        try {
            widgetNotifier.updateWidgets(state)
        } catch (_: Exception) {
            // AppWidgetManager may be unavailable in unit tests.
        }
    }

    companion object {
        private const val PREFS_NAME = "read_awake_prefs"

        @Volatile
        private var instance: KeepAwakeController? = null

        fun getInstance(context: Context): KeepAwakeController {
            return instance ?: synchronized(this) {
                instance ?: create(context.applicationContext).also { instance = it }
            }
        }

        private fun create(appContext: Context): KeepAwakeController {
            val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            return KeepAwakeController(
                serviceLauncher = AndroidKeepAwakeServiceLauncher(appContext),
                preferencesStore = SharedPreferencesKeepAwakeStore(prefs),
                tileNotifier = QuickSettingsTileNotifier {
                    TileService.requestListeningState(
                        appContext,
                        ComponentName(appContext, ReadAwakeTileService::class.java)
                    )
                },
                widgetNotifier = HomeWidgetNotifier { state ->
                    ReadAwakeWidgetProvider.updateAllWidgets(appContext, state)
                }
            )
        }
    }
}

private class AndroidKeepAwakeServiceLauncher(
    private val appContext: Context
) : KeepAwakeServiceLauncher {

    override fun start(
        mode: AwakeMode,
        wakeMode: ScreenWakeMode,
        overrideDurationMs: Long?
    ): ServiceStartResult {
        val intent = KeepAwakeService.createStartIntent(
            context = appContext,
            mode = mode,
            wakeMode = wakeMode,
            overrideDurationMs = overrideDurationMs
        )
        return try {
            ContextCompat.startForegroundService(appContext, intent)
            ServiceStartResult.Started
        } catch (e: Exception) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                e is ForegroundServiceStartNotAllowedException
            ) {
                ServiceStartResult.BackgroundStartBlocked
            } else {
                ServiceStartResult.Failed
            }
        }
    }

    override fun stop() {
        appContext.stopService(Intent(appContext, KeepAwakeService::class.java))
    }
}

private class SharedPreferencesKeepAwakeStore(
    private val prefs: SharedPreferences
) : KeepAwakePreferencesStore {

    override fun getSelectedMode(): AwakeMode =
        AwakeMode.fromStorageKey(prefs.getString(KEY_SELECTED_MODE, null))

    override fun setSelectedMode(mode: AwakeMode) {
        prefs.edit { putString(KEY_SELECTED_MODE, mode.name) }
    }

    override fun getThemeMode(): AppThemeMode =
        AppThemeMode.fromStorageKey(prefs.getString(KEY_THEME_MODE, null))

    override fun setThemeMode(themeMode: AppThemeMode) {
        prefs.edit { putString(KEY_THEME_MODE, themeMode.name) }
    }

    override fun getScreenWakeMode(): ScreenWakeMode =
        ScreenWakeMode.fromStorageKey(prefs.getString(KEY_SCREEN_WAKE_MODE, null))

    override fun setScreenWakeMode(wakeMode: ScreenWakeMode) {
        prefs.edit { putString(KEY_SCREEN_WAKE_MODE, wakeMode.name) }
    }

    override fun hasPromptedNotificationPermission(): Boolean =
        prefs.getBoolean(KEY_PROMPTED_NOTIFICATION_PERMISSION, false)

    override fun setPromptedNotificationPermission(prompted: Boolean) {
        prefs.edit { putBoolean(KEY_PROMPTED_NOTIFICATION_PERMISSION, prompted) }
    }

    private companion object {
        const val KEY_SELECTED_MODE = "selected_mode"
        const val KEY_THEME_MODE = "theme_mode"
        const val KEY_SCREEN_WAKE_MODE = "screen_wake_mode"
        const val KEY_PROMPTED_NOTIFICATION_PERMISSION = "prompted_notification_permission"
    }
}
