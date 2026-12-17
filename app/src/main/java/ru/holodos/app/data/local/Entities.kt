package ru.holodos.app.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "households")
data class HouseholdEntity(@PrimaryKey val id: String, val name: String)

@Entity(tableName = "users")
data class UserEntity(
    @PrimaryKey val id: String,
    val name: String,
    val appRole: String,
    val emoji: String,
)

// Stable identities outlive the optional, evictable online cache.
@Entity(tableName = "recipes")
data class RecipeEntity(@PrimaryKey val id: String, val source: String)

@Entity(tableName = "catalog_products")
data class CatalogProductEntity(
    @PrimaryKey val id: Long,
    val nameRu: String,
    val nameEn: String,
    val category: String,
    val baseUnit: String,
    val gramsPerPiece: Double?,
    val densityGramsPerMilliliter: Double?,
)

@Entity(
    tableName = "pantry_batches",
    foreignKeys = [
        ForeignKey(CatalogProductEntity::class, ["id"], ["productId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(HouseholdEntity::class, ["id"], ["householdId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("productId"), Index("expiresEpochDay"), Index("householdId")],
)
data class PantryBatchEntity(
    @PrimaryKey val id: String,
    val productId: Long,
    val quantity: Double,
    val expiresEpochDay: Long,
    val addedBy: String,
    val householdId: String = "demo-family",
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "shopping_items",
    primaryKeys = ["householdId", "productId"],
    foreignKeys = [
        ForeignKey(CatalogProductEntity::class, ["id"], ["productId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(HouseholdEntity::class, ["id"], ["householdId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("productId")],
)
data class ShoppingItemEntity(
    val householdId: String = "demo-family",
    val productId: Long,
    val quantity: Double,
    val checked: Boolean = false,
)

@Entity(
    tableName = "history",
    foreignKeys = [
        ForeignKey(HouseholdEntity::class, ["id"], ["householdId"], onDelete = ForeignKey.NO_ACTION),
    ],
    indices = [Index("householdId")],
)
data class HistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val actor: String,
    val action: String,
    val details: String,
    val createdAt: Long = System.currentTimeMillis(),
    val undoable: Boolean = false,
    val undoPayload: String? = null,
    val householdId: String = "demo-family",
)

@Entity(
    tableName = "favorites",
    primaryKeys = ["userId", "recipeId"],
    foreignKeys = [
        ForeignKey(UserEntity::class, ["id"], ["userId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(RecipeEntity::class, ["id"], ["recipeId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("recipeId")],
)
data class FavoriteEntity(
    val userId: String,
    val recipeId: String,
)

@Entity(
    tableName = "user_preferences",
    foreignKeys = [
        ForeignKey(UserEntity::class, ["id"], ["userId"], onDelete = ForeignKey.CASCADE),
    ],
)
data class UserPreferenceEntity(
    @PrimaryKey val userId: String,
    val vegetarianOnly: Boolean = false,
    val glutenFreeOnly: Boolean = false,
    val excludedCategoriesCsv: String = "",
)

@Entity(
    tableName = "family_members",
    primaryKeys = ["householdId", "userId"],
    foreignKeys = [
        ForeignKey(HouseholdEntity::class, ["id"], ["householdId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(UserEntity::class, ["id"], ["userId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("userId")],
)
data class FamilyMemberEntity(
    val householdId: String = "demo-family",
    val userId: String,
    val familyRole: String,
    val joinedAt: Long = System.currentTimeMillis(),
)

data class MemberWithProfile(
    val userId: String,
    val name: String,
    val appRole: String,
    val familyRole: String,
    val emoji: String,
    val joinedAt: Long,
)

@Entity(
    tableName = "family_invites",
    foreignKeys = [
        ForeignKey(HouseholdEntity::class, ["id"], ["householdId"], onDelete = ForeignKey.CASCADE),
    ],
)
data class FamilyInviteEntity(
    @PrimaryKey val householdId: String = "demo-family",
    val tokenHash: String,
    val createdAt: Long,
    val expiresAt: Long,
    val createdBy: String,
    val usesLeft: Int = 1,
)

@Entity(
    tableName = "online_recipes",
    foreignKeys = [
        ForeignKey(RecipeEntity::class, ["id"], ["id"], onDelete = ForeignKey.CASCADE),
    ],
)
data class OnlineRecipeEntity(
    @PrimaryKey val id: String,
    val title: String,
    val imageUrl: String,
    val category: String,
    val cuisine: String,
    val sourceUrl: String,
    val youtubeUrl: String?,
    val ingredientsPacked: String,
    val cachedAt: Long,
    val titleRu: String?,
    val categoryRu: String?,
    val cuisineRu: String?,
    val ingredientsRuPacked: String?,
    val translatedAt: Long?,
    val minutes: Int?,
    val calories: Int?,
    val tagsPacked: String,
    val language: String,
)

