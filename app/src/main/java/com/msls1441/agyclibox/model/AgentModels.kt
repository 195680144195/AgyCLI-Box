package com.msls1441.agyclibox.model

/**
 * Metadata definition for an installable CLI AI Agent inside PRoot containers.
 * Add new entries to [AgentRegistry.ALL] to expose additional agents across UI & provisioning.
 */
data class AgentSpec(
    val id: String,
    val displayName: String,
    val shortName: String,
    val command: String,
    val vendor: String,
    val subtitle: String,
    val accentColorArgb: Long,
    val binarySearchPaths: List<String>,
)

object AgentRegistry {

    const val ID_AGY = "agy"
    const val ID_CODEX = "codex"
    const val ID_CLAUDE = "claude"

    val AGY = AgentSpec(
        id = ID_AGY,
        displayName = "Antigravity CLI",
        shortName = "Agy",
        command = "agy",
        vendor = "Google",
        subtitle = "Google Antigravity 终端编程助手（原生 arm64 二进制）",
        accentColorArgb = 0xFF4F8EF7L,
        binarySearchPaths = listOf(
            "root/.local/bin/agy",
            "usr/local/bin/agy",
            "usr/bin/agy",
        ),
    )

    val CODEX = AgentSpec(
        id = ID_CODEX,
        displayName = "OpenAI Codex",
        shortName = "Codex",
        command = "codex",
        vendor = "OpenAI",
        subtitle = "OpenAI 官方终端编程 Agent（原生 arm64 二进制 / npm）",
        accentColorArgb = 0xFF10A37FL,
        binarySearchPaths = listOf(
            "root/.local/bin/codex",
            "usr/local/bin/codex",
            "usr/bin/codex",
            "root/.npm-global/bin/codex",
        ),
    )

    val CLAUDE = AgentSpec(
        id = ID_CLAUDE,
        displayName = "Claude Code",
        shortName = "Claude",
        command = "claude",
        vendor = "Anthropic",
        subtitle = "Anthropic 官方终端编程 Agent（原生安装器 / npm）",
        accentColorArgb = 0xFFD97757L,
        binarySearchPaths = listOf(
            "root/.local/bin/claude",
            "usr/local/bin/claude",
            "usr/bin/claude",
            "root/.claude/local/claude",
            "root/.npm-global/bin/claude",
        ),
    )

    val ALL: List<AgentSpec> = listOf(AGY, CODEX, CLAUDE)

    fun findById(id: String): AgentSpec? = ALL.firstOrNull { it.id.equals(id.trim(), ignoreCase = true) }

    fun normalizeIds(ids: Collection<String>): List<String> {
        val wanted = ids.map { it.trim().lowercase() }.toSet()
        return ALL.map { it.id }.filter { it in wanted }
    }

    fun defaultSelection(): List<String> = listOf(ID_AGY)
}
