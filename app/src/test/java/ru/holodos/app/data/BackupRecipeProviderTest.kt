package ru.holodos.app.data

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.holodos.app.domain.OnlineRecipe

class BackupRecipeProviderTest {
    @Test
    fun `fallback uses backup after primary failure`() = runTest {
        val expected = recipe("backup")
        val provider = FallbackRecipeProvider(
            primary = FakeProvider(searchError = true),
            backup = FakeProvider(result = listOf(expected)),
        )

        assertEquals(listOf(expected), provider.search("молоко"))
    }

    @Test
    fun `fallback keeps successful primary result`() = runTest {
        val primary = recipe("primary")
        val provider = FallbackRecipeProvider(
            primary = FakeProvider(result = listOf(primary)),
            backup = FakeProvider(result = listOf(recipe("backup"))),
        )

        assertEquals(listOf(primary), provider.search("молоко"))
    }

    @Test
    fun `archive parses russian ingredients and durations`() {
        val provider = RussianRecipeArchiveProvider(indexJson = { "[]" })
        val card = RussianRecipeArchiveProvider.ArchiveCard(
            path = "storage/recipes/100/10001.json",
            title = "Коктейль",
            category = "Напитки",
            cuisine = "Домашняя кухня",
            ingredientNames = listOf("молоко", "малина"),
        )

        val recipe = provider.parseRecipe(
            """{
                "source":"https://example.com/cocktail",
                "title":"Молочный коктейль",
                "poster":"https://example.com/image.jpg",
                "category":"Напитки",
                "cuisine":"Домашняя кухня",
                "preparetime":"10 минут",
                "cooktime":"1 час 5 минут",
                "ingredients":[{"list":[
                    {"name":"молоко","value":"250","type":"мл"},
                    {"name":"сахар","value":"1","type":"ст.л."}
                ]}],
                "tags":[{"name":"На десерт"}]
            }""".trimIndent(),
            card,
        )

        assertEquals("archive-ru-10001", recipe.id)
        assertEquals("ru", recipe.language)
        assertEquals(75, recipe.minutes)
        assertEquals(listOf("250 мл", "1 tbsp"), recipe.ingredients.map { it.measure })
        assertTrue("на десерт" in recipe.tags)
    }

    @Test
    fun skipAlreadyDownloadedCardsBeforeFetchingDetails() = runTest {
        val provider = RussianRecipeArchiveProvider(
            indexJson = { """[{"title":"Рис","path":"items/1.json"},{"title":"Рис с сыром","path":"items/2.json"}]""" },
            fetch = { url ->
                assertTrue(url.endsWith("/2.json"))
                """{"title":"Рис с сыром"}"""
            },
        )
        assertEquals("archive-ru-2", provider.search("рис", setOf("archive-ru-1")).single().id)
        assertTrue(provider.search("рис", setOf("archive-ru-1","archive-ru-2")).isEmpty())
    }

    private fun recipe(id: String) = OnlineRecipe(
        id = id,
        title = id,
        imageUrl = "",
        category = "",
        cuisine = "",
        sourceUrl = "https://example.com",
        youtubeUrl = null,
        ingredients = emptyList(),
        cachedAt = 0,
    )

    private class FakeProvider(
        private val result: List<OnlineRecipe> = emptyList(),
        private val searchError: Boolean = false,
    ) : OnlineRecipeProvider {
        override suspend fun search(query: String, known: Set<String>): List<OnlineRecipe> {
            if (searchError) error("primary is down")
            return result
        }

        override suspend fun recommendByIngredients(ingredients: List<String>, limit: Int, known: Set<String>) = result
    }
}
