package com.readawake.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class KeepAwakeControllerTest {

    @Test
    fun `turning on indefinitely starts service with null end time and notifies tile and widget`() {
        val launcher = FakeServiceLauncher()
        val store = InMemoryPreferencesStore()
        var tileNotifications = 0
        var widgetUpdates = 0
        val controller = KeepAwakeController(
            serviceLauncher = launcher,
            preferencesStore = store,
            tileNotifier = { tileNotifications++ },
            widgetNotifier = { widgetUpdates++ },
            elapsedRealtimeClock = { 10_000L }
        )

        val outcome = controller.turnOn(AwakeMode.INDEFINITE)

        assertEquals(ToggleOutcome.Success, outcome)
        assertEquals(
            listOf(StartCall(AwakeMode.INDEFINITE, ScreenWakeMode.KEEP_BRIGHT, null)),
            launcher.startCalls
        )
        assertTrue(controller.state.value.isActive)
        assertEquals(AwakeMode.INDEFINITE, controller.state.value.selectedMode)
        assertNull(controller.state.value.endsAtElapsedRealtimeMs)
        assertEquals(1, tileNotifications)
        assertEquals(1, widgetUpdates)
    }

    @Test
    fun `turning on timed mode computes exact expiration and starts service`() {
        val launcher = FakeServiceLauncher()
        val store = InMemoryPreferencesStore()
        val now = 50_000L
        val controller = KeepAwakeController(
            serviceLauncher = launcher,
            preferencesStore = store,
            tileNotifier = {},
            elapsedRealtimeClock = { now }
        )

        val outcome = controller.turnOn(AwakeMode.MIN_15)

        assertEquals(ToggleOutcome.Success, outcome)
        assertEquals(
            listOf(StartCall(AwakeMode.MIN_15, ScreenWakeMode.KEEP_BRIGHT, null)),
            launcher.startCalls
        )
        assertTrue(controller.state.value.isActive)
        assertEquals(now + 900_000L, controller.state.value.endsAtElapsedRealtimeMs)
    }

    @Test
    fun `switching duration while active restarts service and updates timer`() {
        val launcher = FakeServiceLauncher()
        val store = InMemoryPreferencesStore()
        var tileNotifications = 0
        var widgetUpdates = 0
        var now = 1_000L
        val controller = KeepAwakeController(
            serviceLauncher = launcher,
            preferencesStore = store,
            tileNotifier = { tileNotifications++ },
            widgetNotifier = { widgetUpdates++ },
            elapsedRealtimeClock = { now }
        )

        controller.turnOn(AwakeMode.MIN_15)
        assertEquals(1_000L + 900_000L, controller.state.value.endsAtElapsedRealtimeMs)

        now = 5_000L
        val selectOutcome = controller.selectMode(AwakeMode.MIN_60)

        assertEquals(ToggleOutcome.Success, selectOutcome)
        assertEquals(2, launcher.startCalls.size)
        assertEquals(AwakeMode.MIN_60, launcher.startCalls[1].mode)
        assertTrue(controller.state.value.isActive)
        assertEquals(AwakeMode.MIN_60, controller.state.value.selectedMode)
        assertEquals(5_000L + 3_600_000L, controller.state.value.endsAtElapsedRealtimeMs)
        assertEquals(2, tileNotifications)
        assertEquals(2, widgetUpdates)
    }

    @Test
    fun `switching mode while inactive saves preference without starting service`() {
        val launcher = FakeServiceLauncher()
        val store = InMemoryPreferencesStore()
        val controller = KeepAwakeController(
            serviceLauncher = launcher,
            preferencesStore = store,
            tileNotifier = {},
            elapsedRealtimeClock = { 1_000L }
        )

        val outcome = controller.selectMode(AwakeMode.MIN_30)

        assertEquals(ToggleOutcome.Success, outcome)
        assertTrue(launcher.startCalls.isEmpty())
        assertFalse(controller.state.value.isActive)
        assertEquals(AwakeMode.MIN_30, controller.state.value.selectedMode)
        assertEquals(AwakeMode.MIN_30, store.getSelectedMode())
    }

    @Test
    fun `turning off stops service clears timer and notifies tile and widget`() {
        val launcher = FakeServiceLauncher()
        val store = InMemoryPreferencesStore()
        var tileNotifications = 0
        var widgetUpdates = 0
        val controller = KeepAwakeController(
            serviceLauncher = launcher,
            preferencesStore = store,
            tileNotifier = { tileNotifications++ },
            widgetNotifier = { widgetUpdates++ },
            elapsedRealtimeClock = { 10_000L }
        )

        controller.turnOn(AwakeMode.MIN_30)
        val outcome = controller.toggle()

        assertEquals(ToggleOutcome.Success, outcome)
        assertEquals(1, launcher.stopCount)
        assertFalse(controller.state.value.isActive)
        assertNull(controller.state.value.endsAtElapsedRealtimeMs)
        assertEquals(2, tileNotifications)
        assertEquals(2, widgetUpdates)
    }

    @Test
    fun `service auto stop transitions state to inactive and notifies tile and widget`() {
        val launcher = FakeServiceLauncher()
        val store = InMemoryPreferencesStore()
        var tileNotifications = 0
        var widgetUpdates = 0
        val controller = KeepAwakeController(
            serviceLauncher = launcher,
            preferencesStore = store,
            tileNotifier = { tileNotifications++ },
            widgetNotifier = { widgetUpdates++ },
            elapsedRealtimeClock = { 10_000L }
        )

        controller.onServiceStarted(AwakeMode.MIN_15, ScreenWakeMode.KEEP_BRIGHT)
        assertTrue(controller.state.value.isActive)
        assertEquals(10_000L + 900_000L, controller.state.value.endsAtElapsedRealtimeMs)

        controller.onServiceStopped()
        assertFalse(controller.state.value.isActive)
        assertNull(controller.state.value.endsAtElapsedRealtimeMs)
        assertEquals(2, tileNotifications)
        assertEquals(2, widgetUpdates)
    }

    @Test
    fun `background start blocked leaves state inactive`() {
        val launcher = FakeServiceLauncher(startResult = ServiceStartResult.BackgroundStartBlocked)
        val store = InMemoryPreferencesStore()
        val controller = KeepAwakeController(
            serviceLauncher = launcher,
            preferencesStore = store,
            tileNotifier = {},
            elapsedRealtimeClock = { 1_000L }
        )

        val outcome = controller.toggle()

        assertEquals(ToggleOutcome.BackgroundStartBlocked, outcome)
        assertFalse(controller.state.value.isActive)
        assertNull(controller.state.value.endsAtElapsedRealtimeMs)
    }

    @Test
    fun `theme mode updates state immediately and persists across restarts`() {
        val store = InMemoryPreferencesStore()
        val session1 = KeepAwakeController(FakeServiceLauncher(), store, {})
        assertEquals(AppThemeMode.SYSTEM, session1.state.value.themeMode)

        session1.selectThemeMode(AppThemeMode.DARK)
        assertEquals(AppThemeMode.DARK, session1.state.value.themeMode)

        val session2 = KeepAwakeController(FakeServiceLauncher(), store, {})
        assertEquals(AppThemeMode.DARK, session2.state.value.themeMode)

        session2.selectThemeMode(AppThemeMode.LIGHT)
        val session3 = KeepAwakeController(FakeServiceLauncher(), store, {})
        assertEquals(AppThemeMode.LIGHT, session3.state.value.themeMode)
    }

    @Test
    fun `screen wake mode persists and updates running service with remaining time when active`() {
        val launcher = FakeServiceLauncher()
        val store = InMemoryPreferencesStore()
        var now = 10_000L
        val controller = KeepAwakeController(
            serviceLauncher = launcher,
            preferencesStore = store,
            tileNotifier = {},
            elapsedRealtimeClock = { now }
        )

        assertEquals(ScreenWakeMode.KEEP_BRIGHT, controller.state.value.screenWakeMode)

        // Inactive: should persist without starting service
        val inactiveOutcome = controller.selectScreenWakeMode(ScreenWakeMode.ALLOW_DIM)
        assertEquals(ToggleOutcome.Success, inactiveOutcome)
        assertTrue(launcher.startCalls.isEmpty())
        assertEquals(ScreenWakeMode.ALLOW_DIM, controller.state.value.screenWakeMode)

        // Start 15 min timer at t=10_000
        controller.turnOn(AwakeMode.MIN_15)
        assertEquals(
            StartCall(AwakeMode.MIN_15, ScreenWakeMode.ALLOW_DIM, null),
            launcher.startCalls.last()
        )

        // 5 minutes later, switch back to KEEP_BRIGHT while active -> remaining 10 min preserved
        now = 10_000L + 300_000L
        val activeOutcome = controller.selectScreenWakeMode(ScreenWakeMode.KEEP_BRIGHT)
        assertEquals(ToggleOutcome.Success, activeOutcome)
        assertEquals(
            StartCall(AwakeMode.MIN_15, ScreenWakeMode.KEEP_BRIGHT, 600_000L),
            launcher.startCalls.last()
        )
        assertEquals(ScreenWakeMode.KEEP_BRIGHT, controller.state.value.screenWakeMode)

        // Verify persistence on restart
        val nextSession = KeepAwakeController(FakeServiceLauncher(), store, {})
        assertEquals(ScreenWakeMode.KEEP_BRIGHT, nextSession.state.value.screenWakeMode)
    }

    @Test
    fun `preset durations and storage key fallbacks match expected values`() {
        assertEquals(900_000L, AwakeMode.MIN_15.durationMs)
        assertEquals(1_800_000L, AwakeMode.MIN_30.durationMs)
        assertEquals(3_600_000L, AwakeMode.MIN_60.durationMs)
        assertNull(AwakeMode.INDEFINITE.durationMs)

        assertEquals(AppThemeMode.SYSTEM, AppThemeMode.fromStorageKey("UNKNOWN"))
        assertEquals(ScreenWakeMode.KEEP_BRIGHT, ScreenWakeMode.fromStorageKey(null))
        assertEquals(AwakeMode.INDEFINITE, AwakeMode.fromStorageKey(""))

        val store = InMemoryPreferencesStore()
        val session1 = KeepAwakeController(FakeServiceLauncher(), store, {})
        session1.selectMode(AwakeMode.MIN_60)
        session1.markNotificationPermissionPrompted()

        val session2 = KeepAwakeController(FakeServiceLauncher(), store, {})
        assertFalse(session2.state.value.isActive)
        assertEquals(AwakeMode.MIN_60, session2.state.value.selectedMode)
        assertTrue(session2.hasPromptedNotificationPermission())
    }

    private data class StartCall(
        val mode: AwakeMode,
        val wakeMode: ScreenWakeMode,
        val overrideDurationMs: Long?
    )

    private class FakeServiceLauncher(
        var startResult: ServiceStartResult = ServiceStartResult.Started
    ) : KeepAwakeServiceLauncher {
        val startCalls = mutableListOf<StartCall>()
        var stopCount = 0

        override fun start(
            mode: AwakeMode,
            wakeMode: ScreenWakeMode,
            overrideDurationMs: Long?
        ): ServiceStartResult {
            startCalls += StartCall(mode, wakeMode, overrideDurationMs)
            return startResult
        }

        override fun stop() {
            stopCount++
        }
    }

    private class InMemoryPreferencesStore : KeepAwakePreferencesStore {
        private var selectedMode: AwakeMode = AwakeMode.DEFAULT
        private var themeMode: AppThemeMode = AppThemeMode.DEFAULT
        private var screenWakeMode: ScreenWakeMode = ScreenWakeMode.DEFAULT
        private var prompted = false

        override fun getSelectedMode(): AwakeMode = selectedMode
        override fun setSelectedMode(mode: AwakeMode) {
            selectedMode = mode
        }

        override fun getThemeMode(): AppThemeMode = themeMode
        override fun setThemeMode(themeMode: AppThemeMode) {
            this.themeMode = themeMode
        }

        override fun getScreenWakeMode(): ScreenWakeMode = screenWakeMode
        override fun setScreenWakeMode(wakeMode: ScreenWakeMode) {
            screenWakeMode = wakeMode
        }

        override fun hasPromptedNotificationPermission(): Boolean = prompted
        override fun setPromptedNotificationPermission(prompted: Boolean) {
            this.prompted = prompted
        }
    }
}
