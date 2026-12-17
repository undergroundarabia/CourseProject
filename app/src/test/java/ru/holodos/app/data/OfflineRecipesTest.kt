package ru.holodos.app.data

import org.junit.Assert.*
import org.junit.Test
import ru.holodos.app.domain.RecipeMatcher

class OfflineRecipesTest {
    @Test fun allRecipesHaveValidStockUnitsAndInstructions() {
        val recipes = DemoData.allRecipes
        val products = DemoData.products.associateBy { it.id }
        assertEquals(150, recipes.size)
        assertEquals(150, recipes.distinctBy { it.id }.size)
        assertEquals(150, recipes.distinctBy { it.title }.size)
        for (r in recipes) {
            assertTrue(r.id, r.steps.size >= 2 && r.steps.all { it.isNotBlank() })
            assertTrue(r.id, r.servings > 0 && r.minutes > 0 && r.calories > 0)
            assertTrue(r.id, r.ingredients.isNotEmpty())
            assertEquals(r.ingredients.size, r.ingredients.distinctBy { it.productId }.size)
            for (ingredient in r.ingredients) {
                assertTrue(ingredient.amount > 0)
                assertEquals(products.getValue(ingredient.productId).baseUnit, ingredient.unit.name)
            }
        }
        assertTrue(RecipeMatcher.match(emptyList(), recipes).none { it.canCook })
    }
}
