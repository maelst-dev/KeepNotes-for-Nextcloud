package com.keepnc.ui.editor.checklist

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ChecklistParserAndOperationsTest {

    private var idSeq = 1L
    private fun nextId() = idSeq++

    @Before
    fun setUp() {
        idSeq = 1L
    }

    @Test
    fun `isPureChecklist detects pure task lists and rejects mixed or empty notes`() {
        assertTrue(ChecklistParser.isPureChecklist("- [ ] Milk\n  - [x] ~~2L~~\n* [ ] Bread"))
        assertFalse(ChecklistParser.isPureChecklist(""))
        assertFalse(ChecklistParser.isPureChecklist("   \n  "))
        assertFalse(ChecklistParser.isPureChecklist("# Shopping\n- [ ] Milk"))
        assertFalse(ChecklistParser.isPureChecklist("Just a note\nSecond line"))
    }

    @Test
    fun `parse and serialize support 2-space and 4-space indentation and strikethrough toggle`() {
        val md4Spaces = "- [ ] Parent\n    - [x] ~~Child~~\n        - [ ] Grandchild"
        val items = ChecklistParser.parse(md4Spaces, ::nextId)

        assertEquals(3, items.size)
        assertEquals(ChecklistItem(1L, "Parent", isChecked = false, indent = 0), items[0])
        assertEquals(ChecklistItem(2L, "Child", isChecked = true, indent = 1), items[1])
        assertEquals(ChecklistItem(3L, "Grandchild", isChecked = false, indent = 2), items[2])

        val serializedWithStrike = ChecklistParser.serialize(items, strikethroughChecked = true)
        assertEquals("- [ ] Parent\n  - [x] ~~Child~~\n    - [ ] Grandchild", serializedWithStrike)

        val serializedPlain = ChecklistParser.serialize(items, strikethroughChecked = false)
        assertEquals("- [ ] Parent\n  - [x] Child\n    - [ ] Grandchild", serializedPlain)
    }

    @Test
    fun `serialize skips blank items and normalizes orphan indents`() {
        val items = listOf(
            ChecklistItem(1L, "", isChecked = false, indent = 0),
            ChecklistItem(2L, "Child became root", isChecked = false, indent = 2),
            ChecklistItem(3L, "Nested", isChecked = false, indent = 3)
        )

        val md = ChecklistParser.serialize(items, strikethroughChecked = true)
        assertEquals("- [ ] Child became root\n  - [ ] Nested", md)
    }

    @Test
    fun `toggleChecked cascades to sub-items and moves top-level block to checked section`() {
        val items = listOf(
            ChecklistItem(1L, "Groceries", isChecked = false, indent = 0),
            ChecklistItem(2L, "Milk", isChecked = false, indent = 1),
            ChecklistItem(3L, "Bread", isChecked = false, indent = 1),
            ChecklistItem(4L, "Call Mom", isChecked = false, indent = 0),
            ChecklistItem(5L, "Old task", isChecked = true, indent = 0)
        )

        val afterCheck = ChecklistOperations.toggleChecked(items, itemId = 1L, moveCheckedToBottom = true)

        assertEquals(listOf(4L, 1L, 2L, 3L, 5L), afterCheck.map { it.id })
        assertFalse(afterCheck[0].isChecked)
        assertTrue(afterCheck[1].isChecked)
        assertTrue(afterCheck[2].isChecked)
        assertTrue(afterCheck[3].isChecked)
        assertTrue(afterCheck[4].isChecked)
    }

    @Test
    fun `unchecking a child item unchecks its parent and restores block to active section`() {
        val items = listOf(
            ChecklistItem(4L, "Active", isChecked = false, indent = 0),
            ChecklistItem(1L, "Groceries", isChecked = true, indent = 0),
            ChecklistItem(2L, "Milk", isChecked = true, indent = 1),
            ChecklistItem(3L, "Bread", isChecked = true, indent = 1)
        )

        val afterUncheck = ChecklistOperations.toggleChecked(items, itemId = 2L, moveCheckedToBottom = true)

        assertEquals(listOf(4L, 1L, 2L, 3L), afterUncheck.map { it.id })
        assertFalse(afterUncheck.first { it.id == 1L }.isChecked)
        assertFalse(afterUncheck.first { it.id == 2L }.isChecked)
        assertTrue(afterUncheck.first { it.id == 3L }.isChecked)
    }

    @Test
    fun `toggleChecked keeps position when moveCheckedToBottom is false`() {
        val items = listOf(
            ChecklistItem(1L, "First", isChecked = false, indent = 0),
            ChecklistItem(2L, "Second", isChecked = false, indent = 0)
        )

        val result = ChecklistOperations.toggleChecked(items, itemId = 1L, moveCheckedToBottom = false)
        assertEquals(listOf(1L, 2L), result.map { it.id })
        assertTrue(result[0].isChecked)
        assertFalse(result[1].isChecked)
    }

    @Test
    fun `indentItem respects previous item indent plus 1 and shifts subtree`() {
        val items = listOf(
            ChecklistItem(1L, "A", indent = 0),
            ChecklistItem(2L, "B", indent = 0),
            ChecklistItem(3L, "B1", indent = 1)
        )

        // Cannot indent first item
        assertEquals(items, ChecklistOperations.indentItem(items, 1L))

        // Can indent B (with child B1) to 1 and 2? No, A is 0 so max for B is 1
        val indented = ChecklistOperations.indentItem(items, 2L)
        assertEquals(listOf(0, 1, 2), indented.map { it.indent })

        // Further indent on B is no-op because A is still 0
        assertEquals(indented, ChecklistOperations.indentItem(indented, 2L))

        // Unindent brings B and B1 back
        val unindented = ChecklistOperations.unindentItem(indented, 2L)
        assertEquals(listOf(0, 0, 1), unindented.map { it.indent })
    }

    @Test
    fun `moveBlock relocates parent with children and clamps invalid indent`() {
        val items = listOf(
            ChecklistItem(1L, "Root", indent = 0),
            ChecklistItem(2L, "Child", indent = 1),
            ChecklistItem(3L, "Grandchild", indent = 2),
            ChecklistItem(4L, "Other", indent = 0)
        )

        // Move Child (index 1, with Grandchild at index 2) to top (index 0)
        val moved = ChecklistOperations.moveBlock(items, fromIndex = 1, toIndex = 0)

        assertEquals(listOf(2L, 3L, 1L, 4L), moved.map { it.id })
        assertEquals(listOf(0, 1, 0, 0), moved.map { it.indent })
    }

    @Test
    fun `convertPlainTextToChecklist and convertChecklistToPlainText work cleanly`() {
        val mixed = "Milk\n- [x] ~~Bread~~\nEggs"
        val items = ChecklistParser.convertPlainTextToChecklist(mixed, ::nextId)

        assertEquals(3, items.size)
        assertEquals("Milk", items[0].text)
        assertFalse(items[0].isChecked)
        assertEquals("Bread", items[1].text)
        assertTrue(items[1].isChecked)
        assertEquals("Eggs", items[2].text)

        val plain = ChecklistParser.convertChecklistToPlainText(items)
        assertEquals("Milk\nBread\nEggs", plain)
    }

    @Test
    fun `uncheckAll and deleteChecked behave properly`() {
        val items = listOf(
            ChecklistItem(1L, "A", isChecked = true, indent = 0),
            ChecklistItem(2L, "A1", isChecked = false, indent = 1),
            ChecklistItem(3L, "B", isChecked = true, indent = 0)
        )

        val unchecked = ChecklistOperations.uncheckAll(items)
        assertTrue(unchecked.none { it.isChecked })

        val deleted = ChecklistOperations.deleteChecked(items)
        assertEquals(listOf(2L), deleted.map { it.id })
        assertEquals(0, deleted.first().indent)
    }
}
