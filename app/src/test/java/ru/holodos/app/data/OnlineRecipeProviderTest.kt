package ru.holodos.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OnlineRecipeProviderTest {
    private val provider = RacionRecipeProvider { "ru" }

    @Test
    fun `builds stable localized recipe page`() {
        assertEquals("https://racion.app/recipe/syrniki", stableRacionUrl("syrniki"))
        assertEquals("https://racion.app/en/recipe/syrniki", stableRacionUrl("syrniki", "en"))
    }

    @Test
    fun `parses recipe cards from documented api casing`() {
        val cards = provider.parseCards(
            """{"total":1,"items":[{"ID":"syrniki","Title":"Сырники","Slot":"breakfast","TimeMin":25,"Kcal":230,"Tags":["быстро"],"Image":"/images/syrniki.webp","Href":"/recipe/syrniki"}]}"""
        )

        assertEquals(1, cards.size)
        assertEquals("syrniki", cards.single().id)
        assertEquals("Сырники", cards.single().title)
        assertEquals("https://racion.app/images/syrniki.webp", cards.single().imageUrl)
        assertEquals("https://racion.app/recipe/syrniki", cards.single().sourceUrl)
        assertEquals(25, cards.single().minutes)
        assertEquals(230, cards.single().calories)
        assertEquals(setOf("быстро"), cards.single().tags)
    }

    @Test
    fun `parses russian recipe and normalized quantities`() {
        val card = RacionRecipeProvider.RacionCard(
            id = "syrniki",
            title = "Сырники",
            imageUrl = "https://racion.app/images/syrniki.webp",
            sourceUrl = "https://racion.app/recipe/syrniki",
            slot = "breakfast",
            minutes = 30,
            calories = 240,
        )
        val recipe = provider.parseRecipe(
            """{
                "id":"syrniki",
                "title":"Сырники из творога",
                "slot":"breakfast",
                "tags":["домашнее","быстро"],
                "ingredients":[
                    {"ingredientId":"cottage_cheese","name":"Творог","amount":180,"unit":"g"},
                    {"ingredientId":"egg","name":"Яйцо","amount":0.5,"unit":"pcs"},
                    {"ingredientId":"milk","name":"Молоко","amount":25.25,"unit":"ml"}
                ]
            }""".trimIndent(),
            card,
        )

        assertEquals("racion-ru-syrniki", recipe.id)
        assertEquals("ru", recipe.language)
        assertEquals("Сырники из творога", recipe.title)
        assertEquals("Завтрак", recipe.category)
        assertEquals("домашнее • быстро", recipe.cuisine)
        assertEquals(listOf("180 г", "0.5 шт.", "25.25 мл"), recipe.ingredients.map { it.measure })
        assertEquals(listOf("Творог", "Яйцо", "Молоко"), recipe.ingredients.map { it.nameRu })
        assertEquals(30, recipe.minutes)
        assertEquals(240, recipe.calories)
        assertEquals(setOf("домашнее", "быстро"), recipe.tags)
        assertNull(recipe.youtubeUrl)
        assertTrue(recipe.sourceUrl.startsWith("https://racion.app/"))
    }
}
