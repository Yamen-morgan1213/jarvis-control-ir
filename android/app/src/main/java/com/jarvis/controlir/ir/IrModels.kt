package com.jarvis.controlir.ir

import org.json.JSONArray
import org.json.JSONObject

enum class IrCategory(
    val id: String,
    val assetKey: String,
    val displayName: String,
    val shortName: String,
    val sweepTestButton: String,
    val verifyButtons: List<String>
) {
    TV("tv", "tv", "TV", "TV", "POWER", listOf("POWER", "VOL_UP", "MUTE")),
    AC("ac", "ac", "Air Conditioner", "AC", "POWER_ON", listOf("COOL_24", "POWER_OFF", "COOL_20")),
    FAN("fan", "fan", "Fan & Air Cooler", "Fan", "POWER", listOf("POWER", "SPEED", "SWING")),
    CAMERA("camera", "camera", "DSLR & Mirrorless Cameras", "Camera", "SHUTTER", listOf("SHUTTER", "SHUTTER_2S", "VIDEO_REC")),
    CCTV("cctv", "cctv", "Security Cameras / CCTV / PTZ", "CCTV", "MENU", listOf("MENU", "POWER", "QUAD")),
    RECEIVER("receiver", "stb", "Satellite & Cable Box", "STB", "POWER", listOf("POWER", "CH_UP", "MUTE")),
    MEDIA("media", "tv_box", "TV Box & Streaming", "TV Box", "POWER", listOf("POWER", "HOME", "OK")),
    DVD("dvd", "dvd", "DVD / Blu-Ray / VCR / CD", "DVD", "POWER", listOf("POWER", "PLAY", "EJECT")),
    PROJECTOR("projector", "projector", "Projector", "Projector", "POWER", listOf("POWER", "MUTE", "SOURCE")),
    AUDIO("audio", "audio", "Soundbar & Audio / AVR", "Audio", "POWER", listOf("POWER", "VOL_UP", "MUTE")),
    LED("led", "led", "RGB LED & Smart Lights", "Lights", "ON", listOf("RED", "GREEN", "OFF")),
    PURIFIER("purifier", "purifier", "Air Purifier & Humidifier", "Purifier", "POWER", listOf("POWER", "SPEED", "MODE")),
    VACUUM("vacuum", "vacuum", "Robot Vacuum & Cleaners", "Vacuum", "POWER", listOf("POWER", "HOME", "MODE")),
    HEATER("heater", "heater", "Heater & Fireplace", "Heater", "POWER", listOf("POWER", "TEMP_UP", "MODE")),
    APPLIANCE("appliance", "appliance", "Curtains / Car / KVM & All Else", "More+", "POWER", listOf("POWER", "MODE", "OK")),
    RAW("raw", "raw", "Raw IR Lab & Protocol Forge", "Raw Lab", "POWER", listOf("POWER"));

    companion object {
        fun fromId(id: String?): IrCategory? {
            if (id.isNullOrBlank()) return null
            val norm = id.trim().lowercase()
            return when (norm) {
                "cam", "cameras", "dslr", "mirrorless", "shutter" -> CAMERA
                "dvr", "nvr", "ptz", "security", "security_camera", "surveillance" -> CCTV
                "stb", "sat", "satellite", "cable", "set_top_box", "nilesat" -> RECEIVER
                "tv_box", "tvbox", "streaming", "console", "apple_tv", "mibox" -> MEDIA
                "dvd", "bluray", "blu_ray", "blu-ray", "vcr", "cd", "laserdisc" -> DVD
                "soundbar", "speaker", "avr", "home_theater", "amp", "amplifier" -> AUDIO
                "lamp", "light", "lights", "rgb", "led_strip" -> LED
                "purifier", "air_purifier", "humidifier", "dehumidifier" -> PURIFIER
                "vacuum", "robot", "robot_vacuum", "cleaner", "roomba" -> VACUUM
                "heater", "fireplace", "radiator", "water_heater" -> HEATER
                "curtain", "curtains", "blinds", "car", "hdmi", "kvm", "bidet", "smart_home", "appliances", "other", "misc" -> APPLIANCE
                else -> entries.firstOrNull {
                    it.id == norm || it.assetKey == norm ||
                        it.displayName.lowercase() == norm || it.shortName.lowercase() == norm
                }
            }
        }
    }
}

enum class AcMode(val id: String, val label: String) {
    COOL("cool", "Cool"),
    HEAT("heat", "Heat"),
    DRY("dry", "Dry"),
    FAN("fan", "Fan"),
    AUTO("auto", "Auto");

    companion object {
        fun fromId(id: String?): AcMode =
            entries.firstOrNull { it.id.equals(id?.trim(), ignoreCase = true) } ?: COOL
    }
}

