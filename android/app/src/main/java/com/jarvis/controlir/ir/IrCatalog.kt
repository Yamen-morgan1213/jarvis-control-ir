package com.jarvis.controlir.ir

import org.json.JSONArray
import org.json.JSONObject

/**
 * Comprehensive offline-first, real-protocol IR codeset catalog covering ALL 10 categories
 * with Egypt/MENA's most common brands prioritized first in every category.
 */
object IrCatalog {

    val allCodesets: List<IrCodeset> by lazy {
        buildList {
            addAll(buildTvCodesets())
            addAll(buildAcCodesets())
            addAll(buildCameraCodesets())
            addAll(buildFanCodesets())
            addAll(buildProjectorCodesets())
            addAll(buildReceiverCodesets())
            addAll(buildAudioCodesets())
            addAll(buildLedCodesets())
            addAll(buildMediaCodesets())
        }.sortedWith(compareBy<IrCodeset> { it.category.ordinal }.thenBy { it.egyptPriority })
    }

    fun findCodesetById(id: String): IrCodeset? =
        allCodesets.firstOrNull { it.id.equals(id, ignoreCase = true) }

    fun codesetsForCategory(category: IrCategory): List<IrCodeset> =
        allCodesets.filter { it.category == category }.sortedBy { it.egyptPriority }

    fun brandsForCategory(category: IrCategory): List<String> =
        codesetsForCategory(category).map { it.brand }.distinct()

    fun findCodesets(category: IrCategory, brandQuery: String): List<IrCodeset> {
        val q = brandQuery.trim().lowercase()
        val inCat = codesetsForCategory(category)
        val exact = inCat.filter { it.brand.lowercase() == q }
        if (exact.isNotEmpty()) return exact
        return inCat.filter {
            it.brand.lowercase().contains(q) || q.contains(it.brand.lowercase())
        }
    }

    fun buildCatalogJson(categoryFilter: String?, query: String?): JSONObject {
        val cat = IrCategory.fromId(categoryFilter)
        val q = query?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
        val cats = if (cat != null) listOf(cat) else IrCategory.entries

        val arr = JSONArray()
        for (c in cats) {
            if (c == IrCategory.RAW) {
                if (q == null || "raw".contains(q) || "pronto".contains(q) || "custom".contains(q)) {
                    arr.put(JSONObject().apply {
                        put("category", c.id)
                        put("label", c.displayName)
                        put("codesetCount", 0)
                        put("brands", JSONArray(listOf("Custom Raw IR (Carrier Hz + Pattern / Pronto Hex)")))
                    })
                }
                continue
            }
            val list = codesetsForCategory(c).let { cs ->
                if (q == null) cs
                else cs.filter {
                    it.brand.lowercase().contains(q) ||
                        it.protocolLabel.lowercase().contains(q) ||
                        c.id.contains(q)
                }
            }
            if (q != null && list.isEmpty()) continue

            val grouped = list.groupBy { it.brand }
            val brandsJson = JSONArray()
            for ((brand, variants) in grouped) {
                brandsJson.put(JSONObject().apply {
                    put("brand", brand)
                    put("codesetCount", variants.size)
                    put("protocols", JSONArray(variants.map { it.protocolLabel }.distinct()))
                    put("sampleButtons", JSONArray(variants.first().availableButtons().take(24)))
                })
            }
            arr.put(JSONObject().apply {
                put("category", c.id)
                put("label", c.displayName)
                put("codesetCount", list.size)
                put("brands", brandsJson)
            })
        }

        return JSONObject().apply {
            put("source", "phone_offline_catalog")
            put("totalCodesets", allCodesets.size)
            put("categories", arr)
        }
    }

    // =========================================================================
    // 1. TV CODESETS (Egypt/MENA Priority Order: LG, Samsung, Tornado, Fresh,
    //    Sharp, Unionaire, TCL, Toshiba, Sony, Hisense, Xiaomi, Philips, Ata, Jac...)
    // =========================================================================
    private fun buildTvCodesets(): List<IrCodeset> = listOf(
        // LG TV (Primary NEC 0x20DF / addr 0x04 — full 38-key WebOS & LED control)
        IrCodeset(
            id = "tv_lg_nec_1",
            category = IrCategory.TV,
            brand = "LG",
            variantLabel = "LG Standard & WebOS",
            protocolLabel = "NEC 38kHz",
            egyptPriority = 1,
            buttonEncoders = necMsbMap(
                "POWER" to 0x20DF10EF,
                "MUTE" to 0x20DF906F,
                "VOL_UP" to 0x20DF40BF,
                "VOL_DOWN" to 0x20DFC03F,
                "CH_UP" to 0x20DF00FF,
                "CH_DOWN" to 0x20DF807F,
                "INPUT" to 0x20DFD02F,
                "HDMI_1" to 0x20DF738C,
                "HDMI_2" to 0x20DF33CC,
                "HDMI_3" to 0x20DF9768,
                "HOME" to 0x20DF3EC1,
                "MENU" to 0x20DFC23D,
                "SETTINGS" to 0x20DFC23D,
                "BACK" to 0x20DF14EB,
                "EXIT" to 0x20DFDA25,
                "UP" to 0x20DF02FD,
                "DOWN" to 0x20DF827D,
                "LEFT" to 0x20DFE01F,
                "RIGHT" to 0x20DF609F,
                "OK" to 0x20DF22DD,
                "INFO" to 0x20DF55AA,
                "EPG" to 0x20DFD52A,
                "CH_LIST" to 0x20DFCA35,
                "NUM_0" to 0x20DF08F7,
                "NUM_1" to 0x20DF8877,
                "NUM_2" to 0x20DF48B7,
                "NUM_3" to 0x20DFC837,
                "NUM_4" to 0x20DF28D7,
                "NUM_5" to 0x20DFA857,
                "NUM_6" to 0x20DF6897,
                "NUM_7" to 0x20DFE817,
                "NUM_8" to 0x20DF18E7,
                "NUM_9" to 0x20DF9867,
                "RED" to 0x20DF4EB1,
                "GREEN" to 0x20DF8E71,
                "YELLOW" to 0x20DFC639,
                "BLUE" to 0x20DF8679,
                "PLAY" to 0x20DF0DF2,
                "PAUSE" to 0x20DF5DA2,
                "STOP" to 0x20DF8D72,
                "REW" to 0x20DFF10E,
                "FWD" to 0x20DF718E,
                "SUBTITLE" to 0x20DF9C63,
                "ASPECT" to 0x20DF9E61,
                "SLEEP" to 0x20DF708F,
                "NETFLIX" to 0x20DF6A95,
                "YOUTUBE" to 0x20DF3EC1
            )
        ),
        // Samsung TV (Samsung32 0xE0E0 — full 40-key Tizen/Smart/LED control)
        IrCodeset(
            id = "tv_samsung_1",
            category = IrCategory.TV,
            brand = "Samsung",
            variantLabel = "Samsung Smart / Tizen / LED",
            protocolLabel = "SAMSUNG32 38kHz",
            egyptPriority = 2,
            buttonEncoders = samsungMsbMap(
                "POWER" to 0xE0E040BF,
                "POWER_OFF" to 0xE0E019E6,
                "POWER_ON" to 0xE0E09966,
                "MUTE" to 0xE0E0F00F,
                "VOL_UP" to 0xE0E0E01F,
                "VOL_DOWN" to 0xE0E0D02F,
                "CH_UP" to 0xE0E048B7,
                "CH_DOWN" to 0xE0E008F7,
                "INPUT" to 0xE0E0807F,
                "HDMI_1" to 0xE0E09768,
                "HDMI_2" to 0xE0E07D82,
                "HDMI_3" to 0xE0E043BC,
                "HOME" to 0xE0E09E61,
                "MENU" to 0xE0E058A7,
                "SETTINGS" to 0xE0E058A7,
                "BACK" to 0xE0E01AE5,
                "EXIT" to 0xE0E0B44B,
                "UP" to 0xE0E006F9,
                "DOWN" to 0xE0E08679,
                "LEFT" to 0xE0E0A659,
                "RIGHT" to 0xE0E046B9,
                "OK" to 0xE0E016E9,
                "INFO" to 0xE0E0F807,
                "EPG" to 0xE0E0F20D,
                "CH_LIST" to 0xE0E0D629,
                "NUM_0" to 0xE0E08877,
                "NUM_1" to 0xE0E020DF,
                "NUM_2" to 0xE0E0A05F,
                "NUM_3" to 0xE0E0609F,
                "NUM_4" to 0xE0E010EF,
                "NUM_5" to 0xE0E0906F,
                "NUM_6" to 0xE0E050AF,
                "NUM_7" to 0xE0E030CF,
                "NUM_8" to 0xE0E0B04F,
                "NUM_9" to 0xE0E0708F,
                "RED" to 0xE0E036C9,
                "GREEN" to 0xE0E028D7,
                "YELLOW" to 0xE0E0A857,
                "BLUE" to 0xE0E06897,
                "PLAY" to 0xE0E0E21D,
                "PAUSE" to 0xE0E052AD,
                "STOP" to 0xE0E0629D,
                "REW" to 0xE0E0A25D,
                "FWD" to 0xE0E012ED,
                "SUBTITLE" to 0xE0E0A45B,
                "ASPECT" to 0xE0E07C83,
                "SLEEP" to 0xE0E0C03F,
                "TOOLS" to 0xE0E0D22D
            )
        ),
        // Tornado TV (Egypt El-Araby — Variant 1: Toshiba/El-Araby NEC 0x40)
        IrCodeset(
            id = "tv_tornado_1",
            category = IrCategory.TV,
            brand = "Tornado",
            variantLabel = "Tornado Smart / LED (El-Araby 1)",
            protocolLabel = "NEC 38kHz",
            egyptPriority = 3,
            buttonEncoders = toshibaStyleNecTv(0x40)
        ),
        // Tornado TV (Variant 2: CVTE/MStar Android TV NEC 0x00BF)
        IrCodeset(
            id = "tv_tornado_2",
            category = IrCategory.TV,
            brand = "Tornado",
            variantLabel = "Tornado Android / WebOS (El-Araby 2)",
            protocolLabel = "NECx 38kHz",
            egyptPriority = 4,
            buttonEncoders = mstarNecTv(0x00, 0xBF)
        ),
        // Fresh TV (Egypt — Variant 1: MStar/CVTE NEC 0x00BF)
        IrCodeset(
            id = "tv_fresh_1",
            category = IrCategory.TV,
            brand = "Fresh",
            variantLabel = "Fresh Smart / Android TV 1",
            protocolLabel = "NECx 38kHz",
            egyptPriority = 5,
            buttonEncoders = mstarNecTv(0x00, 0xBF)
        ),
        // Fresh TV (Variant 2: Standard NEC 0x00FF)
        IrCodeset(
            id = "tv_fresh_2",
            category = IrCategory.TV,
            brand = "Fresh",
            variantLabel = "Fresh LED TV 2",
            protocolLabel = "NEC 38kHz",
            egyptPriority = 6,
            buttonEncoders = genericEgyptNecTv(0x00)
        ),
        // Sharp TV (El-Araby Egypt — Variant 1: Sharp 15-bit Aquos)
        IrCodeset(
            id = "tv_sharp_1",
            category = IrCategory.TV,
            brand = "Sharp",
            variantLabel = "Sharp Aquos (Sharp15)",
            protocolLabel = "SHARP15 38kHz",
            egyptPriority = 7,
            buttonEncoders = sharp15TvMap()
        ),
        // Sharp TV (Variant 2: Android TV NEC 0x40)
        IrCodeset(
            id = "tv_sharp_2",
            category = IrCategory.TV,
            brand = "Sharp",
            variantLabel = "Sharp Smart / Android (NEC)",
            protocolLabel = "NEC 38kHz",
            egyptPriority = 8,
            buttonEncoders = toshibaStyleNecTv(0x40)
        ),
        // Unionaire TV (Egypt — Variant 1: NEC 0x00)
        IrCodeset(
            id = "tv_unionaire_1",
            category = IrCategory.TV,
            brand = "Unionaire",
            variantLabel = "Unionaire Smart / LED 1",
            protocolLabel = "NEC 38kHz",
            egyptPriority = 9,
            buttonEncoders = genericEgyptNecTv(0x00)
        ),
        // Unionaire TV (Variant 2: NEC 0x80)
        IrCodeset(
            id = "tv_unionaire_2",
            category = IrCategory.TV,
            brand = "Unionaire",
            variantLabel = "Unionaire LED 2",
            protocolLabel = "NEC 38kHz",
            egyptPriority = 10,
            buttonEncoders = genericEgyptNecTv(0x80)
        ),
        // TCL TV (Variant 1: NECx 0x0CF3 / Thomson-TCL)
        IrCodeset(
            id = "tv_tcl_1",
            category = IrCategory.TV,
            brand = "TCL",
            variantLabel = "TCL Android / Google TV 1",
            protocolLabel = "NECx 38kHz",
            egyptPriority = 11,
            buttonEncoders = tclNecTv()
        ),
        // TCL TV (Variant 2: NEC 0x08)
        IrCodeset(
            id = "tv_tcl_2",
            category = IrCategory.TV,
            brand = "TCL",
            variantLabel = "TCL Smart / Roku TV 2",
            protocolLabel = "NEC 38kHz",
            egyptPriority = 12,
            buttonEncoders = genericEgyptNecTv(0x08)
        ),
        // Toshiba TV (Egypt El-Araby — Standard Regza NEC 0x40)
        IrCodeset(
            id = "tv_toshiba_1",
            category = IrCategory.TV,
            brand = "Toshiba",
            variantLabel = "Toshiba Regza / El-Araby",
            protocolLabel = "NEC 38kHz",
            egyptPriority = 13,
            buttonEncoders = toshibaStyleNecTv(0x40)
        ),
        // Sony Bravia TV (SIRC-12 40kHz — exact verified Sony codes)
        IrCodeset(
            id = "tv_sony_1",
            category = IrCategory.TV,
            brand = "Sony",
            variantLabel = "Sony Bravia (SIRC-12)",
            protocolLabel = "SONY_SIRC12 40kHz",
            egyptPriority = 14,
            buttonEncoders = sonyBraviaTvMap()
        ),
        // Hisense TV (VIDAA / Smart NECx 0x00BF)
        IrCodeset(
            id = "tv_hisense_1",
            category = IrCategory.TV,
            brand = "Hisense",
            variantLabel = "Hisense VIDAA / Smart",
            protocolLabel = "NECx 38kHz",
            egyptPriority = 15,
            buttonEncoders = hisenseNecTv()
        ),
        // Xiaomi / Redmi TV
        IrCodeset(
            id = "tv_xiaomi_1",
            category = IrCategory.TV,
            brand = "Xiaomi",
            variantLabel = "Xiaomi Mi TV / Redmi TV",
            protocolLabel = "NECx 38kHz",
            egyptPriority = 16,
            buttonEncoders = mstarNecTv(0x18, 0xE7)
        ),
        // Philips TV (RC6 Mode 0 — exact verified Philips Smart TV codes)
        IrCodeset(
            id = "tv_philips_rc6",
            category = IrCategory.TV,
            brand = "Philips",
            variantLabel = "Philips Smart / Ambilight (RC6)",
            protocolLabel = "RC6 36kHz",
            egyptPriority = 17,
            buttonEncoders = philipsRc6TvMap()
        ),
        // Philips TV (RC5 Classic)
        IrCodeset(
            id = "tv_philips_rc5",
            category = IrCategory.TV,
            brand = "Philips",
            variantLabel = "Philips Classic (RC5)",
            protocolLabel = "RC5 36kHz",
            egyptPriority = 18,
            buttonEncoders = philipsRc5TvMap()
        ),
        // Ata TV (Egypt)
        IrCodeset(
            id = "tv_ata_1",
            category = IrCategory.TV,
            brand = "Ata",
            variantLabel = "Ata Egypt LED / Smart",
            protocolLabel = "NEC 38kHz",
            egyptPriority = 19,
            buttonEncoders = genericEgyptNecTv(0x00)
        ),
        // Jac TV (Egypt)
        IrCodeset(
            id = "tv_jac_1",
            category = IrCategory.TV,
            brand = "Jac",
            variantLabel = "Jac Egypt LED / Smart",
            protocolLabel = "NECx 38kHz",
            egyptPriority = 20,
            buttonEncoders = mstarNecTv(0x00, 0xBF)
        ),
        // Hoho TV (Egypt)
        IrCodeset(
            id = "tv_hoho_1",
            category = IrCategory.TV,
            brand = "Hoho",
            variantLabel = "Hoho Egypt Smart / LED",
            protocolLabel = "NEC 38kHz",
            egyptPriority = 21,
            buttonEncoders = genericEgyptNecTv(0x04)
        ),
        // Panasonic Viera TV (Kaseikyo 48-bit 36.7kHz)
        IrCodeset(
            id = "tv_panasonic_1",
            category = IrCategory.TV,
            brand = "Panasonic",
            variantLabel = "Panasonic Viera (Kaseikyo)",
            protocolLabel = "PANASONIC 36.7kHz",
            egyptPriority = 22,
            buttonEncoders = panasonicTvMap()
        ),
        // JVC TV (JVC 16-bit 38kHz)
        IrCodeset(
            id = "tv_jvc_1",
            category = IrCategory.TV,
            brand = "JVC",
            variantLabel = "JVC TV",
            protocolLabel = "JVC 38kHz",
            egyptPriority = 23,
            buttonEncoders = jvcTvMap()
        ),
        // Skyworth / Coocaa TV
        IrCodeset(
            id = "tv_skyworth_1",
            category = IrCategory.TV,
            brand = "Skyworth",
            variantLabel = "Skyworth / Coocaa",
            protocolLabel = "NECx 38kHz",
            egyptPriority = 24,
            buttonEncoders = mstarNecTv(0x0E, 0x0E)
        ),
        // Universal MStar/CVTE Alternate (NEC 0x02)
        IrCodeset(
            id = "tv_universal_mstar",
            category = IrCategory.TV,
            brand = "Universal TV (China/Egypt)",
            variantLabel = "MStar / CVTE Board (0x02FD)",
            protocolLabel = "NEC 38kHz",
            egyptPriority = 25,
            buttonEncoders = genericEgyptNecTv(0x02)
        )
    )

