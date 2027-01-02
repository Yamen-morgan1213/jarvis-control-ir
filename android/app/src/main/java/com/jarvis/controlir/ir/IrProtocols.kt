package com.jarvis.controlir.ir

import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.roundToInt

/**
 * Bit-accurate offline IR protocol encoders producing real carrier frequencies (Hz)
 * and alternating mark/space microsecond arrays for android.hardware.ConsumerIrManager.
 */
object IrProtocols {

    private val rc5Toggle = AtomicBoolean(false)
    private val rc6Toggle = AtomicBoolean(false)

    private fun bitReverse8(value: Int): Int {
        var v = value and 0xFF
        var r = 0
        repeat(8) {
            r = (r shl 1) or (v and 1)
            v = v ushr 1
        }
        return r
    }

    /**
     * Standard 32-bit NEC (LSB-first per byte): addr, ~addr, cmd, ~cmd at 38 kHz.
     */
    fun nec(address: Int, command: Int): IrSignal {
        val a = address and 0xFF
        val c = command and 0xFF
        return necBytes(a, a.inv() and 0xFF, c, c.inv() and 0xFF, "NEC")
    }

    /**
     * Extended 16-bit address NEC / NECx (LSB-first per byte): addrLow, addrHigh, cmd, ~cmd at 38 kHz.
     */
    fun necExt(addressLow: Int, addressHigh: Int, command: Int): IrSignal {
        val c = command and 0xFF
        return necBytes(addressLow and 0xFF, addressHigh and 0xFF, c, c.inv() and 0xFF, "NECx")
    }

    /**
     * NEC from standard 32-bit MSB hex notation (e.g. LG TV Power 0x20DF10EF).
     * Emits 1 full 32-bit frame + 1 standard NEC repeat burst (9000/2250/562) matching real physical remotes.
     */
    fun necMsb32(hex32: Long, label: String = "NEC"): IrSignal {
        val out = IntArray(72)
        var idx = 0
        out[idx++] = 9000
        out[idx++] = 4500
        for (bit in 31 downTo 0) {
            out[idx++] = 562
            out[idx++] = if (((hex32 ushr bit) and 1L) == 1L) 1687 else 562
        }
        out[idx++] = 562
        out[idx++] = 40500
        // Official NEC repeat confirmation burst (critical for reliable TV Power Off)
        out[idx++] = 9000
        out[idx++] = 2250
        out[idx++] = 562
        out[idx] = 40000
        return IrSignal(38000, out, label)
    }

    private fun necBytes(b0: Int, b1: Int, b2: Int, b3: Int, label: String): IrSignal {
        val bytes = intArrayOf(b0, b1, b2, b3)
        val out = IntArray(72)
        var idx = 0
        out[idx++] = 9000
        out[idx++] = 4500
        for (byte in bytes) {
            for (bit in 0 until 8) {
                out[idx++] = 562
                out[idx++] = if (((byte ushr bit) and 1) == 1) 1687 else 562
            }
        }
        out[idx++] = 562
        out[idx++] = 40500
        // Official NEC repeat confirmation burst
        out[idx++] = 9000
        out[idx++] = 2250
        out[idx++] = 562
        out[idx] = 40000
        return IrSignal(38000, out, label)
    }

    /**
     * Samsung32 (NECx with 4500us/4500us leader) from LSB-first bytes (e.g. TV addr=0x07, sub=0x07).
     * Emits 2 complete identical frames separated by 46ms (official Samsung BN59 remote spec).
     */
    fun samsung32(address: Int, subAddress: Int, command: Int): IrSignal {
        val c = command and 0xFF
        val bytes = intArrayOf(address and 0xFF, subAddress and 0xFF, c, c.inv() and 0xFF)
        val out = IntArray(136)
        var idx = 0
        repeat(2) {
            out[idx++] = 4500
            out[idx++] = 4500
            for (byte in bytes) {
                for (bit in 0 until 8) {
                    out[idx++] = 550
                    out[idx++] = if (((byte ushr bit) and 1) == 1) 1650 else 550
                }
            }
            out[idx++] = 550
            out[idx++] = 46000
        }
        return IrSignal(38000, out, "SAMSUNG32")
    }

    /**
     * Samsung32 from 32-bit MSB hex (e.g. Power = 0xE0E040BF).
     * Emits 2 complete identical frames separated by 46ms (official Samsung spec).
     */
    fun samsungMsb32(hex32: Long): IrSignal {
        val out = IntArray(136)
        var idx = 0
        repeat(2) {
            out[idx++] = 4500
            out[idx++] = 4500
            for (bit in 31 downTo 0) {
                out[idx++] = 550
                out[idx++] = if (((hex32 ushr bit) and 1L) == 1L) 1650 else 550
            }
            out[idx++] = 550
            out[idx++] = 46000
        }
        return IrSignal(38000, out, "SAMSUNG32")
    }

