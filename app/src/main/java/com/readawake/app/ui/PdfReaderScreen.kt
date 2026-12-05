package com.readawake.app.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.view.WindowManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.readawake.app.R
import com.readawake.app.pdf.PdfPageUtils
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

private val NightInversionColorFilter = ColorFilter.colorMatrix(
    ColorMatrix(
        floatArrayOf(
            -1f, 0f, 0f, 0f, 255f,
            0f, -1f, 0f, 0f, 255f,
            0f, 0f, -1f, 0f, 255f,
            0f, 0f, 0f, 1f, 0f
        )
    )
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PdfReaderScreen(
    documentState: PdfReaderDocumentState,
    nightModeEnabled: Boolean,
    getCachedBitmap: (Int) -> Bitmap?,
    getCachedAspectRatio: (Int) -> Float?,
    renderPage: suspend (Int, Int) -> Pair<Bitmap, Float>?,
    onPageSettled: (documentUri: String, pageIndex: Int, pageCount: Int, targetWidthPx: Int) -> Unit,
    onToggleNightMode: () -> Unit,
    onOpenAnotherPdf: () -> Unit,
    onBackClicked: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    // Keep the screen awake while actively reading in the built-in PDF viewer
    // without disturbing the background KeepAwakeService state.
    DisposableEffect(context) {
        val window = context.findActivity()?.window
        window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose {
            window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    var controlsVisible by rememberSaveable { mutableStateOf(true) }
    val showChrome = controlsVisible || documentState !is PdfReaderDocumentState.Ready

    val topBarTitle = when (documentState) {
        is PdfReaderDocumentState.Ready -> documentState.title
        else -> stringResource(R.string.app_name)
    }

    val readerContainerColor = if (nightModeEnabled && documentState is PdfReaderDocumentState.Ready) {
        Color(0xFF101010)
    } else {
        MaterialTheme.colorScheme.surfaceContainerLow
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = readerContainerColor,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            AnimatedVisibility(
                visible = showChrome,
                enter = fadeIn(tween(220)) + expandVertically(tween(220)) + slideInVertically(tween(220)) { -it / 2 },
                exit = fadeOut(tween(180)) + shrinkVertically(tween(180)) + slideOutVertically(tween(180)) { -it / 2 }
            ) {
                TopAppBar(
                    title = {
                        Text(
                            text = topBarTitle,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MaterialTheme.typography.titleMedium
                        )
                    },
                    windowInsets = WindowInsets.safeDrawing.only(
                        WindowInsetsSides.Top + WindowInsetsSides.Horizontal
                    ),
                    navigationIcon = {
                        IconButton(onClick = onBackClicked) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = stringResource(R.string.pdf_back_action)
                            )
                        }
                    },
                    actions = {
                        IconButton(onClick = onOpenAnotherPdf) {
                            Icon(
                                imageVector = Icons.Rounded.PictureAsPdf,
                                contentDescription = stringResource(R.string.pdf_open_another_action)
                            )
                        }
                        IconButton(onClick = onToggleNightMode) {
                            Icon(
                                imageVector = if (nightModeEnabled) {
                                    Icons.Rounded.LightMode
                                } else {
                                    Icons.Rounded.DarkMode
                                },
                                contentDescription = stringResource(R.string.pdf_night_mode_toggle)
                            )
                        }
                    },
                    colors = if (nightModeEnabled && documentState is PdfReaderDocumentState.Ready) {
                        TopAppBarDefaults.topAppBarColors(
                            containerColor = Color(0xFF161616),
                            titleContentColor = Color(0xFFF0F0F0),
                            navigationIconContentColor = Color(0xFFF0F0F0),
                            actionIconContentColor = Color(0xFFF0F0F0)
                        )
                    } else {
                        TopAppBarDefaults.topAppBarColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                            titleContentColor = MaterialTheme.colorScheme.onSurface,
                            navigationIconContentColor = MaterialTheme.colorScheme.onSurface,
                            actionIconContentColor = MaterialTheme.colorScheme.onSurface
                        )
                    }
                )
            }
        }
    ) { innerPadding ->
        val safeDrawingPadding = WindowInsets.safeDrawing.asPaddingValues()
        val layoutDirection = LocalLayoutDirection.current

        Box(
            modifier = Modifier
                .fillMaxSize()
                .clipToBounds()
        ) {
            when (documentState) {
                PdfReaderDocumentState.Idle,
                PdfReaderDocumentState.Loading -> {
                    Column(
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(innerPadding),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator()
                        Text(
                            text = stringResource(R.string.pdf_loading),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                is PdfReaderDocumentState.Error -> {
                    PdfErrorState(
                        message = stringResource(documentState.messageRes),
                        onOpenAnotherPdf = onOpenAnotherPdf,
                        onBackClicked = onBackClicked,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .padding(innerPadding)
                            .padding(24.dp)
                    )
                }

                is PdfReaderDocumentState.Ready -> {
                    val contentPadding = PaddingValues(
                        start = maxOf(
                            innerPadding.calculateStartPadding(layoutDirection),
                            safeDrawingPadding.calculateStartPadding(layoutDirection)
                        ) + 12.dp,
                        end = maxOf(
                            innerPadding.calculateEndPadding(layoutDirection),
                            safeDrawingPadding.calculateEndPadding(layoutDirection)
                        ) + 12.dp,
                        top = maxOf(
                            innerPadding.calculateTopPadding(),
                            safeDrawingPadding.calculateTopPadding()
                        ) + 10.dp,
                        bottom = maxOf(
                            innerPadding.calculateBottomPadding(),
                            safeDrawingPadding.calculateBottomPadding()
                        ) + 84.dp
                    )

                    key(documentState.documentUri, documentState.initialPageIndex) {
                        PdfPagesContent(
                            state = documentState,
                            contentPadding = contentPadding,
                            controlsVisible = controlsVisible,
                            nightModeEnabled = nightModeEnabled,
                            getCachedBitmap = getCachedBitmap,
                            getCachedAspectRatio = getCachedAspectRatio,
                            renderPage = renderPage,
                            onPageSettled = onPageSettled,
                            onToggleControls = { controlsVisible = !controlsVisible }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PdfPagesContent(
    state: PdfReaderDocumentState.Ready,
    contentPadding: PaddingValues,
    controlsVisible: Boolean,
    nightModeEnabled: Boolean,
    getCachedBitmap: (Int) -> Bitmap?,
    getCachedAspectRatio: (Int) -> Float?,
    renderPage: suspend (Int, Int) -> Pair<Bitmap, Float>?,
    onPageSettled: (documentUri: String, pageIndex: Int, pageCount: Int, targetWidthPx: Int) -> Unit,
    onToggleControls: () -> Unit
) {
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = state.initialPageIndex
    )
    val coroutineScope = rememberCoroutineScope()
    val touchSlop = LocalViewConfiguration.current.touchSlop

    val scaleAnim = remember { Animatable(1f) }
    val offsetAnim = remember { Animatable(Offset.Zero, Offset.VectorConverter) }
    var viewportSize by remember { mutableStateOf(IntSize.Zero) }

    var showJumpDialog by remember { mutableStateOf(false) }

    val currentPageIndex by remember(listState, state.pageCount) {
        derivedStateOf {
            resolveCenteredPageIndex(listState, state.pageCount)
        }
    }

    if (showJumpDialog) {
        JumpToPageDialog(
            currentPageOneBased = currentPageIndex + 1,
            pageCount = state.pageCount,
            onDismiss = { showJumpDialog = false },
            onJumpToPage = { targetZeroBased ->
                showJumpDialog = false
                coroutineScope.launch {
                    scaleAnim.snapTo(1f)
                    offsetAnim.snapTo(Offset.Zero)
                    listState.scrollToItem(targetZeroBased)
                }
            }
        )
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { viewportSize = it }
    ) {
        val targetRenderWidthPx = remember(constraints.maxWidth) {
            (constraints.maxWidth * 1.25f).roundToInt().coerceIn(720, 1440)
        }

        LaunchedEffect(currentPageIndex, state.documentUri, targetRenderWidthPx) {
            onPageSettled(
                state.documentUri,
                currentPageIndex,
                state.pageCount,
                targetRenderWidthPx
            )
        }

        val gestureModifier = Modifier
            .pointerInput(Unit) {
                detectTapGestures(
                    onTap = { onToggleControls() },
                    onDoubleTap = { tapOffset ->
                        coroutineScope.launch {
                            val currentScale = scaleAnim.value
                            if (currentScale > 1.05f) {
                                // Fit-to-screen reset
                                launch { scaleAnim.animateTo(1f, tween(220)) }
                                launch { offsetAnim.animateTo(Offset.Zero, tween(220)) }
                            } else {
                                val targetScale = 2.5f
                                val center = Offset(
                                    viewportSize.width / 2f,
                                    viewportSize.height / 2f
                                )
                                val desiredOffset = (center - tapOffset) * (targetScale - 1f)
                                val clamped = clampPanOffset(desiredOffset, targetScale, viewportSize)
                                launch { scaleAnim.animateTo(targetScale, tween(220)) }
                                launch { offsetAnim.animateTo(clamped, tween(220)) }
                            }
                        }
                    }
                )
            }
            .pointerInput(listState, touchSlop) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    var singleFingerDragDistance = 0f
                    do {
                        val event = awaitPointerEvent()
                        val pressedCount = event.changes.count { it.pressed }
                        if (pressedCount >= 2) {
                            val zoomChange = event.calculateZoom()
                            val panChange = event.calculatePan()
                            if (zoomChange != 1f || panChange != Offset.Zero) {
                                val newScale = (scaleAnim.value * zoomChange).coerceIn(1f, 4f)
                                val newOffset = clampPanOffset(
                                    offsetAnim.value + panChange,
                                    newScale,
                                    viewportSize
                                )
                                coroutineScope.launch {
                                    scaleAnim.snapTo(newScale)
                                    offsetAnim.snapTo(newOffset)
                                }
                                event.changes.forEach { change ->
                                    if (change.positionChanged()) change.consume()
                                }
                            }
                        } else if (pressedCount == 1 && scaleAnim.value > 1.02f) {
                            val panChange = event.calculatePan()
                            singleFingerDragDistance += panChange.getDistance()
                            if (singleFingerDragDistance > touchSlop && panChange != Offset.Zero) {
                                val currentScale = scaleAnim.value
                                val maxX = maxPanX(currentScale, viewportSize)
                                val maxY = maxPanY(currentScale, viewportSize)
                                val targetX = (offsetAnim.value.x + panChange.x).coerceIn(-maxX, maxX)
                                val rawY = offsetAnim.value.y + panChange.y
                                val clampedY = rawY.coerceIn(-maxY, maxY)
                                val leftoverY = rawY - clampedY

                                coroutineScope.launch {
                                    offsetAnim.snapTo(Offset(targetX, clampedY))
                                }
                                if (leftoverY != 0f) {
                                    listState.dispatchRawDelta(-leftoverY)
                                }
                                event.changes.forEach { change ->
                                    if (change.positionChanged()) change.consume()
                                }
                            }
                        }
                    } while (event.changes.any { it.pressed })
                }
            }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(gestureModifier)
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = scaleAnim.value
                        scaleY = scaleAnim.value
                        translationX = offsetAnim.value.x
                        translationY = offsetAnim.value.y
                    },
                contentPadding = contentPadding,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                items(
                    count = state.pageCount,
                    key = { pageIndex -> "${state.documentUri}_$pageIndex" }
                ) { pageIndex ->
                    PdfPageCard(
                        documentUri = state.documentUri,
                        pageIndex = pageIndex,
                        defaultAspectRatio = state.defaultAspectRatio,
                        targetRenderWidthPx = targetRenderWidthPx,
                        nightModeEnabled = nightModeEnabled,
                        getCachedBitmap = getCachedBitmap,
                        getCachedAspectRatio = getCachedAspectRatio,
                        renderPage = renderPage
                    )
                }
            }

            AnimatedVisibility(
                visible = controlsVisible,
                enter = fadeIn(tween(200)) + slideInVertically(tween(200)) { it / 2 },
                exit = fadeOut(tween(180)) + slideOutVertically(tween(180)) { it / 2 },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 18.dp)
            ) {
                Surface(
                    onClick = { showJumpDialog = true },
                    shape = RoundedCornerShape(50),
                    tonalElevation = 6.dp,
                    shadowElevation = 6.dp,
                    color = if (nightModeEnabled) {
                        Color(0xE6262626)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f)
                    },
                    contentColor = if (nightModeEnabled) {
                        Color(0xFFF2F2F2)
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    }
                ) {
                    Text(
                        text = stringResource(
                            R.string.pdf_page_indicator_format,
                            currentPageIndex + 1,
                            state.pageCount
                        ),
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun PdfPageCard(
    documentUri: String,
    pageIndex: Int,
    defaultAspectRatio: Float,
    targetRenderWidthPx: Int,
    nightModeEnabled: Boolean,
    getCachedBitmap: (Int) -> Bitmap?,
    getCachedAspectRatio: (Int) -> Float?,
    renderPage: suspend (Int, Int) -> Pair<Bitmap, Float>?
) {
    val initialPair = remember(documentUri, pageIndex) {
        val bmp = getCachedBitmap(pageIndex)
        val ratio = getCachedAspectRatio(pageIndex)
        if (bmp != null && ratio != null) bmp to ratio else null
    }

    val rendered by produceState(
        initialValue = initialPair,
        key1 = documentUri,
        key2 = pageIndex,
        key3 = targetRenderWidthPx
    ) {
        if (value == null) {
            value = renderPage(pageIndex, targetRenderWidthPx)
        }
    }

    val aspectRatio = rendered?.second ?: getCachedAspectRatio(pageIndex) ?: defaultAspectRatio
    val bitmap = rendered?.first

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .aspectRatio(aspectRatio),
        shape = RoundedCornerShape(8.dp),
        tonalElevation = 1.dp,
        shadowElevation = if (nightModeEnabled) 0.dp else 3.dp,
        border = if (nightModeEnabled) {
            BorderStroke(0.5.dp, Color(0xFF2B2B2B))
        } else {
            BorderStroke(0.5.dp, Color(0x14000000))
        },
        color = if (nightModeEnabled) Color(0xFF181818) else Color.White
    ) {
        if (bitmap != null) {
            Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = stringResource(R.string.pdf_page_content_desc_format, pageIndex + 1),
                contentScale = ContentScale.Fit,
                colorFilter = if (nightModeEnabled) NightInversionColorFilter else null,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        if (nightModeEnabled) Color(0xFF1B1B1B) else Color(0xFFF6F4F0)
                    ),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(28.dp),
                    strokeWidth = 2.5.dp
                )
            }
        }
    }
}

@Composable
private fun JumpToPageDialog(
    currentPageOneBased: Int,
    pageCount: Int,
    onDismiss: () -> Unit,
    onJumpToPage: (Int) -> Unit
) {
    var inputText by remember { mutableStateOf(currentPageOneBased.toString()) }
    var showInvalidError by remember { mutableStateOf(false) }

    val submit: () -> Unit = {
        val targetIndex = PdfPageUtils.parseJumpToPage(inputText, pageCount)
        if (targetIndex != null) {
            onJumpToPage(targetIndex)
        } else {
            showInvalidError = true
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(text = stringResource(R.string.pdf_go_to_page_title))
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { updated ->
                        inputText = updated.filter { it.isDigit() }
                        showInvalidError = false
                    },
                    singleLine = true,
                    isError = showInvalidError,
                    label = {
                        Text(text = stringResource(R.string.pdf_go_to_page_hint_format, pageCount))
                    },
                    supportingText = if (showInvalidError) {
                        {
                            Text(
                                text = stringResource(
                                    R.string.pdf_go_to_page_invalid_format,
                                    pageCount
                                )
                            )
                        }
                    } else {
                        null
                    },
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Go
                    ),
                    keyboardActions = KeyboardActions(onGo = { submit() }),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(onClick = submit) {
                Text(text = stringResource(R.string.pdf_go_action))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(text = stringResource(R.string.pdf_cancel_action))
            }
        }
    )
}

@Composable
private fun PdfErrorState(
    message: String,
    onOpenAnotherPdf: () -> Unit,
    onBackClicked: () -> Unit,
    modifier: Modifier = Modifier
) {
    ElevatedCard(
        modifier = modifier.widthIn(max = 420.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.ErrorOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(40.dp)
            )
            Text(
                text = stringResource(R.string.pdf_error_title),
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Button(
                onClick = onOpenAnotherPdf,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(text = stringResource(R.string.pdf_open_another_action))
            }
            OutlinedButton(
                onClick = onBackClicked,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(text = stringResource(R.string.pdf_back_action))
            }
        }
    }
}

private fun resolveCenteredPageIndex(listState: LazyListState, pageCount: Int): Int {
    if (pageCount <= 0) return 0
    val layoutInfo = listState.layoutInfo
    val visibleItems = layoutInfo.visibleItemsInfo
    if (visibleItems.isEmpty()) {
        return PdfPageUtils.clampPageIndex(listState.firstVisibleItemIndex, pageCount)
    }
    val viewportCenter = (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2
    val closest = visibleItems.minByOrNull { item ->
        val itemCenter = item.offset + item.size / 2
        abs(itemCenter - viewportCenter)
    }
    return PdfPageUtils.clampPageIndex(closest?.index ?: listState.firstVisibleItemIndex, pageCount)
}

private fun maxPanX(scale: Float, viewportSize: IntSize): Float =
    ((viewportSize.width * (scale - 1f)) / 2f).coerceAtLeast(0f)

private fun maxPanY(scale: Float, viewportSize: IntSize): Float =
    ((viewportSize.height * (scale - 1f)) / 2f).coerceAtLeast(0f)

private fun clampPanOffset(offset: Offset, scale: Float, viewportSize: IntSize): Offset {
    val maxX = maxPanX(scale, viewportSize)
    val maxY = maxPanY(scale, viewportSize)
    return Offset(
        x = offset.x.coerceIn(-maxX, maxX),
        y = offset.y.coerceIn(-maxY, maxY)
    )
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
