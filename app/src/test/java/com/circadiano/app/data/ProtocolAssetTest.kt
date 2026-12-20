package com.circadiano.app.data

import java.io.File
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProtocolAssetTest {
    @Test
    fun `public protocol keeps approved timing cues and excludes immersion`() {
        val working = File(System.getProperty("user.dir") ?: ".")
        val project = if (File(working, "src/public").isDirectory) working else File(working, "app")
        val publicAsset = File(project, "src/public/assets/protocol/kruse_v1.json")
        val internalAsset = File(project, "src/internal/assets/protocol/kruse_v1.json")

        assertTrue("Public protocol asset is missing", publicAsset.isFile)
        assertTrue("Protocol asset must contain actual reviewed source", publicAsset.readText().contains("\"rules\"") && publicAsset.length() > 1_000)
        fun rules(asset: File) = Json.parseToJsonElement(asset.readText()).jsonObject
            .getValue("rules").jsonArray.map { it.jsonObject }
        val published = rules(publicAsset)
        val allowed = listOf("KRUSE-001", "KRUSE-002", "KRUSE-003", "KRUSE-005", "KRUSE-006")
        assertEquals(allowed, published.map { it.getValue("id").jsonPrimitive.content })
        assertEquals(rules(internalAsset).filter { it.getValue("id").jsonPrimitive.content in allowed }, published)
    }

    @Test
    fun `missing empty or diagnosed protocol source is never available`() {
        assertFalse(protocolIsAvailable(0, null))
        assertFalse(protocolIsAvailable(6, "source missing"))
        assertTrue(protocolIsAvailable(6, null))
    }
}
