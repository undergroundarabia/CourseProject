package ru.holodos.app.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class MeasurementConverterTest {
    @Test
    fun `three apples become approximately 300 grams`() {
        val apples = CatalogProduct(1, "Яблоки", "Apples", ProductCategory.FRUIT, BaseUnit.GRAM, gramsPerPiece = 100.0)
        assertEquals(300.0, MeasurementConverter.toBase(3.0, MeasurementUnit.PIECE, apples)!!, 0.001)
    }

    @Test
    fun `faceted glass of flour uses ingredient density`() {
        val flour = CatalogProduct(1, "Мука", "Flour", ProductCategory.BAKING, BaseUnit.GRAM, densityGramsPerMilliliter = 0.62)
        assertEquals(155.0, MeasurementConverter.toBase(1.0, MeasurementUnit.FACETED_GLASS, flour)!!, 0.001)
    }

    @Test
    fun `two milk packages are converted before merging`() {
        val milk = CatalogProduct(1, "Молоко", "Milk", ProductCategory.DAIRY, BaseUnit.MILLILITER, densityGramsPerMilliliter = 1.03)
        val onePackage = MeasurementConverter.toBase(930.0, MeasurementUnit.MILLILITER, milk)!!
        assertEquals(1860.0, onePackage * 2, 0.001)
    }
}

