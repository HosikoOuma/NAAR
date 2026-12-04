package cum.nkds.naar.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import cum.nkds.naar.ui.tags.BackupViewModel
import cum.nkds.naar.R
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

@Composable
fun TagBackupsScreen(onBack: () -> Unit) {
    val model: BackupViewModel = viewModel()
    val state by model.state.collectAsStateWithLifecycle()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(model::analyze)
    }
    val savePicker = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri?.let(model::export)
    }
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TextButton(onClick = onBack) { Text("Back") }
        Text(stringResource(R.string.tag_backups), style = MaterialTheme.typography.headlineSmall)
        Text("Save all tags, media references and assignments, including unavailable media and unused tags. Photo and video files are not included.")
        Button(
            onClick = {
                val timestamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss"))
                savePicker.launch("naar-database-$timestamp.json")
            },
            enabled = !state.busy,
        ) { Text("Create database backup") }
        Text("Import a NAAR database backup or an older JSON tag backup. Review the analysis before importing; saved data will be merged.")
        Button(onClick = { picker.launch(arrayOf("*/*")) }, enabled = !state.busy) { Text("Choose backup to import") }
        if (state.busy) {
            CircularProgressIndicator()
            Text(state.phase)
            TextButton(onClick = model::cancel) { Text("Cancel") }
        }
        state.analysis?.let { analysis ->
            Text("Analysis", style = MaterialTheme.typography.titleMedium)
            Text("${analysis.tags} tags · ${analysis.references} media references · ${analysis.assignments} assignments")
            Text("${state.accessibleMedia} available photos and videos")
            Text("${analysis.matched} matched references · ${analysis.matchedAssignments} matched assignments")
            Text("${analysis.unmatched} unmatched references · ${analysis.assignments - analysis.matchedAssignments} unmatched assignments")
            Text("Unmatched filenames: ${analysis.singleNameCandidate} with one candidate, ${analysis.multipleNameCandidates} with several, ${analysis.noNameCandidates} with none.")
            Text("Filename candidates are not linked automatically. All unmatched references and their tags will be saved.")
            if (state.limitedAccess) Text("Media access is limited or unavailable. Counts cover only the media NAAR can currently read.")
            Row { Button(onClick = model::importPrepared, enabled = !state.busy) { Text("Import") } }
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
