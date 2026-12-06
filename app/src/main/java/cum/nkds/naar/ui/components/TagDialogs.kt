package cum.nkds.naar.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import cum.nkds.naar.ui.glass.LiquidAlertDialog as AlertDialog
import cum.nkds.naar.ui.glass.LiquidTriStateCheckbox as TriStateCheckbox
import androidx.compose.material3.Icon
import cum.nkds.naar.ui.glass.LiquidIconButton as IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import cum.nkds.naar.ui.glass.LiquidTextButton as TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.state.ToggleableState
import cum.nkds.naar.R
import cum.nkds.naar.data.tags.Tag

@Composable
fun TagDialog(
    tags: List<Tag>,
    onCreate: (String) -> Unit,
    onDismiss: () -> Unit,
    assigned: Set<String>? = null,
    onSetTag: (String, Boolean) -> Unit = { _, _ -> },
    onDelete: ((String) -> Unit)? = null,
    partiallyAssigned: Set<String> = emptySet(),
) {
    var name by remember { mutableStateOf("") }
    var pendingDeleteId by rememberSaveable { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.tags)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                LazyColumn(modifier = Modifier.heightIn(max = 300.dp)) {
                    items(tags, key = { it.id }) { tag ->
                        Row(
                            modifier = Modifier.fillMaxWidth().then(
                                if (assigned != null) Modifier.clickable { onSetTag(tag.id, tag.id !in assigned) } else Modifier,
                            ),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (assigned != null) TriStateCheckbox(
                                state = when (tag.id) {
                                    in assigned -> ToggleableState.On
                                    in partiallyAssigned -> ToggleableState.Indeterminate
                                    else -> ToggleableState.Off
                                },
                                onClick = { onSetTag(tag.id, tag.id !in assigned) },
                            )
                            Text(tag.name, modifier = Modifier.weight(1f))
                            if (onDelete != null) {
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
                }
                OutlinedTextField(
                    value = name, onValueChange = { name = it }, singleLine = true,
                    label = { Text(stringResource(R.string.tag_name)) },
                )
                TextButton(onClick = { onCreate(name); name = "" }, enabled = name.isNotBlank()) {
                    Text(stringResource(R.string.create_tag))
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.done)) } },
    )
    val pendingTag = tags.firstOrNull { it.id == pendingDeleteId }
    if (pendingTag != null && onDelete != null) {
        AlertDialog(
            onDismissRequest = { pendingDeleteId = null },
            title = { Text(stringResource(R.string.delete_tag)) },
            text = { Text(stringResource(R.string.delete_tag_confirmation, pendingTag.name)) },
            confirmButton = {
                TextButton(onClick = { onDelete(pendingTag.id); pendingDeleteId = null }) {
                    Text(stringResource(R.string.delete_tag), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteId = null }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}
