package com.archieapps.relay.ui.model

import androidx.compose.ui.graphics.Color
import com.archieapps.relay.ui.components.buildChannelTree
import com.archieapps.relay.ui.components.visibleChannelIds
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FolderSelectionTest {
    private fun folder(id: String, parentId: String? = null, hidden: Boolean = false, secure: Boolean = false) =
        Channel(id = id, name = id, lastMessage = "", updatedAt = "", icon = "Folder", color = Color.Black, parentId = parentId, isSecure = secure, isHidden = hidden)

    private val family = listOf(folder("mae"), folder("filha", "mae"), folder("neta", "filha"), folder("outra"))

    private fun change(folders: List<Channel>, vararg ids: String) = hiddenChange(ids.toSet(), folders, hiddenFolderIds(folders))

    @Test
    fun dropsIdsThatAreNoLongerVisible() {
        assertEquals(setOf("a"), keepVisible(setOf("a", "sumiu"), setOf("a", "b")))
        assertTrue(keepVisible(setOf("a"), emptySet()).isEmpty())
    }

    @Test
    fun deletesOnlyTheTopmostSelectedFolders() {
        assertEquals(listOf("mae", "outra"), topmostFolders(setOf("neta", "mae", "filha", "outra"), family.parents()))
        assertEquals(listOf("mae"), topmostFolders(setOf("mae", "neta"), family.parents()))
        assertEquals(listOf("filha"), topmostFolders(setOf("filha"), family.parents()))
    }

    @Test
    fun cyclesStillLeaveOneFolderToDelete() {
        val cycle = mapOf("a" to "b", "b" to "a")
        assertEquals(listOf("a"), topmostFolders(linkedSetOf("a", "b"), cycle))
        assertEquals(setOf("a", "b"), folderTree(listOf("a"), cycle))
    }

    @Test
    fun countsTheSubfoldersThatGoAlong() {
        assertEquals(2, nestedFolderCount(setOf("mae"), family))
        assertEquals(1, nestedFolderCount(setOf("mae", "filha"), family))
        assertEquals(0, nestedFolderCount(setOf("outra"), family))
    }

    @Test
    fun collapsedSubfoldersAreNotSelectable() {
        val tree = buildChannelTree(family)
        assertEquals(setOf("mae", "outra"), visibleChannelIds(tree) { it == "filha" })
        assertEquals(setOf("mae", "filha", "outra"), visibleChannelIds(tree) { it == "mae" })
    }

    @Test
    fun hidesTheTopmostAndRefusesSecureFolders() {
        assertEquals(HiddenChange(listOf("mae"), hidden = true), change(family, "mae", "filha"))
        assertNull(change(family + folder("segura", secure = true), "mae", "segura"))
        assertNull(change(family))
    }

    @Test
    fun showsAgainOnlyWhatWasMarkedAsHidden() {
        val folders = listOf(folder("mae", hidden = true), folder("filha", "mae"), folder("outra", hidden = true))
        assertEquals(HiddenChange(listOf("mae", "outra"), hidden = false), change(folders, "mae", "filha", "outra"))
        assertNull(change(folders, "filha"))
        assertNull(change(folders, "filha", "outra"))
    }

    @Test
    fun confirmationSaysWhatIsRemoved() {
        assertEquals("1 arquivo será excluído. Esta ação não pode ser desfeita.", deleteMessage(0, 0, 1))
        assertEquals(
            "2 pastas serão excluídas. Tudo o que está dentro das pastas também será removido, incluindo 1 subpasta. Esta ação não pode ser desfeita.",
            deleteMessage(2, 1, 0)
        )
        assertEquals(
            "1 pasta e 3 arquivos serão excluídos. Tudo o que está dentro da pasta também será removido. Esta ação não pode ser desfeita.",
            deleteMessage(1, 0, 3)
        )
        assertEquals("Excluir 4 itens?", deleteTitle(1, 3))
    }
}
