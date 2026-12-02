package com.keepnc.ui.editor.checklist

/**
 * Represents one item in an interactive Markdown checklist.
 *
 * Stored in Room/Nextcloud strictly as standard GFM task list lines (`- [ ]` / `- [x]`);
 * [id] is an ephemeral UI identifier used for RecyclerView stability and focus tracking.
 */
data class ChecklistItem(
    val id: Long,
    val text: String,
    val isChecked: Boolean = false,
    val indent: Int = 0
)

object ChecklistConstants {
    const val MAX_INDENT = 3
    const val INDENT_SPACES = 2
}
