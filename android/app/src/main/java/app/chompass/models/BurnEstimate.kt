package app.chompass.models

import kotlinx.serialization.Serializable
import kotlin.math.roundToInt

/** Kacl: one workout session as read from Health Connect, ready for the burn estimate. */
data class WorkoutInput(
    val title: String,
    val minutes: Double,
    /** Average heart rate during the session, or null when no samples cover it. */
    val avgHr: Double?,
    /** MET value for the session's exercise type, used when there is no heart rate. */
    val met: Double,
    /** Steps recorded inside the session (excluded from walking calories). */
    val steps: Long,
    /**
     * Steps a session of this type usually involves. Some watches write one step record for
     * the whole day, so none land inside the session; this many are still kept out of walking.
     */
    val expectedSteps: Long = 0,
)

/** One workout's contribution to the estimate. */
@Serializable
data class WorkoutBurn(
    val title: String,
    val minutes: Int,
    val avgHr: Int? = null,
    val kcal: Int,
    /** True when calories came from heart rate, false when from the exercise type. */
    val fromHeartRate: Boolean = false,
)

/** Kacl's own burn for a day: resting + workouts + walking outside workouts. */
@Serializable
data class BurnEstimate(
    val resting: Int,
    val workouts: Int,
    val walking: Int,
    val workoutDetails: List<WorkoutBurn> = emptyList(),
) {
    val total: Int get() = resting + workouts + walking
}

/**
 * Estimates calories burned from what the watch shares with Health Connect (workout sessions,
 * heart rate, steps) instead of trusting a single total-calories number.
 *
 * - Resting: BMR spread over the day; for today only the hours that have passed.
 * - Workouts: heart-rate calories (Keytel et al., 2005) when the session has an average heart
 *   rate of at least [MIN_HR], otherwise MET × weight × hours. Resting calories for the same
 *   minutes are subtracted so they aren't counted twice.
 * - Walking: steps outside workouts × [KCAL_PER_STEP_PER_KG] × weight.
 *
 * The daily learner later corrects the result against food intake and weight change.
 */
object BurnEstimator {
    /** Below this average heart rate the Keytel formula overestimates; use MET instead. */
    const val MIN_HR = 90.0
    /** Upper bound for heart-rate calories per minute, against bad sensor data. */
    const val MAX_KCAL_PER_MIN = 20.0
    /** ≈0.035 kcal per step at 70 kg. */
    const val KCAL_PER_STEP_PER_KG = 0.0005

    /** Keytel 2005 gross kcal/min from heart rate, weight, age and sex. */
    fun keytelKcalPerMin(hr: Double, weightKg: Double, age: Int, male: Boolean): Double {
        val kj = if (male) {
            -55.0969 + 0.6309 * hr + 0.1988 * weightKg + 0.2017 * age
        } else {
            -20.4022 + 0.4472 * hr - 0.1263 * weightKg + 0.074 * age
        }
        return (kj / 4.184).coerceIn(0.0, MAX_KCAL_PER_MIN)
    }

    fun estimate(
        bmrPerDay: Double,
        /** Share of the day that has passed: 1.0 for a complete day. */
        dayFraction: Double,
        totalSteps: Long,
        workouts: List<WorkoutInput>,
        weightKg: Double,
        age: Int,
        male: Boolean,
    ): BurnEstimate {
        val restPerMin = bmrPerDay / 1440.0
        val details = workouts.filter { it.minutes > 0 }.map { w ->
            val useHr = w.avgHr != null && w.avgHr >= MIN_HR
            val grossPerMin = if (useHr) {
                keytelKcalPerMin(w.avgHr!!, weightKg, age, male)
            } else {
                w.met * weightKg / 60.0
            }
            val net = ((grossPerMin - restPerMin) * w.minutes).coerceAtLeast(0.0)
            WorkoutBurn(
                title = w.title,
                minutes = w.minutes.roundToInt(),
                avgHr = w.avgHr?.roundToInt(),
                kcal = net.roundToInt(),
                fromHeartRate = useHr,
            )
        }
        val workoutSteps = workouts.sumOf { maxOf(it.steps, it.expectedSteps) }
        val walkingSteps = (totalSteps - workoutSteps).coerceAtLeast(0)
        return BurnEstimate(
            resting = (bmrPerDay * dayFraction.coerceIn(0.0, 1.0)).roundToInt(),
            workouts = details.sumOf { it.kcal },
            walking = (walkingSteps * KCAL_PER_STEP_PER_KG * weightKg).roundToInt(),
            workoutDetails = details,
        )
    }
}
