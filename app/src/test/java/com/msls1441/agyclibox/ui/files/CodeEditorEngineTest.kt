package com.msls1441.agyclibox.ui.files

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CodeEditorEngineTest {

    @Test
    fun `detectLanguage and isMarkdownFile classify common file types`() {
        assertTrue(CodeSyntaxHighlighter.isMarkdownFile("README.md"))
        assertTrue(CodeSyntaxHighlighter.isMarkdownFile("guide.MARKDOWN"))
        assertFalse(CodeSyntaxHighlighter.isMarkdownFile("settings.json"))

        assertEquals(CodeLanguage.JSON, CodeSyntaxHighlighter.detectLanguage("settings.json"))
        assertEquals(CodeLanguage.KOTLIN, CodeSyntaxHighlighter.detectLanguage("MainActivity.kt"))
        assertEquals(CodeLanguage.SHELL, CodeSyntaxHighlighter.detectLanguage(".bashrc"))
        assertEquals(CodeLanguage.PYTHON, CodeSyntaxHighlighter.detectLanguage("train.py"))
        assertEquals(CodeLanguage.DOCKERFILE, CodeSyntaxHighlighter.detectLanguage("Dockerfile"))
        assertEquals(CodeLanguage.PLAIN, CodeSyntaxHighlighter.detectLanguage("notes.unknown"))
    }

    @Test
    fun `tokenize highlights JSON properties strings booleans and numbers`() {
        val sample = """{"agentMode": "accept-edits", "count": 42, "enabled": true}"""
        val tokens = CodeSyntaxHighlighter.tokenize(sample, CodeLanguage.JSON)
        assertTrue(tokens.any { it.type == SyntaxTokenType.PROPERTY && sample.substring(it.start, it.end) == "\"agentMode\"" })
        assertTrue(tokens.any { it.type == SyntaxTokenType.STRING && sample.substring(it.start, it.end) == "\"accept-edits\"" })
        assertTrue(tokens.any { it.type == SyntaxTokenType.NUMBER && sample.substring(it.start, it.end) == "42" })
        assertTrue(tokens.any { it.type == SyntaxTokenType.KEYWORD && sample.substring(it.start, it.end) == "true" })
    }

    @Test
    fun `findMatches replaceAllMatches and offsetToLineCol work accurately`() {
        val text = "line1 foo\nline2 FOO\nline3 foo"
        val ciMatches = CodeSyntaxHighlighter.findMatches(text, "foo", ignoreCase = true)
        assertEquals(3, ciMatches.size)

        val csMatches = CodeSyntaxHighlighter.findMatches(text, "foo", ignoreCase = false)
        assertEquals(2, csMatches.size)

        val (replaced, count) = CodeSyntaxHighlighter.replaceAllMatches(text, "foo", "bar", ignoreCase = true)
        assertEquals(3, count)
        assertEquals("line1 bar\nline2 bar\nline3 bar", replaced)

        val starts = CodeSyntaxHighlighter.computeLineStartOffsets(text)
        assertEquals(3, starts.size)
        assertEquals(1 to 1, CodeSyntaxHighlighter.offsetToLineCol(starts, 0))
        assertEquals(2 to 1, CodeSyntaxHighlighter.offsetToLineCol(starts, 10))
        assertEquals(3 to 7, CodeSyntaxHighlighter.offsetToLineCol(starts, 26))
    }

    @Test
    fun `MarkdownParser parses headings code blocks checklists lists quotes tables and rules`() {
        val md = """
            # Title

            Paragraph line 1
            Paragraph line 2

            > Quoted note

            - [x] Done task
            - [ ] Pending task
            - Bullet item
            1. First step

            ---

            ```kotlin
            fun hello() = println("hi")
            ```

            | Name | Status |
            | --- | --- |
            | Agy | Ready |
        """.trimIndent()

        val blocks = MarkdownParser.parseBlocks(md)
        assertTrue(blocks[0] is MarkdownBlock.Heading)
        assertEquals(1, (blocks[0] as MarkdownBlock.Heading).level)
        assertEquals("Title", (blocks[0] as MarkdownBlock.Heading).text)

        assertTrue(blocks.any { it is MarkdownBlock.Paragraph && it.text == "Paragraph line 1 Paragraph line 2" })
        assertTrue(blocks.any { it is MarkdownBlock.BlockQuote && it.text == "Quoted note" })
        assertTrue(blocks.any { it is MarkdownBlock.TaskItem && it.checked && it.text == "Done task" })
        assertTrue(blocks.any { it is MarkdownBlock.TaskItem && !it.checked && it.text == "Pending task" })
        assertTrue(blocks.any { it is MarkdownBlock.BulletItem && it.text == "Bullet item" })
        assertTrue(blocks.any { it is MarkdownBlock.OrderedItem && it.number == "1" && it.text == "First step" })
        assertTrue(blocks.any { it is MarkdownBlock.HorizontalRule })

        val code = blocks.filterIsInstance<MarkdownBlock.CodeBlock>().single()
        assertEquals("kotlin", code.language)
        assertEquals("""fun hello() = println("hi")""", code.code)

        val table = blocks.filterIsInstance<MarkdownBlock.Table>().single()
        assertEquals(listOf("Name", "Status"), table.headers)
        assertEquals(listOf(listOf("Agy", "Ready")), table.rows)
    }

    @Test
    fun `MarkdownParser normalizes GitHub HTML badge paragraphs cleanly`() {
        val raw = """
            <p align="center">
              <a href="README.zh-CN.md"><img src="assets/badges/lang-zh.svg" alt="简体中文" height="32" /></a>&nbsp;
              <a href="https://example.com/app.exe"><img src="assets/download.svg" alt="Download .EXE" height="48" /></a>
            </p>
        """.trimIndent()

        val blocks = MarkdownParser.parseBlocks(raw)
        assertEquals(1, blocks.size)
        val para = blocks[0] as MarkdownBlock.Paragraph
        assertTrue(para.text.contains("[简体中文](README.zh-CN.md)"))
        assertTrue(para.text.contains("[Download .EXE](https://example.com/app.exe)"))
        assertFalse(para.text.contains("<p"))
        assertFalse(para.text.contains("<img"))
        assertFalse(para.text.contains("&nbsp;"))
    }

    @Test
    fun `classifyFileOpenMode distinguishes images html known extensionless text and unknown extensionless files`() {
        assertEquals(
            com.msls1441.agyclibox.engine.FileOpenMode.IMAGE,
            com.msls1441.agyclibox.engine.ContainerFileManager.classifyFileOpenMode("photo.jpg"),
        )
        assertEquals(
            com.msls1441.agyclibox.engine.FileOpenMode.IMAGE,
            com.msls1441.agyclibox.engine.ContainerFileManager.classifyFileOpenMode("screen.PNG"),
        )
        assertEquals(
            com.msls1441.agyclibox.engine.FileOpenMode.HTML,
            com.msls1441.agyclibox.engine.ContainerFileManager.classifyFileOpenMode("aurora_os.html"),
        )
        assertEquals(
            com.msls1441.agyclibox.engine.FileOpenMode.TEXT,
            com.msls1441.agyclibox.engine.ContainerFileManager.classifyFileOpenMode(".bashrc"),
        )
        assertEquals(
            com.msls1441.agyclibox.engine.FileOpenMode.TEXT,
            com.msls1441.agyclibox.engine.ContainerFileManager.classifyFileOpenMode("Dockerfile"),
        )
        assertEquals(
            com.msls1441.agyclibox.engine.FileOpenMode.TEXT,
            com.msls1441.agyclibox.engine.ContainerFileManager.classifyFileOpenMode("README"),
        )
        assertEquals(
            com.msls1441.agyclibox.engine.FileOpenMode.EXTENSIONLESS_UNKNOWN,
            com.msls1441.agyclibox.engine.ContainerFileManager.classifyFileOpenMode("custom_blob"),
        )
        assertEquals(
            com.msls1441.agyclibox.engine.FileOpenMode.EXTENSIONLESS_UNKNOWN,
            com.msls1441.agyclibox.engine.ContainerFileManager.classifyFileOpenMode(".unknown_dotfile"),
        )
        assertEquals(
            com.msls1441.agyclibox.engine.FileOpenMode.EXTERNAL,
            com.msls1441.agyclibox.engine.ContainerFileManager.classifyFileOpenMode("release.apk"),
        )
    }

    @Test
    fun `replaceAllMatches handles over 5000 occurrences and markdown tokenizer stays linear on unclosed delimiters`() {
        val many = "a ".repeat(6000)
        val (replaced, count) = CodeSyntaxHighlighter.replaceAllMatches(many, "a", "b", ignoreCase = false)
        assertEquals(6000, count)
        assertFalse(replaced.contains('a'))

        val adversarialMd = "`".repeat(8000) + "**".repeat(4000) + "[".repeat(4000)
        val startMs = System.currentTimeMillis()
        CodeSyntaxHighlighter.tokenize(adversarialMd, CodeLanguage.MARKDOWN)
        val normalized = MarkdownParser.normalizeInlineHtml("<a href=\"x\">".repeat(1000))
        val elapsedMs = System.currentTimeMillis() - startMs
        assertTrue("Expected linear-time handling, took ${elapsedMs}ms", elapsedMs < 2000L)
        assertTrue(normalized.isNotEmpty())
    }
}
