package com.jarvis.controlir

import com.jarvis.controlir.ir.AcFanSpeed
import com.jarvis.controlir.ir.AcMode
import com.jarvis.controlir.ir.AcState
import com.jarvis.controlir.ir.HvacEncoders
import com.jarvis.controlir.ir.HvacProtocol
import com.jarvis.controlir.ir.IrCatalog
import com.jarvis.controlir.ir.IrCategory
import com.jarvis.controlir.ir.IrProtocols
import com.jarvis.controlir.update.SelfUpdater
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class IrEngineUnitTest {

    @Test
    fun necStandardMatchesMsb32ForLgTvPower() {
        // LG TV Power is standard NEC address 0x04, command 0x08 -> MSB32 0x20DF10EF
        assertEquals(0x20DF10EFL, IrProtocols.necStandardToMsb32(0x04, 0x08))
        val std = IrProtocols.nec(0x04, 0x08)
        val msb = IrProtocols.necMsb32(0x20DF10EFL)
        assertEquals(38000, std.carrierHz)
        assertArrayEquals(std.patternUs, msb.patternUs)
    }

    @Test
    fun samsung32Uses4500LeaderAndMatchesMsb32() {
        val a = IrProtocols.samsung32(0x07, 0x07, 0x02)
        val b = IrProtocols.samsungMsb32(0xE0E040BFL)
        assertEquals(38000, a.carrierHz)
        assertEquals(4500, a.patternUs[0])
        assertEquals(4500, a.patternUs[1])
        assertArrayEquals(a.patternUs, b.patternUs)
    }

    @Test
    fun cameraProtocolsHaveAuthenticCarriersAndTimings() {
        val canonNow = IrProtocols.canonRc(delay2s = false)
        val canon2s = IrProtocols.canonRc(delay2s = true)
        assertEquals(32768, canonNow.carrierHz)
        assertEquals(7330, canonNow.patternUs[1])
        assertEquals(5360, canon2s.patternUs[1])

        val nikon = IrProtocols.nikonMlL3()
        assertEquals(38400, nikon.carrierHz)
        assertEquals(2000, nikon.patternUs[0])
        assertEquals(27830, nikon.patternUs[1])

        val sonyDslr = IrProtocols.sonyMsb(0xB4B8FL, 20)
        assertEquals(40000, sonyDslr.carrierHz)
        assertEquals(2400, sonyDslr.patternUs[0])
        assertTrue(sonyDslr.patternUs.size > 100)
    }

    @Test
    fun rc5AndRc6AlternateToggleBit() {
        val r5a = IrProtocols.rc5(0, 0x0C, forcedToggle = false)
        val r5b = IrProtocols.rc5(0, 0x0C, forcedToggle = true)
        assertEquals(36000, r5a.carrierHz)
        assertTrue(!r5a.patternUs.contentEquals(r5b.patternUs))

        val r6a = IrProtocols.rc6(0, 0x0C, forcedToggle = false)
        val r6b = IrProtocols.rc6(0, 0x0C, forcedToggle = true)
        assertEquals(36000, r6a.carrierHz)
        assertTrue(!r6a.patternUs.contentEquals(r6b.patternUs))
    }

    @Test
    fun prontoHexDecodesCarrierAndPulsesAccurately() {
        // 0x006D => ~38.028 kHz
        val res = IrProtocols.decodeProntoHex("0000 006D 0000 0002 0013 011F 0013 0180")
        assertTrue(res.isSuccess)
        val sig = res.getOrThrow()
        assertTrue(sig.carrierHz in 37800..38300)
        assertEquals(4, sig.patternUs.size)
        assertTrue(sig.patternUs.all { it > 0 })

        val bad = IrProtocols.decodeProntoHex("0100 006D 0000 0002 0013 011F")
        assertTrue(bad.isFailure)
    }

    @Test
    fun allTenStatefulHvacEncodersProduceValidFrames() {
        val states = listOf(
            AcState(power = true, tempC = 16, mode = AcMode.COOL, fan = AcFanSpeed.HIGH, swing = true),
            AcState(power = true, tempC = 24, mode = AcMode.AUTO, fan = AcFanSpeed.AUTO, swing = false),
            AcState(power = true, tempC = 30, mode = AcMode.HEAT, fan = AcFanSpeed.LOW, swing = true),
            AcState(power = false, tempC = 22, mode = AcMode.DRY, fan = AcFanSpeed.MED, swing = false)
        )
        for (proto in HvacProtocol.entries) {
            for (st in states) {
                val sig = HvacEncoders.encode(proto, st)
                assertEquals("Carrier must be 38kHz for $proto", 38000, sig.carrierHz)
                assertTrue("$proto pattern length must be even and >= 40", sig.patternUs.size >= 40 && sig.patternUs.size % 2 == 0)
                assertTrue("$proto durations must be positive", sig.patternUs.all { it >= 200 })
            }
        }
    }

    @Test
    fun catalogPrioritizesEgyptBrandsAndEveryButtonEncodesCleanly() {
        val tvBrands = IrCatalog.brandsForCategory(IrCategory.TV)
        assertEquals(listOf("LG", "Samsung", "Tornado", "Fresh", "Sharp", "Unionaire"), tvBrands.take(6))

        val acBrands = IrCatalog.brandsForCategory(IrCategory.AC)
        assertEquals(listOf("Carrier", "Fresh", "Sharp", "Tornado", "Unionaire", "Midea"), acBrands.take(6))

        val camBrands = IrCatalog.brandsForCategory(IrCategory.CAMERA)
        assertEquals(listOf("Canon", "Nikon", "Sony"), camBrands.take(3))

        val rcvBrands = IrCatalog.brandsForCategory(IrCategory.RECEIVER)
        assertEquals(listOf("beIN", "Humax", "Starsat", "Qmax", "Tiger", "Trumann"), rcvBrands.take(6))

        assertTrue("Catalog should have >= 170 codesets", IrCatalog.allCodesets.size >= 170)
        assertTrue("CCTV category must have >= 10 profiles", IrCatalog.codesetsForCategory(IrCategory.CCTV).size >= 10)
        assertTrue("Camera category must have >= 13 profiles", IrCatalog.codesetsForCategory(IrCategory.CAMERA).size >= 13)
        assertTrue("Appliance category must have >= 8 profiles", IrCatalog.codesetsForCategory(IrCategory.APPLIANCE).size >= 8)
        assertTrue("Mega sweep must cover >= 190 profiles", IrCatalog.megaSweepAllCodesets(includeDeepScan = true).size >= 190)

        for (cs in IrCatalog.allCodesets + IrCatalog.deepScanUniversalCodesets) {
            val buttons = cs.availableButtons()
            assertTrue("${cs.id} must have buttons", buttons.isNotEmpty())
            for (btn in buttons) {
                val sig = cs.encodeButton(btn)
                assertNotNull("Failed to encode $btn on ${cs.id}", sig)
                assertTrue("Carrier in range for ${cs.id}:$btn", sig!!.carrierHz in 25000..60000)
                assertTrue("Pattern valid for ${cs.id}:$btn", sig.patternUs.size >= 4 && sig.patternUs.all { it >= 20 })
            }
        }
    }

    @Test
    fun protocolForgeSynthesizesAllSupportedProtocols() {
        val cases = listOf(
            "nec" to 0x20DF10EFL,
            "necx" to 0x00BF0DF2L,
            "nec42" to null,
            "samsung32" to 0xE0E040BFL,
            "sony12" to null,
            "sony20" to 0xB4B8FL,
            "rc5" to null,
            "rc5x" to null,
            "rc6" to null,
            "rca" to null,
            "panasonic" to null,
            "pioneer" to null,
            "mitsubishi" to null,
            "jvc" to null,
            "sharp15" to null,
            "lg28" to 0x88C0051L,
            "dish" to null,
            "canon" to null,
            "nikon" to null,
            "pentax" to null,
            "apple" to null,
            "roomba" to null,
            "fan12" to 0xD81L
        )
        for ((proto, hex) in cases) {
            val res = IrProtocols.synthesize(proto, address = 0x04, subAddress = 0x00, command = 0x08, hexValue = hex)
            assertTrue("Protocol forge failed for $proto", res.isSuccess)
            val sig = res.getOrThrow()
            assertTrue("Carrier valid for $proto", sig.carrierHz in 20000..60000)
            assertTrue("Pattern valid for $proto", sig.patternUs.size >= 4)
        }
    }

    @Test
    fun offlineAssetDatabaseLoadsAll10000RemotesAndWhiteWhaleFan() {
        val totalCodesets = IrCatalog.totalCodesetCount()
        assertTrue("Expected >= 10000 total codesets, got $totalCodesets", totalCodesets >= 10000)
        assertTrue("Expected >= 1700 total brands, got ${IrCatalog.totalBrandCount()}", IrCatalog.totalBrandCount() >= 1700)
        assertTrue("Expected >= 6800 unique sweep signals, got ${IrCatalog.totalUniqueSweepCount()}", IrCatalog.totalUniqueSweepCount() >= 6800)

        // Verify ALL 15 non-raw categories have ZERO empty brand lists and >= 20 real hardware codesets!
        for (cat in IrCategory.entries) {
            if (cat == IrCategory.RAW) continue
            val count = IrCatalog.codesetCountForCategory(cat)
            val brands = IrCatalog.brandsForCategory(cat)
            assertTrue("Category ${cat.id} must have >= 15 brands (ZERO empty slots!), got ${brands.size}", brands.size >= 15)
            assertTrue("Category ${cat.id} must have >= 20 real codesets, got $count", count >= 20)
        }

        // Verify White Whale Fan is #1 in Fan brands AND resolves to >= 80 real hardware OEM profiles!
        val fanBrands = IrCatalog.brandsForCategory(IrCategory.FAN)
        assertEquals("White Whale must be #1 in Fan brands for instant access!", "White Whale", fanBrands.first())
        val wwCodesets = IrCatalog.findCodesets(IrCategory.FAN, "White Whale")
        assertTrue("White Whale Fan must have >= 80 real hardware OEM profiles, got ${wwCodesets.size}", wwCodesets.size >= 80)
        for (cs in wwCodesets.take(40)) {
            val pwr = cs.encodeButton("POWER")
            assertNotNull("White Whale profile ${cs.id} must encode POWER", pwr)
            assertTrue("Carrier in Oppo hardware range 20-60kHz", pwr!!.carrierHz in 20000..60000)
            assertTrue("Pattern valid & even length", pwr.patternUs.size >= 4 && pwr.patternUs.size % 2 == 0)
        }

        // Verify global search finds White Whale across multiple categories
        val globalHits = IrCatalog.searchBrandsAcrossAllCategories("White Whale")
        assertTrue("Global search must find White Whale in Fan, AC, TV, Heater, etc.", globalHits.size >= 4)

        // Verify Mega-Sweep EVERYTHING covers >= 6800 unique real hardware signals
        val mega = IrCatalog.megaSweepAllCodesets(includeDeepScan = true)
        assertTrue("Mega-Sweep must cover >= 6800 unique signals, got ${mega.size}", mega.size >= 6800)
    }

    @Test
    fun fanSweepHasStrictIsolationAndZeroTvPowerCollisions() {
        val fanCodesets = IrCatalog.sweepCodesetsForCategory(IrCategory.FAN, includeDeepScan = true)
        assertTrue("Fan sweep must have >= 200 real unique profiles, got ${fanCodesets.size}", fanCodesets.size >= 200)
        assertTrue("Fan sweep must NEVER include TV deep scan codesets", fanCodesets.all { it.category == IrCategory.FAN && !it.id.startsWith("deep_nec_") })

        val tvPowerPatterns = IrCatalog.sweepCodesetsForCategory(IrCategory.TV, includeDeepScan = true)
            .mapNotNull { it.encodeButton("POWER")?.patternUs?.toList() }
            .toSet()

        for (fan in fanCodesets) {
            val fanPwr = fan.encodeButton("POWER")
            assertNotNull("Fan ${fan.id} must encode POWER", fanPwr)
            assertTrue(
                "Fan ${fan.id} (${fan.brand}) POWER waveform must NOT collide with any TV POWER code!",
                fanPwr!!.patternUs.toList() !in tvPowerPatterns
            )
        }
    }

    @Test
    fun multiFrameSpecsEnsureReliablePowerOffTransmission() {
        // NEC sends 32-bit frame (68) + NEC repeat burst (4) = 72
        assertEquals(72, IrProtocols.nec(0x04, 0x08).patternUs.size)
        // Samsung32 sends 2 identical frames (68 * 2 = 136)
        assertEquals(136, IrProtocols.samsung32(0x07, 0x07, 0x02).patternUs.size)
        // RCA TCL TV sends 2 identical 24-bit frames at 38kHz
        val tclRca = IrProtocols.rca(0x0F, 0x54)
        assertEquals(38000, tclRca.carrierHz)
        assertEquals(104, tclRca.patternUs.size)
        // Compact signal decoder round-trip checks (incl. new v2.1.0 protocols!)
        assertNotNull(IrProtocols.decodeCompactSignal("p:nec:04:08"))
        assertNotNull(IrProtocols.decodeCompactSignal("p:necext:0707:02FD"))
        assertNotNull(IrProtocols.decodeCompactSignal("p:nec42:1234:56"))
        assertNotNull(IrProtocols.decodeCompactSignal("p:kaseikyo48:022080003DBD"))
        assertNotNull(IrProtocols.decodeCompactSignal("p:pioneer:A5:1C"))
        assertNotNull(IrProtocols.decodeCompactSignal("p:mitsubishi:23:14"))
        assertNotNull(IrProtocols.decodeCompactSignal("p:panold:05:12"))
        assertNotNull(IrProtocols.decodeCompactSignal("p:proton:08:0C"))
        assertNotNull(IrProtocols.decodeCompactSignal("p:fan12:D81"))
        assertNotNull(IrProtocols.decodeCompactSignal("p:fan12b:D81"))
        assertNotNull(IrProtocols.decodeCompactSignal("p:fan12s:D81"))
        assertNotNull(IrProtocols.decodeCompactSignal("r:38000:1260,420,1260,420,420,1260,420,7200"))
    }

    @Test
    fun semverComparisonWorksForSelfUpdater() {
        assertTrue(SelfUpdater.semverScore("2.1.0") > SelfUpdater.semverScore("2.0.0"))
        assertTrue(SelfUpdater.semverScore("2.0.0") > SelfUpdater.semverScore("1.2.0"))
        assertTrue(SelfUpdater.semverScore("1.2.0") > SelfUpdater.semverScore("1.1.0"))
        assertTrue(SelfUpdater.semverScore("1.1.0") > SelfUpdater.semverScore("1.0.0"))
    }
}
