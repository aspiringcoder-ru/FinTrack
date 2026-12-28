package com.example.voice

import com.example.data.model.CategoryItem
import com.example.data.model.ReportPeriod
import com.example.data.model.TransactionType
import java.time.LocalDate
import java.util.Locale

sealed interface VoiceParseOutcome {
    data class TransactionParsed(
        val rawText: String,
        val type: TransactionType,
        val amount: Double,
        val matchedCategory: CategoryItem?,
        val suggestedCategoryName: String,
        val note: String,
        val dateEpochDay: Long,
        val confidence: Float,
    ) : VoiceParseOutcome

    data class QueryParsed(
        val rawText: String,
        val period: ReportPeriod,
        val queryType: QueryKind,
    ) : VoiceParseOutcome

    data class NeedsAmount(
        val rawText: String,
        val type: TransactionType,
        val matchedCategory: CategoryItem?,
        val note: String,
        val dateEpochDay: Long,
    ) : VoiceParseOutcome
}

enum class QueryKind {
    EXPENSE,
    INCOME,
    BALANCE,
}

object RussianVoiceParser {

    private val incomeKeywords = listOf(
        "доход", "зарплат", "аванс", "преми", "получил", "пришл", "приход", "заработал",
        "перевели", "зачислен", "вернул", "возврат", "кэшбэк", "кешбэк", "дивиденд",
        "процент", "фриланс", "продаж", "продал", "подарил", "выручк", "гонорар", "стипенди"
    )

    private val expenseKeywords = listOf(
        "потратил", "купил", "оплатил", "заплатил", "перевёл", "перевел", "расход",
        "минус", "списал", "снял", "выплатил", "покупк", "счёт", "счет", "чек"
    )

    private val queryKeywords = listOf(
        "сколько", "какой баланс", "покажи баланс", "итого", "статистик", "отчёт", "отчет"
    )

    private val synonymMap: Map<String, List<String>> = mapOf(
        "продукты" to listOf("еда", "еду", "еды", "продукт", "супермаркет", "пятёрочк", "пятерочк", "вкусвилл", "магнит", "перекрёсток", "перекресток", "ашан", "лента", "хлеб", "молок", "мяс", "овощ", "фрукт", "бакале"),
        "кафе" to listOf("кофе", "кофейн", "ресторан", "обед", "ужин", "завтрак", "бизнес", "ланч", "бургер", "пицц", "суши", "роллы", "бар", "столов", "старбакс", "вкусно", "додо", "доставк"),
        "транспорт" to listOf("такси", "убер", "яндекс го", "метро", "автобус", "трамва", "электричк", "поезд", "бензин", "заправк", "топлив", "каршеринг", "парковк", "проезд", "мойк", "шиномонтаж", "билет"),
        "дом" to listOf("жкх", "квартир", "аренд", "ипотек", "коммунал", "электричеств", "свет", "вод", "газ", "отоплен", "интернет", "мебел", "ремонт", "уборк", "бытов", "хозтовар"),
        "здоровье" to listOf("аптек", "лекарств", "врач", "клиник", "стоматолог", "анализ", "больниц", "витамин", "таблетк", "спортзал", "фитнес", "тренер", "массаж"),
        "развлечения" to listOf("кино", "театр", "концерт", "игр", "парк", "музе", "билет", "боулинг", "кальян", "клуб", "хобби", "книг"),
        "одежда" to listOf("одежд", "обув", "кроссовк", "куртк", "джинс", "футболк", "плать", "вайлдберриз", "wb", "озон", "ozon", "маркет", "косметик", "парфюм", "шопинг"),
        "подписки" to listOf("подписк", "связь", "телефон", "мобильн", "мтс", "мегафон", "билайн", "теле2", "яндекс плюс", "музык", "спотифай", "облако", "vpn"),
        "зарплата" to listOf("зарплат", "зп", "аванс", "преми", "оклад", "бонус"),
        "фриланс" to listOf("фриланс", "заказ", "проект", "клиент", "гонорар", "услуг", "подработк"),
        "инвестиции" to listOf("инвестиц", "дивиденд", "купон", "акци", "облигац", "вклад", "депозит", "процент", "брокер"),
        "подарки" to listOf("подар", "кэшбэк", "кешбэк", "возврат", "нашли", "перевели")
    )

    private val numberWords = mapOf(
        "ноль" to 0.0, "один" to 1.0, "одна" to 1.0, "одну" to 1.0,
        "два" to 2.0, "две" to 2.0, "три" to 3.0, "четыре" to 4.0,
        "пять" to 5.0, "шесть" to 6.0, "семь" to 7.0, "восемь" to 8.0, "девять" to 9.0,
        "десять" to 10.0, "одиннадцать" to 11.0, "двенадцать" to 12.0, "тринадцать" to 13.0,
        "четырнадцать" to 14.0, "пятнадцать" to 15.0, "шестнадцать" to 16.0,
        "семнадцать" to 17.0, "восемнадцать" to 18.0, "девятнадцать" to 19.0,
        "двадцать" to 20.0, "тридцать" to 30.0, "сорок" to 40.0,
        "пятьдесят" to 50.0, "шестьдесят" to 60.0, "семьдесят" to 70.0,
        "восемьдесят" to 80.0, "девяносто" to 90.0,
        "сто" to 100.0, "двести" to 200.0, "триста" to 300.0, "четыреста" to 400.0,
        "пятьсот" to 500.0, "шестьсот" to 600.0, "семьсот" to 700.0,
        "восемьсот" to 800.0, "девятьсот" to 900.0,
    )

