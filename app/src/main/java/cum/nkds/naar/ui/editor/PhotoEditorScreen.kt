package cum.nkds.naar.ui.editor

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import cum.nkds.naar.R
import cum.nkds.naar.data.editor.EditorPhoto
import cum.nkds.naar.data.editor.PhotoCrop
import cum.nkds.naar.data.editor.PhotoEdit
import cum.nkds.naar.data.editor.PhotoExportOptions
import cum.nkds.naar.data.editor.PhotoFilter
import cum.nkds.naar.data.editor.PhotoFormat
import cum.nkds.naar.data.editor.centeredPhotoCrop
import cum.nkds.naar.data.editor.photoColorMatrix
import cum.nkds.naar.ui.components.BrowseIconButton
import cum.nkds.naar.ui.components.ViewerSystemBars
import cum.nkds.naar.ui.glass.LocalLiquidBackdrop
import cum.nkds.naar.ui.glass.LiquidAlertDialog as AlertDialog
import cum.nkds.naar.ui.glass.LiquidButton as Button
import cum.nkds.naar.ui.glass.LiquidFilterChip as FilterChip
import cum.nkds.naar.ui.glass.LiquidSlider as Slider
import cum.nkds.naar.ui.glass.LiquidTextButton as TextButton
import kotlin.math.roundToInt

internal enum class EditorTool(val label: Int, val glyph: EditorGlyph) {
    Crop(R.string.editor_crop, EditorGlyph.Crop),
    Adjust(R.string.editor_adjust, EditorGlyph.Adjust),
    Filters(R.string.editor_filters, EditorGlyph.Filters),
    Draw(R.string.editor_draw, EditorGlyph.Draw),
}

private enum class Adjustment(val label: Int) {
    Exposure(R.string.editor_exposure), Brightness(R.string.editor_brightness), Contrast(R.string.editor_contrast),
    Saturation(R.string.editor_saturation), Warmth(R.string.editor_warmth);

    fun value(edit: PhotoEdit): Float = when (this) {
        Exposure -> edit.exposure; Brightness -> edit.brightness; Contrast -> edit.contrast
        Saturation -> edit.saturation; Warmth -> edit.warmth
    }