    /**
     * Sony SIRC 12-bit (7-bit command + 5-bit address, LSB-first, 40kHz, repeated 3x at 45ms frame period).
     */
    fun sonySirc12(address: Int, command: Int): IrSignal {
        val raw = ((address and 0x1F) shl 7) or (command and 0x7F)
        return sonySircLsb(raw, 12, "SONY_SIRC12")
    }

    /**
     * Sony SIRC 15-bit (7-bit command + 8-bit address, LSB-first, 40kHz, repeated 3x).
     */
    fun sonySirc15(address: Int, command: Int): IrSignal {
        val raw = ((address and 0xFF) shl 7) or (command and 0x7F)
        return sonySircLsb(raw, 15, "SONY_SIRC15")
    }

    /**
     * Sony SIRC 20-bit (7-bit command + 5-bit address + 8-bit extended, LSB-first, 40kHz, repeated 3x).
     */
    fun sonySirc20(address: Int, extended: Int, command: Int): IrSignal {
        val raw = ((extended and 0xFF) shl 12) or ((address and 0x1F) shl 7) or (command and 0x7F)
        return sonySircLsb(raw, 20, "SONY_SIRC20")
    }

    /**
     * Sony SIRC from MSB-first integer (standard IRremote/LIRC hex e.g. Sony DSLR Shutter 0xB4B8F, 20 bits).
     */
    fun sonyMsb(value: Long, bits: Int, repeats: Int = 3): IrSignal {
        val list = ArrayList<Int>(repeats * (bits * 2 + 2))
        repeat(repeats) {
            var frameUs = 0
            list.add(2400); frameUs += 2400
            list.add(600); frameUs += 600
            for (bit in (bits - 1) downTo 0) {
                val mark = if (((value ushr bit) and 1L) == 1L) 1200 else 600
                list.add(mark); frameUs += mark
                if (bit > 0) {
                    list.add(600); frameUs += 600
                }
            }
            val gap = (45000 - frameUs).coerceAtLeast(10000)
            list.add(gap)
        }
        return IrSignal(40000, list.toIntArray(), "SONY_SIRC$bits")
    }

    private fun sonySircLsb(raw: Int, bits: Int, label: String, repeats: Int = 3): IrSignal {
        val list = ArrayList<Int>(repeats * (bits * 2 + 2))
        repeat(repeats) {
            var frameUs = 0
            list.add(2400); frameUs += 2400
            list.add(600); frameUs += 600
            for (bit in 0 until bits) {
                val mark = if (((raw ushr bit) and 1) == 1) 1200 else 600
                list.add(mark); frameUs += mark
                if (bit < bits - 1) {
                    list.add(600); frameUs += 600
                }
            }
            val gap = (45000 - frameUs).coerceAtLeast(10000)
            list.add(gap)
        }
        return IrSignal(40000, list.toIntArray(), label)
    }

    /**
     * Philips RC5 (36 kHz, 14-bit Manchester bi-phase with auto-toggling toggle bit).
     * Emits 2 identical frames with the SAME toggle bit per press (official Philips spec).
     */
    fun rc5(address: Int, command: Int, forcedToggle: Boolean? = null): IrSignal {
        val toggle = forcedToggle ?: rc5Toggle.getAndSet(!rc5Toggle.get())
        val fieldBit = if ((command and 0x40) != 0) 0 else 1 // inverted S2 for extended RC5 commands >= 64
        val bits = IntArray(14)
        bits[0] = 1
        bits[1] = fieldBit
        bits[2] = if (toggle) 1 else 0
        for (i in 0 until 5) bits[3 + i] = (address ushr (4 - i)) and 1
        for (i in 0 until 6) bits[8 + i] = (command ushr (5 - i)) and 1

        val rawLevels = ArrayList<Pair<Boolean, Int>>(28)
        for (b in bits) {
            if (b == 1) {
                rawLevels.add(false to 889)
                rawLevels.add(true to 889)
            } else {
                rawLevels.add(true to 889)
                rawLevels.add(false to 889)
            }
        }
        val frame = mergeLevelsToPattern(rawLevels, trailingGapUs = 88900)
        val dual = IntArray(frame.size * 2)
        frame.copyInto(dual, 0)
        frame.copyInto(dual, frame.size)
        return IrSignal(36000, dual, "RC5")
    }

