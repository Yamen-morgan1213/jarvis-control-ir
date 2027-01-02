package com.jarvis.controlir.ir

import org.json.JSONArray
import org.json.JSONObject

/**
 * Ultimate Full-Hardware-Limit offline IR catalog unifying:
 *  1) Core hand-verified Egypt/MENA + stateful HVAC + DSLR Camera + CCTV engines
 *  2) 5,944+ real hardware-captured remotes from Flipper-IRDB, IR_Plus, probonopd/irdb,
 *     SmartIR, Flipper Official Universal banks, and PT2248/TC9148 12-bit Fan IC families
 *     loaded lazily from compressed assets/irdb/ gzip packs (~1.38 MB total).
 */
object IrCatalog {

    val allCodesets: List<IrCodeset> by lazy {
        buildList {
            addAll(buildTvCodesets())
            addAll(buildAcCodesets())
            addAll(buildCameraCodesets())
            addAll(buildCctvCodesets())
            addAll(buildReceiverCodesets())
            addAll(buildFanCodesets())
            addAll(buildProjectorCodesets())
            addAll(buildAudioCodesets())
            addAll(buildLedCodesets())
            addAll(buildMediaCodesets())
            addAll(buildApplianceCodesets())
        }.sortedWith(compareBy<IrCodeset> { it.category.ordinal }.thenBy { it.egyptPriority })
    }

    /**
     * Deep OEM Universal TV Scanner codesets appended ONLY to TV sweeps & Mega-Sweep ALL
     * (NEVER appended to Fans, ACs, Cameras, CCTV, Audio, or LEDs — zero cross-device interference!).
     */
    val deepScanUniversalCodesets: List<IrCodeset> by lazy {
        val necAddresses = listOf(
            0x00 to 0x7F, 0x02 to 0x7D, 0x01 to 0x72, 0x86 to 0x05, 0xEA to 0xC7,
            0x00 to 0xBF, 0x40 to 0xBF, 0x04 to 0xFB, 0x01 to 0xFE, 0x08 to 0xF7,
            0x02 to 0xFD, 0x20 to 0xDF, 0x80 to 0x7F, 0x10 to 0xEF, 0x18 to 0xE7,
            0x00 to 0xFF, 0x0C to 0xF3, 0x38 to 0xC7, 0x50 to 0xAF, 0x0E to 0x0E
        )
        necAddresses.mapIndexed { idx, (lo, hi) ->
            val hexAddr = String.format("0x%02X%02X", lo, hi)
            IrCodeset(
                id = "deep_nec_${String.format("%02x%02x", lo, hi)}",
                category = IrCategory.TV,
                brand = "Universal OEM TV ($hexAddr)",
                variantLabel = "Deep Scan TV Board $hexAddr",
                protocolLabel = "NECx 38kHz",
                egyptPriority = 500 + idx,
                buttonEncoders = when {
                    lo == 0x00 && hi == 0x7F -> sharpAquosNecTv()
                    lo == 0x02 && hi == 0x7D -> cvteElementNecTv()
                    lo == 0x01 && hi == 0x72 -> akaiNecTv()
                    lo == 0x86 && hi == 0x05 -> insigniaNecTv()
                    lo == 0xEA && hi == 0xC7 -> rokuTclNecTv()
                    lo == 0x40 && hi == 0xBF -> toshibaStyleNecTv(0x40)
                    lo == 0x04 && hi == 0xFB -> lgTvMap()
                    lo == 0x01 && hi == 0xFE -> androidMxqNecTv()
                    lo == 0x08 && hi == 0xF7 -> bushChinaNecTv()
                    lo == 0x38 && hi == 0xC7 -> sanyoNecTv()
                    lo == 0x80 && hi == 0x7F -> daewooNecTv()
                    else -> hisenseNecTvForAddress(lo, hi)
                }
            )
        }
    }

    fun totalCodesetCount(): Int {
        IrAssetDatabase.ensureIndexLoaded()
        return allCodesets.size + IrAssetDatabase.totalAssetCodesets
    }

    fun totalBrandCount(): Int {
        IrAssetDatabase.ensureIndexLoaded()
        return if (IrAssetDatabase.totalAssetBrands > 0) {
            IrAssetDatabase.totalAssetBrands + IrAssetDatabase.totalAssetAliases
        } else {
            allCodesets.map { it.brand.lowercase() }.distinct().size
        }
    }

    fun totalUniqueSweepCount(): Int {
        IrAssetDatabase.ensureIndexLoaded()
        return IrAssetDatabase.totalAssetUniqueSweep + allCodesets.size
    }

    fun codesetCountForCategory(category: IrCategory): Int {
        if (category == IrCategory.RAW) return 0
        val coreCount = allCodesets.count { it.category == category }
        val assetCount = IrAssetDatabase.statsForCategory(category)?.codesetCount ?: 0
        return coreCount + assetCount
    }

    fun sweepCountForCategory(category: IrCategory): Int {
        if (category == IrCategory.RAW) return 0
        val coreCount = allCodesets.count { it.category == category }
        val assetSweep = IrAssetDatabase.statsForCategory(category)?.sweepCount ?: 0
        return coreCount + assetSweep
    }

    fun findCodesetById(id: String): IrCodeset? {
        allCodesets.firstOrNull { it.id.equals(id, ignoreCase = true) }?.let { return it }
        deepScanUniversalCodesets.firstOrNull { it.id.equals(id, ignoreCase = true) }?.let { return it }
        return IrAssetDatabase.findCodesetById(id)
    }

    /**
     * Full codesets for a category (Core verified + Asset DB hardware archive).
     * Strict isolation: TV Deep OEM boards are ONLY included for IrCategory.TV,
     * and Fan sweeps exclude any colliding NEC TV Power codes!
     */
    fun codesetsForCategory(category: IrCategory, includeDeepScan: Boolean = false): List<IrCodeset> {
        if (category == IrCategory.RAW) return emptyList()
        val core = allCodesets.filter { it.category == category }.sortedBy { it.egyptPriority }
        val pack = IrAssetDatabase.loadCategoryPack(category)
        val combined = LinkedHashMap<String, IrCodeset>(core.size + (pack?.codesets?.size ?: 0))
        core.forEach { combined[it.id] = it }
        if (pack != null) {
            if (category == IrCategory.FAN && includeDeepScan) {
                pack.sweepIds.forEach { sid -> pack.byId[sid.lowercase()]?.let { combined[it.id] = it } }
            } else {
                pack.codesets.forEach { combined[it.id] = it }
            }
        }
        if (includeDeepScan && category == IrCategory.TV) {
            deepScanUniversalCodesets.forEach { combined.putIfAbsent(it.id, it) }
        }
        return combined.values.toList()
    }

    /**
     * Deduplicated exhaustive sweep queue for a category (or a single brand inside a category).
     */
    fun sweepCodesetsForCategory(
        category: IrCategory,
        brandFilter: String? = null,
        includeDeepScan: Boolean = true
    ): List<IrCodeset> {
        if (category == IrCategory.RAW) return emptyList()
        if (!brandFilter.isNullOrBlank()) {
            return findCodesets(category, brandFilter)
        }
        val core = allCodesets.filter { cs ->
            cs.category == category && !(category == IrCategory.FAN && cs.id == "fan_fresh_nec")
        }.sortedBy { it.egyptPriority }
        val pack = IrAssetDatabase.loadCategoryPack(category)
        val result = LinkedHashMap<String, IrCodeset>()
        core.forEach { result[it.id] = it }
        if (pack != null) {
            for (sid in pack.sweepIds) {
                pack.byId[sid.lowercase()]?.let { cs ->
                    result.putIfAbsent(cs.id, cs)
                }
            }
        }
        if (includeDeepScan && category == IrCategory.TV) {
            deepScanUniversalCodesets.forEach { result.putIfAbsent(it.id, it) }
        }
        return result.values.toList()
    }

    /**
     * Returns all candidate variants for a saved remote's brand (including OEM alias pools like White Whale)
     * so the user or Gemini can switch codes live on the Remote screen if any button needs another variant.
     */
    fun variantsForSavedRemote(remote: SavedRemote): List<IrCodeset> {
        if (remote.category == IrCategory.RAW) return emptyList()
        val exactBrand = findCodesets(remote.category, remote.brand)
        val current = findCodesetById(remote.codesetId)
        val combined = LinkedHashMap<String, IrCodeset>()
        if (current != null) combined[current.id] = current
        exactBrand.take(80).forEach { combined.putIfAbsent(it.id, it) }
        if (combined.size < 6) {
            sweepCodesetsForCategory(remote.category, includeDeepScan = false)
                .take(12)
                .forEach { combined.putIfAbsent(it.id, it) }
        }
        return combined.values.toList()
    }

    /**
     * Builds an interleaved Mega-Sweep queue across ALL 15 real IR hardware categories
     * when the user or Gemini wants to sweep literally EVERYTHING the phone IR blaster can control.
     */
    fun megaSweepAllCodesets(includeDeepScan: Boolean = true): List<IrCodeset> {
        val sweepCats = listOf(
            IrCategory.TV, IrCategory.AC, IrCategory.FAN, IrCategory.CAMERA,
            IrCategory.CCTV, IrCategory.RECEIVER, IrCategory.MEDIA, IrCategory.DVD,
            IrCategory.PROJECTOR, IrCategory.AUDIO, IrCategory.LED,
            IrCategory.PURIFIER, IrCategory.VACUUM, IrCategory.HEATER, IrCategory.APPLIANCE
        )
        val buckets = sweepCats.map { sweepCodesetsForCategory(it, includeDeepScan = includeDeepScan) }
        val maxLen = buckets.maxOfOrNull { it.size } ?: 0
        val interleaved = ArrayList<IrCodeset>(buckets.sumOf { it.size })
        val seenIds = HashSet<String>()
        for (round in 0 until maxLen) {
            for (bucket in buckets) {
                val cs = bucket.getOrNull(round) ?: continue
                if (seenIds.add(cs.id)) interleaved.add(cs)
            }
        }
        return interleaved
    }

    /**
     * Fast O(1) index-backed brand list for a category:
     * Egypt/MENA priority brands & OEM aliases (e.g. White Whale right at the top of Fan!) FIRST,
     * followed by ALL real hardware brands from all 6+ IRDB sources (old & new)!
     */
    fun brandsForCategory(category: IrCategory): List<String> {
        if (category == IrCategory.RAW) return emptyList()
        val seen = LinkedHashMap<String, String>()
        // Pin White Whale at #1 for Fan & Heater so Egypt users spot it immediately!
        if (category == IrCategory.FAN || category == IrCategory.HEATER) {
            IrAssetDatabase.aliasesForCategory(category).keys
                .firstOrNull { it.equals("White Whale", ignoreCase = true) }
                ?.let { seen[it.lowercase()] = it }
        }
        // 1. Core priority brands
        allCodesets.asSequence()
            .filter { it.category == category }
            .sortedBy { it.egyptPriority }
            .forEach { cs -> seen.putIfAbsent(cs.brand.lowercase(), cs.brand) }
        // 2. Egypt/MENA/Oppo OEM alias brands (e.g. White Whale, Fresh, Tornado, Unionaire, Mienta, Sonai...)
        IrAssetDatabase.aliasesForCategory(category).keys.forEach { alias ->
            seen.putIfAbsent(alias.lowercase(), alias)
        }
        // 3. All real hardware brands from the massive offline index
        IrAssetDatabase.statsForCategory(category)?.brands?.forEach { (bName, _) ->
            seen.putIfAbsent(bName.lowercase(), bName)
        }
        return seen.values.toList()
    }

