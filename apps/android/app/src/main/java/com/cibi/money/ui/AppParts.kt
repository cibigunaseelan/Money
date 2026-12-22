@file:Suppress("ktlint:standard:function-naming")
@file:OptIn(ExperimentalMaterial3Api::class)

package com.cibi.money.ui

import android.app.DatePickerDialog
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter

/** Space the floating tab bar covers at the bottom of every page. */
val LocalBottomBarInset = compositionLocalOf { 0.dp }

/** The latest sync or save message, shown under each page title. */
val LocalPageMessage = compositionLocalOf<String?> { null }

/** Each account's balance, by id. A choice between accounts is shown with these. */
val LocalAccountBalances = compositionLocalOf<Map<String, String>> { emptyMap() }

/**
 * Every screen: gutter, large title, optional subtitle, back and add buttons, then
 * inset grouped content. The list ends clear of the floating tab bar.
 */
@Composable
fun Page(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    onAdd: (() -> Unit)? = null,
    addEnabled: Boolean = true,
    addDescription: String = "Add",
    content: LazyListScope.() -> Unit,
) {
    val message = LocalPageMessage.current
    val bottom = 32.dp + LocalBottomBarInset.current
    val list = rememberLazyListState()
    val titleHeight = with(LocalDensity.current) { 44.dp.toPx() }
    val scrolled by remember { derivedStateOf { list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset > titleHeight } }
    Column(Modifier.fillMaxSize()) {
        NavBar(
            title,
            scrolled,
            leading = {
                if (onBack != null) {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                            contentDescription = "Back",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(32.dp),
                        )
                    }
                }
            },
            actions = {
                if (onAdd != null) {
                    IconButton(onClick = onAdd, enabled = addEnabled) {
                        Icon(
                            Icons.Rounded.Add,
                            contentDescription = addDescription,
                            tint = if (addEnabled) MaterialTheme.colorScheme.primary else Apple.colors.tertiaryLabel,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                }
            },
        )
        Arriving {
            LazyColumn(
                state = list,
                modifier = Modifier.fillMaxWidth().weight(1f),
                contentPadding = PaddingValues(start = Apple.gutter, end = Apple.gutter, bottom = bottom),
            ) {
                item(key = "page-header") {
                    Column(Modifier.padding(bottom = 12.dp)) {
                        LargeTitle(title, subtitle)
                        if (message != null) {
                            Text(
                                message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = Apple.colors.secondaryLabel,
                                modifier = Modifier.padding(top = 8.dp),
                            )
                        }
                    }
                }
                content()
            }
        }
    }
}

/** A title over an optional detail line, with an optional value on the right. */
@Composable
fun ValueRow(
    title: String,
    value: String? = null,
    detail: String? = null,
    detailColor: Color = Apple.colors.secondaryLabel,
    chevron: Boolean = false,
    icon: ImageVector? = null,
    onClick: (() -> Unit)? = null,
) {
    CellRow(onClick = onClick) {
        if (icon != null) {
            IconTile(icon, MaterialTheme.colorScheme.primary, 34.dp)
            Spacer(Modifier.width(14.dp))
        }
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (!detail.isNullOrBlank()) {
                Text(detail, style = MaterialTheme.typography.bodySmall, color = detailColor)
            }
        }
        if (value != null) {
            Text(
                value,
                style = MaterialTheme.typography.bodyLarge,
                color = Apple.colors.secondaryLabel,
                textAlign = TextAlign.End,
            )
        }
        if (chevron) {
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, contentDescription = null, tint = Apple.colors.tertiaryLabel)
        }
    }
}

/** A line of explanation inside a group, such as an empty state. */
@Composable
fun NoteRow(
    text: String,
    color: Color = Apple.colors.secondaryLabel,
) {
    CellRow { Text(text, style = MaterialTheme.typography.bodyMedium, color = color) }
}

