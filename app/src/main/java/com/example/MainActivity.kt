package com.example

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Analytics
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.credentials.CredentialManager
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.firebase.FinanceRepository
import com.example.data.model.EntrySource
import com.example.data.model.ThemeMode
import com.example.data.model.TransactionItem
import com.example.data.model.TransactionType
import com.example.data.sheets.GoogleSheetsBackupEngine
import com.example.data.sheets.GoogleSheetsSyncEngine
import com.example.notifications.ReportNotificationManager
import com.example.security.AppLockManager
import com.example.security.DashboardPeriodStore
import com.example.ui.auth.AppLockScreen
import com.example.ui.auth.AuthWelcomeScreen
import com.example.ui.auth.signOutSafely
import com.example.ui.components.AddEditTransactionSheet
import com.example.ui.screens.AnalyticsScreen
import com.example.ui.screens.CategoriesScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.LegacyImportScreen
import com.example.ui.screens.ReportsSettingsScreen
import com.example.ui.screens.SecuritySettingsScreen
import com.example.ui.screens.SettingsHubScreen
import com.example.ui.screens.SheetsBackupScreen
import com.example.ui.screens.TransactionsScreen
import com.example.ui.theme.FinTrekTheme
import com.example.ui.viewmodel.FinanceViewModel
import com.example.ui.viewmodel.UiState
import com.example.voice.VoiceInputManager
import com.example.voice.VoiceListenState
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.flow.collectLatest

enum class MainTab(
    val labelRu: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    DASHBOARD("Обзор", Icons.Rounded.Home, Icons.Outlined.Home),
    TRANSACTIONS("Операции", Icons.Rounded.ReceiptLong, Icons.Outlined.ReceiptLong),
    ANALYTICS("Сводка", Icons.Rounded.Analytics, Icons.Outlined.Analytics),
    SETTINGS("Ещё", Icons.Rounded.Settings, Icons.Outlined.Settings),
}

enum class SettingsSubScreen {
    NONE,
    CATEGORIES,
    IMPORT,
    SHEETS,
    REPORTS,
    SECURITY,
}

class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        ReportNotificationManager.ensureChannel(this)
        setContent {
            FinTrekAppRoot()
        }
    }
}

@Composable
private fun FinTrekAppRoot() {
    val context = LocalContext.current
    val lockManager = remember { AppLockManager(context) }
    var lockSettings by remember { mutableStateOf(lockManager.loadSettings()) }
    var isUnlocked by remember { mutableStateOf(!lockSettings.enabled || !lockSettings.hasSecret) }
    var backgroundedAtMs by remember { mutableLongStateOf(0L) }

    // Observe background transitions for auto-lock
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, lockSettings) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_STOP -> {
                    backgroundedAtMs = System.currentTimeMillis()
                }
                Lifecycle.Event.ON_START -> {
                    val current = lockManager.loadSettings()
                    lockSettings = current
                    if (current.enabled && current.hasSecret && backgroundedAtMs > 0L) {
                        val elapsedSec = (System.currentTimeMillis() - backgroundedAtMs) / 1000L
                        if (elapsedSec >= current.lockTimeoutSeconds) {
                            isUnlocked = false
                        }
                    }
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Auth state listener (single source of truth)
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }
    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    var activeThemeMode by remember { mutableStateOf(ThemeMode.SYSTEM) }
    val darkTheme = when (activeThemeMode) {
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }

    FinTrekTheme(darkTheme = darkTheme) {
        val user = currentUser
        when {
            user == null -> {
                AuthWelcomeScreen(
                    onAuthSuccess = { currentUser = Firebase.auth.currentUser },
                )
            }
            lockSettings.enabled && lockSettings.hasSecret && !isUnlocked -> {
                AppLockScreen(
                    lockManager = lockManager,
                    settings = lockSettings,
                    onUnlocked = { isUnlocked = true },
                )
            }
            else -> {
                key(user.uid) {
                    AuthenticatedMainShell(
                        currentUserId = user.uid,
                        userEmail = user.email,
                        displayName = user.displayName,
                        lockManager = lockManager,
                        lockEnabled = lockSettings.enabled && lockSettings.hasSecret,
                        onLockSettingsChanged = { updated ->
                            lockSettings = updated
                            isUnlocked = true
                        },
                        onThemeModeObserved = { mode -> activeThemeMode = mode },
                    )
                }
            }
        }
    }
}

