package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.model.FormatHistoryEntry
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.formatHistoryDataStore by preferencesDataStore(name = "aquadisk_history")

class FormatHistoryRepository(private val context: Context) {

    private val historyKey = stringPreferencesKey("format_history_json")

    val historyFlow: Flow<List<FormatHistoryEntry>> = context.formatHistoryDataStore.data.map { prefs ->
        val raw = prefs[historyKey] ?: return@map emptyList()
        parseHistoryJson(raw)
    }

    suspend fun addEntry(entry: FormatHistoryEntry) {
        context.formatHistoryDataStore.edit { prefs ->
            val current = prefs[historyKey]?.let { parseHistoryJson(it) } ?: emptyList()
            val updated = (listOf(entry) + current).take(30)
            prefs[historyKey] = serializeHistoryJson(updated)
        }
    }

    suspend fun clearHistory() {
        context.formatHistoryDataStore.edit { prefs ->
            prefs.remove(historyKey)
        }
    }

    private fun parseHistoryJson(raw: String): List<FormatHistoryEntry> {
        return try {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    add(
                        FormatHistoryEntry(
                            id = obj.optString("id"),
                            timestampMillis = obj.optLong("timestampMillis"),
                            driveName = obj.optString("driveName"),
                            vidPid = obj.optString("vidPid"),
                            capacityLabel = obj.optString("capacityLabel"),
                            fileSystem = obj.optString("fileSystem"),
                            partitionScheme = obj.optString("partitionScheme"),
                            clusterLabel = obj.optString("clusterLabel"),
                            volumeLabel = obj.optString("volumeLabel"),
                            secureWipe = obj.optBoolean("secureWipe"),
                            durationMs = obj.optLong("durationMs"),
                            isDryRun = obj.optBoolean("isDryRun"),
                            success = obj.optBoolean("success"),
                            notes = obj.optString("notes")
                        )
                    )
                }
            }
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun serializeHistoryJson(entries: List<FormatHistoryEntry>): String {
        val arr = JSONArray()
        for (e in entries) {
            arr.put(
                JSONObject().apply {
                    put("id", e.id)
                    put("timestampMillis", e.timestampMillis)
                    put("driveName", e.driveName)
                    put("vidPid", e.vidPid)
                    put("capacityLabel", e.capacityLabel)
                    put("fileSystem", e.fileSystem)
                    put("partitionScheme", e.partitionScheme)
                    put("clusterLabel", e.clusterLabel)
                    put("volumeLabel", e.volumeLabel)
                    put("secureWipe", e.secureWipe)
                    put("durationMs", e.durationMs)
                    put("isDryRun", e.isDryRun)
                    put("success", e.success)
                    put("notes", e.notes)
                }
            )
        }
        return arr.toString()
    }
}
