package ru.holodos.app.data.local

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

// Version 7 had one shared activity log. Preserve its display names and assign it to the local family.
// Populate parents first, including favorites whose cached recipes have already expired.
val MIGRATION_7_8 = object : Migration(7, 8) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE `households` (`id` TEXT NOT NULL,
                `name` TEXT NOT NULL,
                PRIMARY KEY(`id`))
        """.trimIndent())
        db.execSQL("""
            CREATE TABLE `users` (`id` TEXT NOT NULL,
                `name` TEXT NOT NULL,
                `appRole` TEXT NOT NULL,
                `emoji` TEXT NOT NULL,
                PRIMARY KEY(`id`))
        """.trimIndent())
        db.execSQL("""
            CREATE TABLE `recipes` (`id` TEXT NOT NULL,
                `source` TEXT NOT NULL,
                PRIMARY KEY(`id`))
        """.trimIndent())
        db.execSQL("INSERT INTO households VALUES ('demo-family', 'Семья Морозовых')")
        db.execSQL("""
            INSERT OR IGNORE INTO households
            SELECT householdId, householdId FROM (
                SELECT householdId FROM family_members UNION SELECT householdId FROM family_invites
                UNION SELECT householdId FROM shopping_items UNION SELECT householdId FROM pantry_batches
            )
        """.trimIndent())
        db.execSQL("""
            INSERT OR IGNORE INTO users
            SELECT userId, name, appRole, emoji FROM family_members ORDER BY joinedAt DESC, householdId
        """.trimIndent())
        db.execSQL("""
            INSERT OR IGNORE INTO users VALUES
                ('admin', 'Администратор', 'ADMIN', '🛠️'), ('guest', 'Гость', 'GUEST', '👀'),
                ('mama', 'Мама', 'USER', '👩'), ('papa', 'Папа', 'USER', '👨'),
                ('anya', 'Аня', 'USER', '👧'), ('sasha', 'Саша', 'USER', '🧑')
        """.trimIndent())
        db.execSQL("""
            INSERT OR IGNORE INTO users SELECT userId, userId, 'USER', '🙂'
            FROM (SELECT userId FROM favorites UNION SELECT userId FROM user_preferences)
        """.trimIndent())
        db.execSQL("""
            INSERT INTO recipes VALUES ('pancakes','local'), ('apple-pie','local'),
                ('omelette','local'), ('kefir-pancakes','local'), ('chicken-potato','local')
        """.trimIndent())
        db.execSQL("""
            INSERT OR IGNORE INTO recipes SELECT id, 'online'
            FROM (SELECT id FROM online_recipes UNION SELECT recipeId AS id FROM favorites)
        """.trimIndent())

        db.execSQL("ALTER TABLE pantry_batches RENAME TO old_pantry_batches")
        db.execSQL("""
            CREATE TABLE `pantry_batches` (`id` TEXT NOT NULL,
                `productId` INTEGER NOT NULL,
                `quantity` REAL NOT NULL,
                `expiresEpochDay` INTEGER NOT NULL,
                `addedBy` TEXT NOT NULL,
                `householdId` TEXT NOT NULL,
                `createdAt` INTEGER NOT NULL,
                PRIMARY KEY(`id`),
                FOREIGN KEY(`productId`) REFERENCES `catalog_products`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE ,
                FOREIGN KEY(`householdId`) REFERENCES `households`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )
        """.trimIndent())
        db.execSQL("""
            INSERT INTO pantry_batches (id, productId, quantity, expiresEpochDay, addedBy, householdId, createdAt)
            SELECT id, productId, quantity, expiresEpochDay, addedBy, householdId, createdAt FROM old_pantry_batches
        """.trimIndent())
        db.execSQL("DROP TABLE old_pantry_batches")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_pantry_batches_productId` ON `pantry_batches` (`productId`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_pantry_batches_expiresEpochDay` ON `pantry_batches` (`expiresEpochDay`)")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_pantry_batches_householdId` ON `pantry_batches` (`householdId`)")

        db.execSQL("ALTER TABLE shopping_items RENAME TO old_shopping_items")
        db.execSQL("""
            CREATE TABLE `shopping_items` (`householdId` TEXT NOT NULL,
                `productId` INTEGER NOT NULL,
                `quantity` REAL NOT NULL,
                `checked` INTEGER NOT NULL,
                PRIMARY KEY(`householdId`, `productId`),
                FOREIGN KEY(`productId`) REFERENCES `catalog_products`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE ,
                FOREIGN KEY(`householdId`) REFERENCES `households`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )
        """.trimIndent())
        db.execSQL("""
            INSERT INTO shopping_items (householdId, productId, quantity, checked)
            SELECT householdId, productId, quantity, checked FROM old_shopping_items
        """.trimIndent())
        db.execSQL("DROP TABLE old_shopping_items")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_shopping_items_productId` ON `shopping_items` (`productId`)")

        db.execSQL("ALTER TABLE history RENAME TO old_history")
        db.execSQL("""
            CREATE TABLE `history` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                `actor` TEXT NOT NULL,
                `action` TEXT NOT NULL,
                `details` TEXT NOT NULL,
                `createdAt` INTEGER NOT NULL,
                `undoable` INTEGER NOT NULL,
                `undoPayload` TEXT,
                `householdId` TEXT NOT NULL,
                FOREIGN KEY(`householdId`) REFERENCES `households`(`id`) ON UPDATE NO ACTION ON DELETE NO ACTION )
        """.trimIndent())
        db.execSQL("""
            INSERT INTO history (id, actor, action, details, createdAt, undoable, undoPayload, householdId)
            SELECT id, actor, action, details, createdAt, undoable, undoPayload, 'demo-family' FROM old_history
        """.trimIndent())
        db.execSQL("""
            UPDATE sqlite_sequence SET seq = max(seq, coalesce(
                (SELECT seq FROM sqlite_sequence WHERE name='old_history'), 0)) WHERE name='history'
        """.trimIndent())
        db.execSQL("DROP TABLE old_history")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_history_householdId` ON `history` (`householdId`)")

        db.execSQL("ALTER TABLE favorites RENAME TO old_favorites")
        db.execSQL("""
            CREATE TABLE `favorites` (`userId` TEXT NOT NULL,
                `recipeId` TEXT NOT NULL,
                PRIMARY KEY(`userId`,
                `recipeId`),
                FOREIGN KEY(`userId`) REFERENCES `users`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE ,
                FOREIGN KEY(`recipeId`) REFERENCES `recipes`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )
        """.trimIndent())
        db.execSQL("""
            INSERT INTO favorites (userId, recipeId)
            SELECT userId, recipeId FROM old_favorites
        """.trimIndent())
        db.execSQL("DROP TABLE old_favorites")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_favorites_recipeId` ON `favorites` (`recipeId`)")

        db.execSQL("ALTER TABLE user_preferences RENAME TO old_user_preferences")
        db.execSQL("""
            CREATE TABLE `user_preferences` (`userId` TEXT NOT NULL,
                `vegetarianOnly` INTEGER NOT NULL,
                `glutenFreeOnly` INTEGER NOT NULL,
                `excludedCategoriesCsv` TEXT NOT NULL,
                PRIMARY KEY(`userId`),
                FOREIGN KEY(`userId`) REFERENCES `users`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )
        """.trimIndent())
        db.execSQL("""
            INSERT INTO user_preferences (userId, vegetarianOnly, glutenFreeOnly, excludedCategoriesCsv)
            SELECT userId, vegetarianOnly, glutenFreeOnly, excludedCategoriesCsv FROM old_user_preferences
        """.trimIndent())
        db.execSQL("DROP TABLE old_user_preferences")

        db.execSQL("ALTER TABLE family_members RENAME TO old_family_members")
        db.execSQL("""
            CREATE TABLE `family_members` (`householdId` TEXT NOT NULL,
                `userId` TEXT NOT NULL,
                `familyRole` TEXT NOT NULL,
                `joinedAt` INTEGER NOT NULL,
                PRIMARY KEY(`householdId`, `userId`),
                FOREIGN KEY(`householdId`) REFERENCES `households`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE ,
                FOREIGN KEY(`userId`) REFERENCES `users`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )
        """.trimIndent())
        db.execSQL("""
            INSERT INTO family_members (householdId, userId, familyRole, joinedAt)
            SELECT householdId, userId, familyRole, joinedAt FROM old_family_members
        """.trimIndent())
        db.execSQL("DROP TABLE old_family_members")
        db.execSQL("CREATE INDEX IF NOT EXISTS `index_family_members_userId` ON `family_members` (`userId`)")

        db.execSQL("ALTER TABLE family_invites RENAME TO old_family_invites")
        db.execSQL("""
            CREATE TABLE `family_invites` (`householdId` TEXT NOT NULL,
                `tokenHash` TEXT NOT NULL,
                `createdAt` INTEGER NOT NULL,
                `expiresAt` INTEGER NOT NULL,
                `createdBy` TEXT NOT NULL,
                `usesLeft` INTEGER NOT NULL,
                PRIMARY KEY(`householdId`),
                FOREIGN KEY(`householdId`) REFERENCES `households`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )
        """.trimIndent())
        db.execSQL("""
            INSERT INTO family_invites (householdId, tokenHash, createdAt, expiresAt, createdBy, usesLeft)
            SELECT householdId, tokenHash, createdAt, expiresAt, createdBy, usesLeft FROM old_family_invites
        """.trimIndent())
        db.execSQL("DROP TABLE old_family_invites")

        db.execSQL("ALTER TABLE online_recipes RENAME TO old_online_recipes")
        db.execSQL("""
            CREATE TABLE `online_recipes` (`id` TEXT NOT NULL,
                `title` TEXT NOT NULL,
                `imageUrl` TEXT NOT NULL,
                `category` TEXT NOT NULL,
                `cuisine` TEXT NOT NULL,
                `sourceUrl` TEXT NOT NULL,
                `youtubeUrl` TEXT,
                `ingredientsPacked` TEXT NOT NULL,
                `cachedAt` INTEGER NOT NULL,
                `titleRu` TEXT,
                `categoryRu` TEXT,
                `cuisineRu` TEXT,
                `ingredientsRuPacked` TEXT,
                `translatedAt` INTEGER,
                `minutes` INTEGER,
                `calories` INTEGER,
                `tagsPacked` TEXT NOT NULL,
                `language` TEXT NOT NULL,
                PRIMARY KEY(`id`),
                FOREIGN KEY(`id`) REFERENCES `recipes`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )
        """.trimIndent())
        db.execSQL("""
            INSERT INTO online_recipes (id, title, imageUrl, category, cuisine, sourceUrl, youtubeUrl, ingredientsPacked, cachedAt, titleRu, categoryRu, cuisineRu, ingredientsRuPacked, translatedAt, minutes, calories, tagsPacked, language)
            SELECT id, title, imageUrl, category, cuisine, sourceUrl, youtubeUrl, ingredientsPacked, cachedAt, titleRu, categoryRu, cuisineRu, ingredientsRuPacked, translatedAt, minutes, calories, tagsPacked, language FROM old_online_recipes
        """.trimIndent())
        db.execSQL("DROP TABLE old_online_recipes")
        db.query("PRAGMA foreign_key_check").use { rows ->
            check(!rows.moveToFirst()) { "Foreign key violation in ${rows.getString(0)}" }
        }
    }
}
