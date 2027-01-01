package com.jarvis.controlir.data

import android.content.Context
import com.jarvis.controlir.ir.AcState
import com.jarvis.controlir.ir.CustomRawButton
import com.jarvis.controlir.ir.IrCategory
import com.jarvis.controlir.ir.SavedRemote
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray

class RemoteRepository(
    context: Context,
    private val onRemotesChanged: (List<SavedRemote>) -> Unit = {}
) {
    private val prefs = context.getSharedPreferences("jarvis_ir_remotes", Context.MODE_PRIVATE)
    private val lock = Any()

    private val _remotes = MutableStateFlow(loadAll())
    val remotes: StateFlow<List<SavedRemote>> = _remotes.asStateFlow()

    private fun loadAll(): List<SavedRemote> {
        val raw = prefs.getString(KEY_REMOTES, null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let { obj ->
                        SavedRemote.fromStorageJson(obj)?.let { add(it) }
                    }
                }
            }
        } catch (_: Throwable) {
            emptyList()
        }
    }

    private fun persistLocked(list: List<SavedRemote>) {
        val arr = JSONArray()
        list.forEach { arr.put(it.toStorageJson()) }
        prefs.edit().putString(KEY_REMOTES, arr.toString()).apply()
        _remotes.value = list
        onRemotesChanged(list)
    }

    fun saveRemote(remote: SavedRemote): SavedRemote = synchronized(lock) {
        val current = _remotes.value.toMutableList()
        val existingIdx = current.indexOfFirst {
            it.id == remote.id || it.name.equals(remote.name, ignoreCase = true)
        }
        val finalRemote = if (existingIdx >= 0) {
            remote.copy(id = current[existingIdx].id)
        } else {
            remote
        }
        if (existingIdx >= 0) {
            current[existingIdx] = finalRemote
        } else {
            current.add(0, finalRemote)
        }
        persistLocked(current)
        finalRemote
    }

    fun updateAcState(remoteId: String, state: AcState): SavedRemote? = synchronized(lock) {
        val current = _remotes.value.toMutableList()
        val idx = current.indexOfFirst { it.id == remoteId }
        if (idx < 0) return@synchronized null
        val updated = current[idx].copy(acState = state.clamped())
        current[idx] = updated
        persistLocked(current)
        updated
    }

    fun updateCodeset(remoteId: String, newCodeset: com.jarvis.controlir.ir.IrCodeset): SavedRemote? = synchronized(lock) {
        val current = _remotes.value.toMutableList()
        val idx = current.indexOfFirst { it.id == remoteId }
        if (idx < 0) return@synchronized null
        val updated = current[idx].copy(
            codesetId = newCodeset.id,
            brand = newCodeset.brand
        )
        current[idx] = updated
        persistLocked(current)
        updated
    }

    fun addOrUpdateCustomButton(
        remoteName: String,
        room: String,
        button: CustomRawButton
    ): SavedRemote = synchronized(lock) {
        val current = _remotes.value.toMutableList()
        val idx = current.indexOfFirst { it.name.equals(remoteName.trim(), ignoreCase = true) }
        val normalizedBtn = button.copy(name = button.name.trim().uppercase().ifBlank { "CUSTOM" })
        val result = if (idx >= 0) {
            val existing = current[idx]
            val nextBtns = existing.customButtons
                .filterNot { it.name.equals(normalizedBtn.name, ignoreCase = true) } + normalizedBtn
            existing.copy(customButtons = nextBtns).also { current[idx] = it }
        } else {
            SavedRemote(
                id = "raw_${System.currentTimeMillis()}",
                name = remoteName.trim().ifBlank { "Custom IR Remote" },
                room = room.trim().ifBlank { "Living Room" },
                category = IrCategory.RAW,
                brand = "Custom Raw IR",
                codesetId = "raw_custom",
                customButtons = listOf(normalizedBtn)
            ).also { current.add(0, it) }
        }
        persistLocked(current)
        result
    }

    fun renameRemote(remoteId: String, newName: String, newRoom: String) = synchronized(lock) {
        val current = _remotes.value.toMutableList()
        val idx = current.indexOfFirst { it.id == remoteId }
        if (idx >= 0) {
            current[idx] = current[idx].copy(
                name = newName.trim().ifBlank { current[idx].name },
                room = newRoom.trim().ifBlank { current[idx].room }
            )
            persistLocked(current)
        }
    }

    fun deleteRemote(remoteId: String) = synchronized(lock) {
        val next = _remotes.value.filterNot { it.id == remoteId }
        persistLocked(next)
    }

    fun findById(id: String): SavedRemote? = _remotes.value.firstOrNull { it.id == id }

    fun findByName(query: String): SavedRemote? {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return null
        val list = _remotes.value
        list.firstOrNull { it.name.lowercase() == q }?.let { return it }
        list.firstOrNull { it.id.lowercase() == q }?.let { return it }
        val partial = list.filter {
            it.name.lowercase().contains(q) ||
                "${it.room} ${it.name}".lowercase().contains(q) ||
                "${it.room} ${it.brand} ${it.category.shortName}".lowercase().contains(q)
        }
        return partial.firstOrNull()
    }

    fun rooms(): List<String> =
        _remotes.value.map { it.room }.distinct().ifEmpty { listOf("Living Room") }

    fun toSummaryJsonArray(): JSONArray = JSONArray().apply {
        _remotes.value.forEach { put(it.toSummaryJson()) }
    }

    companion object {
        private const val KEY_REMOTES = "saved_remotes_v1"
    }
}