    fun update(edit: PhotoEdit, value: Float): PhotoEdit = when (this) {
        Exposure -> edit.copy(exposure = value); Brightness -> edit.copy(brightness = value)
        Contrast -> edit.copy(contrast = value); Saturation -> edit.copy(saturation = value)
        Warmth -> edit.copy(warmth = value)
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PhotoEditorScreen(state: PhotoEditorUiState, model: PhotoEditorViewModel, onClose: () -> Unit) {
    var toolName by rememberSaveable { mutableStateOf(EditorTool.Adjust.name) }
    val tool = EditorTool.valueOf(toolName)
    var compare by rememberSaveable { mutableStateOf(false) }
    var cropAspect by rememberSaveable { mutableStateOf<Float?>(null) }
    var brushColor by rememberSaveable { mutableIntStateOf(0xFFFF5252.toInt()) }
    var brushWidth by rememberSaveable { mutableFloatStateOf(.015f) }
    var showExport by rememberSaveable { mutableStateOf(false) }
    var showDiscard by rememberSaveable { mutableStateOf(false) }
    var showReset by rememberSaveable { mutableStateOf(false) }
    val photo = state.photo
    val enabled = photo != null && !state.saving
    val backdrop = rememberLayerBackdrop { drawRect(Color.Black); drawContent() }
    val close = {
        if (!state.saving) {
            model.commit()
            if (state.edit.hasChanges) showDiscard = true else onClose()
        }
    }
    BackHandler(onBack = close)
    ViewerSystemBars(controlsVisible = true)

    CompositionLocalProvider(LocalLiquidBackdrop provides backdrop) {
        Box(Modifier.fillMaxSize().background(Color.Black).testTag("photo_editor")) {
            Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    BrowseIconButton(stringResource(R.string.back), onClick = close, enabled = !state.saving) { tint ->
                        Icon(Icons.Rounded.Close, contentDescription = null, tint = tint)
                    }
                    Text(stringResource(R.string.editor_title), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Button(onClick = { model.commit(); showExport = true }, enabled = enabled) {
                        Text(stringResource(R.string.editor_save_copy))
                    }
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    BrowseIconButton(stringResource(R.string.editor_undo), {
                        compare = false; cropAspect = null; model.undo()
                    }, enabled = enabled && state.canUndo) { EditorGlyph(EditorGlyph.Undo, it, Modifier.size(24.dp)) }
                    BrowseIconButton(stringResource(R.string.editor_redo), {
                        compare = false; cropAspect = null; model.redo()
                    }, enabled = enabled && state.canRedo) { EditorGlyph(EditorGlyph.Redo, it, Modifier.size(24.dp)) }
                    BrowseIconButton(stringResource(R.string.editor_reset), { showReset = true },
                        enabled = enabled && state.edit.hasChanges) { EditorGlyph(EditorGlyph.Reset, it, Modifier.size(24.dp)) }
                    Spacer(Modifier.weight(1f))
                    Button(onClick = { model.commit(); compare = !compare }, enabled = enabled,
                        selected = compare, modifier = Modifier.semantics { selected = compare }) {
                        EditorGlyph(EditorGlyph.Compare, Color.White, Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.editor_compare))
                    }
                }
                if (photo != null) {
                    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
                        val sidePanelWidth = minOf(330.dp, maxWidth * .46f)
                        val preview: @Composable (Modifier) -> Unit = { modifier ->
                            Box(modifier.padding(16.dp), contentAlignment = Alignment.Center) {
                                PhotoEditorCanvas(
                                    bitmap = photo.preview, edit = state.edit, tool = tool, compare = compare,
                                    cropAspect = cropAspect, brushColor = brushColor, brushWidth = brushWidth,
                                    enabled = enabled, onPreview = model::preview, onCommit = model::commit,
                                    onCancel = model::cancelGesture,
                                    modifier = Modifier.fillMaxSize().layerBackdrop(backdrop),
                                )
                                if (compare) Text(stringResource(R.string.editor_original),
                                    Modifier.align(Alignment.TopCenter).clip(RoundedCornerShape(20.dp))
                                        .background(Color.Black.copy(alpha = .7f)).padding(horizontal = 16.dp, vertical = 8.dp),
                                    style = MaterialTheme.typography.labelMedium)
                            }
                        }
                        val controls: @Composable (Modifier) -> Unit = { modifier ->
                            Column(modifier) {
                                EditorToolPanel(photo, state.edit, tool, enabled && !compare, cropAspect,
                                    onCropAspect = { cropAspect = it }, brushColor = brushColor, brushWidth = brushWidth,
                                    onBrushColor = { brushColor = it }, onBrushWidth = { brushWidth = it },
                                    onPreview = model::preview, onCommit = model::commit,
                                    onFinishGesture = { model.commit() },
                                    modifier = Modifier.weight(1f, fill = false))
                                Row(Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    EditorTool.entries.forEach { item ->
                                        Button(onClick = { model.commit(); compare = false; toolName = item.name },
                                            enabled = enabled, selected = item == tool,
                                            contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp),
                                            modifier = Modifier.weight(1f).height(64.dp).semantics { selected = item == tool },
                                        ) {
                                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                                EditorGlyph(item.glyph, Color.White, Modifier.size(22.dp))
                                                Spacer(Modifier.height(4.dp))
                                                Text(stringResource(item.label), style = MaterialTheme.typography.labelSmall,
                                                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        if (maxWidth > maxHeight) {
                            Row(Modifier.fillMaxSize()) {
                                preview(Modifier.weight(1f).fillMaxHeight())
                                controls(Modifier.width(sidePanelWidth).fillMaxHeight())
                            }
                        } else {
                            Column(Modifier.fillMaxSize()) {
                                preview(Modifier.weight(1f).fillMaxWidth())
                                if (photo.animated) Text(stringResource(R.string.editor_animated_note),
                                    Modifier.fillMaxWidth().padding(horizontal = 16.dp), style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                                controls(Modifier.fillMaxWidth().height(280.dp))
                            }
                        }
                    }
                } else {
                    Column(Modifier.weight(1f).fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center) {
                        if (state.loading) LoadingIndicator() else {
                            Text(stringResource(state.error ?: R.string.editor_load_error), textAlign = TextAlign.Center)
                            Spacer(Modifier.height(16.dp))
                            TextButton(onClick = model::load) { Text(stringResource(R.string.retry)) }
                        }
                    }
                }
            }
            if (state.saving) {
                Column(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .8f)).clickable {},
                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    LoadingIndicator()
                    Spacer(Modifier.height(16.dp))
                    Text(stringResource(R.string.editor_saving))
                }
            }
        }
        if (showExport && photo != null) ExportPhotoDialog(photo, state.edit,
            onDismiss = { showExport = false }, onSave = { showExport = false; model.save(it) })
        if (showDiscard) AlertDialog(onDismissRequest = { showDiscard = false },
            title = { Text(stringResource(R.string.editor_discard_title)) },
            text = { Text(stringResource(R.string.editor_discard_message)) },
            confirmButton = { TextButton(onClick = { showDiscard = false; onClose() }) { Text(stringResource(R.string.editor_discard)) } },
            dismissButton = { TextButton(onClick = { showDiscard = false }) { Text(stringResource(R.string.cancel)) } })
        if (showReset) AlertDialog(onDismissRequest = { showReset = false },
            title = { Text(stringResource(R.string.editor_reset)) }, text = { Text(stringResource(R.string.editor_reset_message)) },
            confirmButton = { TextButton(onClick = {
                compare = false; cropAspect = null; model.commit(PhotoEdit()); showReset = false
            }) { Text(stringResource(R.string.editor_reset_confirm)) } },
            dismissButton = { TextButton(onClick = { showReset = false }) { Text(stringResource(R.string.cancel)) } })
        if (state.error != null && photo != null) AlertDialog(onDismissRequest = model::clearError,
            text = { Text(stringResource(state.error)) },
            confirmButton = { TextButton(onClick = model::clearError) { Text(stringResource(android.R.string.ok)) } })
    }
}

@Composable
private fun EditorToolPanel(
    photo: EditorPhoto, edit: PhotoEdit, tool: EditorTool, enabled: Boolean, cropAspect: Float?,
    onCropAspect: (Float?) -> Unit, brushColor: Int, brushWidth: Float, onBrushColor: (Int) -> Unit,
    onBrushWidth: (Float) -> Unit, onPreview: (PhotoEdit) -> Unit, onCommit: (PhotoEdit) -> Unit,
    onFinishGesture: () -> Unit, modifier: Modifier = Modifier,
) {
    Column(modifier.fillMaxWidth().padding(horizontal = 12.dp).clip(RoundedCornerShape(24.dp))
        .background(Color(0xFF141414)).verticalScroll(rememberScrollState()).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        when (tool) {
            EditorTool.Crop -> {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                    BrowseIconButton(stringResource(R.string.editor_rotate), {
                        onCropAspect(cropAspect?.let { 1f / it }); onCommit(edit.rotated())
                    }, enabled) { EditorGlyph(EditorGlyph.Rotate, it, Modifier.size(24.dp)) }
                    BrowseIconButton(stringResource(R.string.editor_flip_horizontal), { onCommit(edit.mirrored(true)) }, enabled) {
                        EditorGlyph(EditorGlyph.FlipHorizontal, it, Modifier.size(24.dp)) }
                    BrowseIconButton(stringResource(R.string.editor_flip_vertical), { onCommit(edit.mirrored(false)) }, enabled) {
                        EditorGlyph(EditorGlyph.FlipVertical, it, Modifier.size(24.dp)) }
                    BrowseIconButton(stringResource(R.string.editor_reset_crop), { onCropAspect(null); onCommit(edit.copy(crop = PhotoCrop())) }, enabled) {
                        EditorGlyph(EditorGlyph.Reset, it, Modifier.size(24.dp)) }
                }
                val full = edit.copy(crop = PhotoCrop()).outputSize(photo.originalSize.width, photo.originalSize.height)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val ratios = listOf(stringResource(R.string.editor_free) to null,
                        stringResource(R.string.editor_original) to full.width.toFloat() / full.height,
                        "1:1" to 1f, "4:3" to 4f / 3f, "3:4" to 3f / 4f, "16:9" to 16f / 9f, "9:16" to 9f / 16f)
                    ratios.forEach { (label, ratio) ->
                        Button(onClick = {
                            onCropAspect(ratio)
                            if (ratio != null) onCommit(edit.copy(crop = centeredPhotoCrop(full.width, full.height, ratio)))
                        }, enabled = enabled, selected = cropAspect == ratio,
                            modifier = Modifier.semantics { selected = cropAspect == ratio }) { Text(label) }
                    }
                }
                Text(stringResource(R.string.editor_crop_hint), style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            EditorTool.Adjust -> {
                var adjustmentName by rememberSaveable { mutableStateOf(Adjustment.Brightness.name) }
                val adjustment = Adjustment.valueOf(adjustmentName)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Adjustment.entries.forEach { item ->
                        Button(onClick = { onFinishGesture(); adjustmentName = item.name }, enabled = enabled,
                            selected = item == adjustment, modifier = Modifier.semantics { selected = item == adjustment }) {
                            Text(stringResource(item.label))
                        }
                    }
                }
                val value = adjustment.value(edit)
                EditorSlider(stringResource(adjustment.label), value, if (adjustment == Adjustment.Exposure) -2f..2f else -1f..1f,
                    enabled, onValueChange = { onPreview(adjustment.update(edit, it)) }, onFinish = onFinishGesture,
                    displayValue = if (adjustment == Adjustment.Exposure) String.format(java.util.Locale.getDefault(), "%+.1f EV", value)
                        else "%+d".format((value * 100).roundToInt()))
                TextButton(onClick = { onCommit(adjustment.update(edit, 0f)) }, enabled = enabled && value != 0f) {
                    Text(stringResource(R.string.editor_reset_adjustment))
                }
            }
            EditorTool.Filters -> {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PhotoFilter.entries.forEach { filter ->
                        val label = filterLabel(filter)
                        Column(Modifier.width(76.dp).clip(RoundedCornerShape(16.dp)).selectable(
                            selected = edit.filter == filter, enabled = enabled, role = Role.RadioButton,
                            onClick = { onCommit(edit.copy(filter = filter)) },
                        ).padding(4.dp), horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Image(photo.preview.asImageBitmap(), contentDescription = null,
                                modifier = Modifier.size(68.dp).clip(RoundedCornerShape(12.dp))
                                    .border(if (edit.filter == filter) 2.dp else 0.dp,
                                        if (edit.filter == filter) Color.White else Color.Transparent, RoundedCornerShape(12.dp)),
                                contentScale = ContentScale.Crop,
                                colorFilter = ColorFilter.colorMatrix(ColorMatrix(photoColorMatrix(edit.copy(filter = filter)))))
                            Text(label, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
            EditorTool.Draw -> {
                val colors = listOf(0xFFFF5252 to R.string.editor_color_red, 0xFFFFD740 to R.string.editor_color_yellow,
                    0xFF69F0AE to R.string.editor_color_green, 0xFF40C4FF to R.string.editor_color_blue,
                    0xFFE040FB to R.string.editor_color_purple, 0xFFFFFFFF to R.string.editor_color_white,
                    0xFF000000 to R.string.editor_color_black)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    colors.forEach { (color, labelRes) ->
                        val label = stringResource(labelRes)
                        Box(Modifier.size(36.dp).clip(CircleShape).background(Color(color))
                            .border(if (brushColor == color.toInt()) 3.dp else 1.dp,
                                if (brushColor == color.toInt()) Color.White else Color.Gray, CircleShape)
                            .selectable(brushColor == color.toInt(), enabled = enabled, role = Role.RadioButton,
                                onClick = { onBrushColor(color.toInt()) }).semantics { contentDescription = label },
                            contentAlignment = Alignment.Center) {
                            if (brushColor == color.toInt()) Icon(Icons.Rounded.Check, contentDescription = null,
                                tint = if (color == 0xFFFFFFFF || color == 0xFFFFD740 || color == 0xFF69F0AE) Color.Black else Color.White,
                                modifier = Modifier.size(20.dp))
                        }
                    }
                }
                EditorSlider(stringResource(R.string.editor_brush_size), brushWidth, .003f.. .05f, enabled,
                    onValueChange = onBrushWidth, onFinish = {}, displayValue = (brushWidth * 1000).roundToInt().toString())
                TextButton(onClick = { onCommit(edit.copy(strokes = emptyList())) }, enabled = enabled && edit.strokes.isNotEmpty()) {
                    Text(stringResource(R.string.editor_clear_drawing))
                }
            }
        }
    }
}

@Composable
private fun EditorSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, enabled: Boolean,
    onValueChange: (Float) -> Unit, onFinish: () -> Unit, displayValue: String) {
    Column {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.labelMedium)
            Text(displayValue, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Slider(value = value, onValueChange = onValueChange, onValueChangeFinished = onFinish, enabled = enabled,
            valueRange = range, modifier = Modifier.fillMaxWidth().semantics { contentDescription = label })
    }
}

@Composable
private fun filterLabel(filter: PhotoFilter): String = stringResource(when (filter) {
    PhotoFilter.Original -> R.string.editor_original; PhotoFilter.Mono -> R.string.editor_filter_mono
    PhotoFilter.Sepia -> R.string.editor_filter_sepia; PhotoFilter.Vivid -> R.string.editor_filter_vivid
    PhotoFilter.Warm -> R.string.editor_filter_warm; PhotoFilter.Cool -> R.string.editor_filter_cool
    PhotoFilter.Fade -> R.string.editor_filter_fade
})

@Composable
private fun ExportPhotoDialog(photo: EditorPhoto, edit: PhotoEdit, onDismiss: () -> Unit, onSave: (PhotoExportOptions) -> Unit) {
    var formatName by rememberSaveable { mutableStateOf(PhotoFormat.Jpeg.name) }
    val format = PhotoFormat.valueOf(formatName)
    var quality by rememberSaveable { mutableFloatStateOf(95f) }
    var scale by rememberSaveable { mutableFloatStateOf(1f) }
    val output = edit.outputSize(photo.exportSourceSize.width, photo.exportSourceSize.height, scale)
    AlertDialog(onDismissRequest = onDismiss, title = { Text(stringResource(R.string.editor_save_copy)) },
        text = {
            Column(Modifier.heightIn(max = 340.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(stringResource(R.string.editor_export_note), style = MaterialTheme.typography.bodyMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PhotoFormat.entries.forEach { item ->
                        FilterChip(selected = format == item, onClick = { formatName = item.name },
                            label = { Text(if (item == PhotoFormat.Jpeg) "JPEG" else "PNG") })
                    }
                }
                if (format == PhotoFormat.Jpeg) EditorSlider(stringResource(R.string.editor_quality), quality, 60f..100f,
                    true, onValueChange = { quality = it }, onFinish = {}, displayValue = "${quality.roundToInt()}%")
                Text(stringResource(R.string.editor_output_size), style = MaterialTheme.typography.labelMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(1f, .75f, .5f).forEach { value ->
                        FilterChip(selected = scale == value, onClick = { scale = value }, label = { Text("${(value * 100).toInt()}%") })
                    }
                }
                Text(stringResource(R.string.media_info_pixels, output.width, output.height), style = MaterialTheme.typography.titleMedium)
            }
        },
        confirmButton = { TextButton(onClick = { onSave(PhotoExportOptions(format, quality.roundToInt(), scale)) }) {
            Text(stringResource(R.string.editor_save)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } })
}
