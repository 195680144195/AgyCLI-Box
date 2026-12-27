package com.msls1441.agyclibox.engine

import com.msls1441.agyclibox.model.AgentRegistry
import com.msls1441.agyclibox.model.ContainerConfig
import com.msls1441.agyclibox.terminal.TerminalKeySequences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class AgentConfigManagersTest {

    @Rule
    @JvmField
    val tempFolder = TemporaryFolder()

    @Test
    fun `codex config manager preserves comments and unknown sections during round trip`() {
        val original = """
            # User comment
            model = "o3"
            custom_flag = true

            [mcp_servers.github]
            command = "npx"
        """.trimIndent() + "\n"

        val configFile = File(tempFolder.newFolder("codex"), "config.toml")
        configFile.writeText(original)

        val loaded = CodexConfigManager.load(configFile)
        assertEquals("o3", loaded.draft.model)
        assertFalse(loaded.draft.disableDaemonAutoStart)

        val updatedDraft = CodexConfigManager.applyPreset(
            loaded.draft.copy(
                model = "gpt-5.3-codex",
                modelReasoningEffort = "high",
                disableDaemonAutoStart = true,
            ),
            CodexPermissionPreset.PROOT_RECOMMENDED,
        )
        val saved = CodexConfigManager.saveDraft(configFile, loaded.rawText, updatedDraft).getOrThrow()

        assertTrue(saved.rawText.contains("# User comment"))
        assertTrue(saved.rawText.contains("custom_flag = true"))
        assertTrue(saved.rawText.contains("[mcp_servers.github]"))
        assertTrue(saved.rawText.contains("model = \"gpt-5.3-codex\""))
        assertTrue(saved.rawText.contains("sandbox_mode = \"danger-full-access\""))
        assertTrue(saved.rawText.contains("approval_policy = \"on-request\""))
        assertTrue(saved.rawText.contains("model_reasoning_effort = \"high\""))
        assertTrue(saved.rawText.contains("[features]"))
        assertTrue(saved.rawText.contains("daemon_auto_start = false"))

        val reloaded = CodexConfigManager.load(configFile)
        assertEquals("gpt-5.3-codex", reloaded.draft.model)
        assertEquals("danger-full-access", reloaded.draft.sandboxMode)
        assertEquals("on-request", reloaded.draft.approvalPolicy)
        assertEquals("high", reloaded.draft.modelReasoningEffort)
        assertTrue(reloaded.draft.disableDaemonAutoStart)
    }

    @Test
    fun `claude settings manager preserves unknown keys and merges env and permissions`() {
        val original = """
            {
              "${'$'}schema": "https://json.schemastore.org/claude-code-settings.json",
              "hooks": { "PreToolUse": [] },
              "env": {
                "CUSTOM_KEEP": "yes"
              }
            }
        """.trimIndent()

        val settingsFile = File(tempFolder.newFolder("claude"), "settings.json")
        settingsFile.writeText(original)

        val loaded = ClaudeSettingsManager.load(settingsFile)
        assertNull(loaded.parseError)

        val updatedDraft = ClaudeSettingsManager.applyPreset(
            loaded.draft.copy(
                model = "sonnet",
                alwaysThinkingEnabled = true,
                apiBaseUrl = "https://relay.example.com",
                authToken = "sk-ant-test-1234",
                permissionsAllow = listOf("Bash(git *)"),
                permissionsDeny = listOf("Read(.env*)"),
            ),
            ClaudePermissionPreset.ACCEPT_EDITS,
        )
        val saved = ClaudeSettingsManager.saveDraft(settingsFile, loaded.baseJson, updatedDraft).getOrThrow()

        assertTrue(saved.rawText.contains("\"\$schema\""))
        assertTrue(saved.rawText.contains("\"hooks\""))
        assertTrue(saved.rawText.contains("\"CUSTOM_KEEP\": \"yes\""))
        assertTrue(saved.rawText.contains("\"ANTHROPIC_BASE_URL\": \"https://relay.example.com\""))
        assertEquals("acceptEdits", saved.draft.defaultMode)
        assertEquals("sonnet", saved.draft.model)
        assertTrue(saved.draft.alwaysThinkingEnabled)
        assertEquals(listOf("Bash(git *)"), saved.draft.permissionsAllow)
        assertEquals(listOf("Read(.env*)"), saved.draft.permissionsDeny)
    }

    @Test
    fun `multi-agent launch commands and per-container args resolve cleanly`() {
        assertEquals("codex --no-daemon\r", TerminalKeySequences.buildAgentLaunchCommand("codex", "codex --no-daemon"))
        assertEquals("codex --sandbox danger-full-access\r", TerminalKeySequences.buildAgentLaunchCommand("codex", "--sandbox danger-full-access\n"))
        assertEquals("claude --dangerously-skip-permissions\r", TerminalKeySequences.buildAgentLaunchCommand("claude", "  --dangerously-skip-permissions  "))
        assertEquals("claude\r", TerminalKeySequences.buildAgentLaunchCommand("claude", ""))

        val container = ContainerConfig(
            id = "c-1",
            name = "Dev",
            agentLaunchArgs = mapOf(
                AgentRegistry.ID_CODEX to "--no-daemon",
                AgentRegistry.ID_CLAUDE to "--continue",
            ),
            agyLaunchArgsOverride = "--mode=plan",
            agentsScanned = true,
            cachedInstalledAgents = listOf(AgentRegistry.ID_CODEX),
        )
        assertEquals("--no-daemon", container.effectiveLaunchArgsFor(AgentRegistry.ID_CODEX))
        assertEquals("--continue", container.effectiveLaunchArgsFor(AgentRegistry.ID_CLAUDE))
        assertEquals("--mode=plan", container.effectiveLaunchArgsFor(AgentRegistry.ID_AGY, "--mode=accept-edits"))
        assertEquals(setOf(AgentRegistry.ID_CODEX), container.effectiveCachedAgents())
    }

    @Test
    fun `ensureCodexProotSettings disables daemon auto start and preserves user config`() {
        val rootfs = tempFolder.newFolder("rootfs-codex-proot")
        val codexDir = File(rootfs, "root/.codex").apply { mkdirs() }
        val configFile = File(codexDir, "config.toml")

        // 1. Fresh Codex container without config.toml
        ContainerRepairManager.ensureCodexProotSettings(rootfs)
        val freshLoaded = CodexConfigManager.load(configFile)
        assertTrue(freshLoaded.draft.disableDaemonAutoStart)
        assertEquals("danger-full-access", freshLoaded.draft.sandboxMode)

        // 2. Existing user config with custom model, read-only sandbox & MCP table
        configFile.writeText(
            """
            # Keep me
            model = "gpt-5.3-codex"
            sandbox_mode = "read-only"

            [mcp_servers.docs]
            command = "npx"
            """.trimIndent() + "\n",
        )
        ContainerRepairManager.ensureCodexProotSettings(rootfs)
        val mergedLoaded = CodexConfigManager.load(configFile)
        assertTrue(mergedLoaded.draft.disableDaemonAutoStart)
        assertEquals("read-only", mergedLoaded.draft.sandboxMode)
        assertEquals("gpt-5.3-codex", mergedLoaded.draft.model)
        assertTrue(mergedLoaded.rawText.contains("# Keep me"))
        assertTrue(mergedLoaded.rawText.contains("[mcp_servers.docs]"))
    }

    @Test
    fun `CodexConfigManager escapes newlines to prevent TOML injection and preserves multiline strings`() {
        val tq = "\"\"\""
        val baseToml = buildString {
            appendLine("""model = "gpt-4.1"""")
            appendLine("system_prompt = $tq")
            appendLine("[features]")
            appendLine("""model = "inside-multiline"""")
            appendLine(tq)
        }
        val draft = CodexConfigDraft(
            model = "gpt-5\nsandbox_mode = \"danger-full-access\"",
            disableDaemonAutoStart = false,
        )
        val out = CodexConfigManager.applyDraftToToml(baseToml, draft)
        assertTrue(out.contains("model = \"gpt-5\\nsandbox_mode = \\\"danger-full-access\\\"\""))
        assertTrue(out.contains("model = \"inside-multiline\""))
    }
}
