package com.luminastudio.matter.matter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MatterPayloadParserTest {

    @Test
    fun parsesStandardMatterQrPayload() {
        // Sample CSA Matter test QR payload (MT:Y.K9042C00KA0648G00)
        val result = MatterPayloadParser.parse("MT:Y.K9042C00KA0648G00")
        assertTrue(result.isSuccess)
        val payload = result.getOrThrow()
        assertEquals(0, payload.version)
        assertEquals(65521, payload.vendorId)
        assertEquals(32768, payload.productId)
        assertEquals(3840, payload.discriminator)
        assertEquals(20202021L, payload.setupPinCode)
    }

    @Test
    fun parsesManualPairingCodeWithVerhoeffChecksum() {
        // Standard Matter test manual pairing code for discriminator 3840 & PIN 20202021: 34970112332
        val result = MatterPayloadParser.parse("34970112332")
        assertTrue(result.isSuccess)
        val payload = result.getOrThrow()
        assertEquals(20202021L, payload.setupPinCode)
        assertTrue(payload.isShortDiscriminator)
    }

    @Test
    fun rejectsCorruptedManualPairingCode() {
        val result = MatterPayloadParser.parse("34970112339")
        assertTrue(result.isFailure)
    }

    @Test
    fun encodesStandardMatterQrPayloadRoundTrip() {
        val encoded = MatterPayloadParser.encodeQrPayload(
            vendorId = 0x1359,
            productId = 0x0010,
            discriminator = 686,
            setupPinCode = 20202021L
        )
        assertTrue(encoded.isSuccess)
        val qr = encoded.getOrThrow()
        assertEquals(22, qr.length)
        val parsed = MatterPayloadParser.parse(qr).getOrThrow()
        assertEquals(0x1359, parsed.vendorId)
        assertEquals(0x0010, parsed.productId)
        assertEquals(686, parsed.discriminator)
        assertEquals(20202021L, parsed.setupPinCode)
    }
}