    /**
     * Philips RC6 Mode 0 (36 kHz, 2666/889 leader + start + 3 mode bits + double-width toggle + 16 bits).
     * Emits 2 identical frames with the SAME toggle bit per press (official Philips spec).
     */
    fun rc6(address: Int, command: Int, forcedToggle: Boolean? = null): IrSignal {
        val toggle = forcedToggle ?: rc6Toggle.getAndSet(!rc6Toggle.get())
        val t = 444
        val levels = ArrayList<Pair<Boolean, Int>>(64)
        // Leader: 6t mark, 2t space
        levels.add(true to 2666)
        levels.add(false to 889)
        // Start bit (1): mark(t), space(t)
        levels.add(true to t); levels.add(false to t)
        // Mode 000: 0 = space(t), mark(t)
        repeat(3) { levels.add(false to t); levels.add(true to t) }
        // Trailer / Toggle bit (double width 2t/2t)
        if (toggle) {
            levels.add(true to (2 * t)); levels.add(false to (2 * t))
        } else {
            levels.add(false to (2 * t)); levels.add(true to (2 * t))
        }
        // 8-bit address + 8-bit command MSB-first
        val payload = ((address and 0xFF) shl 8) or (command and 0xFF)
        for (bit in 15 downTo 0) {
            if (((payload ushr bit) and 1) == 1) {
                levels.add(true to t); levels.add(false to t)
            } else {
                levels.add(false to t); levels.add(true to t)
            }
        }
        val frame = mergeLevelsToPattern(levels, trailingGapUs = 60000)
        val dual = IntArray(frame.size * 2)
        frame.copyInto(dual, 0)
        frame.copyInto(dual, frame.size)
        return IrSignal(36000, dual, "RC6")
    }

    private fun mergeLevelsToPattern(levels: List<Pair<Boolean, Int>>, trailingGapUs: Int): IntArray {
        val merged = ArrayList<Pair<Boolean, Int>>()
        for ((isMark, duration) in levels) {
            if (merged.isEmpty()) {
                if (!isMark) continue // drop leading space so array starts with mark
                merged.add(true to duration)
            } else {
                val last = merged.last()
                if (last.first == isMark) {
                    merged[merged.lastIndex] = isMark to (last.second + duration)
                } else {
                    merged.add(isMark to duration)
                }
            }
        }
        // Ensure even length (mark/space pairs) ending in a clean trailing gap
        if (merged.isNotEmpty() && merged.last().first) {
            merged.add(false to trailingGapUs)
        } else if (merged.isNotEmpty()) {
            val last = merged.last()
            merged[merged.lastIndex] = false to maxOf(last.second, trailingGapUs)
        }
        return IntArray(merged.size) { merged[it].second }
    }

    /**
     * Panasonic / Kaseikyo 48-bit (36.7 kHz): OEM(0x02, 0x20), device, subdevice, function, XOR checksum.
     * Emits 2 frames separated by 74ms (official Panasonic remote spec).
     */
    fun panasonicKaseikyo(
        device: Int,
        subDevice: Int,
        function: Int,
        oem1: Int = 0x02,
        oem2: Int = 0x20
    ): IrSignal {
        val d = device and 0xFF
        val s = subDevice and 0xFF
        val f = function and 0xFF
        val checksum = (d xor s xor f) and 0xFF
        val bytes = intArrayOf(oem1 and 0xFF, oem2 and 0xFF, d, s, f, checksum)
        val out = IntArray((2 + 48 * 2 + 2) * 2)
        var idx = 0
        repeat(2) {
            out[idx++] = 3500
            out[idx++] = 1750
            for (byte in bytes) {
                for (bit in 0 until 8) {
                    out[idx++] = 435
                    out[idx++] = if (((byte ushr bit) and 1) == 1) 1305 else 435
                }
            }
            out[idx++] = 435
            out[idx++] = 74000
        }
        return IrSignal(36700, out, "PANASONIC_KASEIKYO")
    }

    /**
     * JVC 16-bit (38 kHz, 8400/4200 leader + 16-bit frame + headerless repeat frame).
     */
    fun jvc(address: Int, command: Int): IrSignal {
        val bits16 = ((command and 0xFF) shl 8) or (address and 0xFF)
        val list = ArrayList<Int>(72)
        list.add(8400)
        list.add(4200)
        repeat(2) { frame ->
            for (bit in 0 until 16) {
                list.add(525)
                list.add(if (((bits16 ushr bit) and 1) == 1) 1575 else 525)
            }
            list.add(525)
            list.add(if (frame == 0) 24000 else 45000)
        }
        return IrSignal(38000, list.toIntArray(), "JVC")
    }

    /**
     * Sharp 15-bit pulse distance (38 kHz, 5-bit addr + 8-bit cmd + 2-bit exp/check, plus 40ms inverted frame).
     */
    fun sharp15(address: Int, command: Int): IrSignal {
        val addr5 = address and 0x1F
        val cmd8 = command and 0xFF
        val frame1 = addr5 or (cmd8 shl 5) or (1 shl 13) or (0 shl 14)
        val frame2 = addr5 or ((cmd8.inv() and 0xFF) shl 5) or (0 shl 13) or (1 shl 14)
        val list = ArrayList<Int>(68)
        for ((idx, frame) in listOf(frame1, frame2).withIndex()) {
            for (bit in 0 until 15) {
                list.add(320)
                list.add(if (((frame ushr bit) and 1) == 1) 1680 else 680)
            }
            list.add(320)
            list.add(if (idx == 0) 40000 else 45000)
        }
        return IrSignal(38000, list.toIntArray(), "SHARP15")
    }

