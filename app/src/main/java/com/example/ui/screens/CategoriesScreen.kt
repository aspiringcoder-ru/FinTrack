package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.CategoryCatalog
import com.example.data.model.CategoryItem
import com.example.data.model.TransactionType
import com.example.ui.components.CategoryBadge
import com.example.ui.components.FormatUtils
import com.example.ui.theme.FinTrekColors

@Composable
fun CategoriesScreen(
    categories: List<CategoryItem>,
    currencySymbol: String,
    onSaveCategory: (
        categoryId: String?,
        name: String,
        type: TransactionType,
        iconKey: String,
        colorHex: String,
        monthlyBudget: Double,
    ) -> Unit,
    onDeleteCategory: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)

    var selectedType by remember { mutableStateOf(TransactionType.EXPENSE) }
    var editingCategory by remember { mutableStateOf<CategoryItem?>(null) }
    var showEditor by remember { mutableStateOf(false) }

    val filtered = remember(categories, selectedType) {
        categories.filter { it.txType == selectedType }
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
                IconButton(onClick = onBack, modifier = Modifier.testTag("categories_back")) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Назад")
                }
                Text(
                    text = "Разделы и категории",
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = {
                        editingCategory = null
                        showEditor = true
                    },
                    modifier = Modifier.testTag("categories_add_button"),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = "Добавить раздел")
                }
            }

            SingleChoiceSegmentedButtonRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                TransactionType.entries.forEachIndexed { idx, t ->
                    SegmentedButton(
                        selected = selectedType == t,
                        onClick = { selectedType = t },
                        shape = SegmentedButtonDefaults.itemShape(idx, TransactionType.entries.size),
                    ) {
                        Text(if (t == TransactionType.EXPENSE) "Расходы" else "Доходы")
                    }
                }
            }

            LazyColumn(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.weight(1f),
            ) {
                items(filtered, key = { it.id }) { cat ->
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, FinTrekColors.current.cardBorder),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                editingCategory = cat
                                showEditor = true
                            },
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            CategoryBadge(iconKey = cat.iconKey, colorHex = cat.colorHex)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(cat.name, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = if (cat.monthlyBudget > 0) {
                                        "Лимит: ${FormatUtils.money(cat.monthlyBudget, currencySymbol)} / мес"
                                    } else {
                                        "Без месячного лимита"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            IconButton(onClick = { onDeleteCategory(cat.id) }) {
                                Icon(
                                    Icons.Rounded.DeleteOutline,
                                    contentDescription = "Удалить раздел",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
                item {
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = {
                            editingCategory = null
                            showEditor = true
                        },
                        shape = RoundedCornerShape(16.dp),
                        contentPadding = PaddingValues(vertical = 14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(Icons.Rounded.Add, null, Modifier.size(18.dp))
                        Spacer(modifier = Modifier.size(6.dp))
                        Text("Создать новый раздел")
                    }
                }
                item { Spacer(modifier = Modifier.height(80.dp)) }
            }
        }
    }

    if (showEditor) {
        CategoryEditorSheet(
            existing = editingCategory,
            initialType = selectedType,
            currencySymbol = currencySymbol,
            onDismiss = { showEditor = false },
            onSave = { id, name, type, iconKey, colorHex, budget ->
                onSaveCategory(id, name, type, iconKey, colorHex, budget)
                showEditor = false
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CategoryEditorSheet(
    existing: CategoryItem?,
    initialType: TransactionType,
    currencySymbol: String,
    onDismiss: () -> Unit,
    onSave: (String?, String, TransactionType, String, String, Double) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var name by remember(existing) { mutableStateOf(existing?.name.orEmpty()) }
    var type by remember(existing, initialType) { mutableStateOf(existing?.txType ?: initialType) }
    var iconKey by remember(existing) { mutableStateOf(existing?.iconKey ?: "shopping_cart") }
    var colorHex by remember(existing) { mutableStateOf(existing?.colorHex ?: CategoryCatalog.paletteHexes.first()) }
    var budgetText by remember(existing) {
        mutableStateOf(
            if (existing != null && existing.monthlyBudget > 0) existing.monthlyBudget.toLong().toString() else ""
        )
    }
    var errorText by remember { mutableStateOf<String?>(null) }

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
            Text(
                text = if (existing == null) "Новый раздел" else "Изменить раздел",
                style = MaterialTheme.typography.headlineMedium,
            )

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                TransactionType.entries.forEachIndexed { idx, t ->
                    SegmentedButton(
                        selected = type == t,
                        onClick = { type = t },
                        shape = SegmentedButtonDefaults.itemShape(idx, TransactionType.entries.size),
                    ) {
                        Text(t.labelRu)
                    }
                }
            }

            OutlinedTextField(
                value = name,
                onValueChange = {
                    name = it.take(40)
                    errorText = null
                },
                label = { Text("Название раздела") },
                isError = errorText != null,
                supportingText = errorText?.let { { Text(it) } },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("category_name_input"),
            )

            OutlinedTextField(
                value = budgetText,
                onValueChange = { budgetText = it.replace(",", ".") },
                label = { Text("Месячный бюджет ($currencySymbol, необязательно)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth(),
            )

            Text("Цвет", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                CategoryCatalog.paletteHexes.forEach { hex ->
                    val chosen = colorHex == hex
                    val c = CategoryCatalog.colorFor(hex)
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .clickable { colorHex = hex },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(c)
                                .then(
                                    if (chosen) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape)
                                    else Modifier
                                )
                        )
                    }
                }
            }

            Text("Иконка", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                CategoryCatalog.icons.forEach { (key, vec) ->
                    val chosen = iconKey == key
                    val c = CategoryCatalog.colorFor(colorHex)
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (chosen) c.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceVariant)
                            .border(
                                width = if (chosen) 2.dp else 0.dp,
                                color = if (chosen) c else Color.Transparent,
                                shape = RoundedCornerShape(14.dp),
                            )
                            .clickable { iconKey = key },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(vec, contentDescription = key, tint = if (chosen) c else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            Button(
                onClick = {
                    if (name.trim().isEmpty()) {
                        errorText = "Введите название раздела"
                        return@Button
                    }
                    val budget = budgetText.trim().toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0
                    onSave(existing?.id, name.trim(), type, iconKey, colorHex, budget)
                },
                shape = RoundedCornerShape(14.dp),
                contentPadding = PaddingValues(vertical = 14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("category_save_button"),
            ) {
                Text("Сохранить раздел")
            }
        }
    }
}
