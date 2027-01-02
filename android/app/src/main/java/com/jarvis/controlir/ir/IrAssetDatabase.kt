package com.jarvis.controlir.ir

import android.content.Context
import android.content.res.AssetManager
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.File
import java.io.FileInputStream
import java.io.InputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.GZIPInputStream

data class CategoryIndexStats(
    val codesetCount: Int,
    val sweepCount: Int,
    val brands: List<Pair<String, Int>>
)

data class CategoryAssetPack(
    val category: IrCategory,
    val codesets: List<IrCodeset>,
    val byId: Map<String, IrCodeset>,
    val byBrandLower: Map<String, List<IrCodeset>>,
    val sweepIds: List<String>
)

/**
 * Ultra-fast offline IR asset database loading 9,000+ real hardware-captured remotes
 * (Flipper-IRDB + IR_Plus + Pronto + CSV + probonopd/irdb + SmartIR + Flipper Universal + Egypt Fan ICs)
 * from assets/irdb/ (plain JSON compressed natively by Android APK DEFLATE, ~3 MB in APK).
 *
 * - index.json loads in <15ms for instant Home / Brand counts / OEM aliases.
 * - cat_<key>.json loads lazily per category in ~25ms and caches in memory.
 */
object IrAssetDatabase {

    @Volatile
    private var assetManager: AssetManager? = null

    @Volatile
    private var fallbackDir: File? = null

    @Volatile
    private var indexLoaded = false

    @Volatile
    var loadedSource: String = "uninitialized"
        private set

    @Volatile
    var lastLoadError: String? = null
        private set

    @Volatile
    var totalAssetAliases: Int = 0
        private set

    private val indexLock = Any()

    @Volatile
    var totalAssetCodesets: Int = 0
        private set

    @Volatile
    var totalAssetUniqueSweep: Int = 0
        private set

    @Volatile
    var totalAssetBrands: Int = 0
        private set

    private val categoryStats = ConcurrentHashMap<String, CategoryIndexStats>()
    private val aliasesByCat = ConcurrentHashMap<String, LinkedHashMap<String, List<String>>>()
    private val loadedPacks = ConcurrentHashMap<String, CategoryAssetPack>()

    fun isLoaded(): Boolean {
        ensureIndexLoaded()
        return indexLoaded && totalAssetCodesets > 0
    }

    fun init(context: Context) {
        assetManager = context.applicationContext.assets
        // If an earlier call before init() ran without AssetManager, allow clean reload from Android assets!
        if (!indexLoaded || totalAssetCodesets == 0) {
            indexLoaded = false
            categoryStats.clear()
            aliasesByCat.clear()
            loadedPacks.clear()
        }
        ensureIndexLoaded()
    }

    /**
     * Allows JVM unit tests to load the exact production assets/irdb/ JSON packs directly from disk.
     */
    fun initFromDirectory(dir: File) {
        fallbackDir = dir
        indexLoaded = false
        lastLoadError = null
        categoryStats.clear()
        aliasesByCat.clear()
        loadedPacks.clear()
        ensureIndexLoaded()
    }

    private fun openAssetStream(baseJsonName: String): Pair<InputStream, String>? {
        val candidates = listOf(baseJsonName, "$baseJsonName.gz")
        val am = assetManager
        if (am != null) {
            for (candidate in candidates) {
                try {
                    return am.open("irdb/$candidate") to "android-assets:irdb/$candidate"
                } catch (_: Throwable) {
                    // Try next candidate
                }
            }
        }
        val dir = fallbackDir ?: autoDiscoverAssetsDir()
        if (dir != null) {
            for (candidate in candidates) {
                val f = File(dir, candidate)
                if (f.exists()) return FileInputStream(f) to "disk:${f.path}"
            }
        }
        return null
    }

