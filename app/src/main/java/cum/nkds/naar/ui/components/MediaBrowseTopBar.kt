package cum.nkds.naar.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DateRange
import androidx.compose.material3.DatePicker
import cum.nkds.naar.ui.glass.LiquidDatePickerDialog as DatePickerDialog
import cum.nkds.naar.ui.glass.LiquidDropdownMenu as DropdownMenu
import cum.nkds.naar.ui.glass.LiquidDropdownMenuItem as DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import cum.nkds.naar.ui.glass.LiquidIconButton as IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Text
import cum.nkds.naar.ui.glass.LiquidTextButton as TextButton
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTopAppBarState
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import cum.nkds.naar.R
import cum.nkds.naar.ui.browse.MediaBrowseState
import cum.nkds.naar.ui.browse.MediaKind
import cum.nkds.naar.ui.browse.MediaSort
import cum.nkds.naar.ui.browse.pickerDay
import cum.nkds.naar.ui.browse.pickerMillis
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MediaBrowseTopBar(
    title: String,
    state: MediaBrowseState,
    enabled: Boolean,
    scrollBehavior: TopAppBarScrollBehavior,
    albums: Boolean = false,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    var sortMenu by remember { mutableStateOf(false) }
    var datePicker by rememberSaveable { mutableStateOf(false) }
    val options = state.options
    val focusManager = LocalFocusManager.current
    val sorts = if (albums) listOf(MediaSort.DateAdded, MediaSort.Date, MediaSort.Name, MediaSort.Count)
    else listOf(MediaSort.DateAdded, MediaSort.Date, MediaSort.Name, MediaSort.Size)
    val locale = LocalConfiguration.current.locales[0]
    val selectedDate = options.date?.let {
        LocalDate.ofEpochDay(it).format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(locale))
    }
    LargeTopAppBar(
        title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        navigationIcon = {
            if (onBack != null) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.back))
                }
            }
        },
        actions = {
            Box {
                BrowseIconButton(
                    description = stringResource(R.string.sort_and_filter),
                    onClick = { focusManager.clearFocus(); sortMenu = true },
                    enabled = enabled,
                    active = options.sort != MediaSort.DateAdded || options.reversed ||
                        options.kind != MediaKind.All || options.hasDateFilter,
                ) { color -> SortGlyph(color, Modifier.size(24.dp)) }
                DropdownMenu(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                    Text(
                        text = stringResource(R.string.sort_by),
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    sorts.forEach { sort ->
                        DropdownMenuItem(
                            text = { Text(sortLabel(sort)) },
                            onClick = { state.options = options.copy(sort = sort); sortMenu = false },
                            selected = sort == options.sort,
                            trailingIcon = { if (sort == options.sort) Icon(Icons.Rounded.Check, null) },
                        )
                    }
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.reverse_order)) },
                        onClick = { state.options = options.copy(reversed = !options.reversed); sortMenu = false },
                        selected = options.reversed,
                        trailingIcon = { if (options.reversed) Icon(Icons.Rounded.Check, null) },
                    )
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f),
                    )
                    Text(
                        text = stringResource(R.string.filter_media_type),
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    MediaKind.entries.forEach { kind ->
                        DropdownMenuItem(
                            text = { Text(kindLabel(kind)) },
                            onClick = { state.options = options.copy(kind = kind); sortMenu = false },
                            selected = kind == options.kind,
                            trailingIcon = { if (kind == options.kind) Icon(Icons.Rounded.Check, null) },
                        )
                    }
                    HorizontalDivider(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f),
                    )
                    DropdownMenuItem(
                        text = {
                            Text(
                                selectedDate?.let { stringResource(R.string.date_filter_selected, it) }
                                    ?: stringResource(R.string.filter_by_date),
                            )
                        },
                        onClick = {
                            focusManager.clearFocus()
                            sortMenu = false
                            datePicker = true
                        },
                        leadingIcon = { Icon(Icons.Rounded.DateRange, contentDescription = null) },
                    )
                    if (selectedDate != null) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.clear_dates)) },
                            onClick = { state.options = options.copy(date = null); sortMenu = false },
                            trailingIcon = { Icon(Icons.Rounded.Close, contentDescription = null) },
                        )
                    }
                }
            }
            actions()
        },
        windowInsets = WindowInsets(0.dp),
        scrollBehavior = scrollBehavior,
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surface,
            scrolledContainerColor = MaterialTheme.colorScheme.surface,
        ),
    )
    if (datePicker) {
        val dates = rememberDatePickerState(initialSelectedDateMillis = options.date?.let(::pickerMillis))
        DatePickerDialog(
            onDismissRequest = { datePicker = false },
            confirmButton = {
                TextButton(
                    enabled = dates.selectedDateMillis != null,
                    onClick = {
                        state.options = options.copy(date = dates.selectedDateMillis?.let(::pickerDay))
                        datePicker = false
                    },
                ) { Text(stringResource(R.string.apply_filters)) }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(onClick = {
                        state.options = options.copy(date = null)
                        datePicker = false
                    }) { Text(stringResource(R.string.clear_dates)) }
                    TextButton(onClick = { datePicker = false }) { Text(stringResource(R.string.cancel)) }
                }
            },
        ) {
            DatePicker(state = dates, modifier = Modifier.heightIn(max = 500.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun rememberBrowseScrollBehavior(): TopAppBarScrollBehavior =
    TopAppBarDefaults.exitUntilCollapsedScrollBehavior(rememberTopAppBarState())

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BrowseIconButton(
    description: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
    active: Boolean = false,
    icon: @Composable (Color) -> Unit,
) {
    TooltipBox(
        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
        tooltip = { PlainTooltip { Text(description) } },
        state = rememberTooltipState(),
    ) {
        IconButton(
            onClick = onClick,
            enabled = enabled,
            modifier = Modifier.semantics { contentDescription = description },
            colors = IconButtonDefaults.iconButtonColors(
                containerColor = if (active) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
                contentColor = if (active) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
            ),
            surfaceColor = if (active) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
        ) { icon(androidx.compose.material3.LocalContentColor.current) }
    }
}

@Composable
private fun sortLabel(sort: MediaSort): String = stringResource(when (sort) {
    MediaSort.DateAdded -> R.string.sort_date_added
    MediaSort.Date -> R.string.sort_date
    MediaSort.Name -> R.string.sort_name
    MediaSort.Size -> R.string.sort_size
    MediaSort.Count -> R.string.sort_count
})

@Composable
private fun kindLabel(kind: MediaKind): String = stringResource(when (kind) {
    MediaKind.All -> R.string.all_media
    MediaKind.Photos -> R.string.photos_only
    MediaKind.Videos -> R.string.videos_only
})