    /**
     * LG 28-bit MSB-first protocol (38 kHz, 8400/4200 leader, used by LG ACs and select LG gear).
     */
    fun lg28(value28: Long): IrSignal {
        val out = IntArray(2 + 28 * 2 + 2)
        var idx = 0
        out[idx++] = 8400
        out[idx++] = 4200
        for (bit in 27 downTo 0) {
            out[idx++] = 560
            out[idx++] = if (((value28 ushr bit) and 1L) == 1L) 1690 else 560
        }
        out[idx++] = 560
        out[idx] = 40000
        return IrSignal(38000, out, "LG28")
    }

    /**
     * Dish Network 16-bit protocol (57.6 kHz, 400/6100 leader, 400 mark, 1700/2800 space).
     */
    fun dish16(command6: Int, address10: Int = 0): IrSignal {
        val word = ((command6 and 0x3F) shl 10) or (address10 and 0x3FF)
        val list = ArrayList<Int>(72)
        repeat(2) {
            list.add(400)
            list.add(6100)
            for (bit in 15 downTo 0) {
                list.add(400)
                list.add(if (((word ushr bit) and 1) == 1) 1700 else 2800)
            }
            list.add(400)
            list.add(6100)
        }
        return IrSignal(57600, list.toIntArray(), "DISH")
    }

    /**
     * Canon RC-1 / RC-6 DSLR & Mirrorless IR Shutter (32.768 kHz).
     * Immediate shutter: 7330us gap; 2-second delay: 5360us gap.
     */
    fun canonRc(delay2s: Boolean = false): IrSignal {
        val gap = if (delay2s) 5360 else 7330
        return IrSignal(
            carrierHz = 32768,
            patternUs = intArrayOf(488, gap, 488, 10000),
            protocolName = if (delay2s) "CANON_RC6_2S" else "CANON_RC6"
        )
    }

    /**
     * Nikon ML-L3 DSLR & Mirrorless IR Shutter (38.4 kHz).
     */
    fun nikonMlL3(): IrSignal = IrSignal(
        carrierHz = 38400,
        patternUs = intArrayOf(
            2000, 27830, 390, 1580, 410, 3580, 400, 63200,
            2000, 27830, 390, 1580, 410, 3580, 400, 10000
        ),
        protocolName = "NIKON_ML_L3"
    )

    /**
     * Pentax DSLR/Mirrorless IR Shutter (38 kHz, 13ms leader + 7x 1ms pulses).
     */
    fun pentaxShutter(delay3s: Boolean = false): IrSignal {
        val pulses = if (delay3s) {
            intArrayOf(
                13000, 3000,
                1000, 1000, 1000, 1000, 1000, 1000,
                1000, 1000, 1000, 1000, 1000, 3000,
                1000, 10000
            )
        } else {
            intArrayOf(
                13000, 3000,
                1000, 1000, 1000, 1000, 1000, 1000,
                1000, 1000, 1000, 1000, 1000, 1000,
                1000, 10000
            )
        }
        return IrSignal(38000, pulses, if (delay3s) "PENTAX_3S" else "PENTAX_IR")
    }

    /**
     * Apple TV Aluminum IR remote (NEC extended 0x87EE with pair ID 0x10).
     */
    fun appleTv(command: Int, pairId: Int = 0x10): IrSignal {
        return necBytes(0xEE, 0x87, command and 0xFF, pairId and 0xFF, "APPLE_IR")
    }

    /**
     * Decodes a standard CCF Pronto Hex string ("0000 <freq> <oncePairs> <repeatPairs> <bursts...>").
     */
    fun decodeProntoHex(prontoHex: String): Result<IrSignal> {
        val tokens = prontoHex
            .trim()
            .split(Regex("[\\s,;]+"))
            .filter { it.isNotEmpty() }

        if (tokens.size < 6) {
            return Result.failure(IllegalArgumentException("Pronto Hex too short (need at least 6 16-bit hex words)."))
        }

        val words = IntArray(tokens.size) { i ->
            tokens[i].toIntOrNull(16)
                ?: return Result.failure(IllegalArgumentException("Invalid hex token '${tokens[i]}' at index $i."))
        }

        if (words[0] != 0x0000) {
            return Result.failure(
                IllegalArgumentException(
                    "Only raw learned Pronto Hex (format 0000) is supported; got ${tokens[0]}."
                )
            )
        }

        val freqWord = words[1]
        if (freqWord <= 0) {
            return Result.failure(IllegalArgumentException("Pronto Hex frequency word must be > 0."))
        }

        val carrierHz = (1_000_000.0 / (freqWord * 0.241246)).roundToInt().coerceIn(15000, 60000)
        val oncePairs = words[2]
        val repeatPairs = words[3]
        val expectedBurstWords = (oncePairs + repeatPairs) * 2

        val availableBurstWords = words.size - 4
        if (availableBurstWords < 2) {
            return Result.failure(IllegalArgumentException("Pronto Hex contains no burst pairs."))
        }

        val countToDecode = if (expectedBurstWords in 2..availableBurstWords) {
            expectedBurstWords
        } else {
            availableBurstWords - (availableBurstWords % 2)
        }

        val usPerCycle = 1_000_000.0 / carrierHz
        val pattern = IntArray(countToDecode) { i ->
            val cycles = words[4 + i].coerceAtLeast(1)
            (cycles * usPerCycle).roundToInt().coerceIn(20, 500_000)
        }

        return Result.success(IrSignal(carrierHz, pattern, "PRONTO_HEX"))
    }