@Composable
fun ToggleRow(
    title: String,
    checked: Boolean,
    enabled: Boolean = true,
    onChange: (Boolean) -> Unit,
) {
    CellRow(onClick = { onChange(!checked) }, enabled = enabled) {
        Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Switch(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled,
            colors =
                SwitchDefaults.colors(
                    checkedTrackColor = Apple.colors.green,
                    checkedThumbColor = Color.White,
                    checkedBorderColor = Color.Transparent,
                    uncheckedTrackColor = Apple.colors.fill,
                    uncheckedBorderColor = Color.Transparent,
                    uncheckedThumbColor = Color.White,
                ),
        )
    }
}

/** Pending or conflicting state of a record, with the choices that resolve a conflict. */
@Composable
fun SyncRows(
    pending: Boolean,
    conflict: Boolean,
    onKeepMine: (() -> Unit)?,
    onUseCloud: () -> Unit,
    useCloudLabel: String = "Use cloud",
) {
    if (conflict) {
        CellDivider()
        NoteRow("Sync conflict. Choose which version to keep.", Apple.colors.red)
        if (onKeepMine != null) {
            CellDivider()
            ActionCell("Keep mine", onKeepMine)
        }
        CellDivider()
        ActionCell(useCloudLabel, onUseCloud)
    } else if (pending) {
        CellDivider()
        NoteRow("Waiting to sync")
    }
}

/** One choice: two or three short words as a switch, anything else as a dropdown row. */
@Composable
fun ChoiceField(
    label: String,
    selected: String?,
    options: List<Pair<String, String>>,
    onChoose: (String) -> Unit,
) {
    val balances = LocalAccountBalances.current
    val accounts = options.any { it.first in balances }
    if (accounts || options.size !in 2..3 || options.any { it.second.length > 14 }) {
        PickRow(label, options.map { Pick(it.first, it.second, balances[it.first]) }, selected, onChoose)
        return
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = Apple.colors.secondaryLabel,
            modifier = Modifier.padding(bottom = 8.dp),
        )
        SegmentedControl(
            options.map { it.second },
            options.indexOfFirst { it.first == selected }.takeIf { it >= 0 },
            { onChoose(options[it].first) },
        )
    }
}

private val dayFormat = DateTimeFormatter.ofPattern("d MMM yyyy")

/** "2026-03-04" as "4 Mar 2026"; anything unreadable is shown as it is. */
fun readableDate(value: String): String = runCatching { LocalDate.parse(value).format(dayFormat) }.getOrDefault(value)

/** [readableDate], with the last two days by name. */
fun dayTitle(date: String): String {
    val today = LocalDate.now()
    return when (date) {
        today.toString() -> "Today"
        today.minusDays(1).toString() -> "Yesterday"
        else -> readableDate(date)
    }
}

/** A row that opens the system date picker. A blank [value] means no date. */
@Composable
fun DateField(
    label: String,
    value: String,
    onChange: (String) -> Unit,
    clearable: Boolean = false,
    upToToday: Boolean = false,
) {
    val context = LocalContext.current
    CellRow(onClick = {
        val date = runCatching { LocalDate.parse(value) }.getOrDefault(LocalDate.now())
        DatePickerDialog(
            context,
            android.R.style.Theme_DeviceDefault_Dialog_Alert,
            { _, year, month, day -> onChange(LocalDate.of(year, month + 1, day).toString()) },
            date.year,
            date.monthValue - 1,
            date.dayOfMonth,
        ).apply { if (upToToday) datePicker.maxDate = System.currentTimeMillis() }.show()
    }) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Text(
            if (value.isBlank()) "None" else dayTitle(value),
            style = MaterialTheme.typography.bodyLarge,
            color = Apple.colors.secondaryLabel,
        )
        if (clearable && value.isNotBlank()) {
            IconButton(onClick = { onChange("") }, modifier = Modifier.size(24.dp)) {
                Icon(Icons.Rounded.Close, contentDescription = "Clear $label", tint = Apple.colors.tertiaryLabel)
            }
        }
    }
}

private val monthFormat = DateTimeFormatter.ofPattern("MMMM yyyy")

