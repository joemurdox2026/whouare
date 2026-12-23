package com.whouare.app.ml

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QrisParserTest {

    private fun buildSignedQris(bodyWithoutCrcValue: String): String {
        val withTag = "${bodyWithoutCrcValue}6304"
        val crc = QrisParser.computeCrc16(withTag)
        return "$withTag$crc"
    }

    @Test
    fun `parses valid static Indonesian QRIS as SAFE`() {
        val payload = buildSignedQris(
            "000201" +
                "010211" +
                "51440014ID.CO.QRIS.WWW0215ID10200300400560303UMI" +
                "52045812" +
                "5303360" +
                "5802ID" +
                "5910Kopi Maju " +
                "6007JAKARTA" +
                "610512190"
        )

        val info = QrisParser.parse(payload)
        assertTrue(info.isQris)
        assertEquals(QrisSafetyLevel.SAFE, info.safetyLevel)
        assertEquals(true, info.crcValid)
        assertEquals("Statis", info.qrType)
        assertEquals("IDR (Rupiah)", info.currency)
        assertEquals("ID", info.countryCode)
        assertEquals("Kopi Maju ", info.merchantName)
        assertEquals("JAKARTA", info.merchantCity)
        assertEquals("ID1020030040056", info.nmid)
    }

    @Test
    fun `flags QRIS with tampered CRC-16 checksum as DANGEROUS`() {
        val valid = buildSignedQris(
            "000201" +
                "010211" +
                "51440014ID.CO.QRIS.WWW0215ID10200300400560303UMI" +
                "5303360" +
                "5802ID" +
                "5909Toko Aman" +
                "6007BANDUNG"
        )
        val tampered = valid.dropLast(1) + if (valid.last() == '0') '1' else '0'

        val info = QrisParser.parse(tampered)
        assertTrue(info.isQris)
        assertEquals(false, info.crcValid)
        assertEquals(QrisSafetyLevel.DANGEROUS, info.safetyLevel)
    }

    @Test
    fun `parses dynamic QRIS with amount and caution when NMID missing`() {
        val payload = buildSignedQris(
            "000201" +
                "010212" +
                "5303360" +
                "540525000" +
                "5802ID" +
                "5909Warung OK" +
                "6008SURABAYA"
        )

        val info = QrisParser.parse(payload)
        assertTrue(info.isQris)
        assertEquals("Dinamis", info.qrType)
        assertEquals("25000", info.amount)
        assertEquals(QrisSafetyLevel.CAUTION, info.safetyLevel)
    }

    @Test
    fun `classifies APK download URL QR as DANGEROUS`() {
        val info = QrisParser.parse("https://example.com/undangan-nikah.apk")
        assertFalse(info.isQris)
        assertEquals(QrisSafetyLevel.DANGEROUS, info.safetyLevel)
    }

    @Test
    fun `classifies shortened URL QR as CAUTION`() {
        val info = QrisParser.parse("https://bit.ly/promo-random")
        assertFalse(info.isQris)
        assertEquals(QrisSafetyLevel.CAUTION, info.safetyLevel)
    }
}
