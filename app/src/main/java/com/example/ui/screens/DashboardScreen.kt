package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.CategoryCatalog
import com.example.data.model.CategoryItem
import com.example.data.model.DashboardPeriod
import com.example.data.model.TransactionItem
import com.example.data.model.TransactionType
import com.example.ui.components.BalanceHeroCard
import com.example.ui.components.EmptyStateView
import com.example.ui.components.FormatUtils
import com.example.ui.components.TransactionRow
import com.example.ui.theme.AmountListStyle
import com.example.ui.theme.FinTrekColors
import com.example.ui.viewmodel.PeriodSummary
import com.example.voice.VoiceListenState

@Composable
fun DashboardScreen(
    displayName: String?,
    period: DashboardPeriod,
    onSelectPeriod: (DashboardPeriod) -> Unit,
    summary: PeriodSummary,
    recentTransactions: List<TransactionItem>,
    categories: List<CategoryItem>,
    currencySymbol: String,
    voiceState: VoiceListenState,
    onVoiceClick: () -> Unit,
    onAddClick: (TransactionType) -> Unit,
    onSeeAnalytics: () -> Unit,
    onEditTransaction: (TransactionItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    val semantic = FinTrekColors.current
    val catMap = categories.flatMap { cat -> listOf(cat.id to cat, cat.name.lowercase() to cat) }.toMap()

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = if (!displayName.isNullOrBlank()) "Привет, ${displayName.substringBefore(" ")}" else "FinTrack",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = if (period == DashboardPeriod.ALL) "Сводка за всё время" else "Сводка за ${periodAccusative(period)}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    DashboardPeriod.entries.forEach { p ->
                        FilterChip(
                            selected = period == p,
                            onClick = { onSelectPeriod(p) },
                            label = { Text(p.labelRu) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primary,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                            ),
                            shape = RoundedCornerShape(50),
                        )
                    }
                }
            }

            item {
                BalanceHeroCard(
                    balance = summary.balance,
                    title = if (period == DashboardPeriod.ALL) "Общий баланс" else "Баланс за ${periodAccusative(period)}",
                    periodLabel = if (period == DashboardPeriod.ALL) "Всё время" else period.labelRu,
                    periodIncome = summary.income,
                    periodExpense = summary.expense,
                    currencySymbol = currencySymbol,
                )
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        QuickActionTile(
                            label = "Доходы",
                            icon = Icons.Rounded.ArrowUpward,
                            tint = semantic.income,
                            container = semantic.income.copy(alpha = 0.13f),
                            onClick = { onAddClick(TransactionType.INCOME) },
                            testTag = "quick_income",
                            modifier = Modifier.weight(1f),
                        )
                        VoiceActionButton(
                            state = voiceState,
                            onClick = onVoiceClick,
                            modifier = Modifier.width(84.dp),
                        )
                        QuickActionTile(
                            label = "Расходы",
                            icon = Icons.Rounded.ArrowDownward,
                            tint = semantic.expense,
                            container = semantic.expense.copy(alpha = 0.13f),
                            onClick = { onAddClick(TransactionType.EXPENSE) },
                            testTag = "quick_expense",
                            modifier = Modifier.weight(1f),
                        )
                    }
                    VoiceStatusText(state = voiceState)
                }
            }

            if (summary.topExpenses.isNotEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, semantic.cardBorder),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "Топ расходов",
                                    style = MaterialTheme.typography.titleLarge,
                                )
                                TextButton(onClick = onSeeAnalytics) {
                                    Text("Сводка")
                                }
                            }
                            summary.topExpenses.take(4).forEach { row ->
                                val color = CategoryCatalog.colorFor(row.categoryColorHex)
                                val hasBudget = row.budget > 0.0
                                val progress = if (hasBudget) {
                                    (row.expense / row.budget).toFloat().coerceIn(0f, 1f)
                                } else {
                                    row.sharePercent.coerceIn(0f, 1f)
                                }
                                val overBudget = hasBudget && row.expense > row.budget
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            text = row.categoryName,
                                            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Text(
                                            text = if (hasBudget) {
                                                "${FormatUtils.money(row.expense, currencySymbol)} / ${FormatUtils.money(row.budget, currencySymbol)}"
                                            } else {
                                                "${FormatUtils.money(row.expense, currencySymbol)} · ${(row.sharePercent * 100).toInt()}%"
                                            },
                                            style = AmountListStyle,
                                            color = if (overBudget) semantic.expense else MaterialTheme.colorScheme.onSurface,
                                        )
                                    }
                                    LinearProgressIndicator(
                                        progress = { progress },
                                        color = if (overBudget) semantic.expense else color,
                                        trackColor = MaterialTheme.colorScheme.surfaceVariant,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(6.dp)
                                            .clip(RoundedCornerShape(50)),
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item {
                Text(
                    text = "Последние операции",
                    style = MaterialTheme.typography.titleLarge,
                )
            }

            if (recentTransactions.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, semantic.cardBorder),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        EmptyStateView(
                            icon = Icons.Rounded.ReceiptLong,
                            title = "Операций пока нет",
                            subtitle = "Нажмите на микрофон и скажите: «Потратил 450 на кофе» или добавьте запись вручную.",
                            actionLabel = "Добавить операцию",
                            onAction = { onAddClick(TransactionType.EXPENSE) },
                        )
                    }
                }
            } else {
                val recentGrouped = recentTransactions
                    .take(8)
                    .groupBy { it.dateEpochDay }
                    .entries
                    .sortedByDescending { it.key }
                recentGrouped.forEach { (epochDay, dayItems) ->
                    val dayIncome = dayItems.filter { it.txType == TransactionType.INCOME }.sumOf { it.amount }
                    val dayExpense = dayItems.filter { it.txType == TransactionType.EXPENSE }.sumOf { it.amount }
                    val dayNet = dayIncome - dayExpense
                    item(key = "recent_header_$epochDay") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 4.dp, bottom = 0.dp, start = 4.dp, end = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = FormatUtils.dateLabel(epochDay),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = FormatUtils.money(dayNet, currencySymbol, signed = true),
                                style = AmountListStyle,
                                color = if (dayNet >= 0) semantic.income else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    items(dayItems, key = { it.id }) { tx ->
                        TransactionRow(
                            item = tx,
                            category = catMap[tx.categoryId] ?: catMap[tx.categoryName.lowercase()],
                            currencySymbol = currencySymbol,
                            onClick = { onEditTransaction(tx) },
                        )
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(84.dp)) }
        }
    }
}

