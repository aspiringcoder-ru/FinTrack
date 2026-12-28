package com.example.data.model

import androidx.annotation.Keep
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.AttachMoney
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.Checkroom
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Flight
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Laptop
import androidx.compose.material.icons.rounded.LocalCafe
import androidx.compose.material.icons.rounded.MedicalServices
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.Pets
import androidx.compose.material.icons.rounded.School
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.TrendingUp
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.Work
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class TransactionType(val labelRu: String, val shortSign: String) {
    EXPENSE("Расход", "−"),
    INCOME("Доход", "+");

    companion object {
        fun safeValueOf(raw: String?): TransactionType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: EXPENSE
    }
}

enum class EntrySource(val labelRu: String) {
    MANUAL("Вручную"),
    VOICE("Голос"),
    SHEETS("Google Таблица");

    companion object {
        fun safeValueOf(raw: String?): EntrySource =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: MANUAL
    }
}

enum class SyncStatus(val labelRu: String) {
    SYNCED("Синхр."),
    PENDING("Ожидает");

    companion object {
        fun safeValueOf(raw: String?): SyncStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: PENDING
    }
}

enum class ReportPeriod(val labelRu: String) {
    DAY("День"),
    WEEK("Неделя"),
    MONTH("Месяц"),
    YEAR("Год"),
    CUSTOM("Свой период");

    companion object {
        fun safeValueOf(raw: String?): ReportPeriod =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: MONTH
    }
}

enum class ThemeMode(val labelRu: String) {
    SYSTEM("Системная"),
    LIGHT("Светлая"),
    DARK("Тёмная");

    companion object {
        fun safeValueOf(raw: String?): ThemeMode =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: SYSTEM
    }
}

enum class ConflictStrategy(val labelRu: String, val descriptionRu: String) {
    LATEST_WINS("По дате изменения", "Сохраняется самая свежая запись"),
    PREFER_APP("Приоритет приложения", "При конфликте побеждают данные из приложения"),
    PREFER_SHEET("Приоритет таблицы", "При конфликте побеждают данные из Google Sheets");

    companion object {
        fun safeValueOf(raw: String?): ConflictStrategy =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: LATEST_WINS
    }
}

enum class CurrencyOption(val code: String, val symbol: String, val labelRu: String) {
    RUB("RUB", "₽", "Российский рубль (₽)"),
    USD("USD", "$", "Доллар США ($)"),
    EUR("EUR", "€", "Евро (€)"),
    KZT("KZT", "₸", "Казахстанский тенге (₸)");

    companion object {
        fun fromCode(code: String?): CurrencyOption =
            entries.firstOrNull { it.code.equals(code, ignoreCase = true) } ?: RUB
    }
}

enum class PivotMode(val labelRu: String) {
    BY_CATEGORY("По разделам"),
    BY_DAY("По дням"),
    BY_MONTH("По месяцам"),
    MATRIX("Матрица")
}

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String? = null,
    val currencyCode: String = "RUB",
    val themeMode: String = "SYSTEM",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class CategoryItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val type: String = "EXPENSE",
    val iconKey: String = "shopping_cart",
    val colorHex: String = "#0F6B4F",
    val monthlyBudget: Double = 0.0,
    val sortOrder: Int = 0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val txType: TransactionType get() = TransactionType.safeValueOf(type)
}

@Keep
@IgnoreExtraProperties
data class TransactionItem(
    @DocumentId val id: String = "",
    val userId: String = "",
    val type: String = "EXPENSE",
    val amount: Double = 0.0,
    val categoryId: String = "",
    val categoryName: String = "",
    val note: String = "",
    val dateEpochDay: Long = 0L,
    val source: String = "MANUAL",
    val syncId: String = "",
    val syncStatus: String = "PENDING",
    val deletedFlag: Boolean = false,
    val clientUpdatedMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val txType: TransactionType get() = TransactionType.safeValueOf(type)
    val entrySource: EntrySource get() = EntrySource.safeValueOf(source)
    val status: SyncStatus get() = SyncStatus.safeValueOf(syncStatus)
}

@Keep
@IgnoreExtraProperties
data class ReportSchedule(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val periodType: String = "WEEK",
    val customStartDay: Long? = null,
    val customEndDay: Long? = null,
    val hour: Int = 20,
    val minute: Int = 0,
    val enabled: Boolean = true,
    val includeIncome: Boolean = true,
    val includeExpense: Boolean = true,
    val includeBalance: Boolean = true,
    val includeTopCategories: Boolean = true,
    val includeBudgets: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val period: ReportPeriod get() = ReportPeriod.safeValueOf(periodType)
}