    /**
     * Parses a user-entered raw microsecond pattern string (comma, space, or newline separated).
     */
    fun parseRawPattern(carrierHz: Int, rawPatternText: String): Result<IrSignal> {
        if (carrierHz !in 15000..60000) {
            return Result.failure(IllegalArgumentException("Carrier frequency must be between 15,000 Hz and 60,000 Hz."))
        }
        val tokens = rawPatternText
            .trim()
            .split(Regex("[\\s,;\\[\\]]+"))
            .filter { it.isNotEmpty() }
        if (tokens.size < 2) {
            return Result.failure(IllegalArgumentException("Enter at least 2 microsecond durations (mark, space)."))
        }
        val arr = IntArray(tokens.size) { i ->
            val v = tokens[i].toIntOrNull()
                ?: return Result.failure(IllegalArgumentException("Invalid duration '${tokens[i]}' at index $i."))
            if (v !in 20..500_000) {
                return Result.failure(IllegalArgumentException("Duration $v us out of safe range (20..500000 us)."))
            }
            v
        }
        return Result.success(IrSignal(carrierHz, arr, "RAW"))
    }

    /**
     * iRobot Roomba IR protocol (38 kHz, 8-bit command: 3000us mark / 1000us space for '1', 1000/3000 for '0').
     */
    fun roomba(command8: Int): IrSignal {
        val list = ArrayList<Int>(56)
        repeat(3) {
            for (bit in 7 downTo 0) {
                if (((command8 ushr bit) and 1) == 1) {
                    list.add(3000); list.add(1000)
                } else {
                    list.add(1000); list.add(3000)
                }
            }
            list.add(1000); list.add(18000)
        }
        return IrSignal(38000, list.toIntArray(), "ROOMBA")
    }

    /**
     * RCA / TCL 24-bit protocol (38 kHz, 4000/4000 leader, 4-bit addr + 8-bit cmd + ~addr + ~cmd, LSB-first).
     * Emits 2 frames matching official TCL Android/Google TV & RCA remotes (verified from Flipper firmware).
     */
    fun rca(address4: Int, command8: Int): IrSignal {
        val a = address4 and 0x0F
        val c = command8 and 0xFF
        val na = a.inv() and 0x0F
        val nc = c.inv() and 0xFF
        val data = a or (c shl 4) or (na shl 12) or (nc shl 16)
        val out = IntArray((2 + 24 * 2 + 2) * 2)
        var idx = 0
        repeat(2) {
            out[idx++] = 4000
            out[idx++] = 4000
            for (bit in 0 until 24) {
                out[idx++] = 500
                out[idx++] = if (((data ushr bit) and 1) == 1) 2000 else 1000
            }
            out[idx++] = 500
            out[idx++] = 8000
        }
        return IrSignal(38000, out, "RCA")
    }

    /**
     * Universal 12-bit Pulse-Width Fan protocol (38 kHz, no leader, 1260/420='1', 420/1260='0', 3 frames).
     * Used by the majority of Egypt/global Stand Fans, Wall Fans, Tower Fans, and Air Coolers.
     */
    fun fan12Bit(code12: Int, unitUs: Int = 420): IrSignal {
        val longUs = unitUs * 3
        val gapUs = (unitUs * 17).coerceIn(5000, 12000)
        val list = ArrayList<Int>(3 * 24)
        repeat(3) {
            for (bit in 11 downTo 0) {
                if (((code12 ushr bit) and 1) == 1) {
                    list.add(longUs); list.add(unitUs)
                } else {
                    list.add(unitUs); list.add(longUs)
                }
            }
            list[list.lastIndex] = gapUs
        }
        return IrSignal(38000, list.toIntArray(), "FAN_12BIT")
    }

