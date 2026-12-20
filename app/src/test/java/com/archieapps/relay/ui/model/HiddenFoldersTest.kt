package com.archieapps.relay.ui.model

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HiddenFoldersTest {
    private fun folder(id: String, parentId: String? = null, hidden: Boolean = false, secure: Boolean = false, name: String = id) =
        Channel(id = id, name = name, lastMessage = "", updatedAt = "", icon = "Folder", color = Color.Black, parentId = parentId, isSecure = secure, isHidden = hidden)

    @Test
    fun hidesTheWholeTreeBelowAHiddenFolder() {
        val folders = listOf(folder("neta", "filha"), folder("filha", "mae"), folder("mae", hidden = true), folder("outra"))
        assertEquals(setOf("mae", "filha", "neta"), hiddenFolderIds(folders))
    }

    @Test
    fun keepsTheParentOfAHiddenSubfolderVisible() {
        assertEquals(setOf("filha"), hiddenFolderIds(listOf(folder("mae"), folder("filha", "mae", hidden = true))))
    }

    @Test
    fun toleratesCyclesAndIgnoresSecureFolders() {
        val folders = listOf(folder("a", "b", hidden = true), folder("b", "a"), folder("segura", hidden = true, secure = true))
        assertEquals(setOf("a", "b"), hiddenFolderIds(folders))
    }

    @Test
    fun onlyTheMarkedFolderCanBeShownAgain() {
        val mother = folder("mae", hidden = true)
        val child = folder("filha", "mae")
        val hidden = hiddenFolderIds(listOf(mother, child))
        assertTrue(canToggleHidden(mother, hidden))
        assertFalse(canToggleHidden(child, hidden))
        assertTrue(canToggleHidden(folder("outra"), hidden))
        assertFalse(canToggleHidden(folder("segura", secure = true), hidden))
    }

    @Test
    fun sharingOnlyOffersHiddenFoldersByName() {
        val folders = listOf(folder("1", name = "Viagem"), folder("2", name = "Viagens antigas", hidden = true), folder("3", name = "Eu", hidden = true))
        fun ids(query: String) = shareDestinations(folders, query).map { it.id }
        assertEquals(listOf("1"), ids(""))
        assertEquals(listOf("1"), ids("vi"))
        assertEquals(listOf("1", "2"), ids("via"))
        assertEquals(listOf("3"), ids("eu"))
    }
}
