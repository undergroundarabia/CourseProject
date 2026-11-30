package ru.holodos.app.data.local

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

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
    foreignKeys = [ForeignKey(
        entity = CatalogProductEntity::class,
        parentColumns = ["id"],
        childColumns = ["productId"],
        onDelete = ForeignKey.CASCADE,
    )],
    indices = [Index("productId"), Index("expiresEpochDay")],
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
    foreignKeys = [ForeignKey(
        entity = CatalogProductEntity::class,
        parentColumns = ["id"],
        childColumns = ["productId"],
        onDelete = ForeignKey.CASCADE,
    )],
    indices = [Index("productId")],
)
data class ShoppingItemEntity(
    val householdId: String = "demo-family",
    val productId: Long,
    val quantity: Double,
    val checked: Boolean = false,
)

@Entity(tableName = "history")
data class HistoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val actor: String,
    val action: String,
    val details: String,
    val createdAt: Long = System.currentTimeMillis(),
    val undoable: Boolean = false,
    val undoPayload: String? = null,
)

@Entity(tableName = "favorites", primaryKeys = ["userId", "recipeId"])
data class FavoriteEntity(
    val userId: String,
    val recipeId: String,
)

@Entity(tableName = "user_preferences")
data class UserPreferenceEntity(
    @PrimaryKey val userId: String,
    val vegetarianOnly: Boolean = false,
    val glutenFreeOnly: Boolean = false,
    val excludedCategoriesCsv: String = "",
)

@Entity(tableName = "family_members", primaryKeys = ["householdId", "userId"])
data class FamilyMemberEntity(
    val householdId: String = "demo-family",
    val userId: String,
    val name: String,
    val appRole: String,
    val familyRole: String,
    val emoji: String,
    val joinedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "family_invites")
data class FamilyInviteEntity(
    @PrimaryKey val householdId: String = "demo-family",
    val tokenHash: String,
    val createdAt: Long,
    val expiresAt: Long,
    val createdBy: String,
    val usesLeft: Int = 1,
)

@Entity(tableName = "online_recipes")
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