    /**
     * Panasonic Old (22-bit: 5-bit device + 6-bit command + inverted 5-bit device + inverted 6-bit command, 57.6kHz).
     */
    fun panasonicOld(device: Int, command: Int): IrSignal {
        val d = device and 0x1F
        val c = command and 0x3F
        val bits22 = d or (c shl 5) or ((d.inv() and 0x1F) shl 11) or ((c.inv() and 0x3F) shl 16)
        val list = ArrayList<Int>(2 * (2 + 22 * 2 + 2))
        repeat(2) {
            list.add(3333); list.add(3333)
            for (bit in 0 until 22) {
                list.add(833)
                list.add(if (((bits22 ushr bit) and 1) == 1) 2500 else 833)
            }
            list.add(833); list.add(36000)
        }
        return IrSignal(57600, list.toIntArray(), "PANASONIC_OLD")
    }

    /**
     * Proton / Classic 16-bit protocol (38 kHz: 8000/4000 header + 8-bit dev + 500/4000 split + 8-bit cmd).
     */
    fun proton(device: Int, command: Int): IrSignal {
        val d = device and 0xFF
        val c = command and 0xFF
        val list = ArrayList<Int>(2 * (2 + 16 * 2 + 4))
        repeat(2) {
            list.add(8000); list.add(4000)
            for (bit in 0 until 8) {
                list.add(500)
                list.add(if (((d ushr bit) and 1) == 1) 1500 else 500)
            }
            list.add(500); list.add(4000)
            for (bit in 0 until 8) {
                list.add(500)
                list.add(if (((c ushr bit) and 1) == 1) 1500 else 500)
            }
            list.add(500); list.add(25000)
        }
        return IrSignal(38000, list.toIntArray(), "PROTON")
    }

    /**
     * Flipper-style 16-bit address + 16-bit command NECext (LSB-first per byte, 38 kHz + repeat burst).
     */
    fun necExt16(address16: Int, command16: Int): IrSignal {
        return necBytes(
            address16 and 0xFF,
            (address16 ushr 8) and 0xFF,
            command16 and 0xFF,
            (command16 ushr 8) and 0xFF,
            "NECext"
        )
    }

    /**
     * 42-bit NEC / Aiwa protocol (38 kHz, 13-bit addr + ~13-bit addr + 8-bit cmd + ~8-bit cmd).
     */
    fun nec42(address13: Int, command8: Int): IrSignal {
        val a = address13 and 0x1FFF
        val na = a.inv() and 0x1FFF
        val c = command8 and 0xFF
        val nc = c.inv() and 0xFF
        val bits42 = a.toLong() or
            (na.toLong() shl 13) or
            (c.toLong() shl 26) or
            (nc.toLong() shl 34)
        return nec42Raw(bits42, "NEC42")
    }

    /**
     * 42-bit Extended NEC (26-bit addr + 16-bit cmd, LSB-first).
     */
    fun nec42Ext(address26: Int, command16: Int): IrSignal {
        val bits42 = (address26.toLong() and 0x3FFFFFFL) or ((command16.toLong() and 0xFFFFL) shl 26)
        return nec42Raw(bits42, "NEC42ext")
    }

    private fun nec42Raw(bits42: Long, label: String): IrSignal {
        val out = IntArray(2 + 42 * 2 + 2 + 4)
        var idx = 0
        out[idx++] = 9000
        out[idx++] = 4500
        for (bit in 0 until 42) {
            out[idx++] = 562
            out[idx++] = if (((bits42 ushr bit) and 1L) == 1L) 1687 else 562
        }
        out[idx++] = 562
        out[idx++] = 40500
        out[idx++] = 9000
        out[idx++] = 2250
        out[idx++] = 562
        out[idx] = 40000
        return IrSignal(38000, out, label)
    }

    /**
     * Kaseikyo 48-bit from exact 6 bytes (36.7 kHz, 2 frames matching Flipper-IRDB bit-for-bit).
     */
    fun kaseikyo48(bytes6: IntArray): IrSignal {
        val out = IntArray((2 + 48 * 2 + 2) * 2)
        var idx = 0
        repeat(2) {
            out[idx++] = 3500
            out[idx++] = 1750
            for (bIdx in 0 until 6) {
                val byte = bytes6.getOrElse(bIdx) { 0 } and 0xFF
                for (bit in 0 until 8) {
                    out[idx++] = 435
                    out[idx++] = if (((byte ushr bit) and 1) == 1) 1305 else 435
                }
            }
            out[idx++] = 435
            out[idx++] = 74000
        }
        return IrSignal(36700, out, "KASEIKYO")
    }

