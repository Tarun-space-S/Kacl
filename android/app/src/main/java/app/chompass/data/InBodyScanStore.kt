package app.chompass.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import app.chompass.models.InBodyScan
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File

/** Kacl: body-composition scans (InBody), kept as one JSON file in app storage. */
class InBodyScanStore(context: Context, private val prefs: PreferencesStore) {
    private val file = File(context.filesDir, "kacl-inbody-scans.json")
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = false }
    private val serializer = ListSerializer(InBodyScan.serializer())
    private val mutex = Mutex()
    private val _scans = MutableStateFlow<List<InBodyScan>>(emptyList())
    val scans: StateFlow<List<InBodyScan>> = _scans.asStateFlow()
    private var loaded = false

    suspend fun load(): List<InBodyScan> = mutex.withLock {
        if (!loaded) {
            _scans.value = withContext(Dispatchers.IO) {
                runCatching { json.decodeFromString(serializer, file.readText()) }.getOrDefault(emptyList())
            }.sortedBy { it.takenAt }
            loaded = true
        }
        _scans.value
    }

    /** Adds scans, replacing any with the same timestamp. Returns how many were new. */
    suspend fun merge(incoming: List<InBodyScan>): Int {
        load()
        return mutex.withLock {
            val byTime = _scans.value.associateBy { it.takenAt }.toMutableMap()
            val zone = java.time.ZoneId.systemDefault()
            fun day(t: Long) = java.time.Instant.ofEpochMilli(t).atZone(zone).toLocalDate()
            var added = 0
            incoming.forEach { scan ->
                // A sheet (PDF / photo) has no time of day: fold it into a scan from the same
                // day (usually the CSV row) instead of adding a duplicate, keeping CSV values.
                val sameDay = if (scan.source != "csv") byTime.values.firstOrNull { day(it.takenAt) == day(scan.takenAt) } else null
                when {
                    sameDay != null -> byTime[sameDay.takenAt] = fillMissing(sameDay, scan)
                    scan.takenAt in byTime -> byTime[scan.takenAt] = scan
                    else -> { byTime[scan.takenAt] = scan; added++ }
                }
            }
            val merged = byTime.values.sortedBy { it.takenAt }
            withContext(Dispatchers.IO) { file.writeText(json.encodeToString(serializer, merged)) }
            _scans.value = merged
            added
        }
    }

    private fun fillMissing(base: InBodyScan, extra: InBodyScan) = base.copy(
        weightKg = base.weightKg ?: extra.weightKg,
        skeletalMuscleMassKg = base.skeletalMuscleMassKg ?: extra.skeletalMuscleMassKg,
        bodyFatMassKg = base.bodyFatMassKg ?: extra.bodyFatMassKg,
        percentBodyFat = base.percentBodyFat ?: extra.percentBodyFat,
        bmrKcal = base.bmrKcal ?: extra.bmrKcal,
        fatFreeMassKg = base.fatFreeMassKg ?: extra.fatFreeMassKg,
        totalBodyWaterL = base.totalBodyWaterL ?: extra.totalBodyWaterL,
        visceralFatLevel = base.visceralFatLevel ?: extra.visceralFatLevel,
        recommendedIntakeKcal = base.recommendedIntakeKcal ?: extra.recommendedIntakeKcal,
    )

    suspend fun delete(takenAt: Long) {
        load()
        mutex.withLock {
            val kept = _scans.value.filter { it.takenAt != takenAt }
            withContext(Dispatchers.IO) { file.writeText(json.encodeToString(serializer, kept)) }
            _scans.value = kept
        }
    }

    /** Scan reminder interval in days; 0 = off. */
    val reminderDays: Flow<Int> get() = prefs.dataStore.data.map { it[REMINDER_DAYS] ?: 28 }
    suspend fun setReminderDays(days: Int) { prefs.dataStore.edit { it[REMINDER_DAYS] = days } }
    val lastReminderDay: Flow<String?> get() = prefs.dataStore.data.map { it[LAST_REMINDER_DAY] }
    suspend fun setLastReminderDay(day: String) { prefs.dataStore.edit { it[LAST_REMINDER_DAY] = day } }

    companion object {
        private val REMINDER_DAYS = intPreferencesKey("kaclScanReminderDays")
        private val LAST_REMINDER_DAY = stringPreferencesKey("kaclScanLastReminderDay")
        val REMINDER_OPTIONS = listOf(0, 7, 14, 28, 42, 56)
    }
}
