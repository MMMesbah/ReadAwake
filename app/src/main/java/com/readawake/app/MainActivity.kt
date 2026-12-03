package com.readawake.app

import android.Manifest
import android.app.StatusBarManager
import android.appwidget.AppWidgetManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.annotation.RequiresApi
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.readawake.app.data.AppThemeMode
import com.readawake.app.tile.ReadAwakeTileService
import com.readawake.app.ui.PdfReaderScreen
import com.readawake.app.ui.PdfReaderViewModel
import com.readawake.app.ui.ReadAwakeEvent
import com.readawake.app.ui.ReadAwakeScreen
import com.readawake.app.ui.ReadAwakeViewModel
import com.readawake.app.ui.SettingsScreen
import com.readawake.app.ui.theme.ReadAwakeTheme
import com.readawake.app.widget.ReadAwakeWidgetProvider
import kotlinx.coroutines.flow.MutableStateFlow

private enum class ReadAwakeDestination {
    HOME,
    SETTINGS,
    PDF_READER
}

class MainActivity : ComponentActivity() {

    private val viewModel: ReadAwakeViewModel by viewModels()
    private val pdfViewModel: PdfReaderViewModel by viewModels()

    private val pendingPdfUri = MutableStateFlow<Uri?>(null)

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ ->
        viewModel.onNotificationPermissionResult()
    }

    private val openPdfLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: SecurityException) {
                // Temporary read grants from non-persistable providers still work for this session.
            }
            pendingPdfUri.value = uri
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) {
            handleIncomingIntent(intent)
        }

        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val updateState by viewModel.updateState.collectAsStateWithLifecycle()
            val pdfDocState by pdfViewModel.documentState.collectAsStateWithLifecycle()
            val pdfNightMode by pdfViewModel.nightModeEnabled.collectAsStateWithLifecycle()
            val pendingExternalUri by pendingPdfUri.collectAsStateWithLifecycle()

            var destination by rememberSaveable { mutableStateOf(ReadAwakeDestination.HOME) }
            var activePdfUriString by rememberSaveable { mutableStateOf<String?>(null) }

            val systemDark = isSystemInDarkTheme()
            val darkTheme = when (uiState.themeMode) {
                AppThemeMode.SYSTEM -> systemDark
                AppThemeMode.LIGHT -> false
                AppThemeMode.DARK -> true
            }
            val darkSystemBars = darkTheme || (destination == ReadAwakeDestination.PDF_READER && pdfNightMode)

            DisposableEffect(darkSystemBars) {
                enableEdgeToEdge(
                    statusBarStyle = SystemBarStyle.auto(
                        lightScrim = Color.TRANSPARENT,
                        darkScrim = Color.TRANSPARENT
                    ) { darkSystemBars },
                    navigationBarStyle = SystemBarStyle.auto(
                        lightScrim = Color.argb(0xE6, 0xFF, 0xFF, 0xFF),
                        darkScrim = Color.argb(0x80, 0x1B, 0x1B, 0x1B)
                    ) { darkSystemBars }
                )
                onDispose {}
            }

            LaunchedEffect(pendingExternalUri) {
                val uri = pendingExternalUri ?: return@LaunchedEffect
                pendingPdfUri.value = null
                activePdfUriString = uri.toString()
                destination = ReadAwakeDestination.PDF_READER
                pdfViewModel.openPdf(uri)
            }

            LaunchedEffect(destination, activePdfUriString) {
                if (destination == ReadAwakeDestination.PDF_READER) {
                    val savedUri = activePdfUriString
                    if (savedUri != null) {
                        pdfViewModel.openPdf(savedUri.toUri())
                    }
                }
            }

            ReadAwakeTheme(darkTheme = darkTheme) {
                val snackbarHostState = remember { SnackbarHostState() }

                val closePdfReader: () -> Unit = {
                    pdfViewModel.closePdf()
                    activePdfUriString = null
                    destination = ReadAwakeDestination.HOME
                }

                BackHandler(enabled = destination != ReadAwakeDestination.HOME) {
                    when (destination) {
                        ReadAwakeDestination.SETTINGS -> destination = ReadAwakeDestination.HOME
                        ReadAwakeDestination.PDF_READER -> closePdfReader()
                        ReadAwakeDestination.HOME -> Unit
                    }
                }

                LaunchedEffect(viewModel) {
                    viewModel.events.collect { event ->
                        when (event) {
                            ReadAwakeEvent.RequestNotificationPermissionAndStart -> {
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    notificationPermissionLauncher.launch(
                                        Manifest.permission.POST_NOTIFICATIONS
                                    )
                                } else {
                                    viewModel.onNotificationPermissionResult()
                                }
                            }
                            is ReadAwakeEvent.ShowMessage -> {
                                snackbarHostState.showSnackbar(getString(event.messageRes))
                            }
                        }
                    }
                }

                AnimatedContent(
                    targetState = destination,
                    transitionSpec = {
                        if (targetState != ReadAwakeDestination.HOME) {
                            (slideInHorizontally { width -> width / 4 } + fadeIn())
                                .togetherWith(fadeOut())
                        } else {
                            fadeIn().togetherWith(
                                slideOutHorizontally { width -> width / 4 } + fadeOut()
                            )
                        }
                    },
                    label = "screenNavigationTransition"
                ) { currentScreen ->
                    when (currentScreen) {
                        ReadAwakeDestination.HOME -> {
                            ReadAwakeScreen(
                                state = uiState,
                                snackbarHostState = snackbarHostState,
                                onToggleClicked = {
                                    viewModel.onToggleClicked(hasNotificationPermission())
                                },
                                onModeSelected = viewModel::onModeSelected,
                                onOpenPdfClicked = ::launchPdfPicker,
                                onAddQuickSettingsTileClicked = {
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        requestAddQuickSettingsTile()
                                    }
                                },
                                onOpenSettingsClicked = {
                                    destination = ReadAwakeDestination.SETTINGS
                                }
                            )
                        }
                        ReadAwakeDestination.SETTINGS -> {
                            SettingsScreen(
                                state = uiState,
                                updateState = updateState,
                                snackbarHostState = snackbarHostState,
                                onBackClicked = {
                                    destination = ReadAwakeDestination.HOME
                                },
                                onThemeModeSelected = viewModel::onThemeModeSelected,
                                onDefaultDurationSelected = viewModel::onModeSelected,
                                onScreenWakeModeSelected = viewModel::onScreenWakeModeSelected,
                                onAddWidgetClicked = ::requestPinHomeWidget,
                                onCheckForUpdatesClicked = viewModel::onCheckForUpdatesClicked,
                                onDismissUpdateDialog = viewModel::onDismissUpdateDialog,
                                onDownloadUpdateClicked = ::openUpdateDownloadUrl
                            )
                        }
                        ReadAwakeDestination.PDF_READER -> {
                            PdfReaderScreen(
                                documentState = pdfDocState,
                                nightModeEnabled = pdfNightMode,
                                getCachedBitmap = pdfViewModel::getCachedBitmap,
                                getCachedAspectRatio = pdfViewModel::getCachedAspectRatio,
                                renderPage = pdfViewModel::renderPage,
                                onPageSettled = pdfViewModel::onPageSettled,
                                onToggleNightMode = pdfViewModel::toggleNightMode,
                                onOpenAnotherPdf = ::launchPdfPicker,
                                onBackClicked = closePdfReader
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.action == Intent.ACTION_VIEW) {
            val uri = intent.data
            if (uri != null) {
                pendingPdfUri.value = uri
                return
            }
        }
        if (intent.getBooleanExtra(EXTRA_AUTO_START_FROM_TILE, false)) {
            intent.removeExtra(EXTRA_AUTO_START_FROM_TILE)
            viewModel.onTileAutoStartRequested()
        }
    }

    private fun launchPdfPicker() {
        openPdfLauncher.launch(arrayOf("application/pdf"))
    }

    private fun hasNotificationPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    private fun openUpdateDownloadUrl(url: String) {
        val intent = Intent(Intent.ACTION_VIEW, url.toUri()).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            viewModel.onUpdateDownloadOpenFailed()
        }
    }

    private fun requestPinHomeWidget() {
        val appWidgetManager = AppWidgetManager.getInstance(this)
        val supportedAndDispatched = if (appWidgetManager != null && appWidgetManager.isRequestPinAppWidgetSupported) {
            val provider = ComponentName(this, ReadAwakeWidgetProvider::class.java)
            appWidgetManager.requestPinAppWidget(provider, null, null)
        } else {
            false
        }
        viewModel.onWidgetPinRequested(supportedAndDispatched)
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun requestAddQuickSettingsTile() {
        val statusBarManager = getSystemService(StatusBarManager::class.java)
        if (statusBarManager == null) {
            viewModel.onQuickSettingsResult(StatusBarManager.TILE_ADD_REQUEST_ERROR_NO_STATUS_BAR_SERVICE)
            return
        }

        statusBarManager.requestAddTileService(
            ComponentName(this, ReadAwakeTileService::class.java),
            getString(R.string.tile_label),
            Icon.createWithResource(this, R.drawable.ic_tile_read_awake),
            ContextCompat.getMainExecutor(this)
        ) { resultCode ->
            viewModel.onQuickSettingsResult(resultCode)
        }
    }

    companion object {
        private const val EXTRA_AUTO_START_FROM_TILE = "extra_auto_start_from_tile"

        fun createAutoStartFromTileIntent(context: Context): Intent {
            return Intent(context, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                putExtra(EXTRA_AUTO_START_FROM_TILE, true)
            }
        }
    }
}
