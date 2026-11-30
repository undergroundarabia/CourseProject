package ru.holodos.app.domain

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ExpiryAlertPlannerTest {
    private val today = LocalDate.of(2026, 10, 13)

    @Test
    fun `chooses product with nearest expiry`() {
        val milk = pantry(1, "Молоко", today.plusDays(1))
        val eggs = pantry(2, "Яйца", today.plusDays(3))

        val alert = ExpiryAlertPlanner.choose(listOf(eggs, milk), today)

        assertEquals("Молоко", alert?.product?.name)
        assertEquals(1L, alert?.daysLeft)
    }

    @Test
    fun `expired product has priority`() {
        val expired = pantry(1, "Йогурт", today.minusDays(1))
        val milk = pantry(2, "Молоко", today)

        assertEquals("Йогурт", ExpiryAlertPlanner.choose(listOf(milk, expired), today)?.product?.name)
    }

    @Test
    fun `returns null when nothing expires soon`() {
        assertNull(ExpiryAlertPlanner.choose(listOf(pantry(1, "Мука", today.plusDays(30))), today))
    }

    private fun pantry(id: Long, name: String, expiry: LocalDate) = PantryItem(
        product = CatalogProduct(id, name, name, ProductCategory.OTHER, BaseUnit.GRAM),
        batches = listOf(PantryBatch("batch-$id", 100.0, expiry, "test")),
    )
}
