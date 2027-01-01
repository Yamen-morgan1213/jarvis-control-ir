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
 * Ultra-fast offline IR asset database loading 5,944+ real hardware-captured remotes
 * (Flipper-IRDB + IR_Plus + probonopd/irdb + SmartIR + Flipper Universal + PT2248 12-bit Fan ICs)
 * from compressed assets/irdb/ (gzip JSON packs, ~1.38 MB total).
 *
 * - index.json.gz (11.9 KB) loads in <15ms for instant Home / Brand counts / OEM aliases.
 * - cat_<key>.json.gz loads lazily per category in ~25ms and caches in memory.
 */
object IrAssetDatabase {

    @Volatile
    private var assetManager: AssetManager? = null

    @Volatile
    private var fallbackDir: File? = null

    @Volatile
    private var indexLoaded = false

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

    fun init(context: Context) {
        assetManager = context.applicationContext.assets
        ensureIndexLoaded()
    }

    /**
     * Allows JVM unit tests to load the exact production assets/irdb/ gzip packs directly from disk.
     */
    fun initFromDirectory(dir: File) {
        fallbackDir = dir
        indexLoaded = false
        categoryStats.clear()
        aliasesByCat.clear()
        loadedPacks.clear()
        ensureIndexLoaded()
    }

    private fun openAssetStream(name: String): InputStream? {
        val am = assetManager
        if (am != null) {
            return try {
                am.open("irdb/$name")
            } catch (_: Throwable) {
                null
            }
        }
        val dir = fallbackDir ?: autoDiscoverAssetsDir()
        if (dir != null) {
            val f = File(dir, name)
            if (f.exists()) return FileInputStream(f)
        }
        return null
    }

    private fun autoDiscoverAssetsDir(): File? {
        val candidates = listOf(
            File("src/main/assets/irdb"),
            File("app/src/main/assets/irdb"),
            File("android/app/src/main/assets/irdb")
        )
        return candidates.firstOrNull { it.isDirectory && File(it, "index.json.gz").exists() }
            ?.also { fallbackDir = it }
    }

    private fun readGzipJson(name: String): JSONObject? {
        val raw = openAssetStream(name) ?: return null
        return try {
            GZIPInputStream(BufferedInputStream(raw, 16384)).bufferedReader(Charsets.UTF_8).use { reader ->
                JSONObject(reader.readText())
            }
        } catch (_: Throwable) {
            null
        }
    }

    fun ensureIndexLoaded() {
        if (indexLoaded) return
        synchronized(indexLock) {
            if (indexLoaded) return
            val root = readGzipJson("index.json.gz") ?: run {
                indexLoaded = true
                return
            }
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
                        if (targets.isNotEmpty()) map[aliasName] = targets
                    }
                    aliasesByCat[cKey] = map
                }
            }

            indexLoaded = true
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

        val json = readGzipJson("cat_${category.assetKey}.json.gz") ?: return null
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