    // =========================================================================
    // 2. AIR CONDITIONER / HVAC STATEFUL CODESETS (Egypt/MENA Priority Order)
    // =========================================================================
    private fun buildAcCodesets(): List<IrCodeset> = listOf(
        IrCodeset("ac_carrier_coolix", IrCategory.AC, "Carrier", "Carrier Egypt (Coolix 24-bit)", "COOLIX24 38kHz", 1, HvacProtocol.COOLIX24),
        IrCodeset("ac_carrier_midea", IrCategory.AC, "Carrier", "Carrier Optimax / Inverter (Midea 48-bit)", "MIDEA48 38kHz", 2, HvacProtocol.MIDEA48),
        IrCodeset("ac_fresh_coolix", IrCategory.AC, "Fresh", "Fresh Egypt (Coolix)", "COOLIX24 38kHz", 3, HvacProtocol.COOLIX24),
        IrCodeset("ac_fresh_gree", IrCategory.AC, "Fresh", "Fresh Smart / Hammer (Gree)", "GREE64 38kHz", 4, HvacProtocol.GREE64),
        IrCodeset("ac_sharp_1", IrCategory.AC, "Sharp", "Sharp Plasmacluster (El-Araby)", "SHARP_AC 38kHz", 5, HvacProtocol.SHARP_AC),
        IrCodeset("ac_tornado_sharp", IrCategory.AC, "Tornado", "Tornado Egypt (Sharp/El-Araby)", "SHARP_AC 38kHz", 6, HvacProtocol.SHARP_AC),
        IrCodeset("ac_tornado_coolix", IrCategory.AC, "Tornado", "Tornado Egypt (Coolix/Midea)", "COOLIX24 38kHz", 7, HvacProtocol.COOLIX24),
        IrCodeset("ac_unionaire_gree", IrCategory.AC, "Unionaire", "Unionaire Artify / Maxify (Gree)", "GREE64 38kHz", 8, HvacProtocol.GREE64),
        IrCodeset("ac_unionaire_coolix", IrCategory.AC, "Unionaire", "Unionaire Split (Coolix)", "COOLIX24 38kHz", 9, HvacProtocol.COOLIX24),
        IrCodeset("ac_midea_48", IrCategory.AC, "Midea", "Midea Mission / Inverter (48-bit)", "MIDEA48 38kHz", 10, HvacProtocol.MIDEA48),
        IrCodeset("ac_midea_24", IrCategory.AC, "Midea", "Midea Classic (Coolix 24-bit)", "COOLIX24 38kHz", 11, HvacProtocol.COOLIX24),
        IrCodeset("ac_gree_64", IrCategory.AC, "Gree", "Gree Sky / Glory / Inverter", "GREE64 38kHz", 12, HvacProtocol.GREE64),
        IrCodeset("ac_lg_28", IrCategory.AC, "LG", "LG DualCool / Inverter (LG28)", "LG28_AC 38kHz", 13, HvacProtocol.LG28),
        IrCodeset("ac_samsung_1", IrCategory.AC, "Samsung", "Samsung WindFree / Inverter", "SAMSUNG_AC 38kHz", 14, HvacProtocol.SAMSUNG_AC),
        IrCodeset("ac_york_coolix", IrCategory.AC, "York", "York Split (Coolix)", "COOLIX24 38kHz", 15, HvacProtocol.COOLIX24),
        IrCodeset("ac_haier_1", IrCategory.AC, "Haier", "Haier Inverter / Split", "HAIER_AC 38kHz", 16, HvacProtocol.HAIER_AC),
        IrCodeset("ac_toshiba_1", IrCategory.AC, "Toshiba", "Toshiba / Carrier-Toshiba", "TOSHIBA_AC 38kHz", 17, HvacProtocol.TOSHIBA_AC),
        IrCodeset("ac_daikin_1", IrCategory.AC, "Daikin", "Daikin Split / Inverter", "DAIKIN_AC 38kHz", 18, HvacProtocol.DAIKIN_AC),
        IrCodeset("ac_mitsubishi_1", IrCategory.AC, "Mitsubishi", "Mitsubishi Electric", "MITSUBISHI_AC 38kHz", 19, HvacProtocol.MITSUBISHI_AC),
        IrCodeset("ac_hisense_1", IrCategory.AC, "Hisense", "Hisense Split", "GREE64 38kHz", 20, HvacProtocol.GREE64)
    )

