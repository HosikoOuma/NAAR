package cum.nkds.naar.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.filled.Delete
import cum.nkds.naar.ui.glass.LiquidAlertDialog as AlertDialog
import cum.nkds.naar.ui.glass.LiquidButton as Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import cum.nkds.naar.ui.glass.LiquidIconButton as IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import cum.nkds.naar.ui.glass.LiquidTextButton as TextButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import cum.nkds.naar.R
import cum.nkds.naar.data.tags.Tag
import cum.nkds.naar.ui.tags.BackupViewModel
import cum.nkds.naar.ui.glass.LocalBrowseBottomPadding
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TagSettingsScreen(
    tags: List<Tag>,
    onCreateTag: (String) -> Unit,
    onDeleteTag: (String) -> Unit,
    onBack: () -> Unit,
    onRenameTag: (String, String) -> Unit = { _, _ -> },
    onMoveTag: (String, Int) -> Unit = { _, _ -> },
) {
    val model: BackupViewModel = viewModel()
    val state by model.state.collectAsStateWithLifecycle()
    var tagName by rememberSaveable { mutableStateOf("") }
    var pendingDeleteId by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingRenameId by rememberSaveable { mutableStateOf<String?>(null) }
    var renameName by rememberSaveable { mutableStateOf("") }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(model::analyze)
    }
    val savePicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri?.let(model::export)
    }
    val moveUpLabel = stringResource(R.string.move_tag_up)
    val moveDownLabel = stringResource(R.string.move_tag_down)
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(rememberTopAppBarState())

    Column(modifier = Modifier.fillMaxSize().nestedScroll(scrollBehavior.nestedScrollConnection)) {
        LargeTopAppBar(
            title = { Text(stringResource(R.string.tags)) },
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
            Text(stringResource(R.string.settings_tags_description))
            if (tags.isEmpty()) {
                Text(stringResource(R.string.no_tags))
            } else {
                tags.forEachIndexed { index, tag ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(tag.name, modifier = Modifier.weight(1f))
                        IconButton(onClick = {
                            pendingRenameId = tag.id
                            renameName = tag.name
                        }) {
                            Icon(Icons.Rounded.Edit, contentDescription = stringResource(R.string.rename_tag))
                        }
                        IconButton(onClick = { onMoveTag(tag.id, -1) }, enabled = index > 0) {
                            Text("↑", color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.semantics { contentDescription = moveUpLabel })
                        }
                        IconButton(onClick = { onMoveTag(tag.id, 1) }, enabled = index < tags.lastIndex) {
                            Text("↓", color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.semantics { contentDescription = moveDownLabel })
                        }
                        IconButton(onClick = { pendingDeleteId = tag.id }) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = stringResource(R.string.delete_named_tag, tag.name),
                                tint = MaterialTheme.colorScheme.error,
                            )
                        }
                    }
                }
            }
            OutlinedTextField(
                value = tagName,
                onValueChange = { tagName = it },
                singleLine = true,
                label = { Text(stringResource(R.string.tag_name)) },
                modifier = Modifier.fillMaxWidth(),
            )
            Button(
                onClick = { onCreateTag(tagName); tagName = "" },
                enabled = tagName.isNotBlank(),
            ) { Text(stringResource(R.string.create_tag)) }

            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
            Text(stringResource(R.string.tag_backups), style = MaterialTheme.typography.titleLarge)
            Text(stringResource(R.string.backup_export_description))
            Button(
                onClick = {
                    val timestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss"))
                    savePicker.launch("naar-database-$timestamp.json")
                },
                enabled = !state.busy,
            ) { Text(stringResource(R.string.backup_create)) }
            Text(stringResource(R.string.backup_import_description))
            Button(onClick = { picker.launch(arrayOf("*/*")) }, enabled = !state.busy) {
                Text(stringResource(R.string.backup_choose))
            }
            if (state.busy) {
                CircularProgressIndicator()
                Text(state.phase)
                TextButton(onClick = model::cancel) { Text(stringResource(R.string.cancel)) }
            }
            state.analysis?.let { analysis ->
                Text(stringResource(R.string.backup_analysis), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.backup_analysis_counts, analysis.tags, analysis.references, analysis.assignments))
                Text(stringResource(R.string.backup_available_media, state.accessibleMedia))
                Text(stringResource(R.string.backup_matched_counts, analysis.matched, analysis.matchedAssignments))
                Text(stringResource(R.string.backup_unmatched_counts, analysis.unmatched, analysis.assignments - analysis.matchedAssignments))
                Text(stringResource(R.string.backup_filename_candidates, analysis.singleNameCandidate, analysis.multipleNameCandidates, analysis.noNameCandidates))
                Text(stringResource(R.string.backup_unmatched_description))
                if (state.limitedAccess) {
                    Text(stringResource(R.string.backup_limited_access))
                }
                Button(onClick = model::importPrepared, enabled = !state.busy) { Text(stringResource(R.string.backup_import)) }
            }
            state.report?.let { report ->
                Text(stringResource(R.string.backup_import_result), style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.backup_result_tags, report.addedTags, report.existingTags))
                Text(stringResource(R.string.backup_result_references, report.addedReferences, report.existingReferences))
                Text(stringResource(R.string.backup_result_assignments, report.addedAssignments, report.existingAssignments))
                Text(stringResource(R.string.backup_result_unmatched, report.unmatchedReferences))
            }
            state.message?.let { Text(it) }
        }
    }

    val pendingTag = tags.firstOrNull { it.id == pendingDeleteId }
    if (pendingTag != null) {
        AlertDialog(
            onDismissRequest = { pendingDeleteId = null },
            title = { Text(stringResource(R.string.delete_tag)) },
            text = { Text(stringResource(R.string.delete_tag_confirmation, pendingTag.name)) },
            confirmButton = {
                TextButton(onClick = { onDeleteTag(pendingTag.id); pendingDeleteId = null }) {
                    Text(stringResource(R.string.delete_tag), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteId = null }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }

    if (pendingRenameId != null) {
        AlertDialog(
            onDismissRequest = { pendingRenameId = null },
            title = { Text(stringResource(R.string.rename_tag)) },
            text = {
                OutlinedTextField(
                    value = renameName,
                    onValueChange = { renameName = it },
                    singleLine = true,
                    label = { Text(stringResource(R.string.tag_name)) },
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingRenameId?.let { onRenameTag(it, renameName) }
                        pendingRenameId = null
                    },
                    enabled = renameName.isNotBlank(),
                ) { Text(stringResource(R.string.rename_tag)) }
            },
            dismissButton = {
                TextButton(onClick = { pendingRenameId = null }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}
