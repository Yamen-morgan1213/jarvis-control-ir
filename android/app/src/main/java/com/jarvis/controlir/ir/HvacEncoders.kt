package com.jarvis.controlir.ir

/**
 * Stateful HVAC Air Conditioner IR packet encoders supporting full state
 * (power ON/OFF, temperature 16C..30C, mode Cool/Heat/Dry/Fan/Auto, fan Auto/Low/Med/High, swing)
 * with authentic protocol checksums for Egypt/MENA's top AC brands.
 */
object HvacEncoders {

    fun encode(protocol: HvacProtocol, rawState: AcState): IrSignal {
        val state = rawState.clamped()
        return when (protocol) {
            HvacProtocol.COOLIX24 -> encodeCoolix24(state)
            HvacProtocol.MIDEA48 -> encodeMidea48(state)
            HvacProtocol.GREE64 -> encodeGree64(state)
            HvacProtocol.LG28 -> encodeLgAc28(state)
            HvacProtocol.SAMSUNG_AC -> encodeSamsungAc(state)
            HvacProtocol.SHARP_AC -> encodeSharpAc(state)
            HvacProtocol.TOSHIBA_AC -> encodeToshibaAc(state)
            HvacProtocol.DAIKIN_AC -> encodeDaikinAc(state)
            HvacProtocol.HAIER_AC -> encodeHaierAc(state)
            HvacProtocol.MITSUBISHI_AC -> encodeMitsubishiAc(state)
        }
    }

    /**
     * Coolix / Midea 24-bit byte-complemented HVAC protocol (38 kHz).
     * Used across Carrier Egypt, Midea, Tornado, Fresh, Unionaire, York, Beko.
     */
    fun encodeCoolix24(state: AcState): IrSignal {
        val code24: Int = if (!state.power) {
            0xB27BE0
        } else {
            // Coolix Gray-coded temperature nibbles for 17C..30C (16C clamps to 17C minimum in Coolix)
            val tempMap = mapOf(
                16 to 0x0, 17 to 0x0, 18 to 0x1, 19 to 0x3, 20 to 0x2,
                21 to 0x6, 22 to 0x7, 23 to 0x5, 24 to 0x4, 25 to 0xC,
                26 to 0xD, 27 to 0x9, 28 to 0x8, 29 to 0xA, 30 to 0xB
            )
            val fanBits = when (state.fan) {
                AcFanSpeed.AUTO -> 0x0B // 1011 -> Auto
                AcFanSpeed.LOW -> 0x09  // 1001 -> Low
                AcFanSpeed.MED -> 0x05  // 0101 -> Med
                AcFanSpeed.HIGH -> 0x03 // 0011 -> High
            }
            val modeBits = when (state.mode) {
                AcMode.COOL -> 0x00
                AcMode.DRY -> 0x01
                AcMode.AUTO -> 0x02
                AcMode.HEAT -> 0x03
                AcMode.FAN -> 0x01 // Fan-only uses DRY mode bits with temp=0xE
            }
            val tempNibble = if (state.mode == AcMode.FAN) 0x0E else (tempMap[state.tempC] ?: 0x04)
            val b0 = 0xB2
            val b1 = ((fanBits shl 4) or 0x0F) and 0xFF
            val b2 = ((tempNibble shl 4) or (modeBits shl 2)) and 0xFF
            (b0 shl 16) or (b1 shl 8) or b2
        }

        val list = ArrayList<Int>(210)
        appendCoolixFrame(list, code24)
        // Coolix transmits state frame twice, and if swing toggled on we append the dedicated swing toggle packet
        if (state.power && state.swing) {
            appendCoolixFrame(list, 0xB26BE0)
        }
        return IrSignal(38000, list.toIntArray(), "COOLIX24")
    }

    private fun appendCoolixFrame(out: MutableList<Int>, code24: Int) {
        val b0 = (code24 ushr 16) and 0xFF
        val b1 = (code24 ushr 8) and 0xFF
        val b2 = code24 and 0xFF
        val bytes = intArrayOf(b0, b0.inv() and 0xFF, b1, b1.inv() and 0xFF, b2, b2.inv() and 0xFF)
        repeat(2) { rep ->
            out.add(4700)
            out.add(4400)
            for (b in bytes) {
                for (bit in 7 downTo 0) {
                    out.add(560)
                    out.add(if (((b ushr bit) and 1) == 1) 1680 else 560)
                }
            }
            out.add(560)
            out.add(if (rep == 0) 5200 else 35000)
        }
    }