    // =========================================================================
    // 3. CAMERA — DSLR & MIRRORLESS IR SHUTTER (NOTHING HIDDEN!)
    // =========================================================================
    private fun buildCameraCodesets(): List<IrCodeset> = listOf(
        IrCodeset(
            id = "cam_canon_rc6",
            category = IrCategory.CAMERA,
            brand = "Canon",
            variantLabel = "Canon EOS DSLR & Mirrorless (RC-1 / RC-6)",
            protocolLabel = "CANON 32.768kHz",
            egyptPriority = 1,
            buttonEncoders = mapOf(
                "SHUTTER" to { IrProtocols.canonRc(delay2s = false) },
                "SHUTTER_2S" to { IrProtocols.canonRc(delay2s = true) },
                "VIDEO_REC" to { IrProtocols.canonRc(delay2s = true) }
            )
        ),
        IrCodeset(
            id = "cam_nikon_mll3",
            category = IrCategory.CAMERA,
            brand = "Nikon",
            variantLabel = "Nikon DSLR & Z/Coolpix (ML-L3)",
            protocolLabel = "NIKON 38.4kHz",
            egyptPriority = 2,
            buttonEncoders = mapOf(
                "SHUTTER" to { IrProtocols.nikonMlL3() },
                "SHUTTER_2S" to { IrProtocols.nikonMlL3() }
            )
        ),
        IrCodeset(
            id = "cam_sony_rmt",
            category = IrCategory.CAMERA,
            brand = "Sony",
            variantLabel = "Sony Alpha / NEX / ZV (RMT-DSLR1 / 2)",
            protocolLabel = "SONY_SIRC20 40kHz",
            egyptPriority = 3,
            buttonEncoders = mapOf(
                "SHUTTER" to { IrProtocols.sonyMsb(0xB4B8FL, 20) },
                "SHUTTER_2S" to { IrProtocols.sonyMsb(0xECB8FL, 20) },
                "VIDEO_REC" to { IrProtocols.sonyMsb(0x12B8FL, 20) },
                "ZOOM_IN" to { IrProtocols.sonyMsb(0x68B8FL, 20) },
                "ZOOM_OUT" to { IrProtocols.sonyMsb(0xE8B8FL, 20) },
                "MENU" to { IrProtocols.sonyMsb(0x1EB8FL, 20) },
                "PLAYBACK" to { IrProtocols.sonyMsb(0xD4B8FL, 20) },
                "DISP" to { IrProtocols.sonyMsb(0x4EB8FL, 20) },
                "UP" to { IrProtocols.sonyMsb(0x9EB8FL, 20) },
                "DOWN" to { IrProtocols.sonyMsb(0x5EB8FL, 20) },
                "LEFT" to { IrProtocols.sonyMsb(0xDEB8FL, 20) },
                "RIGHT" to { IrProtocols.sonyMsb(0x3EB8FL, 20) },
                "OK" to { IrProtocols.sonyMsb(0x7EB8FL, 20) }
            )
        ),
        IrCodeset(
            id = "cam_pentax_1",
            category = IrCategory.CAMERA,
            brand = "Pentax",
            variantLabel = "Pentax K-Series (Remote F)",
            protocolLabel = "PENTAX 38kHz",
            egyptPriority = 4,
            buttonEncoders = mapOf(
                "SHUTTER" to { IrProtocols.pentaxShutter(delay3s = false) },
                "SHUTTER_2S" to { IrProtocols.pentaxShutter(delay3s = true) },
                "FOCUS" to { IrProtocols.pentaxShutter(delay3s = true) }
            )
        ),
        IrCodeset(
            id = "cam_olympus_rm1",
            category = IrCategory.CAMERA,
            brand = "Olympus",
            variantLabel = "Olympus OM-D / PEN (RM-1)",
            protocolLabel = "NECx 38kHz",
            egyptPriority = 5,
            buttonEncoders = necMsbMap(
                "SHUTTER" to 0x61DC807F,
                "ZOOM_IN" to 0x61DC40BF,
                "ZOOM_OUT" to 0x61DCC03F,
                "PLAYBACK" to 0x61DC20DF,
                "OK" to 0x61DCA05F
            )
        ),
        IrCodeset(
            id = "cam_fujifilm_1",
            category = IrCategory.CAMERA,
            brand = "Fujifilm",
            variantLabel = "Fujifilm FinePix / X-Series IR",
            protocolLabel = "NEC 38kHz",
            egyptPriority = 6,
            buttonEncoders = necExtMap(
                0x80, 0x7F,
                "SHUTTER" to 0x01,
                "SHUTTER_2S" to 0x02,
                "ZOOM_IN" to 0x04,
                "ZOOM_OUT" to 0x05,
                "PLAYBACK" to 0x09
            )
        ),
        IrCodeset(
            id = "cam_panasonic_1",
            category = IrCategory.CAMERA,
            brand = "Panasonic",
            variantLabel = "Panasonic Lumix IR",
            protocolLabel = "PANASONIC 36.7kHz",
            egyptPriority = 7,
            buttonEncoders = mapOf(
                "SHUTTER" to { IrProtocols.panasonicKaseikyo(0x90, 0x00, 0x3D) },
                "VIDEO_REC" to { IrProtocols.panasonicKaseikyo(0x90, 0x00, 0x40) },
                "ZOOM_IN" to { IrProtocols.panasonicKaseikyo(0x90, 0x00, 0x38) },
                "ZOOM_OUT" to { IrProtocols.panasonicKaseikyo(0x90, 0x00, 0x39) }
            )
        )
    )

    // =========================================================================
    // 4. FAN & AIR COOLER (Egypt/MENA Priority: Fresh, Tornado, Toshiba, Unionaire, Ata)
    // =========================================================================
    private fun buildFanCodesets(): List<IrCodeset> = listOf(
        IrCodeset(
            id = "fan_fresh_1",
            category = IrCategory.FAN,
            brand = "Fresh",
            variantLabel = "Fresh Stand Fan & Desert Air Cooler",
            protocolLabel = "NEC 38kHz",
            egyptPriority = 1,
            buttonEncoders = necStdMap(
                0x00,
                "POWER" to 0x45, "SPEED" to 0x46, "SWING" to 0x47,
                "MODE" to 0x44, "TIMER" to 0x40, "COOL" to 0x43, "IONIZER" to 0x07
            )
        ),
        IrCodeset(
            id = "fan_tornado_1",
            category = IrCategory.FAN,
            brand = "Tornado",
            variantLabel = "Tornado Stand / Wall Fan (El-Araby)",
            protocolLabel = "NEC 38kHz",
            egyptPriority = 2,
            buttonEncoders = necStdMap(
                0x80,
                "POWER" to 0x01, "SPEED" to 0x02, "SWING" to 0x04,
                "MODE" to 0x05, "TIMER" to 0x03, "SLEEP" to 0x06
            )
        ),
        IrCodeset(
            id = "fan_toshiba_1",
            category = IrCategory.FAN,
            brand = "Toshiba",
            variantLabel = "Toshiba Stand Fan",
            protocolLabel = "NEC 38kHz",
            egyptPriority = 3,
            buttonEncoders = necStdMap(
                0x01,
                "POWER" to 0x12, "SPEED" to 0x1A, "SWING" to 0x1B,
                "MODE" to 0x1E, "TIMER" to 0x1F
            )
        ),
        IrCodeset(
            id = "fan_unionaire_1",
            category = IrCategory.FAN,
            brand = "Unionaire",
            variantLabel = "Unionaire Fan & Cooler",
            protocolLabel = "NEC 38kHz",
            egyptPriority = 4,
            buttonEncoders = necStdMap(
                0x00,
                "POWER" to 0x01, "SPEED" to 0x02, "SWING" to 0x03,
                "MODE" to 0x04, "TIMER" to 0x05, "COOL" to 0x06
            )
        ),
        IrCodeset(
            id = "fan_ata_1",
            category = IrCategory.FAN,
            brand = "Ata",
            variantLabel = "Ata Stand Fan",
            protocolLabel = "NEC 38kHz",
            egyptPriority = 5,
            buttonEncoders = necStdMap(
                0x00,
                "POWER" to 0x08, "SPEED" to 0x0C, "SWING" to 0x18,
                "MODE" to 0x5E, "TIMER" to 0x42
            )
        ),
        IrCodeset(
            id = "fan_midea_1",
            category = IrCategory.FAN,
            brand = "Midea",
            variantLabel = "Midea Smart / Tower Fan",
            protocolLabel = "NEC 38kHz",
            egyptPriority = 6,
            buttonEncoders = necStdMap(
                0x80,
                "POWER" to 0x12, "SPEED" to 0x13, "SWING" to 0x14,
                "MODE" to 0x15, "TIMER" to 0x16
            )
        ),
        IrCodeset(
            id = "fan_xiaomi_1",
            category = IrCategory.FAN,
            brand = "Xiaomi",
            variantLabel = "Xiaomi Smart Fan",
            protocolLabel = "NECx 38kHz",
            egyptPriority = 7,
            buttonEncoders = necExtMap(
                0x00, 0xBF,
                "POWER" to 0x01, "SPEED" to 0x02, "SWING" to 0x03, "MODE" to 0x04, "TIMER" to 0x05
            )
        ),
        IrCodeset(
            id = "fan_dyson_1",
            category = IrCategory.FAN,
            brand = "Dyson",
            variantLabel = "Dyson Pure Cool / AM Series",
            protocolLabel = "NEC 38kHz",
            egyptPriority = 8,
            buttonEncoders = necStdMap(
                0x04,
                "POWER" to 0x01, "SPEED" to 0x02, "SPEED_DOWN" to 0x03,
                "SWING" to 0x04, "MODE" to 0x05, "TIMER" to 0x06
            )
        ),
        IrCodeset(
            id = "fan_kdk_1",
            category = IrCategory.FAN,
            brand = "KDK",
            variantLabel = "KDK / Panasonic Fan",
            protocolLabel = "PANASONIC 36.7kHz",
            egyptPriority = 9,
            buttonEncoders = mapOf(
                "POWER" to { IrProtocols.panasonicKaseikyo(0x10, 0x00, 0x3D) },
                "SPEED" to { IrProtocols.panasonicKaseikyo(0x10, 0x00, 0x20) },
                "SWING" to { IrProtocols.panasonicKaseikyo(0x10, 0x00, 0x24) },
                "MODE" to { IrProtocols.panasonicKaseikyo(0x10, 0x00, 0x25) },
                "TIMER" to { IrProtocols.panasonicKaseikyo(0x10, 0x00, 0x28) }
            )
        )
    )

