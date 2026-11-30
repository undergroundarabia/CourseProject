package ru.holodos.app.domain

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecipeMatcherTest {
    private val milk = CatalogProduct(1, "Молоко", "Milk", ProductCategory.DAIRY, BaseUnit.MILLILITER)
    private val flour = CatalogProduct(2, "Мука", "Flour", ProductCategory.BAKING, BaseUnit.GRAM)
    private val today = LocalDate.of(2026, 10, 13)

    @Test
    fun `recipe is not cookable when quantity is insufficient`() {
        val pantry = listOf(PantryItem(milk, listOf(PantryBatch("m", 250.0, today.plusDays(1), "Мама"))))
        val recipe = recipe("Оладьи", listOf(RecipeIngredient(1, 500.0, BaseUnit.MILLILITER)))

        val match = RecipeMatcher.match(pantry, listOf(recipe), today).single()

        assertFalse(match.canCook)
        assertEquals(250.0, match.missing.single().missing, 0.001)
    }

    @Test
    fun `recipe using expiring product is sorted first`() {
        val pantry = listOf(
            PantryItem(milk, listOf(PantryBatch("m", 1000.0, today.plusDays(1), "Мама"))),
            PantryItem(flour, listOf(PantryBatch("f", 1000.0, today.plusMonths(3), "Папа"))),
        )
        val urgent = recipe("Молочный суп", listOf(RecipeIngredient(1, 300.0, BaseUnit.MILLILITER)))
        val ordinary = recipe("Лепёшка", listOf(RecipeIngredient(2, 300.0, BaseUnit.GRAM)))

        val matches = RecipeMatcher.match(pantry, listOf(ordinary, urgent), today)

        assertEquals("Молочный суп", matches.first().recipe.title)
        assertTrue(matches.first().urgencyScore > 0)
    }

    private fun recipe(title: String, ingredients: List<RecipeIngredient>) = Recipe(
        id = title,
        title = title,
        titleEn = title,
        emoji = "🍽️",
        minutes = 20,
        servings = 2,
        cuisine = "Домашняя",
        mealType = "Обед",
        difficulty = "Легко",
        calories = 200,
        tags = emptySet(),
        ingredients = ingredients,
        steps = emptyList(),
    )
}

