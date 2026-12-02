package com.keepnc.ui.editor.checklist

/**
 * Pure operations over [ChecklistItem] lists preserving Markdown tree hierarchy.
 */
object ChecklistOperations {

    /**
     * Returns the exclusive end index of the subtree rooted at [startIndex].
     */
    fun subtreeEndIndex(items: List<ChecklistItem>, startIndex: Int): Int {
        if (startIndex !in items.indices) return startIndex
        val rootIndent = items[startIndex].indent
        var idx = startIndex + 1
        while (idx < items.size && items[idx].indent > rootIndent) {
            idx++
        }
        return idx
    }

    /**
     * Ensures the first item has indent 0 and no item jumps more than +1 level
     * below its predecessor, capped at [ChecklistConstants.MAX_INDENT].
     */
    fun normalizeIndents(items: List<ChecklistItem>): List<ChecklistItem> {
        if (items.isEmpty()) return emptyList()
        val result = ArrayList<ChecklistItem>(items.size)
        for (i in items.indices) {
            val item = items[i]
            val maxAllowed = if (i == 0) 0 else minOf(result[i - 1].indent + 1, ChecklistConstants.MAX_INDENT)
            val clampedIndent = item.indent.coerceIn(0, maxAllowed)
            result.add(if (clampedIndent == item.indent) item else item.copy(indent = clampedIndent))
        }
        return result
    }

    /**
     * Groups top-level blocks (indent == 0 with their sub-items) so all active blocks
     * precede all checked blocks while preserving relative order inside each section.
     */
    fun reorganizeForCheckedSection(items: List<ChecklistItem>): List<ChecklistItem> {
        val normalized = normalizeIndents(items)
        if (normalized.isEmpty()) return emptyList()

        val activeBlocks = mutableListOf<List<ChecklistItem>>()
        val checkedBlocks = mutableListOf<List<ChecklistItem>>()

        var i = 0
        while (i < normalized.size) {
            val end = subtreeEndIndex(normalized, i)
            val block = normalized.subList(i, end)
            if (block.first().isChecked) {
                checkedBlocks.add(block)
            } else {
                activeBlocks.add(block)
            }
            i = end
        }

        return buildList(normalized.size) {
            activeBlocks.forEach { addAll(it) }
            checkedBlocks.forEach { addAll(it) }
        }
    }

    /**
     * Toggles [itemId]'s checked state, cascading to all sub-items.
     * Unchecking a child item also unchecks its ancestor items so an unchecked task
     * never stays inside a checked parent.
     */
    fun toggleChecked(
        items: List<ChecklistItem>,
        itemId: Long,
        moveCheckedToBottom: Boolean
    ): List<ChecklistItem> {
        val idx = items.indexOfFirst { it.id == itemId }
        if (idx == -1) return items

        val mutable = items.toMutableList()
        val endIdx = subtreeEndIndex(mutable, idx)
        val newChecked = !mutable[idx].isChecked

        for (i in idx until endIdx) {
            mutable[i] = mutable[i].copy(isChecked = newChecked)
        }

        if (!newChecked) {
            var targetIndent = mutable[idx].indent - 1
            var j = idx - 1
            while (j >= 0 && targetIndent >= 0) {
                if (mutable[j].indent <= targetIndent) {
                    mutable[j] = mutable[j].copy(isChecked = false)
                    targetIndent = mutable[j].indent - 1
                }
                j--
            }
        }

        if (!moveCheckedToBottom) {
            return mutable
        }

        val block = mutable.subList(idx, endIdx).toList()

        if (mutable[idx].indent == 0) {
            if (newChecked) {
                // Move newly checked top-level block to the start of the checked section
                repeat(endIdx - idx) { mutable.removeAt(idx) }
                val firstCheckedIdx = mutable.indexOfFirst { it.indent == 0 && it.isChecked }
                val insertAt = if (firstCheckedIdx == -1) mutable.size else firstCheckedIdx
                mutable.addAll(insertAt, block)
                return reorganizeForCheckedSection(mutable)
            } else {
                // Move newly unchecked top-level block to the end of the active section
                repeat(endIdx - idx) { mutable.removeAt(idx) }
                val firstCheckedIdx = mutable.indexOfFirst { it.indent == 0 && it.isChecked }
                val insertAt = if (firstCheckedIdx == -1) mutable.size else firstCheckedIdx
                mutable.addAll(insertAt, block)
                return reorganizeForCheckedSection(mutable)
            }
        } else {
            // Child item toggled: find enclosing top-level root
            var rootIdx = idx
            while (rootIdx > 0 && mutable[rootIdx].indent > 0) {
                rootIdx--
            }
            val rootEnd = subtreeEndIndex(mutable, rootIdx)

            if (!newChecked) {
                // Ancestors were unchecked above; move the enclosing top-level block to end of active if needed
                val firstCheckedIdx = mutable.indexOfFirst { it.indent == 0 && it.isChecked }
                if (firstCheckedIdx != -1 && rootIdx > firstCheckedIdx) {
                    val rootBlock = mutable.subList(rootIdx, rootEnd).toList()
                    repeat(rootEnd - rootIdx) { mutable.removeAt(rootIdx) }
                    val newFirstChecked = mutable.indexOfFirst { it.indent == 0 && it.isChecked }
                    val insertAt = if (newFirstChecked == -1) mutable.size else newFirstChecked
                    mutable.addAll(insertAt, rootBlock)
                }
                return reorganizeForCheckedSection(mutable)
            } else {
                // Checked a child under an active parent: keep it inside parent's subtree,
                // placed after unchecked sibling blocks at the same indent level.
                val parentIndent = mutable[idx].indent - 1
                var parentIdx = idx - 1
                while (parentIdx >= rootIdx && mutable[parentIdx].indent > parentIndent) {
                    parentIdx--
                }
                val parentEnd = subtreeEndIndex(mutable, parentIdx)
                repeat(endIdx - idx) { mutable.removeAt(idx) }
                val removedCount = endIdx - idx
                val adjustedParentEnd = parentEnd - removedCount

                var insertAt = adjustedParentEnd
                var scan = parentIdx + 1
                while (scan < adjustedParentEnd) {
                    if (mutable[scan].indent == block.first().indent && mutable[scan].isChecked) {
                        insertAt = scan
                        break
                    }
                    scan = subtreeEndIndex(mutable, scan)
                }
                mutable.addAll(insertAt, block)
                return reorganizeForCheckedSection(mutable)
            }
        }
    }

