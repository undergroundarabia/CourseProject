package ru.holodos.app.data

import java.net.URLEncoder
import java.net.URL
import java.util.Locale
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONObject
import ru.holodos.app.domain.OnlineIngredient
import ru.holodos.app.domain.OnlineRecipe

interface OnlineRecipeProvider {
    suspend fun search(query: String, known: Set<String> = emptySet()): List<OnlineRecipe>
    suspend fun recommendByIngredients(ingredients: List<String>, limit: Int = 12, known: Set<String> = emptySet()): List<OnlineRecipe>
}

internal fun stableRacionUrl(recipeId: String, language: String = "ru"): String =
    if (language == "ru") "$WEB_ROOT/recipe/$recipeId" else "$WEB_ROOT/$language/recipe/$recipeId"

internal fun currentRecipeLanguage(): String = supportedLanguage(Locale.getDefault().language)

/** Racion returns localized recipes with amounts already normalized to grams, millilitres and pieces. */
class RacionRecipeProvider(
    private val languageProvider: () -> String = ::currentRecipeLanguage,
) : OnlineRecipeProvider {
    override suspend fun search(query: String, known: Set<String>): List<OnlineRecipe> {
        val language = languageProvider()
        val cards = parseCards(request("/api/recipes", queryParameters(language, query, SEARCH_PAGE_SIZE)))
        return loadDetails(cards.filterNot { "racion-$language-${it.id}" in known }, language, 4)
    }

    override suspend fun recommendByIngredients(ingredients: List<String>, limit: Int, known: Set<String>): List<OnlineRecipe> = coroutineScope {
        val language = languageProvider()
        val queries = ingredients.map(String::trim).filter(String::isNotBlank).distinct().take(MAX_INGREDIENT_QUERIES)
        if (queries.isEmpty()) return@coroutineScope emptyList()

        val searchSlots = Semaphore(MAX_PARALLEL_REQUESTS)
        val candidateLists = queries.map { ingredient ->
            async {
                searchSlots.withPermit {
                    parseCards(request("/api/recipes", queryParameters(language, ingredient, CANDIDATES_PER_INGREDIENT)))
                }
            }
        }.awaitAll()

        val scores = linkedMapOf<String, CandidateScore>()
        candidateLists.forEachIndexed { queryIndex, candidates ->
            candidates.forEachIndexed { candidateIndex, candidate ->
                val score = scores.getOrPut(candidate.id) {
                    CandidateScore(candidate, queryIndex * 1_000 + candidateIndex)
                }
                score.matches += 1
            }
        }
        val winners = scores.values
            .sortedWith(compareByDescending<CandidateScore> { it.matches }.thenBy { it.firstSeen })
            .map { it.card }
            .filterNot { "racion-$language-${it.id}" in known }
            .take(limit.coerceIn(1, MAX_RECOMMENDATIONS))
        loadDetails(winners, language, MAX_RECOMMENDATIONS)
    }

    internal fun parseCards(json: String): List<RacionCard> {
        val root = JSONObject(json)
        val items = root.optJSONArray("items") ?: root.optJSONObject("data")?.optJSONArray("items") ?: return emptyList()
        return buildList {
            for (index in 0 until items.length()) {
                val item = items.optJSONObject(index) ?: continue
                val id = item.string("ID", "id")
                val title = item.string("Title", "title")
                if (id.isBlank() || title.isBlank()) continue
                add(
                    RacionCard(
                        id = id,
                        title = title,
                        imageUrl = absoluteUrl(item.string("Image", "image")),
                        sourceUrl = absoluteUrl(item.string("Href", "href")).ifBlank { stableRacionUrl(id) },
                        slot = item.string("Slot", "slot"),
                        minutes = item.intOrNull("TimeMin", "timeMin"),
                        calories = item.intOrNull("Kcal", "kcal"),
                        tags = item.stringSet("Tags", "tags"),
                    )
                )
            }
        }
    }

    internal fun parseRecipe(json: String, card: RacionCard, language: String = "ru"): OnlineRecipe {
        val envelope = JSONObject(json)
        val recipe = envelope.optJSONObject("data") ?: envelope
        val id = recipe.string("id", "ID").ifBlank { card.id }
        val title = recipe.string("title", "Title").ifBlank { card.title }
        val slot = recipe.string("slot", "Slot").ifBlank { card.slot }
        val ingredientsJson = recipe.optJSONArray("ingredients")
        val ingredients = buildList {
            if (ingredientsJson != null) {
                for (index in 0 until ingredientsJson.length()) {
                    val ingredient = ingredientsJson.optJSONObject(index) ?: continue
                    val name = ingredient.string("name", "Name")
                    if (name.isBlank()) continue
                    val amount = ingredient.optNumber("amount") ?: ingredient.optNumber("Amount")
                    val unit = ingredient.string("unit", "Unit")
                    val measure = formatMeasure(amount, unit, language)
                    add(
                        OnlineIngredient(
                            name = name,
                            measure = measure,
                            nameRu = name.takeIf { language == "ru" },
                            measureRu = measure.takeIf { language == "ru" },
                        )
                    )
                }
            }
        }
        val tags = recipe.stringSet("tags", "Tags").ifEmpty { card.tags }
        val category = localizedSlot(slot, language)
        val cuisine = tags.take(2).joinToString(" • ")
        return OnlineRecipe(
            id = "racion-$language-$id",
            title = title,
            imageUrl = card.imageUrl,
            category = category,
            cuisine = cuisine,
            sourceUrl = card.sourceUrl.ifBlank { stableRacionUrl(id, language) },
            youtubeUrl = null,
            ingredients = ingredients,
            cachedAt = System.currentTimeMillis(),
            titleRu = title.takeIf { language == "ru" },
            categoryRu = category.takeIf { language == "ru" },
            cuisineRu = cuisine.takeIf { language == "ru" },
            minutes = recipe.intOrNull("timeMin", "TimeMin") ?: card.minutes,
            calories = recipe.intOrNull("kcal", "Kcal") ?: card.calories,
            tags = tags.mapTo(linkedSetOf()) { it.lowercase(Locale.getDefault()) },
            language = language,
        )
    }

    private suspend fun loadDetails(cards: List<RacionCard>, language: String, max: Int): List<OnlineRecipe> = coroutineScope {
        val slots = Semaphore(MAX_PARALLEL_REQUESTS)
        val recipes = cards.take(max).map { card ->
            async {
                slots.withPermit {
                    runCatching {
                        val json = request(
                            "/api/recipes/${encodedPath(card.id)}",
                            mapOf("lang" to language, "country" to "RU"),
                        )
                        parseRecipe(json, card, language)
                    }.getOrNull()
                }
            }
        }.awaitAll().filterNotNull()
        if (cards.isNotEmpty() && recipes.isEmpty()) error("Racion recipe details are unavailable")
        recipes
    }

    private suspend fun request(path: String, parameters: Map<String, String>): String = withContext(Dispatchers.IO) {
        val query = parameters.entries.joinToString("&") { (key, value) -> "${encoded(key)}=${encoded(value)}" }
        val connection = URL("$API_ROOT$path?$query").openConnection() as HttpsURLConnection
        try {
            connection.connectTimeout = 8_000
            connection.readTimeout = 12_000
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("User-Agent", "HolodOS-Coursework/0.2")
            val status = connection.responseCode
            if (status !in 200..299) error("Racion HTTP $status")
            connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    private fun queryParameters(language: String, query: String, limit: Int) = mapOf(
        "lang" to language,
        "country" to "RU",
        "q" to query.trim(),
        "limit" to limit.toString(),
    )

    internal data class RacionCard(
        val id: String,
        val title: String,
        val imageUrl: String,
        val sourceUrl: String,
        val slot: String,
        val minutes: Int? = null,
        val calories: Int? = null,
        val tags: Set<String> = emptySet(),
    )

    private data class CandidateScore(val card: RacionCard, val firstSeen: Int, var matches: Int = 0)

    private companion object {
        const val SEARCH_PAGE_SIZE = 8
        const val CANDIDATES_PER_INGREDIENT = 4
        const val MAX_INGREDIENT_QUERIES = 3
        const val MAX_RECOMMENDATIONS = 8
        const val MAX_PARALLEL_REQUESTS = 3
    }
}

private const val API_ROOT = "https://racion.app"
private const val WEB_ROOT = "https://racion.app"

private val supportedLanguages = setOf("ru", "en", "de", "fr", "es", "it", "pt", "pl", "uk", "tr", "nl", "cs", "kk", "zh", "ja")

private fun supportedLanguage(language: String): String = language.takeIf { it in supportedLanguages } ?: "ru"

private fun JSONObject.string(vararg keys: String): String =
    keys.firstNotNullOfOrNull { key -> optString(key).trim().takeIf { it.isNotBlank() && it != "null" } }.orEmpty()

private fun JSONObject.optNumber(key: String): Double? =
    if (!has(key) || isNull(key)) null else optDouble(key).takeUnless(Double::isNaN)

private fun JSONObject.intOrNull(vararg keys: String): Int? = keys.firstNotNullOfOrNull { key ->
    if (!has(key) || isNull(key)) null else optDouble(key).takeUnless(Double::isNaN)?.toInt()?.takeIf { it >= 0 }
}

private fun JSONObject.stringSet(vararg keys: String): Set<String> {
    val array = keys.firstNotNullOfOrNull { key -> optJSONArray(key) } ?: return emptySet()
    return buildSet {
        for (index in 0 until array.length()) {
            array.optString(index).trim().takeIf(String::isNotBlank)?.let(::add)
        }
    }
}

private fun formatMeasure(amount: Double?, unit: String, language: String): String {
    if (amount == null) return unit
    val number = if (amount % 1.0 == 0.0) amount.toLong().toString() else "%.2f".format(Locale.US, amount).trimEnd('0').trimEnd('.')
    val localizedUnit = when (unit.lowercase()) {
        "g", "gram", "grams" -> if (language == "ru") "г" else "g"
        "ml", "milliliter", "milliliters" -> "ml".takeUnless { language == "ru" } ?: "мл"
        "pcs", "pc", "piece", "pieces" -> if (language == "ru") "шт." else "pcs"
        else -> unit
    }
    return listOf(number, localizedUnit).filter(String::isNotBlank).joinToString(" ")
}

private fun localizedSlot(slot: String, language: String): String {
    if (language != "ru") return slot.replaceFirstChar { it.titlecase(Locale.getDefault()) }
    return when (slot.lowercase()) {
        "breakfast" -> "Завтрак"
        "lunch" -> "Обед"
        "dinner" -> "Ужин"
        "snack" -> "Перекус"
        else -> slot
    }
}

private fun absoluteUrl(value: String): String = when {
    value.isBlank() -> ""
    value.startsWith("https://") -> value
    value.startsWith('/') -> "$WEB_ROOT$value"
    else -> "$WEB_ROOT/$value"
}

private fun encoded(value: String): String = URLEncoder.encode(value, Charsets.UTF_8.name())
private fun encodedPath(value: String): String = encoded(value).replace("+", "%20")
