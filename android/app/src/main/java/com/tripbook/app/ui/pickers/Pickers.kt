package com.tripbook.app.ui.pickers

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.tripbook.app.i18n.Lang
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * 日期/时间选择字段（R：所有日期时间输入一律走二级选择器，不允许手输）。
 * 日期：Material3 日历（年/月/日可切换）；时间：12 小时钟面 + 上午/下午，存储 24h HH:mm。
 */

@Composable
private fun FieldSurface(
    label: String,
    value: String,
    placeholder: String,
    modifier: Modifier,
    onClick: () -> Unit,
    trailing: @Composable () -> Unit,
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(6.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Column(Modifier.padding(start = 14.dp, end = 8.dp, top = 7.dp, bottom = 7.dp)) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = value.ifBlank { placeholder },
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (value.isBlank()) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                trailing()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateField(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    onPick: (String) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    FieldSurface(
        label = label,
        value = value,
        placeholder = Lang.t("picker.date"),
        modifier = modifier,
        onClick = { open = true },
        trailing = { Icon(Icons.Filled.CalendarMonth, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant) },
    )
    if (open) {
        val init = if (Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(value)) {
            runCatching { LocalDate.parse(value).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() }.getOrNull()
        } else null
        val state = rememberDatePickerState(initialSelectedDateMillis = init)
        DatePickerDialog(
            onDismissRequest = { open = false },
            confirmButton = {
                TextButton(
                    enabled = state.selectedDateMillis != null,
                    onClick = {
                        state.selectedDateMillis?.let { ms ->
                            val d = Instant.ofEpochMilli(ms).atZone(ZoneOffset.UTC).toLocalDate().toString()
                            onPick(d)
                        }
                        open = false
                    },
                ) { Text(Lang.t("common.confirm")) }
            },
            dismissButton = { TextButton(onClick = { open = false }) { Text(Lang.t("common.cancel")) } },
        ) {
            DatePicker(state = state, showModeToggle = false)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimeField(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    onPick: (String) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    FieldSurface(
        label = label,
        value = value,
        placeholder = Lang.t("picker.time"),
        modifier = modifier,
        onClick = { open = true },
        trailing = { Icon(Icons.Filled.Schedule, null, Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant) },
    )
    if (open) {
        val m = Regex("^(\\d{1,2}):(\\d{2})$").find(value)
        val h0 = (m?.groupValues?.get(1)?.toIntOrNull() ?: 9).coerceIn(0, 23)
        val min0 = (m?.groupValues?.get(2)?.toIntOrNull() ?: 0).coerceIn(0, 59)
        val state = rememberTimePickerState(initialHour = h0, initialMinute = min0, is24Hour = false)
        AlertDialog(
            onDismissRequest = { open = false },
            title = { Text(label) },
            text = {
                Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                    TimePicker(state = state)
                    Spacer(Modifier.height(4.dp))
                    val pm = state.hour >= 12
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = !pm,
                            onClick = { if (state.hour >= 12) state.hour = state.hour - 12 },
                            label = { Text(Lang.t("picker.am")) },
                        )
                        FilterChip(
                            selected = pm,
                            onClick = { if (state.hour < 12) state.hour = state.hour + 12 },
                            label = { Text(Lang.t("picker.pm")) },
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    onPick("%02d:%02d".format(state.hour, state.minute))
                    open = false
                }) { Text(Lang.t("common.confirm")) }
            },
            dismissButton = { TextButton(onClick = { open = false }) { Text(Lang.t("common.cancel")) } },
        )
    }
}