enum class AcFanSpeed(val id: String, val label: String) {
    AUTO("auto", "Auto"),
    LOW("low", "Low"),
    MED("med", "Med"),
    HIGH("high", "High");

    companion object {
        fun fromId(id: String?): AcFanSpeed =
            entries.firstOrNull { it.id.equals(id?.trim(), ignoreCase = true) } ?: AUTO
    }
}

data class AcState(
    val power: Boolean = true,
    val tempC: Int = 24,
    val mode: AcMode = AcMode.COOL,
    val fan: AcFanSpeed = AcFanSpeed.AUTO,
    val swing: Boolean = false
) {
    fun clamped(): AcState = copy(tempC = tempC.coerceIn(16, 30))

    fun toJson(): JSONObject = JSONObject().apply {
        put("power", power)
        put("temp", tempC.coerceIn(16, 30))
        put("mode", mode.id)
        put("fan", fan.id)
        put("swing", swing)
    }

    companion object {
        fun fromJson(obj: JSONObject?, base: AcState = AcState()): AcState {
            if (obj == null) return base
            return AcState(
                power = if (obj.has("power")) obj.optBoolean("power", base.power) else base.power,
                tempC = if (obj.has("temp")) obj.optInt("temp", base.tempC) else base.tempC,
                mode = if (obj.has("mode")) AcMode.fromId(obj.optString("mode")) else base.mode,
                fan = if (obj.has("fan")) AcFanSpeed.fromId(obj.optString("fan")) else base.fan,
                swing = if (obj.has("swing")) obj.optBoolean("swing", base.swing) else base.swing
            ).clamped()
        }
    }
}

/**
 * Ready-to-transmit physical IR signal for android.hardware.ConsumerIrManager.
 */
data class IrSignal(
    val carrierHz: Int,
    val patternUs: IntArray,
    val protocolName: String = "RAW"
) {
    val totalDurationMs: Int
        get() = (patternUs.sumOf { it.toLong() } / 1000L).toInt()

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is IrSignal) return false
        return carrierHz == other.carrierHz &&
            protocolName == other.protocolName &&
            patternUs.contentEquals(other.patternUs)
    }

    override fun hashCode(): Int {
        var result = carrierHz
        result = 31 * result + patternUs.contentHashCode()
        result = 31 * result + protocolName.hashCode()
        return result
    }
}

enum class HvacProtocol {
    COOLIX24,
    MIDEA48,
    GREE64,
    LG28,
    SAMSUNG_AC,
    SHARP_AC,
    TOSHIBA_AC,
    DAIKIN_AC,
    HAIER_AC,
    MITSUBISHI_AC
}

/**
 * Describes an IR codeset for a specific category + brand + variant.
 */