    // =========================================================================
    // 5. PROJECTOR
    // =========================================================================
    private fun buildProjectorCodesets(): List<IrCodeset> = listOf(
        IrCodeset(
            id = "proj_epson_1",
            category = IrCategory.PROJECTOR,
            brand = "Epson",
            variantLabel = "Epson 3LCD / Home Cinema",
            protocolLabel = "NECx 38kHz",
            egyptPriority = 1,
            buttonEncoders = necMsbMap(
                "POWER" to 0xC1AA09F6, "SOURCE" to 0xC1AA31CE, "HDMI" to 0xC1AA33CC,
                "MUTE" to 0xC1AAC936, "FREEZE" to 0xC1AA49B6, "VOL_UP" to 0xC1AA51AE,
                "VOL_DOWN" to 0xC1AAD12E, "MENU" to 0xC1AA59A6, "BACK" to 0xC1AA21DE,
                "UP" to 0xC1AA0DF2, "DOWN" to 0xC1AA4DB2, "LEFT" to 0xC1AACD32,
                "RIGHT" to 0xC1AA8D72, "OK" to 0xC1AAA15E, "KEYSTONE_UP" to 0xC1AA619E,
                "KEYSTONE_DOWN" to 0xC1AAE11E, "ASPECT" to 0xC1AAF10E
            )
        ),
        IrCodeset(
            id = "proj_benq_1",
            category = IrCategory.PROJECTOR,
            brand = "BenQ",
            variantLabel = "BenQ DLP / Cinema",
            protocolLabel = "NECx 38kHz",
            egyptPriority = 2,
            buttonEncoders = necMsbMap(
                "POWER" to 0x000C40BF, "SOURCE" to 0x000C20DF, "HDMI" to 0x000CE01F,
                "MUTE" to 0x000C906F, "FREEZE" to 0x000C18E7, "VOL_UP" to 0x000C58A7,
                "VOL_DOWN" to 0x000CD827, "MENU" to 0x000C30CF, "BACK" to 0x000CB04F,
                "UP" to 0x000C08F7, "DOWN" to 0x000C8877, "LEFT" to 0x000C48B7,
                "RIGHT" to 0x000CC837, "OK" to 0x000C28D7, "KEYSTONE_UP" to 0x000CA857,
                "KEYSTONE_DOWN" to 0x000C6897
            )
        ),
        IrCodeset(
            id = "proj_sony_1",
            category = IrCategory.PROJECTOR,
            brand = "Sony",
            variantLabel = "Sony VPL Projector",
            protocolLabel = "SONY_SIRC15 40kHz",
            egyptPriority = 3,
            buttonEncoders = mapOf(
                "POWER" to { IrProtocols.sonySirc15(0x54, 0x15) },
                "SOURCE" to { IrProtocols.sonySirc15(0x54, 0x57) },
                "HDMI" to { IrProtocols.sonySirc15(0x54, 0x6F) },
                "MUTE" to { IrProtocols.sonySirc15(0x54, 0x14) },
                "FREEZE" to { IrProtocols.sonySirc15(0x54, 0x5B) },
                "VOL_UP" to { IrProtocols.sonySirc15(0x54, 0x12) },
                "VOL_DOWN" to { IrProtocols.sonySirc15(0x54, 0x13) },
                "MENU" to { IrProtocols.sonySirc15(0x54, 0x29) },
                "BACK" to { IrProtocols.sonySirc15(0x54, 0x2A) },
                "UP" to { IrProtocols.sonySirc15(0x54, 0x35) },
                "DOWN" to { IrProtocols.sonySirc15(0x54, 0x36) },
                "LEFT" to { IrProtocols.sonySirc15(0x54, 0x34) },
                "RIGHT" to { IrProtocols.sonySirc15(0x54, 0x33) },
                "OK" to { IrProtocols.sonySirc15(0x54, 0x5A) }
            )
        ),
        IrCodeset(
            id = "proj_optoma_1",
            category = IrCategory.PROJECTOR,
            brand = "Optoma",
            variantLabel = "Optoma DLP",
            protocolLabel = "NEC 38kHz",
            egyptPriority = 4,
            buttonEncoders = necStdMap(
                0x32,
                "POWER" to 0x02, "SOURCE" to 0x1B, "HDMI" to 0x16, "MUTE" to 0x0E,
                "FREEZE" to 0x0C, "VOL_UP" to 0x82, "VOL_DOWN" to 0x85, "MENU" to 0x88,
                "UP" to 0xC6, "DOWN" to 0xC8, "LEFT" to 0xC9, "RIGHT" to 0xC7,
                "OK" to 0xC5, "KEYSTONE_UP" to 0x83, "KEYSTONE_DOWN" to 0x84
            )
        ),
        IrCodeset(
            id = "proj_lg_1",
            category = IrCategory.PROJECTOR,
            brand = "LG",
            variantLabel = "LG CineBeam Projector",
            protocolLabel = "NEC 38kHz",
            egyptPriority = 5,
            buttonEncoders = necMsbMap(
                "POWER" to 0x20DF10EF, "SOURCE" to 0x20DFD02F, "HDMI" to 0x20DF738C,
                "MUTE" to 0x20DF906F, "FREEZE" to 0x20DF5DA2, "VOL_UP" to 0x20DF40BF,
                "VOL_DOWN" to 0x20DFC03F, "MENU" to 0x20DFC23D, "BACK" to 0x20DF14EB,
                "UP" to 0x20DF02FD, "DOWN" to 0x20DF827D, "LEFT" to 0x20DFE01F,
                "RIGHT" to 0x20DF609F, "OK" to 0x20DF22DD
            )
        ),
        IrCodeset(
            id = "proj_xiaomi_1",
            category = IrCategory.PROJECTOR,
            brand = "Xiaomi",
            variantLabel = "Xiaomi / Wanbo Mini Projector",
            protocolLabel = "NECx 38kHz",
            egyptPriority = 6,
            buttonEncoders = necExtMap(
                0x00, 0xBF,
                "POWER" to 0x0D, "SOURCE" to 0x12, "HDMI" to 0x12, "MUTE" to 0x0E,
                "FREEZE" to 0x11, "VOL_UP" to 0x44, "VOL_DOWN" to 0x43, "MENU" to 0x16,
                "BACK" to 0x0A, "UP" to 0x40, "DOWN" to 0x41, "LEFT" to 0x07, "RIGHT" to 0x06,
                "OK" to 0x15, "KEYSTONE_UP" to 0x1C, "KEYSTONE_DOWN" to 0x1D
            )
        ),
        IrCodeset(
            id = "proj_viewsonic_1",
            category = IrCategory.PROJECTOR,
            brand = "ViewSonic",
            variantLabel = "ViewSonic Projector",
            protocolLabel = "NECx 38kHz",
            egyptPriority = 7,
            buttonEncoders = necExtMap(
                0x83, 0xF4,
                "POWER" to 0x17, "SOURCE" to 0x18, "HDMI" to 0x46, "MUTE" to 0x14,
                "FREEZE" to 0x1E, "VOL_UP" to 0x0B, "VOL_DOWN" to 0x0C, "MENU" to 0x1A,
                "UP" to 0x01, "DOWN" to 0x02, "LEFT" to 0x03, "RIGHT" to 0x04, "OK" to 0x05
            )
        ),
        IrCodeset(
            id = "proj_panasonic_1",
            category = IrCategory.PROJECTOR,
            brand = "Panasonic",
            variantLabel = "Panasonic PT Projector",
            protocolLabel = "PANASONIC 36.7kHz",
            egyptPriority = 8,
            buttonEncoders = mapOf(
                "POWER" to { IrProtocols.panasonicKaseikyo(0x80, 0x00, 0x3D) },
                "SOURCE" to { IrProtocols.panasonicKaseikyo(0x80, 0x00, 0x05) },
                "HDMI" to { IrProtocols.panasonicKaseikyo(0x80, 0x00, 0xB0) },
                "MUTE" to { IrProtocols.panasonicKaseikyo(0x80, 0x00, 0x32) },
                "FREEZE" to { IrProtocols.panasonicKaseikyo(0x80, 0x00, 0x82) },
                "VOL_UP" to { IrProtocols.panasonicKaseikyo(0x80, 0x00, 0x20) },
                "VOL_DOWN" to { IrProtocols.panasonicKaseikyo(0x80, 0x00, 0x21) },
                "MENU" to { IrProtocols.panasonicKaseikyo(0x80, 0x00, 0x4A) }
            )
        ),
        IrCodeset(
            id = "proj_acer_1",
            category = IrCategory.PROJECTOR,
            brand = "Acer",
            variantLabel = "Acer Projector",
            protocolLabel = "NECx 38kHz",
            egyptPriority = 9,
            buttonEncoders = necExtMap(
                0x10, 0xC8,
                "POWER" to 0x01, "SOURCE" to 0x04, "HDMI" to 0x2E, "MUTE" to 0x16,
                "FREEZE" to 0x17, "VOL_UP" to 0x18, "VOL_DOWN" to 0x19, "MENU" to 0x1A,
                "UP" to 0x0B, "DOWN" to 0x0C, "LEFT" to 0x0D, "RIGHT" to 0x0E, "OK" to 0x0F
            )
        ),
        IrCodeset(
            id = "proj_nec_1",
            category = IrCategory.PROJECTOR,
            brand = "NEC",
            variantLabel = "NEC Projector",
            protocolLabel = "NEC 38kHz",
            egyptPriority = 10,
            buttonEncoders = necStdMap(
                0x18,
                "POWER" to 0x08, "SOURCE" to 0x05, "HDMI" to 0x1C, "MUTE" to 0x12,
                "FREEZE" to 0x13, "VOL_UP" to 0x02, "VOL_DOWN" to 0x03, "MENU" to 0x46,
                "UP" to 0x40, "DOWN" to 0x41, "LEFT" to 0x42, "RIGHT" to 0x43, "OK" to 0x44
            )
        )
    )

    // =========================================================================
    // 6. SATELLITE RECEIVER / SET-TOP BOX (Egypt/MENA Nilesat First!)
    // =========================================================================
    private fun buildReceiverCodesets(): List<IrCodeset> = listOf(
        IrCodeset("rcv_bein_1", IrCategory.RECEIVER, "beIN", "beIN 4K / HD Receiver (Humax)", "NECx 38kHz", 1, buttonEncoders = egyptReceiverMap(0x00, 0x10)),
        IrCodeset("rcv_humax_1", IrCategory.RECEIVER, "Humax", "Humax IRHD / IR-Free", "NECx 38kHz", 2, buttonEncoders = egyptReceiverMap(0x00, 0x10)),
        IrCodeset("rcv_starsat_1", IrCategory.RECEIVER, "Starsat", "Starsat SR-HD Series", "NEC 38kHz", 3, buttonEncoders = egyptReceiverMap(0x00, 0xFF)),
        IrCodeset("rcv_qmax_1", IrCategory.RECEIVER, "Qmax", "Qmax MST-999 H1–H9", "NECx 38kHz", 4, buttonEncoders = egyptReceiverMap(0x00, 0xBF)),
        IrCodeset("rcv_tiger_1", IrCategory.RECEIVER, "Tiger", "Tiger T8 / Z-Series HD", "NEC 38kHz", 5, buttonEncoders = egyptReceiverMap(0x40, 0xBF)),
        IrCodeset("rcv_trumann_1", IrCategory.RECEIVER, "Trumann", "Trumann TM / Premier HD", "NEC 38kHz", 6, buttonEncoders = egyptReceiverMap(0x01, 0xFE)),
        IrCodeset("rcv_osn_1", IrCategory.RECEIVER, "OSN", "OSN Plus HD Box", "NEC 38kHz", 7, buttonEncoders = egyptReceiverMap(0x08, 0xF7)),
        IrCodeset("rcv_nilesat_sunplus", IrCategory.RECEIVER, "Nilesat Universal", "Sunplus / GX6605S Egypt Mini HD 1", "NEC 38kHz", 8, buttonEncoders = egyptReceiverMap(0x00, 0xFF)),
        IrCodeset("rcv_senator_1", IrCategory.RECEIVER, "Senator", "Senator 999 / Prime / Captain", "NECx 38kHz", 9, buttonEncoders = egyptReceiverMap(0x04, 0xFB)),
        IrCodeset("rcv_astra_1", IrCategory.RECEIVER, "Astra", "Astra HD Receiver", "NECx 38kHz", 10, buttonEncoders = egyptReceiverMap(0x02, 0xFD)),
        IrCodeset("rcv_nova_1", IrCategory.RECEIVER, "Nova", "Nova I-Mac / Air Pro HD", "NECx 38kHz", 11, buttonEncoders = egyptReceiverMap(0x80, 0x7F)),
        IrCodeset(
            id = "rcv_dish_1",
            category = IrCategory.RECEIVER,
            brand = "Dish Network",
            variantLabel = "Dish 57.6kHz Receiver",
            protocolLabel = "DISH 57.6kHz",
            egyptPriority = 12,
            buttonEncoders = mapOf(
                "POWER" to { IrProtocols.dish16(0x02) },
                "MUTE" to { IrProtocols.dish16(0x0A) },
                "CH_UP" to { IrProtocols.dish16(0x11) },
                "CH_DOWN" to { IrProtocols.dish16(0x12) },
                "UP" to { IrProtocols.dish16(0x1A) },
                "DOWN" to { IrProtocols.dish16(0x1E) },
                "LEFT" to { IrProtocols.dish16(0x1C) },
                "RIGHT" to { IrProtocols.dish16(0x18) },
                "OK" to { IrProtocols.dish16(0x10) },
                "MENU" to { IrProtocols.dish16(0x0B) },
                "EXIT" to { IrProtocols.dish16(0x17) },
                "INFO" to { IrProtocols.dish16(0x00) },
                "EPG" to { IrProtocols.dish16(0x14) }
            )
        )
    )

