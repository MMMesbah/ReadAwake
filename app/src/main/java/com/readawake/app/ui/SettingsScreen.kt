package com.readawake.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BrightnessAuto
import androidx.compose.material.icons.rounded.BrightnessLow
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material.icons.rounded.WbSunny
import androidx.compose.material.icons.rounded.Widgets
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.readawake.app.BuildConfig
import com.readawake.app.R
import com.readawake.app.data.AppThemeMode
import com.readawake.app.data.AwakeMode
import com.readawake.app.data.KeepAwakeState
import com.readawake.app.data.ScreenWakeMode
import com.readawake.app.ui.theme.ReadAwakeTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    state: KeepAwakeState,
    updateState: UpdateDialogUiState,
    snackbarHostState: SnackbarHostState,
    onBackClicked: () -> Unit,
    onThemeModeSelected: (AppThemeMode) -> Unit,
    onDefaultDurationSelected: (AwakeMode) -> Unit,
    onScreenWakeModeSelected: (ScreenWakeMode) -> Unit,
    onAddWidgetClicked: () -> Unit,
    onCheckForUpdatesClicked: () -> Unit,
    onDismissUpdateDialog: () -> Unit,
    onDownloadUpdateClicked: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val availableUpdate = updateState.availableUpdate
    if (availableUpdate != null) {
        AlertDialog(
            onDismissRequest = onDismissUpdateDialog,
            icon = {
                Icon(
                    imageVector = Icons.Rounded.SystemUpdate,
                    contentDescription = null
                )
            },
            title = {
                Text(text = stringResource(R.string.update_dialog_title))
            },
            text = {
                Text(
                    text = stringResource(
                        R.string.update_dialog_message_format,
                        availableUpdate.latestVersion
                    )
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDownloadUpdateClicked(availableUpdate.downloadUrl)
                        onDismissUpdateDialog()
                    }
                ) {
                    Text(text = stringResource(R.string.update_download_action))
                }
            },
            dismissButton = {
                TextButton(onClick = onDismissUpdateDialog) {
                    Text(text = stringResource(R.string.update_later_action))
                }
            }
        )
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.settings_title),
                        style = MaterialTheme.typography.titleLarge
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBackClicked) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.navigate_back)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                    navigationIconContentColor = MaterialTheme.colorScheme.onBackground
                )
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 560.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp)
            ) {
                AppearanceSection(
                    selectedTheme = state.themeMode,
                    onThemeModeSelected = onThemeModeSelected
                )

                AwakeModeSection(
                    selectedDuration = state.selectedMode,
                    selectedScreenMode = state.screenWakeMode,
                    onDefaultDurationSelected = onDefaultDurationSelected,
                    onScreenWakeModeSelected = onScreenWakeModeSelected
                )

                HomeScreenWidgetSection(
                    onAddWidgetClicked = onAddWidgetClicked
                )

                AboutSection(
                    isCheckingForUpdates = updateState.isChecking,
                    onCheckForUpdatesClicked = onCheckForUpdatesClicked
                )

                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }
}

@Composable
private fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier
) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier.padding(start = 4.dp, bottom = 8.dp)
    )
}

