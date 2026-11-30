package ru.holodos.app.data.local

import androidx.room.Database
import androidx.room.RoomDatabase

@Database(
    entities = [
        CatalogProductEntity::class,
        PantryBatchEntity::class,
        ShoppingItemEntity::class,
        HistoryEntity::class,
        FavoriteEntity::class,
        UserPreferenceEntity::class,
        FamilyMemberEntity::class,
        FamilyInviteEntity::class,
        OnlineRecipeEntity::class,
    ],
    version = 7,
    exportSchema = true,
)
abstract class HolodDatabase : RoomDatabase() {
    abstract fun holodDao(): HolodDao
}

