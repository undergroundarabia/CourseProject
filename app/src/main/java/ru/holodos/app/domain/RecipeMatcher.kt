package ru.holodos.app.domain

import java.time.LocalDate

object RecipeMatcher {
    fun match(
        pantry: List<PantryItem>,
        recipes: List<Recipe>,
        today: LocalDate = LocalDate.now(),
    ): List<RecipeMatch> {
        val usable = pantry.usableOn(today)
        val available = usable.associate { it.product.id to it.totalQuantity }
        val urgentIds = usable
            .filter { it.nearestExpiry <= today.plusDays(3) }
            .associate { item ->
                val days = (item.nearestExpiry.toEpochDay() - today.toEpochDay()).toInt()
                item.product.id to (4 - days).coerceAtLeast(1)
            }

        return recipes.map { recipe ->
            val ingredients = recipe.ingredients.map { ingredient ->
                IngredientAvailability(ingredient, available[ingredient.productId] ?: 0.0)
            }
            val urgency = recipe.ingredients.sumOf { urgentIds[it.productId] ?: 0 }
            RecipeMatch(recipe, ingredients, urgency)
        }.sortedWith(
            compareByDescending<RecipeMatch> { it.urgencyScore }
                .thenBy { it.missing.size }
                .thenBy { it.recipe.minutes }
        )
    }
}

