package ru.holodos.app.domain

import java.time.LocalDate
import java.time.temporal.ChronoUnit

data class ExpiryAlert(
    val product: CatalogProduct,
    val expiresOn: LocalDate,
    val daysLeft: Long,
)

object ExpiryAlertPlanner {
    fun choose(
        pantry: List<PantryItem>,
        today: LocalDate = LocalDate.now(),
        warningDays: Long = 3,
    ): ExpiryAlert? = pantry
        .filter { it.batches.isNotEmpty() }
        .map { item ->
            val expiry = item.nearestExpiry
            ExpiryAlert(item.product, expiry, ChronoUnit.DAYS.between(today, expiry))
        }
        .filter { it.daysLeft <= warningDays }
        .minWithOrNull(compareBy<ExpiryAlert> { it.daysLeft }.thenBy { it.product.id })
}
