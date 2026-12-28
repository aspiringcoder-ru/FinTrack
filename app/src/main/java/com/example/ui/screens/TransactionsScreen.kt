package com.example.ui.screens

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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.model.CategoryItem
import com.example.data.model.TransactionItem
import com.example.data.model.TransactionType
import com.example.ui.components.EmptyStateView
import com.example.ui.components.FormatUtils
import com.example.ui.components.TransactionRow
import com.example.ui.theme.AmountListStyle
import com.example.ui.theme.FinTrekColors

@Composable
fun TransactionsScreen(
    transactions: List<TransactionItem>,
    categories: List<CategoryItem>,
    currencySymbol: String,
    onAddClick: (TransactionType) -> Unit,
    onEditTransaction: (TransactionItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    var searchQuery by remember { mutableStateOf("") }
    var filterType by remember { mutableStateOf<TransactionType?>(null) }
    var selectedCategoryName by remember { mutableStateOf<String?>(null) }

    val catMap = remember(categories) {
        categories.flatMap { cat -> listOf(cat.id to cat, cat.name.lowercase() to cat) }.toMap()
    }

    val filtered = remember(transactions, searchQuery, filterType, selectedCategoryName, currencySymbol) {
        transactions.filter { tx ->
            val matchType = filterType == null || tx.txType == filterType
            val matchCat = selectedCategoryName == null || tx.categoryName.equals(selectedCategoryName, ignoreCase = true)
            val q = searchQuery.trim().lowercase()
            val typeLabel = if (tx.txType == TransactionType.INCOME) "доход" else "расход"
            val dateLabel = FormatUtils.dateLabel(tx.dateEpochDay)
            val amountText = FormatUtils.money(tx.amount, currencySymbol)
            val matchQuery = q.isEmpty() ||
                tx.categoryName.lowercase().contains(q) ||
                tx.note.lowercase().contains(q) ||
                tx.amount.toString().contains(q) ||
                amountText.lowercase().contains(q) ||
                dateLabel.lowercase().contains(q) ||
                typeLabel.contains(q)
            matchType && matchCat && matchQuery
        }
    }

    val grouped = remember(filtered) {
        filtered.groupBy { it.dateEpochDay }.entries.sortedByDescending { it.key }
    }

    val semantic = FinTrekColors.current

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                Text(
                    text = "Операции",
                    style = MaterialTheme.typography.headlineLarge,
                )
            }

            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Поиск по разделу, комментарию, дате или сумме") },
                    leadingIcon = { Icon(Icons.Rounded.Search, null) },
                    trailingIcon = if (searchQuery.isNotEmpty()) {
                        {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Rounded.Close, "Очистить поиск")
                            }
                        }
                    } else null,
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("tx_search_input"),
                )
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    FilterChip(
                        selected = filterType == null,
                        onClick = { filterType = null },
                        label = { Text("Все") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        shape = RoundedCornerShape(50),
                    )
                    FilterChip(
                        selected = filterType == TransactionType.EXPENSE,
                        onClick = { filterType = if (filterType == TransactionType.EXPENSE) null else TransactionType.EXPENSE },
                        label = { Text("Расходы") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = semantic.expense,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        shape = RoundedCornerShape(50),
                    )
                    FilterChip(
                        selected = filterType == TransactionType.INCOME,
                        onClick = { filterType = if (filterType == TransactionType.INCOME) null else TransactionType.INCOME },
                        label = { Text("Доходы") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = semantic.income,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                        ),
                        shape = RoundedCornerShape(50),
                    )

                    categories.forEach { cat ->
                        val active = selectedCategoryName.equals(cat.name, ignoreCase = true)
                        FilterChip(
                            selected = active,
                            onClick = { selectedCategoryName = if (active) null else cat.name },
                            label = { Text(cat.name) },
                            shape = RoundedCornerShape(50),
                        )
                    }
                }
            }

            if (grouped.isEmpty()) {
                item {
                    EmptyStateView(
                        icon = Icons.Rounded.ReceiptLong,
                        title = "Ничего не найдено",
                        subtitle = if (transactions.isEmpty()) {
                            "Добавьте первый доход или расход вручную либо голосом."
                        } else {
                            "Попробуйте изменить поисковый запрос или фильтры."
                        },
                        actionLabel = if (transactions.isEmpty()) "Добавить" else null,
                        onAction = if (transactions.isEmpty()) { { onAddClick(TransactionType.EXPENSE) } } else null,
                    )
                }
            } else {
                grouped.forEach { (epochDay, dayItems) ->
                    val dayIncome = dayItems.filter { it.txType == TransactionType.INCOME }.sumOf { it.amount }
                    val dayExpense = dayItems.filter { it.txType == TransactionType.EXPENSE }.sumOf { it.amount }
                    val dayNet = dayIncome - dayExpense

                    item(key = "hdr_$epochDay") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 8.dp, bottom = 2.dp, start = 4.dp, end = 4.dp),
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
