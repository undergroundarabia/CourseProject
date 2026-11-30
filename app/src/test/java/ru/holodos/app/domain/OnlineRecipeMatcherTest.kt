package ru.holodos.app.domain

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OnlineRecipeMatcherTest {
    private val pasta = CatalogProduct(14, "Макароны", "Pasta", ProductCategory.GRAINS, BaseUnit.GRAM)
    private val oil = CatalogProduct(15, "Масло оливковое", "Olive oil", ProductCategory.OTHER, BaseUnit.MILLILITER, densityGramsPerMilliliter = 0.91)
    private val tomato = CatalogProduct(11, "Помидоры", "Tomatoes", ProductCategory.VEGETABLES, BaseUnit.GRAM, gramsPerPiece = 120.0)
    private val olives = CatalogProduct(17, "Оливки зелёные", "Green olives", ProductCategory.OTHER, BaseUnit.GRAM)
    private val eggs = CatalogProduct(3, "Яйца куриные", "Chicken eggs", ProductCategory.EGGS, BaseUnit.PIECE, gramsPerPiece = 55.0)
    private val cheese = CatalogProduct(10, "Сыр твёрдый", "Hard cheese", ProductCategory.DAIRY, BaseUnit.GRAM)
    private val asparagus = CatalogProduct(1021, "Спаржа", "Asparagus", ProductCategory.VEGETABLES, BaseUnit.GRAM)
    private val peas = CatalogProduct(1022, "Горошек зелёный", "Green peas", ProductCategory.VEGETABLES, BaseUnit.GRAM)

    @Test
    fun `understands aliases fractions and kitchen measures`() {
        assertEquals(350.0, OnlineRecipeMatcher.parseAmount("350 g", pasta)!!, 0.001)
        assertEquals(22.5, OnlineRecipeMatcher.parseAmount("1 1/2 tablespoons", oil)!!, 0.001)
        assertEquals(180.0, OnlineRecipeMatcher.parseAmount("1 1/2", tomato)!!, 0.001)
        assertEquals(1.0, OnlineRecipeMatcher.parseAmount("1 beaten", eggs)!!, 0.001)
        assertEquals(18.0, OnlineRecipeMatcher.parseAmount("3 tbsp", cheese)!!, 0.001)
        assertEquals(57.0, OnlineRecipeMatcher.parseAmount("4 tbsp", tomato)!!, 0.001)
        assertEquals(56.699, OnlineRecipeMatcher.parseAmount("2 oz", cheese)!!, 0.001)
    }

    @Test
    fun `understands russian api names and units`() {
        assertEquals(pasta, OnlineRecipeMatcher.resolveProduct("Макароны", listOf(pasta, eggs, oil)))
        assertEquals(eggs, OnlineRecipeMatcher.resolveProduct("Яйцо", listOf(pasta, eggs, oil)))
        assertEquals(oil, OnlineRecipeMatcher.resolveProduct("Оливковое масло", listOf(pasta, eggs, oil)))
        assertEquals(350.0, OnlineRecipeMatcher.parseAmount("350 г", pasta)!!, 0.001)
        assertEquals(45.0, OnlineRecipeMatcher.parseAmount("45 мл", oil)!!, 0.001)
        assertEquals(3.0, OnlineRecipeMatcher.parseAmount("3 шт.", eggs)!!, 0.001)
    }

    @Test
    fun `renders recipe measures without machine translation accidents`() {
        assertEquals("1 шт. взбитое", OnlineMeasureNormalizer.toRussian("1 beaten"))
        assertEquals("3 ст. л.", OnlineMeasureNormalizer.toRussian("3 tbsp"))
        assertEquals("1 1/2 стак.", OnlineMeasureNormalizer.toRussian("1 1/2 cups"))
        assertEquals("по вкусу", OnlineMeasureNormalizer.toRussian("to taste"))
        assertEquals("1 пучок", OnlineMeasureNormalizer.toRussian("1 bunch"))
    }

    @Test
    fun `calculates exact shortage and expiry priority`() {
        val today = LocalDate.of(2026, 10, 14)
        val pantry = listOf(
            PantryItem(pasta, listOf(PantryBatch("p", 250.0, today.plusDays(30), "Мама"))),
            PantryItem(tomato, listOf(PantryBatch("t", 240.0, today.plusDays(1), "Папа"))),
        )
        val recipe = OnlineRecipe(
            id = "themealdb-1",
            title = "Pasta",
            imageUrl = "",
            category = "Pasta",
            cuisine = "Italian",
            sourceUrl = "https://www.themealdb.com/meal/1",
            youtubeUrl = null,
            ingredients = listOf(
                OnlineIngredient("Farfalle", "350 g"),
                OnlineIngredient("Baby plum tomatoes", "200 g"),
            ),
            cachedAt = 0,
        )

        val match = OnlineRecipeMatcher.match(pantry, listOf(pasta, tomato), listOf(recipe), today).single()

        assertFalse(match.canCook)
        assertEquals(100.0, match.missing.single().missingAmount!!, 0.001)
        assertTrue(match.urgencyScore > 0)
    }

    @Test
    fun `marks unknown measures instead of inventing an amount`() {
        assertEquals(null, OnlineRecipeMatcher.parseAmount("1 bunch", tomato))
    }

    @Test
    fun `recognizes green olives instead of exposing raw english`() {
        assertEquals(
            olives,
            OnlineRecipeMatcher.resolveProduct("Green Olives", listOf(pasta, tomato, olives)),
        )
        assertEquals(40.0, OnlineRecipeMatcher.parseAmount("40 g", olives)!!, 0.001)
    }

    @Test
    fun `recognizes localized racion ingredient names`() {
        val catalog = listOf(pasta, cheese, asparagus, peas)

        assertEquals(pasta, OnlineRecipeMatcher.resolveProduct("Спагетти", catalog))
        assertEquals(cheese, OnlineRecipeMatcher.resolveProduct("Пармезан", catalog))
        assertEquals(asparagus, OnlineRecipeMatcher.resolveProduct("Спаржа", catalog))
        assertEquals(peas, OnlineRecipeMatcher.resolveProduct("Горошек зелёный (заморозка)", catalog))
    }

    @Test
    fun `to taste is optional while bunch stays honestly uncertain`() {
        val optional = OnlineIngredientAvailability(OnlineIngredient("Salt", "to taste"), olives, null, 0.0)
        val bunch = OnlineIngredientAvailability(OnlineIngredient("Basil", "1 bunch"), olives, null, 0.0)

        assertTrue(optional.isOptional)
        assertFalse(bunch.isOptional)
        assertEquals(listOf(bunch), OnlineRecipeMatch(sampleRecipe(), listOf(optional, bunch), 0).uncertain)
    }

    @Test
    fun `online cooking multiplies portions and merges the same catalog product`() {
        val match = OnlineRecipeMatch(
            recipe = sampleRecipe(),
            ingredients = listOf(
                OnlineIngredientAvailability(OnlineIngredient("Яйцо", "1 шт."), eggs, 1.0, 8.0),
                OnlineIngredientAvailability(OnlineIngredient("Яичный желток", "0.5 шт."), eggs, 0.5, 8.0),
                OnlineIngredientAvailability(OnlineIngredient("Соль", "по вкусу"), null, null, 0.0),
            ),
            urgencyScore = 0,
        )

        assertEquals(mapOf(eggs.id to 4.5), OnlineRecipeMatcher.consumptionAmounts(match, servings = 3))
    }

    private fun sampleRecipe() = OnlineRecipe(
        id = "themealdb-test",
        title = "Test",
        imageUrl = "",
        category = "",
        cuisine = "",
        sourceUrl = "https://www.themealdb.com/meal/test",
        youtubeUrl = null,
        ingredients = emptyList(),
        cachedAt = 0,
    )
}
