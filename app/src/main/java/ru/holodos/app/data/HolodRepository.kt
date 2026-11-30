package ru.holodos.app.data

import androidx.room.withTransaction
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import ru.holodos.app.data.local.CatalogProductEntity
import ru.holodos.app.data.local.FavoriteEntity
import ru.holodos.app.data.local.FamilyInviteEntity
import ru.holodos.app.data.local.FamilyMemberEntity
import ru.holodos.app.data.local.HistoryEntity
import ru.holodos.app.data.local.HolodDatabase
import ru.holodos.app.data.local.PantryBatchEntity
import ru.holodos.app.data.local.OnlineRecipeEntity
import ru.holodos.app.data.local.ShoppingItemEntity
import ru.holodos.app.data.local.UserPreferenceEntity
import ru.holodos.app.domain.BaseUnit
import ru.holodos.app.domain.ActiveFamilyInvite
import ru.holodos.app.domain.AppRole
import ru.holodos.app.domain.CatalogProduct
import ru.holodos.app.domain.DemoAccounts
import ru.holodos.app.domain.FamilyInviteGenerator
import ru.holodos.app.domain.FamilyJoinResult
import ru.holodos.app.domain.FamilyMember
import ru.holodos.app.domain.FamilyRole
import ru.holodos.app.domain.HistoryEntry
import ru.holodos.app.domain.IngredientAvailability
import ru.holodos.app.domain.PantryBatch
import ru.holodos.app.domain.PantryItem
import ru.holodos.app.domain.OnlineIngredient
import ru.holodos.app.domain.OnlineRecipe
import ru.holodos.app.domain.OnlineRecipeMatch
import ru.holodos.app.domain.OnlineRecipeMatcher
import ru.holodos.app.domain.ProductCategory
import ru.holodos.app.domain.Recipe
import ru.holodos.app.domain.RecipeMatch
import ru.holodos.app.domain.RecipeMatcher
import ru.holodos.app.domain.ShoppingItem
import ru.holodos.app.domain.UserPreferences

