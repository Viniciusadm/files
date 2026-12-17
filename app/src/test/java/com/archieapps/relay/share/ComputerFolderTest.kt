package com.archieapps.relay.share

import androidx.compose.ui.graphics.Color
import com.archieapps.relay.ui.model.Channel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ComputerFolderTest {
    private fun folder(id: String, name: String, parentId: String? = null, isSecure: Boolean = false) =
        Channel(id = id, name = name, lastMessage = "", updatedAt = "", icon = "Folder", color = Color.Black, parentId = parentId, isSecure = isSecure)

    @Test
    fun prefersTheTopLevelFolderAndIgnoresSecureOnes() {
        assertNull(findComputerFolder(listOf(folder("1", "Kpop"), folder("2", "Para o PC", isSecure = true))))
        assertEquals("4", findComputerFolder(listOf(folder("3", "Para o PC", parentId = "1"), folder("4", "para o pc ")))?.id)
    }
}
