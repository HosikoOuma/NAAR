package cum.nkds.naar.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material3.ExperimentalMaterial3Api
import cum.nkds.naar.ui.glass.LiquidButton as FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import cum.nkds.naar.ui.glass.LiquidIconButton as IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ListItem
import androidx.compose.material3.Text
import androidx.compose.material3.RadioButton
import cum.nkds.naar.ui.glass.LiquidAlertDialog as AlertDialog
import cum.nkds.naar.ui.glass.LiquidTextButton as TextButton
import cum.nkds.naar.ui.glass.LiquidSwitch as Switch
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import cum.nkds.naar.NaarApplication
import cum.nkds.naar.R
import cum.nkds.naar.localization.AppLanguage
import cum.nkds.naar.data.updates.UpdateCheckResult
import cum.nkds.naar.ui.updates.AppUpdateUiState
import cum.nkds.naar.ui.updates.messageRes
import cum.nkds.naar.ui.glass.LocalBrowseBottomPadding

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onHiddenFolders: () -> Unit = {},
    onTags: () -> Unit = {},
    onBlurFolders: () -> Unit = {},
    updateState: AppUpdateUiState = AppUpdateUiState(),
    onCheckForUpdates: () -> Unit = {},
    onShowUpdate: () -> Unit = {},
    onHistory: () -> Unit = {},
) {
    val preferences = (LocalContext.current.applicationContext as NaarApplication).galleryPreferences
    val showShuffleButton by preferences.showShuffleButton.collectAsStateWithLifecycle()
    val hideContentInRecents by preferences.hideContentInRecents.collectAsStateWithLifecycle()
    val blurPreviews by preferences.blurPreviews.collectAsStateWithLifecycle()
    val blurTrash by preferences.blurTrash.collectAsStateWithLifecycle()
    var language by remember(LocalConfiguration.current) { mutableStateOf(AppLanguage.current()) }
    var showLanguagePicker by rememberSaveable { mutableStateOf(false) }
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(rememberTopAppBarState())
    Column(modifier = Modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection)) {
        LargeTopAppBar(
            title = { Text(stringResource(R.string.settings)) },
            navigationIcon = {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.back))
                }
            },
            windowInsets = WindowInsets(0.dp),
            scrollBehavior = scrollBehavior,
            colors = TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.surface,
                scrolledContainerColor = MaterialTheme.colorScheme.surface,
            ),
        )
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .padding(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 16.dp + LocalBrowseBottomPadding.current),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ListItem(
                onClick = { showLanguagePicker = true },
                supportingContent = { Text(stringResource(language.label)) },
                trailingContent = { Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null) },
            ) { Text(stringResource(R.string.app_language)) }
            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
            SettingsSwitch(
                title = stringResource(R.string.show_shuffle_button),
                description = stringResource(R.string.show_shuffle_button_description),
                checked = showShuffleButton,
                onCheckedChange = preferences::setShowShuffleButton,
            )
            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
            ListItem(
                onClick = onHiddenFolders,
                supportingContent = { Text(stringResource(R.string.settings_hidden_folders_description)) },
                trailingContent = { Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null) },
            ) { Text(stringResource(R.string.hidden_folders)) }
            ListItem(
                onClick = onTags,
                supportingContent = { Text(stringResource(R.string.settings_tags_description)) },
                trailingContent = { Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null) },
            ) { Text(stringResource(R.string.tags)) }
            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))

            Text(stringResource(R.string.privacy), style = MaterialTheme.typography.titleLarge)
            SettingsSwitch(
                title = stringResource(R.string.hide_content_in_recents),
                description = stringResource(R.string.hide_content_in_recents_description),
                checked = hideContentInRecents,
                onCheckedChange = preferences::setHideContentInRecents,
            )
            SettingsSwitch(
                title = stringResource(R.string.blur_media_previews),
                description = stringResource(R.string.blur_media_previews_description),
                checked = blurPreviews,
                onCheckedChange = preferences::setBlurPreviews,
            )
            ListItem(
                onClick = onBlurFolders,
                supportingContent = { Text(stringResource(R.string.blur_folder_settings_description)) },
                trailingContent = { Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null) },
            ) { Text(stringResource(R.string.blur_folder_covers)) }
            SettingsSwitch(
                title = stringResource(R.string.blur_trash_previews),
                description = stringResource(R.string.blur_trash_previews_description),
                checked = blurTrash,
                onCheckedChange = preferences::setBlurTrash,
            )
            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
            ListItem(
                onClick = onHistory,
                supportingContent = { Text(stringResource(R.string.settings_history_description)) },
                trailingContent = { Icon(Icons.AutoMirrored.Rounded.ArrowForward, contentDescription = null) },
            ) { Text(stringResource(R.string.viewing_history)) }
            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
            if (updateState.updatesEnabled) {
                Text(stringResource(R.string.app_updates), style = MaterialTheme.typography.titleLarge)
            }
            Text(stringResource(R.string.installed_version, updateState.currentVersion))
            if (updateState.updatesEnabled) {
                val availableRelease = updateState.release
                val updateDescription = when {
                    updateState.isChecking -> stringResource(R.string.checking_for_updates)
                    updateState.checkFailure != null -> stringResource(updateState.checkFailure.messageRes)
                    availableRelease != null -> stringResource(R.string.update_available, availableRelease.version)
                    updateState.result == UpdateCheckResult.UpToDate -> stringResource(R.string.update_up_to_date)
                    updateState.result == UpdateCheckResult.NoPublicRelease -> stringResource(R.string.update_no_public_release)
                    else -> null
                }
                updateDescription?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilledTonalButton(onClick = onCheckForUpdates, enabled = !updateState.busy) {
                        Text(stringResource(R.string.check_for_updates))
                    }
                    if (availableRelease != null) {
                        TextButton(onClick = onShowUpdate) { Text(stringResource(R.string.view_update)) }
                    }
                }
            }
        }
    }
    if (showLanguagePicker) {
        AlertDialog(
            onDismissRequest = { showLanguagePicker = false },
            title = { Text(stringResource(R.string.app_language)) },
            text = {
                Column(Modifier.selectableGroup()) {
                    AppLanguage.entries.forEach { option ->
                        Row(
                            modifier = Modifier.fillMaxWidth().selectable(
                                selected = option == language,
                                role = Role.RadioButton,
                                onClick = {
                                    showLanguagePicker = false
                                    language = option
                                    option.apply()
                                },
                            ).padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            RadioButton(selected = option == language, onClick = null)
                            Text(stringResource(option.label))
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showLanguagePicker = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}

@Composable
private fun SettingsSwitch(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    ListItem(
        onClick = { onCheckedChange(!checked) },
        supportingContent = { Text(description) },
        trailingContent = { Switch(checked = checked, onCheckedChange = onCheckedChange) },
        modifier = Modifier.fillMaxWidth(),
    ) { Text(title) }
}
