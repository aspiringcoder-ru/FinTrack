package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudQueue
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.data.model.CategoryCatalog
import com.example.data.model.CategoryItem
import com.example.data.model.EntrySource
import com.example.data.model.ReportPeriod
import com.example.data.model.SyncStatus
import com.example.data.model.TransactionItem
import com.example.data.model.TransactionType
import com.example.ui.theme.AmountDisplayStyle
import com.example.ui.theme.AmountListStyle
import com.example.ui.theme.FinTrekColors
import com.example.ui.viewmodel.PivotCategoryRow
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.PI
import kotlin.math.sin

object FormatUtils {
    private val ruLocale = Locale("ru")
    private val dateShortFormatter = DateTimeFormatter.ofPattern("d MMM", ruLocale)
    private val dateFullFormatter = DateTimeFormatter.ofPattern("d MMMM yyyy", ruLocale)

    fun money(amount: Double, symbol: String, showDecimals: Boolean = false, signed: Boolean = false): String {
        val symbols = DecimalFormatSymbols(ruLocale).apply {
            groupingSeparator = ' '
            decimalSeparator = ','
        }
        val pattern = if (showDecimals || (amount % 1.0 != 0.0 && kotlin.math.abs(amount) < 10_000)) {
            "#,##0.00"
        } else {
            "#,##0"
        }
        val fmt = DecimalFormat(pattern, symbols)
        val absText = fmt.format(kotlin.math.abs(amount))
        val prefix = when {
            amount < 0 -> "−"
            signed && amount > 0 -> "+"
            else -> ""
        }
        return "$prefix$absText $symbol"
    }

    fun dateLabel(epochDay: Long): String {
        val date = LocalDate.ofEpochDay(epochDay)
        val today = LocalDate.now()
        return when (date) {
            today -> "Сегодня"
            today.minusDays(1) -> "Вчера"
            today.minusDays(2) -> "Позавчера"
            else -> if (date.year == today.year) date.format(dateShortFormatter) else date.format(dateFullFormatter)
        }
    }

    fun fullDate(epochDay: Long): String = LocalDate.ofEpochDay(epochDay).format(dateFullFormatter)
}