    /**
     * Increases indent of [itemId] and its subtree by 1 level if permitted by the preceding item.
     */
    fun indentItem(items: List<ChecklistItem>, itemId: Long): List<ChecklistItem> {
        val idx = items.indexOfFirst { it.id == itemId }
        if (idx <= 0) return items

        // Guard against indenting a checked top-level item into an active previous item
        if (items[idx].indent == 0 && items[idx].isChecked && !items[idx - 1].isChecked) {
            return items
        }

        val maxAllowed = minOf(items[idx - 1].indent + 1, ChecklistConstants.MAX_INDENT)
        if (items[idx].indent >= maxAllowed) return items

        val endIdx = subtreeEndIndex(items, idx)
        val mutable = items.toMutableList()
        for (i in idx until endIdx) {
            val updatedIndent = (mutable[i].indent + 1).coerceAtMost(ChecklistConstants.MAX_INDENT)
            mutable[i] = mutable[i].copy(indent = updatedIndent)
        }
        return mutable
    }

    /**
     * Decreases indent of [itemId] and its subtree by 1 level down to 0.
     */
    fun unindentItem(items: List<ChecklistItem>, itemId: Long): List<ChecklistItem> {
        val idx = items.indexOfFirst { it.id == itemId }
        if (idx == -1 || items[idx].indent <= 0) return items

        val endIdx = subtreeEndIndex(items, idx)
        val mutable = items.toMutableList()
        for (i in idx until endIdx) {
            val updatedIndent = (mutable[i].indent - 1).coerceAtLeast(0)
            mutable[i] = mutable[i].copy(indent = updatedIndent)
        }
        return mutable
    }

    /**
     * Moves the subtree starting at [fromIndex] so it lands at [toIndex] in the resulting list,
     * adjusting its root indent to stay valid relative to its new predecessor.
     */
    fun moveBlock(items: List<ChecklistItem>, fromIndex: Int, toIndex: Int): List<ChecklistItem> {
        if (fromIndex !in items.indices) return items
        val endIdx = subtreeEndIndex(items, fromIndex)
        val block = items.subList(fromIndex, endIdx).toList()

        val remaining = items.toMutableList()
        repeat(endIdx - fromIndex) { remaining.removeAt(fromIndex) }

        val targetIndex = when {
            toIndex <= fromIndex -> toIndex.coerceIn(0, remaining.size)
            else -> (toIndex - block.size + 1).coerceIn(0, remaining.size)
        }

        val prevIndent = if (targetIndex > 0) remaining[targetIndex - 1].indent else -1
        val maxAllowedRoot = minOf(prevIndent + 1, ChecklistConstants.MAX_INDENT)
        val oldRootIndent = block.first().indent
        val newRootIndent = oldRootIndent.coerceIn(0, maxAllowedRoot)
        val delta = newRootIndent - oldRootIndent

        val adjustedBlock = if (delta == 0) {
            block
        } else {
            block.map {
                it.copy(indent = (it.indent + delta).coerceIn(0, ChecklistConstants.MAX_INDENT))
            }
        }

        remaining.addAll(targetIndex, adjustedBlock)
        return normalizeIndents(remaining)
    }

    fun uncheckAll(items: List<ChecklistItem>): List<ChecklistItem> =
        items.map { if (it.isChecked) it.copy(isChecked = false) else it }

    fun deleteChecked(items: List<ChecklistItem>): List<ChecklistItem> =
        normalizeIndents(items.filterNot { it.isChecked })
}
