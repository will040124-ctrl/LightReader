package com.will.lightreader.ui.reader

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.LinkAnnotation
import com.will.lightreader.domain.Block
import com.will.lightreader.domain.NoteSpan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderNotesTest {
    @Test fun splitMarkerRemainsClickableOnBothPagesWithoutAffectingOtherText() {
        val paragraph = Block.Paragraph("甲[1]乙", notes = listOf(NoteSpan(1, 4, "解释")))
        val opened = mutableListOf<String>()
        fun part(from: Int, to: Int) = fragmentText(paragraph,
            FlowFragment(0, 40, from, to, true, 0, 0), Color.Blue) { opened += it }
        assertTrue(part(0, 3).getLinkAnnotations(0, 3).isEmpty())
        val a = part(0, 4)
        val b = part(4, 7)
        assertEquals("　　甲[1]乙", a.text + b.text)
        for ((piece, expected) in listOf(a to "[", b to "1]")) {
            val range = piece.getLinkAnnotations(0, piece.length).single()
            assertEquals(expected, piece.text.substring(range.start, range.end))
            val link = range.item as LinkAnnotation.Clickable
            link.linkInteractionListener!!.onClick(link)
        }
        assertEquals(listOf("解释", "解释"), opened)
    }
}
