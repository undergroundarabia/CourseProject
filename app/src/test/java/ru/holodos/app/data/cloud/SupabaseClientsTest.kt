package ru.holodos.app.data.cloud

import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SupabaseClientsTest {
    private val config = SupabaseConfig("https://demo.supabase.co/", "publishable-key")
    private val session = SupabaseSession("user-jwt", "refresh", "user-1", 3600)

    @Test
    fun `configuration rejects empty cloud settings`() {
        assertFalse(SupabaseConfig("", "").isConfigured)
        assertTrue(config.isConfigured)
        assertEquals("https://demo.supabase.co", config.normalizedUrl)
    }

    @Test
    fun `password sign in parses session and sends publishable key`() = runTest {
        var capturedHeaders = emptyMap<String, String>()
        val transport = CloudHttpTransport { method, url, headers, body ->
            assertEquals("POST", method)
            assertTrue(url.endsWith("/auth/v1/token?grant_type=password"))
            assertTrue(body!!.contains("student@example.com"))
            capturedHeaders = headers
            CloudHttpResponse(
                200,
                """{"access_token":"jwt","refresh_token":"refresh","expires_in":3600,"user":{"id":"user-42"}}""",
            )
        }

        val result = SupabaseAuthClient(config, transport).signIn("student@example.com", "secret")

        assertEquals("jwt", result.accessToken)
        assertEquals("user-42", result.userId)
        assertEquals("publishable-key", capturedHeaders["apikey"])
    }

    @Test
    fun `pantry upsert carries jwt and conflict resolution`() = runTest {
        var capturedUrl = ""
        var capturedHeaders = emptyMap<String, String>()
        val transport = CloudHttpTransport { method, url, headers, body ->
            assertEquals("POST", method)
            assertTrue(body!!.contains("\"product_id\":14"))
            capturedUrl = url
            capturedHeaders = headers
            CloudHttpResponse(201, "")
        }
        val client = SupabaseFamilyClient(config, transport)

        client.upsertPantry(
            CloudPantryBatch(
                id = "batch-1",
                householdId = "family-1",
                productId = 14,
                quantity = 250.0,
                expiresOn = "2026-12-09",
                addedBy = "user-1",
            ),
            session,
        )

        assertTrue(capturedUrl.endsWith("/rest/v1/pantry_batches?on_conflict=id"))
        assertEquals("Bearer user-jwt", capturedHeaders["Authorization"])
        assertTrue(capturedHeaders.getValue("Prefer").contains("merge-duplicates"))
    }

    @Test
    fun `family pull parses all shared collections`() = runTest {
        val transport = CloudHttpTransport { _, url, _, _ ->
            when {
                "household_members" in url -> CloudHttpResponse(
                    200,
                    """[{"household_id":"family-1","user_id":"user-1","family_role":"owner","joined_at":"2026-11-17T10:00:00Z","profiles":{"display_name":"Мама","emoji":"👩"}}]""",
                )
                "pantry_batches" in url -> CloudHttpResponse(
                    200,
                    """[{"id":"batch-1","household_id":"family-1","product_id":1,"quantity":700.0,"expires_on":"2026-11-18","added_by":"user-1"}]""",
                )
                "shopping_items" in url -> CloudHttpResponse(200, "[]")
                "family_history" in url -> CloudHttpResponse(200, "[]")
                else -> error("Unexpected URL $url")
            }
        }

        val snapshot = SupabaseFamilyClient(config, transport).pullFamily("family-1", session)

        assertEquals("Мама", snapshot.members.single().displayName)
        assertEquals(700.0, snapshot.pantry.single().quantity, 0.001)
        assertTrue(snapshot.shopping.isEmpty())
    }
}