    fun parse(rawInput: String, categories: List<CategoryItem>, today: LocalDate = LocalDate.now()): VoiceParseOutcome {
        val raw = rawInput.trim()
        val lower = raw.lowercase(Locale("ru"))

        // 1. Check if it's a query command ("сколько потратил за месяц")
        if (queryKeywords.any { lower.contains(it) }) {
            val period = when {
                lower.contains("сегодня") || lower.contains("день") -> ReportPeriod.DAY
                lower.contains("недел") -> ReportPeriod.WEEK
                lower.contains("год") -> ReportPeriod.YEAR
                else -> ReportPeriod.MONTH
            }
            val kind = when {
                lower.contains("баланс") || lower.contains("остат") -> QueryKind.BALANCE
                lower.contains("доход") || lower.contains("заработ") || lower.contains("пришл") -> QueryKind.INCOME
                else -> QueryKind.EXPENSE
            }
            return VoiceParseOutcome.QueryParsed(raw, period, kind)
        }

        // 2. Parse date
        val dateEpochDay = parseDate(lower, today).toEpochDay()

        // 3. Parse amount (digits first, then Russian words)
        val (amount, textWithoutAmount) = extractAmount(lower)

        // 4. Determine type & match category
        val explicitIncome = incomeKeywords.any { lower.contains(it) }
        val explicitExpense = expenseKeywords.any { lower.contains(it) }

        val matchedCategory = matchCategory(lower, categories, preferIncome = explicitIncome && !explicitExpense)
        val type = when {
            explicitIncome && !explicitExpense -> TransactionType.INCOME
            explicitExpense && !explicitIncome -> TransactionType.EXPENSE
            matchedCategory != null -> matchedCategory.txType
            else -> TransactionType.EXPENSE
        }

        // 5. Build clean note
        val note = cleanNote(textWithoutAmount, raw)

        return if (amount != null && amount > 0.0) {
            val confidence = when {
                matchedCategory != null && (explicitIncome || explicitExpense) -> 0.96f
                matchedCategory != null -> 0.88f
                explicitIncome || explicitExpense -> 0.78f
                else -> 0.68f
            }
            VoiceParseOutcome.TransactionParsed(
                rawText = raw,
                type = type,
                amount = amount,
                matchedCategory = matchedCategory,
                suggestedCategoryName = matchedCategory?.name ?: if (type == TransactionType.INCOME) "Прочие доходы" else "Другое",
                note = note,
                dateEpochDay = dateEpochDay,
                confidence = confidence,
            )
        } else {
            VoiceParseOutcome.NeedsAmount(
                rawText = raw,
                type = type,
                matchedCategory = matchedCategory,
                note = note,
                dateEpochDay = dateEpochDay,
            )
        }
    }

    private fun parseDate(lower: String, today: LocalDate): LocalDate {
        if (lower.contains("позавчера")) return today.minusDays(2)
        if (lower.contains("вчера")) return today.minusDays(1)
        if (lower.contains("сегодня")) return today

        Regex("(\\d+)\\s*(?:дн|день|дней|дня)\\s*назад").find(lower)?.let { match ->
            val days = match.groupValues[1].toLongOrNull() ?: 0L
            if (days in 1L..365L) return today.minusDays(days)
        }

        Regex("(\\d{1,2})\\.(\\d{1,2})(?:\\.(\\d{2,4}))?").find(lower)?.let { match ->
            val d = match.groupValues[1].toIntOrNull()
            val m = match.groupValues[2].toIntOrNull()
            val yRaw = match.groupValues[3].toIntOrNull()
            val y = when {
                yRaw == null -> today.year
                yRaw < 100 -> 2000 + yRaw
                else -> yRaw
            }
            if (d != null && m != null) {
                try {
                    return LocalDate.of(y, m, d)
                } catch (_: Exception) {
                }
            }
        }
        return today
    }