    private fun autoDiscoverAssetsDir(): File? {
        val candidates = listOf(
            File("src/main/assets/irdb"),
            File("app/src/main/assets/irdb"),
            File("android/app/src/main/assets/irdb")
        )
        return candidates.firstOrNull {
            it.isDirectory && (File(it, "index.json").exists() || File(it, "index.json.gz").exists())
        }?.also { fallbackDir = it }
    }

    private fun readJsonAsset(baseJsonName: String): Pair<JSONObject, String>? {
        val opened = openAssetStream(baseJsonName) ?: run {
            lastLoadError = "Asset not found: irdb/$baseJsonName (am=${assetManager != null})"
            return null
        }
        val (rawStream, sourceLabel) = opened
        return try {
            val buffered = BufferedInputStream(rawStream, 32768)
            buffered.mark(4)
            val b0 = buffered.read()
            val b1 = buffered.read()
            buffered.reset()
            val isGzip = (b0 == 0x1F && b1 == 0x8B)
            val decodedStream: InputStream = if (isGzip) GZIPInputStream(buffered) else buffered
            val text = decodedStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            JSONObject(text) to sourceLabel
        } catch (t: Throwable) {
            lastLoadError = "Failed parsing $sourceLabel: ${t.javaClass.simpleName}: ${t.message}"
            try { rawStream.close() } catch (_: Throwable) {}
            null
        }
    }

