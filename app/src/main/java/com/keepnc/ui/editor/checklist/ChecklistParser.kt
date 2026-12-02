package com.keepnc.ui.editor.checklist

/**
 * Bidirectional converter between plain Nextcloud Notes Markdown and [ChecklistItem] lists.
 *
 * Uses zero custom markup or hidden metadata so notes remain 100% compatible
 * with Nextcloud Notes Web and any Markdown editor.
 */
object ChecklistParser {

    private val TASK_LINE_REGEX = Regex("""^([ \t]*)[-*+]\s*\[([ xX]?)\](?:\s+(.*)|\s*)$""")

    /**
     * Returns `true` when [markdown] contains at least one non-blank line
     * and every non-blank line is a Markdown task list item (`- [ ]` / `- [x]`).
     */
    fun isPureChecklist(markdown: String): Boolean {
        val nonBlankLines = markdown.lines().filter { it.isNotBlank() }
        if (nonBlankLines.isEmpty()) return false
        return nonBlankLines.all { TASK_LINE_REGEX.matches(it) }
    }

    /**
     * Parses Markdown task lines into normalized [ChecklistItem] entries.
     * Supports 2-space, 4-space, and tab indentation as well as optional `~~strikethrough~~`.
     */
    fun parse(markdown: String, nextId: () -> Long): List<ChecklistItem> {
        val matchedLines = markdown.lines()
            .filter { it.isNotBlank() }
            .mapNotNull { line -> TASK_LINE_REGEX.find(line) }

        if (matchedLines.isEmpty()) return emptyList()

        val spaceCounts = matchedLines.map { match ->
            match.groupValues[1].replace("\t", "    ").length
        }
        val nonZeroSpaces = spaceCounts.filter { it > 0 }
        val indentStep = if (nonZeroSpaces.isNotEmpty() &&
            nonZeroSpaces.min() >= 4 &&
            nonZeroSpaces.all { it % 4 == 0 }
        ) {
            4
        } else {
            ChecklistConstants.INDENT_SPACES
        }

        val rawItems = matchedLines.mapIndexed { index, match ->
            val checkChar = match.groupValues[2]
            val rawBody = match.groupValues[3].trim()
            val cleanBody = unwrapStrikethrough(rawBody)
            val indentLevel = (spaceCounts[index] / indentStep)
                .coerceIn(0, ChecklistConstants.MAX_INDENT)

            ChecklistItem(
                id = nextId(),
                text = cleanBody,
                isChecked = checkChar.equals("x", ignoreCase = true),
                indent = indentLevel
            )
        }

        return ChecklistOperations.normalizeIndents(rawItems)
    }

    /**
     * Serializes [items] into standard GitHub-Flavored Markdown task list syntax.
     * Blank items are omitted and remaining items are re-normalized so no orphan indents appear.
     */
    fun serialize(items: List<ChecklistItem>, strikethroughChecked: Boolean): String {
        val nonBlank = items.mapNotNull { item ->
            val sanitized = item.text.replace('\r', ' ').replace('\n', ' ').trim()
            if (sanitized.isEmpty()) null else item.copy(text = sanitized)
        }
        if (nonBlank.isEmpty()) return ""

        val normalized = ChecklistOperations.normalizeIndents(nonBlank)
        return normalized.joinToString("\n") { item ->
            val indentPrefix = " ".repeat(item.indent * ChecklistConstants.INDENT_SPACES)
            if (item.isChecked) {
                val cleanBody = unwrapStrikethrough(item.text)
                if (strikethroughChecked) {
                    "$indentPrefix- [x] ~~$cleanBody~~"
                } else {
                    "$indentPrefix- [x] $cleanBody"
                }
            } else {
                "$indentPrefix- [ ] ${item.text}"
            }
        }
    }

    /**
     * Converts arbitrary plain/mixed Markdown text into a list of [ChecklistItem]s.
     * Existing task lines preserve their checked state and relative indentation;
     * plain lines become unchecked top-level items.
     */
    fun convertPlainTextToChecklist(markdown: String, nextId: () -> Long): List<ChecklistItem> {
        val nonBlankLines = markdown.lines().filter { it.isNotBlank() }
        if (nonBlankLines.isEmpty()) {
            return listOf(ChecklistItem(id = nextId(), text = "", isChecked = false, indent = 0))
        }

        val parsed = nonBlankLines.map { line ->
            val taskMatch = TASK_LINE_REGEX.find(line)
            if (taskMatch != null) {
                val spaces = taskMatch.groupValues[1].replace("\t", "    ").length
                val isChecked = taskMatch.groupValues[2].equals("x", ignoreCase = true)
                val body = unwrapStrikethrough(taskMatch.groupValues[3].trim())
                ChecklistItem(
                    id = nextId(),
                    text = body,
                    isChecked = isChecked,
                    indent = (spaces / ChecklistConstants.INDENT_SPACES)
                        .coerceIn(0, ChecklistConstants.MAX_INDENT)
                )
            } else {
                ChecklistItem(
                    id = nextId(),
                    text = line.trim(),
                    isChecked = false,
                    indent = 0
                )
            }
        }

        return ChecklistOperations.normalizeIndents(parsed)
    }

    /**
     * Converts checklist items into clean plain text lines (stripping checkboxes,
     * strikethrough tildes, and leading indentation spaces).
     */
    fun convertChecklistToPlainText(items: List<ChecklistItem>): String =
        items.map { unwrapStrikethrough(it.text.trim()) }
            .filter { it.isNotEmpty() }
            .joinToString("\n")

    private fun unwrapStrikethrough(text: String): String {
        val trimmed = text.trim()
        return if (trimmed.startsWith("~~") && trimmed.endsWith("~~") && trimmed.length >= 4) {
            trimmed.substring(2, trimmed.length - 2).trim()
        } else {
            trimmed
        }
    }
}
