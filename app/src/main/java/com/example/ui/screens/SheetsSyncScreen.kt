package com.example.ui.screens

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.rounded.AddCircleOutline
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.TableChart
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.ConflictStrategy
import com.example.data.model.SyncConfig
import com.example.data.sheets.GoogleSheetsAuthHelper
import com.example.data.sheets.SheetsAuthOutcome
import com.example.data.sheets.SyncDirection
import com.example.data.sheets.SyncReport
import com.example.ui.auth.findActivity
import com.example.ui.theme.FinTrekColors
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun SheetsSyncScreen(
    syncConfig: SyncConfig?,
    accessToken: String?,
    isSyncing: Boolean,
    lastReport: SyncReport?,
    syncError: String?,
    pendingCount: Int,
    onTokenObtained: (String?) -> Unit,
    onSaveSettings: (String, String, String, Boolean, ConflictStrategy) -> Unit,
    onCreateSpreadsheet: (String, String) -> Unit,
    onRunSync: (SyncDirection, String, String, ConflictStrategy) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val semantic = FinTrekColors.current

    var spreadsheetIdInput by remember(syncConfig?.spreadsheetId) {
        mutableStateOf(syncConfig?.spreadsheetId.orEmpty())
    }
    var tabNameInput by remember(syncConfig?.sheetTabName) {
        mutableStateOf(syncConfig?.sheetTabName.orEmpty().ifBlank { "Операции" })
    }
    var autoSync by remember(syncConfig?.autoSync) {
        mutableStateOf(syncConfig?.autoSync ?: false)
    }
    var conflictStrategy by remember(syncConfig?.conflictStrategy) {
        mutableStateOf(syncConfig?.strategy ?: ConflictStrategy.LATEST_WINS)
    }
    var authError by remember { mutableStateOf<String?>(null) }

    val authLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            when (val outcome = GoogleSheetsAuthHelper.extractTokenFromIntent(context, result.data)) {
                is SheetsAuthOutcome.Authorized -> {
                    authError = null
                    onTokenObtained(outcome.accessToken)
                }
                is SheetsAuthOutcome.Error -> authError = outcome.message
                is SheetsAuthOutcome.NeedsResolution -> Unit
            }
        } else {
            authError = "Авторизация Google Sheets отменена."
        }
    }

    fun requestAccess() {
        val activity = context.findActivity() ?: run {
            authError = "Не удалось открыть окно разрешения Google."
            return
        }
        scope.launch {
            authError = null
            when (val outcome = GoogleSheetsAuthHelper.requestSheetsAccess(activity)) {
                is SheetsAuthOutcome.Authorized -> onTokenObtained(outcome.accessToken)
                is SheetsAuthOutcome.NeedsResolution -> {
                    authLauncher.launch(IntentSenderRequest.Builder(outcome.pendingIntent).build())
                }
                is SheetsAuthOutcome.Error -> authError = outcome.message
            }
        }
    }

    val isAuthorized = !accessToken.isNullOrBlank()
    val dateFmt = remember { SimpleDateFormat("dd.MM.yyyy HH:mm", Locale("ru")) }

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
                IconButton(onClick = onBack, modifier = Modifier.testTag("sheets_back")) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Назад")
                }
                Text("Google Таблицы", style = MaterialTheme.typography.headlineMedium)
            }

            LazyColumn(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.weight(1f),
            ) {
                // Auth status card
                item {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = if (isAuthorized) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                        else MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, if (isAuthorized) MaterialTheme.colorScheme.primary else semantic.cardBorder),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(44.dp)
                                        .clip(RoundedCornerShape(14.dp))
                                        .background(if (isAuthorized) semantic.income.copy(alpha = 0.16f) else semantic.sync.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        imageVector = if (isAuthorized) Icons.Rounded.CheckCircle else Icons.Rounded.TableChart,
                                        contentDescription = null,
                                        tint = if (isAuthorized) semantic.income else semantic.sync,
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (isAuthorized) "Google Sheets API подключён" else "Подключите Google Таблицы",
                                        style = MaterialTheme.typography.titleMedium,
                                    )
                                    Text(
                                        text = if (isAuthorized) "Готово к двухстороннему обмену · ждут: $pendingCount"
                                        else "Запрашивается только разрешение на работу с таблицами",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }

                            Button(
                                onClick = ::requestAccess,
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isAuthorized) semantic.income else semantic.sync,
                                ),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("sheets_authorize_button"),
                            ) {
                                Icon(Icons.Rounded.Link, null, Modifier.size(18.dp))
                                Spacer(modifier = Modifier.size(8.dp))
                                Text(if (isAuthorized) "Обновить доступ Google" else "Подключить Google")
                            }
                        }
                    }
                }

                // Error banner
                val displayError = authError ?: syncError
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

                // Spreadsheet link & create card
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
                            Text("Параметры таблицы", style = MaterialTheme.typography.titleLarge)

                            if (!syncConfig?.spreadsheetTitle.isNullOrBlank()) {
                                Text(
                                    text = "Текущая таблица: ${syncConfig?.spreadsheetTitle}",
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }

                            OutlinedTextField(
                                value = spreadsheetIdInput,
                                onValueChange = { spreadsheetIdInput = it },
                                label = { Text("Ссылка или ID Google Таблицы") },
                                placeholder = { Text("https://docs.google.com/spreadsheets/d/...") },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("sheets_id_input"),
                            )

                            OutlinedTextField(
                                value = tabNameInput,
                                onValueChange = { tabNameInput = it.take(60) },
                                label = { Text("Имя листа операций") },
                                singleLine = true,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("sheets_tab_input"),
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        onSaveSettings(
                                            spreadsheetIdInput,
                                            syncConfig?.spreadsheetTitle.orEmpty(),
                                            tabNameInput,
                                            autoSync,
                                            conflictStrategy,
                                        )
                                    },
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text("Сохранить")
                                }
                                Button(
                                    onClick = {
                                        onCreateSpreadsheet("FinTrack — Учёт финансов", tabNameInput)
                                    },
                                    enabled = isAuthorized && !isSyncing,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("sheets_create_new_button"),
                                ) {
                                    Icon(Icons.Rounded.AddCircleOutline, null, Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.size(6.dp))
                                    Text("Создать новую")
                                }
                            }
                        }
                    }
                }

                // Bidirectional Sync Actions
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
                                Text("Синхронизация", style = MaterialTheme.typography.titleLarge)
                                if (isSyncing) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                            }

                            Button(
                                onClick = {
                                    onRunSync(SyncDirection.BIDIRECTIONAL, spreadsheetIdInput, tabNameInput, conflictStrategy)
                                },
                                enabled = isAuthorized && !isSyncing && spreadsheetIdInput.isNotBlank(),
                                shape = RoundedCornerShape(14.dp),
                                contentPadding = PaddingValues(vertical = 14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("sheets_sync_bidirectional"),
                            ) {
                                Icon(Icons.Rounded.Sync, null, Modifier.size(18.dp))
                                Spacer(modifier = Modifier.size(8.dp))
                                Text("Двухсторонняя синхронизация")
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        onRunSync(SyncDirection.PUSH, spreadsheetIdInput, tabNameInput, conflictStrategy)
                                    },
                                    enabled = isAuthorized && !isSyncing && spreadsheetIdInput.isNotBlank(),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("sheets_sync_push"),
                                ) {
                                    Icon(Icons.Rounded.CloudUpload, null, Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.size(6.dp))
                                    Text("Отправить")
                                }
                                OutlinedButton(
                                    onClick = {
                                        onRunSync(SyncDirection.PULL, spreadsheetIdInput, tabNameInput, conflictStrategy)
                                    },
                                    enabled = isAuthorized && !isSyncing && spreadsheetIdInput.isNotBlank(),
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("sheets_sync_pull"),
                                ) {
                                    Icon(Icons.Rounded.CloudDownload, null, Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.size(6.dp))
                                    Text("Загрузить")
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Автосинхронизация", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = "Отправлять изменения при добавлении операций",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Switch(
                                    checked = autoSync,
                                    onCheckedChange = {
                                        autoSync = it
                                        onSaveSettings(
                                            spreadsheetIdInput,
                                            syncConfig?.spreadsheetTitle.orEmpty(),
                                            tabNameInput,
                                            it,
                                            conflictStrategy,
                                        )
                                    },
                                )
                            }
                        }
                    }
                }

                // Conflict resolution strategy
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
                            Text("Разрешение конфликтов", style = MaterialTheme.typography.titleMedium)
                            ConflictStrategy.entries.forEach { st ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable {
                                            conflictStrategy = st
                                            onSaveSettings(
                                                spreadsheetIdInput,
                                                syncConfig?.spreadsheetTitle.orEmpty(),
                                                tabNameInput,
                                                autoSync,
                                                st,
                                            )
                                        }
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    RadioButton(selected = conflictStrategy == st, onClick = { conflictStrategy = st })
                                    Column {
                                        Text(st.labelRu, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
                                        Text(st.descriptionRu, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                        }
                    }
                }

                // Last sync status
                val summaryText = lastReport?.summaryText ?: syncConfig?.lastSyncSummary.orEmpty()
                val lastTs = syncConfig?.lastSyncEpochMs ?: 0L
                if (summaryText.isNotBlank() || lastTs > 0L) {
                    item {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text("Последняя синхронизация", style = MaterialTheme.typography.labelLarge)
                                if (lastTs > 0L) {
                                    Text(
                                        text = dateFmt.format(Date(lastTs)),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                if (summaryText.isNotBlank()) {
                                    Text(summaryText, style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                    }
                }

                item { Spacer(modifier = Modifier.height(80.dp)) }
            }
        }
    }
}
