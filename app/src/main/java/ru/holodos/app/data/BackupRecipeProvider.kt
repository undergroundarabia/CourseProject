package ru.holodos.app.data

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
import org.json.JSONArray
import org.json.JSONObject
import ru.holodos.app.domain.OnlineIngredient
import ru.holodos.app.domain.OnlineRecipe

class FallbackRecipeProvider(
    private val primary: OnlineRecipeProvider,
    private val backup: OnlineRecipeProvider,
) : OnlineRecipeProvider {
    override suspend fun search(query: String, known: Set<String>): List<OnlineRecipe> =
        primaryOrBackup { it.search(query, known) }

    override suspend fun recommendByIngredients(ingredients: List<String>, limit: Int, known: Set<String>): List<OnlineRecipe> =
        primaryOrBackup { it.recommendByIngredients(ingredients, limit, known) }

    private suspend fun primaryOrBackup(load: suspend (OnlineRecipeProvider) -> List<OnlineRecipe>): List<OnlineRecipe> {
        val primaryResult = runCatching { load(primary) }.getOrNull()
        if (!primaryResult.isNullOrEmpty()) return primaryResult
        return load(backup)
    }
}

/**
 * Backup provider backed by the MIT-licensed chipslays/russian-recipes-parser archive.
 * The bundled index is deliberately small; complete recipe JSON is downloaded only for matching cards.
 */
class RussianRecipeArchiveProvider(
    indexJson: () -> String,
    private val fetch: suspend (String) -> String = ::downloadText,
) : OnlineRecipeProvider {
    private val index by lazy(LazyThreadSafetyMode.SYNCHRONIZED) { parseIndex(indexJson()) }

    override suspend fun search(query: String, known: Set<String>): List<OnlineRecipe> {
        val normalized = normalize(query)
        val cards = withContext(Dispatchers.Default) {
            index.asSequence()
                .filterNot { it.recipeId in known }
                .map { it to it.searchScore(listOf(normalized)) }
                .filter { (_, score) -> score > 0 }
                .sortedWith(compareByDescending<Pair<ArchiveCard, Int>> { it.second }.thenBy { it.first.title })
                .map { it.first }
                .take(RESULT_LIMIT)
                .toList()
        }
        return loadDetails(cards)
    }

    override suspend fun recommendByIngredients(ingredients: List<String>, limit: Int, known: Set<String>): List<OnlineRecipe> {
        val queries = ingredients.map(::normalize).filter(String::isNotBlank).distinct()
        if (queries.isEmpty()) return emptyList()
        val cards = withContext(Dispatchers.Default) {
            index.asSequence()
                .filterNot { it.recipeId in known }
                .map { it to it.searchScore(queries) }
                .filter { (_, score) -> score > 0 }
                .sortedWith(
                    compareByDescending<Pair<ArchiveCard, Int>> { it.second }
                        .thenBy { it.first.ingredientNames.size }
                        .thenBy { it.first.title },
                )
                .map { it.first }
                .take(limit.coerceIn(1, RESULT_LIMIT))
                .toList()
        }
        return loadDetails(cards)
    }

    internal fun parseIndex(json: String): List<ArchiveCard> {
        val rows = JSONArray(json)
        return buildList {
            for (index in 0 until rows.length()) {
                val row = rows.optJSONObject(index) ?: continue
                val path = row.optString("path").trim()
                val title = row.optString("title").trim()
                if (path.isBlank() || title.isBlank()) continue
                add(
                    ArchiveCard(
                        path = path,
                        title = title,
                        category = row.optString("category").trim(),
                        cuisine = row.optString("cuisine").trim(),
                        ingredientNames = row.stringList("terms"),
                    )
                )
            }
        }
    }

    internal fun parseRecipe(json: String, card: ArchiveCard): OnlineRecipe {
        val root = JSONObject(json)
        val ingredients = buildList {
            val groups = root.optJSONArray("ingredients")
            if (groups != null) {
                for (groupIndex in 0 until groups.length()) {
                    val rows = groups.optJSONObject(groupIndex)?.optJSONArray("list") ?: continue
                    for (ingredientIndex in 0 until rows.length()) {
                        val ingredient = rows.optJSONObject(ingredientIndex) ?: continue
                        val name = ingredient.optString("name").trim()
                        if (name.isBlank()) continue
                        val measure = archiveMeasure(
                            ingredient.optString("value").trim(),
                            ingredient.optString("type").trim(),
                        )
                        add(OnlineIngredient(name = name, measure = measure, nameRu = name, measureRu = measure))
                    }
                }
            }
        }
        val title = root.optString("title").trim().ifBlank { card.title }
        val category = root.optString("category").trim().ifBlank { card.category }
        val cuisine = root.optString("cuisine").trim().ifBlank { card.cuisine }
        val tags = root.optJSONArray("tags")?.let { rows ->
            buildSet {
                for (index in 0 until rows.length()) {
                    rows.optJSONObject(index)?.optString("name")?.trim()?.takeIf(String::isNotBlank)?.let(::add)
                }
            }
        }.orEmpty().toMutableSet()
        if (root.optBoolean("vegan")) tags += "вегетарианское"

        return OnlineRecipe(
            id = card.recipeId,
            title = title,
            imageUrl = root.optString("poster").trim(),
            category = category,
            cuisine = cuisine,
            sourceUrl = root.optString("source").trim().ifBlank { ARCHIVE_PROJECT_URL },
            youtubeUrl = root.optString("video").trim().takeIf(String::isNotBlank),
            ingredients = ingredients,
            cachedAt = System.currentTimeMillis(),
            titleRu = title,
            categoryRu = category,
            cuisineRu = cuisine,
            minutes = (parseDuration(root.optString("preparetime")) + parseDuration(root.optString("cooktime")))
                .takeIf { it > 0 },
            calories = null,
            tags = tags.mapTo(linkedSetOf()) { it.lowercase(Locale.getDefault()) },
            language = "ru",
        )
    }

    private suspend fun loadDetails(cards: List<ArchiveCard>): List<OnlineRecipe> = coroutineScope {
        val slots = Semaphore(MAX_PARALLEL_REQUESTS)
        cards.map { card ->
            async {
                slots.withPermit {
                    runCatching { parseRecipe(fetch("$RAW_ROOT/${card.path}"), card) }.getOrNull()
                }
            }
        }.awaitAll().filterNotNull().also { recipes ->
            if (cards.isNotEmpty() && recipes.isEmpty()) error("Russian recipe archive is unavailable")
        }
    }

    internal data class ArchiveCard(
        val path: String,
        val title: String,
        val category: String,
        val cuisine: String,
        val ingredientNames: List<String>,
    ) {
        val recipeId get() = "archive-ru-" + path.substringAfterLast('/').substringBeforeLast('.')

        fun searchScore(queries: List<String>): Int {
            val normalizedTitle = normalize(title)
            val normalizedIngredients = ingredientNames.map(::normalize)
            return queries.sumOf { query ->
                when {
                    query.isBlank() -> 0
                    wordsMatch(normalizedTitle, query) -> 8
                    normalizedIngredients.any { wordsMatch(it, query) } -> 4
                    else -> 0
                }
            }
        }
    }

    private companion object {
        const val RESULT_LIMIT = 4
        const val MAX_PARALLEL_REQUESTS = 3
    }
}

