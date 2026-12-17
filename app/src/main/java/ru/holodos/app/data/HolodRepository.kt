package ru.holodos.app.data

import androidx.room.withTransaction
import java.time.LocalDate
import ru.holodos.app.domain.usableOn
import ru.holodos.app.domain.validConsumption
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import ru.holodos.app.data.local.CatalogProductEntity
import ru.holodos.app.data.local.FavoriteEntity
import ru.holodos.app.data.local.FamilyInviteEntity
import ru.holodos.app.data.local.FamilyMemberEntity
import ru.holodos.app.data.local.HouseholdEntity
import ru.holodos.app.data.local.UserEntity
import ru.holodos.app.data.local.RecipeEntity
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
import ru.holodos.app.domain.DemoUser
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
    internal val db: HolodDatabase,
    private val onlineProvider: OnlineRecipeProvider = RacionRecipeProvider(),
    val sync: ru.holodos.app.data.cloud.FamilySync? = null,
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
        dao.ensureHousehold(HouseholdEntity("demo-family", sync?.name ?: "Семья Морозовых"))
        if (sync != null) {
            if (dao.catalogCount()==0) dao.upsertCatalog(DemoData.products)
            dao.ensureRecipes(DemoData.allRecipes.map { RecipeEntity(it.id, "local") })
            return@withTransaction
        }
        dao.renameDemoUser("anya", "Аня", DemoAccounts.child.name)
        dao.renameDemoUser("sasha", "Саша", DemoAccounts.newcomer.name)
        dao.renameDemoUser("sasha", "Поля", DemoAccounts.newcomer.name)
        dao.renameDemoAuthor("Аня", DemoAccounts.child.name)
        dao.renameDemoAuthor("Саша", DemoAccounts.newcomer.name)
        dao.renameDemoAuthor("Поля", DemoAccounts.newcomer.name)
        dao.ensureUsers(DemoAccounts.all.map { UserEntity(it.id, it.name, it.role.name, it.emoji) })
        dao.ensureRecipes(DemoData.allRecipes.map { RecipeEntity(it.id, "local") })
        dao.deleteOnlineRecipesByLanguage("legacy")
        dao.pruneRecipeIds()
        val fresh = dao.catalogCount() == 0
        if (fresh) dao.upsertCatalog(DemoData.products)
        if (fresh || dao.needsDemoStockUpgrade()) {
            fillDemoStock()
        }
        if (dao.familyMemberCount() == 0) {
            val joinedAt = System.currentTimeMillis()
            dao.upsertFamilyMembers(
                listOf(DemoAccounts.mother, DemoAccounts.father, DemoAccounts.child).mapIndexed { index, user ->
                    FamilyMemberEntity(
                        userId = user.id,
                        familyRole = requireNotNull(user.familyRole).name,
                        joinedAt = joinedAt + index,
                    )
                }
            )
        }
    }

    private suspend fun fillDemoStock() {
        val today = LocalDate.now()
        val catalogIds = dao.getCatalog().map { it.id }.toSet()
        val available = dao.getBatches().filter { it.expiresEpochDay >= today.toEpochDay() }
            .groupBy { it.productId }.mapValues { (_, lots) -> lots.sumOf { it.quantity } }
        for (item in DemoData.initialStock) {
            val difference = item.quantity - (available[item.productId] ?: 0.0)
            if (difference <= 0.0 || item.productId !in catalogIds) continue
            dao.upsertBatch(PantryBatchEntity(
                UUID.randomUUID().toString(), item.productId, difference,
                today.plusDays(item.days).toEpochDay(), item.author,
            ))
        }
        dao.insertHistory(HistoryEntity(actor = "ХолодОС", action = "DEMO_STOCK_V2",
            details = "Демонстрационный холодильник заполнен"))
    }

    fun canResetDemo(user: DemoUser): Boolean =
        sync == null && user.id == DemoAccounts.mother.id && user.familyRole == FamilyRole.OWNER

    suspend fun resetDemoStock(user: DemoUser) {
        check(canResetDemo(user))
        db.withTransaction {
            dao.clearDemoPantry()
            dao.clearDemoShopping()
            dao.clearDemoStockHistory()
            fillDemoStock()
            check(dao.getBatches().size == DemoData.initialStock.size)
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
            dao.ensureUsers(listOf(UserEntity(userId, name, AppRole.USER.name, emoji)))
            dao.upsertFamilyMember(
                FamilyMemberEntity(
                    userId = userId,
                    familyRole = FamilyRole.ADULT.name,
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
        val recipes = onlineProvider.search(normalizedQuery, dao.getOnlineRecipes().map { it.id }.toSet())
        if (recipes.isNotEmpty()) {
            replaceOnlineRecipes(recipes)
        }
        return recipes.size
    }

    suspend fun refreshOnlineRecommendations(): Int {
        val selectedProducts = getPantrySnapshot().usableOn(LocalDate.now())
            .sortedWith(compareBy<PantryItem> { it.nearestExpiry }.thenByDescending { it.totalQuantity })
            .distinctBy { it.product.id }
            .take(MAX_RECOMMENDATION_INGREDIENTS)
            .map { it.product }
        if (selectedProducts.isEmpty()) return 0
        val recipes = onlineProvider.recommendByIngredients(
            selectedProducts.map { it.name }, limit = 4, known = dao.getOnlineRecipes().map { it.id }.toSet(),
        )
        if (recipes.isNotEmpty()) replaceOnlineRecipes(recipes)
        return recipes.size
    }

    private suspend fun replaceOnlineRecipes(recipes: List<OnlineRecipe>) = db.withTransaction {
        val cached = dao.getOnlineRecipes().associateBy { it.id }
        dao.ensureRecipes(recipes.map { RecipeEntity(it.id, "online") })
        dao.upsertOnlineRecipes(recipes.map { it.toEntity(cached[it.id]) })
        dao.deleteOldOnlineRecipes(System.currentTimeMillis() - ONLINE_CACHE_MAX_AGE_MILLIS)
        dao.trimOnlineRecipeCache(ONLINE_CACHE_MAX_ITEMS)
        dao.pruneRecipeIds()
    }

    fun close() = Unit

    suspend fun addProduct(productId: Long, quantity: Double, expiresOn: LocalDate, actor: String) = db.withTransaction {
        if (!quantity.isFinite() || quantity <= 0) return@withTransaction
        val product = dao.getCatalog().firstOrNull { it.id == productId } ?: return@withTransaction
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
        if (!quantity.isFinite() || quantity <= 0.0) return@withTransaction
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

    suspend fun consumeRecipe(match: RecipeMatch, servings: Int, actualAmounts: Map<Long, Double>, actor: String): Boolean {
        val suggested = match.recipe.ingredients.groupBy { it.productId }.mapValues { (_, rows) ->
            rows.sumOf { it.amount } * servings / match.recipe.servings
        }
        return consume(match.recipe.title, servings, suggested, actualAmounts, actor, "COOK_RECIPE")
    }

    suspend fun consumeOnlineRecipe(match: OnlineRecipeMatch, servings: Int, actualAmounts: Map<Long, Double>, actor: String) =
        consume(match.recipe.title, servings, OnlineRecipeMatcher.consumptionAmounts(match, servings),
            actualAmounts, actor, "COOK_ONLINE_RECIPE")

    private suspend fun consume(
        title: String, servings: Int, suggested: Map<Long, Double>, actual: Map<Long, Double>,
        actor: String, action: String,
    ): Boolean = db.withTransaction {
        val today = LocalDate.now().toEpochDay()
        val amounts = suggested.mapValues { (id, value) -> actual[id] ?: value }
        val lots = amounts.keys.associateWith { id ->
            dao.getBatchesForProduct(id).filter { it.expiresEpochDay >= today }
        }
        // Validate the entire meal before changing any batch, including after a stale dialog.
        if (servings <= 0 || !validConsumption(amounts, lots.mapValues { it.value.sumOf { lot -> lot.quantity } })) {
            return@withTransaction false
        }
        val products = dao.getCatalog().associateBy { it.id }
        val details = amounts.filterValues { it > 0 }.map { (id, amount) ->
            var remaining = amount
            for (lot in lots.getValue(id)) {
                if (remaining <= 0) break
                val used = minOf(remaining, lot.quantity)
                remaining -= used
                val left = lot.quantity - used
                if (left <= 1e-8) dao.deleteBatch(lot) else dao.updateBatch(lot.copy(quantity = left))
            }
            val product = products.getValue(id)
            "${product.nameRu} ${formatAmount(amount)} ${unitLabel(product.baseUnit)}"
        }
        dao.insertHistory(HistoryEntity(actor = actor, action = action,
            details = "Приготовлено: $title ($servings порц.) • ${details.joinToString()}"))
        true
    }

    fun observeFavorites(userId: String): Flow<Set<String>> =
        dao.observeFavorites(userId).map { rows -> rows.map { it.recipeId }.toSet() }

    suspend fun toggleFavorite(userId: String, recipeId: String, favorite: Boolean) = db.withTransaction {
        if (favorite) {
            // The cache may have expired while the card was open.
            val source = if (DemoData.allRecipes.any { it.id == recipeId }) "local" else "online"
            dao.ensureRecipes(listOf(RecipeEntity(recipeId, source)))
            dao.addFavorite(FavoriteEntity(userId, recipeId))
        } else {
            dao.removeFavorite(userId, recipeId)
            dao.pruneRecipeIds()
        }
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

    private suspend fun protectedProduct(id: Long) =
        DemoData.allRecipes.any { recipe -> recipe.ingredients.any { it.productId == id } } || dao.inUse(id)

    suspend fun upsertCatalogProduct(product: CatalogProduct): Boolean = db.withTransaction {
        val old = dao.getCatalog().firstOrNull { it.id == product.id }
        if (old != null && old.baseUnit != product.baseUnit.name && protectedProduct(product.id)) return@withTransaction false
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
        true
    }

    suspend fun deleteCatalogProduct(product: CatalogProduct): Boolean = db.withTransaction {
        if (protectedProduct(product.id)) return@withTransaction false
        dao.deleteCatalogProduct(product.id)
        dao.insertHistory(
            HistoryEntity(
                actor = "Администратор",
                action = "CATALOG_DELETE",
                details = "Справочник: удалён продукт «${product.name}»",
            )
        )
        true
    }

    fun matches(pantry: List<PantryItem>, recipes: List<Recipe> = DemoData.allRecipes): List<RecipeMatch> {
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

fun formatAmount(value: Double): String =
    java.text.DecimalFormat("0.######").apply { isGroupingUsed = false }.format(value)

fun unitLabel(unit: String): String = when (unit) {
    BaseUnit.GRAM.name -> "г"
    BaseUnit.MILLILITER.name -> "мл"
    else -> "шт."
}

fun unitLabel(unit: BaseUnit): String = unitLabel(unit.name)