    // =========================================================================
    // 7. SOUNDBAR & AUDIO / HOME THEATER
    // =========================================================================
    private fun buildAudioCodesets(): List<IrCodeset> = listOf(
        IrCodeset(
            id = "aud_lg_1",
            category = IrCategory.AUDIO,
            brand = "LG",
            variantLabel = "LG Soundbar / Home Theater",
            protocolLabel = "NECx 38kHz",
            egyptPriority = 1,
            buttonEncoders = necExtMap(
                0x2C, 0x2C,
                "POWER" to 0x08, "MUTE" to 0x09, "VOL_UP" to 0x02, "VOL_DOWN" to 0x03,
                "INPUT" to 0x0B, "BLUETOOTH" to 0x45, "OPTICAL" to 0x44, "HDMI" to 0x46,
                "BASS_UP" to 0x52, "BASS_DOWN" to 0x53, "EQ" to 0x60, "PLAY" to 0xB0,
                "PAUSE" to 0xBA, "PREV" to 0xB2, "NEXT" to 0xB3, "NIGHT" to 0x71
            )
        ),
        IrCodeset(
            id = "aud_samsung_1",
            category = IrCategory.AUDIO,
            brand = "Samsung",
            variantLabel = "Samsung Soundbar (HW-Q / T / B)",
            protocolLabel = "SAMSUNG32 38kHz",
            egyptPriority = 2,
            buttonEncoders = samsungStdMap(
                0xC2, 0xCA,
                "POWER" to 0x00, "MUTE" to 0x07, "VOL_UP" to 0x0A, "VOL_DOWN" to 0x0B,
                "INPUT" to 0x02, "BLUETOOTH" to 0x35, "OPTICAL" to 0x36, "HDMI" to 0x37,
                "BASS_UP" to 0x4A, "BASS_DOWN" to 0x4B, "EQ" to 0x25, "PLAY" to 0x10,
                "PAUSE" to 0x10, "PREV" to 0x12, "NEXT" to 0x13
            )
        ),
        IrCodeset(
            id = "aud_sony_1",
            category = IrCategory.AUDIO,
            brand = "Sony",
            variantLabel = "Sony Soundbar / AVR (SIRC-15)",
            protocolLabel = "SONY_SIRC15 40kHz",
            egyptPriority = 3,
            buttonEncoders = mapOf(
                "POWER" to { IrProtocols.sonySirc15(0x30, 0x15) },
                "MUTE" to { IrProtocols.sonySirc15(0x30, 0x14) },
                "VOL_UP" to { IrProtocols.sonySirc15(0x30, 0x12) },
                "VOL_DOWN" to { IrProtocols.sonySirc15(0x30, 0x13) },
                "INPUT" to { IrProtocols.sonySirc15(0x30, 0x25) },
                "BLUETOOTH" to { IrProtocols.sonySirc15(0x30, 0x5E) },
                "OPTICAL" to { IrProtocols.sonySirc15(0x30, 0x4C) },
                "HDMI" to { IrProtocols.sonySirc15(0x30, 0x4E) },
                "BASS_UP" to { IrProtocols.sonySirc15(0x30, 0x62) },
                "BASS_DOWN" to { IrProtocols.sonySirc15(0x30, 0x63) },
                "EQ" to { IrProtocols.sonySirc15(0x30, 0x65) },
                "PLAY" to { IrProtocols.sonySirc15(0x30, 0x32) }
            )
        ),
        IrCodeset(
            id = "aud_jbl_1",
            category = IrCategory.AUDIO,
            brand = "JBL",
            variantLabel = "JBL Bar Series",
            protocolLabel = "NEC 38kHz",
            egyptPriority = 4,
            buttonEncoders = necStdMap(
                0x00,
                "POWER" to 0x01, "MUTE" to 0x04, "VOL_UP" to 0x02, "VOL_DOWN" to 0x03,
                "INPUT" to 0x05, "BLUETOOTH" to 0x06, "OPTICAL" to 0x07, "HDMI" to 0x08,
                "BASS_UP" to 0x09, "BASS_DOWN" to 0x0A, "EQ" to 0x0B, "PLAY" to 0x0C
            )
        ),
        IrCodeset(
            id = "aud_yamaha_1",
            category = IrCategory.AUDIO,
            brand = "Yamaha",
            variantLabel = "Yamaha YAS Soundbar / AVR",
            protocolLabel = "NEC 38kHz",
            egyptPriority = 5,
            buttonEncoders = necStdMap(
                0x78,
                "POWER" to 0x0F, "MUTE" to 0x9C, "VOL_UP" to 0x1E, "VOL_DOWN" to 0x1F,
                "INPUT" to 0x4A, "BLUETOOTH" to 0x29, "OPTICAL" to 0x2A, "HDMI" to 0x2B,
                "BASS_UP" to 0x4C, "BASS_DOWN" to 0x4D, "EQ" to 0x30
            )
        ),
        IrCodeset(
            id = "aud_bose_1",
            category = IrCategory.AUDIO,
            brand = "Bose",
            variantLabel = "Bose Solo / Soundbar",
            protocolLabel = "NECx 38kHz",
            egyptPriority = 6,
            buttonEncoders = necExtMap(
                0x5D, 0xB8,
                "POWER" to 0x4C, "MUTE" to 0x01, "VOL_UP" to 0x03, "VOL_DOWN" to 0x02,
                "INPUT" to 0x14, "BLUETOOTH" to 0x15, "BASS_UP" to 0x21, "BASS_DOWN" to 0x22, "EQ" to 0x24
            )
        ),
        IrCodeset(
            id = "aud_denon_1",
            category = IrCategory.AUDIO,
            brand = "Denon",
            variantLabel = "Denon AVR / Soundbar",
            protocolLabel = "SHARP15 38kHz",
            egyptPriority = 7,
            buttonEncoders = mapOf(
                "POWER" to { IrProtocols.sharp15(0x02, 0xE1) },
                "MUTE" to { IrProtocols.sharp15(0x02, 0xF0) },
                "VOL_UP" to { IrProtocols.sharp15(0x02, 0xF1) },
                "VOL_DOWN" to { IrProtocols.sharp15(0x02, 0xF2) },
                "INPUT" to { IrProtocols.sharp15(0x02, 0xC1) }
            )
        ),
        IrCodeset(
            id = "aud_philips_1",
            category = IrCategory.AUDIO,
            brand = "Philips",
            variantLabel = "Philips Soundbar (RC5)",
            protocolLabel = "RC5 36kHz",
            egyptPriority = 8,
            buttonEncoders = mapOf(
                "POWER" to { IrProtocols.rc5(0x10, 0x0C) },
                "MUTE" to { IrProtocols.rc5(0x10, 0x0D) },
                "VOL_UP" to { IrProtocols.rc5(0x10, 0x10) },
                "VOL_DOWN" to { IrProtocols.rc5(0x10, 0x11) },
                "INPUT" to { IrProtocols.rc5(0x10, 0x38) },
                "BASS_UP" to { IrProtocols.rc5(0x10, 0x16) },
                "BASS_DOWN" to { IrProtocols.rc5(0x10, 0x17) }
            )
        ),
        IrCodeset(
            id = "aud_tcl_1",
            category = IrCategory.AUDIO,
            brand = "TCL",
            variantLabel = "TCL Alto Soundbar",
            protocolLabel = "NEC 38kHz",
            egyptPriority = 9,
            buttonEncoders = necStdMap(
                0x0C,
                "POWER" to 0x01, "MUTE" to 0x02, "VOL_UP" to 0x03, "VOL_DOWN" to 0x04,
                "INPUT" to 0x05, "BLUETOOTH" to 0x06, "BASS_UP" to 0x07, "BASS_DOWN" to 0x08, "EQ" to 0x09
            )
        ),
        IrCodeset(
            id = "aud_pioneer_1",
            category = IrCategory.AUDIO,
            brand = "Pioneer",
            variantLabel = "Pioneer AVR / Audio",
            protocolLabel = "NEC 38kHz",
            egyptPriority = 10,
            buttonEncoders = necStdMap(
                0xA5,
                "POWER" to 0x1C, "MUTE" to 0x12, "VOL_UP" to 0x0A, "VOL_DOWN" to 0x0B,
                "INPUT" to 0x4E, "EQ" to 0x5E
            )
        )
    )

    // =========================================================================
    // 8. RGB LED STRIPS & IR LAMPS (Real 24-Key & 44-Key NEC Codes!)
    // =========================================================================
    private fun buildLedCodesets(): List<IrCodeset> = listOf(
        // Standard 24-Key RGB LED Strip (NEC addr 0x00 / 0x00FF)
        IrCodeset(
            id = "led_24key_00ff",
            category = IrCategory.LED,
            brand = "24-Key RGB Strip",
            variantLabel = "Standard 24-Key RGB Strip (0x00FF)",
            protocolLabel = "NEC 38kHz",
            egyptPriority = 1,
            buttonEncoders = led24KeyMap(0x00, 0xFF)
        ),
        // Standard 24-Key RGB LED Strip Variant 2 (NECx addr 0x00EF / 0xF7 MSB)
        IrCodeset(
            id = "led_24key_00ef",
            category = IrCategory.LED,
            brand = "24-Key RGB Strip",
            variantLabel = "24-Key RGB Strip Variant 2 (0x00EF)",
            protocolLabel = "NECx 38kHz",
            egyptPriority = 2,
            buttonEncoders = led24KeyMap(0x00, 0xEF)
        ),
        // Full 44-Key RGB LED Strip (NEC addr 0x00 / 0x00FF — ALL 44 keys!)
        IrCodeset(
            id = "led_44key_00ff",
            category = IrCategory.LED,
            brand = "44-Key RGB Strip",
            variantLabel = "Full 44-Key RGB Strip (0x00FF)",
            protocolLabel = "NEC 38kHz",
            egyptPriority = 3,
            buttonEncoders = led44KeyMap(0x00, 0xFF)
        ),
        // 44-Key RGB LED Strip Variant 2 (0x00EF)
        IrCodeset(
            id = "led_44key_00ef",
            category = IrCategory.LED,
            brand = "Magic LED Strip",
            variantLabel = "44-Key Magic/APA LED Strip (0x00EF)",
            protocolLabel = "NECx 38kHz",
            egyptPriority = 4,
            buttonEncoders = led44KeyMap(0x00, 0xEF)
        ),
        // RGB IR Bulb
        IrCodeset(
            id = "led_rgb_bulb",
            category = IrCategory.LED,
            brand = "RGB IR Bulb",
            variantLabel = "E27 RGB IR Smart Bulb",
            protocolLabel = "NEC 38kHz",
            egyptPriority = 5,
            buttonEncoders = led24KeyMap(0x00, 0xFF)
        ),
        // Yeelight / Xiaomi IR Ceiling Lamp
        IrCodeset(
            id = "led_yeelight_1",
            category = IrCategory.LED,
            brand = "Yeelight / Xiaomi Lamp",
            variantLabel = "IR Ceiling / Desk Lamp",
            protocolLabel = "NECx 38kHz",
            egyptPriority = 6,
            buttonEncoders = necExtMap(
                0x00, 0xBF,
                "ON" to 0x01, "OFF" to 0x02, "POWER" to 0x01,
                "BRIGHT_UP" to 0x05, "BRIGHT_DOWN" to 0x06,
                "WARM" to 0x07, "COOL" to 0x08, "NIGHT" to 0x09, "WHITE" to 0x0A
            )
        )
    )