class HolodRepository(
    private val db: HolodDatabase,
    private val onlineProvider: OnlineRecipeProvider = RacionRecipeProvider(),
) {
    private val dao = db.holodDao()

    val catalog: Flow<List<CatalogProduct>> = dao.observeCatalog().map { entities -> entities.map { it.toDomain() } }

    val pantry: Flow<List<PantryItem>> = combine(dao.observeCatalog(), dao.observeBatches()) { products, batches ->
        val byId = products.associateBy { it.id }
        batches.groupBy { it.productId }.mapNotNull { (productId, productBatches) ->
            val product = byId[productId]?.toDomain() ?: return@mapNotNull null
            PantryItem(
                product = product,
                batches = productBatches.map {
                    PantryBatch(it.id, it.quantity, LocalDate.ofEpochDay(it.expiresEpochDay), it.addedBy)
                },
            )
        }.sortedBy { it.nearestExpiry }
    }

    val shopping: Flow<List<ShoppingItem>> = combine(dao.observeCatalog(), dao.observeShopping()) { products, items ->
        val byId = products.associateBy { it.id }
        items.mapNotNull { item ->
            byId[item.productId]?.toDomain()?.let { ShoppingItem(it, item.quantity, item.checked) }
        }
    }

    val history: Flow<List<HistoryEntry>> = dao.observeHistory().map { rows ->
        rows.map { HistoryEntry(it.id, it.actor, it.action, it.details, it.createdAt, it.undoable) }
    }

    val familyMembers: Flow<List<FamilyMember>> = dao.observeFamilyMembers().map { rows ->
        rows.map {
            FamilyMember(
                userId = it.userId,
                name = it.name,
                appRole = AppRole.valueOf(it.appRole),
                familyRole = FamilyRole.valueOf(it.familyRole),
                emoji = it.emoji,
                joinedAt = it.joinedAt,
            )
        }
    }

    val onlineRecipes: Flow<List<OnlineRecipe>> = dao.observeOnlineRecipes(currentRecipeLanguage()).map { rows ->
        rows.map { it.toDomain() }
    }

    suspend fun seedIfNeeded() = db.withTransaction {
        dao.deleteOnlineRecipesByLanguage("legacy")
        val catalogWasEmpty = dao.catalogCount() == 0
        val existingProductIds = dao.getCatalog().mapTo(mutableSetOf()) { it.id }
        dao.upsertCatalog(DemoData.products.filterNot { it.id in existingProductIds })
        if (catalogWasEmpty) {
            val today = LocalDate.now()
            listOf(
                PantryBatchEntity(UUID.randomUUID().toString(), DemoData.MILK_25, 700.0, today.plusDays(1).toEpochDay(), "Мама"),
                PantryBatchEntity(UUID.randomUUID().toString(), DemoData.EGGS, 8.0, today.plusDays(8).toEpochDay(), "Папа"),
                PantryBatchEntity(UUID.randomUUID().toString(), DemoData.FLOUR, 450.0, today.plusMonths(4).toEpochDay(), "Мама"),
                PantryBatchEntity(UUID.randomUUID().toString(), DemoData.APPLE, 300.0, today.plusDays(4).toEpochDay(), "Аня"),
                PantryBatchEntity(UUID.randomUUID().toString(), DemoData.SUGAR, 300.0, today.plusMonths(10).toEpochDay(), "Мама"),
                PantryBatchEntity(UUID.randomUUID().toString(), DemoData.CHEESE, 120.0, today.plusDays(5).toEpochDay(), "Папа"),
                PantryBatchEntity(UUID.randomUUID().toString(), DemoData.TOMATO, 240.0, today.plusDays(3).toEpochDay(), "Папа"),
            ).forEach { dao.upsertBatch(it) }
            dao.insertHistory(HistoryEntity(actor = "ХолодОС", action = "DEMO", details = "Демонстрационный холодильник готов"))
        }
        if (dao.familyMemberCount() == 0) {
            val joinedAt = System.currentTimeMillis()
            dao.upsertFamilyMembers(
                listOf(DemoAccounts.mother, DemoAccounts.father, DemoAccounts.child).mapIndexed { index, user ->
                    FamilyMemberEntity(
                        userId = user.id,
                        name = user.name,
                        appRole = user.role.name,
                        familyRole = requireNotNull(user.familyRole).name,
                        emoji = user.emoji,
                        joinedAt = joinedAt + index,
                    )
                }
            )
        }
    }

    suspend fun generateFamilyInvite(actor: String): ActiveFamilyInvite = db.withTransaction {
        val invite = FamilyInviteGenerator.create()
        val now = System.currentTimeMillis()
        val expiresAt = now + 24 * 60 * 60 * 1_000L
        dao.upsertFamilyInvite(
            FamilyInviteEntity(
                tokenHash = invite.tokenHash,
                createdAt = now,
                expiresAt = expiresAt,
                createdBy = actor,
            )
        )
        dao.insertHistory(HistoryEntity(actor = actor, action = "FAMILY_INVITE", details = "Создан одноразовый код приглашения"))
        ActiveFamilyInvite(invite.token, expiresAt)
    }

    suspend fun revokeFamilyInvite(actor: String) = db.withTransaction {
        dao.deleteFamilyInvite()
        dao.insertHistory(HistoryEntity(actor = actor, action = "FAMILY_INVITE_REVOKE", details = "Код приглашения отозван"))
    }

    suspend fun joinFamily(token: String, userId: String, name: String, emoji: String): FamilyJoinResult =
        db.withTransaction {
            val invite = dao.getFamilyInvite() ?: return@withTransaction FamilyJoinResult.INVALID_CODE
            val now = System.currentTimeMillis()
            if (invite.expiresAt <= now) {
                dao.deleteFamilyInvite()
                return@withTransaction FamilyJoinResult.EXPIRED
            }
            if (invite.usesLeft <= 0 || !FamilyInviteGenerator.verify(token.trim(), invite.tokenHash)) {
                return@withTransaction FamilyJoinResult.INVALID_CODE
            }
            dao.upsertFamilyMember(
                FamilyMemberEntity(
                    userId = userId,
                    name = name,
                    appRole = AppRole.USER.name,
                    familyRole = FamilyRole.ADULT.name,
                    emoji = emoji,
                    joinedAt = now,
                )
            )
            dao.deleteFamilyInvite()
            dao.insertHistory(
                HistoryEntity(
                    actor = name,
                    action = "FAMILY_JOIN",
                    details = "$name присоединился к семейному холодильнику",
                )
            )
            FamilyJoinResult.SUCCESS
        }

    suspend fun changeFamilyRole(member: FamilyMember, role: FamilyRole, actor: String) = db.withTransaction {
        if (member.familyRole == FamilyRole.OWNER || role == FamilyRole.OWNER) return@withTransaction
        dao.updateFamilyRole(member.userId, role.name)
        dao.insertHistory(
            HistoryEntity(
                actor = actor,
                action = "FAMILY_ROLE",
                details = "Роль ${member.name} изменена на ${role.name}",
            )
        )
    }

    suspend fun getPantrySnapshot(): List<PantryItem> {
        val products = dao.getCatalog().associateBy { it.id }
        return dao.getBatches()
            .groupBy { it.productId }
            .mapNotNull { (productId, productBatches) ->
                val product = products[productId]?.toDomain() ?: return@mapNotNull null
                PantryItem(
                    product = product,
                    batches = productBatches.map {
                        PantryBatch(it.id, it.quantity, LocalDate.ofEpochDay(it.expiresEpochDay), it.addedBy)
                    },
                )
            }
            .sortedBy { it.nearestExpiry }
    }

    suspend fun refreshOnlineRecipes(query: String): Int {
        val normalizedQuery = query.trim().ifBlank { "паста" }
        val recipes = onlineProvider.search(normalizedQuery)
        if (recipes.isNotEmpty()) {
            replaceOnlineRecipes(recipes)
        }
        return recipes.size
    }

    suspend fun refreshOnlineRecommendations(): List<String> {
        val selectedProducts = getPantrySnapshot()
            .sortedWith(compareBy<PantryItem> { it.nearestExpiry }.thenByDescending { it.totalQuantity })
            .distinctBy { it.product.id }
            .take(MAX_RECOMMENDATION_INGREDIENTS)
            .map { it.product }
        if (selectedProducts.isEmpty()) return emptyList()
        val recipes = onlineProvider.recommendByIngredients(selectedProducts.map { it.name })
        if (recipes.isNotEmpty()) replaceOnlineRecipes(recipes)
        return selectedProducts.map { it.name }
    }

    private suspend fun replaceOnlineRecipes(recipes: List<OnlineRecipe>) = db.withTransaction {
        val cached = dao.getOnlineRecipes().associateBy { it.id }
        dao.upsertOnlineRecipes(recipes.map { it.toEntity(cached[it.id]) })
        dao.deleteOldOnlineRecipes(System.currentTimeMillis() - ONLINE_CACHE_MAX_AGE_MILLIS)
        dao.trimOnlineRecipeCache(ONLINE_CACHE_MAX_ITEMS)
    }

    fun close() = Unit

    suspend fun addProduct(productId: Long, quantity: Double, expiresOn: LocalDate, actor: String) {
        val product = dao.getCatalog().firstOrNull { it.id == productId } ?: return
        dao.upsertBatch(
            PantryBatchEntity(
                id = UUID.randomUUID().toString(),
                productId = productId,
                quantity = quantity,
                expiresEpochDay = expiresOn.toEpochDay(),
                addedBy = actor,
            )
        )
        dao.insertHistory(
            HistoryEntity(
                actor = actor,
                action = "ADD_PRODUCT",
                details = "Добавлено: ${product.nameRu}, ${formatAmount(quantity)} ${unitLabel(product.baseUnit)}",
                undoable = false,
            )
        )
    }

    suspend fun updateBatch(batchId: String, quantity: Double, expiresOn: LocalDate, actor: String) = db.withTransaction {
        if (quantity <= 0.0) return@withTransaction
        val old = dao.getBatch(batchId) ?: return@withTransaction
        val product = dao.getCatalog().firstOrNull { it.id == old.productId } ?: return@withTransaction
        dao.updateBatch(old.copy(quantity = quantity, expiresEpochDay = expiresOn.toEpochDay()))
        dao.insertHistory(
            HistoryEntity(
                actor = actor,
                action = "UPDATE_PRODUCT",
                details = "Изменено: ${product.nameRu}, ${formatAmount(quantity)} ${unitLabel(product.baseUnit)}, до $expiresOn",
            )
        )
    }

    suspend fun deleteBatch(batchId: String, actor: String) = db.withTransaction {
        val batch = dao.getBatch(batchId) ?: return@withTransaction
        val product = dao.getCatalog().firstOrNull { it.id == batch.productId }
        dao.deleteBatch(batch)
        dao.insertHistory(
            HistoryEntity(
                actor = actor,
                action = "DELETE_PRODUCT",
                details = "Удалено: ${product?.nameRu ?: "продукт"}, ${formatAmount(batch.quantity)} ${unitLabel(product?.baseUnit ?: BaseUnit.GRAM.name)}",
            )
        )
    }

    suspend fun mergeMatchingBatches(productId: Long, actor: String) = db.withTransaction {
        val batches = dao.getBatchesForProduct(productId)
        val duplicateGroups = batches.groupBy { it.expiresEpochDay }.values.filter { it.size > 1 }
        if (duplicateGroups.isEmpty()) return@withTransaction
        duplicateGroups.forEach { group ->
            val keeper = group.minBy { it.createdAt }
            dao.updateBatch(keeper.copy(quantity = group.sumOf { it.quantity }))
            group.filterNot { it.id == keeper.id }.forEach { dao.deleteBatch(it) }
        }
        val product = dao.getCatalog().firstOrNull { it.id == productId }
        dao.insertHistory(
            HistoryEntity(
                actor = actor,
                action = "MERGE_BATCHES",
                details = "Объединены партии: ${product?.nameRu ?: "продукт"}",
            )
        )
    }

    suspend fun addMissingToShopping(match: RecipeMatch, actor: String) = db.withTransaction {
        match.missing.forEach { missing ->
            val old = dao.getShoppingItem(missing.ingredient.productId)
            dao.upsertShopping(
                ShoppingItemEntity(
                    productId = missing.ingredient.productId,
                    quantity = (old?.quantity ?: 0.0) + missing.missing,
                    checked = false,
                )
            )
        }
        dao.insertHistory(
            HistoryEntity(actor = actor, action = "SHOPPING", details = "Добавлены покупки для «${match.recipe.title}»")
        )
    }

    suspend fun addOnlineMissingToShopping(match: OnlineRecipeMatch, actor: String) = db.withTransaction {
        match.missing.forEach { missing ->
            val product = missing.product ?: return@forEach
            val quantity = missing.missingAmount ?: return@forEach
            val old = dao.getShoppingItem(product.id)
            dao.upsertShopping(
                ShoppingItemEntity(
                    productId = product.id,
                    quantity = (old?.quantity ?: 0.0) + quantity,
                    checked = false,
                )
            )
        }
        dao.insertHistory(
            HistoryEntity(actor = actor, action = "SHOPPING", details = "Добавлены покупки для интернет-рецепта «${match.recipe.title}»")
        )
    }

    suspend fun toggleShopping(productId: Long, checked: Boolean) {
        val old = dao.getShoppingItem(productId) ?: return
        dao.upsertShopping(old.copy(checked = checked))
    }

    suspend fun removeShopping(productId: Long) = dao.deleteShopping(productId)

    suspend fun purchaseShopping(productId: Long, expiresOn: LocalDate, actor: String) = db.withTransaction {
        val item = dao.getShoppingItem(productId) ?: return@withTransaction
        addProduct(productId, item.quantity, expiresOn, actor)
        dao.deleteShopping(productId)
    }

    suspend fun consumeRecipe(match: RecipeMatch, servings: Int, actualAmounts: Map<Long, Double>, actor: String) {
        val factor = servings.toDouble() / match.recipe.servings
        db.withTransaction {
            match.recipe.ingredients.forEach { ingredient ->
                var remaining = actualAmounts[ingredient.productId] ?: ingredient.amount * factor
                val batches = dao.getBatchesForProduct(ingredient.productId)
                for (batch in batches) {
                    if (remaining <= 0.001) break
                    val used = minOf(remaining, batch.quantity)
                    remaining -= used
                    val left = batch.quantity - used
                    if (left <= 0.001) dao.deleteBatch(batch) else dao.updateBatch(batch.copy(quantity = left))
                }
            }
            dao.insertHistory(
                HistoryEntity(
                    actor = actor,
                    action = "COOK_RECIPE",
                    details = "Приготовлено: ${match.recipe.title} ($servings порц.)",
                    undoable = false,
                )
            )
        }
    }

    suspend fun consumeOnlineRecipe(
        match: OnlineRecipeMatch,
        servings: Int,
        actualAmounts: Map<Long, Double>,
        actor: String,
    ) = db.withTransaction {
        val consumed = linkedMapOf<Long, Pair<CatalogProduct, Double>>()
        val suggestedAmounts = OnlineRecipeMatcher.consumptionAmounts(match, servings)
        match.ingredients
            .filter { it.isExact && !it.isOptional }
            .groupBy { requireNotNull(it.product).id }
            .forEach { (productId, rows) ->
                val product = requireNotNull(rows.first().product)
                val suggested = requireNotNull(suggestedAmounts[productId])
                var remaining = (actualAmounts[productId] ?: suggested).coerceAtLeast(0.0)
                val requested = remaining
                for (batch in dao.getBatchesForProduct(productId)) {
                    if (remaining <= 0.001) break
                    val used = minOf(remaining, batch.quantity)
                    remaining -= used
                    val left = batch.quantity - used
                    if (left <= 0.001) dao.deleteBatch(batch) else dao.updateBatch(batch.copy(quantity = left))
                }
                val actuallyConsumed = requested - remaining
                if (actuallyConsumed > 0.001) consumed[productId] = product to actuallyConsumed
            }

        val details = consumed.values.joinToString { (product, amount) ->
            "${product.name} ${formatAmount(amount)} ${unitLabel(product.baseUnit)}"
        }
        dao.insertHistory(
            HistoryEntity(
                actor = actor,
                action = "COOK_ONLINE_RECIPE",
                details = buildString {
                    append("Приготовлено: ${match.recipe.title} ($servings порц.)")
                    if (details.isNotBlank()) append(" • $details")
                },
                undoable = false,
            )
        )
    }

    fun observeFavorites(userId: String): Flow<Set<String>> =
        dao.observeFavorites(userId).map { rows -> rows.map { it.recipeId }.toSet() }

    suspend fun toggleFavorite(userId: String, recipeId: String, favorite: Boolean) {
        if (favorite) dao.addFavorite(FavoriteEntity(userId, recipeId)) else dao.removeFavorite(userId, recipeId)
    }

    fun observePreferences(userId: String): Flow<UserPreferences> =
        dao.observePreferences(userId).map { row ->
            row?.let {
                UserPreferences(
                    vegetarianOnly = it.vegetarianOnly,
                    glutenFreeOnly = it.glutenFreeOnly,
                    excludedCategories = it.excludedCategoriesCsv
                        .split(',')
                        .mapNotNull { value ->
                            value.takeIf(String::isNotBlank)?.let { runCatching { ProductCategory.valueOf(it) }.getOrNull() }
                        }
                        .toSet(),
                )
            } ?: UserPreferences()
        }

    suspend fun savePreferences(userId: String, preferences: UserPreferences) {
        dao.upsertPreferences(
            UserPreferenceEntity(
                userId = userId,
                vegetarianOnly = preferences.vegetarianOnly,
                glutenFreeOnly = preferences.glutenFreeOnly,
                excludedCategoriesCsv = preferences.excludedCategories.joinToString(",") { it.name },
            )
        )
    }

    suspend fun upsertCatalogProduct(product: CatalogProduct) {
        val id = if (product.id == 0L) dao.nextCatalogId() else product.id
        dao.upsertProduct(
            CatalogProductEntity(
                id = id,
                nameRu = product.name,
                nameEn = product.nameEn,
                category = product.category.name,
                baseUnit = product.baseUnit.name,
                gramsPerPiece = product.gramsPerPiece,
                densityGramsPerMilliliter = product.densityGramsPerMilliliter,
            )
        )
        dao.insertHistory(
            HistoryEntity(
                actor = "Администратор",
                action = "CATALOG_UPSERT",
                details = "Справочник: сохранён продукт «${product.name}»",
            )
        )
    }

    suspend fun deleteCatalogProduct(product: CatalogProduct) = db.withTransaction {
        dao.deleteCatalogProduct(product.id)
        dao.insertHistory(
            HistoryEntity(
                actor = "Администратор",
                action = "CATALOG_DELETE",
                details = "Справочник: удалён продукт «${product.name}»",
            )
        )
    }

    fun matches(pantry: List<PantryItem>, recipes: List<Recipe> = DemoData.recipes): List<RecipeMatch> {
        return RecipeMatcher.match(pantry, recipes)
    }
}

