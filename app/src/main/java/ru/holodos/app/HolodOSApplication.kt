package ru.holodos.app

import android.app.Application
import androidx.room.Room
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import ru.holodos.app.data.HolodRepository
import ru.holodos.app.data.FallbackRecipeProvider
import ru.holodos.app.data.RacionRecipeProvider
import ru.holodos.app.data.RussianRecipeArchiveProvider
import ru.holodos.app.data.local.HolodDatabase
import ru.holodos.app.data.local.MIGRATION_7_8
import ru.holodos.app.data.cloud.SupabaseAuthClient
import ru.holodos.app.data.cloud.SupabaseConfig
import ru.holodos.app.data.cloud.SupabaseFamilyClient
import ru.holodos.app.notifications.ExpiryNotifications

class HolodOSApplication : Application() {
    val supabaseConfig: SupabaseConfig by lazy(SupabaseConfig::fromBuildConfig)
    val supabaseAuth: SupabaseAuthClient by lazy { SupabaseAuthClient(supabaseConfig) }
    val supabaseFamily: SupabaseFamilyClient by lazy { SupabaseFamilyClient(supabaseConfig) }

    val database: HolodDatabase by lazy {
        Room.databaseBuilder(this, HolodDatabase::class.java, "holodos.db")
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8)
            .build()
    }

    fun provider(): ru.holodos.app.data.OnlineRecipeProvider {
        val backup = RussianRecipeArchiveProvider(indexJson = {
            assets.open("backup_recipe_index.json").bufferedReader().use { it.readText() }
        })
        return FallbackRecipeProvider(RacionRecipeProvider(), backup)
    }
    val repository: HolodRepository by lazy {
        HolodRepository(database, provider())
    }

    override fun onCreate() {
        super.onCreate()
        ExpiryNotifications.createChannel(this)
        ExpiryNotifications.scheduleDaily(this)
    }

    override fun onTerminate() {
        repository.close()
        super.onTerminate()
    }
}

private val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS `user_preferences` (
                `userId` TEXT NOT NULL,
                `vegetarianOnly` INTEGER NOT NULL,
                `glutenFreeOnly` INTEGER NOT NULL,
                `excludedCategoriesCsv` TEXT NOT NULL,
                PRIMARY KEY(`userId`)
            )""".trimIndent()
        )
    }
}

private val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS `family_members` (
                `householdId` TEXT NOT NULL,
                `userId` TEXT NOT NULL,
                `name` TEXT NOT NULL,
                `appRole` TEXT NOT NULL,
                `familyRole` TEXT NOT NULL,
                `emoji` TEXT NOT NULL,
                `joinedAt` INTEGER NOT NULL,
                PRIMARY KEY(`householdId`, `userId`)
            )""".trimIndent()
        )
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS `family_invites` (
                `householdId` TEXT NOT NULL,
                `tokenHash` TEXT NOT NULL,
                `createdAt` INTEGER NOT NULL,
                `expiresAt` INTEGER NOT NULL,
                `createdBy` TEXT NOT NULL,
                `usesLeft` INTEGER NOT NULL,
                PRIMARY KEY(`householdId`)
            )""".trimIndent()
        )
    }
}

private val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            """CREATE TABLE IF NOT EXISTS `online_recipes` (
                `id` TEXT NOT NULL,
                `title` TEXT NOT NULL,
                `imageUrl` TEXT NOT NULL,
                `category` TEXT NOT NULL,
                `cuisine` TEXT NOT NULL,
                `sourceUrl` TEXT NOT NULL,
                `youtubeUrl` TEXT,
                `ingredientsPacked` TEXT NOT NULL,
                `cachedAt` INTEGER NOT NULL,
                PRIMARY KEY(`id`)
            )""".trimIndent()
        )
    }
}

private val MIGRATION_4_5 = object : Migration(4, 5) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `online_recipes` ADD COLUMN `titleRu` TEXT")
        db.execSQL("ALTER TABLE `online_recipes` ADD COLUMN `categoryRu` TEXT")
        db.execSQL("ALTER TABLE `online_recipes` ADD COLUMN `cuisineRu` TEXT")
        db.execSQL("ALTER TABLE `online_recipes` ADD COLUMN `ingredientsRuPacked` TEXT")
        db.execSQL("ALTER TABLE `online_recipes` ADD COLUMN `translatedAt` INTEGER")
    }
}

private val MIGRATION_5_6 = object : Migration(5, 6) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `online_recipes` ADD COLUMN `minutes` INTEGER")
        db.execSQL("ALTER TABLE `online_recipes` ADD COLUMN `calories` INTEGER")
        db.execSQL("ALTER TABLE `online_recipes` ADD COLUMN `tagsPacked` TEXT NOT NULL DEFAULT ''")
    }
}

private val MIGRATION_6_7 = object : Migration(6, 7) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE `online_recipes` ADD COLUMN `language` TEXT NOT NULL DEFAULT 'legacy'")
        db.execSQL("DELETE FROM `online_recipes` WHERE `language` = 'legacy'")
    }
}

