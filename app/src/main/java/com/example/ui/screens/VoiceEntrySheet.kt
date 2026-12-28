package com.example.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.CategoryItem
import com.example.data.model.EntrySource
import com.example.data.model.ReportPeriod
import com.example.data.model.TransactionType
import com.example.ui.components.AudioWaveCanvas
import com.example.ui.components.FormatUtils
import com.example.ui.theme.FinTrekColors
import com.example.voice.QueryKind
import com.example.voice.RussianVoiceParser
import com.example.voice.VoiceInputManager
import com.example.voice.VoiceListenState
import com.example.voice.VoiceParseOutcome
import java.time.LocalDate

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoiceEntrySheet(
    categories: List<CategoryItem>,
    currencySymbol: String,
    onAnswerQuery: (ReportPeriod, QueryKind) -> String,
    onConfirmTransaction: (
        type: TransactionType,
        amount: Double,
        category: CategoryItem?,
        fallbackCategoryName: String,
        note: String,
        dateEpochDay: Long,
        source: EntrySource,
    ) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val voiceManager = remember { VoiceInputManager(context) }
    val listenState by voiceManager.state.collectAsStateWithLifecycle()

    var manualPhrase by remember { mutableStateOf("") }
    var parsedOutcome by remember { mutableStateOf<VoiceParseOutcome?>(null) }
    var queryReply by remember { mutableStateOf<String?>(null) }
    var permissionDeniedMsg by remember { mutableStateOf<String?>(null) }

    // Editable fields once parsed
    var editType by remember { mutableStateOf(TransactionType.EXPENSE) }
    var editAmount by remember { mutableStateOf("") }
    var editCatId by remember { mutableStateOf<String?>(null) }
    var editNote by remember { mutableStateOf("") }
    var editDateDay by remember { mutableLongStateOf(LocalDate.now().toEpochDay()) }
    var editError by remember { mutableStateOf<String?>(null) }

    fun applyParsedPhrase(phrase: String) {
        if (phrase.isBlank()) return
        val outcome = RussianVoiceParser.parse(phrase, categories)
        parsedOutcome = outcome
        editError = null
        when (outcome) {
            is VoiceParseOutcome.TransactionParsed -> {
                queryReply = null
                editType = outcome.type
                editAmount = if (outcome.amount % 1.0 == 0.0) outcome.amount.toLong().toString() else outcome.amount.toString()
                editCatId = outcome.matchedCategory?.id ?: categories.firstOrNull { it.txType == outcome.type }?.id
                editNote = outcome.note
                editDateDay = outcome.dateEpochDay
            }
            is VoiceParseOutcome.NeedsAmount -> {
                queryReply = null
                editType = outcome.type
                editAmount = ""
                editCatId = outcome.matchedCategory?.id ?: categories.firstOrNull { it.txType == outcome.type }?.id
                editNote = outcome.note
                editDateDay = outcome.dateEpochDay
            }
            is VoiceParseOutcome.QueryParsed -> {
                queryReply = onAnswerQuery(outcome.period, outcome.queryType)
            }
        }
    }

    LaunchedEffect(listenState) {
        val current = listenState
        if (current is VoiceListenState.Recognized) {
            manualPhrase = current.text
            applyParsedPhrase(current.text)
        }
    }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            permissionDeniedMsg = null
            voiceManager.startListening()
        } else {
            permissionDeniedMsg = "Для голосового ввода разрешите доступ к микрофону. Сейчас можно ввести фразу текстом."
        }
    }

    fun triggerMic() {
        if (listenState is VoiceListenState.Listening) {
            voiceManager.stopListening()
            return
        }
        val granted = ContextCompat.checkSelfPermission(
            context, Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (granted) {
            voiceManager.startListening()
        } else {
            micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    DisposableEffect(Unit) {
        onDispose { voiceManager.destroyRecognizer() }
    }

    val isListening = listenState is VoiceListenState.Listening
    val rms = (listenState as? VoiceListenState.Listening)?.rmsLevel ?: 0f
    val partial = (listenState as? VoiceListenState.Listening)?.partialText.orEmpty()
    val errorText = (listenState as? VoiceListenState.Error)?.message ?: permissionDeniedMsg

    val examplePhrases = listOf(
        "Потратил 450 на кофе",
        "Продукты ВкусВилл 1850 вчера",
        "Зарплата 95 тысяч",
        "Сколько потратил за месяц?",
    )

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
                text = "Голосовое управление",
                style = MaterialTheme.typography.headlineMedium,
            )
            Text(
                text = "Назовите сумму, раздел и дату — или спросите о балансе за период.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            // Audio visualizer + Mic button
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    AudioWaveCanvas(
                        rmsLevel = rms,
                        isListening = isListening,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp),
                    )

                    Text(
                        text = when {
                            isListening && partial.isNotBlank() -> partial
                            isListening -> "Слушаю… говорите по-русски"
                            listenState is VoiceListenState.Processing -> "Распознаю фразу…"
                            else -> "Нажмите на микрофон для записи"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (isListening) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    Surface(
                        shape = CircleShape,
                        color = if (isListening) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .size(64.dp)
                            .clip(CircleShape)
                            .clickable(onClick = ::triggerMic)
                            .testTag("voice_mic_button"),
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = if (isListening) Icons.Rounded.Stop else Icons.Rounded.Mic,
                                contentDescription = if (isListening) "Остановить запись" else "Начать запись",
                                tint = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.size(30.dp),
                            )
                        }
                    }
                }
            }

            if (errorText != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        text = errorText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.padding(12.dp),
                    )
                }
            }

            // Text fallback / manual command bar
            OutlinedTextField(
                value = manualPhrase,
                onValueChange = { manualPhrase = it },
                placeholder = { Text("Или введите фразу: «такси 420 вчера»") },
                trailingIcon = {
                    IconButton(
                        onClick = { applyParsedPhrase(manualPhrase) },
                        modifier = Modifier.testTag("voice_parse_text_button"),
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Send,
                            contentDescription = "Разобрать фразу",
                            tint = MaterialTheme.colorScheme.primary,
                        )
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("voice_text_input"),
            )

            // Example quick-tap chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                examplePhrases.forEach { sample ->
                    SuggestionChip(
                        onClick = {
                            manualPhrase = sample
                            applyParsedPhrase(sample)
                        },
                        label = { Text(sample, style = MaterialTheme.typography.labelSmall) },
                    )
                }
            }

            // Voice Query Response Card
            if (queryReply != null) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("voice_query_result"),
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(Icons.Rounded.AutoAwesome, null, tint = MaterialTheme.colorScheme.primary)
                        Text(
                            text = queryReply.orEmpty(),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
            }

            // Editable Parsed Transaction Confirmation Card
            if (parsedOutcome is VoiceParseOutcome.TransactionParsed || parsedOutcome is VoiceParseOutcome.NeedsAmount) {
                val filteredCats = categories.filter { it.txType == editType }
                val confidence = (parsedOutcome as? VoiceParseOutcome.TransactionParsed)?.confidence

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, FinTrekColors.current.cardBorder),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("voice_parsed_card"),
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
                                text = "Проверьте перед сохранением",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            )
                            if (confidence != null) {
                                Surface(
                                    shape = RoundedCornerShape(50),
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                ) {
                                    Text(
                                        text = "${(confidence * 100).toInt()}%",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    )
                                }
                            }
                        }

                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            TransactionType.entries.forEachIndexed { idx, t ->
                                SegmentedButton(
                                    selected = editType == t,
                                    onClick = {
                                        editType = t
                                        editCatId = categories.firstOrNull { it.txType == t }?.id
                                    },
                                    shape = SegmentedButtonDefaults.itemShape(idx, TransactionType.entries.size),
                                ) {
                                    Text(t.labelRu)
                                }
                            }
                        }

                        OutlinedTextField(
                            value = editAmount,
                            onValueChange = {
                                editAmount = it.replace(",", ".")
                                editError = null
                            },
                            label = { Text("Сумма ($currencySymbol)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            isError = editError != null,
                            supportingText = editError?.let { { Text(it) } },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth(),
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            filteredCats.forEach { cat ->
                                val chosen = editCatId == cat.id
                                FilterChip(
                                    selected = chosen,
                                    onClick = { editCatId = cat.id },
                                    label = { Text(cat.name) },
                                    leadingIcon = if (chosen) {
                                        { Icon(Icons.Rounded.Check, null, Modifier.size(15.dp)) }
                                    } else null,
                                )
                            }
                        }

                        OutlinedTextField(
                            value = editNote,
                            onValueChange = { editNote = it.take(300) },
                            label = { Text("Комментарий · ${FormatUtils.dateLabel(editDateDay)}") },
                            singleLine = true,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth(),
                        )

                        Button(
                            onClick = {
                                val parsed = editAmount.trim().replace(" ", "").toDoubleOrNull()
                                if (parsed == null || parsed <= 0.0) {
                                    editError = "Укажите сумму больше 0"
                                    return@Button
                                }
                                val chosenCat = filteredCats.firstOrNull { it.id == editCatId }
                                val fallbackName = (parsedOutcome as? VoiceParseOutcome.TransactionParsed)?.suggestedCategoryName
                                    ?: if (editType == TransactionType.INCOME) "Прочие доходы" else "Другое"
                                onConfirmTransaction(
                                    editType,
                                    parsed,
                                    chosenCat,
                                    fallbackName,
                                    editNote.trim(),
                                    editDateDay,
                                    EntrySource.VOICE,
                                )
                                onDismiss()
                            },
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(vertical = 14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("voice_confirm_save_button"),
                        ) {
                            Text("Добавить запись")
                        }
                    }
                }
            }
        }
    }
}
