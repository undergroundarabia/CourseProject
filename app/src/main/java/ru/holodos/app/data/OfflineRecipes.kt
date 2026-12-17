package ru.holodos.app.data

import org.json.JSONArray
import ru.holodos.app.data.local.CatalogProductEntity
import ru.holodos.app.domain.BaseUnit
import ru.holodos.app.domain.ProductCategory
import ru.holodos.app.domain.Recipe
import ru.holodos.app.domain.RecipeIngredient

/** The bundled collection is independent of the expiring online cache.
 * Amounts are expressed in each product's base unit, never in display units.
 */
internal object OfflineRecipes {
    private val glutenRisk = setOf(4L, 14L, 1036L, 1037L, 1044L, 1045L, 1046L, 1047L, 1054L)

    fun read(products: List<CatalogProductEntity>): List<Recipe> {
        val catalog = products.associateBy { it.id }
        val text = requireNotNull(javaClass.getResourceAsStream("/holodos-recipes.json"))
            .bufferedReader().use { it.readText() }
        val rows = JSONArray(text)
        return List(rows.length()) { index ->
            val row = rows.getJSONObject(index)
            val amounts = row.getJSONObject("ingredients")
            val ingredients = amounts.keys().asSequence().map { key ->
                val product = catalog.getValue(key.toLong())
                RecipeIngredient(product.id, amounts.getDouble(key), BaseUnit.valueOf(product.baseUnit))
            }.toList()
            val steps = row.getJSONArray("steps")
            Recipe(
                id = row.getString("id"),
                title = row.getString("title"),
                titleEn = row.getString("titleEn"),
                emoji = "🍽️",
                minutes = row.getInt("minutes"),
                servings = row.getInt("servings"),
                cuisine = row.getString("cuisine"),
                mealType = row.getString("mealType"),
                difficulty = row.getString("difficulty"),
                calories = row.getInt("calories"),
                tags = buildSet {
                    if (ingredients.none { catalog.getValue(it.productId).category == ProductCategory.MEAT.name })
                        add("vegetarian")
                    if (ingredients.none { it.productId in glutenRisk }) add("gluten-free")
                },
                ingredients = ingredients,
                steps = List(steps.length()) { steps.getString(it) },
            )
        }
    }
}
