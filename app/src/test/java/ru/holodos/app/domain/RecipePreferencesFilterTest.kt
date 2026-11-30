package ru.holodos.app.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class RecipePreferencesFilterTest {
    private val milk = CatalogProduct(1, "Молоко", "Milk", ProductCategory.DAIRY, BaseUnit.MILLILITER)
    private val chicken = CatalogProduct(2, "Курица", "Chicken", ProductCategory.MEAT, BaseUnit.GRAM)
    private val flour = CatalogProduct(3, "Мука", "Flour", ProductCategory.BAKING, BaseUnit.GRAM)
    private val catalog = listOf(milk, chicken, flour)

    @Test
    fun `excluded allergen category removes recipes containing it`() {
        val dairy = match("milk", setOf("vegetarian"), RecipeIngredient(1, 200.0, BaseUnit.MILLILITER))
        val safe = match("bread", setOf("vegetarian"), RecipeIngredient(3, 200.0, BaseUnit.GRAM))

        val result = RecipePreferencesFilter.filter(
            listOf(dairy, safe),
            UserPreferences(excludedCategories = setOf(ProductCategory.DAIRY)),
            catalog,
        )

        assertEquals(listOf("bread"), result.map { it.recipe.id })
    }

    @Test
    fun `vegetarian and gluten free filters are both enforced`() {
        val vegetarian = match("veg", setOf("vegetarian"), RecipeIngredient(3, 100.0, BaseUnit.GRAM))
        val both = match("both", setOf("vegetarian", "gluten-free"), RecipeIngredient(1, 100.0, BaseUnit.MILLILITER))
        val meat = match("meat", setOf("gluten-free"), RecipeIngredient(2, 100.0, BaseUnit.GRAM))

        val result = RecipePreferencesFilter.filter(
            listOf(vegetarian, both, meat),
            UserPreferences(vegetarianOnly = true, glutenFreeOnly = true),
            catalog,
        )

        assertEquals(listOf("both"), result.map { it.recipe.id })
    }

    @Test
    fun `online filters use resolved categories and ingredient text`() {
        val safeRecipe = onlineMatch("овощное рагу", listOf(onlineIngredient("Молоко", milk)))
        val dairyRecipe = onlineMatch("каша", listOf(onlineIngredient("Молоко", milk)))
        val meatRecipe = onlineMatch("курица", listOf(onlineIngredient("Курица", chicken)))
        val flourRecipe = onlineMatch("оладьи", listOf(onlineIngredient("Пшеничная мука", flour)))

        assertEquals(
            listOf("курица", "оладьи"),
            RecipePreferencesFilter.filterOnline(
                listOf(safeRecipe, dairyRecipe, meatRecipe, flourRecipe),
                UserPreferences(excludedCategories = setOf(ProductCategory.DAIRY)),
            ).map { it.recipe.title },
        )
        assertEquals(
            listOf("овощное рагу", "каша"),
            RecipePreferencesFilter.filterOnline(
                listOf(safeRecipe, dairyRecipe, meatRecipe, flourRecipe),
                UserPreferences(vegetarianOnly = true, glutenFreeOnly = true),
            ).map { it.recipe.title },
        )
    }

    private fun onlineIngredient(name: String, product: CatalogProduct) = OnlineIngredientAvailability(
        source = OnlineIngredient(name, "100 г", nameRu = name),
        product = product,
        requiredAmount = 100.0,
        availableAmount = 100.0,
    )

    private fun onlineMatch(title: String, ingredients: List<OnlineIngredientAvailability>) = OnlineRecipeMatch(
        recipe = OnlineRecipe(
            id = title,
            title = title,
            imageUrl = "",
            category = "Ужин",
            cuisine = "",
            sourceUrl = "https://example.com",
            youtubeUrl = null,
            ingredients = ingredients.map { it.source },
            cachedAt = 0,
        ),
        ingredients = ingredients,
        urgencyScore = 0,
    )

    private fun match(id: String, tags: Set<String>, ingredient: RecipeIngredient): RecipeMatch {
        val recipe = Recipe(
            id = id,
            title = id,
            titleEn = id,
            emoji = "🍽️",
            minutes = 20,
            servings = 2,
            cuisine = "Домашняя",
            mealType = "Ужин",
            difficulty = "Легко",
            calories = 250,
            tags = tags,
            ingredients = listOf(ingredient),
            steps = emptyList(),
        )
        return RecipeMatch(recipe, listOf(IngredientAvailability(ingredient, ingredient.amount)), 0)
    }
}
