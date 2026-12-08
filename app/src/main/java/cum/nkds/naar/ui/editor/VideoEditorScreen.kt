package cum.nkds.naar.ui.editor

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.RangeSliderState
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import cum.nkds.naar.R
import cum.nkds.naar.data.editor.EditorVideo
import cum.nkds.naar.data.editor.PhotoFilter
import cum.nkds.naar.data.editor.PhotoCrop
import cum.nkds.naar.data.editor.centeredPhotoCrop
import cum.nkds.naar.data.editor.VideoEdit
import cum.nkds.naar.ui.components.BrowseIconButton
import cum.nkds.naar.ui.components.ViewerSystemBars
import cum.nkds.naar.ui.glass.LocalLiquidBackdrop
import cum.nkds.naar.ui.glass.LiquidGlassBottomBar
import cum.nkds.naar.ui.glass.LiquidAlertDialog as AlertDialog
import cum.nkds.naar.ui.glass.LiquidButton as Button
import cum.nkds.naar.ui.glass.LiquidSwitch as Switch
import cum.nkds.naar.ui.glass.LiquidTextButton as TextButton

private enum class VideoTool(val label: Int, val glyph: EditorGlyph) {
    Trim(R.string.video_editor_trim, EditorGlyph.Trim),
    Crop(R.string.video_editor_crop, EditorGlyph.Crop),
    Playback(R.string.video_editor_playback, EditorGlyph.Adjust),
    Filters(R.string.editor_filters, EditorGlyph.Filters),
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun VideoEditorScreen(state: VideoEditorUiState, model: VideoEditorViewModel, onClose: () -> Unit) {
    var toolName by rememberSaveable { mutableStateOf(VideoTool.Trim.name) }
    val tool = VideoTool.entries.firstOrNull { it.name == toolName } ?: VideoTool.Crop
    var cropAspect by rememberSaveable { mutableStateOf<Float?>(null) }
    var compare by rememberSaveable { mutableStateOf(false) }
    var showExport by rememberSaveable { mutableStateOf(false) }
    var showDiscard by rememberSaveable { mutableStateOf(false) }
    var showReset by rememberSaveable { mutableStateOf(false) }
    val video = state.video
    val enabled = video != null && !state.saving
    // Keep video frames outside the glass backdrop.
    val backdrop = rememberLayerBackdrop { drawRect(Color.Black) }
    val close = {
        if (state.saving) model.cancelSave() else {
            model.commit()
            if (state.edit.hasChanges) showDiscard = true else onClose()
        }
    }
    BackHandler(onBack = close)
    ViewerSystemBars(controlsVisible = true)
    val view = LocalView.current
    DisposableEffect(view, state.saving) {
        val previous = view.keepScreenOn
        if (state.saving) view.keepScreenOn = true
        onDispose { view.keepScreenOn = previous }
    }

    CompositionLocalProvider(LocalLiquidBackdrop provides backdrop) {
        Box(Modifier.fillMaxSize().background(Color.Black).testTag("video_editor")) {
            Box(Modifier.fillMaxSize().layerBackdrop(backdrop))
            Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    BrowseIconButton(stringResource(R.string.back), close, enabled = !state.saving) {
                        Icon(Icons.Rounded.Close, null, tint = it)
                    }
                    Text(stringResource(R.string.video_editor_title), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    BrowseIconButton(stringResource(R.string.editor_save_copy), { model.commit(); showExport = true }, enabled) {
                        EditorGlyph(EditorGlyph.Save, it, Modifier.size(24.dp))
                    }
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    BrowseIconButton(stringResource(R.string.editor_undo), { compare = false; cropAspect = null; model.undo() }, enabled && state.canUndo) {
                        EditorGlyph(EditorGlyph.Undo, it, Modifier.size(24.dp))
                    }
                    BrowseIconButton(stringResource(R.string.editor_redo), { compare = false; cropAspect = null; model.redo() }, enabled && state.canRedo) {
                        EditorGlyph(EditorGlyph.Redo, it, Modifier.size(24.dp))
                    }
                    BrowseIconButton(stringResource(R.string.editor_reset), { showReset = true }, enabled && state.edit.hasChanges) {
                        EditorGlyph(EditorGlyph.Reset, it, Modifier.size(24.dp))
                    }
                    Spacer(Modifier.weight(1f))
                    Button(onClick = { model.commit(); compare = !compare }, enabled = enabled,
                        selected = compare, modifier = Modifier.semantics { selected = compare }) {
                        Text(stringResource(R.string.editor_compare))
                    }
                }
                if (video != null) {
                    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                        val sidePanelWidth = minOf(340.dp, maxWidth * .46f)
                        val preview: @Composable (Modifier) -> Unit = { modifier ->
                            Box(modifier) {
                                VideoEditorPreview(video, if (compare) VideoEdit() else state.edit, enabled && !showExport && !showDiscard && !showReset,
                                    cropMode = tool == VideoTool.Crop && !compare, cropAspect = cropAspect,
                                    onPreview = model::preview, onCommit = model::commit, onCancel = model::cancelGesture,
                                    modifier = Modifier.fillMaxSize())
                                if (compare) Text(stringResource(R.string.editor_original), Modifier.align(Alignment.TopCenter)
                                    .testTag("video_editor_original")
                                    .clip(RoundedCornerShape(20.dp)).background(Color.Black.copy(alpha = .7f)).padding(12.dp),
                                    style = MaterialTheme.typography.labelMedium)
                            }
                        }
                        val controls: @Composable (Modifier) -> Unit = { modifier ->
                            Column(modifier) {
                                VideoToolPanel(video, state.edit, tool, enabled && !compare, model::preview, model::commit,
                                    onFinishGesture = { model.commit() }, cropAspect = cropAspect, onCropAspect = { cropAspect = it },
                                    modifier = Modifier.weight(1f))
                                LiquidGlassBottomBar(
                                    selectedIndex = tool.ordinal,
                                    onSelected = { model.commit(); compare = false; toolName = VideoTool.entries[it].name },
                                    labels = VideoTool.entries.map { stringResource(it.label) },
                                    modifier = Modifier.fillMaxWidth().padding(8.dp),
                                    enabled = enabled,
                                ) { index, tint ->
                                    EditorGlyph(VideoTool.entries[index].glyph, tint, Modifier.size(22.dp))
                                }
                            }
                        }
                        if (maxWidth > maxHeight) Row(Modifier.fillMaxSize()) {
                            preview(Modifier.weight(1f).fillMaxHeight())
                            controls(Modifier.width(sidePanelWidth).fillMaxHeight())
                        } else Column(Modifier.fillMaxSize()) {
                            preview(Modifier.weight(1f).fillMaxWidth())
                            controls(Modifier.fillMaxWidth().height(260.dp))
                        }
                    }
                } else Column(Modifier.weight(1f).fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center) {
                    if (state.loading) LoadingIndicator() else {
                        Text(stringResource(state.error ?: R.string.video_editor_load_error), textAlign = TextAlign.Center)
                        TextButton(onClick = model::load) { Text(stringResource(R.string.retry)) }
                    }
                }
            }
            if (state.saving) Column(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .85f)).clickable {}.padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Text(stringResource(R.string.video_editor_saving))
                Spacer(Modifier.height(24.dp))
                val progress = state.progress
                if (progress == null) LinearProgressIndicator(Modifier.fillMaxWidth())
                else {
                    LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth())
                    Text(stringResource(R.string.video_editor_progress, progress), Modifier.padding(top = 12.dp))
                }
                Spacer(Modifier.height(24.dp))
                TextButton(onClick = model::cancelSave) { Text(stringResource(R.string.video_editor_cancel_export)) }
            }
        }
        if (showExport && video != null) VideoExportDialog(video, state.edit,
            onDismiss = { showExport = false }, onSave = { showExport = false; compare = false; model.save() })
        if (showDiscard) AlertDialog(onDismissRequest = { showDiscard = false },
            title = { Text(stringResource(R.string.editor_discard_title)) },
            text = { Text(stringResource(R.string.video_editor_discard_message)) },
            confirmButton = { TextButton(onClick = { showDiscard = false; onClose() }) { Text(stringResource(R.string.editor_discard)) } },
            dismissButton = { TextButton(onClick = { showDiscard = false }) { Text(stringResource(R.string.cancel)) } })
        if (showReset) AlertDialog(onDismissRequest = { showReset = false },
            title = { Text(stringResource(R.string.editor_reset)) },
            text = { Text(stringResource(R.string.video_editor_reset_message)) },
            confirmButton = { TextButton(onClick = { compare = false; cropAspect = null; model.commit(VideoEdit()); showReset = false }) {
                Text(stringResource(R.string.editor_reset_confirm)) } },
            dismissButton = { TextButton(onClick = { showReset = false }) { Text(stringResource(R.string.cancel)) } })
        if (state.error != null && video != null) AlertDialog(onDismissRequest = model::clearError,
            text = { Text(stringResource(state.error)) },
            confirmButton = { TextButton(onClick = model::clearError) { Text(stringResource(android.R.string.ok)) } })
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun VideoToolPanel(video: EditorVideo, edit: VideoEdit, tool: VideoTool, enabled: Boolean,
    onPreview: (VideoEdit) -> Unit, onCommit: (VideoEdit) -> Unit, onFinishGesture: () -> Unit,
    cropAspect: Float?, onCropAspect: (Float?) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(horizontal = 12.dp).clip(RoundedCornerShape(24.dp))
        .background(Color(0xFF141414)).verticalScroll(rememberScrollState()).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        when (tool) {
            VideoTool.Trim -> {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("${stringResource(R.string.video_editor_start)} ${formatVideoEditTime(edit.startMs)}", style = MaterialTheme.typography.labelSmall)
                    Text("${stringResource(R.string.video_editor_end)} ${formatVideoEditTime(edit.endPosition(video.durationMs))}",
                        style = MaterialTheme.typography.labelSmall)
                }
                val start = edit.startMs.toFloat() / video.durationMs
                val end = edit.endPosition(video.durationMs).toFloat() / video.durationMs
                val rangeState = remember(video.uri) { RangeSliderState(start, end) }
                if (start > rangeState.endValue) rangeState.endValue = end
                rangeState.startValue = start
                rangeState.endValue = end
                val label = stringResource(R.string.video_editor_range)
                RangeSlider(state = rangeState, onValueChange = { range ->
                    onPreview(if (kotlin.math.abs(range.start - start) > kotlin.math.abs(range.endInclusive - end))
                        edit.trimStart((range.start * video.durationMs).toLong(), video.durationMs)
                        else edit.trimEnd((range.endInclusive * video.durationMs).toLong(), video.durationMs))
                }, onValueChangeFinished = onFinishGesture, enabled = enabled,
                    colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Color.White,
                        inactiveTrackColor = Color.DarkGray),
                    modifier = Modifier.fillMaxWidth().testTag("video_editor_trim_range").semantics { contentDescription = label })
                Text(stringResource(R.string.video_editor_trim_hint), style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.video_editor_duration, formatVideoEditTime(edit.outputDuration(video.durationMs))),
                        Modifier.weight(1f), style = MaterialTheme.typography.labelSmall)
                    TextButton(onClick = { onCommit(edit.copy(startMs = 0L, endMs = null)) }, enabled = enabled && (edit.startMs != 0L || edit.endMs != null)) {
                        Text(stringResource(R.string.video_editor_reset_trim))
                    }
                }
            }
            VideoTool.Crop -> {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    BrowseIconButton(stringResource(R.string.editor_rotate), {
                        onCropAspect(cropAspect?.let { 1f / it }); onCommit(edit.rotated())
                    }, enabled) {
                        EditorGlyph(EditorGlyph.Rotate, it, Modifier.size(24.dp))
                    }
                    BrowseIconButton(stringResource(R.string.editor_flip_horizontal), { onCommit(edit.mirrored(true)) }, enabled) {
                        EditorGlyph(EditorGlyph.FlipHorizontal, it, Modifier.size(24.dp))
                    }
                    BrowseIconButton(stringResource(R.string.editor_flip_vertical), { onCommit(edit.mirrored(false)) }, enabled) {
                        EditorGlyph(EditorGlyph.FlipVertical, it, Modifier.size(24.dp))
                    }
                    BrowseIconButton(stringResource(R.string.editor_reset_crop), {
                        onCropAspect(null); onCommit(edit.copy(crop = PhotoCrop()))
                    }, enabled && edit.crop != PhotoCrop()) {
                        EditorGlyph(EditorGlyph.Reset, it, Modifier.size(24.dp))
                    }
                }
                val full = edit.copy(crop = PhotoCrop()).outputSize(video.width, video.height)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val ratios = listOf(stringResource(R.string.editor_free) to null,
                        stringResource(R.string.editor_original) to full.width.toFloat() / full.height,
                        "1:1" to 1f, "4:3" to 4f / 3f, "3:4" to 3f / 4f, "16:9" to 16f / 9f, "9:16" to 9f / 16f)
                    ratios.forEach { (label, ratio) ->
                        Button(onClick = {
                            onFinishGesture(); onCropAspect(ratio)
                            if (ratio != null) onCommit(edit.copy(crop = centeredPhotoCrop(full.width, full.height, ratio)))
                        }, enabled = enabled, selected = cropAspect == ratio,
                            modifier = Modifier.semantics { selected = cropAspect == ratio }) { Text(label) }
                    }
                }
                Text(stringResource(R.string.editor_crop_hint), style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                val output = edit.outputSize(video.width, video.height)
                Text(stringResource(R.string.media_info_pixels, output.width, output.height), Modifier.align(Alignment.CenterHorizontally),
                    style = MaterialTheme.typography.titleMedium)
            }
            VideoTool.Playback -> {
                val numbers = java.text.NumberFormat.getNumberInstance(LocalConfiguration.current.locales[0])
                Text(stringResource(R.string.playback_speed), style = MaterialTheme.typography.labelMedium)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(.5f, .75f, 1f, 1.25f, 1.5f, 2f).forEach { speed ->
                        Button(onClick = { onCommit(edit.copy(speed = speed)) }, enabled = enabled, selected = edit.speed == speed,
                            modifier = Modifier.semantics { selected = edit.speed == speed }) {
                            Text("${numbers.format(speed)}×")
                        }
                    }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.video_editor_remove_audio), Modifier.weight(1f), style = MaterialTheme.typography.labelMedium)
                    val soundLabel = stringResource(R.string.video_editor_remove_audio)
                    Switch(edit.muted, { onCommit(edit.copy(muted = it)) }, enabled = enabled && video.hasAudio,
                        modifier = Modifier.semantics { contentDescription = soundLabel })
                }
                if (!video.hasAudio) Text(stringResource(R.string.video_editor_no_audio), style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            VideoTool.Filters -> {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PhotoFilter.entries.forEach { filter ->
                        Button(onClick = { onCommit(edit.copy(filter = filter)) }, enabled = enabled, selected = edit.filter == filter,
                            modifier = Modifier.semantics { selected = edit.filter == filter }) {
                            Text(stringResource(when (filter) {
                                PhotoFilter.Original -> R.string.editor_original
                                PhotoFilter.Mono -> R.string.editor_filter_mono
                                PhotoFilter.Sepia -> R.string.editor_filter_sepia
                                PhotoFilter.Vivid -> R.string.editor_filter_vivid
                                PhotoFilter.Warm -> R.string.editor_filter_warm
                                PhotoFilter.Cool -> R.string.editor_filter_cool
                                PhotoFilter.Fade -> R.string.editor_filter_fade
                            }))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun VideoExportDialog(video: EditorVideo, edit: VideoEdit, onDismiss: () -> Unit, onSave: () -> Unit) {
    val size = edit.outputSize(video.width, video.height)
    AlertDialog(onDismissRequest = onDismiss, title = { Text(stringResource(R.string.editor_save_copy)) }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(stringResource(R.string.video_editor_export_note))
            Text(stringResource(R.string.media_info_pixels, size.width, size.height), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.video_editor_duration, formatVideoEditTime(edit.outputDuration(video.durationMs))))
        }
    }, confirmButton = { TextButton(onClick = onSave) { Text(stringResource(R.string.editor_save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } })
}