@Composable
private fun AppearanceSection(
    selectedTheme: AppThemeMode,
    onThemeModeSelected: (AppThemeMode) -> Unit
) {
    Column {
        SectionHeader(title = stringResource(R.string.settings_section_appearance))
        ElevatedCard(
            colors = CardDefaults.elevatedCardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
            )
        ) {
            Column(modifier = Modifier.selectableGroup()) {
                AppThemeMode.entries.forEachIndexed { index, mode ->
                    val icon = when (mode) {
                        AppThemeMode.SYSTEM -> Icons.Rounded.BrightnessAuto
                        AppThemeMode.LIGHT -> Icons.Rounded.LightMode
                        AppThemeMode.DARK -> Icons.Rounded.DarkMode
                    }
                    SettingsRadioRow(
                        title = stringResource(mode.labelRes),
                        subtitle = null,
                        icon = icon,
                        selected = selectedTheme == mode,
                        onClick = { onThemeModeSelected(mode) }
                    )
                    if (index < AppThemeMode.entries.lastIndex) {
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AwakeModeSection(
    selectedDuration: AwakeMode,
    selectedScreenMode: ScreenWakeMode,
    onDefaultDurationSelected: (AwakeMode) -> Unit,
    onScreenWakeModeSelected: (ScreenWakeMode) -> Unit
) {
    Column {
        SectionHeader(title = stringResource(R.string.settings_section_awake_mode))
        ElevatedCard(
            colors = CardDefaults.elevatedCardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
            )
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = stringResource(R.string.settings_default_duration),
                        style = MaterialTheme.typography.titleMedium
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        AwakeMode.entries.forEach { mode ->
                            val isSelected = selectedDuration == mode
                            FilterChip(
                                selected = isSelected,
                                onClick = { onDefaultDurationSelected(mode) },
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

                HorizontalDivider(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)
                )

                Text(
                    text = stringResource(R.string.settings_screen_mode),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 4.dp)
                )

                Column(modifier = Modifier.selectableGroup()) {
                    ScreenWakeMode.entries.forEachIndexed { index, wakeMode ->
                        val icon = when (wakeMode) {
                            ScreenWakeMode.KEEP_BRIGHT -> Icons.Rounded.WbSunny
                            ScreenWakeMode.ALLOW_DIM -> Icons.Rounded.BrightnessLow
                        }
                        SettingsRadioRow(
                            title = stringResource(wakeMode.labelRes),
                            subtitle = stringResource(wakeMode.descriptionRes),
                            icon = icon,
                            selected = selectedScreenMode == wakeMode,
                            onClick = { onScreenWakeModeSelected(wakeMode) }
                        )
                        if (index < ScreenWakeMode.entries.lastIndex) {
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 16.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HomeScreenWidgetSection(
    onAddWidgetClicked: () -> Unit
) {
    Column {
        SectionHeader(title = stringResource(R.string.settings_section_widget))
        ElevatedCard(
            colors = CardDefaults.elevatedCardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
            )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Widgets,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = stringResource(R.string.widget_section_description),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                FilledTonalButton(
                    onClick = onAddWidgetClicked,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(text = stringResource(R.string.add_widget_button))
                }
            }
        }
    }
}

@Composable
private fun AboutSection(
    isCheckingForUpdates: Boolean,
    onCheckForUpdatesClicked: () -> Unit
) {
    Column {
        SectionHeader(title = stringResource(R.string.settings_section_about))
        ElevatedCard(
            colors = CardDefaults.elevatedCardColors(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
            )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Info,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = stringResource(R.string.app_name),
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            text = stringResource(R.string.version_format, BuildConfig.VERSION_NAME),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = stringResource(R.string.developed_by_credit),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                OutlinedButton(
                    onClick = onCheckForUpdatesClicked,
                    enabled = !isCheckingForUpdates,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    if (isCheckingForUpdates) {
                        CircularProgressIndicator(
                            modifier = Modifier
                                .padding(end = 8.dp)
                                .size(16.dp),
                            strokeWidth = 2.dp
                        )
                        Text(text = stringResource(R.string.checking_for_updates))
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.SystemUpdate,
                            contentDescription = null,
                            modifier = Modifier
                                .padding(end = 8.dp)
                                .size(18.dp)
                        )
                        Text(text = stringResource(R.string.check_for_updates))
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsRadioRow(
    title: String,
    subtitle: String?,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(
                selected = selected,
                onClick = onClick,
                role = Role.RadioButton
            )
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        RadioButton(
            selected = selected,
            onClick = null
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun SettingsScreenPreview() {
    ReadAwakeTheme(darkTheme = false, dynamicColor = false) {
        SettingsScreen(
            state = KeepAwakeState(
                isActive = false,
                selectedMode = AwakeMode.MIN_30,
                themeMode = AppThemeMode.SYSTEM,
                screenWakeMode = ScreenWakeMode.KEEP_BRIGHT
            ),
            updateState = UpdateDialogUiState(),
            snackbarHostState = SnackbarHostState(),
            onBackClicked = {},
            onThemeModeSelected = {},
            onDefaultDurationSelected = {},
            onScreenWakeModeSelected = {},
            onAddWidgetClicked = {},
            onCheckForUpdatesClicked = {},
            onDismissUpdateDialog = {},
            onDownloadUpdateClicked = {}
        )
    }
}