    fun ensureIndexLoaded() {
        if (indexLoaded && totalAssetCodesets > 0) return
        synchronized(indexLock) {
            if (indexLoaded && totalAssetCodesets > 0) return
            val loaded = readJsonAsset("index.json") ?: return
            val (root, sourceLabel) = loaded
            loadedSource = sourceLabel
            lastLoadError = null

            totalAssetCodesets = root.optInt("totalCodesets", 0)
            totalAssetUniqueSweep = root.optInt("totalUniqueSweep", 0)
            totalAssetBrands = root.optInt("totalBrands", 0)

            val catsObj = root.optJSONObject("categories")
            if (catsObj != null) {
                val keys = catsObj.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val cObj = catsObj.optJSONObject(key) ?: continue
                    val brandsArr = cObj.optJSONArray("brands")
                    val brandList = ArrayList<Pair<String, Int>>(brandsArr?.length() ?: 0)
                    if (brandsArr != null) {
                        for (i in 0 until brandsArr.length()) {
                            val pair = brandsArr.optJSONArray(i) ?: continue
                            val bName = pair.optString(0)
                            val bCount = pair.optInt(1, 1)
                            if (bName.isNotBlank()) brandList.add(bName to bCount)
                        }
                    }
                    categoryStats[key] = CategoryIndexStats(
                        codesetCount = cObj.optInt("count", 0),
                        sweepCount = cObj.optInt("sweepCount", 0),
                        brands = brandList
                    )
                }
            }

            var aliasCount = 0
            val aliasObj = root.optJSONObject("aliases")
            if (aliasObj != null) {
                val cKeys = aliasObj.keys()
                while (cKeys.hasNext()) {
                    val cKey = cKeys.next()
                    val mapObj = aliasObj.optJSONObject(cKey) ?: continue
                    val map = LinkedHashMap<String, List<String>>()
                    val bKeys = mapObj.keys()
                    while (bKeys.hasNext()) {
                        val aliasName = bKeys.next()
                        val targetsArr = mapObj.optJSONArray(aliasName) ?: continue
                        val targets = ArrayList<String>(targetsArr.length())
                        for (i in 0 until targetsArr.length()) {
                            val t = targetsArr.optString(i)
                            if (t.isNotBlank()) targets.add(t)
                        }
                        if (targets.isNotEmpty()) {
                            map[aliasName] = targets
                            aliasCount++
                        }
                    }
                    aliasesByCat[cKey] = map
                }
            }
            totalAssetAliases = aliasCount
            indexLoaded = totalAssetCodesets > 0
        }
    }

    fun statsForCategory(category: IrCategory): CategoryIndexStats? {
        if (category == IrCategory.RAW) return null
        ensureIndexLoaded()
        return categoryStats[category.assetKey]
    }

    fun aliasesForCategory(category: IrCategory): Map<String, List<String>> {
        if (category == IrCategory.RAW) return emptyMap()
        ensureIndexLoaded()
        return aliasesByCat[category.assetKey] ?: emptyMap()
    }

    fun isOemAlias(category: IrCategory, brand: String): Boolean {
        val map = aliasesForCategory(category)
        return map.keys.any { it.equals(brand.trim(), ignoreCase = true) }
    }

    fun resolveAliasTargets(category: IrCategory, brand: String): List<String> {
        val map = aliasesForCategory(category)
        val exact = map.entries.firstOrNull { it.key.equals(brand.trim(), ignoreCase = true) }
        return exact?.value ?: emptyList()
    }

    fun loadCategoryPack(category: IrCategory): CategoryAssetPack? {
        if (category == IrCategory.RAW) return null
        ensureIndexLoaded()
        loadedPacks[category.assetKey]?.let { return it }

        val json = readJsonAsset("cat_${category.assetKey}.json")?.first ?: return null
        val arr = json.optJSONArray("codesets") ?: return null
        val sweepArr = json.optJSONArray("sweepIds")

        val list = ArrayList<IrCodeset>(arr.length())
        val byId = HashMap<String, IrCodeset>(arr.length() * 2)
        val byBrand = HashMap<String, MutableList<IrCodeset>>()

        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val id = obj.optString("id")
            val brand = obj.optString("b", "Generic")
            val variant = obj.optString("v", brand)
            val proto = obj.optString("p", "IR 38kHz")
            val kObj = obj.optJSONObject("k") ?: continue

            val encoders = LinkedHashMap<String, () -> IrSignal>(kObj.length())
            val bKeys = kObj.keys()
            while (bKeys.hasNext()) {
                val btn = bKeys.next()
                val spec = kObj.optString(btn)
                if (spec.isNotBlank()) {
                    encoders[btn] = {
                        IrProtocols.decodeCompactSignal(spec) ?: IrProtocols.nec(0, 0)
                    }
                }
            }
            if (encoders.isEmpty()) continue

            val cs = IrCodeset(
                id = id,
                category = category,
                brand = brand,
                variantLabel = variant,
                protocolLabel = proto,
                egyptPriority = 1000 + i,
                buttonEncoders = encoders
            )
            list.add(cs)
            byId[id.lowercase()] = cs
            byBrand.getOrPut(brand.lowercase()) { ArrayList() }.add(cs)
        }

        val sweepIds = ArrayList<String>(sweepArr?.length() ?: 0)
        if (sweepArr != null) {
            for (i in 0 until sweepArr.length()) {
                val sid = sweepArr.optString(i)
                if (sid.isNotBlank()) sweepIds.add(sid)
            }
        }

        val pack = CategoryAssetPack(
            category = category,
            codesets = list,
            byId = byId,
            byBrandLower = byBrand,
            sweepIds = sweepIds
        )
        loadedPacks[category.assetKey] = pack
        return pack
    }

    /**
     * Fast prefix-routed codeset lookup by ID ("db_<assetKey>_<hash>") — loads ONLY that 1 category!
     */
    fun findCodesetById(id: String): IrCodeset? {
        if (!id.startsWith("db_", ignoreCase = true)) return null
        val lower = id.lowercase()
        val afterPrefix = lower.removePrefix("db_")
        val matchedCat = IrCategory.entries.firstOrNull { cat ->
            cat != IrCategory.RAW && afterPrefix.startsWith("${cat.assetKey}_")
        }
        if (matchedCat != null) {
            return loadCategoryPack(matchedCat)?.byId?.get(lower)
        }
        // Fallback scan if needed
        for (cat in IrCategory.entries) {
            if (cat == IrCategory.RAW) continue
            loadCategoryPack(cat)?.byId?.get(lower)?.let { return it }
        }
        return null
    }
}
