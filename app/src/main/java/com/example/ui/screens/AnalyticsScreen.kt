package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DateRangePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDateRangePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.CategoryCatalog
import com.example.data.model.CategoryItem
import com.example.data.model.PivotMode
import com.example.data.model.ReportPeriod
import com.example.data.model.TransactionItem
import com.example.data.model.TransactionType
import com.example.ui.components.ComparisonBarChartCanvas
import com.example.ui.components.DonutChartCanvas
import com.example.ui.components.EmptyStateView
import com.example.ui.components.FormatUtils
import com.example.ui.components.PeriodChipsRow
import com.example.ui.theme.AmountListStyle
import com.example.ui.theme.FinTrekColors
import com.example.ui.theme.TableNumberStyle
import com.example.ui.viewmodel.DateRangeDays
import com.example.ui.viewmodel.FinanceViewModel
import com.example.ui.viewmodel.PeriodSummary
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnalyticsScreen(
    viewModel: FinanceViewModel,
    period: ReportPeriod,
    customRange: DateRangeDays,
    periodTransactions: List<TransactionItem>,
    allTransactions: List<TransactionItem>,
    categories: List<CategoryItem>,
    summary: PeriodSummary,
    currencySymbol: String,
    modifier: Modifier = Modifier,
) {
    val semantic = FinTrekColors.current
    var pivotMode by remember { mutableStateOf(PivotMode.BY_CATEGORY) }
    var showDateRangeDialog by remember { mutableStateOf(false) }

    val categoryPivot = remember(periodTransactions, categories) {
        viewModel.buildCategoryPivot(periodTransactions, categories)
    }
    val dailyPivot = remember(periodTransactions) {
        viewModel.buildDailyPivot(periodTransactions)
    }
    val monthlyPivot = remember(allTransactions) {
        viewModel.buildMonthlyPivot(allTransactions)
    }
    val matrixPivot = remember(allTransactions) {
        viewModel.buildMatrixPivot(allTransactions)
    }

    val periodRangeText = remember(period, customRange) {
        val r = viewModel.resolveDateRange(period, customRange)
        if (r.startDay == r.endDay) FormatUtils.fullDate(r.startDay)
        else "${FormatUtils.dateLabel(r.startDay)} — ${FormatUtils.fullDate(r.endDay)}"
    }

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                Column {
                    Text("Сводка и таблицы", style = MaterialTheme.typography.headlineLarge)
                    Text(
                        text = periodRangeText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            item {
                PeriodChipsRow(
                    selected = period,
                    onSelect = { viewModel.selectPeriod(it) },
                    onCustomRangeClick = { showDateRangeDialog = true },
                )
            }

            // KPI cards
            item {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    AnalyticsKpiCard(
                        label = "Доходы",
                        value = FormatUtils.money(summary.income, currencySymbol),
                        accent = semantic.income,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    AnalyticsKpiCard(
                        label = "Расходы",
                        value = FormatUtils.money(summary.expense, currencySymbol),
                        accent = semantic.expense,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    AnalyticsKpiCard(
                        label = "Баланс",
                        value = FormatUtils.money(summary.balance, currencySymbol, signed = true),
                        accent = if (summary.balance >= 0) semantic.income else semantic.expense,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            if (periodTransactions.isEmpty() && allTransactions.isEmpty()) {
                item {
                    EmptyStateView(
                        icon = Icons.Rounded.PieChart,
                        title = "Нет данных для отчёта",
                        subtitle = "Добавьте доходы и расходы, чтобы увидеть графики и сводные таблицы.",
                    )
                }
            } else {
                // Donut breakdown card
                item {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, semantic.cardBorder),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                text = "Расходы по категориям",
                                style = MaterialTheme.typography.titleLarge,
                                modifier = Modifier.align(Alignment.Start),
                            )
                            DonutChartCanvas(
                                rows = categoryPivot,
                                centerLabel = "Расходы",
                                centerValue = FormatUtils.money(summary.expense, currencySymbol),
                            )
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                categoryPivot.filter { it.expense > 0 }.take(6).forEach { row ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(10.dp)
                                                .clip(CircleShape)
                                                .background(CategoryCatalog.colorFor(row.categoryColorHex))
                                        )
                                        Text(
                                            text = row.categoryName,
                                            style = MaterialTheme.typography.bodyMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Text(
                                            text = "${(row.sharePercent * 100).toInt()}%",
                                            style = TableNumberStyle,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        Text(
                                            text = FormatUtils.money(row.expense, currencySymbol),
                                            style = AmountListStyle,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Income donut card
                item {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, semantic.cardBorder),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                text = "Доходы по категориям",
                                style = MaterialTheme.typography.titleLarge,
                                modifier = Modifier.align(Alignment.Start),
                            )
                            DonutChartCanvas(
                                rows = categoryPivot,
                                centerLabel = "Доходы",
                                centerValue = FormatUtils.money(summary.income, currencySymbol),
                                useIncome = true,
                            )
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                categoryPivot.filter { it.income > 0 }.take(6).forEach { row ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(10.dp)
                                                .clip(CircleShape)
                                                .background(CategoryCatalog.colorFor(row.categoryColorHex))
                                        )
                                        Text(
                                            text = row.categoryName,
                                            style = MaterialTheme.typography.bodyMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Text(
                                            text = "${((row.income / summary.income.coerceAtLeast(1.0)) * 100).toInt()}%",
                                            style = TableNumberStyle,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        Text(
                                            text = FormatUtils.money(row.income, currencySymbol),
                                            style = AmountListStyle,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Pivot Table Card
                item {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, semantic.cardBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("pivot_table_card"),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text("Сводная таблица", style = MaterialTheme.typography.titleLarge)

                            SingleChoiceSegmentedButtonRow(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                            ) {
                                PivotMode.entries.forEachIndexed { idx, mode ->
                                    SegmentedButton(
                                        selected = pivotMode == mode,
                                        onClick = { pivotMode = mode },
                                        shape = SegmentedButtonDefaults.itemShape(idx, PivotMode.entries.size),
                                        modifier = Modifier.testTag("pivot_mode_${mode.name.lowercase()}"),
                                    ) {
                                        Text(
                                            text = mode.labelRu,
                                            style = MaterialTheme.typography.labelSmall,
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }

                            when (pivotMode) {
                                PivotMode.BY_CATEGORY -> {
                                    PivotStandardTable(
                                        firstColHeader = "Раздел",
                                        rows = categoryPivot.map {
                                            StandardPivotItem(
                                                name = it.categoryName,
                                                income = it.income,
                                                expense = it.expense,
                                                net = it.net,
                                                count = it.count,
                                            )
                                        },
                                        currencySymbol = currencySymbol,
                                    )
                                }
                                PivotMode.BY_DAY -> {
                                    PivotStandardTable(
                                        firstColHeader = "Дата",
                                        rows = dailyPivot.map {
                                            StandardPivotItem(
                                                name = it.label,
                                                income = it.income,
                                                expense = it.expense,
                                                net = it.net,
                                                count = it.count,
                                            )
                                        },
                                        currencySymbol = currencySymbol,
                                    )
                                }
                                PivotMode.BY_MONTH -> {
                                    PivotStandardTable(
                                        firstColHeader = "Месяц",
                                        rows = monthlyPivot.map {
                                            StandardPivotItem(
                                                name = it.label,
                                                income = it.income,
                                                expense = it.expense,
                                                net = it.net,
                                                count = it.count,
                                            )
                                        },
                                        currencySymbol = currencySymbol,
                                    )
                                }
                                PivotMode.MATRIX -> {
                                    PivotMatrixTable(matrix = matrixPivot, currencySymbol = currencySymbol)
                                }
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(84.dp)) }
        }
    }

    if (showDateRangeDialog) {
        val state = rememberDateRangePickerState(
            initialSelectedStartDateMillis = LocalDate.ofEpochDay(customRange.startDay)
                .atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            initialSelectedEndDateMillis = LocalDate.ofEpochDay(customRange.endDay)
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
                            val startDay = Instant.ofEpochMilli(s).atZone(ZoneOffset.UTC).toLocalDate().toEpochDay()
                            val endDay = Instant.ofEpochMilli(e).atZone(ZoneOffset.UTC).toLocalDate().toEpochDay()
                            viewModel.setCustomDateRange(startDay, endDay)
                        }
                        showDateRangeDialog = false
                    }
                ) { Text("Применить") }
            },
            dismissButton = {
                TextButton(onClick = { showDateRangeDialog = false }) { Text("Отмена") }
            },
        ) {
            DateRangePicker(state = state, modifier = Modifier.weight(1f))
        }
    }
}

private data class StandardPivotItem(
    val name: String,
    val income: Double,
    val expense: Double,
    val net: Double,
    val count: Int,
)

@Composable
private fun PivotStandardTable(
    firstColHeader: String,
    rows: List<StandardPivotItem>,
    currencySymbol: String,
) {
    val semantic = FinTrekColors.current
    val totalIncome = rows.sumOf { it.income }
    val totalExpense = rows.sumOf { it.expense }
    val totalNet = totalIncome - totalExpense
    val totalCount = rows.sumOf { it.count }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
    ) {
        Row(
            modifier = Modifier
                .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(10.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(firstColHeader, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), modifier = Modifier.width(128.dp))
            Text("Доход", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), textAlign = TextAlign.End, modifier = Modifier.width(92.dp))
            Text("Расход", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), textAlign = TextAlign.End, modifier = Modifier.width(92.dp))
            Text("Итог", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), textAlign = TextAlign.End, modifier = Modifier.width(96.dp))
            Text("Шт", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), textAlign = TextAlign.End, modifier = Modifier.width(42.dp))
        }

        if (rows.isEmpty()) {
            Text(
                text = "Нет операций в выбранном периоде",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(16.dp),
            )
        } else {
            rows.forEachIndexed { idx, row ->
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(row.name, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(128.dp))
                    Text(
                        text = if (row.income > 0) FormatUtils.money(row.income, currencySymbol) else "—",
                        style = TableNumberStyle,
                        color = if (row.income > 0) semantic.income else MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.End,
                        modifier = Modifier.width(92.dp),
                    )
                    Text(
                        text = if (row.expense > 0) FormatUtils.money(row.expense, currencySymbol) else "—",
                        style = TableNumberStyle,
                        color = if (row.expense > 0) semantic.expense else MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.End,
                        modifier = Modifier.width(92.dp),
                    )
                    Text(
                        text = FormatUtils.money(row.net, currencySymbol, signed = true),
                        style = TableNumberStyle.copy(fontWeight = FontWeight.SemiBold),
                        color = if (row.net >= 0) semantic.income else MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.End,
                        modifier = Modifier.width(96.dp),
                    )
                    Text(
                        text = row.count.toString(),
                        style = TableNumberStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.End,
                        modifier = Modifier.width(42.dp),
                    )
                }
                if (idx < rows.lastIndex) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outline, thickness = 1.dp)
            Row(
                modifier = Modifier
                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("Итого", style = MaterialTheme.typography.labelLarge, modifier = Modifier.width(128.dp))
                Text(FormatUtils.money(totalIncome, currencySymbol), style = TableNumberStyle.copy(fontWeight = FontWeight.Bold), color = semantic.income, textAlign = TextAlign.End, modifier = Modifier.width(92.dp))
                Text(FormatUtils.money(totalExpense, currencySymbol), style = TableNumberStyle.copy(fontWeight = FontWeight.Bold), color = semantic.expense, textAlign = TextAlign.End, modifier = Modifier.width(92.dp))
                Text(FormatUtils.money(totalNet, currencySymbol, signed = true), style = TableNumberStyle.copy(fontWeight = FontWeight.Bold), color = if (totalNet >= 0) semantic.income else semantic.expense, textAlign = TextAlign.End, modifier = Modifier.width(96.dp))
                Text(totalCount.toString(), style = TableNumberStyle.copy(fontWeight = FontWeight.Bold), textAlign = TextAlign.End, modifier = Modifier.width(42.dp))
            }
        }
    }
}

@Composable
private fun PivotMatrixTable(
    matrix: com.example.ui.viewmodel.PivotMatrixData,
    currencySymbol: String,
) {
    val semantic = FinTrekColors.current
    if (matrix.rows.isEmpty()) {
        Text(
            text = "Недостаточно данных для матрицы",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(12.dp),
        )
        return
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
    ) {
        Row(
            modifier = Modifier
                .background(MaterialTheme.colorScheme.surfaceVariant, RoundedCornerShape(10.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            Text("Раздел", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), modifier = Modifier.width(124.dp))
            matrix.columnLabels.forEach { col ->
                Text(col, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), textAlign = TextAlign.End, modifier = Modifier.width(84.dp))
            }
            Text("Всего", style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold), textAlign = TextAlign.End, modifier = Modifier.width(90.dp))
        }

        matrix.rows.forEachIndexed { idx, row ->
            val tint = if (row.type == TransactionType.INCOME) semantic.income else semantic.expense
            Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp)) {
                Text(row.categoryName, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.width(124.dp))
                row.values.forEach { v ->
                    Text(
                        text = if (v > 0) FormatUtils.money(v, currencySymbol) else "—",
                        style = TableNumberStyle,
                        color = if (v > 0) tint else MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.End,
                        modifier = Modifier.width(84.dp),
                    )
                }
                Text(
                    text = FormatUtils.money(row.rowTotal, currencySymbol),
                    style = TableNumberStyle.copy(fontWeight = FontWeight.SemiBold),
                    color = tint,
                    textAlign = TextAlign.End,
                    modifier = Modifier.width(90.dp),
                )
            }
            if (idx < matrix.rows.lastIndex) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
        Row(
            modifier = Modifier
                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f), RoundedCornerShape(10.dp))
                .padding(horizontal = 12.dp, vertical = 10.dp),
        ) {
            Text("Сальдо", style = MaterialTheme.typography.labelLarge, modifier = Modifier.width(124.dp))
            matrix.columnTotals.forEach { tot ->
                Text(
                    text = FormatUtils.money(tot, currencySymbol, signed = true),
                    style = TableNumberStyle.copy(fontWeight = FontWeight.Bold),
                    color = if (tot >= 0) semantic.income else semantic.expense,
                    textAlign = TextAlign.End,
                    modifier = Modifier.width(84.dp),
                )
            }
            Text(
                text = FormatUtils.money(matrix.grandTotal, currencySymbol, signed = true),
                style = TableNumberStyle.copy(fontWeight = FontWeight.Bold),
                color = if (matrix.grandTotal >= 0) semantic.income else semantic.expense,
                textAlign = TextAlign.End,
                modifier = Modifier.width(90.dp),
            )
        }
    }
}

@Composable
private fun AnalyticsKpiCard(
    label: String,
    value: String,
    accent: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, FinTrekColors.current.cardBorder),
        modifier = modifier,
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = value,
                style = AmountListStyle,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun LegendDot(color: androidx.compose.ui.graphics.Color, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(text, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
