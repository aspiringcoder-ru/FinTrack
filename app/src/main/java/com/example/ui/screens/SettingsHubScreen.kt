package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Category
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.model.CurrencyOption
import com.example.data.model.ThemeMode
import com.example.ui.theme.FinTrekColors

@Composable
fun SettingsHubScreen(
    currency: CurrencyOption,
    themeMode: ThemeMode,
    categoriesCount: Int,
    sheetsConnected: Boolean,
    activeReportsCount: Int,
    lockEnabled: Boolean,
    onOpenCategories: () -> Unit,
    onOpenImport: () -> Unit,
    onOpenSheets: () -> Unit,
    onOpenReports: () -> Unit,
    onOpenSecurity: () -> Unit,
    onCurrencyChange: (CurrencyOption) -> Unit,
    onThemeChange: (ThemeMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    val semantic = FinTrekColors.current

    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        LazyColumn(
            modifier = Modifier
                .widthIn(max = 680.dp)
                .fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Text("Настройки и разделы", style = MaterialTheme.typography.headlineLarge)
            }

            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    SettingsMenuCard(
                        icon = Icons.Rounded.Category,
                        iconTint = MaterialTheme.colorScheme.primary,
                        title = "Разделы и категории",
                        subtitle = "Настроено разделов: $categoriesCount · иконки, цвета и бюджеты",
                        onClick = onOpenCategories,
                        testTag = "settings_categories",
                    )
                    SettingsMenuCard(
                        icon = Icons.Rounded.UploadFile,
                        iconTint = semantic.gold,
                        title = "Импорт старой базы",
                        subtitle = "Перенести историю из mmDB-backup.db",
                        onClick = onOpenImport,
                        testTag = "settings_import",
                    )
                    SettingsMenuCard(
                        icon = Icons.Rounded.TableChart,
                        iconTint = semantic.sync,
                        title = "Резервная копия",
                        subtitle = if (sheetsConnected) "Настроена · экспорт в Google Таблицу" else "Экспорт в свою Google Таблицу",
                        onClick = onOpenSheets,
                        testTag = "settings_sheets",
                    )
                    SettingsMenuCard(
                        icon = Icons.Rounded.NotificationsActive,
                        iconTint = semantic.warning,
                        title = "Отчёты и уведомления",
                        subtitle = if (activeReportsCount > 0) "Активных расписаний: $activeReportsCount" else "День, неделя, месяц, год или свой период",
                        onClick = onOpenReports,
                        testTag = "settings_reports",
                    )
                    SettingsMenuCard(
                        icon = Icons.Rounded.Fingerprint,
                        iconTint = semantic.gold,
                        title = "Безопасность и аккаунт",
                        subtitle = if (lockEnabled) "Вход защищён PIN/паролем" else "Настройте пароль и отпечаток пальца",
                        onClick = onOpenSecurity,
                        testTag = "settings_security",
                    )
                }
            }

            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, semantic.cardBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text("Валюта учёта", style = MaterialTheme.typography.titleMedium)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            CurrencyOption.entries.forEach { opt ->
                                FilterChip(
                                    selected = opt == currency,
                                    onClick = { onCurrencyChange(opt) },
                                    label = { Text("${opt.symbol} ${opt.code}") },
                                    modifier = Modifier.testTag("currency_${opt.code.lowercase()}"),
                                )
                            }
                        }
                    }
                }
            }

            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, semantic.cardBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text("Оформление", style = MaterialTheme.typography.titleMedium)
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            ThemeMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = mode == themeMode,
                                    onClick = { onThemeChange(mode) },
                                    label = {
                                        Text(
                                            text = mode.labelRu,
                                            maxLines = 1,
                                            softWrap = false,
                                            style = MaterialTheme.typography.labelSmall,
                                            textAlign = TextAlign.Center,
                                        )
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("theme_${mode.name.lowercase()}"),
                                )
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(84.dp)) }
        }
    }
}

@Composable
private fun SettingsMenuCard(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    testTag: String,
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, FinTrekColors.current.cardBorder),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(iconTint.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(22.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}