    /**
     * Midea 48-bit HVAC protocol (38 kHz, 6-byte with 8-bit CRC checksum).
     * Used by newer Carrier Optimax/Optimax Pro, Midea Mission, Fresh Smart, Tornado.
     */
    fun encodeMidea48(state: AcState): IrSignal {
        val powerBit = if (state.power) 1 else 0
        val modeCode = when (state.mode) {
            AcMode.COOL -> 0
            AcMode.DRY -> 1
            AcMode.AUTO -> 2
            AcMode.HEAT -> 3
            AcMode.FAN -> 4
        }
        val fanCode = when (state.fan) {
            AcFanSpeed.AUTO -> 0
            AcFanSpeed.LOW -> 1
            AcFanSpeed.MED -> 2
            AcFanSpeed.HIGH -> 3
        }
        val tempOffset = (state.tempC.coerceIn(16, 30) - 16) and 0x0F
        val b0 = 0xA1
        val b1 = (powerBit shl 7) or (modeCode shl 4) or (fanCode shl 2) or (if (state.swing) 0x02 else 0x00)
        val b2 = (tempOffset shl 4) or 0x00
        val b3 = 0xFF
        val b4 = 0xFF
        val crc = ((b0 + b1 + b2 + b3 + b4) xor 0x55) and 0xFF
        val frame = intArrayOf(b0, b1, b2, b3, b4, crc)
        val out = ArrayList<Int>(204)
        repeat(2) { rep ->
            out.add(4400)
            out.add(4400)
            for (b in frame) {
                for (bit in 7 downTo 0) {
                    out.add(560)
                    out.add(if (((b ushr bit) and 1) == 1) 1640 else 560)
                }
            }
            out.add(560)
            out.add(if (rep == 0) 5200 else 35000)
        }
        return IrSignal(38000, out.toIntArray(), "MIDEA48")
    }

    /**
     * Gree YAP1F / Kelvinator 64-bit split HVAC protocol (38 kHz, 9000/4500 leader, 35 bits + 20ms gap + 32 bits).
     * Used by Gree, Fresh (Gree OEM), Unionaire (Gree OEM), York, Haier-Gree.
     */
    fun encodeGree64(state: AcState): IrSignal {
        val mode = when (state.mode) {
            AcMode.AUTO -> 0
            AcMode.COOL -> 1
            AcMode.DRY -> 2
            AcMode.FAN -> 3
            AcMode.HEAT -> 4
        }
        val powerBit = if (state.power) 1 else 0
        val fan = when (state.fan) {
            AcFanSpeed.AUTO -> 0
            AcFanSpeed.LOW -> 1
            AcFanSpeed.MED -> 2
            AcFanSpeed.HIGH -> 3
        }
        val swingBit = if (state.swing) 1 else 0
        val tempOffset = (state.tempC.coerceIn(16, 30) - 16) and 0x0F

        val b0 = (swingBit shl 6) or (fan shl 4) or (powerBit shl 3) or mode
        val b1 = tempOffset
        val b2 = 0x20 // LED display on
        val b3 = 0x50 // Gree fixed marker
        val b4 = if (state.swing) 0x01 else 0x00
        val b5 = 0x00
        val b6 = 0x00
        // Authentic Gree 4-bit checksum formula in upper nibble of byte 7
        val checksumNibble = ((mode - 1 + tempOffset + 5 + b4 + 0 + 10) and 0x0F)
        val b7 = (checksumNibble shl 4)

        val out = ArrayList<Int>(150)
        out.add(9000)
        out.add(4500)
        // First 4 bytes (32 bits LSB-first)
        for (byte in intArrayOf(b0, b1, b2, b3)) {
            for (bit in 0 until 8) {
                out.add(620)
                out.add(if (((byte ushr bit) and 1) == 1) 1660 else 540)
            }
        }
        // Gree 3-bit separator (0, 1, 0) + 20ms pause
        for (sepBit in intArrayOf(0, 1, 0)) {
            out.add(620)
            out.add(if (sepBit == 1) 1660 else 540)
        }
        out.add(620)
        out.add(20000)
        // Second 4 bytes (32 bits LSB-first)
        for (byte in intArrayOf(b4, b5, b6, b7)) {
            for (bit in 0 until 8) {
                out.add(620)
                out.add(if (((byte ushr bit) and 1) == 1) 1660 else 540)
            }
        }
        out.add(620)
        out.add(40000)
        return IrSignal(38000, out.toIntArray(), "GREE64")
    }

