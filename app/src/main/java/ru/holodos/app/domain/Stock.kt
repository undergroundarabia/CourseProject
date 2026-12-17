package ru.holodos.app.domain

import java.time.LocalDate

/** Keep expired lots visible in inventory, but never offer them for cooking. */
fun List<PantryItem>.usableOn(day: LocalDate): List<PantryItem> = mapNotNull { item ->
    val lots = item.batches.filter { it.expiresOn >= day && it.quantity.isFinite() && it.quantity > 0 }
    if (lots.isEmpty()) null else item.copy(batches = lots)
}

fun RecipeMatch.forServings(count: Int): RecipeMatch {
    require(count > 0)
    val ratio = count.toDouble() / recipe.servings
    val scaled = ingredients.map { row ->
        row.copy(ingredient = row.ingredient.copy(amount = row.ingredient.amount * ratio))
    }
    return copy(recipe = recipe.copy(servings = count, ingredients = scaled.map { it.ingredient }), ingredients = scaled)
}

fun OnlineRecipeMatch.forServings(count: Int): OnlineRecipeMatch {
    require(count > 0)
    return copy(ingredients = ingredients.map { it.copy(requiredAmount = it.requiredAmount?.times(count)) })
}

fun validConsumption(amounts: Map<Long, Double>, stock: Map<Long, Double>): Boolean =
    amounts.values.any { it > 0 } && amounts.all { (id, amount) ->
        amount.isFinite() && amount >= 0 && amount <= (stock[id] ?: 0.0) + 1e-8
    }
