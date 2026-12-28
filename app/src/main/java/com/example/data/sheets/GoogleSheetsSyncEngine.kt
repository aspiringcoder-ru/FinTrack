package com.example.data.sheets

import com.example.data.firebase.FinanceRepository
import com.example.data.model.CategoryCatalog
import com.example.data.model.CategoryItem
import com.example.data.model.ConflictStrategy
import com.example.data.model.EntrySource
import com.example.data.model.SyncStatus
import com.example.data.model.TransactionItem
import com.example.data.model.TransactionType
import kotlinx.coroutines.CancellationException
import retrofit2.HttpException
import java.net.URLEncoder
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.UUID

enum class SyncDirection(val labelRu: String) {
    BIDIRECTIONAL("Двухсторонняя"),
    PUSH("Отправить в таблицу"),
    PULL("Загрузить из таблицы")
}

data class SyncReport(
    val direction: SyncDirection,
    val spreadsheetId: String,
    val spreadsheetTitle: String,
    val pushedCount: Int,
    val pulledCreatedCount: Int,
    val pulledUpdatedCount: Int,
    val createdCategoriesCount: Int,
    val deletedCount: Int,
    val summaryText: String,
)

class GoogleSheetsSyncEngine(
    private val api: GoogleSheetsApi = GoogleSheetsApi.create(),
    private val repository: FinanceRepository,
) {
    private val dateFormatter = DateTimeFormatter.ISO_LOCAL_DATE

    fun extractSpreadsheetId(input: String): String {
        val trimmed = input.trim()
        val urlRegex = Regex("/spreadsheets/d/([a-zA-Z0-9\\-_]+)")
        val match = urlRegex.find(trimmed)
        return match?.groupValues?.getOrNull(1) ?: trimmed
    }

    private fun encodeRange(tabName: String, a1: String): String {
        val safeTab = tabName.replace("'", "''")
        val raw = "'$safeTab'!$a1"
        return URLEncoder.encode(raw, "UTF-8").replace("+", "%20")
    }

    suspend fun createNewSpreadsheet(
        accessToken: String,
        title: String,
        tabName: String,
    ): Result<Pair<String, String>> {
        return try {
            val bearer = "Bearer $accessToken"
            val cleanTitle = title.trim().ifEmpty { "FinTrack — Учёт финансов" }
            val cleanTab = tabName.trim().ifEmpty { "Операции" }
            val created = api.createSpreadsheet(
                bearerToken = bearer,
                body = CreateSpreadsheetRequest(
                    properties = SpreadsheetProperties(title = cleanTitle),
                    sheets = listOf(
                        SheetMeta(properties = SheetProperties(title = cleanTab)),
                        SheetMeta(properties = SheetProperties(title = SUMMARY_TAB_NAME)),
                    )
                )
            )
            val id = created.spreadsheetId
                ?: return Result.failure(IllegalStateException("API не вернул ID таблицы."))
            val resolvedTitle = created.properties?.title ?: cleanTitle
            // Initialize header row
            api.updateValues(
                bearerToken = bearer,
                spreadsheetId = id,
                range = encodeRange(cleanTab, "A1:I1"),
                body = ValueRangeRequest(values = listOf(HEADERS))
            )
            Result.success(id to resolvedTitle)
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpException) {
            Result.failure(Exception(friendlyHttpError(e)))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun synchronize(
        userId: String,
        accessToken: String,
        rawSpreadsheetId: String,
        tabName: String,
        direction: SyncDirection,
        conflictStrategy: ConflictStrategy,
        localTransactions: List<TransactionItem>,
        localCategories: List<CategoryItem>,
        currencySymbol: String,
    ): Result<SyncReport> {
        val spreadsheetId = extractSpreadsheetId(rawSpreadsheetId)
        if (spreadsheetId.isBlank() || spreadsheetId.length < 15) {
            return Result.failure(IllegalArgumentException("Укажите корректный ID или ссылку на Google Таблицу."))
        }
        val cleanTab = tabName.trim().ifEmpty { "Операции" }
        val bearer = "Bearer $accessToken"

        return try {
            // 1. Fetch spreadsheet metadata & ensure target tabs exist
            val meta = api.getSpreadsheetMetadata(bearer, spreadsheetId)
            val spreadsheetTitle = meta.properties?.title ?: "Google Таблица"
            val existingTabs = meta.sheets?.mapNotNull { it.properties?.title }.orEmpty()

            val addRequests = mutableListOf<BatchSheetRequest>()
            if (cleanTab !in existingTabs) {
                addRequests += BatchSheetRequest(addSheet = AddSheetRequest(SheetProperties(title = cleanTab)))
            }
            if (SUMMARY_TAB_NAME !in existingTabs) {
                addRequests += BatchSheetRequest(addSheet = AddSheetRequest(SheetProperties(title = SUMMARY_TAB_NAME)))
            }
            if (addRequests.isNotEmpty()) {
                api.batchUpdateSpreadsheet(
                    bearerToken = bearer,
                    spreadsheetId = spreadsheetId,
                    body = BatchUpdateSpreadsheetRequest(requests = addRequests)
                )
            }

            // 2. Pull remote rows
            val remoteResponse = try {
                api.getValues(bearer, spreadsheetId, encodeRange(cleanTab, "A1:I5000"))
            } catch (e: HttpException) {
                if (e.code() == 400) ValueRangeResponse(values = emptyList()) else throw e
            }
            val remoteRawRows = remoteResponse.values.orEmpty()
            val remoteRows = parseRemoteRows(remoteRawRows)

            val localBySyncId = localTransactions.associateBy { tx ->
                tx.syncId.ifBlank { tx.id }
            }.toMutableMap()
            val remoteBySyncId = remoteRows.associateBy { it.syncId }.toMutableMap()
            val categoryByName = localCategories.associateBy { it.name.lowercase() }.toMutableMap()

            var pulledCreated = 0
            var pulledUpdated = 0
            var createdCategories = 0
            var deletedCount = 0
            val finalMergedRows = mutableListOf<SheetRow>()
            val idsToMarkSynced = mutableListOf<String>()

            // 3. Reconcile rows present in remote sheet
            if (direction == SyncDirection.PULL || direction == SyncDirection.BIDIRECTIONAL) {
                for (remote in remoteRows) {
                    val local = localBySyncId[remote.syncId]
                    val remoteShouldWin = when {
                        local == null -> true
                        direction == SyncDirection.PULL -> true
                        conflictStrategy == ConflictStrategy.PREFER_SHEET -> true
                        conflictStrategy == ConflictStrategy.PREFER_APP -> false
                        else -> remote.updatedMs > local.clientUpdatedMs
                    }

                    if (remoteShouldWin) {
                        val cat = categoryByName[remote.categoryName.lowercase()]
                        val catId = if (cat != null) {
                            cat.id
                        } else {
                            // Auto-create custom category from imported row
                            val colorHex = CategoryCatalog.paletteHexes[categoryByName.size % CategoryCatalog.paletteHexes.size]
                            val defaultIcon = if (remote.type == TransactionType.INCOME) "payments" else "shopping_cart"
                            val createdCatId = repository.saveCategory(
                                userId = userId,
                                categoryId = null,
                                name = remote.categoryName.take(40),
                                type = remote.type,
                                iconKey = defaultIcon,
                                colorHex = colorHex,
                                monthlyBudget = 0.0,
                                sortOrder = categoryByName.size,
                            ).getOrNull() ?: "cat_other"
                            createdCategories++
                            categoryByName[remote.categoryName.lowercase()] = CategoryItem(
                                id = createdCatId,
                                userId = userId,
                                name = remote.categoryName,
                                type = remote.type.name,
                                iconKey = defaultIcon,
                                colorHex = colorHex,
                            )
                            createdCatId
                        }

                        if (local == null) {
                            if (!remote.deleted) {
                                repository.addTransaction(
                                    userId = userId,
                                    type = remote.type,
                                    amount = remote.amount,
                                    categoryId = catId,
                                    categoryName = remote.categoryName,
                                    note = remote.note,
                                    dateEpochDay = remote.dateEpochDay,
                                    source = EntrySource.SHEETS,
                                    customSyncId = remote.syncId,
                                    syncStatus = SyncStatus.SYNCED,
                                    clientUpdatedMs = remote.updatedMs.coerceAtLeast(System.currentTimeMillis()),
                                    deletedFlag = false,
                                )
                                pulledCreated++
                            }
                        } else if (hasDifference(local, remote)) {
                            repository.updateTransaction(
                                userId = userId,
                                transactionId = local.id,
                                type = remote.type,
                                amount = remote.amount,
                                categoryId = catId,
                                categoryName = remote.categoryName,
                                note = remote.note,
                                dateEpochDay = remote.dateEpochDay,
                                source = local.entrySource,
                                syncStatus = SyncStatus.SYNCED,
                                deletedFlag = remote.deleted,
                                clientUpdatedMs = remote.updatedMs.coerceAtLeast(local.clientUpdatedMs),
                            )
                            if (remote.deleted && !local.deletedFlag) deletedCount++ else pulledUpdated++
                        } else if (local.status != SyncStatus.SYNCED) {
                            idsToMarkSynced += local.id
                        }
                        if (!remote.deleted) finalMergedRows += remote
                    } else if (local != null) {
                        // Local wins
                        if (!local.deletedFlag) finalMergedRows += local.toSheetRow()
                        if (local.status != SyncStatus.SYNCED) idsToMarkSynced += local.id
                    }
                }
            }

            // 4. Collect local-only transactions (or all local transactions for PUSH)
            var pushedCount = 0
            if (direction == SyncDirection.PUSH) {
                finalMergedRows.clear()
                localTransactions.forEach { tx ->
                    if (!tx.deletedFlag) {
                        finalMergedRows += tx.toSheetRow()
                        pushedCount++
                    }
                    if (tx.status != SyncStatus.SYNCED) idsToMarkSynced += tx.id
                }
            } else if (direction == SyncDirection.BIDIRECTIONAL) {
                localTransactions.forEach { tx ->
                    val key = tx.syncId.ifBlank { tx.id }
                    if (key !in remoteBySyncId) {
                        if (!tx.deletedFlag) {
                            finalMergedRows += tx.toSheetRow()
                            pushedCount++
                        }
                        if (tx.status != SyncStatus.SYNCED) idsToMarkSynced += tx.id
                    } else {
                        val rem = remoteBySyncId[key]!!
                        if (tx.clientUpdatedMs > rem.updatedMs && conflictStrategy != ConflictStrategy.PREFER_SHEET) {
                            pushedCount++
                        }
                    }
                }
            }

            // 5. Write merged sheet rows & summary sheet on PUSH / BIDIRECTIONAL
            if (direction == SyncDirection.PUSH || direction == SyncDirection.BIDIRECTIONAL) {
                val sortedRows = finalMergedRows.sortedWith(
                    compareByDescending<SheetRow> { it.dateEpochDay }
                        .thenByDescending { it.updatedMs }
                )
                val dataValues = mutableListOf<List<String>>()
                dataValues += HEADERS
                sortedRows.forEach { row ->
                    dataValues += listOf(
                        row.syncId,
                        LocalDate.ofEpochDay(row.dateEpochDay).format(dateFormatter),
                        if (row.type == TransactionType.INCOME) "Доход" else "Расход",
                        formatPlainNumber(row.amount),
                        row.categoryName,
                        row.note,
                        row.sourceLabel,
                        row.updatedMs.toString(),
                        if (row.deleted) "ДА" else "НЕТ",
                    )
                }

                api.clearValues(bearer, spreadsheetId, encodeRange(cleanTab, "A1:I5000"))
                api.updateValues(
                    bearerToken = bearer,
                    spreadsheetId = spreadsheetId,
                    range = encodeRange(cleanTab, "A1:I${dataValues.size}"),
                    body = ValueRangeRequest(values = dataValues)
                )

                // Also refresh human-readable Pivot Summary tab
                val summaryValues = buildSummarySheetValues(sortedRows, currencySymbol)
                api.clearValues(bearer, spreadsheetId, encodeRange(SUMMARY_TAB_NAME, "A1:F500"))
                api.updateValues(
                    bearerToken = bearer,
                    spreadsheetId = spreadsheetId,
                    range = encodeRange(SUMMARY_TAB_NAME, "A1:F${summaryValues.size}"),
                    body = ValueRangeRequest(values = summaryValues)
                )
            }

            if (idsToMarkSynced.isNotEmpty()) {
                repository.markTransactionsSynced(userId, idsToMarkSynced.distinct())
            }

            val summary = buildString {
                append("Отправлено: $pushedCount")
                append(" · Новых из таблицы: $pulledCreated")
                append(" · Обновлено: $pulledUpdated")
                if (createdCategories > 0) append(" · Новых разделов: $createdCategories")
                if (deletedCount > 0) append(" · Удалено: $deletedCount")
            }

            repository.saveSyncConfig(
                userId = userId,
                spreadsheetId = spreadsheetId,
                spreadsheetTitle = spreadsheetTitle,
                sheetTabName = cleanTab,
                autoSync = true,
                conflictStrategy = conflictStrategy,
                lastSyncEpochMs = System.currentTimeMillis(),
                lastSyncSummary = summary,
                lastSyncDirection = direction.name,
            )

            Result.success(
                SyncReport(
                    direction = direction,
                    spreadsheetId = spreadsheetId,
                    spreadsheetTitle = spreadsheetTitle,
                    pushedCount = pushedCount,
                    pulledCreatedCount = pulledCreated,
                    pulledUpdatedCount = pulledUpdated,
                    createdCategoriesCount = createdCategories,
                    deletedCount = deletedCount,
                    summaryText = summary,
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: HttpException) {
            Result.failure(Exception(friendlyHttpError(e)))
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun parseRemoteRows(raw: List<List<String>>): List<SheetRow> {
        if (raw.isEmpty()) return emptyList()
        val startIndex = if (raw.first().any { it.contains("Sync", ignoreCase = true) || it.contains("Дата", ignoreCase = true) }) 1 else 0
        val parsed = mutableListOf<SheetRow>()
        for (i in startIndex until raw.size) {
            val cols = raw[i]
            if (cols.size < 4) continue
            val syncId = cols.getOrNull(0)?.trim().orEmpty()
                .ifEmpty { "sheet_${UUID.randomUUID().toString().replace("-", "").take(12)}" }
            val dateStr = cols.getOrNull(1)?.trim().orEmpty()
            val epochDay = parseDateEpochDay(dateStr)
            val typeStr = cols.getOrNull(2)?.trim().orEmpty().lowercase()
            val type = if (typeStr.contains("доход") || typeStr.contains("income") || typeStr == "+") {
                TransactionType.INCOME
            } else {
                TransactionType.EXPENSE
            }
            val amountStr = cols.getOrNull(3)?.replace(" ", "")?.replace(",", ".")?.replace(Regex("[^0-9.]"), "").orEmpty()
            val amount = amountStr.toDoubleOrNull() ?: continue
            if (amount <= 0.0 || amount > 999_999_999.0) continue
            val catName = cols.getOrNull(4)?.trim().orEmpty().ifEmpty { "Другое" }.take(60)
            val note = cols.getOrNull(5)?.trim().orEmpty().take(300)
            val sourceLabel = cols.getOrNull(6)?.trim().orEmpty().ifEmpty { "Google Таблица" }
            val updatedMs = cols.getOrNull(7)?.trim()?.toLongOrNull() ?: System.currentTimeMillis()
            val deletedRaw = cols.getOrNull(8)?.trim().orEmpty().lowercase()
            val deleted = deletedRaw == "да" || deletedRaw == "true" || deletedRaw == "1" || deletedRaw == "yes"

            parsed += SheetRow(
                syncId = syncId.take(128),
                dateEpochDay = epochDay,
                type = type,
                amount = amount,
                categoryName = catName,
                note = note,
                sourceLabel = sourceLabel,
                updatedMs = updatedMs,
                deleted = deleted,
            )
        }
        return parsed
    }

    private fun parseDateEpochDay(raw: String): Long {
        if (raw.isBlank()) return LocalDate.now().toEpochDay()
        val formats = listOf(
            DateTimeFormatter.ISO_LOCAL_DATE,
            DateTimeFormatter.ofPattern("dd.MM.yyyy"),
            DateTimeFormatter.ofPattern("dd/MM/yyyy"),
        )
        for (fmt in formats) {
            try {
                return LocalDate.parse(raw, fmt).toEpochDay()
            } catch (_: Exception) {
            }
        }
        return LocalDate.now().toEpochDay()
    }

    private fun hasDifference(local: TransactionItem, remote: SheetRow): Boolean {
        return local.txType != remote.type ||
            kotlin.math.abs(local.amount - remote.amount) > 0.009 ||
            !local.categoryName.equals(remote.categoryName, ignoreCase = true) ||
            local.note != remote.note ||
            local.dateEpochDay != remote.dateEpochDay ||
            local.deletedFlag != remote.deleted
    }

    private fun TransactionItem.toSheetRow(): SheetRow = SheetRow(
        syncId = syncId.ifBlank { id },
        dateEpochDay = dateEpochDay,
        type = txType,
        amount = amount,
        categoryName = categoryName,
        note = note,
        sourceLabel = entrySource.labelRu,
        updatedMs = clientUpdatedMs,
        deleted = deletedFlag,
    )

    private fun formatPlainNumber(value: Double): String {
        return if (value % 1.0 == 0.0) value.toLong().toString()
        else String.format(java.util.Locale.US, "%.2f", value)
    }

    private fun buildSummarySheetValues(rows: List<SheetRow>, symbol: String): List<List<String>> {
        val active = rows.filter { !it.deleted }
        val totalIncome = active.filter { it.type == TransactionType.INCOME }.sumOf { it.amount }
        val totalExpense = active.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amount }
        val balance = totalIncome - totalExpense

        val result = mutableListOf<List<String>>()
        result += listOf("FinTrack — Сводный отчёт", "Валюта: $symbol")
        result += listOf("Обновлено", LocalDate.now().format(DateTimeFormatter.ofPattern("dd.MM.yyyy")))
        result += listOf("")
        result += listOf("Показатель", "Сумма")
        result += listOf("Доходы", formatPlainNumber(totalIncome))
        result += listOf("Расходы", formatPlainNumber(totalExpense))
        result += listOf("Баланс", formatPlainNumber(balance))
        result += listOf("Операций всего", active.size.toString())
        result += listOf("")
        result += listOf("Раздел", "Тип", "Сумма", "Кол-во", "Доля %")

        val grouped = active.groupBy { it.categoryName to it.type }
            .entries
            .sortedByDescending { (_, list) -> list.sumOf { it.amount } }
        for ((key, list) in grouped) {
            val (name, type) = key
            val sum = list.sumOf { it.amount }
            val denom = if (type == TransactionType.INCOME) totalIncome else totalExpense
            val pct = if (denom > 0.0) (sum / denom * 100.0) else 0.0
            result += listOf(
                name,
                type.labelRu,
                formatPlainNumber(sum),
                list.size.toString(),
                String.format(java.util.Locale.US, "%.1f%%", pct),
            )
        }
        return result
    }

    private fun friendlyHttpError(e: HttpException): String = when (e.code()) {
        401 -> "Сессия Google Sheets истекла. Нажмите «Подключить Google» снова."
        403 -> "Нет доступа к Google Таблицам (403). Проверьте: Google Sheets API включён в Google Cloud; в OAuth consent screen добавлен scope spreadsheets; ваш аккаунт добавлен в Test users (если приложение в Testing)."
        404 -> "Таблица не найдена. Проверьте ID или ссылку на документ."
        429 -> "Превышен лимит запросов Google Sheets API. Повторите через минуту."
        else -> "Ошибка Google Sheets API (${e.code()})."
    }

    private data class SheetRow(
        val syncId: String,
        val dateEpochDay: Long,
        val type: TransactionType,
        val amount: Double,
        val categoryName: String,
        val note: String,
        val sourceLabel: String,
        val updatedMs: Long,
        val deleted: Boolean,
    )

    companion object {
        const val SUMMARY_TAB_NAME = "Сводка"
        val HEADERS = listOf(
            "SyncID",
            "Дата",
            "Тип",
            "Сумма",
            "Раздел",
            "Комментарий",
            "Источник",
            "Обновлено_мс",
            "Удалено",
        )
    }
}
