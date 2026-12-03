package com.readawake.app.ui

import android.app.Application
import android.app.StatusBarManager
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.annotation.StringRes
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.readawake.app.R
import com.readawake.app.data.AppThemeMode
import com.readawake.app.data.AwakeMode
import com.readawake.app.data.KeepAwakeController
import com.readawake.app.data.KeepAwakeState
import com.readawake.app.data.ScreenWakeMode
import com.readawake.app.data.ToggleOutcome
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch

sealed interface ReadAwakeEvent {
    data object RequestNotificationPermissionAndStart : ReadAwakeEvent
    data class ShowMessage(@param:StringRes val messageRes: Int) : ReadAwakeEvent
}

class ReadAwakeViewModel(application: Application) : AndroidViewModel(application) {

    private val controller = KeepAwakeController.getInstance(application)

    val uiState: StateFlow<KeepAwakeState> = controller.state

    private val _events = MutableSharedFlow<ReadAwakeEvent>(extraBufferCapacity = 4)
    val events: SharedFlow<ReadAwakeEvent> = _events.asSharedFlow()

    fun onToggleClicked(hasNotificationPermission: Boolean) {
        if (uiState.value.isActive) {
            controller.turnOff()
            return
        }

        val shouldRequestNotification = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !hasNotificationPermission &&
            !controller.hasPromptedNotificationPermission()

        if (shouldRequestNotification) {
            controller.markNotificationPermissionPrompted()
            emitEvent(ReadAwakeEvent.RequestNotificationPermissionAndStart)
        } else {
            startKeepAwake()
        }
    }

    fun onNotificationPermissionResult() {
        startKeepAwake()
    }

    fun onTileAutoStartRequested() {
        if (!uiState.value.isActive) {
            startKeepAwake()
        }
    }

    fun onModeSelected(mode: AwakeMode) {
        when (controller.selectMode(mode)) {
            ToggleOutcome.Success -> Unit
            ToggleOutcome.BackgroundStartBlocked,
            ToggleOutcome.StartFailed -> emitEvent(ReadAwakeEvent.ShowMessage(R.string.service_start_error))
        }
    }

    fun onThemeModeSelected(themeMode: AppThemeMode) {
        controller.selectThemeMode(themeMode)
    }

    fun onScreenWakeModeSelected(wakeMode: ScreenWakeMode) {
        when (controller.selectScreenWakeMode(wakeMode)) {
            ToggleOutcome.Success -> Unit
            ToggleOutcome.BackgroundStartBlocked,
            ToggleOutcome.StartFailed -> emitEvent(ReadAwakeEvent.ShowMessage(R.string.service_start_error))
        }
    }

    fun onWidgetPinRequested(supportedAndDispatched: Boolean) {
        val messageRes = if (supportedAndDispatched) {
            R.string.widget_pin_requested
        } else {
            R.string.widget_pin_unsupported
        }
        emitEvent(ReadAwakeEvent.ShowMessage(messageRes))
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    fun onQuickSettingsResult(resultCode: Int) {
        val messageRes = when (resultCode) {
            StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED -> R.string.qs_tile_added
            StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED -> R.string.qs_tile_already_added
            StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_NOT_ADDED -> R.string.qs_tile_not_added
            else -> R.string.qs_tile_error
        }
        emitEvent(ReadAwakeEvent.ShowMessage(messageRes))
    }

    private fun startKeepAwake() {
        when (controller.turnOn()) {
            ToggleOutcome.Success -> Unit
            ToggleOutcome.BackgroundStartBlocked,
            ToggleOutcome.StartFailed -> emitEvent(ReadAwakeEvent.ShowMessage(R.string.service_start_error))
        }
    }

    private fun emitEvent(event: ReadAwakeEvent) {
        viewModelScope.launch {
            _events.emit(event)
        }
    }
}
