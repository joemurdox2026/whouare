package com.whouare.app.ml

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CodeAnalyzerClientTest {

    @Test
    fun `parses SQL error analysis JSON cleanly`() {
        val sample = """
            ```json
            {
              "bahasa": "SQL (MySQL)",
              "status": "ADA ERROR",
              "ringkasan_error": "Kesalahan sintaks pada klausa WHERE karena koma berlebih.",
              "penyebab_error": "Terdapat tanda koma setelah kondisi pertama sebelum AND.",
              "kode_terbaca": "SELECT * FROM users WHERE id = 1, AND active = 1;",
              "kode_perbaikan": "SELECT id, name FROM users WHERE id = 1 AND active = 1;",
              "tips": ["Hindari SELECT * untuk performa lebih baik", "Gunakan prepared statement"]
            }
            ```
        """.trimIndent()

        val result = CodeAnalyzerClient.parseCodeAnalysisJson(sample)
        assertTrue(result.poweredByAi)
        assertEquals("SQL (MySQL)", result.language)
        assertEquals("ADA ERROR", result.status)
        assertEquals("SELECT id, name FROM users WHERE id = 1 AND active = 1;", result.fixedCode)
        assertEquals(2, result.tips.size)
    }

    @Test
    fun `detects SQL offline fallback when OCR contains SQL keywords`() {
        val result = CodeAnalyzerClient.buildOfflineFallback(
            listOf("SELECT * FROM orders", "WHERE status = 'OPEN'")
        )
        assertFalse(result.poweredByAi)
        assertEquals("SQL (Offline OCR)", result.language)
        assertTrue(result.originalCode!!.contains("SELECT"))
    }
}
