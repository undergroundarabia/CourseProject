package ru.holodos.app.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

data class LocalStats(val users: Int,val families: Int,val recipes: Int)

@Dao
interface HolodDao {
    @Query("UPDATE users SET name=:name WHERE id=:id AND name=:old")
    suspend fun renameDemoUser(id: String, old: String, name: String)

    @Query("UPDATE pantry_batches SET addedBy=:name WHERE householdId='demo-family' AND addedBy=:old")
    suspend fun renameDemoAuthor(old: String, name: String)

    @Query("""SELECT (SELECT count(*) FROM users) AS users,
        (SELECT count(*) FROM households) AS families,
        (SELECT count(*) FROM recipes) AS recipes""")
    fun statistics(): Flow<LocalStats>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun ensureHousehold(item: HouseholdEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun ensureUsers(items: List<UserEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun ensureRecipes(items: List<RecipeEntity>)

    @Query("""DELETE FROM recipes WHERE source = 'online'
        AND id NOT IN (SELECT id FROM online_recipes)
        AND id NOT IN (SELECT recipeId FROM favorites)""")
    suspend fun pruneRecipeIds()

    @Query("SELECT * FROM catalog_products ORDER BY nameRu")
    fun observeCatalog(): Flow<List<CatalogProductEntity>>

    @Query("SELECT * FROM catalog_products ORDER BY nameRu")
    suspend fun getCatalog(): List<CatalogProductEntity>

    @androidx.room.Upsert
    suspend fun upsertCatalog(items: List<CatalogProductEntity>)

    @androidx.room.Upsert
    suspend fun upsertProduct(item: CatalogProductEntity)

    @Query("SELECT COALESCE(MAX(id), 0) + 1 FROM catalog_products")
    suspend fun nextCatalogId(): Long

    @Query("DELETE FROM catalog_products WHERE id = :productId")
    suspend fun deleteCatalogProduct(productId: Long)

    @Query("SELECT EXISTS(SELECT 1 FROM pantry_batches WHERE productId=:id) OR EXISTS(SELECT 1 FROM shopping_items WHERE productId=:id)")
    suspend fun inUse(id: Long): Boolean

    @Query("SELECT COUNT(*) FROM catalog_products")
    suspend fun catalogCount(): Int

    @Query("SELECT * FROM pantry_batches WHERE householdId = :householdId ORDER BY expiresEpochDay")
    fun observeBatches(householdId: String = "demo-family"): Flow<List<PantryBatchEntity>>

    @Query("SELECT * FROM pantry_batches WHERE householdId = :householdId ORDER BY expiresEpochDay")
    suspend fun getBatches(householdId: String = "demo-family"): List<PantryBatchEntity>

    @Query("SELECT * FROM pantry_batches WHERE productId = :productId AND householdId = :householdId ORDER BY expiresEpochDay")
    suspend fun getBatchesForProduct(productId: Long, householdId: String = "demo-family"): List<PantryBatchEntity>

    @Query("SELECT * FROM pantry_batches WHERE id = :batchId LIMIT 1")
    suspend fun getBatch(batchId: String): PantryBatchEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBatch(batch: PantryBatchEntity)

    @Update
    suspend fun updateBatch(batch: PantryBatchEntity)

    @Delete
    suspend fun deleteBatch(batch: PantryBatchEntity)

    @Query("DELETE FROM pantry_batches WHERE id = :id")
    suspend fun deleteBatchById(id: String)

    @Query("SELECT * FROM shopping_items WHERE householdId = :householdId ORDER BY checked, productId")
    fun observeShopping(householdId: String = "demo-family"): Flow<List<ShoppingItemEntity>>

    @Query("SELECT * FROM shopping_items WHERE householdId = :householdId AND productId = :productId")
    suspend fun getShoppingItem(productId: Long, householdId: String = "demo-family"): ShoppingItemEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertShopping(item: ShoppingItemEntity)

    @Query("DELETE FROM shopping_items WHERE householdId = :householdId AND productId = :productId")
    suspend fun deleteShopping(productId: Long, householdId: String = "demo-family")

    @Query("DELETE FROM pantry_batches WHERE householdId='demo-family'")
    suspend fun clearDemoPantry()

    @Query("DELETE FROM shopping_items WHERE householdId='demo-family'")
    suspend fun clearDemoShopping()

    @Query("""DELETE FROM history WHERE householdId='demo-family' AND action IN
        ('DEMO','DEMO_STOCK_V2','ADD_PRODUCT','UPDATE_PRODUCT','DELETE_PRODUCT',
         'MERGE_BATCHES','SHOPPING','COOK_RECIPE','COOK_ONLINE_RECIPE')""")
    suspend fun clearDemoStockHistory()

    @Query("""SELECT EXISTS(SELECT 1 FROM history WHERE householdId='demo-family' AND action='DEMO')
        AND NOT EXISTS(SELECT 1 FROM history WHERE householdId='demo-family' AND action='DEMO_STOCK_V2')""")
    suspend fun needsDemoStockUpgrade(): Boolean

    @Query("SELECT * FROM history WHERE householdId = :householdId ORDER BY createdAt DESC LIMIT 100")
    fun observeHistory(householdId: String = "demo-family"): Flow<List<HistoryEntity>>

    @Insert
    suspend fun insertHistory(item: HistoryEntity): Long

    @Query("SELECT * FROM favorites WHERE userId = :userId")
    fun observeFavorites(userId: String): Flow<List<FavoriteEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addFavorite(item: FavoriteEntity)

    @Query("DELETE FROM favorites WHERE userId = :userId AND recipeId = :recipeId")
    suspend fun removeFavorite(userId: String, recipeId: String)

    @Query("SELECT * FROM user_preferences WHERE userId = :userId")
    fun observePreferences(userId: String): Flow<UserPreferenceEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPreferences(item: UserPreferenceEntity)

    @Query("""SELECT m.userId, u.name, u.appRole, m.familyRole, u.emoji, m.joinedAt
        FROM family_members m JOIN users u ON u.id = m.userId
        WHERE m.householdId = :householdId ORDER BY m.joinedAt""")
    fun observeFamilyMembers(householdId: String = "demo-family"): Flow<List<MemberWithProfile>>

    @Query("SELECT COUNT(*) FROM family_members WHERE householdId = :householdId")
    suspend fun familyMemberCount(householdId: String = "demo-family"): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFamilyMembers(items: List<FamilyMemberEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFamilyMember(item: FamilyMemberEntity)

    @Query("UPDATE family_members SET familyRole = :familyRole WHERE householdId = :householdId AND userId = :userId")
    suspend fun updateFamilyRole(userId: String, familyRole: String, householdId: String = "demo-family")

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFamilyInvite(invite: FamilyInviteEntity)

    @Query("SELECT * FROM family_invites WHERE householdId = :householdId LIMIT 1")
    suspend fun getFamilyInvite(householdId: String = "demo-family"): FamilyInviteEntity?

    @Query("DELETE FROM family_invites WHERE householdId = :householdId")
    suspend fun deleteFamilyInvite(householdId: String = "demo-family")

    @Query("SELECT * FROM online_recipes WHERE language = :language ORDER BY cachedAt DESC, title")
    fun observeOnlineRecipes(language: String): Flow<List<OnlineRecipeEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertOnlineRecipes(items: List<OnlineRecipeEntity>)

    @Query("SELECT * FROM online_recipes ORDER BY cachedAt DESC, title")
    suspend fun getOnlineRecipes(): List<OnlineRecipeEntity>

    @Query("""UPDATE online_recipes SET titleRu = :titleRu, categoryRu = :categoryRu,
        cuisineRu = :cuisineRu, ingredientsRuPacked = :ingredientsRuPacked,
        translatedAt = :translatedAt WHERE id = :id""")
    suspend fun updateOnlineRecipeTranslation(
        id: String,
        titleRu: String,
        categoryRu: String,
        cuisineRu: String,
        ingredientsRuPacked: String,
        translatedAt: Long,
    )

    @Query("DELETE FROM online_recipes WHERE cachedAt < :olderThan AND id NOT IN (SELECT recipeId FROM favorites)")
    suspend fun deleteOldOnlineRecipes(olderThan: Long)

    @Query("DELETE FROM online_recipes WHERE language = :language")
    suspend fun deleteOnlineRecipesByLanguage(language: String)

    @Query("DELETE FROM online_recipes WHERE id NOT IN (SELECT recipeId FROM favorites) AND id NOT IN (SELECT id FROM online_recipes ORDER BY cachedAt DESC LIMIT :limit)")
    suspend fun trimOnlineRecipeCache(limit: Int)

    @Query("DELETE FROM online_recipes")
    suspend fun deleteAllOnlineRecipes()
}

