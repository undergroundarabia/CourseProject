package ru.holodos.app.domain

import java.time.LocalDate

enum class AppRole { GUEST, USER, ADMIN }
enum class FamilyRole { OWNER, ADULT, CHILD }
enum class ProductCategory { DAIRY, EGGS, FRUIT, VEGETABLES, MEAT, GRAINS, BAKING, OTHER }
enum class BaseUnit { GRAM, MILLILITER, PIECE }

data class DemoUser(
    val id: String,
    val name: String,
    val role: AppRole,
    val familyRole: FamilyRole? = null,
    val emoji: String,
)

data class FamilyMember(
    val userId: String,
    val name: String,
    val appRole: AppRole,
    val familyRole: FamilyRole,
    val emoji: String,
    val joinedAt: Long,
)

data class ActiveFamilyInvite(
    val token: String,
    val expiresAt: Long,
)

enum class FamilyJoinResult { SUCCESS, INVALID_CODE, EXPIRED }

data class OnlineIngredient(
    val name: String,
    val measure: String,
    val nameRu: String? = null,
    val measureRu: String? = null,
)

data class OnlineRecipe(
    val id: String,
    val title: String,
    val imageUrl: String,
    val category: String,
    val cuisine: String,
    val sourceUrl: String,
    val youtubeUrl: String?,
    val ingredients: List<OnlineIngredient>,
    val cachedAt: Long,
    val titleRu: String? = null,
    val categoryRu: String? = null,
    val cuisineRu: String? = null,
    val minutes: Int? = null,
    val calories: Int? = null,
    val tags: Set<String> = emptySet(),
    val language: String = "ru",
)

data class OnlineIngredientAvailability(
    val source: OnlineIngredient,
    val product: CatalogProduct?,
    val requiredAmount: Double?,
    val availableAmount: Double,
) {
    val missingAmount: Double?
        get() = requiredAmount?.let { (it - availableAmount).coerceAtLeast(0.0) }
    val isEnough: Boolean
        get() = requiredAmount != null && requiredAmount.isFinite() && requiredAmount > 0 && availableAmount + 1e-8 >= requiredAmount
    val isExact: Boolean
        get() = product != null && requiredAmount != null
    val isOptional: Boolean
        get() = source.measure.trim().lowercase() in setOf("to taste", "по вкусу")
}

data class OnlineRecipeMatch(
    val recipe: OnlineRecipe,
    val ingredients: List<OnlineIngredientAvailability>,
    val urgencyScore: Int,
) {
    val missing: List<OnlineIngredientAvailability>
        get() = ingredients.filter { it.isExact && !it.isEnough }
    val uncertain: List<OnlineIngredientAvailability>
        get() = ingredients.filterNot { it.isExact || it.isOptional }
    val canCook: Boolean
        get() = ingredients.any { it.isExact } && ingredients.all {
            it.product != null && if (it.isOptional) it.availableAmount > 0 else it.isEnough
        }
}

data class CatalogProduct(
    val id: Long,
    val name: String,
    val nameEn: String,
    val category: ProductCategory,
    val baseUnit: BaseUnit,
    val gramsPerPiece: Double? = null,
    val densityGramsPerMilliliter: Double? = null,
)

data class PantryBatch(
    val id: String,
    val quantity: Double,
    val expiresOn: LocalDate,
    val addedBy: String,
)

data class PantryItem(
    val product: CatalogProduct,
    val batches: List<PantryBatch>,
) {
    val totalQuantity: Double get() = batches.sumOf { it.quantity }
    val nearestExpiry: LocalDate get() = batches.minOf { it.expiresOn }
}

data class RecipeIngredient(
    val productId: Long,
    val amount: Double,
    val unit: BaseUnit,
)

data class Recipe(
    val id: String,
    val title: String,
    val titleEn: String,
    val emoji: String,
    val minutes: Int,
    val servings: Int,
    val cuisine: String,
    val mealType: String,
    val difficulty: String,
    val calories: Int,
    val tags: Set<String>,
    val ingredients: List<RecipeIngredient>,
    val steps: List<String>,
    val sourceName: String? = null,
    val sourceUrl: String? = null,
)

data class IngredientAvailability(
    val ingredient: RecipeIngredient,
    val available: Double,
) {
    val missing: Double get() = (ingredient.amount - available).coerceAtLeast(0.0)
    val isEnough: Boolean get() = ingredient.amount.isFinite() && ingredient.amount > 0 && missing <= 1e-8
}

data class RecipeMatch(
    val recipe: Recipe,
    val ingredients: List<IngredientAvailability>,
    val urgencyScore: Int,
) {
    val canCook: Boolean get() = ingredients.isNotEmpty() && ingredients.all { it.isEnough }
    val missing: List<IngredientAvailability> get() = ingredients.filterNot { it.isEnough }
}

data class ShoppingItem(
    val product: CatalogProduct,
    val quantity: Double,
    val checked: Boolean,
)

data class HistoryEntry(
    val id: Long,
    val actor: String,
    val action: String,
    val details: String,
    val createdAt: Long,
    val undoable: Boolean,
)

data class UserPreferences(
    val vegetarianOnly: Boolean = false,
    val glutenFreeOnly: Boolean = false,
    val excludedCategories: Set<ProductCategory> = emptySet(),
)

object DemoAccounts {
    val guest = DemoUser("guest", "Гость", AppRole.GUEST, emoji = "👀")
    val mother = DemoUser("mama", "Мама", AppRole.USER, FamilyRole.OWNER, "👩")
    val father = DemoUser("papa", "Папа", AppRole.USER, FamilyRole.ADULT, "👨")
    val child = DemoUser("anya", "Оля", AppRole.USER, FamilyRole.CHILD, "👧")
    val newcomer = DemoUser("sasha", "Коля", AppRole.USER, familyRole = null, emoji = "🧑")
    val admin = DemoUser("admin", "Администратор", AppRole.ADMIN, FamilyRole.OWNER, "🛠️")
    val all = listOf(guest, mother, father, child, newcomer, admin)
}