@Composable
private fun AuthenticatedMainShell(
    currentUserId: String,
    userEmail: String?,
    displayName: String?,
    lockManager: AppLockManager,
    lockEnabled: Boolean,
    onLockSettingsChanged: (com.example.security.LockSettings) -> Unit,
    onThemeModeObserved: (ThemeMode) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }

    val viewModel: FinanceViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY])
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                val repo = FinanceRepository(db)
                val syncEngine = GoogleSheetsSyncEngine(repository = repo)
                val backupEngine = GoogleSheetsBackupEngine()
                val dashboardPeriodStore = DashboardPeriodStore(app)
                FinanceViewModel(repo, syncEngine, backupEngine, dashboardPeriodStore, currentUserId, displayName)
            }
        }
    )

    val currency by viewModel.currency.collectAsStateWithLifecycle()
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val selectedPeriod by viewModel.selectedPeriod.collectAsStateWithLifecycle()
    val customRange by viewModel.customRange.collectAsStateWithLifecycle()
    val activeTransactions by viewModel.activeTransactions.collectAsStateWithLifecycle()
    val filteredTransactions by viewModel.filteredTransactions.collectAsStateWithLifecycle()
    val categories by viewModel.currentCategories.collectAsStateWithLifecycle()
    val periodSummary by viewModel.periodSummary.collectAsStateWithLifecycle()
    val dashboardPeriod by viewModel.dashboardPeriod.collectAsStateWithLifecycle()
    val dashboardSummary by viewModel.dashboardSummary.collectAsStateWithLifecycle()
    val reportsState by viewModel.reportsState.collectAsStateWithLifecycle()
    val syncConfigState by viewModel.syncConfigState.collectAsStateWithLifecycle()
    val isSyncing by viewModel.isSyncing.collectAsStateWithLifecycle()
    val lastBackupReport by viewModel.lastBackupReport.collectAsStateWithLifecycle()
    val isImporting by viewModel.isImporting.collectAsStateWithLifecycle()
    val importSummary by viewModel.importSummary.collectAsStateWithLifecycle()
    val importError by viewModel.importError.collectAsStateWithLifecycle()
    val syncError by viewModel.syncError.collectAsStateWithLifecycle()

    LaunchedEffect(themeMode) { onThemeModeObserved(themeMode) }

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(viewModel) {
        viewModel.events.collectLatest { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    var currentTab by remember { mutableStateOf(MainTab.DASHBOARD) }
    var subScreen by remember { mutableStateOf(SettingsSubScreen.NONE) }
    var showAddSheet by remember { mutableStateOf(false) }
    var editingTransaction by remember { mutableStateOf<TransactionItem?>(null) }
    var addInitialType by remember { mutableStateOf(TransactionType.EXPENSE) }

    val voiceManager = remember { VoiceInputManager(context) }
    val voiceState by voiceManager.state.collectAsStateWithLifecycle()
    var voicePermissionError by remember { mutableStateOf<String?>(null) }

    val micPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            voicePermissionError = null
            voiceManager.startListening()
        } else {
            voicePermissionError = "Для голосового ввода разрешите доступ к микрофону."
        }
    }

    DisposableEffect(Unit) {
        onDispose { voiceManager.destroyRecognizer() }
    }

    LaunchedEffect(voiceState) {
        when (val state = voiceState) {
            is VoiceListenState.Recognized -> {
                viewModel.handleVoicePhrase(state.text)
                voiceManager.reset()
            }
            is VoiceListenState.Error -> {
                voiceManager.reset()
                snackbarHostState.showSnackbar(state.message)
            }
            else -> Unit
        }
    }

    LaunchedEffect(voicePermissionError) {
        voicePermissionError?.let { message ->
            snackbarHostState.showSnackbar(message)
            voicePermissionError = null
        }
    }

    val onVoiceClick: () -> Unit = {
        when (voiceState) {
            is VoiceListenState.Listening -> voiceManager.stopListening()
            is VoiceListenState.Processing -> Unit
            else -> {
                val granted = ContextCompat.checkSelfPermission(
                    context, Manifest.permission.RECORD_AUDIO
                ) == PackageManager.PERMISSION_GRANTED
                if (granted) {
                    voiceManager.startListening()
                } else {
                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                }
            }
        }
    }

    val syncConfig = (syncConfigState as? UiState.Success)?.data
    val schedules = (reportsState as? UiState.Success)?.data.orEmpty()
    val sheetsConnected = syncConfig?.spreadsheetId?.startsWith("https://script.google.com/") == true

    // Keep cached notification summary up-to-date whenever data changes
    LaunchedEffect(activeTransactions, schedules, currency) {
        schedules.firstOrNull { it.enabled }?.let { active ->
            viewModel.refreshReportCache(context, active)
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!useNavRail && subScreen == SettingsSubScreen.NONE) {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                        MainTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.labelRu,
                                    )
                                },
                                label = { Text(tab.labelRu) },
                                modifier = Modifier.testTag("nav_${tab.name.lowercase()}"),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavRail && subScreen == SettingsSubScreen.NONE) {
                    NavigationRail(containerColor = MaterialTheme.colorScheme.surface) {
                        MainTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.labelRu,
                                    )
                                },
                                label = { Text(tab.labelRu) },
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f)) {
                    Crossfade(targetState = subScreen, label = "subscreen") { activeSub ->
                        when (activeSub) {
                            SettingsSubScreen.CATEGORIES -> {
                                CategoriesScreen(
                                    categories = categories,
                                    currencySymbol = currency.symbol,
                                    onSaveCategory = { id, name, type, iconKey, colorHex, budget ->
                                        viewModel.saveCategory(id, name, type, iconKey, colorHex, budget)
                                    },
                                    onDeleteCategory = { viewModel.deleteCategory(it) },
                                    onBack = { subScreen = SettingsSubScreen.NONE },
                                )
                            }
                            SettingsSubScreen.IMPORT -> {
                                LegacyImportScreen(
                                    isImporting = isImporting,
                                    summary = importSummary,
                                    error = importError,
                                    onPickFile = { uri ->
                                        viewModel.importLegacyDatabase(context, uri)
                                    },
                                    onBack = { subScreen = SettingsSubScreen.NONE },
                                )
                            }
                            SettingsSubScreen.SHEETS -> {
                                SheetsBackupScreen(
                                    backupUrl = syncConfig?.spreadsheetId.orEmpty(),
                                    autoSync = syncConfig?.autoSync ?: true,
                                    isSyncing = isSyncing,
                                    lastSummary = lastBackupReport?.summaryText ?: syncConfig?.lastSyncSummary,
                                    syncError = syncError,
                                    onSaveSettings = { url, auto ->
                                        viewModel.saveBackupSettings(url, auto)
                                    },
                                    onRunBackup = { url ->
                                        viewModel.runBackup(url)
                                    },
                                    onBack = { subScreen = SettingsSubScreen.NONE },
                                )
                            }
                            SettingsSubScreen.REPORTS -> {
                                ReportsSettingsScreen(
                                    schedules = schedules,
                                    onSaveSchedule = { id, title, period, start, end, h, m, en, inc, exp, bal, top, bud ->
                                        viewModel.saveReportSchedule(
                                            context, id, title, period, start, end, h, m, en, inc, exp, bal, top, bud
                                        )
                                    },
                                    onToggleSchedule = { s, en -> viewModel.toggleReportSchedule(context, s, en) },
                                    onDeleteSchedule = { id -> viewModel.deleteReportSchedule(context, id) },
                                    onTestNotification = { s -> viewModel.sendTestNotification(context, s) },
                                    onBack = { subScreen = SettingsSubScreen.NONE },
                                )
                            }
                            SettingsSubScreen.SECURITY -> {
                                SecuritySettingsScreen(
                                    lockManager = lockManager,
                                    userEmail = userEmail,
                                    onLockSettingsChanged = onLockSettingsChanged,
                                    onSignOut = {
                                        signOutSafely(context, credentialManager, scope)
                                    },
                                    onBack = { subScreen = SettingsSubScreen.NONE },
                                )
                            }
                            SettingsSubScreen.NONE -> {
                                when (currentTab) {
                                    MainTab.DASHBOARD -> {
                                        DashboardScreen(
                                            displayName = displayName,
                                            period = dashboardPeriod,
                                            onSelectPeriod = { viewModel.selectDashboardPeriod(it) },
                                            summary = dashboardSummary,
                                            recentTransactions = activeTransactions,
                                            categories = categories,
                                            currencySymbol = currency.symbol,
                                            voiceState = voiceState,
                                            onVoiceClick = onVoiceClick,
                                            onAddClick = { type ->
                                                editingTransaction = null
                                                addInitialType = type
                                                showAddSheet = true
                                            },
                                            onSeeAnalytics = { currentTab = MainTab.ANALYTICS },
                                            onEditTransaction = { tx ->
                                                editingTransaction = tx
                                                showAddSheet = true
                                            },
                                        )
                                    }
                                    MainTab.TRANSACTIONS -> {
                                        TransactionsScreen(
                                            transactions = activeTransactions,
                                            categories = categories,
                                            currencySymbol = currency.symbol,
                                            onAddClick = { type ->
                                                editingTransaction = null
                                                addInitialType = type
                                                showAddSheet = true
                                            },
                                            onEditTransaction = { tx ->
                                                editingTransaction = tx
                                                showAddSheet = true
                                            },
                                        )
                                    }
                                    MainTab.ANALYTICS -> {
                                        AnalyticsScreen(
                                            viewModel = viewModel,
                                            period = selectedPeriod,
                                            customRange = customRange,
                                            periodTransactions = filteredTransactions,
                                            allTransactions = activeTransactions,
                                            categories = categories,
                                            summary = periodSummary,
                                            currencySymbol = currency.symbol,
                                        )
                                    }
                                    MainTab.SETTINGS -> {
                                        SettingsHubScreen(
                                            currency = currency,
                                            themeMode = themeMode,
                                            categoriesCount = categories.size,
                                            sheetsConnected = sheetsConnected,
                                            activeReportsCount = schedules.count { it.enabled },
                                            lockEnabled = lockEnabled,
                                            onOpenCategories = { subScreen = SettingsSubScreen.CATEGORIES },
                                            onOpenImport = { subScreen = SettingsSubScreen.IMPORT },
                                            onOpenSheets = { subScreen = SettingsSubScreen.SHEETS },
                                            onOpenReports = { subScreen = SettingsSubScreen.REPORTS },
                                            onOpenSecurity = { subScreen = SettingsSubScreen.SECURITY },
                                            onCurrencyChange = { viewModel.updatePreferences(currencyCode = it.code) },
                                            onThemeChange = { viewModel.updatePreferences(themeMode = it) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddSheet) {
        AddEditTransactionSheet(
            categories = categories,
            currencySymbol = currency.symbol,
            existing = editingTransaction,
            initialType = addInitialType,
            onDismiss = {
                showAddSheet = false
                editingTransaction = null
            },
            onSave = { id, type, amount, cat, note, dateDay ->
                viewModel.addOrUpdateTransaction(
                    existingId = id,
                    type = type,
                    amount = amount,
                    category = cat,
                    fallbackCategoryName = cat?.name ?: "Другое",
                    note = note,
                    dateEpochDay = dateDay,
                    source = editingTransaction?.entrySource ?: EntrySource.MANUAL,
                )
            },
            onDelete = { id -> viewModel.deleteTransaction(id) },
        )
    }
}
