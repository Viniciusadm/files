package com.archieapps.relay.sync

import org.junit.Assert.assertEquals
import org.junit.Test

class ArrivalSummaryTest {
    private fun files(vararg names: String) = Arrival("1", "Transferências", names.toList(), "")
    private fun note(text: String) = Arrival("1", "Transferências", emptyList(), text)

    @Test
    fun describesFilesAndNotes() {
        assertEquals(ArrivalSummary("Novo arquivo em Transferências", "a.pdf"), summarizeArrivals(listOf(files("a.pdf"))))
        assertEquals(ArrivalSummary("3 novos arquivos em Transferências", "a\nb\nc"), summarizeArrivals(listOf(files("a", "b"), files("c"))))
        assertEquals(ArrivalSummary("Nova nota em Transferências", "oi"), summarizeArrivals(listOf(note("oi"))))
        assertEquals("2 novas notas em Transferências", summarizeArrivals(listOf(note("a"), note("b"))).title)
        assertEquals(ArrivalSummary("2 novos itens em Transferências", "a\noi"), summarizeArrivals(listOf(files("a"), note("oi"))))
    }
}