/** Steps one month back or forward. */
@Composable
fun MonthStepper(
    month: YearMonth,
    onChange: (YearMonth) -> Unit,
) {
    InsetGroup {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { onChange(month.minusMonths(1)) }) {
                Icon(
                    Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                    contentDescription = "Previous month",
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
            // The name moves the way time does.
            AnimatedContent(
                targetState = month,
                transitionSpec = { slideAlong(forward = targetState > initialState) },
                contentAlignment = Alignment.Center,
                label = "month",
                modifier = Modifier.weight(1f),
            ) { shown ->
                Text(
                    shown.format(monthFormat),
                    style = MaterialTheme.typography.titleMedium,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            IconButton(onClick = { onChange(month.plusMonths(1)) }) {
                Icon(
                    Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                    contentDescription = "Next month",
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

/** A text field that sits flush inside a sheet, above or between groups. */
@Composable
fun SheetField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    keyboardType: androidx.compose.ui.text.input.KeyboardType = androidx.compose.ui.text.input.KeyboardType.Text,
    singleLine: Boolean = true,
) {
    AppleTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = singleLine,
        keyboardOptions =
            androidx.compose.foundation.text
                .KeyboardOptions(keyboardType = keyboardType),
        modifier = Modifier.fillMaxWidth(),
    )
}

/**
 * A bottom sheet for creating and editing: close on the left, delete (when offered)
 * and save on the right, with [saveLabel] adding a large save button at the foot.
 * The caller decides when saving also closes the sheet.
 */
@Composable
fun EditSheet(
    title: String,
    saveEnabled: Boolean,
    onDismiss: () -> Unit,
    onSave: () -> Unit,
    onDelete: (() -> Unit)? = null,
    saveLabel: String? = null,
    /** Set for a payment: the save button is slid rather than tapped, and ends on this word. */
    slideDone: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val leaving = sheetLeaving
    var saving by remember { mutableStateOf(false) }
    val saved = saving && leaving
    val close = {
        saving = false
        onDismiss()
    }
    val save = {
        if (!leaving) {
            saving = true
            onSave()
        }
    }
    AppSheet(close, linger = saved && saveLabel != null) {
        Box(Modifier.fillMaxWidth().padding(horizontal = Apple.gutter).heightIn(min = 48.dp)) {
            IconButton(onClick = close, modifier = Modifier.align(Alignment.CenterStart)) {
                Icon(Icons.Rounded.Close, contentDescription = "Close", tint = Apple.colors.secondaryLabel)
            }
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
                maxLines = 1,
                modifier = Modifier.align(Alignment.Center).padding(horizontal = 96.dp),
            )
            Row(Modifier.align(Alignment.CenterEnd)) {
                if (onDelete != null) {
                    IconButton(onClick = onDelete, enabled = !leaving) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete", tint = Apple.colors.red)
                    }
                }
                IconButton(onClick = save, enabled = saveEnabled) {
                    Icon(
                        Icons.Rounded.Check,
                        contentDescription = "Save",
                        tint =
                            when {
                                saved -> Apple.colors.green
                                saveEnabled -> MaterialTheme.colorScheme.primary
                                else -> Apple.colors.tertiaryLabel
                            },
                    )
                }
            }
        }
        SheetBody(gap = 16.dp) {
            content()
            if (saveLabel != null && slideDone != null) {
                SlideToConfirm(saveLabel, slideDone, save, enabled = saveEnabled || saved)
            } else if (saveLabel != null) {
                PrimaryButton(
                    onClick = save,
                    enabled = saveEnabled || saved,
                    color = if (saved) Apple.colors.green else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.fillMaxWidth(),
                ) { DoneLabel(saveLabel, saved, LocalContentColor.current) }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

/** Asks before deleting something for good. The button has to be held, so it can't be hit by accident. */
@Composable
fun ConfirmDeleteSheet(
    title: String,
    text: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AskSheet(Icons.Rounded.DeleteOutline, title, text, onDismiss) {
        HoldToDelete({
            onConfirm()
            onDismiss()
        })
    }
}
