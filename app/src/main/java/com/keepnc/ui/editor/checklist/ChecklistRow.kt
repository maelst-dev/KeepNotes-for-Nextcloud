package com.keepnc.ui.editor.checklist

/**
 * Display row model for [ChecklistAdapter].
 */
sealed class ChecklistRow {
    data class Item(
        val item: ChecklistItem,
        val hiddenChildCount: Int = 0
    ) : ChecklistRow()

    data object AddItemFooter : ChecklistRow()

    data class CheckedHeader(
        val checkedCount: Int,
        val isExpanded: Boolean
    ) : ChecklistRow()
}