private fun CatalogProductEntity.toDomain() = CatalogProduct(
    id = id,
    name = nameRu,
    nameEn = nameEn,
    category = ProductCategory.valueOf(category),
    baseUnit = BaseUnit.valueOf(baseUnit),
    gramsPerPiece = gramsPerPiece,
    densityGramsPerMilliliter = densityGramsPerMilliliter,
)

private const val INGREDIENT_SEPARATOR = "\u001E"
private const val FIELD_SEPARATOR = "\u001F"
private const val ONLINE_CACHE_MAX_AGE_MILLIS = 30L * 24 * 60 * 60 * 1_000
private const val ONLINE_CACHE_MAX_ITEMS = 120
private const val MAX_RECOMMENDATION_INGREDIENTS = 3

private fun OnlineRecipe.toEntity(cached: OnlineRecipeEntity? = null): OnlineRecipeEntity {
    val packedIngredients = ingredients.joinToString(INGREDIENT_SEPARATOR) { "${it.measure}$FIELD_SEPARATOR${it.name}" }
    val localizedIngredients = if (ingredients.any { it.nameRu != null || it.measureRu != null }) {
        ingredients.joinToString(INGREDIENT_SEPARATOR) {
            "${it.measureRu.orEmpty()}$FIELD_SEPARATOR${it.nameRu.orEmpty()}"
        }
    } else null
    return OnlineRecipeEntity(
    id = id,
    title = title,
    imageUrl = imageUrl,
    category = category,
    cuisine = cuisine,
    sourceUrl = sourceUrl,
    youtubeUrl = youtubeUrl,
    ingredientsPacked = packedIngredients,
    cachedAt = cachedAt,
    titleRu = titleRu ?: cached?.titleRu,
    categoryRu = categoryRu ?: cached?.categoryRu,
    cuisineRu = cuisineRu ?: cached?.cuisineRu,
    ingredientsRuPacked = localizedIngredients,
    translatedAt = System.currentTimeMillis(),
    minutes = minutes,
    calories = calories,
    tagsPacked = tags.joinToString(FIELD_SEPARATOR),
    language = language,
    )
}

