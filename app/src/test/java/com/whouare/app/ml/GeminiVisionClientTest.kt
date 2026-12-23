package com.whouare.app.ml

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GeminiVisionClientTest {

    @Test
    fun `parses structured Gemini Vision JSON into ProductInfo`() {
        val sampleJson = """
            ```json
            {
              "nama_produk": "Air Mineral Botol Le Minerale 600 ml",
              "kategori": "Minuman Kemasan",
              "merek": "Le Minerale",
              "volume_atau_spek": "600 ml",
              "produsen": "PT Tirta Fresindo Jaya (Mayora Group)",
              "kandungan_atau_bahan": "Bikarbonat, Kalsium, Magnesium, Natrium, Kalium",
              "bpom_atau_izin": "BPOM RI MD 265210001234",
              "teks_terbaca": ["Le Minerale", "600 ml", "Air Mineral Pegunungan"],
              "deskripsi": "Air mineral dalam kemasan botol plastik 600 ml dari sumber mata air pegunungan.",
              "catatan": "Tutup botol bersegel ganda."
            }
            ```
        """.trimIndent()

        val result = GeminiVisionClient.parseStructuredJson(sampleJson, "gemini-3.1-flash-lite")
        assertTrue(result is GeminiVisionClient.VisionResult.Success)
        val obj = (result as GeminiVisionClient.VisionResult.Success).objectResult
        assertTrue(obj.poweredByAi)
        assertEquals("Air Mineral Botol Le Minerale 600 ml", obj.primaryName)
        assertEquals("Le Minerale", obj.productInfo?.brand)
        assertEquals("600 ml", obj.productInfo?.volume)
        assertEquals("PT Tirta Fresindo Jaya (Mayora Group)", obj.productInfo?.producer)
        assertEquals(3, obj.detectedTextLines.size)
    }
}
