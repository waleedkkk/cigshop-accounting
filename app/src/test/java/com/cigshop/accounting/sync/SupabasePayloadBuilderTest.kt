package com.cigshop.accounting.sync

import com.cigshop.accounting.core.sync.SupabaseClient
import com.google.gson.JsonParser
import org.junit.Assert.assertEquals
import org.junit.Test

class SupabasePayloadBuilderTest {

    @Test
    fun `buildSyncPayload escapes special characters in id and embeds valid json`() {
        val payload = SupabaseClient.buildSyncPayload("""store"1\test""", """{"name":"متجر الأمل"}""")
        val obj = JsonParser.parseString(payload).asJsonObject
        assertEquals("""store"1\test""", obj.get("id").asString)
        assertEquals("متجر الأمل", obj.getAsJsonObject("data").get("name").asString)
    }

    @Test
    fun `encodeFilterValue encodes reserved query characters`() {
        val encoded = SupabaseClient.encodeFilterValue("a&b=c+d e/f?g#h")
        assertEquals("a%26b%3Dc%2Bd+e%2Ff%3Fg%23h", encoded)
    }
}