    /**
     * Pioneer 32-bit protocol (40 kHz, 8500/4225 leader, 528/528='0', 528/1584='1', 2 frames).
     */
    fun pioneer(address: Int, command: Int): IrSignal {
        val a = address and 0xFF
        val c = command and 0xFF
        val bytes = intArrayOf(a, a.inv() and 0xFF, c, c.inv() and 0xFF)
        val out = IntArray((2 + 32 * 2 + 2) * 2)
        var idx = 0
        repeat(2) {
            out[idx++] = 8500
            out[idx++] = 4225
            for (byte in bytes) {
                for (bit in 0 until 8) {
                    out[idx++] = 528
                    out[idx++] = if (((byte ushr bit) and 1) == 1) 1584 else 528
                }
            }
            out[idx++] = 528
            out[idx++] = 26000
        }
        return IrSignal(40000, out, "PIONEER")
    }

    /**
     * Mitsubishi 16-bit protocol (38 kHz, no leader, 8-bit addr + 8-bit cmd LSB-first, 3 frames).
     */
    fun mitsubishi16(address: Int, command: Int): IrSignal {
        val word = (address and 0xFF) or ((command and 0xFF) shl 8)
        val out = IntArray((16 * 2 + 2) * 3)
        var idx = 0
        repeat(3) {
            for (bit in 0 until 16) {
                out[idx++] = 300
                out[idx++] = if (((word ushr bit) and 1) == 1) 2100 else 900
            }
            out[idx++] = 300
            out[idx++] = 28000
        }
        return IrSignal(38000, out, "MITSUBISHI")
    }

    /**
     * Fast zero-regex decoder for compact signal specs stored in assets/irdb/cat_*.json.gz:
     *   - Parsed: "p:<proto>:<arg1Hex>[:<arg2Hex>]"
     *   - Raw:    "r:<freqHz>:<p0>,<p1>,..."
     */
    fun decodeCompactSignal(spec: String): IrSignal? {
        if (spec.length < 4) return null
        return try {
            when {
                spec.startsWith("p:") -> {
                    val parts = spec.split(':')
                    if (parts.size < 3) return null
                    when (parts[1]) {
                        "nec" -> nec(parts[2].toInt(16), parts.getOrNull(3)?.toInt(16) ?: 0)
                        "necext" -> necExt16(parts[2].toInt(16), parts.getOrNull(3)?.toInt(16) ?: 0)
                        "nec42" -> nec42(parts[2].toInt(16), parts.getOrNull(3)?.toInt(16) ?: 0)
                        "nec42ext" -> nec42Ext(parts[2].toInt(16), parts.getOrNull(3)?.toInt(16) ?: 0)
                        "samsung" -> {
                            val a16 = parts[2].toInt(16)
                            samsung32((a16 ushr 8) and 0xFF, a16 and 0xFF, parts.getOrNull(3)?.toInt(16) ?: 0)
                        }
                        "sirc12" -> sonySirc12(parts[2].toInt(16), parts.getOrNull(3)?.toInt(16) ?: 0)
                        "sirc15" -> sonySirc15(parts[2].toInt(16), parts.getOrNull(3)?.toInt(16) ?: 0)
                        "sirc20" -> {
                            val a13 = parts[2].toInt(16)
                            sonySirc20(a13 and 0x1F, (a13 ushr 5) and 0xFF, parts.getOrNull(3)?.toInt(16) ?: 0)
                        }
                        "rc5", "rc5x" -> rc5(parts[2].toInt(16), parts.getOrNull(3)?.toInt(16) ?: 0)
                        "rc6" -> rc6(parts[2].toInt(16), parts.getOrNull(3)?.toInt(16) ?: 0)
                        "kaseikyo48" -> {
                            val hex = parts[2]
                            if (hex.length < 12) return null
                            val b = IntArray(6) { i -> hex.substring(i * 2, i * 2 + 2).toInt(16) }
                            kaseikyo48(b)
                        }
                        "jvc" -> jvc(parts[2].toInt(16), parts.getOrNull(3)?.toInt(16) ?: 0)
                        "rca" -> rca(parts[2].toInt(16), parts.getOrNull(3)?.toInt(16) ?: 0)
                        "pioneer" -> pioneer(parts[2].toInt(16), parts.getOrNull(3)?.toInt(16) ?: 0)
                        "sharp" -> sharp15(parts[2].toInt(16), parts.getOrNull(3)?.toInt(16) ?: 0)
                        "dish" -> dish16(parts.getOrNull(3)?.toInt(16) ?: 0, parts[2].toInt(16))
                        "mitsubishi" -> mitsubishi16(parts[2].toInt(16), parts.getOrNull(3)?.toInt(16) ?: 0)
                        "panold" -> panasonicOld(parts[2].toInt(16), parts.getOrNull(3)?.toInt(16) ?: 0)
                        "proton" -> proton(parts[2].toInt(16), parts.getOrNull(3)?.toInt(16) ?: 0)
                        "fan12" -> fan12Bit(parts[2].toInt(16), 420)
                        "fan12b" -> fan12Bit(parts[2].toInt(16), 560)
                        "fan12s" -> fan12Bit(parts[2].toInt(16), 320)
                        else -> null
                    }
                }
                spec.startsWith("r:") -> {
                    val firstColon = 1
                    val secondColon = spec.indexOf(':', startIndex = 2)
                    if (secondColon < 0) return null
                    val freq = spec.substring(firstColon + 1, secondColon).toInt().coerceIn(20000, 60000)
                    val csv = spec.substring(secondColon + 1)
                    if (csv.isEmpty()) return null
                    val rawTokens = csv.split(',')
                    val len = if (rawTokens.size % 2 == 0) rawTokens.size else rawTokens.size + 1
                    val arr = IntArray(len) { i ->
                        if (i < rawTokens.size) rawTokens[i].toInt().coerceIn(50, 150_000) else 40000
                    }
                    IrSignal(freq, arr, "RAW_IRDB")
                }
                else -> null
            }
        } catch (_: Throwable) {
            null
        }
    }

