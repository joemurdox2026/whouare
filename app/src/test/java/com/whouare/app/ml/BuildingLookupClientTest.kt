package com.whouare.app.ml

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BuildingLookupClientTest {

    @Test
    fun `parses Gemini building JSON cleanly`() {
        val sample = """
            ```json
            {
              "nama_gedung": "Gedung Sate",
              "jenis_gedung": "Bangunan Bersejarah / Kantor Pemerintahan",
              "alamat": "Jl. Diponegoro No.22, Bandung, Jawa Barat",
              "deskripsi": "Ikon Kota Bandung dengan ciri khas ornamen tusuk sate di puncak menara.",
              "catatan": "Dibangun pada tahun 1920."
            }
            ```
        """.trimIndent()

        val result = BuildingLookupClient.parseBuildingAiJson(
            rawText = sample,
            latitude = -6.9025,
            longitude = 107.6188,
            fallbackAddress = "Bandung",
            nearbyPlaces = emptyList(),
            modelName = "gemini-3.1-flash-lite"
        )
        assertTrue(result.poweredByAi)
        assertEquals("Gedung Sate", result.buildingName)
        assertEquals("Jl. Diponegoro No.22, Bandung, Jawa Barat", result.address)
        assertEquals("Vision AI + OpenStreetMap", result.sourceLabel)
    }

    @Test
    fun `computes haversine distance accurately`() {
        val samePoint = BuildingLookupClient.haversineMeters(-6.9025, 107.6188, -6.9025, 107.6188)
        assertEquals(0, samePoint)

        val nearby = BuildingLookupClient.haversineMeters(-6.9025, 107.6188, -6.9034, 107.6188)
        assertTrue("Expected ~100m, got $nearby", nearby in 90..110)
    }
}