@Keep
@IgnoreExtraProperties
data class SyncConfig(
    @DocumentId val id: String = "",
    val userId: String = "",
    val spreadsheetId: String = "",
    val spreadsheetTitle: String = "",
    val sheetTabName: String = "Операции",
    val autoSync: Boolean = false,
    val conflictStrategy: String = "LATEST_WINS",
    val lastSyncEpochMs: Long = 0L,
    val lastSyncSummary: String = "",
    val lastSyncDirection: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val strategy: ConflictStrategy get() = ConflictStrategy.safeValueOf(conflictStrategy)
}

data class CategoryPreset(
    val id: String,
    val name: String,
    val type: TransactionType,
    val iconKey: String,
    val colorHex: String,
    val monthlyBudget: Double,
)

object CategoryCatalog {
    val icons: List<Pair<String, ImageVector>> = listOf(
        "shopping_cart" to Icons.Rounded.ShoppingCart,
        "directions_car" to Icons.Rounded.DirectionsCar,
        "cafe" to Icons.Rounded.LocalCafe,
        "home" to Icons.Rounded.Home,
        "health" to Icons.Rounded.MedicalServices,
        "movie" to Icons.Rounded.Movie,
        "shopping_bag" to Icons.Rounded.ShoppingBag,
        "checkroom" to Icons.Rounded.Checkroom,
        "wifi" to Icons.Rounded.Wifi,
        "flight" to Icons.Rounded.Flight,
        "school" to Icons.Rounded.School,
        "pets" to Icons.Rounded.Pets,
        "games" to Icons.Rounded.SportsEsports,
        "work" to Icons.Rounded.Work,
        "trending_up" to Icons.Rounded.TrendingUp,
        "laptop" to Icons.Rounded.Laptop,
        "gift" to Icons.Rounded.CardGiftcard,
        "payments" to Icons.Rounded.Payments,
        "bank" to Icons.Rounded.AccountBalance,
        "wallet" to Icons.Rounded.AccountBalanceWallet,
        "money" to Icons.Rounded.AttachMoney,
    )

    val paletteHexes: List<String> = listOf(
        "#0F6B4F",
        "#1E8E6A",
        "#2C6FB8",
        "#5E5CE6",
        "#D9822B",
        "#C94A4A",
        "#B84F82",
        "#00838F",
        "#6C7A72",
        "#8C6621",
    )

    fun iconFor(key: String): ImageVector =
        icons.firstOrNull { it.first == key }?.second ?: Icons.Rounded.AccountBalanceWallet

    fun colorFor(hex: String): Color = try {
        Color(android.graphics.Color.parseColor(hex))
    } catch (_: Exception) {
        Color(0xFF0F6B4F)
    }

    val defaultPresets: List<CategoryPreset> = listOf(
        // Expense categories
        CategoryPreset("cat_food", "Продукты", TransactionType.EXPENSE, "shopping_cart", "#0F6B4F", 30000.0),
        CategoryPreset("cat_cafe", "Кафе и рестораны", TransactionType.EXPENSE, "cafe", "#D9822B", 12000.0),
        CategoryPreset("cat_transport", "Транспорт", TransactionType.EXPENSE, "directions_car", "#2C6FB8", 10000.0),
        CategoryPreset("cat_home", "Дом и ЖКХ", TransactionType.EXPENSE, "home", "#00838F", 20000.0),
        CategoryPreset("cat_health", "Здоровье", TransactionType.EXPENSE, "health", "#C94A4A", 8000.0),
        CategoryPreset("cat_leisure", "Развлечения", TransactionType.EXPENSE, "movie", "#5E5CE6", 10000.0),
        CategoryPreset("cat_clothes", "Одежда и покупки", TransactionType.EXPENSE, "shopping_bag", "#B84F82", 15000.0),
        CategoryPreset("cat_subs", "Подписки и связь", TransactionType.EXPENSE, "wifi", "#6C7A72", 3000.0),
        // Income categories
        CategoryPreset("cat_salary", "Зарплата", TransactionType.INCOME, "work", "#0D8A5F", 0.0),
        CategoryPreset("cat_freelance", "Фриланс", TransactionType.INCOME, "laptop", "#2C6FB8", 0.0),
        CategoryPreset("cat_invest", "Инвестиции", TransactionType.INCOME, "trending_up", "#8C6621", 0.0),
        CategoryPreset("cat_gift_in", "Подарки и кэшбэк", TransactionType.INCOME, "gift", "#B84F82", 0.0),
    )
}