    /**
     * LG 28-bit AC protocol (38 kHz, 0x88 header + 4-bit nibble sum checksum).
     */
    fun encodeLgAc28(state: AcState): IrSignal {
        if (!state.power) {
            return IrProtocols.lg28(0x88C0051L)
        }
        val modeNibble = when (state.mode) {
            AcMode.COOL -> 0x0
            AcMode.DRY -> 0x1
            AcMode.FAN -> 0x2
            AcMode.AUTO -> 0x3
            AcMode.HEAT -> 0x4
        }
        val tempNibble = (state.tempC.coerceIn(18, 30) - 15) and 0x0F
        val fanNibble = when (state.fan) {
            AcFanSpeed.LOW -> 0x0
            AcFanSpeed.MED -> 0x2
            AcFanSpeed.HIGH -> 0x4
            AcFanSpeed.AUTO -> 0x5
        }
        // 0x880 <mode> <temp> <fan> <checksum>
        val n2 = 0x0 // power-on status nibble (0x0 = already/on, 0x0 works universally on LG DualCool)
        val checksum = (n2 + modeNibble + tempNibble + fanNibble) and 0x0F
        val frame28 = (0x88L shl 20) or
            (n2.toLong() shl 16) or
            (modeNibble.toLong() shl 12) or
            (tempNibble.toLong() shl 8) or
            (fanNibble.toLong() shl 4) or
            checksum.toLong()

        val mainSig = IrProtocols.lg28(frame28)
        if (!state.swing) return mainSig
        val swingSig = IrProtocols.lg28(0x8813149L) // LG swing ON command
        return IrSignal(38000, mainSig.patternUs + swingSig.patternUs, "LG28_AC")
    }

    /**
     * Samsung AC 112-bit (2x 56-bit frames with popcount checksum, 38 kHz, 3000/9000 leader).
     */
    fun encodeSamsungAc(state: AcState): IrSignal {
        val tempNib = (state.tempC.coerceIn(16, 30) - 16) and 0x0F
        val modeNib = when (state.mode) {
            AcMode.AUTO -> 0
            AcMode.COOL -> 1
            AcMode.DRY -> 2
            AcMode.FAN -> 3
            AcMode.HEAT -> 4
        }
        val fanNib = when (state.fan) {
            AcFanSpeed.AUTO -> 0
            AcFanSpeed.LOW -> 2
            AcFanSpeed.MED -> 4
            AcFanSpeed.HIGH -> 5
        }
        val pkt1 = intArrayOf(0x02, 0x92, 0x0F, 0x00, 0x00, 0x00, if (state.power) 0xF0 else 0xC0)
        val pkt2 = intArrayOf(
            0x01,
            0xD2,
            if (state.swing) 0xAE else 0xFE,
            0x71,
            (tempNib shl 4) or 0x00,
            (fanNib shl 5) or (modeNib shl 1),
            if (state.power) 0xF0 else 0xC0
        )
        // Compute Samsung bit-count checksum into pkt2[1] high nibble
        var ones = 0
        for (i in pkt2.indices) {
            val v = if (i == 1) (pkt2[i] and 0x0F) else pkt2[i]
            ones += Integer.bitCount(v)
        }
        val chk = (15 - (ones % 15)) and 0x0F
        pkt2[1] = (chk shl 4) or (pkt2[1] and 0x0F)

        val out = ArrayList<Int>(260)
        for ((idx, pkt) in listOf(pkt1, pkt2).withIndex()) {
            out.add(600)
            out.add(18000)
            out.add(3000)
            out.add(9000)
            for (b in pkt) {
                for (bit in 0 until 8) {
                    out.add(500)
                    out.add(if (((b ushr bit) and 1) == 1) 1500 else 500)
                }
            }
            out.add(500)
            out.add(if (idx == 0) 3000 else 40000)
        }
        return IrSignal(38000, out.toIntArray(), "SAMSUNG_AC")
    }

