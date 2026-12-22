package com.whouare.app.ml

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ObjectTextParserTest {

    @Test
    fun `translates common ML Kit labels to Indonesian`() {
        assertEquals("Mobil", ObjectTextParser.translateLabel("Car"))
        assertEquals("Sepeda Motor", ObjectTextParser.translateLabel("Motorcycle"))
        assertEquals("Buku", ObjectTextParser.translateLabel("Book"))
        assertEquals("Buku Tulis", ObjectTextParser.translateLabel("Notebook"))
    }

    @Test
    fun `detects BYD Atto 1 car from OCR text`() {
        val result = ObjectTextParser.buildObjectResult(
            rawLabels = listOf("Car" to 0.92f, "Vehicle" to 0.85f),
            recognizedLines = listOf("BYD ATTO 1", "EV")
        )
        assertEquals("Mobil (BYD Atto 1)", result.primaryName)
        assertEquals("BYD Atto 1", result.matchedBrandModel)
    }

    @Test
    fun `detects Honda PCX motorcycle from OCR text`() {
        val result = ObjectTextParser.buildObjectResult(
            rawLabels = listOf("Motorcycle" to 0.89f),
            recognizedLines = listOf("HONDA", "PCX 160")
        )
        assertEquals("Sepeda Motor (Honda PCX)", result.primaryName)
        assertEquals("Honda PCX", result.matchedBrandModel)
    }

    @Test
    fun `detects notebook keyword as Buku Tulis`() {
        val result = ObjectTextParser.buildObjectResult(
            rawLabels = listOf("Paper" to 0.78f),
            recognizedLines = listOf("Buku Tulis SiDU", "38 Lembar")
        )
        assertEquals("Buku Tulis", result.primaryName)
        assertNotNull(result.bookInfo)
        assertTrue(result.bookInfo!!.isNotebookHint)
    }

    @Test
    fun `extracts book title, author, and publisher from OCR lines`() {
        val result = ObjectTextParser.buildObjectResult(
            rawLabels = listOf("Book" to 0.91f),
            recognizedLines = listOf(
                "Laskar Pelangi",
                "Penulis: Andrea Hirata",
                "Penerbit Bentang Pustaka"
            )
        )
        assertEquals("Buku", result.primaryName)
        val book = result.bookInfo
        assertNotNull(book)
        assertEquals("Laskar Pelangi", book!!.title)
        assertEquals("Andrea Hirata", book.author)
        assertEquals("Bentang Pustaka", book.publisher)
    }
}
