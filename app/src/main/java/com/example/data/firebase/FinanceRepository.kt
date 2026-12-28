package com.example.data.firebase

import android.content.Context
import com.example.R
import com.example.data.model.CategoryCatalog
import com.example.data.importer.LegacyImportTransaction
import com.example.data.model.CategoryItem
import com.example.data.model.CategoryPreset
import com.example.data.model.ConflictStrategy
import com.example.data.model.EntrySource
import com.example.data.model.ReportSchedule
import com.example.data.model.SyncConfig
import com.example.data.model.SyncStatus
import com.example.data.model.TransactionItem
import com.example.data.model.TransactionType
import com.example.data.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.UUID

class FinanceRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(expectedUid: String? = null): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("Необходимо войти через Google.")
        if (expectedUid != null && uid != expectedUid) {
            throw IllegalStateException("Аккаунт изменён; операция отменена.")
        }
        return uid
    }

    private fun userDoc(uid: String) = db.collection("users").document(uid)

    // --- Real-time Streams ---

    fun observeProfile(userId: String): Flow<UserProfile?> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid"
        emitAll(
            userDoc(uid).snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            UserProfile::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else null
                }
                .catch { error ->
                    logStreamError(error, OperationType.GET, path, uid)
                    throw error
                }
        )
    }

    fun observeCategories(userId: String): Flow<List<CategoryItem>> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid/categories"
        emitAll(
            userDoc(uid).collection("categories").snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CategoryItem::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(compareBy<CategoryItem> { it.type }.thenBy { it.sortOrder }.thenBy { it.name })
                }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeTransactions(userId: String): Flow<List<TransactionItem>> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid/transactions"
        emitAll(
            userDoc(uid).collection("transactions").snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        TransactionItem::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedWith(
                        compareByDescending<TransactionItem> { it.dateEpochDay }
                            .thenByDescending { it.clientUpdatedMs }
                    )
                }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeReportSchedules(userId: String): Flow<List<ReportSchedule>> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid/reportSchedules"
        emitAll(
            userDoc(uid).collection("reportSchedules").snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        ReportSchedule::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedBy { it.hour * 60 + it.minute }
                }
                .catch { error ->
                    logStreamError(error, OperationType.LIST, path, uid)
                    throw error
                }
        )
    }

    fun observeSyncConfig(userId: String): Flow<SyncConfig?> = flow {
        val uid = requireUserId(userId)
        val path = "users/$uid/syncConfig/$SYNC_CONFIG_DOC_ID"
        emitAll(
            userDoc(uid).collection("syncConfig").document(SYNC_CONFIG_DOC_ID).snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            SyncConfig::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else null
                }
                .catch { error ->
                    logStreamError(error, OperationType.GET, path, uid)
                    throw error
                }
        )
    }

    private fun logStreamError(error: Throwable, op: OperationType, path: String, uid: String) {
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) return
        val exceptionToLog = firestoreError ?: (error as? Exception)
        if (exceptionToLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(exceptionToLog, op, path)
        }
    }

    // --- Initialization ---

    suspend fun ensureDefaults(userId: String, displayName: String?): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId(userId)
            val profileRef = userDoc(uid)
            val profileSnap = profileRef.get().await()
            if (!profileSnap.exists()) {
                val payload = mapOf(
                    "userId" to uid,
                    "displayName" to displayName?.trim()?.take(80)?.ifEmpty { null },
                    "currencyCode" to "RUB",
                    "themeMode" to "SYSTEM",
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                ).filterValues { it != null }
                profileRef.set(payload).await()
            }

            val categoriesSnap = profileRef.collection("categories").get().await()
            val existingCategories = categoriesSnap.documents.mapNotNull { it.toObject(CategoryItem::class.java) }
            val legacyCategoryIds = setOf(
                "cat_food", "cat_cafe", "cat_transport", "cat_home", "cat_health", "cat_leisure",
                "cat_clothes", "cat_subs", "cat_salary", "cat_freelance", "cat_invest", "cat_gift_in"
            )
            val legacyCategoryNames = setOf(
                "Продукты", "Кафе и рестораны", "Транспорт", "Дом и ЖКХ", "Здоровье", "Развлечения",
                "Одежда и покупки", "Подписки и связь", "Зарплата", "Фриланс", "Инвестиции", "Подарки и кэшбэк"
            )
            val isLegacyDefaultSet = existingCategories.size == legacyCategoryIds.size &&
                existingCategories.map { it.id }.toSet() == legacyCategoryIds &&
                existingCategories.map { it.name }.toSet() == legacyCategoryNames

            if (categoriesSnap.isEmpty || isLegacyDefaultSet) {
                val batch = db.batch()
                if (isLegacyDefaultSet) {
                    categoriesSnap.documents.forEach { batch.delete(it.reference) }
                    val legacyToNew = mapOf(
                        "cat_transport" to ("cat_expense_fuel" to "Бензин"),
                        "cat_home" to ("cat_expense_apartment" to "Квартира"),
                        "cat_salary" to ("cat_income_salary" to "Заработная плата"),
                    )
                    val txSnap = profileRef.collection("transactions").get().await()
                    txSnap.documents.forEach { doc ->
                        val catId = doc.getString("categoryId").orEmpty()
                        val target = legacyToNew[catId]
                        if (target != null) {
                            val currentName = doc.getString("categoryName")
                            if (currentName != target.second || doc.getString("categoryId") != target.first) {
                                batch.update(
                                    doc.reference,
                                    mapOf(
                                        "categoryId" to target.first,
                                        "categoryName" to target.second,
                                        "syncStatus" to SyncStatus.PENDING.name,
                                        "clientUpdatedMs" to System.currentTimeMillis(),
                                        "updatedAt" to FieldValue.serverTimestamp(),
                                    )
                                )
                            }
                        }
                    }
                }
                CategoryCatalog.defaultPresets.forEachIndexed { index, preset ->
                    val docRef = profileRef.collection("categories").document(preset.id)
                    batch.set(
                        docRef,
                        mapOf(
                            "userId" to uid,
                            "name" to preset.name,
                            "type" to preset.type.name,
                            "iconKey" to preset.iconKey,
                            "colorHex" to preset.colorHex,
                            "monthlyBudget" to preset.monthlyBudget,
                            "sortOrder" to index,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    )
                }
                batch.commit().await()
            }

            val syncDocRef = profileRef.collection("syncConfig").document(SYNC_CONFIG_DOC_ID)
            val syncSnap = syncDocRef.get().await()
            if (!syncSnap.exists()) {
                syncDocRef.set(
                    mapOf(
                        "userId" to uid,
                        "spreadsheetId" to "",
                        "spreadsheetTitle" to "",
                        "sheetTabName" to "Операции",
                        "autoSync" to false,
                        "conflictStrategy" to ConflictStrategy.LATEST_WINS.name,
                        "lastSyncEpochMs" to 0L,
                        "lastSyncSummary" to "",
                        "lastSyncDirection" to "",
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }

            val reportsSnap = profileRef.collection("reportSchedules").get().await()
            if (reportsSnap.isEmpty) {
                val defaultReportRef = profileRef.collection("reportSchedules").document("rep_weekly_default")
                defaultReportRef.set(
                    mapOf(
                        "userId" to uid,
                        "title" to "Еженедельная сводка",
                        "periodType" to "WEEK",
                        "hour" to 20,
                        "minute" to 0,
                        "enabled" to false,
                        "includeIncome" to true,
                        "includeExpense" to true,
                        "includeBalance" to true,
                        "includeTopCategories" to true,
                        "includeBudgets" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun importLegacyData(
        userId: String,
        newCategories: List<CategoryPreset>,
        startSortOrder: Int,
        transactions: List<LegacyImportTransaction>,
    ): Result<Int> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId(userId)
            val profileRef = userDoc(uid)
            if (newCategories.isNotEmpty()) {
                val batch = db.batch()
                newCategories.forEachIndexed { index, preset ->
                    val docRef = profileRef.collection("categories").document(preset.id)
                    batch.set(
                        docRef,
                        mapOf(
                            "userId" to uid,
                            "name" to preset.name,
                            "type" to preset.type.name,
                            "iconKey" to preset.iconKey,
                            "colorHex" to preset.colorHex,
                            "monthlyBudget" to preset.monthlyBudget,
                            "sortOrder" to startSortOrder + index,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    )
                }
                batch.commit().await()
            }
            var imported = 0
            transactions.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { tx ->
                    val docRef = profileRef.collection("transactions").document("legacy_tx_${tx.legacyId}")
                    batch.set(
                        docRef,
                        mapOf(
                            "userId" to uid,
                            "type" to tx.type.name,
                            "amount" to tx.amount,
                            "categoryId" to tx.categoryId,
                            "categoryName" to tx.categoryName,
                            "note" to tx.note,
                            "dateEpochDay" to tx.dateEpochDay,
                            "source" to EntrySource.MANUAL.name,
                            "syncId" to "legacy_${tx.legacyId}",
                            "syncStatus" to SyncStatus.PENDING.name,
                            "deletedFlag" to false,
                            "clientUpdatedMs" to System.currentTimeMillis(),
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    )
                    imported++
                }
                batch.commit().await()
            }
            Result.success(imported)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    // --- Profile Preferences ---

    suspend fun updatePreferences(
        userId: String,
        currencyCode: String? = null,
        themeMode: String? = null,
        displayName: String? = null,
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireUserId(userId)
            val updates = mutableMapOf<String, Any>("updatedAt" to FieldValue.serverTimestamp())
            if (currencyCode != null) updates["currencyCode"] = currencyCode
            if (themeMode != null) updates["themeMode"] = themeMode
            if (displayName != null) updates["displayName"] = displayName.trim().take(80)
            userDoc(uid).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- Categories CRUD ---

    suspend fun saveCategory(
        userId: String,
        categoryId: String?,
        name: String,
        type: TransactionType,
        iconKey: String,
        colorHex: String,
        monthlyBudget: Double,
        sortOrder: Int,
    ): Result<String> {
        val cleanName = name.trim().take(40)
        if (cleanName.isEmpty()) return Result.failure(IllegalArgumentException("Введите название раздела"))
        val safeBudget = monthlyBudget.coerceIn(0.0, 999_999_999.0)
        val safeId = categoryId?.takeIf { it.isNotBlank() } ?: "cat_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val path = "users/$userId/categories/$safeId"
        return try {
            val uid = requireUserId(userId)
            val docRef = userDoc(uid).collection("categories").document(safeId)
            if (categoryId.isNullOrBlank()) {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "name" to cleanName,
                        "type" to type.name,
                        "iconKey" to iconKey.take(32),
                        "colorHex" to colorHex.take(9),
                        "monthlyBudget" to safeBudget,
                        "sortOrder" to sortOrder.coerceIn(0, 10000),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            } else {
                docRef.update(
                    mapOf(
                        "name" to cleanName,
                        "type" to type.name,
                        "iconKey" to iconKey.take(32),
                        "colorHex" to colorHex.take(9),
                        "monthlyBudget" to safeBudget,
                        "sortOrder" to sortOrder.coerceIn(0, 10000),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(safeId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteCategory(userId: String, categoryId: String): Result<Unit> {
        val path = "users/$userId/categories/$categoryId"
        return try {
            val uid = requireUserId(userId)
            require(categoryId.isNotBlank())
            userDoc(uid).collection("categories").document(categoryId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Transactions CRUD ---

    suspend fun addTransaction(
        userId: String,
        type: TransactionType,
        amount: Double,
        categoryId: String,
        categoryName: String,
        note: String,
        dateEpochDay: Long,
        source: EntrySource,
        customSyncId: String? = null,
        syncStatus: SyncStatus = SyncStatus.PENDING,
        clientUpdatedMs: Long = System.currentTimeMillis(),
        deletedFlag: Boolean = false,
    ): Result<String> {
        if (amount <= 0.0 || amount > 999_999_999.0) {
            return Result.failure(IllegalArgumentException("Сумма должна быть больше 0"))
        }
        val cleanCatId = categoryId.trim().ifEmpty { "cat_other" }.take(128)
        val cleanCatName = categoryName.trim().ifEmpty { "Другое" }.take(60)
        val cleanNote = note.trim().take(300)
        val safeDocId = "tx_${UUID.randomUUID().toString().replace("-", "").take(16)}"
        val syncId = customSyncId?.takeIf { it.isNotBlank() }?.take(128) ?: safeDocId
        val path = "users/$userId/transactions/$safeDocId"
        return try {
            val uid = requireUserId(userId)
            userDoc(uid).collection("transactions").document(safeDocId).set(
                mapOf(
                    "userId" to uid,
                    "type" to type.name,
                    "amount" to amount,
                    "categoryId" to cleanCatId,
                    "categoryName" to cleanCatName,
                    "note" to cleanNote,
                    "dateEpochDay" to dateEpochDay.coerceIn(0L, 100000L),
                    "source" to source.name,
                    "syncId" to syncId,
                    "syncStatus" to syncStatus.name,
                    "deletedFlag" to deletedFlag,
                    "clientUpdatedMs" to clientUpdatedMs.coerceAtLeast(0L),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(safeDocId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateTransaction(
        userId: String,
        transactionId: String,
        type: TransactionType,
        amount: Double,
        categoryId: String,
        categoryName: String,
        note: String,
        dateEpochDay: Long,
        source: EntrySource? = null,
        syncStatus: SyncStatus = SyncStatus.PENDING,
        deletedFlag: Boolean = false,
        clientUpdatedMs: Long = System.currentTimeMillis(),
    ): Result<Unit> {
        if (amount <= 0.0 || amount > 999_999_999.0) {
            return Result.failure(IllegalArgumentException("Сумма должна быть больше 0"))
        }
        val path = "users/$userId/transactions/$transactionId"
        return try {
            val uid = requireUserId(userId)
            require(transactionId.isNotBlank())
            val updates = mutableMapOf<String, Any>(
                "type" to type.name,
                "amount" to amount,
                "categoryId" to categoryId.trim().ifEmpty { "cat_other" }.take(128),
                "categoryName" to categoryName.trim().ifEmpty { "Другое" }.take(60),
                "note" to note.trim().take(300),
                "dateEpochDay" to dateEpochDay.coerceIn(0L, 100000L),
                "syncStatus" to syncStatus.name,
                "deletedFlag" to deletedFlag,
                "clientUpdatedMs" to clientUpdatedMs.coerceAtLeast(0L),
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (source != null) updates["source"] = source.name
            userDoc(uid).collection("transactions").document(transactionId).update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun softDeleteTransaction(userId: String, transactionId: String): Result<Unit> {
        val path = "users/$userId/transactions/$transactionId"
        return try {
            val uid = requireUserId(userId)
            require(transactionId.isNotBlank())
            userDoc(uid).collection("transactions").document(transactionId).update(
                mapOf(
                    "deletedFlag" to true,
                    "syncStatus" to SyncStatus.PENDING.name,
                    "clientUpdatedMs" to System.currentTimeMillis(),
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun markTransactionsSynced(userId: String, ids: List<String>): Result<Unit> {
        if (ids.isEmpty()) return Result.success(Unit)
        val path = "users/$userId/transactions"
        return try {
            val uid = requireUserId(userId)
            val collection = userDoc(uid).collection("transactions")
            ids.chunked(400).forEach { chunk ->
                val batch = db.batch()
                chunk.forEach { id ->
                    batch.update(
                        collection.document(id),
                        mapOf(
                            "syncStatus" to SyncStatus.SYNCED.name,
                            "updatedAt" to FieldValue.serverTimestamp(),
                        )
                    )
                }
                batch.commit().await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // --- Report Schedules CRUD ---

    suspend fun saveReportSchedule(
        userId: String,
        scheduleId: String?,
        title: String,
        periodType: String,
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
    ): Result<String> {
        val cleanTitle = title.trim().take(60)
        if (cleanTitle.isEmpty()) return Result.failure(IllegalArgumentException("Укажите название отчёта"))
        val safeId = scheduleId?.takeIf { it.isNotBlank() } ?: "rep_${UUID.randomUUID().toString().replace("-", "").take(12)}"
        val path = "users/$userId/reportSchedules/$safeId"
        return try {
            val uid = requireUserId(userId)
            val docRef = userDoc(uid).collection("reportSchedules").document(safeId)
            val baseMap = mutableMapOf<String, Any?>(
                "title" to cleanTitle,
                "periodType" to periodType,
                "customStartDay" to customStartDay?.coerceIn(0L, 100000L),
                "customEndDay" to customEndDay?.coerceIn(0L, 100000L),
                "hour" to hour.coerceIn(0, 23),
                "minute" to minute.coerceIn(0, 59),
                "enabled" to enabled,
                "includeIncome" to includeIncome,
                "includeExpense" to includeExpense,
                "includeBalance" to includeBalance,
                "includeTopCategories" to includeTopCategories,
                "includeBudgets" to includeBudgets,
                "updatedAt" to FieldValue.serverTimestamp(),
            )
            if (scheduleId.isNullOrBlank()) {
                baseMap["userId"] = uid
                baseMap["createdAt"] = FieldValue.serverTimestamp()
                docRef.set(baseMap.filterValues { it != null }).await()
            } else {
                docRef.update(baseMap.filterValues { it != null }).await()
            }
            Result.success(safeId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleReportSchedule(userId: String, scheduleId: String, enabled: Boolean): Result<Unit> {
        val path = "users/$userId/reportSchedules/$scheduleId"
        return try {
            val uid = requireUserId(userId)
            userDoc(uid).collection("reportSchedules").document(scheduleId).update(
                mapOf(
                    "enabled" to enabled,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteReportSchedule(userId: String, scheduleId: String): Result<Unit> {
        val path = "users/$userId/reportSchedules/$scheduleId"
        return try {
            val uid = requireUserId(userId)
            userDoc(uid).collection("reportSchedules").document(scheduleId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- Sync Config ---

    suspend fun saveSyncConfig(
        userId: String,
        spreadsheetId: String,
        spreadsheetTitle: String,
        sheetTabName: String,
        autoSync: Boolean,
        conflictStrategy: ConflictStrategy,
        lastSyncEpochMs: Long? = null,
        lastSyncSummary: String? = null,
        lastSyncDirection: String? = null,
    ): Result<Unit> {
        val path = "users/$userId/syncConfig/$SYNC_CONFIG_DOC_ID"
        return try {
            val uid = requireUserId(userId)
            val docRef = userDoc(uid).collection("syncConfig").document(SYNC_CONFIG_DOC_ID)
            val snap = docRef.get().await()
            val cleanTab = sheetTabName.trim().ifEmpty { "Операции" }.take(60)
            if (!snap.exists()) {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "spreadsheetId" to spreadsheetId.trim().take(200),
                        "spreadsheetTitle" to spreadsheetTitle.trim().take(120),
                        "sheetTabName" to cleanTab,
                        "autoSync" to autoSync,
                        "conflictStrategy" to conflictStrategy.name,
                        "lastSyncEpochMs" to (lastSyncEpochMs ?: 0L).coerceAtLeast(0L),
                        "lastSyncSummary" to (lastSyncSummary ?: "").take(300),
                        "lastSyncDirection" to (lastSyncDirection ?: "").take(30),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            } else {
                val updates = mutableMapOf<String, Any>(
                    "spreadsheetId" to spreadsheetId.trim().take(200),
                    "spreadsheetTitle" to spreadsheetTitle.trim().take(120),
                    "sheetTabName" to cleanTab,
                    "autoSync" to autoSync,
                    "conflictStrategy" to conflictStrategy.name,
                    "updatedAt" to FieldValue.serverTimestamp(),
                )
                if (lastSyncEpochMs != null) updates["lastSyncEpochMs"] = lastSyncEpochMs.coerceAtLeast(0L)
                if (lastSyncSummary != null) updates["lastSyncSummary"] = lastSyncSummary.take(300)
                if (lastSyncDirection != null) updates["lastSyncDirection"] = lastSyncDirection.take(30)
                docRef.update(updates).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    companion object {
        const val SYNC_CONFIG_DOC_ID = "google_sheets"
    }
}
