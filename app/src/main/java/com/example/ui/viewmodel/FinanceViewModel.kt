package com.example.ui.viewmodel

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.firebase.FinanceRepository
import com.example.data.importer.LegacyImportTransaction
import com.example.data.importer.LegacyMmDbImporter
import com.example.data.model.CategoryCatalog
import com.example.data.model.CategoryItem
import com.example.data.model.CategoryPreset
import com.example.data.model.ConflictStrategy
import com.example.data.model.CurrencyOption
import com.example.data.model.DashboardPeriod
import com.example.data.model.EntrySource
import com.example.data.model.ReportPeriod
import com.example.data.model.ReportSchedule
import com.example.data.model.SyncConfig
import com.example.data.model.SyncStatus
import com.example.data.model.ThemeMode
import com.example.data.model.TransactionItem
import com.example.data.model.TransactionType
import com.example.data.model.UserProfile
import com.example.data.sheets.BackupReport
import com.example.data.sheets.GoogleSheetsBackupEngine
import com.example.data.sheets.GoogleSheetsSyncEngine
import com.example.data.sheets.SyncDirection
import com.example.data.sheets.SyncReport
import com.example.notifications.ReportNotificationManager
import com.example.security.DashboardPeriodStore
import com.example.voice.QueryKind
import com.example.voice.RussianVoiceParser
import com.example.voice.VoiceParseOutcome
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

data class DateRangeDays(
    val startDay: Long,
    val endDay: Long,
)

data class PivotCategoryRow(
    val categoryName: String,
    val categoryColorHex: String,
    val iconKey: String,
    val income: Double,
    val expense: Double,
    val net: Double,
    val count: Int,
    val sharePercent: Float,
    val budget: Double,
)

data class PivotPeriodRow(
    val label: String,
    val sortKey: Long,
    val income: Double,
    val expense: Double,
    val net: Double,
    val count: Int,
)

data class PivotMatrixData(
    val columnLabels: List<String>,
    val rows: List<PivotMatrixRow>,
    val columnTotals: List<Double>,
    val grandTotal: Double,
)

data class PivotMatrixRow(
    val categoryName: String,
    val type: TransactionType,
    val values: List<Double>,
    val rowTotal: Double,
)

data class PeriodSummary(
    val income: Double = 0.0,
    val expense: Double = 0.0,
    val balance: Double = 0.0,
    val totalCount: Int = 0,
    val topExpenses: List<PivotCategoryRow> = emptyList(),
    val pendingSyncCount: Int = 0,
)

