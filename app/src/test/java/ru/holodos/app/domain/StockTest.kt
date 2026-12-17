package ru.holodos.app.domain

import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test
import ru.holodos.app.data.DemoData

class StockTest {
    private val today = LocalDate.of(2026, 12, 7)
    private val milk = CatalogProduct(DemoData.MILK_25, "Молоко", "Milk", ProductCategory.DAIRY, BaseUnit.MILLILITER)
    private val pancakes = DemoData.recipes.first { it.id == "pancakes" }
    private fun batch(day: Long, quantity: Double) = PantryBatch("lot$day", quantity, today.plusDays(day), "Мама")

    @Test fun expiredStockDoesNotHideMissingMilkOrRaisePriority() {
        val stock = listOf(PantryItem(milk, listOf(batch(-1, 1000.0), batch(5, 250.0))))
        val match = RecipeMatcher.match(stock, listOf(pancakes), today).single()
        assertEquals(250.0, match.missing.first { it.ingredient.productId == milk.id }.missing, 0.0)
        assertEquals(0, match.urgencyScore)
        assertEquals(1250.0, stock.single().totalQuantity, 0.0)
    }

    @Test fun quantitiesScaleBeforeSubtractingAvailableStock() {
        val stock = listOf(PantryItem(milk, listOf(batch(0, 250.0))))
        val match = RecipeMatcher.match(stock, listOf(pancakes), today).single()
        assertTrue(match.urgencyScore > 0)
        assertFalse(match.forServings(2).missing.any { it.ingredient.productId == milk.id })
        assertEquals(750.0, match.forServings(8).missing.first { it.ingredient.productId == milk.id }.missing, 0.0)
    }

    @Test fun repeatedOnlineIngredientSharesOneStockBalance() {
        val stock = listOf(PantryItem(milk, listOf(batch(-2, 500.0), batch(4, 300.0))))
        val recipe = OnlineRecipe("id","Milk","","","","",null,
            listOf(OnlineIngredient("Milk","200 ml"), OnlineIngredient("Milk","150 ml")),0)
        val match = OnlineRecipeMatcher.match(stock, listOf(milk), listOf(recipe), today).single()
        assertFalse(match.canCook)
        assertEquals(50.0, match.missing.single().missingAmount!!, 0.0)
        assertEquals(400.0, match.forServings(2).missing.single().missingAmount!!, 0.0)
        assertEquals(0, match.urgencyScore)
    }

    @Test fun refuseInvalidOrStaleConsumption() {
        val available = mapOf(1L to 500.0, 2L to 4.0)
        for (invalid in listOf(Double.NaN, Double.POSITIVE_INFINITY, -1.0, 5.0)) {
            assertFalse(validConsumption(mapOf(1L to 100.0, 2L to invalid), available))
        }
        assertFalse(validConsumption(mapOf(1L to 0.0), available))
        assertTrue(validConsumption(mapOf(1L to 500.0, 2L to 4.0), available))
    }

    @Test fun unjoinedAccountCannotChangeFamilyStock() {
        assertFalse(AccessControl.can(DemoAccounts.newcomer, Permission.EDIT_PANTRY))
        assertTrue(AccessControl.can(DemoAccounts.newcomer.copy(familyRole = FamilyRole.ADULT), Permission.EDIT_PANTRY))
    }

    @Test fun kitchenRequiresKnownIngredientsAndEnoughUsableStock() {
        val stock = listOf(PantryItem(milk, listOf(batch(-1,500.0),batch(2,250.0))))
        fun matches(vararg rows: OnlineIngredient) = OnlineRecipeMatcher.match(stock, listOf(milk),
            listOf(OnlineRecipe("r","Milk","","","","",null,rows.toList(),0)),today).single()
        val enough = OnlineIngredient("Milk","250 ml")
        assertTrue(matches(enough).canCook)
        assertFalse(matches(enough).forServings(2).canCook)
        assertFalse(matches(enough,OnlineIngredient("Salt","по вкусу")).canCook)
        assertFalse(matches(OnlineIngredient("Milk","unknown")).canCook)
        assertFalse(matches(OnlineIngredient("Coconut milk","100 ml")).canCook)
        assertFalse(matches().canCook)
    }

    @Test fun oneMissingProductMovesLocalDishToShopping() {
        val recipe = DemoData.allRecipes.first { it.id=="milk-eggs" }
        val egg = CatalogProduct(3,"Яйца","Eggs",ProductCategory.EGGS,BaseUnit.PIECE)
        val rows = listOf(PantryItem(egg,listOf(batch(1,2.0))),PantryItem(milk,listOf(batch(1,60.0))))
        fun cookable(stock:List<PantryItem>)=RecipeMatcher.match(stock,listOf(recipe),today).single().canCook
        assertTrue(cookable(rows))
        assertFalse(cookable(rows.take(1)))
        assertFalse(cookable(rows.drop(1)))
    }
}
