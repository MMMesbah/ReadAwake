package com.readawake.app.ui

import android.os.Build
import android.os.SystemClock
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lightbulb
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DashboardCustomize
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.PictureAsPdf
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.readawake.app.R
import com.readawake.app.data.AwakeMode
import com.readawake.app.data.KeepAwakeState
import com.readawake.app.ui.theme.LocalReadAwakeAccentColors
import com.readawake.app.ui.theme.ReadAwakeTheme
import com.readawake.app.util.formatRemainingCountdown
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReadAwakeScreen(
    state: KeepAwakeState,
    snackbarHostState: SnackbarHostState,
    onToggleClicked: () -> Unit,
    onModeSelected: (AwakeMode) -> Unit,
    onOpenPdfClicked: () -> Unit,
    onAddQuickSettingsTileClicked: () -> Unit,
    onOpenSettingsClicked: () -> Unit,
    modifier: Modifier = Modifier
) {
    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            CenterAlignedTopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.app_name),
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                actions = {
                    IconButton(onClick = onOpenSettingsClicked) {
                        Icon(
                            imageVector = Icons.Rounded.Settings,
                            contentDescription = stringResource(R.string.settings_open)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                    actionIconContentColor = MaterialTheme.colorScheme.onBackground
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.weight(1f, fill = true))

            PowerLightbulbButton(
                isActive = state.isActive,
                onClick = onToggleClicked
            )

            Spacer(modifier = Modifier.height(28.dp))

            StatusSummary(state = state)

            Spacer(modifier = Modifier.height(28.dp))

            PresetSelectorSection(
                selectedMode = state.selectedMode,
                onModeSelected = onModeSelected
            )

            Spacer(modifier = Modifier.height(22.dp))

            FilledTonalButton(onClick = onOpenPdfClicked) {
                Icon(
                    imageVector = Icons.Rounded.PictureAsPdf,
                    contentDescription = null,
                    modifier = Modifier
                        .padding(end = 8.dp)
                        .size(18.dp)
                )
                Text(text = stringResource(R.string.open_pdf_button))
            }

            Spacer(modifier = Modifier.weight(1f, fill = true))
            Spacer(modifier = Modifier.height(16.dp))

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                OutlinedButton(
                    onClick = onAddQuickSettingsTileClicked
                ) {
                    Icon(
                        imageVector = Icons.Rounded.DashboardCustomize,
                        contentDescription = null,
                        modifier = Modifier
                            .padding(end = 8.dp)
                            .size(18.dp)
                    )
                    Text(text = stringResource(R.string.add_to_quick_settings))
                }
            } else {
                Text(
                    text = stringResource(R.string.qs_legacy_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = stringResource(R.string.developed_by_credit),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(6.dp))
        }
    }
}