class FinanceViewModel(
    private val repository: FinanceRepository,
    private val syncEngine: GoogleSheetsSyncEngine,
    private val backupEngine: GoogleSheetsBackupEngine,
    private val dashboardPeriodStore: DashboardPeriodStore,
    private val currentUserId: String,
    private val initialDisplayName: String?,
) : ViewModel() {

    private val _events = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val events: SharedFlow<String> = _events.asSharedFlow()

    private val _selectedPeriod = MutableStateFlow(ReportPeriod.MONTH)
    val selectedPeriod: StateFlow<ReportPeriod> = _selectedPeriod.asStateFlow()

    private val _dashboardPeriod = MutableStateFlow(dashboardPeriodStore.load())
    val dashboardPeriod: StateFlow<DashboardPeriod> = _dashboardPeriod.asStateFlow()

    private val _customRange = MutableStateFlow(
        DateRangeDays(
            startDay = LocalDate.now().minusDays(29).toEpochDay(),
            endDay = LocalDate.now().toEpochDay(),
        )
    )
    val customRange: StateFlow<DateRangeDays> = _customRange.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private val _lastSyncReport = MutableStateFlow<SyncReport?>(null)
    val lastSyncReport: StateFlow<SyncReport?> = _lastSyncReport.asStateFlow()

    private val _lastBackupReport = MutableStateFlow<BackupReport?>(null)
    val lastBackupReport: StateFlow<BackupReport?> = _lastBackupReport.asStateFlow()

    private val _isImporting = MutableStateFlow(false)
    val isImporting: StateFlow<Boolean> = _isImporting.asStateFlow()

    private val _importSummary = MutableStateFlow<String?>(null)
    val importSummary: StateFlow<String?> = _importSummary.asStateFlow()

    private val _importError = MutableStateFlow<String?>(null)
    val importError: StateFlow<String?> = _importError.asStateFlow()

    private val _syncError = MutableStateFlow<String?>(null)
    val syncError: StateFlow<String?> = _syncError.asStateFlow()

    // In-memory only Google Sheets OAuth token (never stored in Firestore or logs)
    private val _sheetsAccessToken = MutableStateFlow<String?>(null)
    val sheetsAccessToken: StateFlow<String?> = _sheetsAccessToken.asStateFlow()

    val profileState: StateFlow<UiState<UserProfile?>> = repository.observeProfile(currentUserId)
        .map<UserProfile?, UiState<UserProfile?>> { UiState.Success(it) }
        .catch { error -> handleStreamError(error, "profile") { emit(UiState.Error(it)) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val categoriesState: StateFlow<UiState<List<CategoryItem>>> = repository.observeCategories(currentUserId)
        .map<List<CategoryItem>, UiState<List<CategoryItem>>> { UiState.Success(it) }
        .catch { error -> handleStreamError(error, "categories") { emit(UiState.Error(it)) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val transactionsState: StateFlow<UiState<List<TransactionItem>>> = repository.observeTransactions(currentUserId)
        .map<List<TransactionItem>, UiState<List<TransactionItem>>> { UiState.Success(it) }
        .catch { error -> handleStreamError(error, "transactions") { emit(UiState.Error(it)) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val reportsState: StateFlow<UiState<List<ReportSchedule>>> = repository.observeReportSchedules(currentUserId)
        .map<List<ReportSchedule>, UiState<List<ReportSchedule>>> { UiState.Success(it) }
        .catch { error -> handleStreamError(error, "reports") { emit(UiState.Error(it)) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val syncConfigState: StateFlow<UiState<SyncConfig?>> = repository.observeSyncConfig(currentUserId)
        .map<SyncConfig?, UiState<SyncConfig?>> { UiState.Success(it) }
        .catch { error -> handleStreamError(error, "syncConfig") { emit(UiState.Error(it)) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), UiState.Loading)

    val currency: StateFlow<CurrencyOption> = profileState
        .map { state ->
            val code = (state as? UiState.Success)?.data?.currencyCode
            CurrencyOption.fromCode(code)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), CurrencyOption.RUB)

    val themeMode: StateFlow<ThemeMode> = profileState
        .map { state ->
            val raw = (state as? UiState.Success)?.data?.themeMode
            ThemeMode.safeValueOf(raw)
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), ThemeMode.SYSTEM)

    val activeTransactions: StateFlow<List<TransactionItem>> = transactionsState
        .map { state -> (state as? UiState.Success)?.data?.filter { !it.deletedFlag }.orEmpty() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val currentCategories: StateFlow<List<CategoryItem>> = categoriesState
        .map { state -> (state as? UiState.Success)?.data.orEmpty() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val filteredTransactions: StateFlow<List<TransactionItem>> = combine(
        activeTransactions,
        _selectedPeriod,
        _customRange,
    ) { list, period, custom ->
        val range = resolveDateRange(period, custom)
        list.filter { it.dateEpochDay in range.startDay..range.endDay }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), emptyList())

    val periodSummary: StateFlow<PeriodSummary> = combine(
        filteredTransactions,
        currentCategories,
        activeTransactions,
    ) { periodList, categories, allActive ->
        val income = periodList.filter { it.txType == TransactionType.INCOME }.sumOf { it.amount }
        val expense = periodList.filter { it.txType == TransactionType.EXPENSE }.sumOf { it.amount }
        val pending = allActive.count { it.status == SyncStatus.PENDING }
        val catRows = buildCategoryPivot(periodList, categories)
        PeriodSummary(
            income = income,
            expense = expense,
            balance = income - expense,
            totalCount = periodList.size,
            topExpenses = catRows.filter { it.expense > 0.0 }.sortedByDescending { it.expense },
            pendingSyncCount = pending,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), PeriodSummary())

    val dashboardSummary: StateFlow<PeriodSummary> = combine(
        activeTransactions,
        currentCategories,
        _dashboardPeriod,
    ) { allActive, categories, selectedDashboardPeriod ->
        val scoped = if (selectedDashboardPeriod == DashboardPeriod.ALL) {
            allActive
        } else {
            val reportPeriod = when (selectedDashboardPeriod) {
                DashboardPeriod.DAY -> ReportPeriod.DAY
                DashboardPeriod.WEEK -> ReportPeriod.WEEK
                DashboardPeriod.MONTH -> ReportPeriod.MONTH
                DashboardPeriod.YEAR -> ReportPeriod.YEAR
                DashboardPeriod.ALL -> ReportPeriod.MONTH
            }
            val range = resolveDateRange(reportPeriod)
            allActive.filter { it.dateEpochDay in range.startDay..range.endDay }
        }
        val income = scoped.filter { it.txType == TransactionType.INCOME }.sumOf { it.amount }
        val expense = scoped.filter { it.txType == TransactionType.EXPENSE }.sumOf { it.amount }
        val pending = allActive.count { it.status == SyncStatus.PENDING }
        val catRows = buildCategoryPivot(scoped, categories)
        PeriodSummary(
            income = income,
            expense = expense,
            balance = income - expense,
            totalCount = scoped.size,
            topExpenses = catRows.filter { it.expense > 0.0 }.sortedByDescending { it.expense },
            pendingSyncCount = pending,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), PeriodSummary())

    val allTimeBalance: StateFlow<Double> = activeTransactions
        .map { list ->
            val inc = list.filter { it.txType == TransactionType.INCOME }.sumOf { it.amount }
            val exp = list.filter { it.txType == TransactionType.EXPENSE }.sumOf { it.amount }
            inc - exp
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS), 0.0)

    init {
        viewModelScope.launch {
            repository.ensureDefaults(currentUserId, initialDisplayName)
        }
    }

    private suspend inline fun handleStreamError(
        error: Throwable,
        streamName: String,
        onEmit: (String) -> Unit,
    ) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val root = firestoreError ?: error
        Log.w(TAG, "Error observing $streamName", root)
        onEmit(root.localizedMessage ?: "Ошибка загрузки данных ($streamName)")
    }

    fun selectPeriod(period: ReportPeriod) {
        _selectedPeriod.value = period
    }

    fun selectDashboardPeriod(period: DashboardPeriod) {
        _dashboardPeriod.value = period
        dashboardPeriodStore.save(period)
    }

    fun setCustomDateRange(startDay: Long, endDay: Long) {
        val s = minOf(startDay, endDay)
        val e = maxOf(startDay, endDay)
        _customRange.value = DateRangeDays(s, e)
        _selectedPeriod.value = ReportPeriod.CUSTOM
    }

    fun resolveDateRange(period: ReportPeriod, custom: DateRangeDays = _customRange.value): DateRangeDays {
        val today = LocalDate.now()
        return when (period) {
            ReportPeriod.DAY -> DateRangeDays(today.toEpochDay(), today.toEpochDay())
            ReportPeriod.WEEK -> DateRangeDays(
                today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).toEpochDay(),
                today.toEpochDay(),
            )
            ReportPeriod.MONTH -> DateRangeDays(
                today.withDayOfMonth(1).toEpochDay(),
                today.toEpochDay(),
            )
            ReportPeriod.YEAR -> DateRangeDays(
                today.withDayOfYear(1).toEpochDay(),
                today.toEpochDay(),
            )
            ReportPeriod.CUSTOM -> custom
        }
    }

    // --- Pivot Computations ---

    fun buildCategoryPivot(
        transactions: List<TransactionItem>,
        categories: List<CategoryItem>,
    ): List<PivotCategoryRow> {
        val catLookup = categories.associateBy { it.name.lowercase() }
        val totalExpense = transactions.filter { it.txType == TransactionType.EXPENSE }.sumOf { it.amount }
        val totalIncome = transactions.filter { it.txType == TransactionType.INCOME }.sumOf { it.amount }
        return transactions.groupBy { it.categoryName }
            .map { (name, items) ->
                val cat = catLookup[name.lowercase()]
                val inc = items.filter { it.txType == TransactionType.INCOME }.sumOf { it.amount }
                val exp = items.filter { it.txType == TransactionType.EXPENSE }.sumOf { it.amount }
                val share = when {
                    exp > 0 && totalExpense > 0 -> (exp / totalExpense).toFloat()
                    inc > 0 && totalIncome > 0 -> (inc / totalIncome).toFloat()
                    else -> 0f
                }
                PivotCategoryRow(
                    categoryName = name,
                    categoryColorHex = cat?.colorHex ?: "#0F6B4F",
                    iconKey = cat?.iconKey ?: if (inc > exp) "payments" else "shopping_cart",
                    income = inc,
                    expense = exp,
                    net = inc - exp,
                    count = items.size,
                    sharePercent = share,
                    budget = cat?.monthlyBudget ?: 0.0,
                )
            }
            .sortedByDescending { maxOf(it.expense, it.income) }
    }

    fun buildDailyPivot(transactions: List<TransactionItem>): List<PivotPeriodRow> {
        val fmt = DateTimeFormatter.ofPattern("dd MMM", Locale("ru"))
        return transactions.groupBy { it.dateEpochDay }
            .entries
            .sortedByDescending { it.key }
            .map { (day, items) ->
                val inc = items.filter { it.txType == TransactionType.INCOME }.sumOf { it.amount }
                val exp = items.filter { it.txType == TransactionType.EXPENSE }.sumOf { it.amount }
                PivotPeriodRow(
                    label = LocalDate.ofEpochDay(day).format(fmt),
                    sortKey = day,
                    income = inc,
                    expense = exp,
                    net = inc - exp,
                    count = items.size,
                )
            }
    }

    fun buildMonthlyPivot(transactions: List<TransactionItem>): List<PivotPeriodRow> {
        val fmt = DateTimeFormatter.ofPattern("LLLL yyyy", Locale("ru"))
        return transactions.groupBy {
            val d = LocalDate.ofEpochDay(it.dateEpochDay)
            d.year * 100L + d.monthValue
        }
            .entries
            .sortedByDescending { it.key }
            .map { (ym, items) ->
                val sampleDate = LocalDate.ofEpochDay(items.first().dateEpochDay)
                val inc = items.filter { it.txType == TransactionType.INCOME }.sumOf { it.amount }
                val exp = items.filter { it.txType == TransactionType.EXPENSE }.sumOf { it.amount }
                PivotPeriodRow(
                    label = sampleDate.format(fmt).replaceFirstChar { it.titlecase(Locale("ru")) },
                    sortKey = ym,
                    income = inc,
                    expense = exp,
                    net = inc - exp,
                    count = items.size,
                )
            }
    }

    fun buildMatrixPivot(transactions: List<TransactionItem>): PivotMatrixData {
        if (transactions.isEmpty()) return PivotMatrixData(emptyList(), emptyList(), emptyList(), 0.0)
        val monthFmt = DateTimeFormatter.ofPattern("MMM yy", Locale("ru"))
        val distinctMonths = transactions.map {
            val d = LocalDate.ofEpochDay(it.dateEpochDay)
            d.year * 100 + d.monthValue
        }.distinct().sorted().takeLast(6)

        val colLabels = distinctMonths.map { ym ->
            val d = LocalDate.of(ym / 100, ym % 100, 1)
            d.format(monthFmt)
        }

        val rows = transactions.groupBy { it.categoryName to it.txType }
            .map { (key, items) ->
                val (name, type) = key
                val colVals = distinctMonths.map { ym ->
                    items.filter {
                        val d = LocalDate.ofEpochDay(it.dateEpochDay)
                        d.year * 100 + d.monthValue == ym
                    }.sumOf { it.amount }
                }
                PivotMatrixRow(
                    categoryName = name,
                    type = type,
                    values = colVals,
                    rowTotal = colVals.sum(),
                )
            }
            .sortedWith(compareBy<PivotMatrixRow> { it.type }.thenByDescending { it.rowTotal })

        val colTotals = distinctMonths.indices.map { idx ->
            rows.sumOf { r -> if (r.type == TransactionType.INCOME) r.values[idx] else -r.values[idx] }
        }
        return PivotMatrixData(
            columnLabels = colLabels,
            rows = rows,
            columnTotals = colTotals,
            grandTotal = colTotals.sum(),
        )
    }

    fun answerVoiceQuery(period: ReportPeriod, kind: QueryKind): String {
        val range = resolveDateRange(period)
        val list = activeTransactions.value.filter { it.dateEpochDay in range.startDay..range.endDay }
        val sym = currency.value.symbol
        val inc = list.filter { it.txType == TransactionType.INCOME }.sumOf { it.amount }
        val exp = list.filter { it.txType == TransactionType.EXPENSE }.sumOf { it.amount }
        val bal = inc - exp
        return when (kind) {
            QueryKind.EXPENSE -> "Расходы (${period.labelRu.lowercase()}): ${formatCompactMoney(exp, sym)}"
            QueryKind.INCOME -> "Доходы (${period.labelRu.lowercase()}): ${formatCompactMoney(inc, sym)}"
            QueryKind.BALANCE -> "Итог (${period.labelRu.lowercase()}): ${formatCompactMoney(bal, sym)} (доход ${formatCompactMoney(inc, sym)}, расход ${formatCompactMoney(exp, sym)})"
        }
    }

    fun handleVoicePhrase(phrase: String) {
        viewModelScope.launch {
            val cats = categoriesForVoice()
            when (val outcome = RussianVoiceParser.parse(phrase, cats)) {
                is VoiceParseOutcome.QueryParsed ->
                    _events.tryEmit(answerVoiceQuery(outcome.period, outcome.queryType))
                is VoiceParseOutcome.NeedsAmount ->
                    _events.tryEmit("Не расслышал сумму. Скажите, например: «Такси 450».")
                is VoiceParseOutcome.TransactionParsed ->
                    saveVoiceTransaction(outcome, cats)
            }
        }
    }

    private suspend fun categoriesForVoice(): List<CategoryItem> {
        val current = currentCategories.value
        if (current.isNotEmpty()) return current
        return withTimeoutOrNull(4000) {
            categoriesState
                .filterIsInstance<UiState.Success<List<CategoryItem>>>()
                .first()
                .data
        } ?: current
    }

    private suspend fun saveVoiceTransaction(
        outcome: VoiceParseOutcome.TransactionParsed,
        cats: List<CategoryItem>,
    ) {
        var category = outcome.matchedCategory
        var createdNew = false
        if (category == null) {
            val desiredName = outcome.suggestedCategoryName.trim()
                .ifBlank { if (outcome.type == TransactionType.INCOME) "Прочие доходы" else "Другое" }
                .take(40)
            category = cats.firstOrNull {
                it.name.equals(desiredName, ignoreCase = true) && it.txType == outcome.type
            }
            if (category == null) {
                val colorHex = CategoryCatalog.paletteHexes[cats.size % CategoryCatalog.paletteHexes.size]
                val iconKey = CategoryCatalog.iconKeyForName(desiredName, outcome.type)
                val result = repository.saveCategory(
                    userId = currentUserId,
                    categoryId = null,
                    name = desiredName,
                    type = outcome.type,
                    iconKey = iconKey,
                    colorHex = colorHex,
                    monthlyBudget = 0.0,
                    sortOrder = cats.size,
                )
                val newId = result.getOrNull()
                if (newId == null) {
                    _events.tryEmit(result.exceptionOrNull()?.localizedMessage ?: "Не удалось создать категорию")
                    return
                }
                category = CategoryItem(
                    id = newId,
                    userId = currentUserId,
                    name = desiredName,
                    type = outcome.type.name,
                    iconKey = iconKey,
                    colorHex = colorHex,
                    monthlyBudget = 0.0,
                    sortOrder = cats.size,
                )
                createdNew = true
            }
        }
        val finalCategory = category ?: return
        val result = repository.addTransaction(
            userId = currentUserId,
            type = outcome.type,
            amount = outcome.amount,
            categoryId = finalCategory.id,
            categoryName = finalCategory.name,
            note = outcome.note,
            dateEpochDay = outcome.dateEpochDay,
            source = EntrySource.VOICE,
        )
        if (result.isSuccess) {
            val sign = if (outcome.type == TransactionType.INCOME) "+" else "−"
            val msg = buildString {
                append("Добавлено: ")
                append(finalCategory.name)
                append(" · ")
                append(sign)
                append(formatCompactMoney(outcome.amount, currency.value.symbol))
                if (createdNew) append(" · новая категория")
            }
            _events.tryEmit(msg)
            maybeAutoBackup()
        } else {
            _events.tryEmit(result.exceptionOrNull()?.localizedMessage ?: "Ошибка сохранения")
        }
    }

    // --- Mutations ---

    fun updatePreferences(currencyCode: String? = null, themeMode: ThemeMode? = null) {
        viewModelScope.launch {
            val res = repository.updatePreferences(
                userId = currentUserId,
                currencyCode = currencyCode,
                themeMode = themeMode?.name,
            )
            if (res.isFailure) {
                _events.tryEmit(res.exceptionOrNull()?.localizedMessage ?: "Не удалось сохранить настройки")
            }
        }
    }

    fun addOrUpdateTransaction(
        existingId: String?,
        type: TransactionType,
        amount: Double,
        category: CategoryItem?,
        fallbackCategoryName: String,
        note: String,
        dateEpochDay: Long,
        source: EntrySource,
        triggerAutoSync: Boolean = true,
    ) {
        viewModelScope.launch {
            val catId = category?.id ?: "cat_${fallbackCategoryName.hashCode().toString().replace("-", "")}"
            val catName = category?.name ?: fallbackCategoryName.ifBlank { "Другое" }
            val result = if (existingId.isNullOrBlank()) {
                repository.addTransaction(
                    userId = currentUserId,
                    type = type,
                    amount = amount,
                    categoryId = catId,
                    categoryName = catName,
                    note = note,
                    dateEpochDay = dateEpochDay,
                    source = source,
                )
            } else {
                repository.updateTransaction(
                    userId = currentUserId,
                    transactionId = existingId,
                    type = type,
                    amount = amount,
                    categoryId = catId,
                    categoryName = catName,
                    note = note,
                    dateEpochDay = dateEpochDay,
                    source = source,
                )
            }
            if (result.isSuccess) {
                _events.tryEmit(if (existingId.isNullOrBlank()) "Операция добавлена" else "Операция обновлена")
                if (triggerAutoSync) {
                    maybeAutoBackup()
                }
            } else {
                _events.tryEmit(result.exceptionOrNull()?.localizedMessage ?: "Ошибка сохранения")
            }
        }
    }

    fun deleteTransaction(transactionId: String) {
        viewModelScope.launch {
            val res = repository.softDeleteTransaction(currentUserId, transactionId)
            if (res.isSuccess) {
                _events.tryEmit("Операция удалена")
                maybeAutoBackup()
            } else {
                _events.tryEmit(res.exceptionOrNull()?.localizedMessage ?: "Не удалось удалить")
            }
        }
    }

    fun saveCategory(
        categoryId: String?,
        name: String,
        type: TransactionType,
        iconKey: String,
        colorHex: String,
        monthlyBudget: Double,
    ) {
        viewModelScope.launch {
            val sortOrder = currentCategories.value.size
            val res = repository.saveCategory(
                userId = currentUserId,
                categoryId = categoryId,
                name = name,
                type = type,
                iconKey = iconKey,
                colorHex = colorHex,
                monthlyBudget = monthlyBudget,
                sortOrder = sortOrder,
            )
            if (res.isSuccess) {
                _events.tryEmit(if (categoryId.isNullOrBlank()) "Раздел создан" else "Раздел обновлён")
                maybeAutoBackup()
            } else {
                _events.tryEmit(res.exceptionOrNull()?.localizedMessage ?: "Ошибка сохранения раздела")
            }
        }
    }

    fun deleteCategory(categoryId: String) {
        viewModelScope.launch {
            val res = repository.deleteCategory(currentUserId, categoryId)
            if (res.isSuccess) {
                _events.tryEmit("Раздел удалён")
                maybeAutoBackup()
            } else {
                _events.tryEmit(res.exceptionOrNull()?.localizedMessage ?: "Ошибка удаления")
            }
        }
    }

    fun saveReportSchedule(
        context: Context,
        scheduleId: String?,
        title: String,
        period: ReportPeriod,
        customStartDay: Long?,
        customEndDay: Long?,
        hour: Int,
        minute: Int,
        enabled: Boolean,
        includeIncome: Boolean,
        includeExpense: Boolean,
        includeBalance: Boolean,
        includeTopCategories: Boolean,
        includeBudgets: Boolean,
    ) {
        viewModelScope.launch {
            val res = repository.saveReportSchedule(
                userId = currentUserId,
                scheduleId = scheduleId,
                title = title,
                periodType = period.name,
                customStartDay = if (period == ReportPeriod.CUSTOM) customStartDay else null,
                customEndDay = if (period == ReportPeriod.CUSTOM) customEndDay else null,
                hour = hour,
                minute = minute,
                enabled = enabled,
                includeIncome = includeIncome,
                includeExpense = includeExpense,
                includeBalance = includeBalance,
                includeTopCategories = includeTopCategories,
                includeBudgets = includeBudgets,
            )
            val savedId = res.getOrNull()
            if (savedId != null) {
                val schedule = ReportSchedule(
                    id = savedId,
                    userId = currentUserId,
                    title = title,
                    periodType = period.name,
                    customStartDay = customStartDay,
                    customEndDay = customEndDay,
                    hour = hour,
                    minute = minute,
                    enabled = enabled,
                    includeIncome = includeIncome,
                    includeExpense = includeExpense,
                    includeBalance = includeBalance,
                    includeTopCategories = includeTopCategories,
                    includeBudgets = includeBudgets,
                )
                refreshReportCache(context, schedule)
                ReportNotificationManager.scheduleReport(context, schedule)
                _events.tryEmit("Отчёт сохранён")
            } else {
                _events.tryEmit(res.exceptionOrNull()?.localizedMessage ?: "Ошибка сохранения отчёта")
            }
        }
    }

    fun toggleReportSchedule(context: Context, schedule: ReportSchedule, enabled: Boolean) {
        viewModelScope.launch {
            val res = repository.toggleReportSchedule(currentUserId, schedule.id, enabled)
            if (res.isSuccess) {
                val updated = schedule.copy(enabled = enabled)
                if (enabled) refreshReportCache(context, updated)
                ReportNotificationManager.scheduleReport(context, updated)
            } else {
                _events.tryEmit(res.exceptionOrNull()?.localizedMessage ?: "Не удалось обновить расписание")
            }
        }
    }

    fun deleteReportSchedule(context: Context, scheduleId: String) {
        viewModelScope.launch {
            ReportNotificationManager.cancelReport(context, scheduleId)
            val res = repository.deleteReportSchedule(currentUserId, scheduleId)
            if (res.isSuccess) _events.tryEmit("Расписание удалено")
        }
    }

    fun buildNotificationBody(schedule: ReportSchedule): String {
        val range = if (schedule.period == ReportPeriod.CUSTOM && schedule.customStartDay != null && schedule.customEndDay != null) {
            DateRangeDays(schedule.customStartDay, schedule.customEndDay)
        } else {
            resolveDateRange(schedule.period)
        }
        val items = activeTransactions.value.filter { it.dateEpochDay in range.startDay..range.endDay }
        val sym = currency.value.symbol
        val inc = items.filter { it.txType == TransactionType.INCOME }.sumOf { it.amount }
        val exp = items.filter { it.txType == TransactionType.EXPENSE }.sumOf { it.amount }
        val lines = mutableListOf<String>()
        lines += "Период: ${schedule.period.labelRu}"
        if (schedule.includeIncome) lines += "Доходы: +${formatCompactMoney(inc, sym)}"
        if (schedule.includeExpense) lines += "Расходы: −${formatCompactMoney(exp, sym)}"
        if (schedule.includeBalance) lines += "Итог: ${formatCompactMoney(inc - exp, sym)}"
        if (schedule.includeTopCategories) {
            val top = buildCategoryPivot(items, currentCategories.value)
                .filter { it.expense > 0 }
                .take(3)
                .joinToString(", ") { "${it.categoryName} (${formatCompactMoney(it.expense, sym)})" }
            if (top.isNotBlank()) lines += "Топ расходов: $top"
        }
        if (schedule.includeBudgets) {
            val over = buildCategoryPivot(items, currentCategories.value)
                .filter { it.budget > 0 && it.expense > it.budget }
            if (over.isNotEmpty()) {
                lines += "Превышен бюджет: ${over.joinToString(", ") { it.categoryName }}"
            }
        }
        return lines.joinToString("\n")
    }

    fun refreshReportCache(context: Context, schedule: ReportSchedule) {
        ReportNotificationManager.cacheLatestSummary(
            context = context,
            title = schedule.title,
            body = buildNotificationBody(schedule),
        )
    }

    fun sendTestNotification(context: Context, schedule: ReportSchedule) {
        val body = buildNotificationBody(schedule)
        ReportNotificationManager.cacheLatestSummary(context, schedule.title, body)
        val sent = ReportNotificationManager.sendNotification(
            context = context,
            notificationId = schedule.id.hashCode() + 7,
            title = schedule.title,
            body = body,
        )
        _events.tryEmit(
            if (sent) "Тестовое уведомление отправлено"
            else "Разрешите уведомления в настройках Android"
        )
    }

    // --- Legacy mmDB import ---

    fun importLegacyDatabase(context: Context, uri: Uri) {
        if (_isImporting.value) return
        viewModelScope.launch {
            _isImporting.value = true
            _importSummary.value = null
            _importError.value = null
            try {
                val parsed = LegacyMmDbImporter.parse(context, uri).getOrElse { error ->
                    _importError.value = error.localizedMessage ?: "Не удалось прочитать старую базу"
                    _isImporting.value = false
                    return@launch
                }
                val usedCategoryIds = parsed.payments.map { it.categoryId }.toSet()
                val existing = currentCategories.value
                val resolved = existing.associate { it.name.lowercase() to (it.id to it.name) }.toMutableMap()
                val nameMap = mapOf(
                    "зарплата" to "заработная плата",
                    "ремонт авто" to "сервис",
                    "медицина" to "сервис",
                    "лечение" to "сервис",
                    "кур" to "сервис",
                    "кулинария" to "чаевые",
                    "кридит за авто" to "кредит за авто",
                )
                val newPresets = mutableListOf<CategoryPreset>()
                val targetByOld = mutableMapOf<Long, Pair<String, String>>()
                parsed.categories
                    .filter { it.id in usedCategoryIds }
                    .forEach { old ->
                        val targetKey = nameMap[old.name.lowercase()] ?: old.name.lowercase()
                        val resolvedTarget = resolved[targetKey] ?: resolved[old.name.lowercase()]
                        if (resolvedTarget != null) {
                            targetByOld[old.id] = resolvedTarget
                        } else {
                            val preset = CategoryPreset(
                                id = "legacy_cat_${old.id}",
                                name = displayNameFor(targetKey, old.name),
                                type = if (old.income) TransactionType.INCOME else TransactionType.EXPENSE,
                                iconKey = iconForTarget(targetKey, old.income),
                                colorHex = CategoryCatalog.paletteHexes[(existing.size + newPresets.size) % CategoryCatalog.paletteHexes.size],
                                monthlyBudget = 0.0,
                            )
                            newPresets += preset
                            resolved[targetKey] = preset.id to preset.name
                            targetByOld[old.id] = preset.id to preset.name
                        }
                    }
                val importTx = parsed.payments.mapNotNull { payment ->
                    val target = targetByOld[payment.categoryId] ?: return@mapNotNull null
                    LegacyImportTransaction(
                        legacyId = payment.id,
                        type = if (payment.income) TransactionType.INCOME else TransactionType.EXPENSE,
                        amount = payment.amount,
                        categoryId = target.first,
                        categoryName = target.second,
                        note = payment.note,
                        dateEpochDay = payment.dateEpochDay,
                    )
                }
                val result = repository.importLegacyData(currentUserId, newPresets, existing.size, importTx)
                result.onSuccess { count ->
                    _importSummary.value = "Импортировано: $count операций, создано категорий: ${newPresets.size}, пропущено: ${parsed.skipped}"
                    _events.tryEmit("Импорт старой базы завершён")
                }.onFailure { error ->
                    _importError.value = error.localizedMessage ?: "Ошибка импорта"
                }
            } catch (e: Exception) {
                _importError.value = e.localizedMessage ?: "Ошибка импорта"
            } finally {
                _isImporting.value = false
            }
        }
    }

    private fun displayNameFor(targetKey: String, fallback: String): String = when (targetKey) {
        "заработная плата" -> "Заработная плата"
        "сервис" -> "Сервис"
        "чаевые" -> "Чаевые"
        "кредит за авто" -> "Кредит за авто"
        "отдано в долг" -> "Отдано в долг"
        else -> fallback
    }

    private fun iconForTarget(targetKey: String, income: Boolean): String = when (targetKey) {
        "кредит за авто" -> "directions_car"
        "отдано в долг" -> "payments"
        "сервис" -> "build"
        "бензин" -> "local_gas_station"
        "штрафы" -> "gavel"
        "квартира" -> "home"
        "заработная плата" -> "work"
        "чаевые" -> "payments"
        else -> if (income) "payments" else "shopping_cart"
    }

    // --- Google Sheets Sync ---

    // --- Google Sheets backup (Apps Script webhook) ---

    private fun maybeAutoBackup() {
        val cfg = (syncConfigState.value as? UiState.Success)?.data ?: return
        if (cfg.autoSync && cfg.spreadsheetId.startsWith("https://script.google.com/")) {
            runBackup()
        }
    }

    fun saveBackupSettings(url: String, autoSync: Boolean) {
        viewModelScope.launch {
            val cfg = (syncConfigState.value as? UiState.Success)?.data
            val res = repository.saveSyncConfig(
                userId = currentUserId,
                spreadsheetId = url.trim(),
                spreadsheetTitle = cfg?.spreadsheetTitle.orEmpty().ifBlank { "Google Таблица" },
                sheetTabName = cfg?.sheetTabName.orEmpty().ifBlank { "Операции" },
                autoSync = autoSync,
                conflictStrategy = cfg?.strategy ?: ConflictStrategy.LATEST_WINS,
            )
            if (res.isSuccess) _events.tryEmit("Настройки резервной копии сохранены")
            else _events.tryEmit(res.exceptionOrNull()?.localizedMessage ?: "Ошибка сохранения настроек")
        }
    }

    fun runBackup(urlOverride: String? = null) {
        if (_isSyncing.value) return
        val cfg = (syncConfigState.value as? UiState.Success)?.data
        val url = (urlOverride ?: cfg?.spreadsheetId).orEmpty().trim()
        if (url.isBlank()) {
            _syncError.value = "Укажите ссылку веб-приложения Apps Script."
            return
        }
        viewModelScope.launch {
            _isSyncing.value = true
            _syncError.value = null
            delay(350)
            val allTx = (transactionsState.value as? UiState.Success)?.data.orEmpty()
            val cats = currentCategories.value
            if (urlOverride != null && urlOverride.trim() != cfg?.spreadsheetId.orEmpty()) {
                repository.saveSyncConfig(
                    userId = currentUserId,
                    spreadsheetId = url,
                    spreadsheetTitle = cfg?.spreadsheetTitle.orEmpty().ifBlank { "Google Таблица" },
                    sheetTabName = cfg?.sheetTabName.orEmpty().ifBlank { "Операции" },
                    autoSync = cfg?.autoSync ?: true,
                    conflictStrategy = cfg?.strategy ?: ConflictStrategy.LATEST_WINS,
                )
            }
            val result = backupEngine.sendBackup(url, allTx, cats)
            result.onSuccess { report ->
                _lastBackupReport.value = report
                _events.tryEmit("Резервная копия отправлена: ${report.summaryText}")
                repository.saveSyncConfig(
                    userId = currentUserId,
                    spreadsheetId = url,
                    spreadsheetTitle = cfg?.spreadsheetTitle.orEmpty().ifBlank { "Google Таблица" },
                    sheetTabName = cfg?.sheetTabName.orEmpty().ifBlank { "Операции" },
                    autoSync = cfg?.autoSync ?: true,
                    conflictStrategy = cfg?.strategy ?: ConflictStrategy.LATEST_WINS,
                    lastSyncEpochMs = System.currentTimeMillis(),
                    lastSyncSummary = report.summaryText,
                    lastSyncDirection = "BACKUP",
                )
            }.onFailure { err ->
                _syncError.value = err.localizedMessage ?: "Ошибка отправки резервной копии"
            }
            _isSyncing.value = false
        }
    }

    fun setSheetsAccessToken(token: String?) {
        _sheetsAccessToken.value = token
        _syncError.value = null
    }

    fun saveSyncSettings(
        spreadsheetId: String,
        spreadsheetTitle: String,
        sheetTabName: String,
        autoSync: Boolean,
        strategy: ConflictStrategy,
    ) {
        viewModelScope.launch {
            val cleanId = syncEngine.extractSpreadsheetId(spreadsheetId)
            val res = repository.saveSyncConfig(
                userId = currentUserId,
                spreadsheetId = cleanId,
                spreadsheetTitle = spreadsheetTitle,
                sheetTabName = sheetTabName,
                autoSync = autoSync,
                conflictStrategy = strategy,
            )
            if (res.isSuccess) _events.tryEmit("Настройки Google Sheets сохранены")
            else _events.tryEmit(res.exceptionOrNull()?.localizedMessage ?: "Ошибка сохранения настроек")
        }
    }

    fun createNewSpreadsheet(title: String, tabName: String) {
        val token = _sheetsAccessToken.value
        if (token.isNullOrBlank()) {
            _syncError.value = "Сначала подключите доступ к Google Таблицам."
            return
        }
        viewModelScope.launch {
            _isSyncing.value = true
            _syncError.value = null
            val res = syncEngine.createNewSpreadsheet(token, title, tabName)
            res.onSuccess { (id, resolvedTitle) ->
                val cfg = (syncConfigState.value as? UiState.Success)?.data
                repository.saveSyncConfig(
                    userId = currentUserId,
                    spreadsheetId = id,
                    spreadsheetTitle = resolvedTitle,
                    sheetTabName = tabName.ifBlank { "Операции" },
                    autoSync = true,
                    conflictStrategy = cfg?.strategy ?: ConflictStrategy.LATEST_WINS,
                )
                _events.tryEmit("Таблица «$resolvedTitle» создана")
                // Immediately run initial bidirectional sync
                _isSyncing.value = false
                runSheetsSync(SyncDirection.BIDIRECTIONAL, id, tabName.ifBlank { "Операции" }, cfg?.strategy ?: ConflictStrategy.LATEST_WINS)
            }.onFailure { err ->
                _syncError.value = err.localizedMessage ?: "Не удалось создать таблицу"
                _isSyncing.value = false
            }
        }
    }

    fun runSheetsSync(
        direction: SyncDirection,
        spreadsheetIdOverride: String? = null,
        tabNameOverride: String? = null,
        strategyOverride: ConflictStrategy? = null,
    ) {
        val token = _sheetsAccessToken.value
        if (token.isNullOrBlank()) {
            _syncError.value = "Нажмите «Подключить Google», чтобы авторизовать доступ к Sheets API."
            return
        }
        val cfg = (syncConfigState.value as? UiState.Success)?.data
        val rawId = spreadsheetIdOverride ?: cfg?.spreadsheetId.orEmpty()
        val tab = tabNameOverride ?: cfg?.sheetTabName.orEmpty().ifBlank { "Операции" }
        val strategy = strategyOverride ?: cfg?.strategy ?: ConflictStrategy.LATEST_WINS
        val allTx = (transactionsState.value as? UiState.Success)?.data.orEmpty()
        val cats = currentCategories.value

        viewModelScope.launch {
            _isSyncing.value = true
            _syncError.value = null
            val result = syncEngine.synchronize(
                userId = currentUserId,
                accessToken = token,
                rawSpreadsheetId = rawId,
                tabName = tab,
                direction = direction,
                conflictStrategy = strategy,
                localTransactions = allTx,
                localCategories = cats,
                currencySymbol = currency.value.symbol,
            )
            result.onSuccess { report ->
                _lastSyncReport.value = report
                _events.tryEmit("Синхронизация завершена: ${report.summaryText}")
            }.onFailure { err ->
                _syncError.value = err.localizedMessage ?: "Ошибка синхронизации с Google Sheets"
            }
            _isSyncing.value = false
        }
    }

    private fun formatCompactMoney(amount: Double, symbol: String): String {
        val abs = kotlin.math.abs(amount)
        val sign = if (amount < 0) "−" else ""
        val formatted = String.format(Locale("ru"), "%,.0f", abs).replace(',', ' ')
        return "$sign$formatted $symbol"
    }

    companion object {
        private const val TAG = "FinanceVM"
        private const val STOP_TIMEOUT_MS = 5000L
    }
}
