package ru.holodos.app.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DemoRecipeSourcesTest {
    @Test
    fun `every demo recipe has a secure external source`() {
        assertEquals(5, DemoData.recipes.size)
        DemoData.recipes.forEach { recipe ->
            assertTrue(recipe.sourceName?.isNotBlank() == true)
            assertTrue(recipe.sourceUrl?.startsWith("https://") == true)
        }
    }
}
