package ru.holodos.app.domain

object RecipePreferencesFilter {
    fun filter(
        matches: List<RecipeMatch>,
        preferences: UserPreferences,
        catalog: List<CatalogProduct>,
    ): List<RecipeMatch> {
        val categoriesByProduct = catalog.associate { it.id to it.category }
        return matches.filter { match ->
            (!preferences.vegetarianOnly || "vegetarian" in match.recipe.tags) &&
                (!preferences.glutenFreeOnly || "gluten-free" in match.recipe.tags) &&
                match.recipe.ingredients.none { ingredient ->
                    categoriesByProduct[ingredient.productId] in preferences.excludedCategories
                }
        }
    }

    fun filterOnline(
        matches: List<OnlineRecipeMatch>,
        preferences: UserPreferences,
    ): List<OnlineRecipeMatch> = matches.filter { match ->
        val restricted = preferences.vegetarianOnly || preferences.glutenFreeOnly || preferences.excludedCategories.isNotEmpty()
        if (restricted && (match.ingredients.isEmpty() || match.ingredients.any { it.product == null })) return@filter false
        val categories = match.ingredients.mapNotNull { it.product?.category }.toSet()
        val ingredientText = match.recipe.ingredients.joinToString(" ") {
            "${it.name} ${it.nameRu.orEmpty()}"
        }.lowercase()
        val vegetarian = ProductCategory.MEAT !in categories
        val glutenFree = glutenMarkers.none(ingredientText::contains)

        (!preferences.vegetarianOnly || vegetarian) &&
            (!preferences.glutenFreeOnly || glutenFree) &&
            categories.none(preferences.excludedCategories::contains)
    }

    private val glutenMarkers = listOf(
        "пшен", "мука", "хлеб", "макарон", "спагет", "лапш", "манк", "булгур", "кускус",
        "wheat", "flour", "bread", "pasta", "spaghetti", "noodle", "semolina", "bulgur", "couscous",
    )
}
