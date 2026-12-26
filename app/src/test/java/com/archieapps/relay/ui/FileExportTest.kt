package com.archieapps.relay.ui

import androidx.compose.ui.text.AnnotatedString
import com.archieapps.relay.data.repository.plainSize
import com.archieapps.relay.ui.components.PairingCodeTransformation
import com.archieapps.relay.ui.components.SaveTarget
import com.archieapps.relay.ui.components.resolveMimeType
import com.archieapps.relay.ui.components.saveTargetFor
import com.archieapps.relay.ui.components.savedMessage
import org.junit.Assert.assertEquals
import org.junit.Test

class FileExportTest {
    @Test
    fun picksTheFolderByType() {
        assertEquals(SaveTarget.Pictures, saveTargetFor("image/jpeg"))
        assertEquals(SaveTarget.Movies, saveTargetFor("video/mp4"))
        assertEquals(SaveTarget.Downloads, saveTargetFor("application/pdf"))
        assertEquals(SaveTarget.Downloads, saveTargetFor("image/svg+xml"))
    }

    @Test
    fun resolvesGenericTypesByExtension() {
        val lookup: (String) -> String? = { if (it == "pdf") "application/pdf" else null }
        assertEquals("application/vnd.android.package-archive", resolveMimeType("app.APK", "application/octet-stream", lookup))
        assertEquals("application/pdf", resolveMimeType("a.pdf", "", lookup))
        assertEquals("image/png", resolveMimeType("a.pdf", "image/png", lookup))
        assertEquals("application/octet-stream", resolveMimeType("arquivo", "", lookup))
    }

    @Test
    fun describesWhereFilesWereSaved() {
        assertEquals("Salvo em Downloads", savedMessage(listOf(SaveTarget.Downloads)))
        assertEquals("2 arquivos salvos em Galeria", savedMessage(listOf(SaveTarget.Pictures, SaveTarget.Movies)))
        assertEquals("2 arquivos salvos em Galeria e Downloads", savedMessage(listOf(SaveTarget.Pictures, SaveTarget.Downloads)))
    }

    @Test
    fun showsTheHyphenWithoutChangingTheTypedCode() {
        assertEquals("1GE50", PairingCodeTransformation.filter(AnnotatedString("1GE50")).text.text)
        val result = PairingCodeTransformation.filter(AnnotatedString("1GE50FK1PA"))
        assertEquals("1GE50-FK1PA", result.text.text)
        for (offset in 0..10) assertEquals(offset, result.offsetMapping.transformedToOriginal(result.offsetMapping.originalToTransformed(offset)))
        assertEquals(11, result.offsetMapping.originalToTransformed(10))
    }

    @Test
    fun removesTheEncryptionOverheadFromSizes() {
        assertEquals(21L, plainSize(49))
        assertEquals(0L, plainSize(0))
    }
}
