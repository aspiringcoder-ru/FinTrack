package com.example.data.importer

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import com.example.data.model.TransactionType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.time.LocalDate
import java.time.format.DateTimeParseException

data class LegacyCategory(
    val id: Long,
    val name: String,
    val income: Boolean,
)

data class LegacyPayment(
    val id: Long,
    val income: Boolean,
    val amount: Double,
    val categoryId: Long,
    val dateEpochDay: Long,
    val note: String,
)

data class LegacyImportData(
    val categories: List<LegacyCategory>,
    val payments: List<LegacyPayment>,
    val skipped: Int,
)

data class LegacyImportTransaction(
    val legacyId: Long,
    val type: TransactionType,
    val amount: Double,
    val categoryId: String,
    val categoryName: String,
    val note: String,
    val dateEpochDay: Long,
)

object LegacyMmDbImporter {
    suspend fun parse(context: Context, uri: Uri): Result<LegacyImportData> = withContext(Dispatchers.IO) {
        val tempFile = File(context.cacheDir, "legacy-mmdb-import.db")
        var db: SQLiteDatabase? = null
        try {
            context.contentResolver.openInputStream(uri)?.use { input ->
                tempFile.outputStream().use { output -> input.copyTo(output) }
            } ?: return@withContext Result.failure(IllegalArgumentException("Не удалось прочитать файл базы."))

            db = SQLiteDatabase.openDatabase(tempFile.absolutePath, null, SQLiteDatabase.OPEN_READONLY)
            val categories = mutableListOf<LegacyCategory>()
            val payments = mutableListOf<LegacyPayment>()
            var skipped = 0

            db.rawQuery("SELECT id, name, f_in FROM cats", null).use { cursor ->
                while (cursor.moveToNext()) {
                    val id = cursor.getLong(0)
                    val name = cursor.getString(1)?.trim().orEmpty()
                    val income = cursor.getInt(2) != 0
                    if (id > 0 && name.isNotEmpty()) {
                        categories += LegacyCategory(id, name, income)
                    }
                }
            }

            val knownCategoryIds = categories.map { it.id }.toSet()
            db.rawQuery("SELECT id, f_in, sum, cat_id, dt, comment FROM pays", null).use { cursor ->
                while (cursor.moveToNext()) {
                    val id = cursor.getLong(0)
                    val income = cursor.getInt(1) != 0
                    val amount = cursor.getDouble(2)
                    val catId = cursor.getLong(3)
                    val dateText = cursor.getString(4)?.trim().orEmpty()
                    val note = cursor.getString(5)?.trim().orEmpty()
                    if (amount <= 0.0 || catId !in knownCategoryIds) {
                        skipped++
                        continue
                    }
                    val date = try {
                        LocalDate.parse(dateText)
                    } catch (_: DateTimeParseException) {
                        null
                    }
                    if (date == null) {
                        skipped++
                        continue
                    }
                    payments += LegacyPayment(
                        id = id,
                        income = income,
                        amount = amount,
                        categoryId = catId,
                        dateEpochDay = date.toEpochDay(),
                        note = note.take(300),
                    )
                }
            }

            db.close()
            db = null
            Result.success(LegacyImportData(categories, payments, skipped))
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            db?.close()
            tempFile.delete()
        }
    }
}