@Composable
fun BalanceHeroCard(
    allTimeBalance: Double,
    periodLabel: String,
    periodIncome: Double,
    periodExpense: Double,
    currencySymbol: String,
    sheetsConnected: Boolean,
    pendingSyncCount: Int,
    onSyncClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val semantic = FinTrekColors.current
    val gradient = Brush.linearGradient(
        colors = listOf(semantic.heroTop, semantic.heroBottom),
        start = Offset.Zero,
        end = Offset(900f, 600f),
    )

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(26.dp))
            .background(gradient)
    ) {
        // Subtle editorial radial glow & contour arc
        Canvas(modifier = Modifier.matchParentSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(semantic.heroGlow.copy(alpha = 0.24f), Color.Transparent),
                    center = Offset(size.width * 0.88f, size.height * 0.14f),
                    radius = size.width * 0.62f,
                ),
                radius = size.width * 0.62f,
                center = Offset(size.width * 0.88f, size.height * 0.14f),
            )
            drawArc(
                color = Color.White.copy(alpha = 0.06f),
                startAngle = 190f,
                sweepAngle = 155f,
                useCenter = false,
                topLeft = Offset(-size.width * 0.25f, size.height * 0.42f),
                size = Size(size.width * 1.4f, size.height * 1.4f),
                style = Stroke(width = 2.dp.toPx()),
            )
        }

        Column(modifier = Modifier.padding(22.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "Общий баланс",
                    style = MaterialTheme.typography.labelLarge,
                    color = Color.White.copy(alpha = 0.72f),
                )

                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color.White.copy(alpha = 0.12f),
                    modifier = Modifier
                        .minimumHeightTouch()
                        .clickable(onClick = onSyncClick)
                        .testTag("hero_sync_badge"),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = when {
                                sheetsConnected && pendingSyncCount == 0 -> Icons.Rounded.CloudDone
                                sheetsConnected -> Icons.Rounded.Sync
                                else -> Icons.Rounded.TableChart
                            },
                            contentDescription = "Статус Google Таблиц",
                            tint = if (sheetsConnected) Color(0xFF6AE8B8) else Color(0xFFE8C07A),
                            modifier = Modifier.size(15.dp),
                        )
                        Text(
                            text = when {
                                sheetsConnected && pendingSyncCount == 0 -> "Sheets ок"
                                sheetsConnected -> "Ждёт: $pendingSyncCount"
                                else -> "Подкл. Sheets"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.92f),
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = FormatUtils.money(allTimeBalance, currencySymbol),
                style = AmountDisplayStyle,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("hero_balance_value"),
            )

            Spacer(modifier = Modifier.height(18.dp))

            // Income / Expense ratio bar
            val totalFlow = (periodIncome + periodExpense).coerceAtLeast(1.0)
            val incomeRatio = (periodIncome / totalFlow).toFloat().coerceIn(0f, 1f)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(50))
                    .background(Color.White.copy(alpha = 0.14f)),
            ) {
                if (incomeRatio > 0f) {
                    Box(
                        modifier = Modifier
                            .weight(incomeRatio.coerceAtLeast(0.02f))
                            .height(6.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Color(0xFF42D6A4))
                    )
                }
                if (periodExpense > 0.0) {
                    Box(
                        modifier = Modifier
                            .weight((1f - incomeRatio).coerceAtLeast(0.02f))
                            .height(6.dp)
                            .background(Color(0xFFF07B7B).copy(alpha = 0.85f))
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                HeroStatMini(
                    label = "Доходы · $periodLabel",
                    value = "+${FormatUtils.money(periodIncome, currencySymbol)}",
                    icon = Icons.Rounded.ArrowDownward,
                    accent = Color(0xFF5AE2B3),
                    modifier = Modifier.weight(1f),
                )
                HeroStatMini(
                    label = "Расходы · $periodLabel",
                    value = "−${FormatUtils.money(periodExpense, currencySymbol)}",
                    icon = Icons.Rounded.ArrowUpward,
                    accent = Color(0xFFF28B8B),
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun Modifier.minimumHeightTouch(): Modifier = this

@Composable
private fun HeroStatMini(
    label: String,
    value: String,
    icon: ImageVector,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = Color.White.copy(alpha = 0.08f),
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(accent.copy(alpha = 0.18f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = label,
                    tint = accent,
                    modifier = Modifier.size(16.dp),
                )
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.65f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = value,
                    style = AmountListStyle,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
fun CategoryBadge(
    iconKey: String,
    colorHex: String,
    size: Dp = 42.dp,
    modifier: Modifier = Modifier,
) {
    val tint = CategoryCatalog.colorFor(colorHex)
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(13.dp))
            .background(tint.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = CategoryCatalog.iconFor(iconKey),
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(size * 0.5f),
        )
    }
}

@Composable
fun TransactionRow(
    item: TransactionItem,
    category: CategoryItem?,
    currencySymbol: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val semantic = FinTrekColors.current
    val isIncome = item.txType == TransactionType.INCOME
    val amountColor = if (isIncome) semantic.income else MaterialTheme.colorScheme.onSurface
    val iconKey = category?.iconKey ?: if (isIncome) "payments" else "shopping_cart"
    val colorHex = category?.colorHex ?: if (isIncome) "#0D8A5F" else "#C94A4A"

    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, semantic.cardBorder),
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("tx_row_${item.id}"),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            CategoryBadge(iconKey = iconKey, colorHex = colorHex)

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = item.categoryName,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.height(2.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (item.entrySource == EntrySource.VOICE) {
                        Icon(
                            imageVector = Icons.Rounded.Mic,
                            contentDescription = "Добавлено голосом",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(13.dp),
                        )
                    } else if (item.entrySource == EntrySource.SHEETS) {
                        Icon(
                            imageVector = Icons.Rounded.TableChart,
                            contentDescription = "Из Google Таблиц",
                            tint = semantic.sync,
                            modifier = Modifier.size(13.dp),
                        )
                    }
                    Text(
                        text = item.note.ifBlank { FormatUtils.dateLabel(item.dateEpochDay) },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "${item.txType.shortSign}${FormatUtils.money(item.amount, currencySymbol)}",
                    style = AmountListStyle,
                    color = amountColor,
                )
                Spacer(modifier = Modifier.height(3.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = if (item.status == SyncStatus.SYNCED) Icons.Rounded.CloudDone else Icons.Rounded.CloudQueue,
                        contentDescription = item.status.labelRu,
                        tint = if (item.status == SyncStatus.SYNCED) semantic.income.copy(alpha = 0.7f) else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.size(12.dp),
                    )
                    Text(
                        text = FormatUtils.dateLabel(item.dateEpochDay),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
fun PeriodChipsRow(
    selected: ReportPeriod,
    onSelect: (ReportPeriod) -> Unit,
    onCustomRangeClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        ReportPeriod.entries.forEach { period ->
            val isSelected = selected == period
            FilterChip(
                selected = isSelected,
                onClick = {
                    if (period == ReportPeriod.CUSTOM) onCustomRangeClick()
                    else onSelect(period)
                },
                label = {
                    Text(
                        text = period.labelRu,
                        style = MaterialTheme.typography.labelMedium,
                    )
                },
                leadingIcon = if (period == ReportPeriod.CUSTOM) {
                    {
                        Icon(
                            imageVector = Icons.Rounded.CalendarToday,
                            contentDescription = null,
                            modifier = Modifier.size(15.dp),
                        )
                    }
                } else null,
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primary,
                    selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                    selectedLeadingIconColor = MaterialTheme.colorScheme.onPrimary,
                ),
                shape = RoundedCornerShape(50),
                modifier = Modifier.testTag("period_chip_${period.name.lowercase()}"),
            )
        }
    }
}

@Composable
fun DonutChartCanvas(
    rows: List<PivotCategoryRow>,
    centerLabel: String,
    centerValue: String,
    modifier: Modifier = Modifier,
) {
    val active = rows.filter { it.expense > 0.0 }
    val total = active.sumOf { it.expense }.coerceAtLeast(1.0)
    val trackColor = MaterialTheme.colorScheme.surfaceVariant

    Box(
        modifier = modifier.size(188.dp),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = 22.dp.toPx()
            val inset = strokePx / 2f + 4.dp.toPx()
            val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
            val topLeft = Offset(inset, inset)

            if (active.isEmpty()) {
                drawArc(
                    color = trackColor,
                    startAngle = 0f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round),
                )
            } else {
                var startAngle = -90f
                active.forEach { row ->
                    val sweep = (row.expense / total * 360.0).toFloat()
                    val gap = if (active.size > 1) 3f else 0f
                    drawArc(
                        color = CategoryCatalog.colorFor(row.categoryColorHex),
                        startAngle = startAngle + gap / 2f,
                        sweepAngle = (sweep - gap).coerceAtLeast(1f),
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Butt),
                    )
                    startAngle += sweep
                }
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = centerLabel,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = centerValue,
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
        }
    }
}

@Composable
fun ComparisonBarChartCanvas(
    labels: List<String>,
    incomes: List<Double>,
    expenses: List<Double>,
    modifier: Modifier = Modifier,
) {
    val semantic = FinTrekColors.current
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val maxVal = maxOf(
        incomes.maxOrNull() ?: 0.0,
        expenses.maxOrNull() ?: 0.0,
        1.0
    )

    Column(modifier = modifier.fillMaxWidth()) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp),
        ) {
            val count = labels.size.coerceAtLeast(1)
            val groupWidth = size.width / count
            val barWidth = (groupWidth * 0.24f).coerceAtMost(26.dp.toPx())
            val gap = 4.dp.toPx()

            // Horizontal hairline grid
            repeat(3) { idx ->
                val y = size.height * (idx / 2f)
                drawLine(
                    color = gridColor,
                    start = Offset(0f, y),
                    end = Offset(size.width, y),
                    strokeWidth = 1.dp.toPx(),
                )
            }

            for (i in 0 until count) {
                val centerX = groupWidth * i + groupWidth / 2f
                val incH = ((incomes.getOrElse(i) { 0.0 } / maxVal) * (size.height - 8.dp.toPx())).toFloat()
                val expH = ((expenses.getOrElse(i) { 0.0 } / maxVal) * (size.height - 8.dp.toPx())).toFloat()

                if (incH > 1f) {
                    drawRoundRect(
                        color = semantic.income,
                        topLeft = Offset(centerX - barWidth - gap / 2f, size.height - incH),
                        size = Size(barWidth, incH),
                        cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
                    )
                }
                if (expH > 1f) {
                    drawRoundRect(
                        color = semantic.expense,
                        topLeft = Offset(centerX + gap / 2f, size.height - expH),
                        size = Size(barWidth, expH),
                        cornerRadius = CornerRadius(6.dp.toPx(), 6.dp.toPx()),
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(modifier = Modifier.fillMaxWidth()) {
            labels.forEach { lbl ->
                Text(
                    text = lbl,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
        }
    }
}

@Composable
fun AudioWaveCanvas(
    rmsLevel: Float,
    isListening: Boolean,
    modifier: Modifier = Modifier,
) {
    val primary = MaterialTheme.colorScheme.primary
    val secondary = FinTrekColors.current.gold
    val transition = rememberInfiniteTransition(label = "wave")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "wavePhase",
    )

    Canvas(modifier = modifier) {
        val barCount = 19
        val spacing = size.width / barCount
        val barWidth = (spacing * 0.48f).coerceAtMost(8.dp.toPx())
        val midY = size.height / 2f
        val amp = if (isListening) (0.28f + rmsLevel * 0.72f) else 0.14f

        for (i in 0 until barCount) {
            val distFromCenter = 1f - kotlin.math.abs(i - (barCount - 1) / 2f) / (barCount / 2f)
            val wave = if (isListening) {
                (sin(phase + i * 0.65f) * 0.5f + 0.5f)
            } else {
                0.3f
            }
            val barHeight = (size.height * 0.85f * distFromCenter * amp * (0.45f + wave * 0.55f))
                .coerceAtLeast(8.dp.toPx())
            val x = i * spacing + (spacing - barWidth) / 2f
            val color = if (i % 3 == 0) secondary.copy(alpha = 0.85f) else primary
            drawRoundRect(
                color = color,
                topLeft = Offset(x, midY - barHeight / 2f),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
            )
        }
    }
}

@Composable
fun EmptyStateView(
    icon: ImageVector,
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 28.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(64.dp)
                .clip(RoundedCornerShape(20.dp))
                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(30.dp),
            )
        }
        Spacer(modifier = Modifier.height(14.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
        )
        if (actionLabel != null && onAction != null) {
            Spacer(modifier = Modifier.height(16.dp))
            Button(
                onClick = onAction,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.testTag("empty_state_action"),
            ) {
                Text(actionLabel)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddEditTransactionSheet(
    categories: List<CategoryItem>,
    currencySymbol: String,
    existing: TransactionItem? = null,
    initialType: TransactionType = TransactionType.EXPENSE,
    onDismiss: () -> Unit,
    onSave: (
        existingId: String?,
        type: TransactionType,
        amount: Double,
        category: CategoryItem?,
        note: String,
        dateEpochDay: Long,
    ) -> Unit,
    onDelete: ((String) -> Unit)? = null,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var type by remember(existing, initialType) { mutableStateOf(existing?.txType ?: initialType) }
    var amountText by remember(existing) {
        mutableStateOf(
            if (existing != null) {
                if (existing.amount % 1.0 == 0.0) existing.amount.toLong().toString()
                else existing.amount.toString()
            } else ""
        )
    }
    var note by remember(existing) { mutableStateOf(existing?.note.orEmpty()) }
    var dateEpochDay by remember(existing) { mutableLongStateOf(existing?.dateEpochDay ?: LocalDate.now().toEpochDay()) }
    val filteredCats = remember(categories, type) { categories.filter { it.txType == type } }
    var selectedCatId by remember(existing, filteredCats) {
        mutableStateOf(
            existing?.categoryId?.takeIf { id -> filteredCats.any { it.id == id } }
                ?: filteredCats.firstOrNull()?.id
        )
    }
    var showDatePicker by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }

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
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (existing == null) "Новая операция" else "Редактирование",
                    style = MaterialTheme.typography.headlineMedium,
                )
                if (existing != null && onDelete != null) {
                    IconButton(
                        onClick = {
                            onDelete(existing.id)
                            onDismiss()
                        },
                        modifier = Modifier.testTag("tx_delete_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Удалить операцию",
                            tint = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                TransactionType.entries.forEachIndexed { idx, t ->
                    SegmentedButton(
                        selected = type == t,
                        onClick = {
                            type = t
                            selectedCatId = categories.firstOrNull { it.txType == t }?.id
                        },
                        shape = SegmentedButtonDefaults.itemShape(idx, TransactionType.entries.size),
                        modifier = Modifier.testTag("tx_type_${t.name.lowercase()}"),
                    ) {
                        Text(t.labelRu)
                    }
                }
            }

            OutlinedTextField(
                value = amountText,
                onValueChange = {
                    amountText = it.replace(",", ".")
                    validationError = null
                },
                label = { Text("Сумма ($currencySymbol)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                textStyle = MaterialTheme.typography.headlineMedium,
                shape = RoundedCornerShape(16.dp),
                isError = validationError != null,
                supportingText = validationError?.let { { Text(it) } },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("tx_amount_input"),
            )

            Text(
                text = "Раздел",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                filteredCats.forEach { cat ->
                    val chosen = selectedCatId == cat.id
                    FilterChip(
                        selected = chosen,
                        onClick = { selectedCatId = cat.id },
                        label = { Text(cat.name) },
                        leadingIcon = if (chosen) {
                            { Icon(Icons.Rounded.Check, null, Modifier.size(16.dp)) }
                        } else null,
                        shape = RoundedCornerShape(14.dp),
                    )
                }
            }

            OutlinedTextField(
                value = note,
                onValueChange = { note = it.take(300) },
                label = { Text("Комментарий") },
                placeholder = { Text("Например: Кофе на вынос") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("tx_note_input"),
            )

            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { showDatePicker = true },
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Rounded.CalendarToday, contentDescription = "Дата", tint = MaterialTheme.colorScheme.primary)
                    Text(
                        text = FormatUtils.fullDate(dateEpochDay),
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = "Изменить",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }

            Button(
                onClick = {
                    val parsed = amountText.trim().replace(" ", "").toDoubleOrNull()
                    if (parsed == null || parsed <= 0.0) {
                        validationError = "Введите корректную сумму больше 0"
                        return@Button
                    }
                    val chosenCat = filteredCats.firstOrNull { it.id == selectedCatId }
                    onSave(existing?.id, type, parsed, chosenCat, note.trim(), dateEpochDay)
                    onDismiss()
                },
                shape = RoundedCornerShape(16.dp),
                contentPadding = PaddingValues(vertical = 15.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("tx_save_button"),
            ) {
                Text(
                    text = if (existing == null) "Сохранить операцию" else "Сохранить изменения",
                    style = MaterialTheme.typography.titleMedium,
                )
            }
        }
    }

    if (showDatePicker) {
        val state = rememberDatePickerState(
            initialSelectedDateMillis = LocalDate.ofEpochDay(dateEpochDay)
                .atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        state.selectedDateMillis?.let { millis ->
                            dateEpochDay = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate().toEpochDay()
                        }
                        showDatePicker = false
                    }
                ) { Text("Выбрать") }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) { Text("Отмена") }
            }
        ) {
            DatePicker(state = state)
        }
    }
}
