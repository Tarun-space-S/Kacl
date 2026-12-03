package app.chompass.services

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.chompass.ChompassApp
import app.chompass.data.FoodRepository
import app.chompass.data.PreferencesStore
import app.chompass.data.ProfileRepository
import app.chompass.data.WeightRepository
import app.chompass.models.ActivityDay
import app.chompass.models.ActivityLearning
import app.chompass.models.ActivityLearningState
import app.chompass.models.BurnEstimate
import app.chompass.models.BurnEstimator
import app.chompass.models.Gender
import app.chompass.models.UserProfile
import app.chompass.services.health.WorkoutDay
import app.chompass.services.health.HealthConnectManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.TimeUnit
import kotlin.math.roundToInt

/**
 * Kacl: daily activity learner. Once a day it reads the last [WINDOW_DAYS] complete days of
 * Health Connect burn (Google Fit, watch), steps and exercise, the food you logged and your
 * weigh-ins / body scans, and updates [ActivityLearningState]: measured burn, the maintenance
 * your intake and weight trend imply, and a slowly learned correction factor between them.
 * The weekly Adaptive Goals check then uses the learned maintenance.
 */
class ActivityLearningService(
    context: Context,
    private val prefs: PreferencesStore,
    private val health: HealthConnectManager,
    private val profiles: ProfileRepository,
    private val foods: FoodRepository,
    private val weights: WeightRepository,
) {
    @Serializable
    private data class Snapshot(val state: ActivityLearningState = ActivityLearningState(), val days: List<ActivityDay> = emptyList())

    private val file = File(context.filesDir, "kacl-activity-learning.json")
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val mutex = Mutex()
    private val _state = MutableStateFlow(ActivityLearningState())
    val state: StateFlow<ActivityLearningState> = _state.asStateFlow()
    private val _days = MutableStateFlow<List<ActivityDay>>(emptyList())
    /** Recorded complete days, oldest first. */
    val days: StateFlow<List<ActivityDay>> = _days.asStateFlow()
    private var loaded = false

    suspend fun load() = mutex.withLock { loadLocked() }

    private suspend fun loadLocked() {
        if (loaded) return
        val snap = withContext(Dispatchers.IO) {
            runCatching { json.decodeFromString(Snapshot.serializer(), file.readText()) }.getOrDefault(Snapshot())
        }
        _state.value = snap.state
        _days.value = snap.days
        loaded = true
    }

    private suspend fun saveLocked() = withContext(Dispatchers.IO) {
        file.writeText(json.encodeToString(Snapshot.serializer(), Snapshot(_state.value, _days.value)))
    }

    /**
     * Kacl's burn estimate for [date] (today counts only the hours so far), with the
     * Health Connect inputs it came from. Null when steps and exercise can't be read.
     */
    suspend fun estimateFor(date: LocalDate, profile: UserProfile? = null): Pair<BurnEstimate, WorkoutDay>? {
        val p = profile ?: profiles.current() ?: return null
        val day = runCatching { health.readWorkoutDay(date) }.getOrNull() ?: return null
        val zone = ZoneId.systemDefault()
        val fraction = if (date == LocalDate.now(zone)) {
            java.time.LocalTime.now(zone).toSecondOfDay() / 86400.0
        } else 1.0
        val estimate = BurnEstimator.estimate(
            bmrPerDay = p.bmr,
            dayFraction = fraction,
            totalSteps = day.totalSteps,
            workouts = day.workouts,
            weightKg = p.weightKg,
            age = p.age,
            male = p.gender == Gender.MALE,
        )
        return estimate to day
    }

    /** Learned maintenance for target maths, or null before there is enough burn data. */
    suspend fun learnedTdee(): Int? { load(); return _state.value.learnedTdee }

    /** Runs the daily learning step (at most once per day unless [force]). */
    suspend fun learnIfNeeded(force: Boolean = false): ActivityLearningState = mutex.withLock {
        loadLocked()
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now(zone)
        if (!force && _state.value.updatedDay == today.toString()) return@withLock _state.value
        if (!prefs.healthConnectEnabled.first() || !health.isAvailable()) return@withLock _state.value

        val end = today.minusDays(1)
        val start = end.minusDays((WINDOW_DAYS - 1).toLong())
        val energy = runCatching { health.readEnergyRange(WINDOW_DAYS, end) }.getOrDefault(emptyList())
            .associateBy { it.date }
        val activity = runCatching { health.readDailyActivity(WINDOW_DAYS + 1) }.getOrDefault(emptyList())
            .associateBy { it.date }
        val untracked = prefs.untrackedDays.first()
        val intakeByDay = foods.entries.first()
            .groupBy { it.timestamp.atZone(zone).toLocalDate() }
            .mapValues { (_, list) -> list.sumOf { it.calories } }

        val window = (0 until WINDOW_DAYS).map { start.plusDays(it.toLong()) }
        val profile = profiles.current()
        val estimates = window.associateWith { d -> estimateFor(d, profile)?.first }
        val days = window.map { d ->
            val e = energy[d]
            val a = activity[d]
            ActivityDay(
                date = d.toString(),
                totalKcal = e?.total?.roundToInt(),
                activeKcal = e?.active?.roundToInt() ?: 0,
                steps = a?.steps ?: 0,
                exerciseMinutes = a?.exerciseMinutes ?: 0,
                intakeKcal = if (d.toString() in untracked) null else intakeByDay[d],
                estimate = estimates[d],
            )
        }
        val weightPoints = weights.entries.first()
            .map { it.date.atZone(zone).toLocalDate() to it.weightKg }
            .filter { !it.first.isBefore(start) && !it.first.isAfter(today) }
        val bmr = profile?.bmr ?: 1600.0
        val next = ActivityLearning.learn(_state.value, days, weightPoints, bmr, today)
        Log.d("Kacl", "activity learn: measured=${next.measuredTdee} balance=${next.balanceTdee} factor=${next.factor} learned=${next.learnedTdee}")

        // Keep up to a year of days for the Activity tab history.
        val merged = (_days.value.associateBy { it.date } + days.associateBy { it.date })
            .values.sortedBy { it.date }.takeLast(365)
        _days.value = merged
        _state.value = next
        saveLocked()
        next
    }

    suspend fun recordWeekly(message: String) = mutex.withLock {
        loadLocked()
        _state.value = _state.value.copy(lastWeeklyMessage = message, lastWeeklyDay = LocalDate.now().toString())
        saveLocked()
    }

    companion object {
        const val WINDOW_DAYS = 28
        private const val UNIQUE_NAME = "kacl_activity_learning"

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<ActivityLearningWorker>(24, TimeUnit.HOURS).build()
            WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork(UNIQUE_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }
}

/** Daily background run of [ActivityLearningService.learnIfNeeded], then the weekly goal check. */
class ActivityLearningWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val container = (applicationContext as? ChompassApp)?.container ?: return Result.success()
        runCatching {
            container.activityLearning.learnIfNeeded()
            container.refreshAdaptiveGoalsIfNeeded()
        }
        return Result.success()
    }
}
