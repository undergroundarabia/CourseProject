package ru.holodos.app.domain

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AccessControlTest {
    @Test
    fun `guest can only view public recipes`() {
        assertTrue(AccessControl.can(DemoAccounts.guest, Permission.VIEW_PUBLIC_RECIPES))
        assertFalse(AccessControl.can(DemoAccounts.guest, Permission.VIEW_PANTRY))
        assertFalse(AccessControl.can(DemoAccounts.guest, Permission.EDIT_SHOPPING))
    }

    @Test
    fun `child can cook but cannot manage family`() {
        assertTrue(AccessControl.can(DemoAccounts.child, Permission.COOK_RECIPE))
        assertTrue(AccessControl.can(DemoAccounts.child, Permission.EDIT_PANTRY))
        assertFalse(AccessControl.can(DemoAccounts.child, Permission.MANAGE_FAMILY))
    }

    @Test
    fun `admin has every permission`() {
        assertTrue(Permission.entries.all { AccessControl.can(DemoAccounts.admin, it) })
    }

    @Test
    fun `only family owner can manage family`() {
        assertTrue(AccessControl.can(DemoAccounts.mother, Permission.MANAGE_FAMILY))
        assertFalse(AccessControl.can(DemoAccounts.father, Permission.MANAGE_FAMILY))
        assertFalse(AccessControl.can(DemoAccounts.child, Permission.MANAGE_FAMILY))
    }
}

