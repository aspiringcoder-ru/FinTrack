package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.security.AppLockManager
import com.example.security.LockMode
import com.example.security.LockSettings
import com.example.ui.theme.FinTrekColors

@Composable
fun SecuritySettingsScreen(
    lockManager: AppLockManager,
    userEmail: String?,
    onLockSettingsChanged: (LockSettings) -> Unit,
    onSignOut: () -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    BackHandler(onBack = onBack)

    var settings by remember { mutableStateOf(lockManager.loadSettings()) }
    val biometricsAvailable = remember { lockManager.canUseBiometrics() }
    var showSecretDialog by remember { mutableStateOf(false) }

    fun refresh() {
        val next = lockManager.loadSettings()
        settings = next
        onLockSettingsChanged(next)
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
                IconButton(onClick = onBack, modifier = Modifier.testTag("security_back")) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Назад")
                }
                Text("Безопасность и аккаунт", style = MaterialTheme.typography.headlineMedium)
            }

            LazyColumn(
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.weight(1f),
            ) {
                item {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, FinTrekColors.current.cardBorder),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(Icons.Rounded.Lock, null, tint = MaterialTheme.colorScheme.primary)
                                    Column {
                                        Text("Блокировка при входе", style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            text = if (settings.enabled) settings.mode.labelRu else "Выключена",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                Switch(
                                    checked = settings.enabled,
                                    onCheckedChange = { enable ->
                                        if (enable && !settings.hasSecret) {
                                            showSecretDialog = true
                                        } else {
                                            lockManager.setEnabled(enable)
                                            refresh()
                                        }
                                    },
                                    modifier = Modifier.testTag("security_lock_switch"),
                                )
                            }

                            Button(
                                onClick = { showSecretDialog = true },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("security_set_secret_button"),
                            ) {
                                Text(if (settings.hasSecret) "Изменить PIN / пароль" else "Установить PIN или пароль")
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Icon(Icons.Rounded.Fingerprint, null, tint = MaterialTheme.colorScheme.primary)
                                    Column {
                                        Text("Вход по отпечатку пальца", style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            text = if (biometricsAvailable) "Используется системная биометрия"
                                            else "Датчик недоступен на этом устройстве",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                Switch(
                                    checked = settings.biometricEnabled,
                                    enabled = settings.enabled && biometricsAvailable,
                                    onCheckedChange = {
                                        lockManager.setBiometricEnabled(it)
                                        refresh()
                                    },
                                )
                            }
                        }
                    }
                }

                item {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, FinTrekColors.current.cardBorder),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text("Автоблокировка в фоне", style = MaterialTheme.typography.titleMedium)
                            val options = listOf(0 to "Сразу", 30 to "30 сек", 60 to "1 мин", 300 to "5 мин")
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                options.chunked(2).forEach { rowOptions ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        rowOptions.forEach { (sec, label) ->
                                            FilterChip(
                                                selected = settings.lockTimeoutSeconds == sec,
                                                onClick = {
                                                    lockManager.setLockTimeout(sec)
                                                    refresh()
                                                },
                                                label = { Text(label, maxLines = 1, softWrap = false) },
                                                modifier = Modifier.weight(1f),
                                            )
                                        }
                                        if (rowOptions.size == 1) {
                                            Spacer(modifier = Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (settings.hasSecret) {
                    item {
                        OutlinedButton(
                            onClick = {
                                lockManager.clearLock()
                                refresh()
                            },
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("Сбросить PIN и пароль")
                        }
                    }
                }

                item {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, FinTrekColors.current.cardBorder),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text("Аккаунт Google", style = MaterialTheme.typography.titleMedium)
                            Text(
                                text = userEmail ?: "Вход выполнен",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            OutlinedButton(
                                onClick = onSignOut,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("sign_out_button"),
                            ) {
                                Icon(Icons.AutoMirrored.Rounded.Logout, null, Modifier.size(18.dp))
                                Spacer(modifier = Modifier.size(8.dp))
                                Text("Выйти из аккаунта")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSecretDialog) {
        SetupSecretDialog(
            initialMode = settings.mode,
            onDismiss = { showSecretDialog = false },
            onConfirm = { mode, secret ->
                lockManager.saveSecret(secret, mode)
                showSecretDialog = false
                refresh()
            },
        )
    }
}

@Composable
private fun SetupSecretDialog(
    initialMode: LockMode,
    onDismiss: () -> Unit,
    onConfirm: (LockMode, String) -> Unit,
) {
    var mode by remember { mutableStateOf(initialMode) }
    var secret by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Настройка защиты") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    LockMode.entries.forEachIndexed { idx, m ->
                        SegmentedButton(
                            selected = mode == m,
                            onClick = {
                                mode = m
                                secret = ""
                                confirm = ""
                                error = null
                            },
                            shape = SegmentedButtonDefaults.itemShape(idx, LockMode.entries.size),
                        ) {
                            Text(if (m == LockMode.PIN) "PIN" else "Пароль")
                        }
                    }
                }
                OutlinedTextField(
                    value = secret,
                    onValueChange = {
                        secret = if (mode == LockMode.PIN) it.filter { ch -> ch.isDigit() }.take(4) else it.take(32)
                        error = null
                    },
                    label = { Text(if (mode == LockMode.PIN) "4 цифры" else "Пароль (мин. 4 символа)") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = if (mode == LockMode.PIN) KeyboardType.NumberPassword else KeyboardType.Password
                    ),
                    singleLine = true,
                )
                OutlinedTextField(
                    value = confirm,
                    onValueChange = {
                        confirm = if (mode == LockMode.PIN) it.filter { ch -> ch.isDigit() }.take(4) else it.take(32)
                        error = null
                    },
                    label = { Text("Повторите") },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = if (mode == LockMode.PIN) KeyboardType.NumberPassword else KeyboardType.Password
                    ),
                    singleLine = true,
                )
                if (error != null) {
                    Text(error.orEmpty(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val validLen = if (mode == LockMode.PIN) secret.length == 4 else secret.length >= 4
                    when {
                        !validLen -> error = if (mode == LockMode.PIN) "Введите ровно 4 цифры" else "Минимум 4 символа"
                        secret != confirm -> error = "Значения не совпадают"
                        else -> onConfirm(mode, secret)
                    }
                }
            ) { Text("Сохранить") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
        },
    )
}