    private fun extractAmount(lower: String): Pair<Double?, String> {
        // Normalize "полторы тысячи" / "две с половиной тысячи"
        val normalized = lower
            .replace("полторы тысячи", "1500")
            .replace("полторы тыщи", "1500")
            .replace("полтора", "1500")
            .replace("с половиной тысяч", ".5 тысяч")
            .replace("тысячу", "тысяча")
            .replace("тыщи", "тысячи")
            .replace("тысяч", "тысяч")
            .replace("₽", " ")
            .replace("рублей", " ")
            .replace("рубля", " ")
            .replace("рубль", " ")
            .replace("руб.", " ")
            .replace("руб", " ")
            .replace("тенге", " ")
            .replace("долларов", " ")
            .replace("евро", " ")

        // Digit pattern with optional space separators & multiplier ("2.5к", "15 тыс", "1 250,50")
        val digitPattern = Regex("""(\d{1,3}(?:[\s\u00A0]\d{3})+(?:[.,]\d{1,2})?|\d{1,3}(?:\.\d{3})+(?:,\d{1,2})?|\d+(?:[.,]\d{1,2})?)\s*(к|k|тыс\.?|тысяч[аи]?|млн\.?|миллион[ао]в?)?""")
        val matches = digitPattern.findAll(normalized).toList()
        val chosen = matches.firstOrNull { m ->
            // Avoid matching day numbers in "3 дня назад" or "15.05"
            val after = normalized.substring(m.range.last + 1).trimStart()
            val isDateAgo = after.startsWith("дн") || after.startsWith("день")
            val isDotDate = after.startsWith(".") && after.length > 1 && after[1].isDigit()
            !isDateAgo && !isDotDate
        }
        if (chosen != null) {
            val rawBase = chosen.groupValues[1]
            val baseStr = if (rawBase.matches(Regex("""\d{1,3}(?:\.\d{3})+(?:,\d{1,2})?"""))) {
                rawBase.replace(".", "").replace(",", ".")
            } else {
                rawBase.replace(" ", "").replace("\u00A0", "").replace(",", ".")
            }
            val base = baseStr.toDoubleOrNull()
            val multStr = chosen.groupValues[2]
            val mult = when {
                multStr.startsWith("к") || multStr.startsWith("k") || multStr.startsWith("тыс") -> 1000.0
                multStr.startsWith("млн") || multStr.startsWith("милл") -> 1_000_000.0
                else -> 1.0
            }
            if (base != null && base > 0.0) {
                val stripped = normalized.removeRange(chosen.range)
                return (base * mult) to stripped
            }
        }

        // Fallback: Russian number words
        val tokens = normalized.split(Regex("[\\s,;]+")).filter { it.isNotBlank() }
        var total = 0.0
        var current = 0.0
        var foundAny = false
        val consumedIndices = mutableSetOf<Int>()

        for ((idx, tok) in tokens.withIndex()) {
            val w = numberWords[tok]
            if (w != null) {
                current += w
                foundAny = true
                consumedIndices += idx
            } else if (tok.startsWith("тысяч") || tok.startsWith("тыс")) {
                total += (if (current == 0.0) 1.0 else current) * 1000.0
                current = 0.0
                foundAny = true
                consumedIndices += idx
            } else if (tok.startsWith("миллион") || tok.startsWith("млн")) {
                total += (if (current == 0.0) 1.0 else current) * 1_000_000.0
                current = 0.0
                foundAny = true
                consumedIndices += idx
            } else if (foundAny && current >= 0) {
                break
            }
        }
        val finalVal = total + current
        if (foundAny && finalVal > 0.0) {
            val remaining = tokens.filterIndexed { idx, _ -> idx !in consumedIndices }.joinToString(" ")
            return finalVal to remaining
        }
        return null to lower
    }

    private fun matchCategory(
        lower: String,
        categories: List<CategoryItem>,
        preferIncome: Boolean,
    ): CategoryItem? {
        val candidates = if (preferIncome) {
            categories.sortedByDescending { it.txType == TransactionType.INCOME }
        } else {
            categories
        }

        // 1. Direct match by category name (or stem)
        for (cat in candidates) {
            val catLower = cat.name.lowercase(Locale("ru"))
            val parts = catLower.split(" ", "и", ",", "/").filter { it.length >= 3 }
            if (lower.contains(catLower) || parts.any { lower.contains(it.take(maxOf(4, it.length - 1))) }) {
                return cat
            }
        }

        // 2. Match via Russian synonym dictionary
        for ((key, synonyms) in synonymMap) {
            if (synonyms.any { lower.contains(it) }) {
                val matched = candidates.firstOrNull { cat ->
                    cat.name.lowercase(Locale("ru")).contains(key)
                }
                if (matched != null) return matched
            }
        }
        return null
    }

    private fun cleanNote(textWithoutAmount: String, fallbackRaw: String): String {
        val stopWords = setOf(
            "потратил", "потратила", "купил", "купила", "оплатил", "оплатила", "заплатил",
            "заплатила", "получил", "получила", "пришло", "на", "за", "в", "по", "из", "от",
            "сегодня", "вчера", "позавчера", "добавь", "запиши", "расход", "доход", "минус",
            "плюс", "перевёл", "перевела", "перевели"
        )
        val cleaned = textWithoutAmount
            .replace(Regex("[.,;:!?]+"), " ")
            .split(Regex("\\s+"))
            .filter { it.isNotBlank() && it !in stopWords && !it.matches(Regex("\\d+")) }
            .joinToString(" ")
            .trim()
        return if (cleaned.isNotBlank()) {
            cleaned.replaceFirstChar { it.titlecase(Locale("ru")) }.take(120)
        } else {
            fallbackRaw.trim().replaceFirstChar { it.titlecase(Locale("ru")) }.take(120)
        }
    }
}
