package ru.holodos.app.data.cloud

import java.net.URLEncoder
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import org.json.JSONArray
import org.json.JSONObject

class SupabaseFamilyClient(
    private val config: SupabaseConfig,
    private val transport: CloudHttpTransport = UrlConnectionCloudTransport(),
) {
    val isConfigured: Boolean get() = config.isConfigured

    suspend fun pullFamily(householdId: String, session: SupabaseSession): CloudFamilySnapshot = coroutineScope {
        ensureConfigured()
        val requests = listOf(
            async { loadMembers(householdId, session) },
            async { loadPantry(householdId, session) },
            async { loadShopping(householdId, session) },
            async { loadHistory(householdId, session) },
        ).awaitAll()
        @Suppress("UNCHECKED_CAST")
        CloudFamilySnapshot(
            householdId = householdId,
            members = requests[0] as List<CloudFamilyMember>,
            pantry = requests[1] as List<CloudPantryBatch>,
            shopping = requests[2] as List<CloudShoppingItem>,
            history = requests[3] as List<CloudHistoryEntry>,
        )
    }

    suspend fun createHousehold(name: String, session: SupabaseSession): String {
        val body = rpc("create_household", JSONObject().put("household_name", name.trim()), session)
        return body.trim().trim('"')
    }

    suspend fun createInvite(householdId: String, session: SupabaseSession): String {
        val body = rpc(
            "create_family_invite",
            JSONObject().put("target_household", householdId).put("lifetime_hours", 24),
            session,
        )
        return body.trim().trim('"')
    }

    suspend fun redeemInvite(token: String, session: SupabaseSession): String {
        val body = rpc("redeem_family_invite", JSONObject().put("invite_token", token.trim()), session)
        return body.trim().trim('"')
    }

    suspend fun upsertPantry(batch: CloudPantryBatch, session: SupabaseSession) {
        val payload = JSONObject()
            .put("id", batch.id)
            .put("household_id", batch.householdId)
            .put("product_id", batch.productId)
            .put("quantity", batch.quantity)
            .put("expires_on", batch.expiresOn)
            .put("added_by", batch.addedBy)
        request("POST", "/rest/v1/pantry_batches?on_conflict=id", session, payload.toString(), upsert = true)
    }

    suspend fun deletePantry(batchId: String, session: SupabaseSession) {
        request("DELETE", "/rest/v1/pantry_batches?id=eq.${encoded(batchId)}", session)
    }

    suspend fun upsertShopping(item: CloudShoppingItem, session: SupabaseSession) {
        val payload = JSONObject()
            .put("household_id", item.householdId)
            .put("product_id", item.productId)
            .put("quantity", item.quantity)
            .put("checked", item.checked)
            .put("updated_by", item.updatedBy)
        request(
            "POST",
            "/rest/v1/shopping_items?on_conflict=household_id,product_id",
            session,
            payload.toString(),
            upsert = true,
        )
    }

    suspend fun deleteShopping(householdId: String, productId: Long, session: SupabaseSession) {
        request(
            "DELETE",
            "/rest/v1/shopping_items?household_id=eq.${encoded(householdId)}&product_id=eq.$productId",
            session,
        )
    }

    suspend fun appendHistory(entry: CloudHistoryEntry, session: SupabaseSession) {
        val payload = JSONObject()
            .put("household_id", entry.householdId)
            .put("actor_id", entry.actorId)
            .put("action", entry.action)
            .put("details", entry.details)
        request("POST", "/rest/v1/family_history", session, payload.toString())
    }

    private suspend fun loadMembers(householdId: String, session: SupabaseSession): List<CloudFamilyMember> {
        val rows = JSONArray(
            request(
                "GET",
                "/rest/v1/household_members?household_id=eq.${encoded(householdId)}" +
                    "&select=household_id,user_id,family_role,joined_at,profiles(display_name,emoji)",
                session,
            )
        )
        return rows.objects().map { row ->
            val profile = row.optJSONObject("profiles") ?: JSONObject()
            CloudFamilyMember(
                householdId = row.getString("household_id"),
                userId = row.getString("user_id"),
                displayName = profile.optString("display_name", "Участник"),
                emoji = profile.optString("emoji", "🧑"),
                familyRole = row.getString("family_role"),
                joinedAt = row.getString("joined_at"),
            )
        }
    }

    private suspend fun loadPantry(householdId: String, session: SupabaseSession): List<CloudPantryBatch> =
        JSONArray(
            request(
                "GET",
                "/rest/v1/pantry_batches?household_id=eq.${encoded(householdId)}&select=*&order=expires_on.asc",
                session,
            )
        ).objects().map { row ->
            CloudPantryBatch(
                id = row.getString("id"),
                householdId = row.getString("household_id"),
                productId = row.getLong("product_id"),
                quantity = row.getDouble("quantity"),
                expiresOn = row.getString("expires_on"),
                addedBy = row.getString("added_by"),
                createdAt = row.optString("created_at").takeIf(String::isNotBlank),
                updatedAt = row.optString("updated_at").takeIf(String::isNotBlank),
            )
        }

    private suspend fun loadShopping(householdId: String, session: SupabaseSession): List<CloudShoppingItem> =
        JSONArray(
            request(
                "GET",
                "/rest/v1/shopping_items?household_id=eq.${encoded(householdId)}&select=*&order=updated_at.desc",
                session,
            )
        ).objects().map { row ->
            CloudShoppingItem(
                householdId = row.getString("household_id"),
                productId = row.getLong("product_id"),
                quantity = row.getDouble("quantity"),
                checked = row.getBoolean("checked"),
                updatedBy = row.getString("updated_by"),
                updatedAt = row.optString("updated_at").takeIf(String::isNotBlank),
            )
        }

    private suspend fun loadHistory(householdId: String, session: SupabaseSession): List<CloudHistoryEntry> =
        JSONArray(
            request(
                "GET",
                "/rest/v1/family_history?household_id=eq.${encoded(householdId)}&select=*&order=created_at.desc&limit=100",
                session,
            )
        ).objects().map { row ->
            CloudHistoryEntry(
                id = row.getString("id"),
                householdId = row.getString("household_id"),
                actorId = row.getString("actor_id"),
                action = row.getString("action"),
                details = row.getString("details"),
                createdAt = row.getString("created_at"),
            )
        }

    private suspend fun rpc(name: String, body: JSONObject, session: SupabaseSession): String =
        request("POST", "/rest/v1/rpc/$name", session, body.toString())

    private suspend fun request(
        method: String,
        path: String,
        session: SupabaseSession,
        body: String? = null,
        upsert: Boolean = false,
    ): String {
        ensureConfigured()
        val headers = buildMap {
            put("apikey", config.publishableKey)
            put("Authorization", "Bearer ${session.accessToken}")
            put("Accept", "application/json")
            if (body != null) put("Content-Type", "application/json")
            put("Prefer", if (upsert) "resolution=merge-duplicates,return=minimal" else "return=minimal")
        }
        val response = transport.request(method, "${config.normalizedUrl}$path", headers, body)
        if (response.statusCode !in 200..299) {
            throw CloudRequestException(response.statusCode, readableError(response.body, "Supabase request failed"))
        }
        return response.body
    }

    private fun ensureConfigured() {
        if (!config.isConfigured) throw CloudNotConfiguredException()
    }
}

private fun JSONArray.objects(): List<JSONObject> = buildList {
    for (index in 0 until length()) optJSONObject(index)?.let(::add)
}

private fun encoded(value: String): String = URLEncoder.encode(value, Charsets.UTF_8.name())
