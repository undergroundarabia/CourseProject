package ru.holodos.app

import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import ru.holodos.app.data.DemoData
import ru.holodos.app.data.HolodRepository
import ru.holodos.app.data.local.HolodDatabase
import ru.holodos.app.domain.FamilyJoinResult
import ru.holodos.app.domain.DemoAccounts
import java.time.LocalDate

class StockDatabaseTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val milk = DemoData.MILK_25
    private val date = LocalDate.now().plusDays(3)
    private val actor = "Мама"

    @Test fun offlineCatalogAndPhotos() = runBlocking {
        Room.inMemoryDatabaseBuilder(context, HolodDatabase::class.java).build().use { db ->
            val repo = HolodRepository(db)
            repo.seedIfNeeded()
            repo.toggleFavorite("mama", "omelette", true)
            repo.seedIfNeeded()
            assertTrue("omelette" in repo.observeFavorites("mama").first())
            val matches = repo.matches(repo.getPantrySnapshot())
            assertEquals(150, matches.size)
            assertEquals(36, repo.getPantrySnapshot().size)
            assertEquals(50, matches.count { it.canCook })
            assertTrue(matches.any { !it.canCook })
            db.openHelper.readableDatabase.query("SELECT COUNT(*) FROM recipes WHERE source='local'").use {
                assertTrue(it.moveToFirst())
                assertEquals(150, it.getInt(0))
            }
            for (match in matches) {
                val path = "food/${match.recipe.id}.webp"
                context.assets.open(path).use { stream ->
                    val image = android.graphics.BitmapFactory.decodeStream(stream)
                    assertNotNull(path, image)
                    image.recycle()
                }
            }
        }
    }

    @Test fun demoUpgradePreservesExistingLotsAndDoesNotRefillDeletedFood() = runBlocking {
        Room.inMemoryDatabaseBuilder(context, HolodDatabase::class.java).build().use { db ->
            val repo = HolodRepository(db)
            repo.seedIfNeeded()
            val dao = db.holodDao()
            db.openHelper.writableDatabase.execSQL("UPDATE history SET action='DEMO' WHERE action='DEMO_STOCK_V2'")
            val old = dao.getBatchesForProduct(milk).single().copy(quantity = 700.0)
            dao.updateBatch(old)
            repo.seedIfNeeded()
            assertEquals(old, dao.getBatch(old.id))
            assertEquals(1000.0, dao.getBatchesForProduct(milk).sumOf { it.quantity }, 0.0)
            dao.deleteBatch(old)
            repo.seedIfNeeded()
            assertEquals(300.0, dao.getBatchesForProduct(milk).single().quantity, 0.0)
        }
    }

    @Test fun resetRestoresDemoOnlyAndKeepsFavorites() = runBlocking {
        Room.inMemoryDatabaseBuilder(context, HolodDatabase::class.java).build().use { db ->
            val repo = HolodRepository(db)
            repo.seedIfNeeded()
            val dao = db.holodDao()
            val original = dao.getBatches()
            repo.toggleFavorite("mama", "omelette", true)
            repo.addProduct(milk, 100.0, date, actor)
            repo.addMissingToShopping(repo.matches(repo.getPantrySnapshot()).first { !it.canCook }, actor)
            assertFalse(repo.shopping.first().isEmpty())
            assertFalse(repo.canResetDemo(DemoAccounts.child))
            assertTrue(runCatching { repo.resetDemoStock(DemoAccounts.father) }.isFailure)
            assertEquals(37, dao.getBatches().size)
            repeat(2) {
                repo.resetDemoStock(DemoAccounts.mother)
                repo.seedIfNeeded()
                val restored = dao.getBatches()
                assertEquals(36, restored.size)
                assertEquals(original.associate { it.productId to it.quantity },
                    restored.associate { it.productId to it.quantity })
                assertEquals(50, repo.matches(repo.getPantrySnapshot()).count { it.canCook })
                assertTrue(repo.shopping.first().isEmpty())
                assertEquals("DEMO_STOCK_V2", repo.history.first().single().action)
                assertTrue("omelette" in repo.observeFavorites("mama").first())
            }
        }
    }

    @Test fun batchesSurviveRenameAndRestart() = runBlocking {
        val name = "test-${java.util.UUID.randomUUID()}.db"
        fun open() = Room.databaseBuilder(context, HolodDatabase::class.java, name).build()
        try {
            open().use { db ->
                val repo = HolodRepository(db)
                repo.seedIfNeeded()
                val dao = db.holodDao()
                dao.getBatchesForProduct(milk).forEach { dao.deleteBatch(it) }
                repo.addProduct(milk, 1000.0, date, actor)
                repo.addProduct(milk, 500.0, date.plusDays(2), actor)
                val lots = dao.getBatchesForProduct(milk)
                assertEquals(1500.0, lots.sumOf { it.quantity }, 0.0)
                repo.updateBatch(lots.single { it.quantity == 500.0 }.id, 800.0, date.plusDays(2), actor)
                val product = repo.catalog.first().single { it.id == milk }
                assertTrue(repo.upsertCatalogProduct(product.copy(name = "Молоко тест")))
                assertFalse(repo.deleteCatalogProduct(product))
            }
            open().use { db ->
                val repo = HolodRepository(db)
                repo.seedIfNeeded()
                val item = repo.getPantrySnapshot().single { it.product.id == milk }
                assertEquals(1800.0, item.totalQuantity, 0.0)
                assertEquals("Молоко тест", item.product.name)
            }
        } finally {
            context.deleteDatabase(name)
        }
    }

    @Test fun shoppingAndConsumption() = runBlocking {
        Room.inMemoryDatabaseBuilder(context, HolodDatabase::class.java).build().use { db ->
            val repo = HolodRepository(db)
            repo.seedIfNeeded()
            val dao = db.holodDao()
            dao.getBatchesForProduct(milk).forEach { dao.deleteBatch(it) }
            repo.addProduct(milk, 100.0, date.minusDays(5), actor)
            val match = repo.matches(repo.getPantrySnapshot()).first { recipe ->
                recipe.missing.any { it.ingredient.productId == milk }
            }
            repo.addMissingToShopping(match, actor)
            val qty = requireNotNull(dao.getShoppingItem(milk)).quantity
            repo.purchaseShopping(milk, date, actor)
            assertNull(dao.getShoppingItem(milk))
            repo.addProduct(milk, 10.0, date.minusDays(1), actor)
            val actual = match.ingredients.associate { it.ingredient.productId to 0.0 }
            suspend fun cook(amount: Double) = repo.consumeRecipe(match, 1, actual + (milk to amount), actor)
            assertFalse(cook(qty + 11.0))
            assertTrue(cook(11.0))
            val lots = dao.getBatchesForProduct(milk)
            assertEquals(2, lots.size)
            assertEquals(qty - 1, lots.single { it.expiresEpochDay == date.toEpochDay() }.quantity, 0.0)
        }
    }

    @Test fun singleUseInvitation() = runBlocking {
        Room.inMemoryDatabaseBuilder(context, HolodDatabase::class.java).build().use { db ->
            val repo = HolodRepository(db)
            repo.seedIfNeeded()
            val code = repo.generateFamilyInvite(actor).token
            assertEquals(FamilyJoinResult.SUCCESS, repo.joinFamily(code, "new", "Саша", "🙂"))
            assertEquals(FamilyJoinResult.INVALID_CODE, repo.joinFamily(code, "other", "Оля", "🙂"))
        }
    }
}

private inline fun HolodDatabase.use(block: (HolodDatabase) -> Unit) {
    try {
        block(this)
    } finally {
        close()
    }
}
