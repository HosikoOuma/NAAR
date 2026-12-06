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
) {
    val model: BackupViewModel = viewModel()
    val state by model.state.collectAsStateWithLifecycle()
    var tagName by rememberSaveable { mutableStateOf("") }
    var pendingDeleteId by rememberSaveable { mutableStateOf<String?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(model::analyze)
    }
    val savePicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri?.let(model::export)
    }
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
                tags.forEach { tag ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(tag.name, modifier = Modifier.weight(1f))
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
            Text("Save all tags, media references and assignments, including unavailable media and unused tags. Photo and video files are not included.")
            Button(
                onClick = {
                    val timestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss"))
                    savePicker.launch("naar-database-$timestamp.json")
                },
                enabled = !state.busy,
            ) { Text("Create database backup") }
            Text("Import a NAAR database backup or an older JSON tag backup. Review the analysis before importing; saved data will be merged.")
            Button(onClick = { picker.launch(arrayOf("*/*")) }, enabled = !state.busy) {
                Text("Choose backup to import")
            }
            if (state.busy) {
                CircularProgressIndicator()
                Text(state.phase)
                TextButton(onClick = model::cancel) { Text(stringResource(R.string.cancel)) }
            }
            state.analysis?.let { analysis ->
                Text("Analysis", style = MaterialTheme.typography.titleMedium)
                Text("${analysis.tags} tags · ${analysis.references} media references · ${analysis.assignments} assignments")
                Text("${state.accessibleMedia} available photos and videos")
                Text("${analysis.matched} matched references · ${analysis.matchedAssignments} matched assignments")
                Text("${analysis.unmatched} unmatched references · ${analysis.assignments - analysis.matchedAssignments} unmatched assignments")
                Text("Unmatched filenames: ${analysis.singleNameCandidate} with one candidate, ${analysis.multipleNameCandidates} with several, ${analysis.noNameCandidates} with none.")
                Text("Filename candidates are not linked automatically. All unmatched references and their tags will be saved.")
                if (state.limitedAccess) {
                    Text("Media access is limited or unavailable. Counts cover only the media NAAR can currently read.")
                }
                Button(onClick = model::importPrepared, enabled = !state.busy) { Text("Import") }
            }
            state.report?.let { report ->
                Text("Import result", style = MaterialTheme.typography.titleMedium)
                Text("Tags: ${report.addedTags} added, ${report.existingTags} already saved")
                Text("References: ${report.addedReferences} added, ${report.existingReferences} already saved")
                Text("Assignments: ${report.addedAssignments} added, ${report.existingAssignments} already saved")
                Text("${report.unmatchedReferences} references remain unmatched and retained.")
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
}