    // =========================================================================
    // 9. DVD / BLU-RAY / STREAMING BOX
    // =========================================================================
    private fun buildMediaCodesets(): List<IrCodeset> = listOf(
        IrCodeset(
            id = "media_apple_tv",
            category = IrCategory.MEDIA,
            brand = "Apple TV",
            variantLabel = "Apple TV Aluminum IR (0x87EE)",
            protocolLabel = "APPLE_IR 38kHz",
            egyptPriority = 1,
            buttonEncoders = mapOf(
                "POWER" to { IrProtocols.appleTv(0x02) },
                "MENU" to { IrProtocols.appleTv(0x02) },
                "BACK" to { IrProtocols.appleTv(0x02) },
                "UP" to { IrProtocols.appleTv(0x0B) },
                "DOWN" to { IrProtocols.appleTv(0x0D) },
                "LEFT" to { IrProtocols.appleTv(0x08) },
                "RIGHT" to { IrProtocols.appleTv(0x07) },
                "OK" to { IrProtocols.appleTv(0x04) },
                "PLAY" to { IrProtocols.appleTv(0x5E) },
                "PAUSE" to { IrProtocols.appleTv(0x5E) },
                "HOME" to { IrProtocols.appleTv(0x02) }
            )
        ),
        IrCodeset(
            id = "media_mibox_1",
            category = IrCategory.MEDIA,
            brand = "Mi Box / Android TV",
            variantLabel = "Xiaomi Mi Box / Android TV Box",
            protocolLabel = "NECx 38kHz",
            egyptPriority = 2,
            buttonEncoders = necExtMap(
                0x00, 0xBF,
                "POWER" to 0x0D, "HOME" to 0x14, "BACK" to 0x0A, "MENU" to 0x16,
                "UP" to 0x40, "DOWN" to 0x41, "LEFT" to 0x07, "RIGHT" to 0x06,
                "OK" to 0x15, "VOL_UP" to 0x44, "VOL_DOWN" to 0x43, "MUTE" to 0x0E,
                "PLAY" to 0x1B, "PAUSE" to 0x1B
            )
        ),
        IrCodeset(
            id = "media_sony_dvd",
            category = IrCategory.MEDIA,
            brand = "Sony DVD/Blu-ray",
            variantLabel = "Sony Blu-ray / DVD (SIRC-20)",
            protocolLabel = "SONY_SIRC20 40kHz",
            egyptPriority = 3,
            buttonEncoders = mapOf(
                "POWER" to { IrProtocols.sonySirc20(0x1A, 0xE2, 0x15) },
                "PLAY" to { IrProtocols.sonySirc20(0x1A, 0xE2, 0x32) },
                "PAUSE" to { IrProtocols.sonySirc20(0x1A, 0xE2, 0x39) },
                "STOP" to { IrProtocols.sonySirc20(0x1A, 0xE2, 0x38) },
                "REW" to { IrProtocols.sonySirc20(0x1A, 0xE2, 0x33) },
                "FWD" to { IrProtocols.sonySirc20(0x1A, 0xE2, 0x34) },
                "PREV" to { IrProtocols.sonySirc20(0x1A, 0xE2, 0x30) },
                "NEXT" to { IrProtocols.sonySirc20(0x1A, 0xE2, 0x31) },
                "EJECT" to { IrProtocols.sonySirc20(0x1A, 0xE2, 0x16) },
                "MENU" to { IrProtocols.sonySirc20(0x1A, 0xE2, 0x1B) },
                "HOME" to { IrProtocols.sonySirc20(0x1A, 0xE2, 0x42) },
                "BACK" to { IrProtocols.sonySirc20(0x1A, 0xE2, 0x43) },
                "UP" to { IrProtocols.sonySirc20(0x1A, 0xE2, 0x39) },
                "DOWN" to { IrProtocols.sonySirc20(0x1A, 0xE2, 0x3A) },
                "LEFT" to { IrProtocols.sonySirc20(0x1A, 0xE2, 0x3B) },
                "RIGHT" to { IrProtocols.sonySirc20(0x1A, 0xE2, 0x3C) },
                "OK" to { IrProtocols.sonySirc20(0x1A, 0xE2, 0x3D) }
            )
        ),
        IrCodeset(
            id = "media_lg_dvd",
            category = IrCategory.MEDIA,
            brand = "LG DVD/Blu-ray",
            variantLabel = "LG Blu-ray / DVD",
            protocolLabel = "NECx 38kHz",
            egyptPriority = 4,
            buttonEncoders = necExtMap(
                0x2D, 0x2D,
                "POWER" to 0x30, "PLAY" to 0x31, "PAUSE" to 0x32, "STOP" to 0x33,
                "REW" to 0x34, "FWD" to 0x35, "PREV" to 0x36, "NEXT" to 0x37,
                "EJECT" to 0x38, "MENU" to 0x39, "HOME" to 0x3A, "BACK" to 0x3B,
                "UP" to 0x40, "DOWN" to 0x41, "LEFT" to 0x42, "RIGHT" to 0x43, "OK" to 0x44
            )
        ),
        IrCodeset(
            id = "media_samsung_dvd",
            category = IrCategory.MEDIA,
            brand = "Samsung DVD",
            variantLabel = "Samsung DVD / Blu-ray",
            protocolLabel = "SAMSUNG32 38kHz",
            egyptPriority = 5,
            buttonEncoders = samsungStdMap(
                0x30, 0x30,
                "POWER" to 0x00, "PLAY" to 0x47, "PAUSE" to 0x4A, "STOP" to 0x46,
                "REW" to 0x45, "FWD" to 0x48, "PREV" to 0x41, "NEXT" to 0x42,
                "EJECT" to 0x01, "MENU" to 0x1A, "HOME" to 0x79, "BACK" to 0x58,
                "UP" to 0x60, "DOWN" to 0x61, "LEFT" to 0x65, "RIGHT" to 0x62, "OK" to 0x68
            )
        ),
        IrCodeset(
            id = "media_panasonic_dvd",
            category = IrCategory.MEDIA,
            brand = "Panasonic DVD",
            variantLabel = "Panasonic DVD / Blu-ray",
            protocolLabel = "PANASONIC 36.7kHz",
            egyptPriority = 6,
            buttonEncoders = mapOf(
                "POWER" to { IrProtocols.panasonicKaseikyo(0xB0, 0x00, 0x3D) },
                "PLAY" to { IrProtocols.panasonicKaseikyo(0xB0, 0x00, 0x0A) },
                "PAUSE" to { IrProtocols.panasonicKaseikyo(0xB0, 0x00, 0x06) },
                "STOP" to { IrProtocols.panasonicKaseikyo(0xB0, 0x00, 0x00) },
                "REW" to { IrProtocols.panasonicKaseikyo(0xB0, 0x00, 0x02) },
                "FWD" to { IrProtocols.panasonicKaseikyo(0xB0, 0x00, 0x03) },
                "EJECT" to { IrProtocols.panasonicKaseikyo(0xB0, 0x00, 0x01) },
                "MENU" to { IrProtocols.panasonicKaseikyo(0xB0, 0x00, 0x80) },
                "OK" to { IrProtocols.panasonicKaseikyo(0xB0, 0x00, 0x82) }
            )
        )
    )

    // =========================================================================
    // Protocol Map Builders (Full Complete Button Maps)
    // =========================================================================
    private fun necMsbMap(vararg pairs: Pair<String, Long>): Map<String, () -> IrSignal> =
        pairs.associate { (k, v) -> k to { IrProtocols.necMsb32(v) } }

    private fun samsungMsbMap(vararg pairs: Pair<String, Long>): Map<String, () -> IrSignal> =
        pairs.associate { (k, v) -> k to { IrProtocols.samsungMsb32(v) } }

    private fun samsungStdMap(addr: Int, sub: Int, vararg pairs: Pair<String, Int>): Map<String, () -> IrSignal> =
        pairs.associate { (k, cmd) -> k to { IrProtocols.samsung32(addr, sub, cmd) } }

    private fun necStdMap(addr: Int, vararg pairs: Pair<String, Int>): Map<String, () -> IrSignal> =
        pairs.associate { (k, cmd) -> k to { IrProtocols.nec(addr, cmd) } }

    private fun necExtMap(addrLow: Int, addrHigh: Int, vararg pairs: Pair<String, Int>): Map<String, () -> IrSignal> =
        pairs.associate { (k, cmd) -> k to { IrProtocols.necExt(addrLow, addrHigh, cmd) } }

    private fun toshibaStyleNecTv(addr: Int): Map<String, () -> IrSignal> = necStdMap(
        addr,
        "POWER" to 0x12, "MUTE" to 0x10, "VOL_UP" to 0x1A, "VOL_DOWN" to 0x1E,
        "CH_UP" to 0x1B, "CH_DOWN" to 0x1F, "INPUT" to 0x0F, "HDMI_1" to 0x4E,
        "HDMI_2" to 0x4F, "HOME" to 0x5E, "MENU" to 0x5B, "SETTINGS" to 0x5B,
        "BACK" to 0x23, "EXIT" to 0x26, "UP" to 0x19, "DOWN" to 0x1D,
        "LEFT" to 0x42, "RIGHT" to 0x40, "OK" to 0x21, "INFO" to 0x1C,
        "EPG" to 0x27, "CH_LIST" to 0x5D,
        "NUM_0" to 0x00, "NUM_1" to 0x01, "NUM_2" to 0x02, "NUM_3" to 0x03,
        "NUM_4" to 0x04, "NUM_5" to 0x05, "NUM_6" to 0x06, "NUM_7" to 0x07,
        "NUM_8" to 0x08, "NUM_9" to 0x09,
        "RED" to 0x48, "GREEN" to 0x49, "YELLOW" to 0x4A, "BLUE" to 0x4B,
        "PLAY" to 0x50, "PAUSE" to 0x51, "STOP" to 0x52, "REW" to 0x53, "FWD" to 0x54,
        "SUBTITLE" to 0x55, "ASPECT" to 0x56, "SLEEP" to 0x15, "YOUTUBE" to 0x5C, "NETFLIX" to 0x5F
    )

    private fun mstarNecTv(addrLow: Int, addrHigh: Int): Map<String, () -> IrSignal> = necExtMap(
        addrLow, addrHigh,
        "POWER" to 0x0D, "MUTE" to 0x0E, "VOL_UP" to 0x44, "VOL_DOWN" to 0x43,
        "CH_UP" to 0x48, "CH_DOWN" to 0x49, "INPUT" to 0x12, "HDMI_1" to 0x52,
        "HDMI_2" to 0x53, "HOME" to 0x14, "MENU" to 0x16, "SETTINGS" to 0x16,
        "BACK" to 0x0A, "EXIT" to 0x1B, "UP" to 0x40, "DOWN" to 0x41,
        "LEFT" to 0x07, "RIGHT" to 0x06, "OK" to 0x15, "INFO" to 0x10,
        "EPG" to 0x1E, "CH_LIST" to 0x1F,
        "NUM_0" to 0x00, "NUM_1" to 0x01, "NUM_2" to 0x02, "NUM_3" to 0x03,
        "NUM_4" to 0x04, "NUM_5" to 0x05, "NUM_6" to 0x06, "NUM_7" to 0x07,
        "NUM_8" to 0x08, "NUM_9" to 0x09,
        "RED" to 0x4C, "GREEN" to 0x4D, "YELLOW" to 0x4E, "BLUE" to 0x4F,
        "PLAY" to 0x54, "PAUSE" to 0x55, "STOP" to 0x56, "REW" to 0x57, "FWD" to 0x58,
        "SUBTITLE" to 0x59, "ASPECT" to 0x5A, "SLEEP" to 0x13
    )

