package com.msls1441.agyclibox.engine

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class AgySettingsManagerTest {

    @Rule
    @JvmField
    val tempFolder = TemporaryFolder()

    @Test
    fun `saveDraft preserves unknown keys while updating managed settings atomically`() {
        val file = File(tempFolder.root, "root/.gemini/antigravity-cli/settings.json").apply {
            parentFile!!.mkdirs()
            writeText(
                """
                {
                  "${'$'}schema": "https://antigravity.google/schemas/v1/settings.json",
                  "customFutureFlag": true,
                  "gcp": { "project": "demo-proj" },
                  "agentMode": "",
                  "toolPermission": "request-review",
                  "model": "Gemini 4 Neon (XHigh)",
                  "permissions": {
                    "allow": ["command(git)"],
                    "customBucket": ["keep-me"]
                  }
                }
                """.trimIndent(),
            )
        }

        val loaded = AgySettingsManager.load(file)
        assertNull(loaded.parseError)
        assertTrue(loaded.fileExists)
        assertEquals("Gemini 4 Neon (XHigh)", loaded.draft.model)
        assertEquals(listOf("command(git)"), loaded.draft.permissionsAllow)

        val updatedDraft = AgySettingsManager.applyPreset(
            loaded.draft.copy(
                permissionsDeny = listOf("command(rm -rf)"),
                usageIndicators = listOf("context", "quota"),
                trustedWorkspaces = listOf("/root", "/root/containers-shared"),
            ),
            AgyPermissionPreset.AUTO_EXEC_KEEP_PLAN,
        )

        val saved = AgySettingsManager.saveDraft(file, loaded.baseJson, updatedDraft).getOrThrow()
        assertNull(saved.parseError)

        val reparsed = Json.parseToJsonElement(file.readText()) as JsonObject
        // Managed fields updated
        assertEquals("accept-edits", reparsed["agentMode"]?.jsonPrimitive?.content)
        assertEquals("always-proceed", reparsed["toolPermission"]?.jsonPrimitive?.content)
        assertEquals(true, reparsed["allowNonWorkspaceAccess"]?.jsonPrimitive?.boolean)
        assertEquals("asks-for-review", reparsed["artifactReviewPolicy"]?.jsonPrimitive?.content)
        assertEquals(false, reparsed["enableTerminalSandbox"]?.jsonPrimitive?.boolean)
        assertEquals(
            listOf("command(rm -rf)"),
            reparsed["permissions"]?.jsonObject?.get("deny")?.jsonArray?.map { it.jsonPrimitive.content },
        )
        assertEquals(
            listOf("context", "quota"),
            reparsed["usageIndicators"]?.jsonArray?.map { it.jsonPrimitive.content },
        )
        // Unknown / advanced fields preserved untouched
        assertEquals(
            "https://antigravity.google/schemas/v1/settings.json",
            reparsed["\$schema"]?.jsonPrimitive?.content,
        )
        assertEquals(true, reparsed["customFutureFlag"]?.jsonPrimitive?.boolean)
        assertEquals("demo-proj", reparsed["gcp"]?.jsonObject?.get("project")?.jsonPrimitive?.content)
        assertEquals(
            listOf("keep-me"),
            reparsed["permissions"]?.jsonObject?.get("customBucket")?.jsonArray?.map { it.jsonPrimitive.content },
        )
    }

    @Test
    fun `load reports parse error on malformed JSON without overwriting file`() {
        val file = tempFolder.newFile("broken-settings.json")
        file.writeText("{ broken json")

        val loaded = AgySettingsManager.load(file)
        assertNotNull(loaded.parseError)
        assertEquals("{ broken json", loaded.rawText)
        assertEquals("{ broken json", file.readText())
    }

    @Test
    fun `saveRawJson validates object root and formats cleanly`() {
        val file = File(tempFolder.root, "new/settings.json")
        assertTrue(AgySettingsManager.saveRawJson(file, "[1, 2, 3]").isFailure)
        assertFalse(file.exists())

        val ok = AgySettingsManager.saveRawJson(
            file,
            """{"agentMode":"accept-edits","toolPermission":"always-proceed"}""",
        ).getOrThrow()
        assertTrue(file.exists())
        assertEquals("accept-edits", ok.draft.agentMode)
        assertEquals("always-proceed", ok.draft.toolPermission)
    }
}
