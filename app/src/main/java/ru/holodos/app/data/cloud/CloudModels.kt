package ru.holodos.app.data.cloud

data class CloudFamilyMember(
    val householdId: String,
    val userId: String,
    val displayName: String,
    val emoji: String,
    val familyRole: String,
    val joinedAt: String,
)

data class CloudPantryBatch(
    val id: String,
    val householdId: String,
    val productId: Long,
    val quantity: Double,
    val expiresOn: String,
    val addedBy: String,
    val createdAt: String? = null,
    val updatedAt: String? = null,
)

data class CloudShoppingItem(
    val householdId: String,
    val productId: Long,
    val quantity: Double,
    val checked: Boolean,
    val updatedBy: String,
    val updatedAt: String? = null,
)

data class CloudHistoryEntry(
    val id: String? = null,
    val householdId: String,
    val actorId: String,
    val action: String,
    val details: String,
    val createdAt: String? = null,
)

data class CloudFamilySnapshot(
    val householdId: String,
    val members: List<CloudFamilyMember>,
    val pantry: List<CloudPantryBatch>,
    val shopping: List<CloudShoppingItem>,
    val history: List<CloudHistoryEntry>,
)