    /**
     * Dynamic Protocol Synthesizer: lets Gemini MCP or Raw IR Lab forge ANY protocol frame on the fly
     * for completely unlisted hardware (25 protocols).
     */
    fun synthesize(
        protocol: String,
        address: Int = 0,
        subAddress: Int = 0,
        command: Int = 0,
        hexValue: Long? = null
    ): Result<IrSignal> {
        return when (protocol.trim().lowercase()) {
            "nec" -> Result.success(if (hexValue != null) necMsb32(hexValue) else nec(address, command))
            "necx", "nec_ext", "necext" -> Result.success(if (hexValue != null) necMsb32(hexValue, "NECx") else necExt(address, subAddress, command))
            "nec42", "aiwa" -> Result.success(nec42(address, command))
            "samsung", "samsung32" -> Result.success(if (hexValue != null) samsungMsb32(hexValue) else samsung32(address, subAddress, command))
            "sony", "sony12", "sirc12" -> Result.success(if (hexValue != null) sonyMsb(hexValue, 12) else sonySirc12(address, command))
            "sony15", "sirc15" -> Result.success(if (hexValue != null) sonyMsb(hexValue, 15) else sonySirc15(address, command))
            "sony20", "sirc20" -> Result.success(if (hexValue != null) sonyMsb(hexValue, 20) else sonySirc20(address, subAddress, command))
            "rc5", "rc5x" -> Result.success(rc5(address, command))
            "rc6", "mce" -> Result.success(rc6(address, command))
            "rca", "tcl_rca" -> Result.success(rca(address, command))
            "panasonic", "kaseikyo" -> Result.success(panasonicKaseikyo(address, subAddress, command))
            "pioneer" -> Result.success(pioneer(address, command))
            "mitsubishi" -> Result.success(mitsubishi16(address, command))
            "panold", "panasonic_old" -> Result.success(panasonicOld(address, command))
            "proton" -> Result.success(proton(address, command))
            "jvc" -> Result.success(jvc(address, command))
            "sharp", "sharp15", "denon" -> Result.success(sharp15(address, command))
            "lg28" -> Result.success(lg28(hexValue ?: (((address and 0xFFFF).toLong() shl 12) or (command and 0xFFF).toLong())))
            "dish" -> Result.success(dish16(command, address))
            "canon", "canon_rc6" -> Result.success(canonRc(delay2s = command != 0))
            "nikon", "nikon_mll3" -> Result.success(nikonMlL3())
            "pentax" -> Result.success(pentaxShutter(delay3s = command != 0))
            "apple", "apple_tv" -> Result.success(appleTv(command))
            "roomba" -> Result.success(roomba(command))
            "fan12", "fan_12bit" -> Result.success(fan12Bit(hexValue?.toInt() ?: command, 420))
            "fan12b" -> Result.success(fan12Bit(hexValue?.toInt() ?: command, 560))
            "fan12s" -> Result.success(fan12Bit(hexValue?.toInt() ?: command, 320))
            else -> Result.failure(
                IllegalArgumentException(
                    "Unsupported protocol '$protocol'. Supported: nec, necx, nec42, samsung32, sony12, sony15, sony20, rc5, rc5x, rc6, rca, panasonic, panold, proton, pioneer, mitsubishi, jvc, sharp15, lg28, dish, canon, nikon, pentax, apple, roomba, fan12, fan12b, fan12s."
                )
            )
        }
    }

    /**
     * Convenience helper verifying bit-reversal consistency for NEC standard vs MSB32.
     */
    internal fun necStandardToMsb32(address: Int, command: Int): Long {
        val a = bitReverse8(address)
        val na = bitReverse8(address.inv())
        val c = bitReverse8(command)
        val nc = bitReverse8(command.inv())
        return (a.toLong() shl 24) or (na.toLong() shl 16) or (c.toLong() shl 8) or nc.toLong()
    }
}
