package ru.holodos.app.domain

enum class MeasurementUnit(val label: String) {
    GRAM("г"),
    KILOGRAM("кг"),
    MILLILITER("мл"),
    LITER("л"),
    PIECE("шт."),
    TEASPOON("ч. л."),
    TABLESPOON("ст. л."),
    FACETED_GLASS("стакан"),
}

object MeasurementConverter {
    fun supportedUnits(product: CatalogProduct): List<MeasurementUnit> = buildList {
        when (product.baseUnit) {
            BaseUnit.GRAM -> {
                add(MeasurementUnit.GRAM)
                add(MeasurementUnit.KILOGRAM)
                if (product.gramsPerPiece != null) add(MeasurementUnit.PIECE)
                if (density(product) != null) addAll(volumeUnits)
            }
            BaseUnit.MILLILITER -> {
                addAll(volumeUnits)
                if (density(product) != null) {
                    add(MeasurementUnit.GRAM)
                    add(MeasurementUnit.KILOGRAM)
                }
            }
            BaseUnit.PIECE -> {
                add(MeasurementUnit.PIECE)
                if (product.gramsPerPiece != null) {
                    add(MeasurementUnit.GRAM)
                    add(MeasurementUnit.KILOGRAM)
                }
            }
        }
    }

    fun toBase(value: Double, unit: MeasurementUnit, product: CatalogProduct): Double? {
        if (!value.isFinite() || value < 0) return null
        return when (product.baseUnit) {
            BaseUnit.GRAM -> toGrams(value, unit, product)
            BaseUnit.MILLILITER -> toMilliliters(value, unit, product)
            BaseUnit.PIECE -> toPieces(value, unit, product)
        }
    }

    private fun toGrams(value: Double, unit: MeasurementUnit, product: CatalogProduct): Double? = when (unit) {
        MeasurementUnit.GRAM -> value
        MeasurementUnit.KILOGRAM -> value * 1_000.0
        MeasurementUnit.PIECE -> product.gramsPerPiece?.times(value)
        else -> volumeInMilliliters(value, unit)?.let { ml -> density(product)?.times(ml) }
    }

    private fun toMilliliters(value: Double, unit: MeasurementUnit, product: CatalogProduct): Double? = when (unit) {
        MeasurementUnit.GRAM -> density(product)?.let { value / it }
        MeasurementUnit.KILOGRAM -> density(product)?.let { value * 1_000.0 / it }
        MeasurementUnit.PIECE -> null
        else -> volumeInMilliliters(value, unit)
    }

    private fun toPieces(value: Double, unit: MeasurementUnit, product: CatalogProduct): Double? = when (unit) {
        MeasurementUnit.PIECE -> value
        MeasurementUnit.GRAM -> product.gramsPerPiece?.let { value / it }
        MeasurementUnit.KILOGRAM -> product.gramsPerPiece?.let { value * 1_000.0 / it }
        else -> null
    }

    private fun volumeInMilliliters(value: Double, unit: MeasurementUnit): Double? = when (unit) {
        MeasurementUnit.MILLILITER -> value
        MeasurementUnit.LITER -> value * 1_000.0
        MeasurementUnit.TEASPOON -> value * 5.0
        MeasurementUnit.TABLESPOON -> value * 15.0
        MeasurementUnit.FACETED_GLASS -> value * 250.0
        else -> null
    }

    private val volumeUnits = listOf(
        MeasurementUnit.MILLILITER,
        MeasurementUnit.LITER,
        MeasurementUnit.TEASPOON,
        MeasurementUnit.TABLESPOON,
        MeasurementUnit.FACETED_GLASS,
    )

    private fun density(product: CatalogProduct): Double? = product.densityGramsPerMilliliter
        ?: product.nameEn.lowercase().let { name ->
            standardDensities.entries.firstOrNull { (ingredient, _) -> ingredient in name }?.value
        }

    // Approximate bulk densities for common ingredients when a recipe uses spoons or cups.
    private val standardDensities = linkedMapOf(
        "hard cheese" to 0.40,
        "cheese" to 0.40,
        "tomato" to 0.95,
        "olive" to 0.65,
        "basil" to 0.17,
        "salt" to 1.20,
        "pepper" to 0.50,
        "pasta" to 0.45,
    )
}