private fun OnlineRecipeEntity.toDomain(): OnlineRecipe {
    val translatedIngredients = ingredientsRuPacked?.split(INGREDIENT_SEPARATOR)
        ?.filter(String::isNotBlank)
        ?.map { packed ->
            val fields = packed.split(FIELD_SEPARATOR, limit = 2)
            fields.getOrElse(1) { fields[0] } to fields.getOrElse(0) { "" }
        }
        .orEmpty()
    return OnlineRecipe(
    id = id,
    title = title,
    imageUrl = imageUrl,
    category = category,
    cuisine = cuisine,
    sourceUrl = sourceUrl,
    youtubeUrl = youtubeUrl,
    ingredients = ingredientsPacked.split(INGREDIENT_SEPARATOR)
        .filter(String::isNotBlank)
        .mapIndexed { index, packed ->
            val fields = packed.split(FIELD_SEPARATOR, limit = 2)
            OnlineIngredient(
                name = fields.getOrElse(1) { fields[0] },
                measure = fields.getOrElse(0) { "" },
                nameRu = translatedIngredients.getOrNull(index)?.first,
                measureRu = translatedIngredients.getOrNull(index)?.second,
            )
        },
    cachedAt = cachedAt,
    titleRu = titleRu,
    categoryRu = categoryRu,
    cuisineRu = cuisineRu,
    minutes = minutes,
    calories = calories,
    tags = tagsPacked.split(FIELD_SEPARATOR).filter(String::isNotBlank).toSet(),
    language = language,
    )
}

fun formatAmount(value: Double): String = if (value % 1.0 == 0.0) value.toInt().toString() else "%.1f".format(value)

fun unitLabel(unit: String): String = when (unit) {
    BaseUnit.GRAM.name -> "г"
    BaseUnit.MILLILITER.name -> "мл"
    else -> "шт."
}

fun unitLabel(unit: BaseUnit): String = unitLabel(unit.name)