data class IrCodeset(
    val id: String,
    val category: IrCategory,
    val brand: String,
    val variantLabel: String,
    val protocolLabel: String,
    val egyptPriority: Int = 100,
    val hvacProtocol: HvacProtocol? = null,
    val buttonEncoders: Map<String, () -> IrSignal> = emptyMap()
) {
    fun availableButtons(): List<String> {
        if (hvacProtocol != null) {
            return listOf(
                "POWER_ON", "POWER_OFF", "COOL_18", "COOL_20", "COOL_22", "COOL_24", "COOL_26",
                "HEAT_24", "DRY", "FAN_ONLY", "AUTO_MODE", "TEMP_UP", "TEMP_DOWN",
                "FAN_AUTO", "FAN_LOW", "FAN_MED", "FAN_HIGH", "SWING_ON", "SWING_OFF"
            )
        }
        return buttonEncoders.keys.toList()
    }

    fun encodeButton(button: String, acState: AcState = AcState()): IrSignal? {
        val key = button.trim().uppercase()
        if (hvacProtocol != null) {
            val nextState = when (key) {
                "POWER", "POWER_ON", "ON" -> acState.copy(power = true)
                "POWER_OFF", "OFF" -> acState.copy(power = false)
                "COOL_18" -> acState.copy(power = true, mode = AcMode.COOL, tempC = 18)
                "COOL_20" -> acState.copy(power = true, mode = AcMode.COOL, tempC = 20)
                "COOL_22" -> acState.copy(power = true, mode = AcMode.COOL, tempC = 22)
                "COOL_24" -> acState.copy(power = true, mode = AcMode.COOL, tempC = 24)
                "COOL_26" -> acState.copy(power = true, mode = AcMode.COOL, tempC = 26)
                "HEAT_24" -> acState.copy(power = true, mode = AcMode.HEAT, tempC = 24)
                "DRY" -> acState.copy(power = true, mode = AcMode.DRY)
                "FAN_ONLY" -> acState.copy(power = true, mode = AcMode.FAN)
                "AUTO_MODE" -> acState.copy(power = true, mode = AcMode.AUTO)
                "TEMP_UP" -> acState.copy(power = true, tempC = (acState.tempC + 1).coerceIn(16, 30))
                "TEMP_DOWN" -> acState.copy(power = true, tempC = (acState.tempC - 1).coerceIn(16, 30))
                "FAN_AUTO" -> acState.copy(power = true, fan = AcFanSpeed.AUTO)
                "FAN_LOW" -> acState.copy(power = true, fan = AcFanSpeed.LOW)
                "FAN_MED" -> acState.copy(power = true, fan = AcFanSpeed.MED)
                "FAN_HIGH" -> acState.copy(power = true, fan = AcFanSpeed.HIGH)
                "SWING_ON", "SWING" -> acState.copy(power = true, swing = true)
                "SWING_OFF" -> acState.copy(power = true, swing = false)
                else -> acState
            }
            return HvacEncoders.encode(hvacProtocol, nextState.clamped())
        }
        buttonEncoders[key]?.let { return it() }
        val alias = BUTTON_ALIASES[key]
        if (alias != null) {
            buttonEncoders[alias]?.let { return it() }
        }
        // Smart fallbacks for captured Flipper-IRDB / SmartIR button naming variations
        when (key) {
            "POWER" -> {
                listOf("POWER_ON", "ON", "POWER_OFF", "OFF")
                    .forEach { buttonEncoders[it]?.let { enc -> return enc() } }
                buttonEncoders.entries.firstOrNull { (k, _) ->
                    k.contains("POWER") || k.contains("PWR") || k.contains("ON_OFF") || k.contains("OFF_ON") || k.contains("STANDBY")
                }?.let { return it.value() }
                val catFallbacks = when (category) {
                    IrCategory.TV -> emptyList()
                    IrCategory.AC -> listOf("COOL", "COOL_24", "HEAT_24", "TEMP_UP")
                    IrCategory.CAMERA -> listOf("SHUTTER", "SHUTTER_2S", "RECORD", "VIDEO_REC")
                    IrCategory.FAN -> listOf("SPEED", "SPEED_1", "SPEED_UP", "START", "SWING", "MODE", "VENTILATEUR", "VITESSE")
                    IrCategory.VACUUM -> listOf("CLEAN", "START", "AUTO", "HOME")
                    IrCategory.MEDIA -> listOf("MENU", "PLAY", "OK")
                    else -> listOf("COOL", "SHUTTER", "SPEED", "SPEED_1", "START", "CLEAN", "AUTO", "PLAY")
                }
                catFallbacks.forEach { buttonEncoders[it]?.let { enc -> return enc() } }
                if (category != IrCategory.TV) {
                    buttonEncoders.values.firstOrNull()?.let { return it() }
                }
            }
            "POWER_ON", "ON" -> {
                listOf("POWER", "COOL", "SPEED_1", "SPEED", "POWER_OFF")
                    .forEach { buttonEncoders[it]?.let { enc -> return enc() } }
            }
            "POWER_OFF", "OFF" -> {
                listOf("POWER", "STOP", "POWER_ON")
                    .forEach { buttonEncoders[it]?.let { enc -> return enc() } }
            }
            "COOL_18", "COOL_20", "COOL_22", "COOL_24", "COOL_26" -> {
                listOf("COOL", "POWER_ON", "POWER", "TEMP_DOWN", "TEMP_UP")
                    .forEach { buttonEncoders[it]?.let { enc -> return enc() } }
            }
            "HEAT_24" -> {
                listOf("HEAT", "TEMP_UP", "POWER_ON", "POWER")
                    .forEach { buttonEncoders[it]?.let { enc -> return enc() } }
            }
            "FAN_ONLY", "AUTO_MODE" -> {
                listOf("AUTO", "SPEED", "MODE", "POWER_ON")
                    .forEach { buttonEncoders[it]?.let { enc -> return enc() } }
            }
            "SPEED" -> {
                listOf("SPEED_UP", "SPEED_1", "SPEED_2", "SPEED_3", "FAN_HIGH")
                    .forEach { buttonEncoders[it]?.let { enc -> return enc() } }
            }
            "SHUTTER" -> {
                listOf("SHUTTER_2S", "RECORD", "VIDEO_REC", "POWER", "OK")
                    .forEach { buttonEncoders[it]?.let { enc -> return enc() } }
            }
            "VIDEO_REC", "RECORD" -> {
                listOf("RECORD", "VIDEO_REC", "SHUTTER", "PLAY")
                    .forEach { buttonEncoders[it]?.let { enc -> return enc() } }
            }
            "SOURCE", "INPUT" -> {
                listOf("SOURCE", "INPUT", "HDMI_1", "HDMI")
                    .forEach { buttonEncoders[it]?.let { enc -> return enc() } }
            }
        }
        return null
    }

    companion object {
        val BUTTON_ALIASES: Map<String, String> = mapOf(
            "ON" to "POWER",
            "OFF" to "POWER",
            "POWER_ON" to "POWER",
            "POWER_OFF" to "POWER",
            "VOLUME_UP" to "VOL_UP",
            "VOLUME_DOWN" to "VOL_DOWN",
            "VOL+" to "VOL_UP",
            "VOL-" to "VOL_DOWN",
            "CHANNEL_UP" to "CH_UP",
            "CHANNEL_DOWN" to "CH_DOWN",
            "CH+" to "CH_UP",
            "CH-" to "CH_DOWN",
            "SOURCE" to "INPUT",
            "INPUT" to "SOURCE",
            "HDMI" to "HDMI_1",
            "ENTER" to "OK",
            "SELECT" to "OK",
            "RETURN" to "BACK",
            "ESC" to "BACK",
            "GUIDE" to "EPG",
            "EPG" to "GUIDE",
            "0" to "NUM_0",
            "1" to "NUM_1",
            "2" to "NUM_2",
            "3" to "NUM_3",
            "4" to "NUM_4",
            "5" to "NUM_5",
            "6" to "NUM_6",
            "7" to "NUM_7",
            "8" to "NUM_8",
            "9" to "NUM_9",
            "OSCILLATE" to "SWING",
            "TRIGGER" to "SHUTTER",
            "SNAP" to "SHUTTER",
            "PHOTO" to "SHUTTER",
            "SHOOT" to "SHUTTER",
            "RECORD" to "VIDEO_REC",
            "VIDEO_REC" to "RECORD",
            "REC" to "RECORD",
            "BRIGHT+" to "BRIGHT_UP",
            "BRIGHT-" to "BRIGHT_DOWN",
            "PLAY_PAUSE" to "PLAY",
            "CLEAN" to "POWER",
            "OPEN" to "UP",
            "CLOSE" to "DOWN"
        )
    }
}