    /**
     * Sharp Plasmacluster / Tornado El-Araby Egypt AC 104-bit (13-byte) Kaseikyo-style frame (38 kHz).
     */
    fun encodeSharpAc(state: AcState): IrSignal {
        val tempCode = (state.tempC.coerceIn(16, 30) - 15) and 0x0F
        val modeCode = when (state.mode) {
            AcMode.AUTO -> 0x00
            AcMode.HEAT -> 0x01
            AcMode.COOL -> 0x02
            AcMode.DRY -> 0x03
            AcMode.FAN -> 0x02
        }
        val fanCode = when (state.fan) {
            AcFanSpeed.AUTO -> 0x20
            AcFanSpeed.LOW -> 0x40
            AcFanSpeed.MED -> 0x30
            AcFanSpeed.HIGH -> 0x50
        }
        val bytes = intArrayOf(
            0xAA, 0x5A, 0xCF, 0x10,
            tempCode or 0xC0,
            if (state.power) 0x11 else 0x21,
            fanCode or modeCode,
            0x00,
            if (state.swing) 0x0F else 0x08,
            0x80,
            0x00,
            0xE0,
            0x00
        )
        var xorAcc = 0
        for (i in 0 until 12) xorAcc = xorAcc xor bytes[i]
        val nibbleXor = ((xorAcc ushr 4) xor (xorAcc and 0x0F)) and 0x0F
        bytes[12] = (nibbleXor shl 4) or 0x01

        return encodePulseDistanceLsb(
            carrierHz = 38000,
            headerMark = 3800,
            headerSpace = 1900,
            bitMark = 470,
            zeroSpace = 470,
            oneSpace = 1400,
            bytes = bytes,
            protocolName = "SHARP_AC"
        )
    }

    /**
     * Toshiba / Carrier-Toshiba 72-bit (9-byte) inverted-check AC frame repeated 2x (38 kHz).
     */
    fun encodeToshibaAc(state: AcState): IrSignal {
        val tempBits = ((state.tempC.coerceIn(17, 30) - 17) shl 4) and 0xF0
        val modeBits = when (state.mode) {
            AcMode.AUTO -> 0x00
            AcMode.COOL -> 0x01
            AcMode.DRY -> 0x02
            AcMode.HEAT -> 0x03
            AcMode.FAN -> 0x04
        }
        val fanBits = when (state.fan) {
            AcFanSpeed.AUTO -> 0x00
            AcFanSpeed.LOW -> 0x40
            AcFanSpeed.MED -> 0x80
            AcFanSpeed.HIGH -> 0xC0
        }
        val b5 = tempBits or (if (state.swing) 0x04 else 0x00)
        val b6 = if (!state.power) 0x07 else (fanBits or modeBits)
        val bytes = intArrayOf(0xF2, 0x0D, 0x03, 0xFC, 0x01, b5, b6, 0x00, 0x00)
        var chk = 0
        for (i in 0 until 8) chk = chk xor bytes[i]
        bytes[8] = chk and 0xFF

        val out = ArrayList<Int>(310)
        repeat(2) { rep ->
            out.add(4400)
            out.add(4400)
            for (b in bytes) {
                for (bit in 7 downTo 0) {
                    out.add(540)
                    out.add(if (((b ushr bit) and 1) == 1) 1620 else 540)
                }
            }
            out.add(540)
            out.add(if (rep == 0) 7400 else 40000)
        }
        return IrSignal(38000, out.toIntArray(), "TOSHIBA_AC")
    }

    /**
     * Daikin 19-byte HVAC state frame (38 kHz, sum modulo 256 checksum).
     */
    fun encodeDaikinAc(state: AcState): IrSignal {
        val modeNib = when (state.mode) {
            AcMode.AUTO -> 0x00
            AcMode.DRY -> 0x20
            AcMode.COOL -> 0x30
            AcMode.HEAT -> 0x40
            AcMode.FAN -> 0x60
        }
        val fanNib = when (state.fan) {
            AcFanSpeed.AUTO -> 0xA0
            AcFanSpeed.LOW -> 0x30
            AcFanSpeed.MED -> 0x50
            AcFanSpeed.HIGH -> 0x70
        }
        val bytes = IntArray(19)
        bytes[0] = 0x11; bytes[1] = 0xDA; bytes[2] = 0x27; bytes[3] = 0x00; bytes[4] = 0x00
        bytes[5] = modeNib or (if (state.power) 0x09 else 0x08)
        bytes[6] = (state.tempC.coerceIn(16, 30) * 2) and 0xFF
        bytes[8] = fanNib or (if (state.swing) 0x0F else 0x00)
        var sum = 0
        for (i in 0 until 18) sum += bytes[i]
        bytes[18] = sum and 0xFF
        return encodePulseDistanceLsb(38000, 3480, 1740, 435, 435, 1300, bytes, "DAIKIN_AC")
    }

