package com.luminastudio.matter.matter

import com.luminastudio.matter.domain.model.MatterSetupPayload

/**
 * Pure Kotlin local Matter onboarding payload decoder (CSA Matter Spec §5.1).
 * Parses both "MT:..." Base-38 QR codes and 11/21-digit Manual Pairing Codes on-device
 * with zero external libraries or cloud lookups.
 */
object MatterPayloadParser {
    private const val BASE38_CHARS = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ-."
    private val BASE38_INDEX = IntArray(128) { -1 }.apply {
        BASE38_CHARS.forEachIndexed { idx, ch -> this[ch.code] = idx }
    }

    fun parse(rawInput: String): Result<MatterSetupPayload> {
        val trimmed = rawInput.trim()
        return if (trimmed.uppercase().startsWith("MT:")) {
            parseQrPayload(trimmed)
        } else {
            val digitsOnly = trimmed.filter { it.isDigit() }
            if (digitsOnly.length == 11 || digitsOnly.length == 21) {
                parseManualCode(digitsOnly, trimmed)
            } else {
                Result.failure(
                    IllegalArgumentException(
                        "Enter a Matter QR code starting with MT: or an 11/21-digit pairing code."
                    )
                )
            }
        }
    }

    fun parseQrPayload(qr: String): Result<MatterSetupPayload> {
        val body = qr.trim().removePrefix("MT:").removePrefix("mt:").uppercase()
        if (body.length < 19) {
            return Result.failure(IllegalArgumentException("Matter QR payload is too short."))
        }

        val bits = BooleanArray(body.length * 8)
        var bitCursor = 0
        var idx = 0
        while (idx < body.length) {
            val remaining = body.length - idx
            val chunkLen = when {
                remaining >= 5 -> 5
                remaining == 4 -> 4
                remaining == 2 -> 2
                else -> return Result.failure(
                    IllegalArgumentException("Invalid Base-38 block length in Matter QR code.")
                )
            }
            var value = 0L
            var power = 1L
            for (j in 0 until chunkLen) {
                val c = body[idx + j].code
                val digit = if (c in 0..127) BASE38_INDEX[c] else -1
                if (digit < 0) {
                    return Result.failure(IllegalArgumentException("Invalid Base-38 character in Matter QR code."))
                }
                value += digit * power
                power *= 38L
            }
            val bitsInChunk = when (chunkLen) {
                5 -> 24
                4 -> 16
                else -> 8
            }
            for (b in 0 until bitsInChunk) {
                bits[bitCursor++] = ((value ushr b) and 1L) == 1L
            }
            idx += chunkLen
        }

        if (bitCursor < 88) {
            return Result.failure(IllegalArgumentException("Incomplete Matter QR bitstream."))
        }

        fun readBits(start: Int, length: Int): Long {
            var acc = 0L
            for (b in 0 until length) {
                if (bits[start + b]) {
                    acc = acc or (1L shl b)
                }
            }
            return acc
        }

        val version = readBits(0, 3).toInt()
        val vendorId = readBits(3, 16).toInt()
        val productId = readBits(19, 16).toInt()
        val customFlow = readBits(35, 2).toInt()
        val discoveryMask = readBits(37, 8).toInt()
        val discriminator = readBits(45, 12).toInt()
        val setupPin = readBits(57, 27)

        if (setupPin == 0L || setupPin > 99_999_998L) {
            return Result.failure(IllegalArgumentException("Invalid setup PIN inside Matter QR code."))
        }

        return Result.success(
            MatterSetupPayload(
                version = version,
                vendorId = vendorId,
                productId = productId,
                commissioningFlow = customFlow,
                discoveryCapabilitiesMask = discoveryMask,
                discriminator = discriminator,
                setupPinCode = setupPin,
                isShortDiscriminator = false,
                rawPayload = qr.trim()
            )
        )
    }

    fun encodeQrPayload(
        vendorId: Int,
        productId: Int,
        discriminator: Int,
        setupPinCode: Long,
        version: Int = 0,
        commissioningFlow: Int = 0,
        discoveryCapabilitiesMask: Int = 0x02
    ): Result<String> {
        if (setupPinCode <= 0L || setupPinCode > 99_999_998L) {
            return Result.failure(IllegalArgumentException("Setup PIN must be between 1 and 99999998."))
        }
        val bits = BooleanArray(88)
        fun writeBits(start: Int, length: Int, value: Long) {
            for (b in 0 until length) {
                bits[start + b] = ((value ushr b) and 1L) == 1L
            }
        }
        writeBits(0, 3, version.toLong())
        writeBits(3, 16, (vendorId and 0xFFFF).toLong())
        writeBits(19, 16, (productId and 0xFFFF).toLong())
        writeBits(35, 2, (commissioningFlow and 0x03).toLong())
        writeBits(37, 8, (discoveryCapabilitiesMask and 0xFF).toLong())
        writeBits(45, 12, (discriminator and 0x0FFF).toLong())
        writeBits(57, 27, setupPinCode)

        val sb = StringBuilder("MT:")
        var bitCursor = 0
        while (bitCursor < 88) {
            val remainingBits = 88 - bitCursor
            val (bitsInChunk, charsInChunk) = when {
                remainingBits >= 24 -> 24 to 5
                remainingBits >= 16 -> 16 to 4
                else -> 8 to 2
            }
            var value = 0L
            for (b in 0 until bitsInChunk) {
                if (bits[bitCursor + b]) {
                    value = value or (1L shl b)
                }
            }
            for (c in 0 until charsInChunk) {
                sb.append(BASE38_CHARS[(value % 38L).toInt()])
                value /= 38L
            }
            bitCursor += bitsInChunk
        }
        return Result.success(sb.toString())
    }