private const val RAW_ROOT =
    "https://raw.githubusercontent.com/chipslays/russian-recipes-parser/master"
private const val ARCHIVE_PROJECT_URL =
    "https://github.com/chipslays/russian-recipes-parser"

private suspend fun downloadText(url: String): String = withContext(Dispatchers.IO) {
    val connection = URL(url).openConnection() as HttpsURLConnection
    try {
        connection.connectTimeout = 8_000
        connection.readTimeout = 12_000
        connection.setRequestProperty("Accept", "application/json")
        connection.setRequestProperty("User-Agent", "HolodOS-Coursework/0.3")
        val status = connection.responseCode
        if (status !in 200..299) error("Recipe archive HTTP $status")
        connection.inputStream.bufferedReader().use { it.readText() }
    } finally {
        connection.disconnect()
    }
}

private fun JSONObject.stringList(key: String): List<String> {
    val values = optJSONArray(key) ?: return emptyList()
    return buildList {
        for (index in 0 until values.length()) {
            values.optString(index).trim().takeIf(String::isNotBlank)?.let(::add)
        }
    }
}

private fun archiveMeasure(value: String, unit: String): String {
    val normalizedUnit = when (normalize(unit)) {
        "ст л", "столовая ложка", "столовые ложки" -> "tbsp"
        "ч л", "чайная ложка", "чайные ложки" -> "tsp"
        "стакан", "стакана", "стаканов" -> "cup"
        else -> unit
    }
    return listOf(value, normalizedUnit).filter(String::isNotBlank).joinToString(" ")
}

private fun parseDuration(value: String): Int {
    val normalized = value.lowercase(Locale.getDefault())
    val hours = Regex("(\\d+)\\s*(?:час|hour)").find(normalized)?.groupValues?.get(1)?.toIntOrNull() ?: 0
    val minutes = Regex("(\\d+)\\s*(?:мин|minute)").find(normalized)?.groupValues?.get(1)?.toIntOrNull() ?: 0
    return hours * 60 + minutes
}

private fun normalize(value: String): String = value.lowercase(Locale.getDefault())
    .replace('ё', 'е')
    .replace(Regex("[^a-zа-я0-9 ]"), " ")
    .replace(Regex("\\s+"), " ")
    .trim()

private fun wordsMatch(text: String, query: String): Boolean {
    if (text.contains(query) || query.contains(text)) return true
    val textWords = text.split(' ').filter { it.length >= 3 }
    val queryWords = query.split(' ').filter { it.length >= 3 }
    return queryWords.isNotEmpty() && queryWords.all { queryWord ->
        textWords.any { textWord -> textWord.take(5) == queryWord.take(5) }
    }
}
