package ru.holodos.app

import android.database.sqlite.SQLiteConstraintException
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import ru.holodos.app.data.HolodRepository
import ru.holodos.app.data.local.HolodDatabase
import ru.holodos.app.data.local.MIGRATION_7_8

class MigrationTest {
    @Test fun upgradeVersionSeven() = runBlocking {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val name = "upgrade-${java.util.UUID.randomUUID()}.db"
        val schema = instrumentation.context.assets.open("${HolodDatabase::class.java.name}/7.json")
            .bufferedReader().use { JSONObject(it.readText()).getJSONObject("database") }
        try {
            context.openOrCreateDatabase(name, 0, null).use { old ->
                val entities = schema.getJSONArray("entities")
                for (i in 0 until entities.length()) {
                    val table = entities.getJSONObject(i)
                    fun execute(sql: String) = old.execSQL(sql.replace("\${TABLE_NAME}", table.getString("tableName")))
                    execute(table.getString("createSql"))
                    val indices = table.optJSONArray("indices") ?: continue
                    for (j in 0 until indices.length()) execute(indices.getJSONObject(j).getString("createSql"))
                }
                old.execSQL("INSERT INTO catalog_products VALUES (1,'Молоко','Milk','DAIRY','MILLILITER',NULL,1.03)")
                old.execSQL("INSERT INTO pantry_batches VALUES ('x',1,500,30000,'Мама','demo-family',10)")
                old.execSQL("INSERT INTO shopping_items VALUES ('second',1,80,0)")
                old.execSQL("INSERT INTO family_members VALUES ('demo-family','mama','Мама','USER','OWNER','👩',2)")
                old.execSQL("INSERT INTO family_invites VALUES ('second','hash',1,999,'Мама',1)")
                old.execSQL("INSERT INTO favorites VALUES ('admin','omelette'), ('mama','evicted'), ('mama','cached')")
                old.execSQL("INSERT INTO user_preferences VALUES ('admin',1,0,'')")
                old.execSQL("INSERT INTO history(actor,action,details,createdAt,undoable) VALUES ('ХолодОС','TEST','ok',1,0)")
                old.execSQL("""INSERT INTO online_recipes(id,title,imageUrl,category,cuisine,sourceUrl,
                    ingredientsPacked,cachedAt,tagsPacked,language) VALUES ('cached','Test','','','','','',1,'','ru')""")
                old.version = 7
            }
            val room = Room.databaseBuilder(context, HolodDatabase::class.java, name)
                .addMigrations(MIGRATION_7_8).build()
            try {
                val db = room.openHelper.writableDatabase
                val repo = HolodRepository(room)
                repo.seedIfNeeded()
                assertEquals(8, db.version)
                assertEquals(500.0, repo.getPantrySnapshot().single().totalQuantity, 0.0)
                assertEquals("Мама", repo.familyMembers.first().single().name)
                assertTrue(repo.observePreferences("admin").first().vegetarianOnly)
                assertEquals(setOf("omelette"), repo.observeFavorites("admin").first())
                assertEquals("ХолодОС", repo.history.first().single().actor)
                assertNotNull(room.holodDao().getFamilyInvite("second"))
                assertNotNull(room.holodDao().getShoppingItem(1, "second"))
                assertEquals(1, room.holodDao().getOnlineRecipes().size)
                room.holodDao().deleteOldOnlineRecipes(100)
                room.holodDao().pruneRecipeIds()
                assertEquals(setOf("evicted", "cached"), repo.observeFavorites("mama").first())
                try {
                    db.execSQL("INSERT INTO favorites VALUES ('unknown','omelette')")
                    fail("Missing user accepted")
                } catch (_: SQLiteConstraintException) {
                    // Enforced by SQLite itself.
                }
                db.query("PRAGMA foreign_key_check").use { assertFalse(it.moveToFirst()) }
            } finally {
                room.close()
            }
        } finally {
            context.deleteDatabase(name)
        }
    }
}