    private fun genericEgyptNecTv(addr: Int): Map<String, () -> IrSignal> = necStdMap(
        addr,
        "POWER" to 0x01, "MUTE" to 0x02, "VOL_UP" to 0x03, "VOL_DOWN" to 0x04,
        "CH_UP" to 0x05, "CH_DOWN" to 0x06, "INPUT" to 0x07, "HDMI_1" to 0x20,
        "HDMI_2" to 0x21, "HOME" to 0x08, "MENU" to 0x09, "SETTINGS" to 0x09,
        "BACK" to 0x0A, "EXIT" to 0x0B, "UP" to 0x0C, "DOWN" to 0x0D,
        "LEFT" to 0x0E, "RIGHT" to 0x0F, "OK" to 0x10, "INFO" to 0x11,
        "EPG" to 0x12, "CH_LIST" to 0x13,
        "NUM_0" to 0x14, "NUM_1" to 0x15, "NUM_2" to 0x16, "NUM_3" to 0x17,
        "NUM_4" to 0x18, "NUM_5" to 0x19, "NUM_6" to 0x1A, "NUM_7" to 0x1B,
        "NUM_8" to 0x1C, "NUM_9" to 0x1D,
        "RED" to 0x22, "GREEN" to 0x23, "YELLOW" to 0x24, "BLUE" to 0x25,
        "PLAY" to 0x26, "PAUSE" to 0x27, "STOP" to 0x28, "REW" to 0x29, "FWD" to 0x2A,
        "SUBTITLE" to 0x2B, "ASPECT" to 0x2C, "SLEEP" to 0x2D
    )

    private fun tclNecTv(): Map<String, () -> IrSignal> = necExtMap(
        0x0C, 0xF3,
        "POWER" to 0xD5, "MUTE" to 0xC0, "VOL_UP" to 0xD0, "VOL_DOWN" to 0xD1,
        "CH_UP" to 0xD2, "CH_DOWN" to 0xD3, "INPUT" to 0xC3, "HDMI_1" to 0x90,
        "HOME" to 0xF7, "MENU" to 0xF0, "SETTINGS" to 0xF0, "BACK" to 0xD8, "EXIT" to 0xF9,
        "UP" to 0xA6, "DOWN" to 0xA7, "LEFT" to 0xA9, "RIGHT" to 0xA8, "OK" to 0x0B,
        "INFO" to 0xC4, "EPG" to 0xE5, "CH_LIST" to 0xE6,
        "NUM_0" to 0xCF, "NUM_1" to 0xCE, "NUM_2" to 0xCD, "NUM_3" to 0xCC,
        "NUM_4" to 0xCB, "NUM_5" to 0xCA, "NUM_6" to 0xC9, "NUM_7" to 0xC8,
        "NUM_8" to 0xC7, "NUM_9" to 0xC6,
        "RED" to 0xB0, "GREEN" to 0xB1, "YELLOW" to 0xB2, "BLUE" to 0xB3,
        "PLAY" to 0xE0, "PAUSE" to 0xE1, "STOP" to 0xE2, "NETFLIX" to 0x52, "YOUTUBE" to 0x53
    )

    private fun hisenseNecTv(): Map<String, () -> IrSignal> = necExtMap(
        0x00, 0xBF,
        "POWER" to 0x0D, "MUTE" to 0x0E, "VOL_UP" to 0x44, "VOL_DOWN" to 0x43,
        "CH_UP" to 0x48, "CH_DOWN" to 0x49, "INPUT" to 0x12, "HDMI_1" to 0x52,
        "HOME" to 0x14, "MENU" to 0x16, "SETTINGS" to 0x16, "BACK" to 0x4A, "EXIT" to 0x1B,
        "UP" to 0x16, "DOWN" to 0x17, "LEFT" to 0x19, "RIGHT" to 0x18, "OK" to 0x15,
        "INFO" to 0x10, "EPG" to 0x1E, "CH_LIST" to 0x1F,
        "NUM_0" to 0x00, "NUM_1" to 0x01, "NUM_2" to 0x02, "NUM_3" to 0x03,
        "NUM_4" to 0x04, "NUM_5" to 0x05, "NUM_6" to 0x06, "NUM_7" to 0x07,
        "NUM_8" to 0x08, "NUM_9" to 0x09,
        "RED" to 0x4C, "GREEN" to 0x4D, "YELLOW" to 0x4E, "BLUE" to 0x4F,
        "PLAY" to 0x54, "PAUSE" to 0x55, "STOP" to 0x56, "NETFLIX" to 0x5B, "YOUTUBE" to 0x5C
    )

    private fun sonyBraviaTvMap(): Map<String, () -> IrSignal> = mapOf(
        "POWER" to { IrProtocols.sonySirc12(1, 21) },
        "POWER_ON" to { IrProtocols.sonySirc12(1, 46) },
        "POWER_OFF" to { IrProtocols.sonySirc12(1, 47) },
        "MUTE" to { IrProtocols.sonySirc12(1, 20) },
        "VOL_UP" to { IrProtocols.sonySirc12(1, 18) },
        "VOL_DOWN" to { IrProtocols.sonySirc12(1, 19) },
        "CH_UP" to { IrProtocols.sonySirc12(1, 16) },
        "CH_DOWN" to { IrProtocols.sonySirc12(1, 17) },
        "INPUT" to { IrProtocols.sonySirc12(1, 37) },
        "HDMI_1" to { IrProtocols.sonySirc15(26, 90) },
        "HDMI_2" to { IrProtocols.sonySirc15(26, 91) },
        "HDMI_3" to { IrProtocols.sonySirc15(26, 92) },
        "HOME" to { IrProtocols.sonySirc12(1, 96) },
        "MENU" to { IrProtocols.sonySirc12(1, 96) },
        "SETTINGS" to { IrProtocols.sonySirc15(164, 54) },
        "BACK" to { IrProtocols.sonySirc15(151, 35) },
        "EXIT" to { IrProtocols.sonySirc12(1, 99) },
        "UP" to { IrProtocols.sonySirc12(1, 116) },
        "DOWN" to { IrProtocols.sonySirc12(1, 117) },
        "LEFT" to { IrProtocols.sonySirc12(1, 52) },
        "RIGHT" to { IrProtocols.sonySirc12(1, 51) },
        "OK" to { IrProtocols.sonySirc12(1, 101) },
        "INFO" to { IrProtocols.sonySirc12(1, 58) },
        "EPG" to { IrProtocols.sonySirc15(164, 91) },
        "NUM_1" to { IrProtocols.sonySirc12(1, 0) },
        "NUM_2" to { IrProtocols.sonySirc12(1, 1) },
        "NUM_3" to { IrProtocols.sonySirc12(1, 2) },
        "NUM_4" to { IrProtocols.sonySirc12(1, 3) },
        "NUM_5" to { IrProtocols.sonySirc12(1, 4) },
        "NUM_6" to { IrProtocols.sonySirc12(1, 5) },
        "NUM_7" to { IrProtocols.sonySirc12(1, 6) },
        "NUM_8" to { IrProtocols.sonySirc12(1, 7) },
        "NUM_9" to { IrProtocols.sonySirc12(1, 8) },
        "NUM_0" to { IrProtocols.sonySirc12(1, 9) },
        "PLAY" to { IrProtocols.sonySirc15(151, 26) },
        "PAUSE" to { IrProtocols.sonySirc15(151, 25) },
        "STOP" to { IrProtocols.sonySirc15(151, 24) },
        "SUBTITLE" to { IrProtocols.sonySirc15(151, 40) },
        "ASPECT" to { IrProtocols.sonySirc15(164, 61) },
        "SLEEP" to { IrProtocols.sonySirc12(1, 54) }
    )

    private fun sharp15TvMap(): Map<String, () -> IrSignal> = mapOf(
        "POWER" to { IrProtocols.sharp15(1, 0x16) },
        "MUTE" to { IrProtocols.sharp15(1, 0x17) },
        "VOL_UP" to { IrProtocols.sharp15(1, 0x14) },
        "VOL_DOWN" to { IrProtocols.sharp15(1, 0x15) },
        "CH_UP" to { IrProtocols.sharp15(1, 0x11) },
        "CH_DOWN" to { IrProtocols.sharp15(1, 0x12) },
        "INPUT" to { IrProtocols.sharp15(1, 0x13) },
        "HOME" to { IrProtocols.sharp15(1, 0x57) },
        "MENU" to { IrProtocols.sharp15(1, 0x57) },
        "BACK" to { IrProtocols.sharp15(1, 0xE4) },
        "EXIT" to { IrProtocols.sharp15(1, 0xF5) },
        "UP" to { IrProtocols.sharp15(1, 0x58) },
        "DOWN" to { IrProtocols.sharp15(1, 0x59) },
        "LEFT" to { IrProtocols.sharp15(1, 0x5A) },
        "RIGHT" to { IrProtocols.sharp15(1, 0x5B) },
        "OK" to { IrProtocols.sharp15(1, 0x52) },
        "INFO" to { IrProtocols.sharp15(1, 0x1B) },
        "NUM_0" to { IrProtocols.sharp15(1, 0x0A) },
        "NUM_1" to { IrProtocols.sharp15(1, 0x01) },
        "NUM_2" to { IrProtocols.sharp15(1, 0x02) },
        "NUM_3" to { IrProtocols.sharp15(1, 0x03) },
        "NUM_4" to { IrProtocols.sharp15(1, 0x04) },
        "NUM_5" to { IrProtocols.sharp15(1, 0x05) },
        "NUM_6" to { IrProtocols.sharp15(1, 0x06) },
        "NUM_7" to { IrProtocols.sharp15(1, 0x07) },
        "NUM_8" to { IrProtocols.sharp15(1, 0x08) },
        "NUM_9" to { IrProtocols.sharp15(1, 0x09) }
    )

    private fun philipsRc6TvMap(): Map<String, () -> IrSignal> = mapOf(
        "POWER" to { IrProtocols.rc6(0, 0x0C) },
        "MUTE" to { IrProtocols.rc6(0, 0x0D) },
        "VOL_UP" to { IrProtocols.rc6(0, 0x10) },
        "VOL_DOWN" to { IrProtocols.rc6(0, 0x11) },
        "CH_UP" to { IrProtocols.rc6(0, 0x20) },
        "CH_DOWN" to { IrProtocols.rc6(0, 0x21) },
        "INPUT" to { IrProtocols.rc6(0, 0x38) },
        "HOME" to { IrProtocols.rc6(0, 0x54) },
        "MENU" to { IrProtocols.rc6(0, 0x54) },
        "SETTINGS" to { IrProtocols.rc6(0, 0xBF) },
        "BACK" to { IrProtocols.rc6(0, 0x0A) },
        "EXIT" to { IrProtocols.rc6(0, 0x9F) },
        "UP" to { IrProtocols.rc6(0, 0x58) },
        "DOWN" to { IrProtocols.rc6(0, 0x59) },
        "LEFT" to { IrProtocols.rc6(0, 0x5A) },
        "RIGHT" to { IrProtocols.rc6(0, 0x5B) },
        "OK" to { IrProtocols.rc6(0, 0x5C) },
        "INFO" to { IrProtocols.rc6(0, 0x0F) },
        "EPG" to { IrProtocols.rc6(0, 0xCC) },
        "NUM_0" to { IrProtocols.rc6(0, 0x00) },
        "NUM_1" to { IrProtocols.rc6(0, 0x01) },
        "NUM_2" to { IrProtocols.rc6(0, 0x02) },
        "NUM_3" to { IrProtocols.rc6(0, 0x03) },
        "NUM_4" to { IrProtocols.rc6(0, 0x04) },
        "NUM_5" to { IrProtocols.rc6(0, 0x05) },
        "NUM_6" to { IrProtocols.rc6(0, 0x06) },
        "NUM_7" to { IrProtocols.rc6(0, 0x07) },
        "NUM_8" to { IrProtocols.rc6(0, 0x08) },
        "NUM_9" to { IrProtocols.rc6(0, 0x09) },
        "RED" to { IrProtocols.rc6(0, 0x6D) },
        "GREEN" to { IrProtocols.rc6(0, 0x6E) },
        "YELLOW" to { IrProtocols.rc6(0, 0x6F) },
        "BLUE" to { IrProtocols.rc6(0, 0x70) },
        "PLAY" to { IrProtocols.rc6(0, 0x2C) },
        "PAUSE" to { IrProtocols.rc6(0, 0x30) },
        "STOP" to { IrProtocols.rc6(0, 0x31) }
    )

