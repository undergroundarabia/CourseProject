package ru.holodos.app.domain

enum class Permission {
    VIEW_PUBLIC_RECIPES,
    VIEW_PANTRY,
    EDIT_PANTRY,
    VIEW_SHOPPING,
    EDIT_SHOPPING,
    COOK_RECIPE,
    VIEW_FAMILY_HISTORY,
    MANAGE_FAMILY,
    MANAGE_CATALOG,
    MANAGE_USERS,
    MANAGE_RECIPES,
}

object AccessControl {
    fun can(user: DemoUser, permission: Permission): Boolean {
        if (user.role == AppRole.ADMIN) return true
        if (permission == Permission.VIEW_PUBLIC_RECIPES) return true
        if (user.role == AppRole.GUEST || user.familyRole == null) return false

        return when (permission) {
            Permission.VIEW_PANTRY,
            Permission.EDIT_PANTRY,
            Permission.VIEW_SHOPPING,
            Permission.EDIT_SHOPPING,
            Permission.COOK_RECIPE,
            Permission.VIEW_FAMILY_HISTORY -> true

            Permission.MANAGE_FAMILY -> user.familyRole == FamilyRole.OWNER
            Permission.MANAGE_CATALOG,
            Permission.MANAGE_USERS,
            Permission.MANAGE_RECIPES -> false
            Permission.VIEW_PUBLIC_RECIPES -> true
        }
    }
}

