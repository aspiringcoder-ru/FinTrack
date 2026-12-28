package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import com.example.data.model.ReportPeriod
import com.example.data.model.ReportSchedule
import com.example.ui.components.EmptyStateView
import com.example.ui.components.FormatUtils
import com.example.ui.theme.FinTrekColors
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale

@Composable
fun ReportsSettingsScreen(
    schedules: List<ReportSchedule>,
    onSaveSchedule: (
        scheduleId: String?,
        title: String,
        period: ReportPeriod,
        customStartDay: Long?,
        customEndDay: Long?,
        hour: Int,
        minute: Int,
        enabled: Boolean,
        includeIncome: Boolean,
        includeExpense: Boolean,
        includeBalance: Boolean,
        includeTopCategories: Boolean,
        includeBudgets: Boolean,
    ) -> Unit,
    onToggleSchedule: (ReportSchedule, Boolean) -> Unit,
    onDeleteSchedule: (String) -> Unit,
    onTestNotification: (ReportSchedule) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    var editing by remember { mutableStateOf<ReportSchedule?>(null) }
    var showEditor by remember { mutableStateOf(false) }

    val notifPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ -> }

    fun ensureNotificationPermission() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context, Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onBack, modifier = Modifier.testTag("reports_back")) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Назад")
                }
                Text(
                    text = "Отчёты и уведомления",
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = {
                        ensureNotificationPermission()
                        editing = null
                        showEditor = true
                    },
                    modifier = Modifier.testTag("reports_add_button"),
                ) {
                    Icon(Icons.Rounded.Add, "Новое расписание")
                }
            }

            LazyColumn(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f),
            ) {
                if (schedules.isEmpty()) {
                    item {
                        EmptyStateView(
                            icon = Icons.Rounded.NotificationsActive,
                            title = "Расписаний пока нет",
                            subtitle = "Настройте push-уведомления с отчётами за день, неделю, месяц, год или свой диапазон.",
                            actionLabel = "Создать отчёт",
                            onAction = {
                                ensureNotificationPermission()
                                editing = null
                                showEditor = true
                            },
                        )
                    }
                } else {
                    items(schedules, key = { it.id }) { schedule ->
                        val timeStr = String.format(Locale.US, "%02d:%02d", schedule.hour, schedule.minute)
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, FinTrekColors.current.cardBorder),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    editing = schedule
                                    showEditor = true
                                },
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(schedule.title, style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            text = "${schedule.period.labelRu} · $timeStr",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Switch(
                                        checked = schedule.enabled,
                                        onCheckedChange = { enabled ->
                                            if (enabled) ensureNotificationPermission()
                                            onToggleSchedule(schedule, enabled)
                                        },
                                    )
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            ensureNotificationPermission()
                                            onTestNotification(schedule)
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Icon(Icons.Rounded.Send, null, Modifier.size(15.dp))
                                        Spacer(modifier = Modifier.size(6.dp))
                                        Text("Тест push")
                                    }
                                    IconButton(onClick = { onDeleteSchedule(schedule.id) }) {
                                        Icon(
                                            Icons.Rounded.DeleteOutline,
                                            contentDescription = "Удалить",
                                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                item {
                    Button(
                        onClick = {
                            ensureNotificationPermission()
                            editing = null
                            showEditor = true
                        },
                        shape = RoundedCornerShape(16.dp),
                        contentPadding = PaddingValues(vertical = 14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Rounded.Add, null, Modifier.size(18.dp))
                        Spacer(modifier = Modifier.size(6.dp))
                        Text("Добавить расписание отчёта")
                    }
                }
                item { Spacer(modifier = Modifier.height(80.dp)) }
            }
        }
    }

    if (showEditor) {
        ReportEditorSheet(
            existing = editing,
            onDismiss = { showEditor = false },
            onSave = { id, title, period, startDay, endDay, hour, minute, enabled, inc, exp, bal, top, bud ->
                ensureNotificationPermission()
                onSaveSchedule(id, title, period, startDay, endDay, hour, minute, enabled, inc, exp, bal, top, bud)
                showEditor = false
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReportEditorSheet(
    existing: ReportSchedule?,
    onDismiss: () -> Unit,
    onSave: (String?, String, ReportPeriod, Long?, Long?, Int, Int, Boolean, Boolean, Boolean, Boolean, Boolean, Boolean) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var title by remember(existing) { mutableStateOf(existing?.title.orEmpty().ifBlank { "Финансовая сводка" }) }
    var period by remember(existing) { mutableStateOf(existing?.period ?: ReportPeriod.WEEK) }
    var customStartDay by remember(existing) {
        mutableStateOf(existing?.customStartDay ?: LocalDate.now().minusDays(14).toEpochDay())
    }
    var customEndDay by remember(existing) {
        mutableStateOf(existing?.customEndDay ?: LocalDate.now().toEpochDay())
    }
    var hour by remember(existing) { mutableIntStateOf(existing?.hour ?: 20) }
    var minute by remember(existing) { mutableIntStateOf(existing?.minute ?: 0) }
    var enabled by remember(existing) { mutableStateOf(existing?.enabled ?: true) }
    var includeIncome by remember(existing) { mutableStateOf(existing?.includeIncome ?: true) }
    var includeExpense by remember(existing) { mutableStateOf(existing?.includeExpense ?: true) }
    var includeBalance by remember(existing) { mutableStateOf(existing?.includeBalance ?: true) }
    var includeTopCategories by remember(existing) { mutableStateOf(existing?.includeTopCategories ?: true) }
    var includeBudgets by remember(existing) { mutableStateOf(existing?.includeBudgets ?: false) }

    var showTimeDialog by remember { mutableStateOf(false) }
    var showDateRangeDialog by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = if (existing == null) "Новый отчёт" else "Настройка отчёта",
                style = MaterialTheme.typography.headlineMedium,
            )

            OutlinedTextField(
                value = title,
                onValueChange = { title = it.take(60) },
                label = { Text("Название уведомления") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            )

            Text("Период отчёта", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ReportPeriod.entries.forEach { p ->
                    FilterChip(
                        selected = period == p,
                        onClick = { period = p },
                        label = { Text(p.labelRu) },
                    )
                }
            }

            if (period == ReportPeriod.CUSTOM) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { showDateRangeDialog = true },
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(Icons.Rounded.CalendarToday, null, tint = MaterialTheme.colorScheme.primary)
                        Text(
                            text = "${FormatUtils.dateLabel(customStartDay)} — ${FormatUtils.fullDate(customEndDay)}",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                }
            }

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showTimeDialog = true },
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Rounded.Schedule, null, tint = MaterialTheme.colorScheme.primary)
                    Text(
                        text = "Время отправки: ${String.format(Locale.US, "%02d:%02d", hour, minute)}",
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f),
                    )
                    Text("Изменить", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                }
            }

            Text("Включить в отчёт", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            ReportCheckRow("Доходы", includeIncome) { includeIncome = it }
            ReportCheckRow("Расходы", includeExpense) { includeExpense = it }
            ReportCheckRow("Итоговый баланс", includeBalance) { includeBalance = it }
            ReportCheckRow("Топ категорий расходов", includeTopCategories) { includeTopCategories = it }
            ReportCheckRow("Уведомления о превышении бюджета", includeBudgets) { includeBudgets = it }

            Button(
                onClick = {
                    onSave(
                        existing?.id,
                        title.ifBlank { "Финансовый отчёт" },
                        period,
                        if (period == ReportPeriod.CUSTOM) customStartDay else null,
                        if (period == ReportPeriod.CUSTOM) customEndDay else null,
                        hour,
                        minute,
                        enabled,
                        includeIncome,
                        includeExpense,
                        includeBalance,
                        includeTopCategories,
                        includeBudgets,
                    )
                },
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(vertical = 14.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text("Сохранить расписание")
            }
        }
    }

    if (showTimeDialog) {
        val state = rememberTimePickerState(initialHour = hour, initialMinute = minute, is24Hour = true)
        Dialog(onDismissRequest = { showTimeDialog = false }) {
            Surface(shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surface) {
                Column(modifier = Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    TimePicker(state = state)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        TextButton(onClick = { showTimeDialog = false }) { Text("Отмена") }
                        TextButton(
                            onClick = {
                                hour = state.hour
                                minute = state.minute
                                showTimeDialog = false
                            }
                        ) { Text("Готово") }
                    }
                }
            }
        }
    }

    if (showDateRangeDialog) {
        val state = rememberDateRangePickerState(
            initialSelectedStartDateMillis = LocalDate.ofEpochDay(customStartDay)
                .atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            initialSelectedEndDateMillis = LocalDate.ofEpochDay(customEndDay)
                .atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { showDateRangeDialog = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        val s = state.selectedStartDateMillis
                        val e = state.selectedEndDateMillis
                        if (s != null && e != null) {
                            customStartDay = Instant.ofEpochMilli(s).atZone(ZoneOffset.UTC).toLocalDate().toEpochDay()
                            customEndDay = Instant.ofEpochMilli(e).atZone(ZoneOffset.UTC).toLocalDate().toEpochDay()
                        }
                        showDateRangeDialog = false
                    }
                ) { Text("Выбрать") }
            },
            dismissButton = {
                TextButton(onClick = { showDateRangeDialog = false }) { Text("Отмена") }
            },
        ) {
            DateRangePicker(state = state, modifier = Modifier.weight(1f))
        }
    }
}

@Composable
private fun ReportCheckRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = onCheckedChange)
        Text(label, style = MaterialTheme.typography.bodyMedium)
    }
}