    private fun philipsRc5TvMap(): Map<String, () -> IrSignal> = mapOf(
        "POWER" to { IrProtocols.rc5(0, 0x0C) },
        "MUTE" to { IrProtocols.rc5(0, 0x0D) },
        "VOL_UP" to { IrProtocols.rc5(0, 0x10) },
        "VOL_DOWN" to { IrProtocols.rc5(0, 0x11) },
        "CH_UP" to { IrProtocols.rc5(0, 0x20) },
        "CH_DOWN" to { IrProtocols.rc5(0, 0x21) },
        "INPUT" to { IrProtocols.rc5(0, 0x38) },
        "MENU" to { IrProtocols.rc5(0, 0x3B) },
        "HOME" to { IrProtocols.rc5(0, 0x3B) },
        "BACK" to { IrProtocols.rc5(0, 0x22) },
        "UP" to { IrProtocols.rc5(0, 0x10) },
        "DOWN" to { IrProtocols.rc5(0, 0x11) },
        "LEFT" to { IrProtocols.rc5(0, 0x15) },
        "RIGHT" to { IrProtocols.rc5(0, 0x16) },
        "OK" to { IrProtocols.rc5(0, 0x17) },
        "INFO" to { IrProtocols.rc5(0, 0x0F) },
        "NUM_0" to { IrProtocols.rc5(0, 0x00) },
        "NUM_1" to { IrProtocols.rc5(0, 0x01) },
        "NUM_2" to { IrProtocols.rc5(0, 0x02) },
        "NUM_3" to { IrProtocols.rc5(0, 0x03) },
        "NUM_4" to { IrProtocols.rc5(0, 0x04) },
        "NUM_5" to { IrProtocols.rc5(0, 0x05) },
        "NUM_6" to { IrProtocols.rc5(0, 0x06) },
        "NUM_7" to { IrProtocols.rc5(0, 0x07) },
        "NUM_8" to { IrProtocols.rc5(0, 0x08) },
        "NUM_9" to { IrProtocols.rc5(0, 0x09) }
    )

    private fun panasonicTvMap(): Map<String, () -> IrSignal> = mapOf(
        "POWER" to { IrProtocols.panasonicKaseikyo(0x80, 0x00, 0x3D) },
        "MUTE" to { IrProtocols.panasonicKaseikyo(0x80, 0x00, 0x32) },
        "VOL_UP" to { IrProtocols.panasonicKaseikyo(0x80, 0x00, 0x20) },
        "VOL_DOWN" to { IrProtocols.panasonicKaseikyo(0x80, 0x00, 0x21) },
        "CH_UP" to { IrProtocols.panasonicKaseikyo(0x80, 0x00, 0x34) },
        "CH_DOWN" to { IrProtocols.panasonicKaseikyo(0x80, 0x00, 0x35) },
        "INPUT" to { IrProtocols.panasonicKaseikyo(0x80, 0x00, 0x05) },
        "HOME" to { IrProtocols.panasonicKaseikyo(0x80, 0x00, 0x4A) },
        "MENU" to { IrProtocols.panasonicKaseikyo(0x80, 0x00, 0x4A) },
        "BACK" to { IrProtocols.panasonicKaseikyo(0x80, 0x00, 0xD4) },
        "EXIT" to { IrProtocols.panasonicKaseikyo(0x80, 0x00, 0xD3) },
        "UP" to { IrProtocols.panasonicKaseikyo(0x80, 0x00, 0x4A) },
        "DOWN" to { IrProtocols.panasonicKaseikyo(0x80, 0x00, 0x4B) },
        "LEFT" to { IrProtocols.panasonicKaseikyo(0x80, 0x00, 0x4E) },
        "RIGHT" to { IrProtocols.panasonicKaseikyo(0x80, 0x00, 0x4F) },
        "OK" to { IrProtocols.panasonicKaseikyo(0x80, 0x00, 0x49) },
        "INFO" to { IrProtocols.panasonicKaseikyo(0x80, 0x00, 0x39) },
        "NUM_0" to { IrProtocols.panasonicKaseikyo(0x80, 0x00, 0x19) },
        "NUM_1" to { IrProtocols.panasonicKaseikyo(0x80, 0x00, 0x10) },
        "NUM_2" to { IrProtocols.panasonicKaseikyo(0x80, 0x00, 0x11) },
        "NUM_3" to { IrProtocols.panasonicKaseikyo(0x80, 0x00, 0x12) },
        "NUM_4" to { IrProtocols.panasonicKaseikyo(0x80, 0x00, 0x13) },
        "NUM_5" to { IrProtocols.panasonicKaseikyo(0x80, 0x00, 0x14) },
        "NUM_6" to { IrProtocols.panasonicKaseikyo(0x80, 0x00, 0x15) },
        "NUM_7" to { IrProtocols.panasonicKaseikyo(0x80, 0x00, 0x16) },
        "NUM_8" to { IrProtocols.panasonicKaseikyo(0x80, 0x00, 0x17) },
        "NUM_9" to { IrProtocols.panasonicKaseikyo(0x80, 0x00, 0x18) }
    )

    private fun jvcTvMap(): Map<String, () -> IrSignal> = mapOf(
        "POWER" to { IrProtocols.jvc(0x03, 0x17) },
        "MUTE" to { IrProtocols.jvc(0x03, 0x1C) },
        "VOL_UP" to { IrProtocols.jvc(0x03, 0x1E) },
        "VOL_DOWN" to { IrProtocols.jvc(0x03, 0x1F) },
        "CH_UP" to { IrProtocols.jvc(0x03, 0x19) },
        "CH_DOWN" to { IrProtocols.jvc(0x03, 0x18) },
        "INPUT" to { IrProtocols.jvc(0x03, 0x13) },
        "MENU" to { IrProtocols.jvc(0x03, 0x2E) },
        "HOME" to { IrProtocols.jvc(0x03, 0x2E) },
        "BACK" to { IrProtocols.jvc(0x03, 0x2F) },
        "UP" to { IrProtocols.jvc(0x03, 0x2A) },
        "DOWN" to { IrProtocols.jvc(0x03, 0x2B) },
        "LEFT" to { IrProtocols.jvc(0x03, 0x2C) },
        "RIGHT" to { IrProtocols.jvc(0x03, 0x2D) },
        "OK" to { IrProtocols.jvc(0x03, 0x29) },
        "INFO" to { IrProtocols.jvc(0x03, 0x04) },
        "NUM_0" to { IrProtocols.jvc(0x03, 0x20) },
        "NUM_1" to { IrProtocols.jvc(0x03, 0x21) },
        "NUM_2" to { IrProtocols.jvc(0x03, 0x22) },
        "NUM_3" to { IrProtocols.jvc(0x03, 0x23) },
        "NUM_4" to { IrProtocols.jvc(0x03, 0x24) },
        "NUM_5" to { IrProtocols.jvc(0x03, 0x25) },
        "NUM_6" to { IrProtocols.jvc(0x03, 0x26) },
        "NUM_7" to { IrProtocols.jvc(0x03, 0x27) },
        "NUM_8" to { IrProtocols.jvc(0x03, 0x28) },
        "NUM_9" to { IrProtocols.jvc(0x03, 0x29) }
    )

    private fun egyptReceiverMap(addrLow: Int, addrHigh: Int): Map<String, () -> IrSignal> = necExtMap(
        addrLow, addrHigh,
        "POWER" to 0x00, "MUTE" to 0x01, "VOL_UP" to 0x1A, "VOL_DOWN" to 0x1E,
        "CH_UP" to 0x1B, "CH_DOWN" to 0x1F, "UP" to 0x0B, "DOWN" to 0x0E,
        "LEFT" to 0x10, "RIGHT" to 0x11, "OK" to 0x0D, "MENU" to 0x12,
        "EXIT" to 0x13, "BACK" to 0x13, "INFO" to 0x14, "EPG" to 0x15,
        "FAV" to 0x16, "SAT" to 0x17, "AUDIO" to 0x18, "SUBTITLE" to 0x19,
        "TV_RADIO" to 0x1C, "REC" to 0x1D, "PLAY" to 0x20, "PAUSE" to 0x21,
        "RED" to 0x40, "GREEN" to 0x41, "YELLOW" to 0x42, "BLUE" to 0x43,
        "NUM_0" to 0x0A, "NUM_1" to 0x02, "NUM_2" to 0x03, "NUM_3" to 0x04,
        "NUM_4" to 0x05, "NUM_5" to 0x06, "NUM_6" to 0x07, "NUM_7" to 0x08,
        "NUM_8" to 0x09, "NUM_9" to 0x0C
    )

    private fun led24KeyMap(addrLow: Int, addrHigh: Int): Map<String, () -> IrSignal> = necExtMap(
        addrLow, addrHigh,
        "BRIGHT_UP" to 0x00, "BRIGHT_DOWN" to 0x01, "OFF" to 0x02, "ON" to 0x03, "POWER" to 0x03,
        "RED" to 0x04, "GREEN" to 0x05, "BLUE" to 0x06, "WHITE" to 0x07,
        "ORANGE" to 0x08, "LIGHT_GREEN" to 0x09, "DARK_BLUE" to 0x0A, "FLASH" to 0x0B,
        "AMBER" to 0x0C, "CYAN" to 0x0D, "PURPLE" to 0x0E, "STROBE" to 0x0F,
        "YELLOW_ORANGE" to 0x10, "TEAL" to 0x11, "MAGENTA" to 0x12, "FADE" to 0x13,
        "YELLOW" to 0x14, "SKY_BLUE" to 0x15, "PINK" to 0x16, "SMOOTH" to 0x17
    )

    private fun led44KeyMap(addrLow: Int, addrHigh: Int): Map<String, () -> IrSignal> = necExtMap(
        addrLow, addrHigh,
        "BRIGHT_UP" to 0x5C, "BRIGHT_DOWN" to 0x5D, "PAUSE" to 0x41, "ON" to 0x40, "POWER" to 0x40, "OFF" to 0x40,
        "RED" to 0x58, "GREEN" to 0x59, "BLUE" to 0x45, "WHITE" to 0x44,
        "ORANGE" to 0x54, "LIGHT_GREEN" to 0x55, "DARK_BLUE" to 0x49, "WARM_WHITE" to 0x48,
        "AMBER" to 0x50, "CYAN" to 0x51, "PURPLE" to 0x4D, "COOL_WHITE" to 0x4C,
        "YELLOW_ORANGE" to 0x1C, "TEAL" to 0x1D, "MAGENTA" to 0x1E, "PINK" to 0x1F,
        "YELLOW" to 0x18, "SKY_BLUE" to 0x19, "VIOLET" to 0x1A, "ICE_BLUE" to 0x1B,
        "R_UP" to 0x14, "G_UP" to 0x15, "B_UP" to 0x16, "QUICK" to 0x17,
        "R_DOWN" to 0x10, "G_DOWN" to 0x11, "B_DOWN" to 0x12, "SLOW" to 0x13,
        "DIY_1" to 0x0C, "DIY_2" to 0x0D, "DIY_3" to 0x0E, "AUTO" to 0x0F,
        "DIY_4" to 0x08, "DIY_5" to 0x09, "DIY_6" to 0x0A, "FLASH" to 0x0B,
        "JUMP_3" to 0x04, "JUMP_7" to 0x05, "FADE_3" to 0x06, "FADE_7" to 0x07,
        "STROBE" to 0x05, "FADE" to 0x06, "SMOOTH" to 0x07
    )
}
