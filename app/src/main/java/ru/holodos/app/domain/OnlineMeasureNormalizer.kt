package ru.holodos.app.domain

import java.util.Locale

/** Keeps recipe measures deterministic instead of asking a general-purpose translator to guess them. */
object OnlineMeasureNormalizer {
    fun toRussian(raw: String): String {
        val measure = raw.lowercase(Locale.US)
            .replace(',', '.')
            .replace(Regex("\\s+"), " ")
            .trim()
        if (measure.isBlank()) return ""

        phraseTranslations[measure]?.let { return it }
        if (measure == "a pinch" || measure == "pinch") return "щепотка"

        val quantityMatch = quantityRegex.find(measure)
        val quantity = quantityMatch?.value.orEmpty()
        val remainder = if (quantityMatch == null) measure else {
            measure.substring(quantityMatch.range.last + 1).trim()
        }

        unitTranslations.firstOrNull { (pattern, _) -> pattern.containsMatchIn(remainder) }
            ?.let { (pattern, translatedUnit) ->
                val tail = remainder.replaceFirst(pattern, "").trim()
                return listOf(quantity, translatedUnit, translateDescription(tail))
                    .filter(String::isNotBlank)
                    .joinToString(" ")
            }

        val words = remainder.split(Regex("[^a-z]+" )).filter(String::isNotBlank)
        if (quantity.isNotBlank() && words.isNotEmpty() && words.all(pieceDescriptions::containsKey)) {
            return listOf(quantity, "шт.", translateDescription(remainder))
                .filter(String::isNotBlank)
                .joinToString(" ")
        }

        return raw.trim().replace(Regex("\\s+"), " ")
    }

    internal fun isPieceDescription(value: String): Boolean {
        val words = value.lowercase(Locale.US).split(Regex("[^a-z]+" )).filter(String::isNotBlank)
        return words.isNotEmpty() && words.all(pieceDescriptions::containsKey)
    }

    private fun translateDescription(value: String): String = value
        .lowercase(Locale.US)
        .split(Regex("[^a-z]+"))
        .filter(String::isNotBlank)
        .mapNotNull(pieceDescriptions::get)
        .joinToString(" ")

    private val phraseTranslations = mapOf(
        "to taste" to "по вкусу",
        "as needed" to "по необходимости",
        "as required" to "по необходимости",
        "for frying" to "для жарки",
        "to serve" to "для подачи",
    )

    private val unitTranslations = listOf(
        Regex("^(?:kg|kilograms?)\\b") to "кг",
        Regex("^(?:g|grams?)\\b") to "г",
        Regex("^(?:ml|millilit(?:er|re)s?)\\b") to "мл",
        Regex("^(?:l|lit(?:er|re)s?)\\b") to "л",
        Regex("^(?:tbsp|tbs|tblsp|tablespoons?)\\b") to "ст. л.",
        Regex("^(?:tsp|teaspoons?)\\b") to "ч. л.",
        Regex("^(?:cups?)\\b") to "стак.",
        Regex("^(?:oz|ounces?)\\b") to "унц.",
        Regex("^(?:lb|pounds?)\\b") to "фунт",
        Regex("^(?:bunch|bunches)\\b") to "пучок",
        Regex("^(?:clove|cloves)\\b") to "зубчик",
        Regex("^(?:slice|slices)\\b") to "ломтик",
        Regex("^(?:can|cans|tin|tins)\\b") to "банка",
        Regex("^(?:jar|jars)\\b") to "банка",
        Regex("^(?:packet|packets)\\b") to "упаковка",
    )

    private val pieceDescriptions = mapOf(
        "piece" to "",
        "pieces" to "",
        "pc" to "",
        "pcs" to "",
        "whole" to "целое",
        "large" to "крупное",
        "medium" to "среднее",
        "small" to "маленькое",
        "beaten" to "взбитое",
        "egg" to "яйцо",
        "eggs" to "яйца",
        "free" to "",
        "range" to "",
    )

    private val quantityRegex = Regex("^(?:\\d+(?:\\.\\d+)?(?:\\s+\\d+/\\d+)?|\\d+/\\d+|[¼½¾⅓⅔⅛⅜⅝⅞])")
}