    fun parseManualCode(digits: String, raw: String = digits): Result<MatterSetupPayload> {
        if (digits.length != 11 && digits.length != 21) {
            return Result.failure(IllegalArgumentException("Manual pairing code must be 11 or 21 digits."))
        }
        if (!Verhoeff.verify(digits)) {
            return Result.failure(IllegalArgumentException("Manual pairing code check digit failed."))
        }

        val chunk1 = digits.substring(0, 1).toInt()
        val chunk2 = digits.substring(1, 6).toInt()
        val chunk3 = digits.substring(6, 10).toInt()

        val hasVendorProduct = (chunk1 ushr 2) == 1
        val shortDiscriminator = ((chunk1 and 0x03) shl 2) or ((chunk2 ushr 14) and 0x03)
        val pinLower14 = chunk2 and 0x3FFF
        val pinUpper13 = chunk3 and 0x1FFF
        val setupPin = (pinUpper13.toLong() shl 14) or pinLower14.toLong()

        val vendorId = if (hasVendorProduct && digits.length == 21) {
            digits.substring(10, 15).toInt()
        } else 0
        val productId = if (hasVendorProduct && digits.length == 21) {
            digits.substring(15, 20).toInt()
        } else 0

        if (setupPin == 0L || setupPin > 99_999_998L) {
            return Result.failure(IllegalArgumentException("Invalid setup PIN in manual pairing code."))
        }

        return Result.success(
            MatterSetupPayload(
                version = 0,
                vendorId = vendorId,
                productId = productId,
                commissioningFlow = if (hasVendorProduct) 2 else 0,
                discoveryCapabilitiesMask = 0x02, // BLE default
                discriminator = shortDiscriminator,
                setupPinCode = setupPin,
                isShortDiscriminator = true,
                rawPayload = raw
            )
        )
    }

    /**
     * Verhoeff checksum implementation per Matter specification §5.1.4.
     */
    object Verhoeff {
        private val d = arrayOf(
            intArrayOf(0, 1, 2, 3, 4, 5, 6, 7, 8, 9),
            intArrayOf(1, 2, 3, 4, 0, 6, 7, 8, 9, 5),
            intArrayOf(2, 3, 4, 0, 1, 7, 8, 9, 5, 6),
            intArrayOf(3, 4, 0, 1, 2, 8, 9, 5, 6, 7),
            intArrayOf(4, 0, 1, 2, 3, 9, 5, 6, 7, 8),
            intArrayOf(5, 9, 8, 7, 6, 0, 4, 3, 2, 1),
            intArrayOf(6, 5, 9, 8, 7, 1, 0, 4, 3, 2),
            intArrayOf(7, 6, 5, 9, 8, 2, 1, 0, 4, 3),
            intArrayOf(8, 7, 6, 5, 9, 3, 2, 1, 0, 4),
            intArrayOf(9, 8, 7, 6, 5, 4, 3, 2, 1, 0)
        )
        private val p = arrayOf(
            intArrayOf(0, 1, 2, 3, 4, 5, 6, 7, 8, 9),
            intArrayOf(1, 5, 7, 6, 2, 8, 3, 0, 9, 4),
            intArrayOf(5, 8, 0, 3, 7, 9, 6, 1, 4, 2),
            intArrayOf(8, 9, 1, 6, 0, 4, 3, 5, 2, 7),
            intArrayOf(9, 4, 5, 3, 1, 2, 6, 8, 7, 0),
            intArrayOf(4, 2, 8, 6, 5, 7, 3, 9, 0, 1),
            intArrayOf(2, 7, 9, 3, 8, 0, 6, 4, 1, 5),
            intArrayOf(7, 0, 4, 6, 9, 1, 3, 2, 5, 8)
        )
        private val inv = intArrayOf(0, 4, 3, 2, 1, 5, 6, 7, 8, 9)

        fun verify(number: String): Boolean {
            var c = 0
            for (i in number.indices) {
                val digit = number[number.length - 1 - i] - '0'
                c = d[c][p[i % 8][digit]]
            }
            return c == 0
        }

        fun computeCheckDigit(payloadWithoutCheck: String): Char {
            var c = 0
            for (i in payloadWithoutCheck.indices) {
                val digit = payloadWithoutCheck[payloadWithoutCheck.length - 1 - i] - '0'
                c = d[c][p[(i + 1) % 8][digit]]
            }
            return ('0'.code + inv[c]).toChar()
        }
    }
}