data class CustomRawButton(
    val name: String,
    val carrierHz: Int,
    val patternUs: List<Int>,
    val prontoHex: String? = null
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("name", name)
        put("carrierHz", carrierHz)
        put("patternUs", JSONArray(patternUs))
        if (!prontoHex.isNullOrBlank()) put("prontoHex", prontoHex)
    }

    companion object {
        fun fromJson(obj: JSONObject): CustomRawButton {
            val arr = obj.optJSONArray("patternUs")
            val pattern = buildList {
                if (arr != null) {
                    for (i in 0 until arr.length()) add(arr.optInt(i))
                }
            }
            return CustomRawButton(
                name = obj.optString("name", "CUSTOM"),
                carrierHz = obj.optInt("carrierHz", 38000),
                patternUs = pattern,
                prontoHex = obj.optString("prontoHex").takeIf { it.isNotBlank() }
            )
        }
    }
}

data class SavedRemote(
    val id: String,
    val name: String,
    val room: String,
    val category: IrCategory,
    val brand: String,
    val codesetId: String,
    val acState: AcState = AcState(),
    val customButtons: List<CustomRawButton> = emptyList(),
    val createdAt: Long = System.currentTimeMillis()
) {
    fun availableButtons(): List<String> {
        if (category == IrCategory.RAW) {
            return customButtons.map { it.name }
        }
        val cs = IrCatalog.findCodesetById(codesetId)
        val base = cs?.availableButtons() ?: emptyList()
        return (base + customButtons.map { it.name }).distinct()
    }

    fun toSummaryJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("room", room)
        put("category", category.id)
        put("brand", brand)
        put("codesetId", codesetId)
        put("availableButtons", JSONArray(availableButtons()))
        if (category == IrCategory.AC) {
            put("acState", acState.toJson())
        }
    }

    fun toStorageJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("name", name)
        put("room", room)
        put("category", category.id)
        put("brand", brand)
        put("codesetId", codesetId)
        put("acState", acState.toJson())
        put("customButtons", JSONArray().apply { customButtons.forEach { put(it.toJson()) } })
        put("createdAt", createdAt)
    }

    companion object {
        fun fromStorageJson(obj: JSONObject): SavedRemote? {
            val cat = IrCategory.fromId(obj.optString("category")) ?: return null
            val rawBtns = mutableListOf<CustomRawButton>()
            val arr = obj.optJSONArray("customButtons")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let { rawBtns.add(CustomRawButton.fromJson(it)) }
                }
            }
            return SavedRemote(
                id = obj.optString("id"),
                name = obj.optString("name", "Remote"),
                room = obj.optString("room", "Living Room"),
                category = cat,
                brand = obj.optString("brand", "Custom"),
                codesetId = obj.optString("codesetId", ""),
                acState = AcState.fromJson(obj.optJSONObject("acState")),
                customButtons = rawBtns,
                createdAt = obj.optLong("createdAt", System.currentTimeMillis())
            )
        }
    }
}