private fun periodAccusative(period: DashboardPeriod): String = when (period) {
    DashboardPeriod.ALL -> "всё время"
    DashboardPeriod.DAY -> "день"
    DashboardPeriod.WEEK -> "неделю"
    DashboardPeriod.MONTH -> "месяц"
    DashboardPeriod.YEAR -> "год"
}

@Composable
private fun VoiceActionButton(
    state: VoiceListenState,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isListening = state is VoiceListenState.Listening
    val isProcessing = state is VoiceListenState.Processing
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Surface(
            shape = CircleShape,
            color = if (isListening) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
            modifier = Modifier
                .size(64.dp)
                .clip(CircleShape)
                .clickable(enabled = !isProcessing, onClick = onClick)
                .testTag("quick_voice"),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    imageVector = if (isListening) Icons.Rounded.Stop else Icons.Rounded.Mic,
                    contentDescription = if (isListening) "Остановить запись" else "Голосовой ввод",
                    tint = MaterialTheme.colorScheme.onPrimary,
                    modifier = Modifier.size(28.dp),
                )
            }
        }
        Text(
            text = "Голос",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
        )
    }
}

@Composable
private fun VoiceStatusText(state: VoiceListenState) {
    val text = when (state) {
        is VoiceListenState.Listening -> state.partialText.ifBlank { "Слушаю…" }
        is VoiceListenState.Processing -> "Распознаю…"
        else -> null
    } ?: return
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.primary,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp),
    )
}

@Composable
private fun QuickActionTile(
    label: String,
    icon: ImageVector,
    tint: Color,
    container: Color,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, FinTrekColors.current.cardBorder),
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
    ) {
        Column(
            modifier = Modifier.padding(vertical = 12.dp, horizontal = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(container),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = tint,
                    modifier = Modifier.size(20.dp),
                )
            }
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
        }
    }
}
