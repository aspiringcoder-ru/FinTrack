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
        "процент", "фриланс", "продаж", "продал", "подарил", "подарили", "подарила", "подарок", "подарки",
        "выручк", "гонорар", "стипенди"
    )

    private val expenseKeywords = listOf(
        "потратил", "потратила", "купил", "купила", "оплатил", "оплатила", "заплатил", "заплатила",
        "перевёл", "перевел", "перевела", "перевели", "расход", "минус", "списал", "снял", "выплатил",
        "покупк", "счёт", "счет", "чек", "заправил", "заправила"
    )

    private val queryKeywords = listOf(
        "сколько", "какой баланс", "покажи баланс", "итого", "статистик", "отчёт", "отчет"
    )

    private val synonymMap: Map<String, List<String>> = mapOf(
        "бензин" to listOf("бензин", "заправк", "топлив", "азс"),
        "сервис" to listOf("сервис", "ремонт", "обслуж", "техосмотр", "шиномонтаж", "запчаст"),
        "штрафы" to listOf("штраф", "гибдд", "гаи", "пдд"),
        "квартира" to listOf("квартир", "жкх", "аренд", "ипотек", "коммунал", "квартплат"),
        "заработная плата" to listOf("зарплат", "зп", "аванс", "оклад", "преми", "бонус"),
        "чаевые" to listOf("чаевые", "чаев", "на чай")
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
            explicitExpense && !explicitIncome -> TransactionType.EXPENSE
            explicitIncome && !explicitExpense -> TransactionType.INCOME
            explicitExpense -> TransactionType.EXPENSE
            matchedCategory != null -> matchedCategory.txType
            else -> TransactionType.EXPENSE
        }

        // 5. Build clean note and a name for a new category
        val note = cleanNote(textWithoutAmount, raw)
        val suggestedCategoryName = extractSuggestedCategoryName(textWithoutAmount, matchedCategory, type)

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
                suggestedCategoryName = suggestedCategoryName,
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

    private val stopWords = setOf(
        "потратил", "потратила", "купил", "купила", "оплатил", "оплатила", "заплатил",
        "заплатила", "получил", "получила", "получили", "пришло", "пришла", "пришли",
        "подарил", "подарила", "подарили", "заработал", "заработала", "заработали",
        "вернул", "вернула", "вернули", "продал", "продала", "продали", "заправил", "заправила",
        "на", "за", "в", "по", "из", "от", "я", "мне", "мы", "нам",
        "сегодня", "вчера", "позавчера", "назад", "дня", "дней", "день",
        "добавь", "запиши", "расход", "доход", "минус", "плюс", "перевёл", "перевел",
        "перевела", "перевели", "расходы", "доходы"
    )

    private val categoryAliases = mapOf(
        "такси" to "Такси",
        "продукты" to "Продукты",
        "продуктов" to "Продукты",
        "продуктах" to "Продукты",
        "кафе" to "Кафе",
        "кофе" to "Кофе",
        "одежда" to "Одежда",
        "одежду" to "Одежда",
        "одежды" to "Одежда",
        "аптека" to "Аптека",
        "аптеку" to "Аптека",
        "интернет" to "Интернет",
        "связь" to "Связь",
        "развлечения" to "Развлечения",
        "транспорт" to "Транспорт",
        "здоровье" to "Здоровье",
        "образование" to "Образование",
        "подарки" to "Подарки",
        "подарок" to "Подарки",
    )

    private fun cleanedWords(textWithoutAmount: String): List<String> =
        textWithoutAmount
            .replace(Regex("[.,;:!?]+"), " ")
            .split(Regex("\\s+"))
            .filter { it.isNotBlank() && it !in stopWords && !it.matches(Regex("\\d+")) }

    private fun extractSuggestedCategoryName(
        textWithoutAmount: String,
        matchedCategory: CategoryItem?,
        type: TransactionType,
    ): String {
        if (matchedCategory != null) return matchedCategory.name
        val candidate = cleanedWords(textWithoutAmount).firstOrNull { it.length >= 2 }
        if (candidate != null) {
            val canonical = categoryAliases[candidate] ?: candidate.replaceFirstChar { it.titlecase(Locale("ru")) }
            return canonical.take(40)
        }
        return if (type == TransactionType.INCOME) "Прочие доходы" else "Другое"
    }

    private fun cleanNote(textWithoutAmount: String, fallbackRaw: String): String {
        val cleaned = cleanedWords(textWithoutAmount).joinToString(" ").trim()
        return if (cleaned.isNotBlank()) {
            cleaned.replaceFirstChar { it.titlecase(Locale("ru")) }.take(120)
        } else {
            fallbackRaw.trim().replaceFirstChar { it.titlecase(Locale("ru")) }.take(120)
        }
    }
}
