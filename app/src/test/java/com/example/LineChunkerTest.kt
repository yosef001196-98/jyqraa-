package com.example

import com.example.domain.LineChunker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LineChunkerTest {

    @Test
    fun shortLineStaysOnePiece() {
        assertEquals(listOf("The gate was open."), LineChunker.split("The gate was open."))
    }

    @Test
    fun blankLineHasNoPieces() {
        assertEquals(emptyList<String>(), LineChunker.split("   \n\t "))
    }

    @Test
    fun aLongLineIsCutOnSpacesAndLosesNoWord() {
        val text = (1..200).joinToString(" ") { "word$it" }
        val pieces = LineChunker.split(text, limit = 100)

        assertTrue("expected several pieces, got ${pieces.size}", pieces.size > 1)
        pieces.forEach { assertTrue("piece is ${it.length} chars", it.length <= 100) }
        assertEquals(text.split(" "), pieces.joinToString(" ").split(" "))
    }

    @Test
    fun aWordLongerThanTheLimitStillFinishes() {
        assertEquals(
            listOf("x".repeat(100), "x".repeat(100), "x".repeat(50)),
            LineChunker.split("x".repeat(250), limit = 100),
        )
    }
}