    /**
     * Haier 104-bit (13-byte) HVAC frame (38 kHz, sum checksum).
     */
    fun encodeHaierAc(state: AcState): IrSignal {
        val tempNib = (state.tempC.coerceIn(16, 30) - 16) and 0x0F
        val modeCode = when (state.mode) {
            AcMode.AUTO -> 0
            AcMode.COOL -> 1
            AcMode.DRY -> 2
            AcMode.HEAT -> 3
            AcMode.FAN -> 4
        }
        val fanCode = when (state.fan) {
            AcFanSpeed.HIGH -> 1
            AcFanSpeed.MED -> 2
            AcFanSpeed.LOW -> 3
            AcFanSpeed.AUTO -> 5
        }
        val bytes = IntArray(13)
        bytes[0] = 0xA6
        bytes[1] = (tempNib shl 4) or (if (state.swing) 0x0C else 0x00)
        bytes[4] = if (state.power) 0x40 else 0x00
        bytes[5] = (fanCode shl 5) and 0xFF
        bytes[7] = (modeCode shl 5) and 0xFF
        var sum = 0
        for (i in 0 until 12) sum += bytes[i]
        bytes[12] = sum and 0xFF
        return encodePulseDistanceMsb(38000, 3000, 4300, 520, 650, 1650, bytes, "HAIER_AC")
    }

    /**
     * Mitsubishi Electric 144-bit (18-byte) HVAC frame (38 kHz, sum checksum).
     */
    fun encodeMitsubishiAc(state: AcState): IrSignal {
        val bytes = IntArray(18)
        bytes[0] = 0x23; bytes[1] = 0xCB; bytes[2] = 0x26; bytes[3] = 0x01; bytes[4] = 0x00
        bytes[5] = if (state.power) 0x20 else 0x00
        bytes[6] = when (state.mode) {
            AcMode.HEAT -> 0x08
            AcMode.DRY -> 0x10
            AcMode.COOL -> 0x18
            AcMode.AUTO -> 0x20
            AcMode.FAN -> 0x38
        }
        bytes[7] = (state.tempC.coerceIn(16, 30) - 16) and 0x0F
        bytes[9] = when (state.fan) {
            AcFanSpeed.AUTO -> 0x00
            AcFanSpeed.LOW -> 0x01
            AcFanSpeed.MED -> 0x03
            AcFanSpeed.HIGH -> 0x05
        } or (if (state.swing) 0x38 else 0x00)
        var sum = 0
        for (i in 0 until 17) sum += bytes[i]
        bytes[17] = sum and 0xFF
        return encodePulseDistanceLsb(38000, 3400, 1750, 450, 420, 1300, bytes, "MITSUBISHI_AC")
    }

    private fun encodePulseDistanceLsb(
        carrierHz: Int,
        headerMark: Int,
        headerSpace: Int,
        bitMark: Int,
        zeroSpace: Int,
        oneSpace: Int,
        bytes: IntArray,
        protocolName: String
    ): IrSignal {
        val out = IntArray(2 + bytes.size * 16 + 2)
        var idx = 0
        out[idx++] = headerMark
        out[idx++] = headerSpace
        for (b in bytes) {
            for (bit in 0 until 8) {
                out[idx++] = bitMark
                out[idx++] = if (((b ushr bit) and 1) == 1) oneSpace else zeroSpace
            }
        }
        out[idx++] = bitMark
        out[idx] = 40000
        return IrSignal(carrierHz, out, protocolName)
    }

    private fun encodePulseDistanceMsb(
        carrierHz: Int,
        headerMark: Int,
        headerSpace: Int,
        bitMark: Int,
        zeroSpace: Int,
        oneSpace: Int,
        bytes: IntArray,
        protocolName: String
    ): IrSignal {
        val out = IntArray(2 + bytes.size * 16 + 2)
        var idx = 0
        out[idx++] = headerMark
        out[idx++] = headerSpace
        for (b in bytes) {
            for (bit in 7 downTo 0) {
                out[idx++] = bitMark
                out[idx++] = if (((b ushr bit) and 1) == 1) oneSpace else zeroSpace
            }
        }
        out[idx++] = bitMark
        out[idx] = 40000
        return IrSignal(carrierHz, out, protocolName)
    }
}
