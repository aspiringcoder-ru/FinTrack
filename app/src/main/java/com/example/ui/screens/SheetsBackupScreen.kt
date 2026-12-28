package com.example.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.sheets.GoogleSheetsBackupScript
import com.example.ui.theme.FinTrekColors

@Composable
fun SheetsBackupScreen(
    backupUrl: String,
    autoSync: Boolean,
    isSyncing: Boolean,
    lastSummary: String?,
    syncError: String?,
    onSaveSettings: (String, Boolean) -> Unit,
    onRunBackup: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val semantic = FinTrekColors.current
    var urlInput by remember(backupUrl) { mutableStateOf(backupUrl) }
    var autoSyncInput by remember(autoSync) { mutableStateOf(autoSync) }
    val scriptUrl = urlInput.trim().startsWith("https://script.google.com/")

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
                IconButton(onClick = onBack, modifier = Modifier.testTag("backup_back")) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Назад")
                }
                Text("Резервная копия", style = MaterialTheme.typography.headlineMedium)
            }

            LazyColumn(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.weight(1f),
            ) {
                item {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, semantic.cardBorder),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text("Куда сохранять", style = MaterialTheme.typography.titleLarge)
                            Text(
                                text = "Приложение будет отправлять резервную копию операций и категорий в вашу Google Таблицу. Для этого таблица должна быть привязана к веб-приложению Apps Script.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                item {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, semantic.cardBorder),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text("Настройка Google Таблицы", style = MaterialTheme.typography.titleLarge)
                            Text("1. Создайте пустую Google Таблицу.", style = MaterialTheme.typography.bodyMedium)
                            Text("2. Откройте Расширения → Apps Script.", style = MaterialTheme.typography.bodyMedium)
                            Text("3. Вставьте скрипт ниже и сохраните проект.", style = MaterialTheme.typography.bodyMedium)
                            Text("4. Нажмите Развернуть → Новое развёртывание → Веб-приложение.", style = MaterialTheme.typography.bodyMedium)
                            Text("5. Запуск от имени: Я. Доступ: У всех, у кого есть ссылка. Нажмите Развернуть.", style = MaterialTheme.typography.bodyMedium)
                            Text("6. Скопируйте URL вида https://script.google.com/macros/s/.../exec и вставьте его ниже.", style = MaterialTheme.typography.bodyMedium)
                            OutlinedButton(
                                onClick = {
                                    clipboard.setText(AnnotatedString(GoogleSheetsBackupScript.code))
                                    Toast.makeText(context, "Скрипт скопирован", Toast.LENGTH_SHORT).show()
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("backup_copy_script_button"),
                            ) {
                                Icon(Icons.Rounded.ContentCopy, null, Modifier.size(16.dp))
                                Spacer(modifier = Modifier.size(8.dp))
                                Text("Скопировать скрипт")
                            }
                        }
                    }
                }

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
                            Text("Подключение", style = MaterialTheme.typography.titleLarge)
                            OutlinedTextField(
                                value = urlInput,
                                onValueChange = { urlInput = it },
                                label = { Text("Ссылка веб-приложения Apps Script") },
                                placeholder = { Text("https://script.google.com/macros/s/.../exec") },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("backup_url_input"),
                            )
                            Text(
                                text = "Нужна ссылка на веб-приложение Apps Script, а не ссылка на саму таблицу.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            if (urlInput.isNotBlank() && !scriptUrl) {
                                Text(
                                    text = "Сейчас это не похоже на ссылку Apps Script. Нужна ссылка вида https://script.google.com/macros/s/.../exec.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error,
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Автосохранение", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = "Отправлять резервную копию после изменений",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Switch(
                                    checked = autoSyncInput,
                                    onCheckedChange = {
                                        autoSyncInput = it
                                        onSaveSettings(urlInput.trim(), it)
                                    },
                                    modifier = Modifier.testTag("backup_auto_sync"),
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                OutlinedButton(
                                    onClick = { onSaveSettings(urlInput.trim(), autoSyncInput) },
                                    shape = RoundedCornerShape(14.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("backup_save_button"),
                                ) {
                                    Text("Сохранить", maxLines = 1, softWrap = false)
                                }
                                Button(
                                    onClick = { onRunBackup(urlInput.trim()) },
                                    enabled = !isSyncing && scriptUrl,
                                    shape = RoundedCornerShape(14.dp),
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("backup_run_button"),
                                ) {
                                    if (isSyncing) {
                                        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
                                    } else {
                                        Icon(Icons.Rounded.CloudUpload, null, Modifier.size(16.dp))
                                    }
                                    Spacer(modifier = Modifier.size(4.dp))
                                    Text("Отправить", maxLines = 1, softWrap = false)
                                }
                            }
                        }
                    }
                }

                val displayError = syncError
                if (!displayError.isNullOrBlank()) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = displayError,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                modifier = Modifier.padding(14.dp),
                            )
                        }
                    }
                }

                if (!lastSummary.isNullOrBlank()) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        tint = semantic.income,
                                        modifier = Modifier.size(16.dp),
                                    )
                                    Text("Последняя отправка", style = MaterialTheme.typography.labelLarge)
                                }
                                Text(lastSummary, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }

                item { Spacer(modifier = Modifier.height(80.dp)) }
            }
        }
    }
}