@Composable
private fun PowerLightbulbButton(
    isActive: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accentColors = LocalReadAwakeAccentColors.current
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()

    val containerColor by animateColorAsState(
        targetValue = if (isActive) {
            accentColors.activeContainer
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        },
        animationSpec = tween(durationMillis = 360),
        label = "toggleContainerColor"
    )

    val iconTint by animateColorAsState(
        targetValue = if (isActive) {
            accentColors.onActiveContainer
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        animationSpec = tween(durationMillis = 360),
        label = "toggleIconTint"
    )

    val borderColor by animateColorAsState(
        targetValue = if (isActive) {
            accentColors.activeBorder
        } else {
            MaterialTheme.colorScheme.outlineVariant
        },
        animationSpec = tween(durationMillis = 360),
        label = "toggleBorderColor"
    )

    val haloColor by animateColorAsState(
        targetValue = if (isActive) accentColors.activeHalo else Color.Transparent,
        animationSpec = tween(durationMillis = 420),
        label = "toggleHaloColor"
    )

    val haloScale by animateFloatAsState(
        targetValue = if (isActive) 1.04f else 0.90f,
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "toggleHaloScale"
    )

    val pressScale by animateFloatAsState(
        targetValue = if (isPressed) 0.94f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "togglePressScale"
    )

    val elevation by animateDpAsState(
        targetValue = if (isActive) 12.dp else 2.dp,
        animationSpec = tween(durationMillis = 320),
        label = "toggleElevation"
    )

    val actionLabel = stringResource(
        if (isActive) R.string.toggle_turn_off else R.string.toggle_turn_on
    )
    val accessibilityState = stringResource(
        if (isActive) R.string.screen_awake_on else R.string.screen_awake_off
    )

    Box(
        modifier = modifier.size(220.dp),
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(212.dp)
                .scale(haloScale)
                .clip(CircleShape)
                .background(haloColor)
        )

        Surface(
            modifier = Modifier
                .size(176.dp)
                .scale(pressScale)
                .clip(CircleShape)
                .clickable(
                    interactionSource = interactionSource,
                    indication = ripple(bounded = true),
                    onClick = onClick
                )
                .semantics(mergeDescendants = true) {
                    role = Role.Switch
                    contentDescription = actionLabel
                    stateDescription = accessibilityState
                },
            shape = CircleShape,
            color = containerColor,
            shadowElevation = elevation,
            border = BorderStroke(width = 2.dp, color = borderColor)
        ) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Crossfade(
                    targetState = isActive,
                    animationSpec = tween(durationMillis = 260),
                    label = "toggleIconCrossfade"
                ) { active ->
                    Icon(
                        imageVector = if (active) {
                            Icons.Rounded.Lightbulb
                        } else {
                            Icons.Outlined.Lightbulb
                        },
                        contentDescription = null,
                        tint = iconTint,
                        modifier = Modifier.size(72.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun StatusSummary(
    state: KeepAwakeState,
    modifier: Modifier = Modifier
) {
    var remainingMs by remember(state.isActive, state.endsAtElapsedRealtimeMs) {
        mutableLongStateOf(
            state.endsAtElapsedRealtimeMs?.let { end ->
                (end - SystemClock.elapsedRealtime()).coerceAtLeast(0L)
            } ?: 0L
        )
    }

    LaunchedEffect(state.isActive, state.endsAtElapsedRealtimeMs) {
        val endsAt = state.endsAtElapsedRealtimeMs
        if (state.isActive && endsAt != null) {
            while (true) {
                val remaining = (endsAt - SystemClock.elapsedRealtime()).coerceAtLeast(0L)
                remainingMs = remaining
                if (remaining == 0L) break
                delay(1_000L)
            }
        }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        AnimatedContent(
            targetState = state.isActive,
            transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(180)) },
            label = "statusHeadlineTransition"
        ) { active ->
            Text(
                text = stringResource(
                    if (active) R.string.screen_awake_on else R.string.screen_awake_off
                ),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
                textAlign = TextAlign.Center
            )
        }

        val caption = when {
            !state.isActive -> stringResource(R.string.status_caption_off)
            state.endsAtElapsedRealtimeMs == null -> stringResource(R.string.status_caption_indefinite)
            else -> stringResource(
                R.string.status_caption_timed_format,
                stringResource(state.selectedMode.labelRes),
                formatRemainingCountdown(remainingMs)
            )
        }

        Text(
            text = caption,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center
        )

        if (state.isActive) {
            Text(
                text = stringResource(
                    R.string.active_mode_format,
                    stringResource(state.selectedMode.labelRes)
                ),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun PresetSelectorSection(
    selectedMode: AwakeMode,
    onModeSelected: (AwakeMode) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = stringResource(R.string.preset_section_label),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            AwakeMode.entries.forEach { mode ->
                val isSelected = selectedMode == mode
                FilterChip(
                    selected = isSelected,
                    onClick = { onModeSelected(mode) },
                    label = { Text(text = stringResource(mode.labelRes)) },
                    leadingIcon = if (isSelected) {
                        {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = null,
                                modifier = Modifier.size(FilterChipDefaults.IconSize)
                            )
                        }
                    } else {
                        null
                    }
                )
            }
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun ReadAwakeActiveLightPreview() {
    ReadAwakeTheme(darkTheme = false, dynamicColor = false) {
        ReadAwakeScreen(
            state = KeepAwakeState(
                isActive = true,
                selectedMode = AwakeMode.INDEFINITE,
                endsAtElapsedRealtimeMs = null
            ),
            snackbarHostState = SnackbarHostState(),
            onToggleClicked = {},
            onModeSelected = {},
            onOpenPdfClicked = {},
            onAddQuickSettingsTileClicked = {},
            onOpenSettingsClicked = {}
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun ReadAwakeInactiveDarkPreview() {
    ReadAwakeTheme(darkTheme = true, dynamicColor = false) {
        ReadAwakeScreen(
            state = KeepAwakeState(
                isActive = false,
                selectedMode = AwakeMode.MIN_30,
                endsAtElapsedRealtimeMs = null
            ),
            snackbarHostState = SnackbarHostState(),
            onToggleClicked = {},
            onModeSelected = {},
            onOpenPdfClicked = {},
            onAddQuickSettingsTileClicked = {},
            onOpenSettingsClicked = {}
        )
    }
}
