package com.example.data.sheets

import com.example.data.model.CategoryItem
import com.example.data.model.TransactionItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.util.concurrent.TimeUnit

data class BackupReport(
    val transactionsCount: Int,
    val categoriesCount: Int,
    val exportedAtMs: Long,
    val summaryText: String,
)

class GoogleSheetsBackupEngine(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .build(),
) {
    suspend fun sendBackup(
        url: String,
        transactions: List<TransactionItem>,
        categories: List<CategoryItem>,
    ): Result<BackupReport> = withContext(Dispatchers.IO) {
        val cleanUrl = url.trim()
        if (cleanUrl.isBlank()) {
            return@withContext Result.failure(IllegalArgumentException("Укажите ссылку веб-приложения Apps Script."))
        }
        if (!cleanUrl.startsWith("https://script.google.com/")) {
            return@withContext Result.failure(IllegalArgumentException("Нужна ссылка веб-приложения Apps Script (https://script.google.com/macros/s/.../exec), а не ссылка на таблицу."))
        }
        try {
            val active = transactions.filter { !it.deletedFlag }
            val payload = JSONObject().apply {
                put("version", 2)
                put("exportedAtMs", System.currentTimeMillis())
                put("categories", JSONArray().apply {
                    categories.forEach { category ->
                        put(JSONObject().apply {
                            put("id", category.id)
                            put("name", category.name)
                            put("type", category.txType.name)
                            put("iconKey", category.iconKey)
                            put("colorHex", category.colorHex)
                            put("monthlyBudget", category.monthlyBudget)
                        })
                    }
                })
                put("transactions", JSONArray().apply {
                    active.forEach { tx ->
                        put(JSONObject().apply {
                            put("syncId", tx.syncId.ifBlank { tx.id })
                            put("date", LocalDate.ofEpochDay(tx.dateEpochDay).toString())
                            put("type", tx.txType.name)
                            put("amount", tx.amount)
                            put("categoryId", tx.categoryId)
                            put("categoryName", tx.categoryName)
                            put("note", tx.note)
                            put("source", tx.entrySource.name)
                            put("updatedAtMs", tx.clientUpdatedMs)
                        })
                    }
                })
            }
            val request = Request.Builder()
                .url(cleanUrl)
                .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .build()
            client.newCall(request).execute().use { response ->
                val bodyText = response.body?.string().orEmpty()
                if (!response.isSuccessful) {
                    return@withContext Result.failure(
                        IllegalStateException("Apps Script вернул HTTP ${response.code}: ${bodyText.take(200)}")
                    )
                }
                val json = try {
                    JSONObject(bodyText)
                } catch (_: Exception) {
                    null
                }
                if (json?.optBoolean("ok", false) == true) {
                    val txCount = json.optInt("transactions", active.size)
                    val catCount = json.optInt("categories", categories.size)
                    val report = BackupReport(
                        transactionsCount = txCount,
                        categoriesCount = catCount,
                        exportedAtMs = System.currentTimeMillis(),
                        summaryText = "Отправлено: $txCount операций · категорий: $catCount",
                    )
                    Result.success(report)
                } else {
                    val details = json?.optString("error").orEmpty()
                    Result.failure(
                        IllegalStateException(
                            if (details.isBlank()) "Некорректный ответ Apps Script: ${bodyText.take(200)}"
                            else "Apps Script: $details"
                        )
                    )
                }
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