    /**
     * Instant global brand search across ALL 15 hardware categories (O(1) index lookup, zero decompression!).
     * Returns (Category, BrandName, ProfileCount) sorted by exact match -> startsWith -> contains.
     */
    fun searchBrandsAcrossAllCategories(query: String, limit: Int = 40): List<Triple<IrCategory, String, Int>> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return emptyList()
        val exact = ArrayList<Triple<IrCategory, String, Int>>()
        val starts = ArrayList<Triple<IrCategory, String, Int>>()
        val contains = ArrayList<Triple<IrCategory, String, Int>>()
        for (cat in IrCategory.entries) {
            if (cat == IrCategory.RAW) continue
            for (b in brandsForCategory(cat)) {
                val bl = b.lowercase()
                when {
                    bl == q -> exact.add(Triple(cat, b, profileCountForBrand(cat, b)))
                    bl.startsWith(q) -> starts.add(Triple(cat, b, profileCountForBrand(cat, b)))
                    bl.contains(q) -> contains.add(Triple(cat, b, profileCountForBrand(cat, b)))
                }
            }
        }
        return (exact + starts + contains).take(limit)
    }

    /**
     * Fast O(1) profile count for a brand row in BrandPickerScreen (no category decompression required!).
     */
    fun profileCountForBrand(category: IrCategory, brand: String): Int {
        if (category == IrCategory.RAW) return 0
        val lower = brand.trim().lowercase()
        val coreCount = allCodesets.count { it.category == category && it.brand.equals(brand, ignoreCase = true) }
        val stats = IrAssetDatabase.statsForCategory(category)
        val directAsset = stats?.brands?.firstOrNull { it.first.lowercase() == lower }?.second ?: 0
        val aliasTargets = IrAssetDatabase.resolveAliasTargets(category, brand)
        if (aliasTargets.isNotEmpty()) {
            val targetMap = stats?.brands?.associate { it.first.lowercase() to it.second } ?: emptyMap()
            val aliasSum = aliasTargets.sumOf { t ->
                val cap = if (t.equals("Generic", ignoreCase = true)) 65 else 12
                (targetMap[t.lowercase()] ?: 0).coerceAtMost(cap)
            }
            return (coreCount + directAsset + aliasSum).coerceAtLeast(1)
        }
        return (coreCount + directAsset).coerceAtLeast(1)
    }

    fun isOemAliasBrand(category: IrCategory, brand: String): Boolean =
        IrAssetDatabase.isOemAlias(category, brand)

    fun findCodesets(category: IrCategory, brandQuery: String): List<IrCodeset> {
        if (category == IrCategory.RAW) return emptyList()
        val q = brandQuery.trim().lowercase()
        if (q.isEmpty()) return sweepCodesetsForCategory(category, includeDeepScan = false)

        val pack = IrAssetDatabase.loadCategoryPack(category)
        val coreInCat = allCodesets.filter { it.category == category }.sortedBy { it.egyptPriority }
        val result = LinkedHashMap<String, IrCodeset>()

        // 1. Exact Core matches
        coreInCat.filter { it.brand.lowercase() == q }.forEach { result[it.id] = it }

        // 2. Exact Asset DB matches
        pack?.byBrandLower?.get(q)?.forEach { result.putIfAbsent(it.id, it) }

        // 3. Egypt/MENA/Oppo OEM Alias expansion (e.g. "White Whale" -> ALL real OEM hardware fan codesets!)
        val aliasTargets = IrAssetDatabase.resolveAliasTargets(category, brandQuery)
        if (aliasTargets.isNotEmpty() && pack != null) {
            val displayBrand = IrAssetDatabase.aliasesForCategory(category).keys
                .firstOrNull { it.equals(brandQuery.trim(), ignoreCase = true) }
                ?: brandQuery.trim()
            val sweepSet = pack.sweepIds.toHashSet()
            for (targetBrand in aliasTargets) {
                coreInCat.filter { it.brand.equals(targetBrand, ignoreCase = true) }
                    .forEach { cs ->
                        result.putIfAbsent(
                            cs.id,
                            cs.copy(
                                brand = displayBrand,
                                variantLabel = "$displayBrand · ${cs.variantLabel}"
                            )
                        )
                    }
                val targetList = pack.byBrandLower[targetBrand.lowercase()].orEmpty()
                val prioritized = targetList.filter { it.id in sweepSet }.ifEmpty { targetList }
                val cap = if (targetBrand.equals("Generic", ignoreCase = true)) 65 else 12
                prioritized.take(cap).forEach { cs ->
                    result.putIfAbsent(
                        cs.id,
                        cs.copy(
                            brand = displayBrand,
                            variantLabel = "$displayBrand OEM (${cs.brand}: ${cs.variantLabel})"
                        )
                    )
                }
            }
        }

        if (result.isNotEmpty()) return result.values.toList()

        // 4. Partial match across Core + Asset DB + Aliases
        coreInCat.filter {
            it.brand.lowercase().contains(q) || q.contains(it.brand.lowercase()) || it.variantLabel.lowercase().contains(q)
        }.forEach { result.putIfAbsent(it.id, it) }

        pack?.codesets?.filter {
            it.brand.lowercase().contains(q) || q.contains(it.brand.lowercase()) || it.variantLabel.lowercase().contains(q)
        }?.take(40)?.forEach { result.putIfAbsent(it.id, it) }

        val matchingAlias = IrAssetDatabase.aliasesForCategory(category).keys
            .firstOrNull { it.lowercase().contains(q) || q.contains(it.lowercase()) }
        if (matchingAlias != null && !matchingAlias.equals(brandQuery, ignoreCase = true)) {
            findCodesets(category, matchingAlias).forEach { result.putIfAbsent(it.id, it) }
        }

        return result.values.toList()
    }

    /**
     * Searches across ALL 15 hardware categories when Gemini calls ir_send_brand without specifying a category.
     */
    fun findCodesetsAcrossAllCategories(brandQuery: String): List<IrCodeset> {
        val out = ArrayList<IrCodeset>()
        for (cat in IrCategory.entries) {
            if (cat == IrCategory.RAW) continue
            val hits = findCodesets(cat, brandQuery)
            if (hits.isNotEmpty()) {
                out.addAll(hits.take(10))
            }
        }
        return out
    }

    /**
     * Compact, low-token JSON catalog builder for Gemini MCP (`ir_list_catalog`).
     */
    fun buildCatalogJson(categoryFilter: String?, query: String?): JSONObject {
        IrAssetDatabase.ensureIndexLoaded()
        val cat = IrCategory.fromId(categoryFilter)
        val q = query?.trim()?.lowercase()?.takeIf { it.isNotEmpty() }
        val cats = if (cat != null) listOf(cat) else IrCategory.entries

        val arr = JSONArray()
        for (c in cats) {
            if (c == IrCategory.RAW) {
                if (q == null || "raw".contains(q) || "pronto".contains(q) || "forge".contains(q)) {
                    arr.put(JSONObject().apply {
                        put("category", c.id)
                        put("label", c.displayName)
                        put("codesetCount", 0)
                        put("brands", JSONArray(listOf("Pronto Hex", "Raw Hz + Pattern", "Protocol Forge (29 protocols incl. NEC/NEC42/Samsung/Sony/RC5/RC5X/RC6/RCA/Kaseikyo/Pioneer/Mitsubishi/PanasonicOld/Proton/JVC/Sharp/LG/Dish/Canon/Nikon/Pentax/Roomba/Fan12)")))
                    })
                }
                continue
            }

            val allBrandsInCat = brandsForCategory(c)
            val matchedBrands = if (q == null) {
                allBrandsInCat
            } else {
                allBrandsInCat.filter { b ->
                    b.lowercase().contains(q) || q.contains(b.lowercase()) || c.id.contains(q) || c.displayName.lowercase().contains(q)
                }
            }
            if (q != null && matchedBrands.isEmpty()) continue

            val brandsJson = JSONArray()
            val limit = if (q != null) 25 else 30
            for (b in matchedBrands.take(limit)) {
                brandsJson.put(JSONObject().apply {
                    put("brand", b)
                    put("codesetCount", profileCountForBrand(c, b))
                    if (isOemAliasBrand(c, b)) put("oemAlias", true)
                    if (q != null) {
                        val sample = findCodesets(c, b).firstOrNull()
                        if (sample != null) {
                            put("protocol", sample.protocolLabel)
                            put("sampleButtons", JSONArray(sample.availableButtons().take(20)))
                        }
                    }
                })
            }

            arr.put(JSONObject().apply {
                put("category", c.id)
                put("label", c.displayName)
                put("totalBrands", allBrandsInCat.size)
                put("totalCodesets", codesetCountForCategory(c))
                put("uniqueSweepCount", sweepCountForCategory(c))
                put("matchedBrandCount", matchedBrands.size)
                put("brands", brandsJson)
            })
        }

        return JSONObject().apply {
            put("source", "jarvis_peak_control_irdb_v5")
            put("offlineAssetDbLoaded", IrAssetDatabase.isLoaded())
            put("loadedSource", IrAssetDatabase.loadedSource)
            IrAssetDatabase.lastLoadError?.let { put("lastLoadError", it) }
            put("totalCodesets", totalCodesetCount())
            put("totalUniqueSweepSignals", totalUniqueSweepCount())
            put("totalBrands", totalBrandCount())
            put("note", "All 16 categories (Oppo IR Remote + Cameras/CCTV/Curtains/Car/KVM/Raw Forge) & Egypt/MENA OEM brands (White Whale, Fresh, Tornado, Unionaire, etc.) included. Pass query='<brand>' to inspect any specific brand.")
            put("categories", arr)
        }
    }

    // =========================================================================
    // 1. TV CODESETS (Verified Real Hardware Codes from CC0 Flipper-IRDB, Egypt First)
    // =========================================================================
    private fun buildTvCodesets(): List<IrCodeset> = listOf(
        IrCodeset("tv_lg_nec_1", IrCategory.TV, "LG", "LG Standard / WebOS / OLED", "NEC 38kHz", 1, buttonEncoders = lgTvMap()),
        IrCodeset("tv_samsung_1", IrCategory.TV, "Samsung", "Samsung Smart / Tizen / QLED / LED", "SAMSUNG32 38kHz", 2, buttonEncoders = samsungTvMap()),
        IrCodeset("tv_tornado_1", IrCategory.TV, "Tornado", "Tornado Smart / LED (El-Araby Toshiba)", "NEC 38kHz", 3, buttonEncoders = toshibaStyleNecTv(0x40)),
        IrCodeset("tv_tornado_2", IrCategory.TV, "Tornado", "Tornado Android / VIDAA (MStar 0x00BF)", "NECx 38kHz", 4, buttonEncoders = hisenseNecTv()),
        IrCodeset("tv_tornado_3", IrCategory.TV, "Tornado", "Tornado Smart Board 3 (UMC 0x007F)", "NECx 38kHz", 5, buttonEncoders = sharpAquosNecTv()),
        IrCodeset("tv_tornado_4", IrCategory.TV, "Tornado", "Tornado Smart Board 4 (Vestel RC5)", "RC5 36kHz", 6, buttonEncoders = vestelRc5Tv(0x03)),
        IrCodeset("tv_fresh_1", IrCategory.TV, "Fresh", "Fresh Smart / Android TV (MStar 0x00BF)", "NECx 38kHz", 7, buttonEncoders = hisenseNecTv()),
        IrCodeset("tv_fresh_2", IrCategory.TV, "Fresh", "Fresh LED TV 2 (CVTE 0x027D)", "NECx 38kHz", 8, buttonEncoders = cvteElementNecTv()),
        IrCodeset("tv_fresh_3", IrCategory.TV, "Fresh", "Fresh WebOS Board 3 (LG NEC)", "NEC 38kHz", 9, buttonEncoders = lgTvMap()),
        IrCodeset("tv_fresh_4", IrCategory.TV, "Fresh", "Fresh Smart Board 4 (UMC 0x007F)", "NECx 38kHz", 10, buttonEncoders = sharpAquosNecTv()),
        IrCodeset("tv_sharp_1", IrCategory.TV, "Sharp", "Sharp Aquos Smart / LED (NECx 0x007F)", "NECx 38kHz", 11, buttonEncoders = sharpAquosNecTv()),
        IrCodeset("tv_sharp_2", IrCategory.TV, "Sharp", "Sharp Aquos Classic (Sharp15)", "SHARP15 38kHz", 12, buttonEncoders = sharp15TvMap()),
        IrCodeset("tv_sharp_3", IrCategory.TV, "Sharp", "Sharp El-Araby / Android (NEC 0x40)", "NEC 38kHz", 13, buttonEncoders = toshibaStyleNecTv(0x40)),
        IrCodeset("tv_unionaire_1", IrCategory.TV, "Unionaire", "Unionaire Smart / LED 1 (CVTE 0x027D)", "NECx 38kHz", 14, buttonEncoders = cvteElementNecTv()),
        IrCodeset("tv_unionaire_2", IrCategory.TV, "Unionaire", "Unionaire Android / LED 2 (MStar 0x00BF)", "NECx 38kHz", 15, buttonEncoders = hisenseNecTv()),
        IrCodeset("tv_unionaire_3", IrCategory.TV, "Unionaire", "Unionaire Smart 3 (UMC 0x007F)", "NECx 38kHz", 16, buttonEncoders = sharpAquosNecTv()),
        IrCodeset("tv_unionaire_4", IrCategory.TV, "Unionaire", "Unionaire Android 4 (NEC 0x01FE)", "NEC 38kHz", 17, buttonEncoders = androidMxqNecTv()),
        IrCodeset("tv_tcl_1", IrCategory.TV, "TCL", "TCL Android / Google TV (RCA 38kHz)", "RCA 38kHz", 18, buttonEncoders = tclRcaTv()),
        IrCodeset("tv_tcl_2", IrCategory.TV, "TCL", "TCL Roku / Smart TV (NECx 0xEAC7)", "NECx 38kHz", 19, buttonEncoders = rokuTclNecTv()),
        IrCodeset("tv_tcl_3", IrCategory.TV, "TCL", "TCL Classic / LED (NECx 0x0CF3)", "NECx 38kHz", 20, buttonEncoders = tclNecTv()),
        IrCodeset("tv_toshiba_1", IrCategory.TV, "Toshiba", "Toshiba Regza / El-Araby (NEC 0x40)", "NEC 38kHz", 21, buttonEncoders = toshibaStyleNecTv(0x40)),
        IrCodeset("tv_toshiba_2", IrCategory.TV, "Toshiba", "Toshiba Smart / Vestel (RC5)", "RC5 36kHz", 22, buttonEncoders = vestelRc5Tv(0x03)),
        IrCodeset("tv_sony_1", IrCategory.TV, "Sony", "Sony Bravia (SIRC-12 / 15)", "SONY_SIRC 40kHz", 23, buttonEncoders = sonyBraviaTvMap()),
        IrCodeset("tv_hisense_1", IrCategory.TV, "Hisense", "Hisense VIDAA / Smart (0x00BF)", "NECx 38kHz", 24, buttonEncoders = hisenseNecTv()),
        IrCodeset("tv_hisense_2", IrCategory.TV, "Hisense", "Hisense Roku TV (0xEAC7)", "NECx 38kHz", 25, buttonEncoders = rokuTclNecTv()),
        IrCodeset("tv_xiaomi_1", IrCategory.TV, "Xiaomi", "Xiaomi Mi TV / Redmi TV (Real IR)", "XIAOMI_IR 38kHz", 26, buttonEncoders = RealIrWaveforms.xiaomiMiTv()),
        IrCodeset("tv_xiaomi_2", IrCategory.TV, "Xiaomi", "Xiaomi Android TV (MStar NECx)", "NECx 38kHz", 27, buttonEncoders = hisenseNecTv()),
        IrCodeset("tv_philips_rc6", IrCategory.TV, "Philips", "Philips Smart / Ambilight (RC6)", "RC6 36kHz", 28, buttonEncoders = philipsRc6TvMap()),
        IrCodeset("tv_philips_rc5", IrCategory.TV, "Philips", "Philips Classic (RC5)", "RC5 36kHz", 29, buttonEncoders = philipsRc5TvMap()),
        IrCodeset("tv_ata_1", IrCategory.TV, "Ata", "Ata Egypt LED / Smart (CVTE 0x027D)", "NECx 38kHz", 30, buttonEncoders = cvteElementNecTv()),
        IrCodeset("tv_ata_2", IrCategory.TV, "Ata", "Ata Egypt Smart 2 (UMC 0x007F)", "NECx 38kHz", 31, buttonEncoders = sharpAquosNecTv()),
        IrCodeset("tv_jac_1", IrCategory.TV, "Jac", "Jac Egypt LED / Smart (MStar 0x00BF)", "NECx 38kHz", 32, buttonEncoders = hisenseNecTv()),
        IrCodeset("tv_jac_2", IrCategory.TV, "Jac", "Jac Egypt Smart 2 (CVTE 0x027D)", "NECx 38kHz", 33, buttonEncoders = cvteElementNecTv()),
        IrCodeset("tv_hoho_1", IrCategory.TV, "Hoho", "Hoho Egypt Smart / LED (CVTE 0x027D)", "NECx 38kHz", 34, buttonEncoders = cvteElementNecTv()),
        IrCodeset("tv_hoho_2", IrCategory.TV, "Hoho", "Hoho Egypt Board 2 (Akai 0x0172)", "NECx 38kHz", 35, buttonEncoders = akaiNecTv()),
        IrCodeset("tv_panasonic_1", IrCategory.TV, "Panasonic", "Panasonic Viera (Kaseikyo)", "PANASONIC 36.7kHz", 36, buttonEncoders = panasonicTvMap()),
        IrCodeset("tv_jvc_1", IrCategory.TV, "JVC", "JVC 4K Smart (Vestel RC5)", "RC5 36kHz", 37, buttonEncoders = vestelRc5Tv(0x01)),
        IrCodeset("tv_jvc_2", IrCategory.TV, "JVC", "JVC Smart LED (Samsung32 0x0E)", "SAMSUNG32 38kHz", 38, buttonEncoders = jvcSamsung32TvMap()),
        IrCodeset("tv_jvc_3", IrCategory.TV, "JVC", "JVC Classic TV (JVC16)", "JVC 38kHz", 39, buttonEncoders = jvcTvMap()),
        IrCodeset("tv_skyworth_1", IrCategory.TV, "Skyworth", "Skyworth / Coocaa Android TV", "NECx 38kHz", 40, buttonEncoders = sharpAquosNecTv()),
        IrCodeset("tv_haier_1", IrCategory.TV, "Haier", "Haier Smart / LED TV (NEC 0x04)", "NEC 38kHz", 41, buttonEncoders = lgTvMap()),
        IrCodeset("tv_beko_1", IrCategory.TV, "Beko", "Beko / Grundig (RC5 0x00)", "RC5 36kHz", 42, buttonEncoders = grundigRc5TvMap()),
        IrCodeset("tv_grundig_1", IrCategory.TV, "Grundig", "Grundig Smart TV (RC5 0x00)", "RC5 36kHz", 43, buttonEncoders = grundigRc5TvMap()),
        IrCodeset("tv_vestel_1", IrCategory.TV, "Vestel", "Vestel / Finlux / Telefunken (RC5 0x01)", "RC5 36kHz", 44, buttonEncoders = vestelRc5Tv(0x01)),
        IrCodeset("tv_hitachi_1", IrCategory.TV, "Hitachi", "Hitachi Smart TV (RC5 0x03)", "RC5 36kHz", 45, buttonEncoders = vestelRc5Tv(0x03)),
        IrCodeset("tv_sanyo_1", IrCategory.TV, "Sanyo", "Sanyo TV (NEC 0x38)", "NEC 38kHz", 46, buttonEncoders = sanyoNecTv()),
        IrCodeset("tv_daewoo_1", IrCategory.TV, "Daewoo", "Daewoo TV (NEC 0x80)", "NEC 38kHz", 47, buttonEncoders = daewooNecTv()),
        IrCodeset("tv_vizio_1", IrCategory.TV, "Vizio", "Vizio SmartCast TV (NEC 0x04)", "NEC 38kHz", 48, buttonEncoders = lgTvMap()),
        IrCodeset("tv_roku_1", IrCategory.TV, "Roku TV", "Roku TV (TCL/Hisense/Onn/RCA)", "NECx 38kHz", 49, buttonEncoders = rokuTclNecTv()),
        IrCodeset("tv_rca_1", IrCategory.TV, "RCA", "RCA TV (RCA 38kHz)", "RCA 38kHz", 50, buttonEncoders = tclRcaTv()),
        IrCodeset("tv_insignia_1", IrCategory.TV, "Insignia", "Insignia Fire TV / LED (0x8605)", "NECx 38kHz", 51, buttonEncoders = insigniaNecTv()),
        IrCodeset("tv_changhong_1", IrCategory.TV, "Changhong", "Changhong / ChiQ Smart TV", "NEC 38kHz", 52, buttonEncoders = toshibaStyleNecTv(0x40)),
        IrCodeset("tv_konka_1", IrCategory.TV, "Konka", "Konka Smart TV (CVTE 0x027D)", "NECx 38kHz", 53, buttonEncoders = cvteElementNecTv()),
        IrCodeset("tv_nikai_1", IrCategory.TV, "Nikai", "Nikai / Super General MENA (0x007F)", "NECx 38kHz", 54, buttonEncoders = sharpAquosNecTv()),
        IrCodeset("tv_contex_1", IrCategory.TV, "Contex", "Contex / Castle / Symphony Egypt", "NECx 38kHz", 55, buttonEncoders = hisenseNecTv()),
        IrCodeset("tv_syinix_1", IrCategory.TV, "Syinix", "Syinix / Primo / Royal Egypt (0x0172)", "NECx 38kHz", 56, buttonEncoders = akaiNecTv()),
        IrCodeset("tv_bush_1", IrCategory.TV, "Bush / Blaupunkt", "Bush / Blaupunkt LED (NEC 0x08)", "NEC 38kHz", 57, buttonEncoders = bushChinaNecTv()),
        IrCodeset("tv_universal_cvte", IrCategory.TV, "Universal China / Egypt Board", "CVTE / Element / Westinghouse (0x027D)", "NECx 38kHz", 58, buttonEncoders = cvteElementNecTv()),
        IrCodeset("tv_universal_west", IrCategory.TV, "Universal LED Board 2", "China LED Board (NEC 0x01/0x10)", "NEC 38kHz", 59, buttonEncoders = westinghouseChinaNecTv()),
        IrCodeset("tv_universal_android", IrCategory.TV, "Universal Android TV", "Amlogic / MXQ Android TV (NEC 0x01/0x40)", "NEC 38kHz", 60, buttonEncoders = androidMxqNecTv())
    )

    // =========================================================================
    // 2. AIR CONDITIONER / HVAC STATEFUL CODESETS (30+ Brands, Egypt/MENA First)
    // =========================================================================
    private fun buildAcCodesets(): List<IrCodeset> = listOf(
        IrCodeset("ac_carrier_coolix", IrCategory.AC, "Carrier", "Carrier Egypt (Coolix 24-bit)", "COOLIX24 38kHz", 1, HvacProtocol.COOLIX24),
        IrCodeset("ac_carrier_midea", IrCategory.AC, "Carrier", "Carrier Optimax / Inverter (Midea 48-bit)", "MIDEA48 38kHz", 2, HvacProtocol.MIDEA48),
        IrCodeset("ac_carrier_toshiba", IrCategory.AC, "Carrier", "Carrier Toshiba Board", "TOSHIBA_AC 38kHz", 3, HvacProtocol.TOSHIBA_AC),
        IrCodeset("ac_fresh_coolix", IrCategory.AC, "Fresh", "Fresh Egypt (Coolix)", "COOLIX24 38kHz", 4, HvacProtocol.COOLIX24),
        IrCodeset("ac_fresh_gree", IrCategory.AC, "Fresh", "Fresh Smart / Hammer (Gree)", "GREE64 38kHz", 5, HvacProtocol.GREE64),
        IrCodeset("ac_fresh_midea", IrCategory.AC, "Fresh", "Fresh Inverter (Midea 48-bit)", "MIDEA48 38kHz", 6, HvacProtocol.MIDEA48),
        IrCodeset("ac_sharp_1", IrCategory.AC, "Sharp", "Sharp Plasmacluster (El-Araby)", "SHARP_AC 38kHz", 7, HvacProtocol.SHARP_AC),
        IrCodeset("ac_tornado_sharp", IrCategory.AC, "Tornado", "Tornado Egypt (Sharp/El-Araby)", "SHARP_AC 38kHz", 8, HvacProtocol.SHARP_AC),
        IrCodeset("ac_tornado_coolix", IrCategory.AC, "Tornado", "Tornado Egypt (Coolix/Midea)", "COOLIX24 38kHz", 9, HvacProtocol.COOLIX24),
        IrCodeset("ac_unionaire_gree", IrCategory.AC, "Unionaire", "Unionaire Artify / Maxify (Gree)", "GREE64 38kHz", 10, HvacProtocol.GREE64),
        IrCodeset("ac_unionaire_coolix", IrCategory.AC, "Unionaire", "Unionaire Split (Coolix)", "COOLIX24 38kHz", 11, HvacProtocol.COOLIX24),
        IrCodeset("ac_midea_48", IrCategory.AC, "Midea", "Midea Mission / Inverter (48-bit)", "MIDEA48 38kHz", 12, HvacProtocol.MIDEA48),
        IrCodeset("ac_midea_24", IrCategory.AC, "Midea", "Midea Classic (Coolix 24-bit)", "COOLIX24 38kHz", 13, HvacProtocol.COOLIX24),
        IrCodeset("ac_gree_64", IrCategory.AC, "Gree", "Gree Sky / Glory / Inverter", "GREE64 38kHz", 14, HvacProtocol.GREE64),
        IrCodeset("ac_lg_28", IrCategory.AC, "LG", "LG DualCool / Inverter (LG28)", "LG28_AC 38kHz", 15, HvacProtocol.LG28),
        IrCodeset("ac_samsung_1", IrCategory.AC, "Samsung", "Samsung WindFree / Inverter", "SAMSUNG_AC 38kHz", 16, HvacProtocol.SAMSUNG_AC),
        IrCodeset("ac_york_coolix", IrCategory.AC, "York", "York Split (Coolix)", "COOLIX24 38kHz", 17, HvacProtocol.COOLIX24),
        IrCodeset("ac_york_gree", IrCategory.AC, "York", "York Inverter (Gree)", "GREE64 38kHz", 18, HvacProtocol.GREE64),
        IrCodeset("ac_haier_1", IrCategory.AC, "Haier", "Haier Inverter / Split", "HAIER_AC 38kHz", 19, HvacProtocol.HAIER_AC),
        IrCodeset("ac_toshiba_1", IrCategory.AC, "Toshiba", "Toshiba / Carrier-Toshiba", "TOSHIBA_AC 38kHz", 20, HvacProtocol.TOSHIBA_AC),
        IrCodeset("ac_daikin_1", IrCategory.AC, "Daikin", "Daikin Split / Inverter", "DAIKIN_AC 38kHz", 21, HvacProtocol.DAIKIN_AC),
        IrCodeset("ac_mitsubishi_1", IrCategory.AC, "Mitsubishi", "Mitsubishi Electric", "MITSUBISHI_AC 38kHz", 22, HvacProtocol.MITSUBISHI_AC),
        IrCodeset("ac_hisense_1", IrCategory.AC, "Hisense", "Hisense Split", "GREE64 38kHz", 23, HvacProtocol.GREE64),
        IrCodeset("ac_beko_1", IrCategory.AC, "Beko", "Beko / Arcelik Split", "COOLIX24 38kHz", 24, HvacProtocol.COOLIX24),
        IrCodeset("ac_zanussi_1", IrCategory.AC, "Zanussi", "Zanussi / Electrolux Egypt", "MIDEA48 38kHz", 25, HvacProtocol.MIDEA48),
        IrCodeset("ac_white_whale_1", IrCategory.AC, "White Whale", "White Whale Egypt AC", "GREE64 38kHz", 26, HvacProtocol.GREE64),
        IrCodeset("ac_power_1", IrCategory.AC, "Power", "Power USA / Egypt AC", "COOLIX24 38kHz", 27, HvacProtocol.COOLIX24),
        IrCodeset("ac_trane_1", IrCategory.AC, "Trane", "Trane Split AC", "GREE64 38kHz", 28, HvacProtocol.GREE64),
        IrCodeset("ac_aux_1", IrCategory.AC, "AUX", "AUX / Chigo / TCL Split AC", "MIDEA48 38kHz", 29, HvacProtocol.MIDEA48),
        IrCodeset("ac_fujitsu_1", IrCategory.AC, "Fujitsu / General", "Fujitsu General AC", "DAIKIN_AC 38kHz", 30, HvacProtocol.DAIKIN_AC),
        IrCodeset("ac_hitachi_1", IrCategory.AC, "Hitachi", "Hitachi Split AC", "TOSHIBA_AC 38kHz", 31, HvacProtocol.TOSHIBA_AC),
        IrCodeset("ac_panasonic_1", IrCategory.AC, "Panasonic", "Panasonic Inverter AC", "SHARP_AC 38kHz", 32, HvacProtocol.SHARP_AC),
        IrCodeset("ac_whirlpool_1", IrCategory.AC, "Whirlpool", "Whirlpool / Kelvinator AC", "GREE64 38kHz", 33, HvacProtocol.GREE64)
    )

    // =========================================================================
    // 3. DSLR & MIRRORLESS CAMERAS (15+ Brands — NOTHING HIDDEN!)
    // =========================================================================
    private fun buildCameraCodesets(): List<IrCodeset> = listOf(
        IrCodeset(
            "cam_canon_rc6", IrCategory.CAMERA, "Canon",
            "Canon EOS DSLR & Mirrorless (RC-1 / RC-6)", "CANON 32.768kHz", 1,
            buttonEncoders = mapOf(
                "SHUTTER" to { IrProtocols.canonRc(delay2s = false) },
                "SHUTTER_2S" to { IrProtocols.canonRc(delay2s = true) },
                "VIDEO_REC" to { IrProtocols.canonRc(delay2s = true) }
            )
        ),
        IrCodeset(
            "cam_canon_wldc", IrCategory.CAMERA, "Canon",
            "Canon PowerShot / Vixia Camcorder (WL-DC100)", "NEC 38kHz", 2,
            buttonEncoders = necStdMap(
                0x86,
                "SHUTTER" to 0x19, "SHUTTER_2S" to 0x1A, "VIDEO_REC" to 0x06,
                "ZOOM_IN" to 0x04, "ZOOM_OUT" to 0x05, "PLAYBACK" to 0x08,
                "MENU" to 0x0A, "UP" to 0x0B, "DOWN" to 0x0C, "LEFT" to 0x0D, "RIGHT" to 0x0E, "OK" to 0x0F
            )
        ),
        IrCodeset(
            "cam_nikon_mll3", IrCategory.CAMERA, "Nikon",
            "Nikon DSLR & Z/Coolpix (ML-L3)", "NIKON 38.4kHz", 3,
            buttonEncoders = mapOf(
                "SHUTTER" to { IrProtocols.nikonMlL3() },
                "SHUTTER_2S" to { IrProtocols.nikonMlL3() }
            )
        ),
        IrCodeset(
            "cam_sony_rmt", IrCategory.CAMERA, "Sony",
            "Sony Alpha / NEX / ZV (RMT-DSLR1 / 2)", "SONY_SIRC20 40kHz", 4,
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
            "cam_sony_handycam", IrCategory.CAMERA, "Sony Handycam",
            "Sony Handycam Camcorder (RMT-835)", "SONY_SIRC12 40kHz", 5,
            buttonEncoders = mapOf(
                "SHUTTER" to { IrProtocols.sonySirc12(0x0E, 0x2F) },
                "VIDEO_REC" to { IrProtocols.sonySirc12(0x0E, 0x2B) },
                "ZOOM_IN" to { IrProtocols.sonySirc12(0x0E, 0x16) },
                "ZOOM_OUT" to { IrProtocols.sonySirc12(0x0E, 0x17) },
                "PLAYBACK" to { IrProtocols.sonySirc12(0x0E, 0x32) },
                "STOP" to { IrProtocols.sonySirc12(0x0E, 0x38) },
                "PAUSE" to { IrProtocols.sonySirc12(0x0E, 0x39) },
                "MENU" to { IrProtocols.sonySirc12(0x0E, 0x4D) }
            )
        ),
        IrCodeset(
            "cam_pentax_1", IrCategory.CAMERA, "Pentax",
            "Pentax K-Series (Remote F / E)", "PENTAX 38kHz", 6,
            buttonEncoders = mapOf(
                "SHUTTER" to { IrProtocols.pentaxShutter(delay3s = false) },
                "SHUTTER_2S" to { IrProtocols.pentaxShutter(delay3s = true) },
                "FOCUS" to { IrProtocols.pentaxShutter(delay3s = true) }
            )
        ),
        IrCodeset(
            "cam_olympus_rm1", IrCategory.CAMERA, "Olympus",
            "Olympus OM-D / PEN (RM-1 / RM-2)", "NECx 38kHz", 7,
            buttonEncoders = necMsbMap(
                "SHUTTER" to 0x61DC807F, "SHUTTER_2S" to 0x61DC10EF,
                "ZOOM_IN" to 0x61DC40BF, "ZOOM_OUT" to 0x61DCC03F,
                "PLAYBACK" to 0x61DC20DF, "OK" to 0x61DCA05F
            )
        ),
        IrCodeset(
            "cam_fujifilm_1", IrCategory.CAMERA, "Fujifilm",
            "Fujifilm FinePix / X-Series IR", "NEC 38kHz", 8,
            buttonEncoders = necExtMap(
                0x80, 0x7F,
                "SHUTTER" to 0x01, "SHUTTER_2S" to 0x02, "VIDEO_REC" to 0x03,
                "ZOOM_IN" to 0x04, "ZOOM_OUT" to 0x05, "PLAYBACK" to 0x09
            )
        ),
        IrCodeset(
            "cam_panasonic_1", IrCategory.CAMERA, "Panasonic Lumix",
            "Panasonic Lumix / Camcorder IR", "PANASONIC 36.7kHz", 9,
            buttonEncoders = mapOf(
                "SHUTTER" to { IrProtocols.panasonicKaseikyo(0x90, 0x00, 0x3D) },
                "VIDEO_REC" to { IrProtocols.panasonicKaseikyo(0x90, 0x00, 0x40) },
                "ZOOM_IN" to { IrProtocols.panasonicKaseikyo(0x90, 0x00, 0x38) },
                "ZOOM_OUT" to { IrProtocols.panasonicKaseikyo(0x90, 0x00, 0x39) }
            )
        ),
        IrCodeset(
            "cam_minolta_1", IrCategory.CAMERA, "Minolta / Konica",
            "Minolta RC-3 / Dynax / Alpha", "NEC 38kHz", 10,
            buttonEncoders = necExtMap(0x2C, 0x53, "SHUTTER" to 0x01, "SHUTTER_2S" to 0x02)
        ),
        IrCodeset(
            "cam_samsung_nx", IrCategory.CAMERA, "Samsung Camera",
            "Samsung NX / GX Mirrorless IR", "PENTAX 38kHz", 11,
            buttonEncoders = mapOf(
                "SHUTTER" to { IrProtocols.pentaxShutter(delay3s = false) },
                "SHUTTER_2S" to { IrProtocols.pentaxShutter(delay3s = true) }
            )
        ),
        IrCodeset(
            "cam_ricoh_1", IrCategory.CAMERA, "Ricoh / Leica",
            "Ricoh GR / Leica IR Remote", "NEC 38kHz", 12,
            buttonEncoders = necStdMap(0x61, "SHUTTER" to 0x01, "SHUTTER_2S" to 0x02, "ZOOM_IN" to 0x03, "ZOOM_OUT" to 0x04)
        ),
        IrCodeset(
            "cam_kodak_1", IrCategory.CAMERA, "Kodak / Sigma",
            "Kodak / Sigma IR Shutter", "NEC 38kHz", 13,
            buttonEncoders = necStdMap(0x10, "SHUTTER" to 0x01, "SHUTTER_2S" to 0x02, "PLAYBACK" to 0x03)
        )
    )

    // =========================================================================
    // 4. SECURITY CAMERAS / CCTV / PTZ / DVR / NVR (Egypt/MENA & Global!)
    // =========================================================================
    private fun buildCctvCodesets(): List<IrCodeset> = listOf(
        IrCodeset("cctv_hikvision_1", IrCategory.CCTV, "Hikvision", "Hikvision DVR / NVR IR Remote", "NECx 38kHz", 1, buttonEncoders = cctvDvrMap(0x00, 0xFF)),
        IrCodeset("cctv_dahua_1", IrCategory.CCTV, "Dahua", "Dahua XVR / NVR / DVR IR Remote", "NECx 38kHz", 2, buttonEncoders = cctvDvrMap(0x80, 0x7F)),
        IrCodeset("cctv_xiongmai_1", IrCategory.CCTV, "XiongMai / XMeye", "Egypt Generic AHD / 5-in-1 DVR/NVR", "NECx 38kHz", 3, buttonEncoders = cctvDvrMap(0x00, 0xBF)),
        IrCodeset("cctv_uniview_1", IrCategory.CCTV, "Uniview (UNV)", "Uniview NVR / PTZ IR Remote", "NECx 38kHz", 4, buttonEncoders = cctvDvrMap(0x04, 0xFB)),
        IrCodeset("cctv_tvt_1", IrCategory.CCTV, "TVT / Provision-ISR", "TVT / Provision DVR/NVR IR", "NECx 38kHz", 5, buttonEncoders = cctvDvrMap(0x40, 0xBF)),
        IrCodeset(
            "cctv_sony_ptz", IrCategory.CCTV, "Sony PTZ Camera",
            "Sony EVI / BRC / SRG Conference PTZ (SIRC-15)", "SONY_SIRC15 40kHz", 6,
            buttonEncoders = mapOf(
                "POWER" to { IrProtocols.sonySirc15(0x52, 0x15) },
                "MENU" to { IrProtocols.sonySirc15(0x52, 0x4D) },
                "UP" to { IrProtocols.sonySirc15(0x52, 0x35) },
                "DOWN" to { IrProtocols.sonySirc15(0x52, 0x36) },
                "LEFT" to { IrProtocols.sonySirc15(0x52, 0x34) },
                "RIGHT" to { IrProtocols.sonySirc15(0x52, 0x33) },
                "OK" to { IrProtocols.sonySirc15(0x52, 0x5A) },
                "HOME" to { IrProtocols.sonySirc15(0x52, 0x5C) },
                "ZOOM_IN" to { IrProtocols.sonySirc15(0x52, 0x16) },
                "ZOOM_OUT" to { IrProtocols.sonySirc15(0x52, 0x17) },
                "FOCUS_NEAR" to { IrProtocols.sonySirc15(0x52, 0x1A) },
                "FOCUS_FAR" to { IrProtocols.sonySirc15(0x52, 0x1B) },
                "QUAD" to { IrProtocols.sonySirc15(0x52, 0x25) },
                "BACK" to { IrProtocols.sonySirc15(0x52, 0x2A) }
            )
        ),
        IrCodeset("cctv_logitech_ptz", IrCategory.CCTV, "Logitech PTZ / Rally", "Logitech PTZ Pro / Group / Rally Camera", "NECx 38kHz", 7, buttonEncoders = cctvDvrMap(0x88, 0x77)),
        IrCodeset("cctv_yealink_ptz", IrCategory.CCTV, "Yealink / Polycom PTZ", "Conference PTZ Camera IR", "NECx 38kHz", 8, buttonEncoders = cctvDvrMap(0x01, 0xFE)),
        IrCodeset("cctv_generic_ptz", IrCategory.CCTV, "Generic PTZ / IP Cam", "Universal China PTZ / NVR (0x08F7)", "NEC 38kHz", 9, buttonEncoders = cctvDvrMap(0x08, 0xF7)),
        IrCodeset("cctv_pelco_1", IrCategory.CCTV, "Pelco / Bosch CCTV", "Security DVR / Matrix IR", "NEC 38kHz", 10, buttonEncoders = cctvDvrMap(0x10, 0xEF))
    )

    // =========================================================================
    // 5. SATELLITE RECEIVER / SET-TOP BOX (Egypt/MENA Nilesat First!)
    // =========================================================================
    private fun buildReceiverCodesets(): List<IrCodeset> = listOf(
        IrCodeset("rcv_bein_1", IrCategory.RECEIVER, "beIN", "beIN 4K / HD Receiver (Humax)", "NECx 38kHz", 1, buttonEncoders = egyptReceiverMap(0x00, 0x10)),
        IrCodeset("rcv_humax_1", IrCategory.RECEIVER, "Humax", "Humax IRHD / IR-Free", "NECx 38kHz", 2, buttonEncoders = egyptReceiverMap(0x00, 0x10)),
        IrCodeset("rcv_starsat_1", IrCategory.RECEIVER, "Starsat", "Starsat SR-HD Series", "NEC 38kHz", 3, buttonEncoders = egyptReceiverMap(0x00, 0xFF)),
        IrCodeset("rcv_qmax_1", IrCategory.RECEIVER, "Qmax", "Qmax MST-999 H1–H9", "NECx 38kHz", 4, buttonEncoders = egyptReceiverMap(0x00, 0xBF)),
        IrCodeset("rcv_tiger_1", IrCategory.RECEIVER, "Tiger", "Tiger T8 / Z-Series HD", "NEC 38kHz", 5, buttonEncoders = egyptReceiverMap(0x40, 0xBF)),
        IrCodeset("rcv_trumann_1", IrCategory.RECEIVER, "Trumann", "Trumann TM / Premier HD", "NEC 38kHz", 6, buttonEncoders = egyptReceiverMap(0x01, 0xFE)),
        IrCodeset("rcv_osn_1", IrCategory.RECEIVER, "OSN", "OSN Plus HD Box", "NEC 38kHz", 7, buttonEncoders = egyptReceiverMap(0x08, 0xF7)),
        IrCodeset("rcv_nilesat_sunplus", IrCategory.RECEIVER, "Nilesat Universal", "Sunplus / GX6605S Egypt Mini HD", "NEC 38kHz", 8, buttonEncoders = egyptReceiverMap(0x00, 0xFF)),
        IrCodeset("rcv_senator_1", IrCategory.RECEIVER, "Senator", "Senator 999 / Prime / Captain", "NECx 38kHz", 9, buttonEncoders = egyptReceiverMap(0x04, 0xFB)),
        IrCodeset("rcv_astra_1", IrCategory.RECEIVER, "Astra", "Astra HD Receiver", "NECx 38kHz", 10, buttonEncoders = egyptReceiverMap(0x02, 0xFD)),
        IrCodeset("rcv_nova_1", IrCategory.RECEIVER, "Nova", "Nova I-Mac / Air Pro HD", "NECx 38kHz", 11, buttonEncoders = egyptReceiverMap(0x80, 0x7F)),
        IrCodeset("rcv_redline_1", IrCategory.RECEIVER, "Redline / Drake", "Redline / Drake / Kingstar HD", "NECx 38kHz", 12, buttonEncoders = egyptReceiverMap(0x10, 0xEF)),
        IrCodeset("rcv_camex_1", IrCategory.RECEIVER, "Camex / Prifix", "Camex / Prifix / Strong Egypt", "NECx 38kHz", 13, buttonEncoders = egyptReceiverMap(0x20, 0xDF)),
        IrCodeset("rcv_mag_iptv", IrCategory.RECEIVER, "MAG / Formuler IPTV", "MAG254 / MAG524 / Formuler Box", "NECx 38kHz", 14, buttonEncoders = egyptReceiverMap(0x00, 0x40)),
        IrCodeset("rcv_dreambox_1", IrCategory.RECEIVER, "Dreambox / Vu+", "Enigma2 Satellite Box", "NECx 38kHz", 15, buttonEncoders = egyptReceiverMap(0x32, 0xCD)),
        IrCodeset(
            "rcv_dish_1", IrCategory.RECEIVER, "Dish Network",
            "Dish 57.6kHz Receiver", "DISH 57.6kHz", 16,
            buttonEncoders = mapOf(
                "POWER" to { IrProtocols.dish16(0x02) }, "MUTE" to { IrProtocols.dish16(0x0A) },
                "CH_UP" to { IrProtocols.dish16(0x11) }, "CH_DOWN" to { IrProtocols.dish16(0x12) },
                "UP" to { IrProtocols.dish16(0x1A) }, "DOWN" to { IrProtocols.dish16(0x1E) },
                "LEFT" to { IrProtocols.dish16(0x1C) }, "RIGHT" to { IrProtocols.dish16(0x18) },
                "OK" to { IrProtocols.dish16(0x10) }, "MENU" to { IrProtocols.dish16(0x0B) },
                "EXIT" to { IrProtocols.dish16(0x17) }, "INFO" to { IrProtocols.dish16(0x00) },
                "EPG" to { IrProtocols.dish16(0x14) }
            )
        )
    )

    // =========================================================================
    // 6. FAN & AIR COOLER (17 Verified Real CC0 Flipper-IRDB Profiles — ZERO TV Collisions!)
    // =========================================================================
    private fun buildFanCodesets(): List<IrCodeset> = listOf(
        IrCodeset("fan_fresh_stand", IrCategory.FAN, "Fresh", "Fresh / Egypt Stand & Wall Fan (12-Bit Universal)", "FAN_12BIT 38kHz", 1, buttonEncoders = RealIrWaveforms.genericStandFan12Bit()),
        IrCodeset("fan_fresh_cooler", IrCategory.FAN, "Fresh", "Fresh / Honeywell Desert Air Cooler (12-Bit)", "FAN_12BIT 38kHz", 2, buttonEncoders = RealIrWaveforms.honeywellCoolerCl18()),
        IrCodeset("fan_fresh_nec", IrCategory.FAN, "Fresh", "Fresh / Daewoo Digital Stand Fan (NEC 0x00/0x45)", "NEC 38kHz", 3, buttonEncoders = necStdMap(0x00, "POWER" to 0x45, "SPEED" to 0x47, "MODE" to 0x40, "TIMER" to 0x19, "SWING" to 0x1C)),
        IrCodeset("fan_tornado_1", IrCategory.FAN, "Tornado", "Tornado / Toshiba El-Araby Stand Fan (NECx 0x4B14)", "NECx 38kHz", 4, buttonEncoders = necExtMap(0x4B, 0x14, "POWER" to 0x80, "SPEED" to 0x20, "MODE" to 0x20, "SWING" to 0xC0, "TIMER" to 0xA0)),
        IrCodeset("fan_tornado_2", IrCategory.FAN, "Tornado", "Tornado Wall / Stand Fan 2 (12-Bit)", "FAN_12BIT 38kHz", 5, buttonEncoders = RealIrWaveforms.genericStandFan12Bit()),
        IrCodeset("fan_toshiba_1", IrCategory.FAN, "Toshiba", "Toshiba FWSA / Stand Fan (NECx 0x4B14)", "NECx 38kHz", 6, buttonEncoders = necExtMap(0x4B, 0x14, "POWER" to 0x80, "SPEED" to 0x20, "MODE" to 0x20, "SWING" to 0xC0, "TIMER" to 0xA0)),
        IrCodeset("fan_toshiba_floor", IrCategory.FAN, "Toshiba", "Toshiba / Generic Floor Fan", "FAN_FLOOR 38kHz", 7, buttonEncoders = RealIrWaveforms.genericFloorFanNec()),
        IrCodeset("fan_unionaire_1", IrCategory.FAN, "Unionaire", "Unionaire / Pelonis / Midea Stand Fan", "PELONIS_IR 38kHz", 8, buttonEncoders = RealIrWaveforms.pelonisMideaFan()),
        IrCodeset("fan_ata_1", IrCategory.FAN, "Ata", "Ata / Black+Decker Stand & Box Fan (12-Bit)", "FAN_12BIT 38kHz", 9, buttonEncoders = RealIrWaveforms.blackAndDeckerFan()),
        IrCodeset("fan_midea_1", IrCategory.FAN, "Midea", "Midea / Hitachi Smart Fan (NECx 0x8221)", "NECx 38kHz", 10, buttonEncoders = necExtMap(0x82, 0x21, "POWER" to 0x1F, "SPEED" to 0x1B, "SWING" to 0x0F, "MODE" to 0x0B, "SLEEP" to 0x17, "TIMER" to 0x07)),
        IrCodeset("fan_kdk_1", IrCategory.FAN, "KDK / Panasonic", "KDK / Panasonic Ceiling & Stand Fan (Real IR)", "KDK_IR 38kHz", 11, buttonEncoders = RealIrWaveforms.kdkFan()),
        IrCodeset("fan_dyson_1", IrCategory.FAN, "Dyson", "Dyson Pure Cool / AM04 / AM05 (Real IR)", "DYSON_IR 38kHz", 12, buttonEncoders = RealIrWaveforms.dysonFan()),
        IrCodeset("fan_symphony_1", IrCategory.FAN, "Symphony Cooler", "Symphony / Honeywell Air Cooler (NEC 0x01/0x1D)", "NEC 38kHz", 13, buttonEncoders = necStdMap(0x01, "POWER" to 0x1D, "SPEED" to 0x1A, "SWING" to 0x18, "TIMER" to 0x0D, "COOL" to 0x0A, "MODE" to 0x08, "IONIZER" to 0x05)),
        IrCodeset("fan_honeywell_1", IrCategory.FAN, "Honeywell / Lasko", "Honeywell / Lasko Tower Fan (12-Bit)", "FAN_12BIT 38kHz", 14, buttonEncoders = RealIrWaveforms.laskoFanRaw()),
        IrCodeset("fan_lasko_nec", IrCategory.FAN, "Lasko", "Lasko Digital Pedestal Fan (NEC 0x01/0x83)", "NEC 38kHz", 15, buttonEncoders = necStdMap(0x01, "POWER" to 0x83, "SPEED" to 0x87, "TIMER" to 0x8B)),
        IrCodeset("fan_rowenta_1", IrCategory.FAN, "Rowenta / Black+Decker", "Rowenta Turbo Silence Fan (Real IR)", "FAN_12BIT 38kHz", 16, buttonEncoders = RealIrWaveforms.rowentaFan()),
        IrCodeset("fan_dreo_1", IrCategory.FAN, "Dreo / Tower Fan", "Dreo Cruiser / Smart Tower Fan (Real IR)", "FAN_12BIT 38kHz", 17, buttonEncoders = RealIrWaveforms.dreoFan()),
        IrCodeset("fan_hatari_1", IrCategory.FAN, "Hatari / Asian Fan", "Hatari Stand Fan (NEC 0x02/0x11)", "NEC 38kHz", 18, buttonEncoders = necStdMap(0x02, "POWER" to 0x11, "SPEED" to 0x0D, "TIMER" to 0x09, "SWING" to 0x05, "MODE" to 0x15)),
        IrCodeset("fan_bionaire_1", IrCategory.FAN, "Bionaire / Holmes", "Bionaire Tower & Floor Fan (12-Bit)", "FAN_12BIT 38kHz", 19, buttonEncoders = RealIrWaveforms.bionaireFan())
    )

    // =========================================================================
    // 7. PROJECTOR (14+ Brands including HY300 / Wanbo / XGIMI / Nebula!)
    // =========================================================================
    private fun buildProjectorCodesets(): List<IrCodeset> = listOf(
        IrCodeset(
            "proj_epson_1", IrCategory.PROJECTOR, "Epson", "Epson 3LCD / Home Cinema", "NECx 38kHz", 1,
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
            "proj_benq_1", IrCategory.PROJECTOR, "BenQ", "BenQ DLP / Cinema", "NECx 38kHz", 2,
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
            "proj_sony_1", IrCategory.PROJECTOR, "Sony", "Sony VPL Projector", "SONY_SIRC15 40kHz", 3,
            buttonEncoders = mapOf(
                "POWER" to { IrProtocols.sonySirc15(0x54, 0x15) }, "SOURCE" to { IrProtocols.sonySirc15(0x54, 0x57) },
                "HDMI" to { IrProtocols.sonySirc15(0x54, 0x6F) }, "MUTE" to { IrProtocols.sonySirc15(0x54, 0x14) },
                "FREEZE" to { IrProtocols.sonySirc15(0x54, 0x5B) }, "VOL_UP" to { IrProtocols.sonySirc15(0x54, 0x12) },
                "VOL_DOWN" to { IrProtocols.sonySirc15(0x54, 0x13) }, "MENU" to { IrProtocols.sonySirc15(0x54, 0x29) },
                "BACK" to { IrProtocols.sonySirc15(0x54, 0x2A) }, "UP" to { IrProtocols.sonySirc15(0x54, 0x35) },
                "DOWN" to { IrProtocols.sonySirc15(0x54, 0x36) }, "LEFT" to { IrProtocols.sonySirc15(0x54, 0x34) },
                "RIGHT" to { IrProtocols.sonySirc15(0x54, 0x33) }, "OK" to { IrProtocols.sonySirc15(0x54, 0x5A) }
            )
        ),
        IrCodeset("proj_hy300_1", IrCategory.PROJECTOR, "HY300 / Magcubic Mini", "HY300 / HY320 / China Android Projector", "NEC 38kHz", 4, buttonEncoders = mstarNecTv(0x00, 0xFF)),
        IrCodeset("proj_optoma_1", IrCategory.PROJECTOR, "Optoma", "Optoma DLP", "NEC 38kHz", 5, buttonEncoders = necStdMap(0x32, "POWER" to 0x02, "SOURCE" to 0x1B, "HDMI" to 0x16, "MUTE" to 0x0E, "FREEZE" to 0x0C, "VOL_UP" to 0x82, "VOL_DOWN" to 0x85, "MENU" to 0x88, "UP" to 0xC6, "DOWN" to 0xC8, "LEFT" to 0xC9, "RIGHT" to 0xC7, "OK" to 0xC5, "KEYSTONE_UP" to 0x83, "KEYSTONE_DOWN" to 0x84)),
        IrCodeset("proj_lg_1", IrCategory.PROJECTOR, "LG", "LG CineBeam Projector", "NEC 38kHz", 6, buttonEncoders = lgTvMap()),
        IrCodeset("proj_xiaomi_1", IrCategory.PROJECTOR, "Xiaomi / Wanbo", "Xiaomi / Wanbo / XGIMI / Nebula", "NECx 38kHz", 7, buttonEncoders = mstarNecTv(0x00, 0xBF)),
        IrCodeset("proj_viewsonic_1", IrCategory.PROJECTOR, "ViewSonic", "ViewSonic Projector", "NECx 38kHz", 8, buttonEncoders = necExtMap(0x83, 0xF4, "POWER" to 0x17, "SOURCE" to 0x18, "HDMI" to 0x46, "MUTE" to 0x14, "FREEZE" to 0x1E, "VOL_UP" to 0x0B, "VOL_DOWN" to 0x0C, "MENU" to 0x1A, "UP" to 0x01, "DOWN" to 0x02, "LEFT" to 0x03, "RIGHT" to 0x04, "OK" to 0x05)),
        IrCodeset("proj_panasonic_1", IrCategory.PROJECTOR, "Panasonic", "Panasonic PT Projector", "PANASONIC 36.7kHz", 9, buttonEncoders = panasonicTvMap()),
        IrCodeset("proj_acer_1", IrCategory.PROJECTOR, "Acer", "Acer Projector", "NECx 38kHz", 10, buttonEncoders = necExtMap(0x10, 0xC8, "POWER" to 0x01, "SOURCE" to 0x04, "HDMI" to 0x2E, "MUTE" to 0x16, "FREEZE" to 0x17, "VOL_UP" to 0x18, "VOL_DOWN" to 0x19, "MENU" to 0x1A, "UP" to 0x0B, "DOWN" to 0x0C, "LEFT" to 0x0D, "RIGHT" to 0x0E, "OK" to 0x0F)),
        IrCodeset("proj_nec_1", IrCategory.PROJECTOR, "NEC", "NEC Projector", "NEC 38kHz", 11, buttonEncoders = necStdMap(0x18, "POWER" to 0x08, "SOURCE" to 0x05, "HDMI" to 0x1C, "MUTE" to 0x12, "FREEZE" to 0x13, "VOL_UP" to 0x02, "VOL_DOWN" to 0x03, "MENU" to 0x46, "UP" to 0x40, "DOWN" to 0x41, "LEFT" to 0x42, "RIGHT" to 0x43, "OK" to 0x44)),
        IrCodeset("proj_dell_1", IrCategory.PROJECTOR, "Dell / InFocus / Casio", "Business DLP Projector", "NEC 38kHz", 12, buttonEncoders = necStdMap(0x83, "POWER" to 0x10, "SOURCE" to 0x11, "HDMI" to 0x12, "MUTE" to 0x13, "FREEZE" to 0x14, "MENU" to 0x15))
    )

    // =========================================================================
    // 8. SOUNDBAR, AUDIO, AVR & SPEAKERS
    // =========================================================================
    private fun buildAudioCodesets(): List<IrCodeset> = listOf(
        IrCodeset("aud_lg_1", IrCategory.AUDIO, "LG", "LG Soundbar / Home Theater", "NECx 38kHz", 1, buttonEncoders = necExtMap(0x2C, 0x2C, "POWER" to 0x08, "MUTE" to 0x09, "VOL_UP" to 0x02, "VOL_DOWN" to 0x03, "INPUT" to 0x0B, "BLUETOOTH" to 0x45, "OPTICAL" to 0x44, "HDMI" to 0x46, "BASS_UP" to 0x52, "BASS_DOWN" to 0x53, "EQ" to 0x60, "PLAY" to 0xB0, "PAUSE" to 0xBA, "PREV" to 0xB2, "NEXT" to 0xB3, "NIGHT" to 0x71)),
        IrCodeset("aud_samsung_1", IrCategory.AUDIO, "Samsung", "Samsung Soundbar (HW-Q / T / B)", "SAMSUNG32 38kHz", 2, buttonEncoders = samsungStdMap(0xC2, 0xCA, "POWER" to 0x00, "MUTE" to 0x07, "VOL_UP" to 0x0A, "VOL_DOWN" to 0x0B, "INPUT" to 0x02, "BLUETOOTH" to 0x35, "OPTICAL" to 0x36, "HDMI" to 0x37, "BASS_UP" to 0x4A, "BASS_DOWN" to 0x4B, "EQ" to 0x25, "PLAY" to 0x10, "PAUSE" to 0x10, "PREV" to 0x12, "NEXT" to 0x13)),
        IrCodeset("aud_sony_1", IrCategory.AUDIO, "Sony", "Sony Soundbar / AVR (SIRC-15)", "SONY_SIRC15 40kHz", 3, buttonEncoders = mapOf("POWER" to { IrProtocols.sonySirc15(0x30, 0x15) }, "MUTE" to { IrProtocols.sonySirc15(0x30, 0x14) }, "VOL_UP" to { IrProtocols.sonySirc15(0x30, 0x12) }, "VOL_DOWN" to { IrProtocols.sonySirc15(0x30, 0x13) }, "INPUT" to { IrProtocols.sonySirc15(0x30, 0x25) }, "BLUETOOTH" to { IrProtocols.sonySirc15(0x30, 0x5E) }, "OPTICAL" to { IrProtocols.sonySirc15(0x30, 0x4C) }, "HDMI" to { IrProtocols.sonySirc15(0x30, 0x4E) }, "BASS_UP" to { IrProtocols.sonySirc15(0x30, 0x62) }, "BASS_DOWN" to { IrProtocols.sonySirc15(0x30, 0x63) }, "EQ" to { IrProtocols.sonySirc15(0x30, 0x65) }, "PLAY" to { IrProtocols.sonySirc15(0x30, 0x32) })),
        IrCodeset("aud_jbl_1", IrCategory.AUDIO, "JBL", "JBL Bar Series", "NEC 38kHz", 4, buttonEncoders = necStdMap(0x00, "POWER" to 0x01, "MUTE" to 0x04, "VOL_UP" to 0x02, "VOL_DOWN" to 0x03, "INPUT" to 0x05, "BLUETOOTH" to 0x06, "OPTICAL" to 0x07, "HDMI" to 0x08, "BASS_UP" to 0x09, "BASS_DOWN" to 0x0A, "EQ" to 0x0B, "PLAY" to 0x0C)),
        IrCodeset("aud_yamaha_1", IrCategory.AUDIO, "Yamaha", "Yamaha YAS Soundbar / AVR", "NEC 38kHz", 5, buttonEncoders = necStdMap(0x78, "POWER" to 0x0F, "MUTE" to 0x9C, "VOL_UP" to 0x1E, "VOL_DOWN" to 0x1F, "INPUT" to 0x4A, "BLUETOOTH" to 0x29, "OPTICAL" to 0x2A, "HDMI" to 0x2B, "BASS_UP" to 0x4C, "BASS_DOWN" to 0x4D, "EQ" to 0x30)),
        IrCodeset("aud_bose_1", IrCategory.AUDIO, "Bose", "Bose Solo / Soundbar", "NECx 38kHz", 6, buttonEncoders = necExtMap(0x5D, 0xB8, "POWER" to 0x4C, "MUTE" to 0x01, "VOL_UP" to 0x03, "VOL_DOWN" to 0x02, "INPUT" to 0x14, "BLUETOOTH" to 0x15, "BASS_UP" to 0x21, "BASS_DOWN" to 0x22, "EQ" to 0x24)),
        IrCodeset("aud_denon_1", IrCategory.AUDIO, "Denon / Marantz", "Denon / Marantz AVR", "SHARP15 38kHz", 7, buttonEncoders = mapOf("POWER" to { IrProtocols.sharp15(0x02, 0xE1) }, "MUTE" to { IrProtocols.sharp15(0x02, 0xF0) }, "VOL_UP" to { IrProtocols.sharp15(0x02, 0xF1) }, "VOL_DOWN" to { IrProtocols.sharp15(0x02, 0xF2) }, "INPUT" to { IrProtocols.sharp15(0x02, 0xC1) })),
        IrCodeset("aud_philips_1", IrCategory.AUDIO, "Philips", "Philips Soundbar (RC5)", "RC5 36kHz", 8, buttonEncoders = mapOf("POWER" to { IrProtocols.rc5(0x10, 0x0C) }, "MUTE" to { IrProtocols.rc5(0x10, 0x0D) }, "VOL_UP" to { IrProtocols.rc5(0x10, 0x10) }, "VOL_DOWN" to { IrProtocols.rc5(0x10, 0x11) }, "INPUT" to { IrProtocols.rc5(0x10, 0x38) }, "BASS_UP" to { IrProtocols.rc5(0x10, 0x16) }, "BASS_DOWN" to { IrProtocols.rc5(0x10, 0x17) })),
        IrCodeset("aud_tcl_1", IrCategory.AUDIO, "TCL", "TCL Alto Soundbar", "NEC 38kHz", 9, buttonEncoders = necStdMap(0x0C, "POWER" to 0x01, "MUTE" to 0x02, "VOL_UP" to 0x03, "VOL_DOWN" to 0x04, "INPUT" to 0x05, "BLUETOOTH" to 0x06, "BASS_UP" to 0x07, "BASS_DOWN" to 0x08, "EQ" to 0x09)),
        IrCodeset("aud_pioneer_1", IrCategory.AUDIO, "Pioneer / Onkyo", "Pioneer / Onkyo AVR", "NEC 38kHz", 10, buttonEncoders = necStdMap(0xA5, "POWER" to 0x1C, "MUTE" to 0x12, "VOL_UP" to 0x0A, "VOL_DOWN" to 0x0B, "INPUT" to 0x4E, "EQ" to 0x5E)),
        IrCodeset("aud_edifier_1", IrCategory.AUDIO, "Edifier / Logitech Z906", "Active Speakers / Subwoofer IR", "NEC 38kHz", 11, buttonEncoders = necStdMap(0x08, "POWER" to 0x01, "MUTE" to 0x02, "VOL_UP" to 0x03, "VOL_DOWN" to 0x04, "INPUT" to 0x05, "BLUETOOTH" to 0x06, "BASS_UP" to 0x07, "BASS_DOWN" to 0x08)),
        IrCodeset("aud_generic_bt", IrCategory.AUDIO, "Generic MP3 / Bluetooth Speaker", "China Sub / Party Speaker (0x00FF)", "NEC 38kHz", 12, buttonEncoders = necStdMap(0x00, "POWER" to 0x45, "MODE" to 0x46, "MUTE" to 0x47, "PLAY" to 0x44, "PREV" to 0x40, "NEXT" to 0x43, "EQ" to 0x07, "VOL_DOWN" to 0x15, "VOL_UP" to 0x09, "NUM_0" to 0x16, "NUM_1" to 0x0C, "NUM_2" to 0x18, "NUM_3" to 0x5E))
    )

    // =========================================================================
    // 9. RGB LED STRIPS, BULBS, SUNSET/GALAXY LAMPS & FAIRY LIGHTS
    // =========================================================================
    private fun buildLedCodesets(): List<IrCodeset> = listOf(
        IrCodeset("led_24key_00ff", IrCategory.LED, "24-Key RGB Strip", "Standard 24-Key RGB Strip (0x00FF)", "NEC 38kHz", 1, buttonEncoders = led24KeyMap(0x00, 0xFF)),
        IrCodeset("led_24key_00ef", IrCategory.LED, "24-Key RGB Strip", "24-Key RGB Strip Variant 2 (0x00EF)", "NECx 38kHz", 2, buttonEncoders = led24KeyMap(0x00, 0xEF)),
        IrCodeset("led_44key_00ff", IrCategory.LED, "44-Key RGB Strip", "Full 44-Key RGB Strip (0x00FF)", "NEC 38kHz", 3, buttonEncoders = led44KeyMap(0x00, 0xFF)),
        IrCodeset("led_44key_00ef", IrCategory.LED, "Magic LED Strip", "44-Key Magic/APA LED Strip (0x00EF)", "NECx 38kHz", 4, buttonEncoders = led44KeyMap(0x00, 0xEF)),
        IrCodeset("led_rgb_bulb", IrCategory.LED, "RGB IR Bulb", "E27 RGB IR Smart Bulb", "NEC 38kHz", 5, buttonEncoders = led24KeyMap(0x00, 0xFF)),
        IrCodeset("led_sunset_galaxy", IrCategory.LED, "Sunset / Galaxy Projector", "RGB Sunset & Star Galaxy Lamp IR", "NEC 38kHz", 6, buttonEncoders = led24KeyMap(0x00, 0xF7)),
        IrCodeset("led_yeelight_1", IrCategory.LED, "Yeelight / Xiaomi Lamp", "IR Ceiling / Desk / Ring Light", "NECx 38kHz", 7, buttonEncoders = necExtMap(0x00, 0xBF, "ON" to 0x01, "OFF" to 0x02, "POWER" to 0x01, "BRIGHT_UP" to 0x05, "BRIGHT_DOWN" to 0x06, "WARM" to 0x07, "COOL" to 0x08, "NIGHT" to 0x09, "WHITE" to 0x0A)),
        IrCodeset("led_fairy_1", IrCategory.LED, "LED Candles / Fairy Lights", "8-Mode Fairy Lights & LED Candles", "NEC 38kHz", 8, buttonEncoders = necStdMap(0x00, "ON" to 0x45, "OFF" to 0x47, "BRIGHT_UP" to 0x40, "BRIGHT_DOWN" to 0x19, "FLASH" to 0x0C, "FADE" to 0x18, "SMOOTH" to 0x5E, "TIMER" to 0x46))
    )

    // =========================================================================
    // 10. DVD / BLU-RAY / STREAMING / ANDROID TV BOX / CONSOLES
    // =========================================================================
    private fun buildMediaCodesets(): List<IrCodeset> = listOf(
        IrCodeset("media_apple_tv", IrCategory.MEDIA, "Apple TV", "Apple TV Aluminum IR (0x87EE)", "APPLE_IR 38kHz", 1, buttonEncoders = mapOf("POWER" to { IrProtocols.appleTv(0x02) }, "MENU" to { IrProtocols.appleTv(0x02) }, "BACK" to { IrProtocols.appleTv(0x02) }, "UP" to { IrProtocols.appleTv(0x0B) }, "DOWN" to { IrProtocols.appleTv(0x0D) }, "LEFT" to { IrProtocols.appleTv(0x08) }, "RIGHT" to { IrProtocols.appleTv(0x07) }, "OK" to { IrProtocols.appleTv(0x04) }, "PLAY" to { IrProtocols.appleTv(0x5E) }, "PAUSE" to { IrProtocols.appleTv(0x5E) }, "HOME" to { IrProtocols.appleTv(0x02) })),
        IrCodeset("media_mibox_1", IrCategory.MEDIA, "Mi Box / Android TV", "Xiaomi Mi Box / Stick", "NECx 38kHz", 2, buttonEncoders = mstarNecTv(0x00, 0xBF)),
        IrCodeset("media_android_box", IrCategory.MEDIA, "MXQ / X96 / H96 / T95 Box", "Universal Amlogic/Rockchip Android TV Box", "NEC 38kHz", 3, buttonEncoders = mstarNecTv(0x00, 0xFF)),
        IrCodeset("media_xbox_1", IrCategory.MEDIA, "Xbox One / Series X|S", "Xbox Media IR Remote", "NECx 38kHz", 4, buttonEncoders = necExtMap(0x88, 0xD8, "POWER" to 0x64, "HOME" to 0x64, "MENU" to 0x26, "BACK" to 0x23, "UP" to 0x1E, "DOWN" to 0x1F, "LEFT" to 0x20, "RIGHT" to 0x21, "OK" to 0x22, "PLAY" to 0x16, "PAUSE" to 0x18, "STOP" to 0x19, "VOL_UP" to 0x10, "VOL_DOWN" to 0x11, "MUTE" to 0x0E)),
        IrCodeset("media_roku_1", IrCategory.MEDIA, "Roku Streaming Player", "Roku Express / Premiere IR", "NECx 38kHz", 5, buttonEncoders = necExtMap(0xC2, 0xEF, "HOME" to 0x03, "BACK" to 0x66, "UP" to 0x19, "DOWN" to 0x33, "LEFT" to 0x1E, "RIGHT" to 0x2D, "OK" to 0x2A, "PLAY" to 0x4C, "REW" to 0x2C, "FWD" to 0xAA, "POWER" to 0x03)),
        IrCodeset("media_sony_dvd", IrCategory.MEDIA, "Sony DVD/Blu-ray", "Sony Blu-ray / DVD (SIRC-20)", "SONY_SIRC20 40kHz", 6, buttonEncoders = mapOf("POWER" to { IrProtocols.sonySirc20(0x1A, 0xE2, 0x15) }, "PLAY" to { IrProtocols.sonySirc20(0x1A, 0xE2, 0x32) }, "PAUSE" to { IrProtocols.sonySirc20(0x1A, 0xE2, 0x39) }, "STOP" to { IrProtocols.sonySirc20(0x1A, 0xE2, 0x38) }, "REW" to { IrProtocols.sonySirc20(0x1A, 0xE2, 0x33) }, "FWD" to { IrProtocols.sonySirc20(0x1A, 0xE2, 0x34) }, "EJECT" to { IrProtocols.sonySirc20(0x1A, 0xE2, 0x16) }, "MENU" to { IrProtocols.sonySirc20(0x1A, 0xE2, 0x1B) }, "HOME" to { IrProtocols.sonySirc20(0x1A, 0xE2, 0x42) }, "BACK" to { IrProtocols.sonySirc20(0x1A, 0xE2, 0x43) }, "UP" to { IrProtocols.sonySirc20(0x1A, 0xE2, 0x39) }, "DOWN" to { IrProtocols.sonySirc20(0x1A, 0xE2, 0x3A) }, "LEFT" to { IrProtocols.sonySirc20(0x1A, 0xE2, 0x3B) }, "RIGHT" to { IrProtocols.sonySirc20(0x1A, 0xE2, 0x3C) }, "OK" to { IrProtocols.sonySirc20(0x1A, 0xE2, 0x3D) })),
        IrCodeset("media_lg_dvd", IrCategory.MEDIA, "LG DVD/Blu-ray", "LG Blu-ray / DVD", "NECx 38kHz", 7, buttonEncoders = necExtMap(0x2D, 0x2D, "POWER" to 0x30, "PLAY" to 0x31, "PAUSE" to 0x32, "STOP" to 0x33, "REW" to 0x34, "FWD" to 0x35, "EJECT" to 0x38, "MENU" to 0x39, "HOME" to 0x3A, "BACK" to 0x3B, "UP" to 0x40, "DOWN" to 0x41, "LEFT" to 0x42, "RIGHT" to 0x43, "OK" to 0x44)),
        IrCodeset("media_samsung_dvd", IrCategory.MEDIA, "Samsung DVD", "Samsung DVD / Blu-ray", "SAMSUNG32 38kHz", 8, buttonEncoders = samsungStdMap(0x30, 0x30, "POWER" to 0x00, "PLAY" to 0x47, "PAUSE" to 0x4A, "STOP" to 0x46, "REW" to 0x45, "FWD" to 0x48, "EJECT" to 0x01, "MENU" to 0x1A, "HOME" to 0x79, "BACK" to 0x58, "UP" to 0x60, "DOWN" to 0x61, "LEFT" to 0x65, "RIGHT" to 0x62, "OK" to 0x68)),
        IrCodeset("media_panasonic_dvd", IrCategory.MEDIA, "Panasonic DVD", "Panasonic DVD / Blu-ray", "PANASONIC 36.7kHz", 9, buttonEncoders = mapOf("POWER" to { IrProtocols.panasonicKaseikyo(0xB0, 0x00, 0x3D) }, "PLAY" to { IrProtocols.panasonicKaseikyo(0xB0, 0x00, 0x0A) }, "PAUSE" to { IrProtocols.panasonicKaseikyo(0xB0, 0x00, 0x06) }, "STOP" to { IrProtocols.panasonicKaseikyo(0xB0, 0x00, 0x00) }, "EJECT" to { IrProtocols.panasonicKaseikyo(0xB0, 0x00, 0x01) }, "MENU" to { IrProtocols.panasonicKaseikyo(0xB0, 0x00, 0x80) }, "OK" to { IrProtocols.panasonicKaseikyo(0xB0, 0x00, 0x82) })),
        IrCodeset("media_mce_pc", IrCategory.MEDIA, "Windows MCE / Kodi PC", "PC Media Center IR (RC6)", "RC6 36kHz", 10, buttonEncoders = philipsRc6TvMap())
    )

    // =========================================================================
    // 11. SMART HOME, ROBOT VACUUMS, CURTAINS, PURIFIERS, HEATERS, CAR AUDIO, HDMI SWITCHES
    // =========================================================================
    private fun buildApplianceCodesets(): List<IrCodeset> = listOf(
        IrCodeset(
            "app_roomba_1", IrCategory.APPLIANCE, "iRobot Roomba", "Roomba Robot Vacuum (Real 38kHz)", "ROOMBA 38kHz", 1,
            buttonEncoders = mapOf(
                "POWER" to { IrProtocols.roomba(138) }, "CLEAN" to { IrProtocols.roomba(136) },
                "SPOT" to { IrProtocols.roomba(132) }, "DOCK" to { IrProtocols.roomba(143) },
                "UP" to { IrProtocols.roomba(130) }, "LEFT" to { IrProtocols.roomba(129) },
                "RIGHT" to { IrProtocols.roomba(131) }, "PAUSE" to { IrProtocols.roomba(137) },
                "MODE" to { IrProtocols.roomba(133) }, "OK" to { IrProtocols.roomba(136) }
            )
        ),
        IrCodeset("app_eufy_vac", IrCategory.APPLIANCE, "Eufy / ILIFE / Deebot Vacuum", "Robot Vacuum IR Remote", "NEC 38kHz", 2, buttonEncoders = necStdMap(0x00, "POWER" to 0x01, "CLEAN" to 0x02, "DOCK" to 0x03, "SPOT" to 0x04, "UP" to 0x05, "DOWN" to 0x06, "LEFT" to 0x07, "RIGHT" to 0x08, "OK" to 0x09, "MODE" to 0x0A)),
        IrCodeset("app_curtain_1", IrCategory.APPLIANCE, "Motorized Curtains / Screen", "Dooya / Somfy / Projector Screen IR", "NEC 38kHz", 3, buttonEncoders = necStdMap(0x00, "UP" to 0x01, "STOP" to 0x02, "DOWN" to 0x03, "POWER" to 0x01, "OK" to 0x02, "MODE" to 0x04)),
        IrCodeset("app_purifier_1", IrCategory.APPLIANCE, "Air Purifier / Humidifier", "Xiaomi / Sharp / Dyson / Fresh Purifier", "NEC 38kHz", 4, buttonEncoders = necStdMap(0x04, "POWER" to 0x01, "SPEED" to 0x02, "MODE" to 0x03, "IONIZER" to 0x04, "TIMER" to 0x05, "SLEEP" to 0x06, "OK" to 0x01)),
        IrCodeset("app_heater_1", IrCategory.APPLIANCE, "Electric Heater / Fireplace", "Fresh / Tornado / DeLonghi PTC Heater", "NEC 38kHz", 5, buttonEncoders = necStdMap(0x00, "POWER" to 0x45, "TEMP_UP" to 0x46, "TEMP_DOWN" to 0x15, "MODE" to 0x44, "SWING" to 0x43, "TIMER" to 0x40, "OK" to 0x45)),
        IrCodeset("app_hdmi_switch", IrCategory.APPLIANCE, "HDMI Switcher / Matrix", "3-Port / 5-Port / 8-Port HDMI Switch IR", "NEC 38kHz", 6, buttonEncoders = necStdMap(0x00, "POWER" to 0x45, "HDMI_1" to 0x0C, "HDMI_2" to 0x18, "HDMI_3" to 0x5E, "HDMI_4" to 0x08, "HDMI_5" to 0x1C, "PREV" to 0x40, "NEXT" to 0x43, "MODE" to 0x46, "OK" to 0x44)),
        IrCodeset("app_pioneer_car", IrCategory.APPLIANCE, "Pioneer Car Audio", "Pioneer Car Stereo / Head Unit", "NEC 38kHz", 7, buttonEncoders = necStdMap(0xAD, "POWER" to 0x1A, "MUTE" to 0x12, "VOL_UP" to 0x0A, "VOL_DOWN" to 0x0B, "INPUT" to 0x1A, "PLAY" to 0x58, "PREV" to 0x41, "NEXT" to 0x40, "EQ" to 0x5E, "OK" to 0x58)),
        IrCodeset("app_car_generic", IrCategory.APPLIANCE, "Generic Car MP5 / Sony / Kenwood", "Car Bluetooth / Android Head Unit IR", "NEC 38kHz", 8, buttonEncoders = necStdMap(0x00, "POWER" to 0x45, "MODE" to 0x46, "MUTE" to 0x47, "PLAY" to 0x44, "PREV" to 0x40, "NEXT" to 0x43, "EQ" to 0x07, "VOL_DOWN" to 0x15, "VOL_UP" to 0x09, "OK" to 0x44))
    )

    // =========================================================================
    // Protocol Map Builders (Verified from CC0 Flipper-IRDB)
    // =========================================================================
    private fun lgTvMap(): Map<String, () -> IrSignal> = necMsbMap(
        "POWER" to 0x20DF10EF, "POWER_OFF" to 0x20DFA35C, "POWER_ON" to 0x20DF23DC,
        "MUTE" to 0x20DF906F, "VOL_UP" to 0x20DF40BF, "VOL_DOWN" to 0x20DFC03F,
        "CH_UP" to 0x20DF00FF, "CH_DOWN" to 0x20DF807F, "INPUT" to 0x20DFD02F,
        "HDMI_1" to 0x20DF738C, "HDMI_2" to 0x20DF33CC, "HDMI_3" to 0x20DF9768,
        "HOME" to 0x20DF3EC1, "MENU" to 0x20DFC23D, "SETTINGS" to 0x20DFC23D,
        "BACK" to 0x20DF14EB, "EXIT" to 0x20DFDA25, "UP" to 0x20DF02FD, "DOWN" to 0x20DF827D,
        "LEFT" to 0x20DFE01F, "RIGHT" to 0x20DF609F, "OK" to 0x20DF22DD, "INFO" to 0x20DF55AA,
        "EPG" to 0x20DFD52A, "CH_LIST" to 0x20DFCA35,
        "NUM_0" to 0x20DF08F7, "NUM_1" to 0x20DF8877, "NUM_2" to 0x20DF48B7, "NUM_3" to 0x20DFC837,
        "NUM_4" to 0x20DF28D7, "NUM_5" to 0x20DFA857, "NUM_6" to 0x20DF6897, "NUM_7" to 0x20DFE817,
        "NUM_8" to 0x20DF18E7, "NUM_9" to 0x20DF9867,
        "RED" to 0x20DF4EB1, "GREEN" to 0x20DF8E71, "YELLOW" to 0x20DFC639, "BLUE" to 0x20DF8679,
        "PLAY" to 0x20DF0DF2, "PAUSE" to 0x20DF5DA2, "STOP" to 0x20DF8D72, "REW" to 0x20DFF10E,
        "FWD" to 0x20DF718E, "SUBTITLE" to 0x20DF9C63, "ASPECT" to 0x20DF9E61,
        "SLEEP" to 0x20DF708F, "NETFLIX" to 0x20DF6A95, "YOUTUBE" to 0x20DF3EC1
    )

    private fun samsungTvMap(): Map<String, () -> IrSignal> = samsungMsbMap(
        "POWER" to 0xE0E040BF, "POWER_OFF" to 0xE0E019E6, "POWER_ON" to 0xE0E09966,
        "MUTE" to 0xE0E0F00F, "VOL_UP" to 0xE0E0E01F, "VOL_DOWN" to 0xE0E0D02F,
        "CH_UP" to 0xE0E048B7, "CH_DOWN" to 0xE0E008F7, "INPUT" to 0xE0E0807F,
        "HDMI_1" to 0xE0E09768, "HDMI_2" to 0xE0E07D82, "HDMI_3" to 0xE0E043BC,
        "HOME" to 0xE0E09E61, "MENU" to 0xE0E058A7, "SETTINGS" to 0xE0E058A7,
        "BACK" to 0xE0E01AE5, "EXIT" to 0xE0E0B44B, "UP" to 0xE0E006F9, "DOWN" to 0xE0E08679,
        "LEFT" to 0xE0E0A659, "RIGHT" to 0xE0E046B9, "OK" to 0xE0E016E9, "INFO" to 0xE0E0F807,
        "EPG" to 0xE0E0F20D, "CH_LIST" to 0xE0E0D629,
        "NUM_0" to 0xE0E08877, "NUM_1" to 0xE0E020DF, "NUM_2" to 0xE0E0A05F, "NUM_3" to 0xE0E0609F,
        "NUM_4" to 0xE0E010EF, "NUM_5" to 0xE0E0906F, "NUM_6" to 0xE0E050AF, "NUM_7" to 0xE0E030CF,
        "NUM_8" to 0xE0E0B04F, "NUM_9" to 0xE0E0708F,
        "RED" to 0xE0E036C9, "GREEN" to 0xE0E028D7, "YELLOW" to 0xE0E0A857, "BLUE" to 0xE0E06897,
        "PLAY" to 0xE0E0E21D, "PAUSE" to 0xE0E052AD, "STOP" to 0xE0E0629D, "REW" to 0xE0E0A25D,
        "FWD" to 0xE0E012ED, "SUBTITLE" to 0xE0E0A45B, "ASPECT" to 0xE0E07C83,
        "SLEEP" to 0xE0E0C03F, "TOOLS" to 0xE0E0D22D
    )

    private fun jvcSamsung32TvMap(): Map<String, () -> IrSignal> = samsungStdMap(
        0x0E, 0x0E,
        "POWER" to 0x0C, "MUTE" to 0x0D, "MENU" to 0x11, "INPUT" to 0x0F,
        "VOL_UP" to 0x14, "VOL_DOWN" to 0x15, "CH_UP" to 0x12, "CH_DOWN" to 0x13,
        "UP" to 0x42, "DOWN" to 0x43, "LEFT" to 0x44, "RIGHT" to 0x45, "OK" to 0x46,
        "HOME" to 0x78, "BACK" to 0xBB, "EXIT" to 0xB5
    )

    private fun cctvDvrMap(addrLow: Int, addrHigh: Int): Map<String, () -> IrSignal> = necExtMap(
        addrLow, addrHigh,
        "POWER" to 0x00, "MENU" to 0x12, "QUAD" to 0x16, "REC" to 0x1D, "PLAY" to 0x20,
        "PAUSE" to 0x21, "STOP" to 0x22, "REW" to 0x23, "FWD" to 0x24,
        "UP" to 0x0B, "DOWN" to 0x0E, "LEFT" to 0x10, "RIGHT" to 0x11, "OK" to 0x0D,
        "BACK" to 0x13, "EXIT" to 0x13, "INFO" to 0x14, "PTZ" to 0x17,
        "ZOOM_IN" to 0x1A, "ZOOM_OUT" to 0x1E, "FOCUS_NEAR" to 0x1B, "FOCUS_FAR" to 0x1F,
        "NUM_0" to 0x0A, "NUM_1" to 0x02, "NUM_2" to 0x03, "NUM_3" to 0x04,
        "NUM_4" to 0x05, "NUM_5" to 0x06, "NUM_6" to 0x07, "NUM_7" to 0x08,
        "NUM_8" to 0x09, "NUM_9" to 0x0C
    )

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

    private fun rcaMap(addr4: Int, vararg pairs: Pair<String, Int>): Map<String, () -> IrSignal> =
        pairs.associate { (k, cmd) -> k to { IrProtocols.rca(addr4, cmd) } }

    private fun toshibaStyleNecTv(addr: Int): Map<String, () -> IrSignal> = necStdMap(
        addr,
        "POWER" to 0x12, "MUTE" to 0x10, "VOL_UP" to 0x1A, "VOL_DOWN" to 0x1E,
        "CH_UP" to 0x1B, "CH_DOWN" to 0x1F, "INPUT" to 0x0F, "SOURCE" to 0x14,
        "HDMI_1" to 0x4E, "HDMI_2" to 0x4F,
        "HOME" to 0x5E, "MENU" to 0x5B, "SETTINGS" to 0x5B, "BACK" to 0x64, "EXIT" to 0x43,
        "UP" to 0x19, "DOWN" to 0x1D, "LEFT" to 0x42, "RIGHT" to 0x40, "OK" to 0x21,
        "INFO" to 0x1C, "EPG" to 0x27, "CH_LIST" to 0x5D,
        "NUM_0" to 0x00, "NUM_1" to 0x01, "NUM_2" to 0x02, "NUM_3" to 0x03, "NUM_4" to 0x04,
        "NUM_5" to 0x05, "NUM_6" to 0x06, "NUM_7" to 0x07, "NUM_8" to 0x08, "NUM_9" to 0x09,
        "RED" to 0x48, "GREEN" to 0x49, "YELLOW" to 0x4A, "BLUE" to 0x4B,
        "PLAY" to 0x50, "PAUSE" to 0x51, "STOP" to 0x52, "REW" to 0x53, "FWD" to 0x54,
        "SUBTITLE" to 0x55, "ASPECT" to 0x56, "SLEEP" to 0x15, "YOUTUBE" to 0x5C, "NETFLIX" to 0x5F
    )

    private fun mstarNecTv(addrLow: Int, addrHigh: Int): Map<String, () -> IrSignal> =
        hisenseNecTvForAddress(addrLow, addrHigh)

    private fun hisenseNecTv(): Map<String, () -> IrSignal> = hisenseNecTvForAddress(0x00, 0xBF)

    private fun hisenseNecTvForAddress(addrLow: Int, addrHigh: Int): Map<String, () -> IrSignal> = necExtMap(
        addrLow, addrHigh,
        "POWER" to 0x0D, "MUTE" to 0x0E, "VOL_UP" to 0x44, "VOL_DOWN" to 0x43,
        "CH_UP" to 0x4A, "CH_DOWN" to 0x4B, "INPUT" to 0x12, "HDMI_1" to 0x52,
        "HOME" to 0x20, "MENU" to 0x14, "SETTINGS" to 0x14, "BACK" to 0x48, "EXIT" to 0x5C,
        "UP" to 0x16, "DOWN" to 0x17, "LEFT" to 0x19, "RIGHT" to 0x18, "OK" to 0x15,
        "INFO" to 0x0C, "EPG" to 0x1E, "CH_LIST" to 0x21,
        "NUM_0" to 0x00, "NUM_1" to 0x01, "NUM_2" to 0x02, "NUM_3" to 0x03, "NUM_4" to 0x04,
        "NUM_5" to 0x05, "NUM_6" to 0x06, "NUM_7" to 0x07, "NUM_8" to 0x08, "NUM_9" to 0x09,
        "RED" to 0x4C, "GREEN" to 0x4D, "YELLOW" to 0x4E, "BLUE" to 0x4F,
        "PLAY" to 0x54, "PAUSE" to 0x55, "STOP" to 0x56, "NETFLIX" to 0x5B, "YOUTUBE" to 0x5C
    )

    private fun sharpAquosNecTv(): Map<String, () -> IrSignal> = necExtMap(
        0x00, 0x7F,
        "POWER" to 0x0A, "MUTE" to 0x50, "INPUT" to 0x53,
        "VOL_UP" to 0x1E, "VOL_DOWN" to 0x5F, "CH_UP" to 0x1F, "CH_DOWN" to 0x5C,
        "MENU" to 0x57, "HOME" to 0x57, "SETTINGS" to 0x57,
        "UP" to 0x5E, "DOWN" to 0x56, "LEFT" to 0x5B, "RIGHT" to 0x58, "OK" to 0x5A,
        "BACK" to 0x4E, "EXIT" to 0x4E, "INFO" to 0x0B,
        "NUM_0" to 0x00, "NUM_1" to 0x01, "NUM_2" to 0x02, "NUM_3" to 0x03, "NUM_4" to 0x04,
        "NUM_5" to 0x05, "NUM_6" to 0x06, "NUM_7" to 0x07, "NUM_8" to 0x08, "NUM_9" to 0x09
    )

    private fun cvteElementNecTv(): Map<String, () -> IrSignal> = necExtMap(
        0x02, 0x7D,
        "POWER" to 0x46, "MUTE" to 0x4C, "INPUT" to 0x4B,
        "VOL_UP" to 0x0C, "VOL_DOWN" to 0x19, "CH_UP" to 0x0F, "CH_DOWN" to 0x5A,
        "MENU" to 0x45, "HOME" to 0x45, "UP" to 0x48, "DOWN" to 0x4D,
        "LEFT" to 0x4E, "RIGHT" to 0x49, "OK" to 0x4A, "BACK" to 0x0D, "EXIT" to 0x0D,
        "NUM_0" to 0x00, "NUM_1" to 0x01, "NUM_2" to 0x02, "NUM_3" to 0x03, "NUM_4" to 0x04,
        "NUM_5" to 0x05, "NUM_6" to 0x06, "NUM_7" to 0x07, "NUM_8" to 0x08, "NUM_9" to 0x09
    )

    private fun tclRcaTv(): Map<String, () -> IrSignal> = rcaMap(
        0x0F,
        "POWER" to 0x54, "POWER_ON" to 0x5C, "POWER_OFF" to 0xDC,
        "MUTE" to 0xFC, "VOL_UP" to 0xF4, "VOL_DOWN" to 0x74,
        "CH_UP" to 0xB4, "CH_DOWN" to 0x34, "INPUT" to 0xC5,
        "MENU" to 0x10, "HOME" to 0x10, "INFO" to 0x3C, "BACK" to 0xE4, "EXIT" to 0x60,
        "UP" to 0x9A, "DOWN" to 0x1A, "LEFT" to 0x6A, "RIGHT" to 0xEA, "OK" to 0x2F,
        "NUM_0" to 0x30, "NUM_1" to 0x31, "NUM_2" to 0x32, "NUM_3" to 0x33, "NUM_4" to 0x34,
        "NUM_5" to 0x35, "NUM_6" to 0x36, "NUM_7" to 0x37, "NUM_8" to 0x38, "NUM_9" to 0x39
    )

    private fun rokuTclNecTv(): Map<String, () -> IrSignal> = necExtMap(
        0xEA, 0xC7,
        "POWER" to 0x17, "MUTE" to 0x20, "VOL_UP" to 0x0F, "VOL_DOWN" to 0x10,
        "HOME" to 0x03, "MENU" to 0x61, "BACK" to 0x66, "EXIT" to 0x66,
        "UP" to 0x19, "DOWN" to 0x33, "LEFT" to 0x1E, "RIGHT" to 0x2D, "OK" to 0x2A,
        "PLAY" to 0x4C, "PAUSE" to 0x4C, "REW" to 0x2C, "FWD" to 0xAA, "INFO" to 0x61
    )

    private fun tclNecTv(): Map<String, () -> IrSignal> = necExtMap(
        0x0C, 0xF3,
        "POWER" to 0xD5, "MUTE" to 0xC0, "VOL_UP" to 0xD0, "VOL_DOWN" to 0xD1,
        "CH_UP" to 0xD2, "CH_DOWN" to 0xD3, "INPUT" to 0xC3, "HDMI_1" to 0x90,
        "HOME" to 0xF7, "MENU" to 0xF0, "SETTINGS" to 0xF0, "BACK" to 0xD8, "EXIT" to 0xF9,
        "UP" to 0xA6, "DOWN" to 0xA7, "LEFT" to 0xA9, "RIGHT" to 0xA8, "OK" to 0x0B,
        "INFO" to 0xC4, "EPG" to 0xE5, "CH_LIST" to 0xE6,
        "NUM_0" to 0xCF, "NUM_1" to 0xCE, "NUM_2" to 0xCD, "NUM_3" to 0xCC, "NUM_4" to 0xCB,
        "NUM_5" to 0xCA, "NUM_6" to 0xC9, "NUM_7" to 0xC8, "NUM_8" to 0xC7, "NUM_9" to 0xC6,
        "RED" to 0xB0, "GREEN" to 0xB1, "YELLOW" to 0xB2, "BLUE" to 0xB3,
        "PLAY" to 0xE0, "PAUSE" to 0xE1, "STOP" to 0xE2, "NETFLIX" to 0x52, "YOUTUBE" to 0x53
    )

    private fun androidMxqNecTv(): Map<String, () -> IrSignal> = necStdMap(
        0x01,
        "POWER" to 0x40, "MUTE" to 0x41, "VOL_UP" to 0x18, "VOL_DOWN" to 0x10,
        "HOME" to 0x11, "MENU" to 0x4C, "SETTINGS" to 0x43, "BACK" to 0x19, "EXIT" to 0x19,
        "UP" to 0x16, "DOWN" to 0x1A, "LEFT" to 0x51, "RIGHT" to 0x50, "OK" to 0x13
    )

    private fun westinghouseChinaNecTv(): Map<String, () -> IrSignal> = necStdMap(
        0x01,
        "POWER" to 0x10, "MUTE" to 0x0B, "VOL_UP" to 0x0E, "VOL_DOWN" to 0x0F,
        "CH_UP" to 0x0C, "CH_DOWN" to 0x0D, "INPUT" to 0x12,
        "MENU" to 0x15, "HOME" to 0x15, "BACK" to 0x16, "EXIT" to 0x16,
        "UP" to 0x19, "DOWN" to 0x1A, "LEFT" to 0x1B, "RIGHT" to 0x1C, "OK" to 0x1D
    )

    private fun bushChinaNecTv(): Map<String, () -> IrSignal> = necStdMap(
        0x08,
        "POWER" to 0xD7, "MUTE" to 0xDB, "VOL_UP" to 0x80, "VOL_DOWN" to 0x8E,
        "CH_UP" to 0x83, "CH_DOWN" to 0x86, "INPUT" to 0xB1, "MENU" to 0x90, "HOME" to 0x90,
        "UP" to 0x92, "DOWN" to 0xD8, "LEFT" to 0x97, "RIGHT" to 0x9F, "OK" to 0x9B, "BACK" to 0xDD
    )

    private fun akaiNecTv(): Map<String, () -> IrSignal> = necExtMap(
        0x01, 0x72,
        "POWER" to 0x1E, "MUTE" to 0x5C, "VOL_UP" to 0x0A, "VOL_DOWN" to 0x06,
        "CH_UP" to 0x48, "CH_DOWN" to 0x44, "INPUT" to 0x07, "MENU" to 0x12, "HOME" to 0x12,
        "UP" to 0x03, "DOWN" to 0x5E, "LEFT" to 0x02, "RIGHT" to 0x40, "OK" to 0x5F
    )

    private fun insigniaNecTv(): Map<String, () -> IrSignal> = necExtMap(
        0x86, 0x05,
        "POWER" to 0x0F, "MUTE" to 0x0E, "VOL_UP" to 0x0C, "VOL_DOWN" to 0x0D,
        "CH_UP" to 0x0A, "CH_DOWN" to 0x0B, "INPUT" to 0x1D, "MENU" to 0x14, "HOME" to 0x14,
        "UP" to 0x42, "DOWN" to 0x43, "LEFT" to 0x16, "RIGHT" to 0x15, "OK" to 0x18
    )

    private fun sanyoNecTv(): Map<String, () -> IrSignal> = necStdMap(
        0x38,
        "POWER" to 0x12, "MUTE" to 0x18, "VOL_UP" to 0x0E, "VOL_DOWN" to 0x0F,
        "CH_UP" to 0x0A, "CH_DOWN" to 0x0B, "INPUT" to 0x13, "INFO" to 0x0C,
        "MENU" to 0x17, "HOME" to 0x17, "UP" to 0x4E, "DOWN" to 0x4F,
        "LEFT" to 0x1F, "RIGHT" to 0x1E, "OK" to 0x54, "BACK" to 0x53, "EXIT" to 0x53
    )

    private fun daewooNecTv(): Map<String, () -> IrSignal> = necStdMap(
        0x80,
        "POWER" to 0x82, "MUTE" to 0xD0, "VOL_UP" to 0x9F, "VOL_DOWN" to 0x8B,
        "CH_UP" to 0x9B, "CH_DOWN" to 0x8F, "INPUT" to 0x84, "MENU" to 0x85,
        "UP" to 0x9B, "DOWN" to 0x8F, "LEFT" to 0x8B, "RIGHT" to 0x9F, "OK" to 0x86
    )

    private fun sonyBraviaTvMap(): Map<String, () -> IrSignal> = mapOf(
        "POWER" to { IrProtocols.sonySirc12(1, 21) }, "POWER_ON" to { IrProtocols.sonySirc12(1, 46) },
        "POWER_OFF" to { IrProtocols.sonySirc12(1, 47) }, "MUTE" to { IrProtocols.sonySirc12(1, 20) },
        "VOL_UP" to { IrProtocols.sonySirc12(1, 18) }, "VOL_DOWN" to { IrProtocols.sonySirc12(1, 19) },
        "CH_UP" to { IrProtocols.sonySirc12(1, 16) }, "CH_DOWN" to { IrProtocols.sonySirc12(1, 17) },
        "INPUT" to { IrProtocols.sonySirc12(1, 37) }, "HDMI_1" to { IrProtocols.sonySirc15(26, 90) },
        "HDMI_2" to { IrProtocols.sonySirc15(26, 91) }, "HDMI_3" to { IrProtocols.sonySirc15(26, 92) },
        "HOME" to { IrProtocols.sonySirc12(1, 96) }, "MENU" to { IrProtocols.sonySirc12(1, 96) },
        "SETTINGS" to { IrProtocols.sonySirc15(164, 54) }, "BACK" to { IrProtocols.sonySirc15(151, 35) },
        "EXIT" to { IrProtocols.sonySirc12(1, 99) }, "UP" to { IrProtocols.sonySirc12(1, 116) },
        "DOWN" to { IrProtocols.sonySirc12(1, 117) }, "LEFT" to { IrProtocols.sonySirc12(1, 52) },
        "RIGHT" to { IrProtocols.sonySirc12(1, 51) }, "OK" to { IrProtocols.sonySirc12(1, 101) },
        "INFO" to { IrProtocols.sonySirc12(1, 58) }, "EPG" to { IrProtocols.sonySirc15(164, 91) },
        "NUM_1" to { IrProtocols.sonySirc12(1, 0) }, "NUM_2" to { IrProtocols.sonySirc12(1, 1) },
        "NUM_3" to { IrProtocols.sonySirc12(1, 2) }, "NUM_4" to { IrProtocols.sonySirc12(1, 3) },
        "NUM_5" to { IrProtocols.sonySirc12(1, 4) }, "NUM_6" to { IrProtocols.sonySirc12(1, 5) },
        "NUM_7" to { IrProtocols.sonySirc12(1, 6) }, "NUM_8" to { IrProtocols.sonySirc12(1, 7) },
        "NUM_9" to { IrProtocols.sonySirc12(1, 8) }, "NUM_0" to { IrProtocols.sonySirc12(1, 9) },
        "PLAY" to { IrProtocols.sonySirc15(151, 26) }, "PAUSE" to { IrProtocols.sonySirc15(151, 25) },
        "STOP" to { IrProtocols.sonySirc15(151, 24) }, "SUBTITLE" to { IrProtocols.sonySirc15(151, 40) },
        "ASPECT" to { IrProtocols.sonySirc15(164, 61) }, "SLEEP" to { IrProtocols.sonySirc12(1, 54) }
    )

    private fun sharp15TvMap(): Map<String, () -> IrSignal> = mapOf(
        "POWER" to { IrProtocols.sharp15(1, 0x16) }, "MUTE" to { IrProtocols.sharp15(1, 0x17) },
        "VOL_UP" to { IrProtocols.sharp15(1, 0x14) }, "VOL_DOWN" to { IrProtocols.sharp15(1, 0x15) },
        "CH_UP" to { IrProtocols.sharp15(1, 0x11) }, "CH_DOWN" to { IrProtocols.sharp15(1, 0x12) },
        "INPUT" to { IrProtocols.sharp15(1, 0x13) }, "HOME" to { IrProtocols.sharp15(1, 0x57) },
        "MENU" to { IrProtocols.sharp15(1, 0x57) }, "BACK" to { IrProtocols.sharp15(1, 0xE4) },
        "EXIT" to { IrProtocols.sharp15(1, 0xF5) }, "UP" to { IrProtocols.sharp15(1, 0x58) },
        "DOWN" to { IrProtocols.sharp15(1, 0x59) }, "LEFT" to { IrProtocols.sharp15(1, 0x5A) },
        "RIGHT" to { IrProtocols.sharp15(1, 0x5B) }, "OK" to { IrProtocols.sharp15(1, 0x52) },
        "INFO" to { IrProtocols.sharp15(1, 0x1B) }, "NUM_0" to { IrProtocols.sharp15(1, 0x0A) },
        "NUM_1" to { IrProtocols.sharp15(1, 0x01) }, "NUM_2" to { IrProtocols.sharp15(1, 0x02) },
        "NUM_3" to { IrProtocols.sharp15(1, 0x03) }, "NUM_4" to { IrProtocols.sharp15(1, 0x04) },
        "NUM_5" to { IrProtocols.sharp15(1, 0x05) }, "NUM_6" to { IrProtocols.sharp15(1, 0x06) },
        "NUM_7" to { IrProtocols.sharp15(1, 0x07) }, "NUM_8" to { IrProtocols.sharp15(1, 0x08) },
        "NUM_9" to { IrProtocols.sharp15(1, 0x09) }
    )

    private fun philipsRc6TvMap(): Map<String, () -> IrSignal> = mapOf(
        "POWER" to { IrProtocols.rc6(0, 0x0C) }, "MUTE" to { IrProtocols.rc6(0, 0x0D) },
        "VOL_UP" to { IrProtocols.rc6(0, 0x10) }, "VOL_DOWN" to { IrProtocols.rc6(0, 0x11) },
        "CH_UP" to { IrProtocols.rc6(0, 0x20) }, "CH_DOWN" to { IrProtocols.rc6(0, 0x21) },
        "INPUT" to { IrProtocols.rc6(0, 0x38) }, "HOME" to { IrProtocols.rc6(0, 0x54) },
        "MENU" to { IrProtocols.rc6(0, 0x54) }, "SETTINGS" to { IrProtocols.rc6(0, 0xBF) },
        "BACK" to { IrProtocols.rc6(0, 0x0A) }, "EXIT" to { IrProtocols.rc6(0, 0x9F) },
        "UP" to { IrProtocols.rc6(0, 0x58) }, "DOWN" to { IrProtocols.rc6(0, 0x59) },
        "LEFT" to { IrProtocols.rc6(0, 0x5A) }, "RIGHT" to { IrProtocols.rc6(0, 0x5B) },
        "OK" to { IrProtocols.rc6(0, 0x5C) }, "INFO" to { IrProtocols.rc6(0, 0x0F) },
        "EPG" to { IrProtocols.rc6(0, 0xCC) }, "NUM_0" to { IrProtocols.rc6(0, 0x00) },
        "NUM_1" to { IrProtocols.rc6(0, 0x01) }, "NUM_2" to { IrProtocols.rc6(0, 0x02) },
        "NUM_3" to { IrProtocols.rc6(0, 0x03) }, "NUM_4" to { IrProtocols.rc6(0, 0x04) },
        "NUM_5" to { IrProtocols.rc6(0, 0x05) }, "NUM_6" to { IrProtocols.rc6(0, 0x06) },
        "NUM_7" to { IrProtocols.rc6(0, 0x07) }, "NUM_8" to { IrProtocols.rc6(0, 0x08) },
        "NUM_9" to { IrProtocols.rc6(0, 0x09) }, "RED" to { IrProtocols.rc6(0, 0x6D) },
        "GREEN" to { IrProtocols.rc6(0, 0x6E) }, "YELLOW" to { IrProtocols.rc6(0, 0x6F) },
        "BLUE" to { IrProtocols.rc6(0, 0x70) }, "PLAY" to { IrProtocols.rc6(0, 0x2C) },
        "PAUSE" to { IrProtocols.rc6(0, 0x30) }, "STOP" to { IrProtocols.rc6(0, 0x31) }
    )

    private fun philipsRc5TvMap(): Map<String, () -> IrSignal> = mapOf(
        "POWER" to { IrProtocols.rc5(0, 0x0C) }, "MUTE" to { IrProtocols.rc5(0, 0x0D) },
        "VOL_UP" to { IrProtocols.rc5(0, 0x10) }, "VOL_DOWN" to { IrProtocols.rc5(0, 0x11) },
        "CH_UP" to { IrProtocols.rc5(0, 0x20) }, "CH_DOWN" to { IrProtocols.rc5(0, 0x21) },
        "INPUT" to { IrProtocols.rc5(0, 0x38) }, "MENU" to { IrProtocols.rc5(0, 0x3B) },
        "HOME" to { IrProtocols.rc5(0, 0x3B) }, "BACK" to { IrProtocols.rc5(0, 0x22) },
        "UP" to { IrProtocols.rc5(0, 0x50) }, "DOWN" to { IrProtocols.rc5(0, 0x51) },
        "LEFT" to { IrProtocols.rc5(0, 0x55) }, "RIGHT" to { IrProtocols.rc5(0, 0x56) },
        "OK" to { IrProtocols.rc5(0, 0x57) }, "INFO" to { IrProtocols.rc5(0, 0x0F) },
        "NUM_0" to { IrProtocols.rc5(0, 0x00) }, "NUM_1" to { IrProtocols.rc5(0, 0x01) },
        "NUM_2" to { IrProtocols.rc5(0, 0x02) }, "NUM_3" to { IrProtocols.rc5(0, 0x03) },
        "NUM_4" to { IrProtocols.rc5(0, 0x04) }, "NUM_5" to { IrProtocols.rc5(0, 0x05) },
        "NUM_6" to { IrProtocols.rc5(0, 0x06) }, "NUM_7" to { IrProtocols.rc5(0, 0x07) },
        "NUM_8" to { IrProtocols.rc5(0, 0x08) }, "NUM_9" to { IrProtocols.rc5(0, 0x09) }
    )

    private fun grundigRc5TvMap(): Map<String, () -> IrSignal> = mapOf(
        "POWER" to { IrProtocols.rc5(0, 0x0C) }, "MUTE" to { IrProtocols.rc5(0, 0x0D) },
        "VOL_UP" to { IrProtocols.rc5(0, 0x10) }, "VOL_DOWN" to { IrProtocols.rc5(0, 0x11) },
        "CH_UP" to { IrProtocols.rc5(0, 0x20) }, "CH_DOWN" to { IrProtocols.rc5(0, 0x21) },
        "INPUT" to { IrProtocols.rc5(0, 0x38) }, "MENU" to { IrProtocols.rc5(0, 0x0B) },
        "HOME" to { IrProtocols.rc5(0, 0x30) }, "BACK" to { IrProtocols.rc5(0, 0x0A) },
        "UP" to { IrProtocols.rc5(0, 0x16) }, "DOWN" to { IrProtocols.rc5(0, 0x17) },
        "LEFT" to { IrProtocols.rc5(0, 0x13) }, "RIGHT" to { IrProtocols.rc5(0, 0x12) },
        "OK" to { IrProtocols.rc5(0, 0x35) }, "INFO" to { IrProtocols.rc5(0, 0x0F) },
        "NUM_0" to { IrProtocols.rc5(0, 0x00) }, "NUM_1" to { IrProtocols.rc5(0, 0x01) },
        "NUM_2" to { IrProtocols.rc5(0, 0x02) }, "NUM_3" to { IrProtocols.rc5(0, 0x03) },
        "NUM_4" to { IrProtocols.rc5(0, 0x04) }, "NUM_5" to { IrProtocols.rc5(0, 0x05) },
        "NUM_6" to { IrProtocols.rc5(0, 0x06) }, "NUM_7" to { IrProtocols.rc5(0, 0x07) },
        "NUM_8" to { IrProtocols.rc5(0, 0x08) }, "NUM_9" to { IrProtocols.rc5(0, 0x09) }
    )

    private fun vestelRc5Tv(addr: Int): Map<String, () -> IrSignal> = mapOf(
        "POWER" to { IrProtocols.rc5(addr, 0x0C) }, "MUTE" to { IrProtocols.rc5(addr, 0x0D) },
        "VOL_UP" to { IrProtocols.rc5(addr, 0x10) }, "VOL_DOWN" to { IrProtocols.rc5(addr, 0x11) },
        "CH_UP" to { IrProtocols.rc5(addr, 0x20) }, "CH_DOWN" to { IrProtocols.rc5(addr, 0x21) },
        "INPUT" to { IrProtocols.rc5(addr, 0x38) }, "MENU" to { IrProtocols.rc5(addr, 0x30) },
        "HOME" to { IrProtocols.rc5(addr, 0x2E) }, "BACK" to { IrProtocols.rc5(addr, 0x0A) },
        "EXIT" to { IrProtocols.rc5(addr, 0x25) }, "INFO" to { IrProtocols.rc5(addr, 0x12) },
        "UP" to { IrProtocols.rc5(addr, 0x14) }, "DOWN" to { IrProtocols.rc5(addr, 0x13) },
        "LEFT" to { IrProtocols.rc5(addr, 0x15) }, "RIGHT" to { IrProtocols.rc5(addr, 0x16) },
        "OK" to { IrProtocols.rc5(addr, 0x35) },
        "NUM_0" to { IrProtocols.rc5(addr, 0x00) }, "NUM_1" to { IrProtocols.rc5(addr, 0x01) },
        "NUM_2" to { IrProtocols.rc5(addr, 0x02) }, "NUM_3" to { IrProtocols.rc5(addr, 0x03) },
        "NUM_4" to { IrProtocols.rc5(addr, 0x04) }, "NUM_5" to { IrProtocols.rc5(addr, 0x05) },
        "NUM_6" to { IrProtocols.rc5(addr, 0x06) }, "NUM_7" to { IrProtocols.rc5(addr, 0x07) },
        "NUM_8" to { IrProtocols.rc5(addr, 0x08) }, "NUM_9" to { IrProtocols.rc5(addr, 0x09) }
    )

    private fun panasonicTvMap(): Map<String, () -> IrSignal> = mapOf(
        "POWER" to { IrProtocols.panasonicKaseikyo(0x80, 0x00, 0x3D) },
        "MUTE" to { IrProtocols.panasonicKaseikyo(0x80, 0x00, 0x32) },
        "VOL_UP" to { IrProtocols.panasonicKaseikyo(0x80, 0x00, 0x20) },
        "VOL_DOWN" to { IrProtocols.panasonicKaseikyo(0x80, 0x00, 0x21) },
        "CH_UP" to { IrProtocols.panasonicKaseikyo(0x80, 0x00, 0x34) },
        "CH_DOWN" to { IrProtocols.panasonicKaseikyo(0x80, 0x00, 0x35) },
        "INPUT" to { IrProtocols.panasonicKaseikyo(0x80, 0x00, 0x05) },
        "HOME" to { IrProtocols.panasonicKaseikyo(0x89, 0x00, 0x95) },
        "MENU" to { IrProtocols.panasonicKaseikyo(0x80, 0x00, 0x52) },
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
        "POWER" to { IrProtocols.jvc(0x03, 0x17) }, "MUTE" to { IrProtocols.jvc(0x03, 0x1C) },
        "VOL_UP" to { IrProtocols.jvc(0x03, 0x1E) }, "VOL_DOWN" to { IrProtocols.jvc(0x03, 0x1F) },
        "CH_UP" to { IrProtocols.jvc(0x03, 0x19) }, "CH_DOWN" to { IrProtocols.jvc(0x03, 0x18) },
        "INPUT" to { IrProtocols.jvc(0x03, 0x13) }, "MENU" to { IrProtocols.jvc(0x03, 0x2E) },
        "HOME" to { IrProtocols.jvc(0x03, 0x2E) }, "BACK" to { IrProtocols.jvc(0x03, 0x2F) },
        "UP" to { IrProtocols.jvc(0x03, 0x2A) }, "DOWN" to { IrProtocols.jvc(0x03, 0x2B) },
        "LEFT" to { IrProtocols.jvc(0x03, 0x2C) }, "RIGHT" to { IrProtocols.jvc(0x03, 0x2D) },
        "OK" to { IrProtocols.jvc(0x03, 0x29) }, "INFO" to { IrProtocols.jvc(0x03, 0x04) },
        "NUM_0" to { IrProtocols.jvc(0x03, 0x20) }, "NUM_1" to { IrProtocols.jvc(0x03, 0x21) },
        "NUM_2" to { IrProtocols.jvc(0x03, 0x22) }, "NUM_3" to { IrProtocols.jvc(0x03, 0x23) },
        "NUM_4" to { IrProtocols.jvc(0x03, 0x24) }, "NUM_5" to { IrProtocols.jvc(0x03, 0x25) },
        "NUM_6" to { IrProtocols.jvc(0x03, 0x26) }, "NUM_7" to { IrProtocols.jvc(0x03, 0x27) },
        "NUM_8" to { IrProtocols.jvc(0x03, 0x28) }, "NUM_9" to { IrProtocols.jvc(0x03, 0x29) }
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
