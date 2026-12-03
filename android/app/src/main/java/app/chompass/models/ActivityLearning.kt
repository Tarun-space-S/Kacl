package app.chompass.models

import kotlinx.serialization.Serializable
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.roundToInt

/** Kacl: one day of activity + intake, as recorded by the daily learner. */
@Serializable
data class ActivityDay(
    val date: String,
    val totalKcal: Int? = null,
    val activeKcal: Int = 0,
    val steps: Long = 0,
    val exerciseMinutes: Int = 0,
    /** Logged food calories; null when the day was not (fully) logged. */
    val intakeKcal: Int? = null,
    /** Kacl's own estimate from workouts, heart rate and steps; null when not computed. */
    val estimate: BurnEstimate? = null,
) {
    /**
     * The day's burn: Kacl's estimate when there is one, else the tracker's total, else
     * BMR + the tracker's active calories. Null when nothing was recorded.
     */
    fun burn(bmr: Double): Int? =
        estimate?.total?.takeIf { it > 0 }
            ?: totalKcal?.takeIf { it > 0 }
            ?: activeKcal.takeIf { it > 0 }?.let { (bmr + it).roundToInt() }
}

/**
 * What Kacl has learned about the user's real energy use, refreshed once a day.
 *
 * - [measuredTdee]: average daily burn reported by Health Connect (Google Fit, watch).
 * - [balanceTdee]: maintenance implied by what you actually ate and how your weight moved
 *   (intake − weight change × 7700 kcal/kg). This is the ground truth, but noisy.
 * - [factor]: how far the tracker is off (balance / measured), learned slowly so one odd day
 *   can't swing it. A factor of 0.92 means Google Fit reads about 8% high for you.
 * - [learnedTdee]: measured burn × factor — the maintenance number targets use.
 */
@Serializable
data class ActivityLearningState(
    val updatedDay: String? = null,
    val measuredTdee: Int? = null,
    val balanceTdee: Int? = null,
    val factor: Double = 1.0,
    val learnedTdee: Int? = null,
    val daysWithBurn: Int = 0,
    val daysWithIntake: Int = 0,
    val learningDays: Int = 0,
    /** Last weekly-adjustment outcome shown on the Activity tab. */
    val lastWeeklyMessage: String? = null,
    val lastWeeklyDay: String? = null,
)

object ActivityLearning {
    const val KCAL_PER_KG = 7700.0
    /** Daily learning rate: each day moves the factor ~15% toward today's estimate. */
    const val RATE = 0.15
    const val MIN_FACTOR = 0.75
    const val MAX_FACTOR = 1.25
    const val MIN_INTAKE_DAYS = 10
    const val MIN_WEIGHT_SPAN_DAYS = 10
    /** A logged day under this is treated as partly logged and ignored for the balance. */
    const val MIN_LOGGED_KCAL = 900

    /** Least-squares weight slope in kg/day, or null without enough spread. */
    fun weightSlopePerDay(points: List<Pair<LocalDate, Double>>): Double? {
        if (points.size < 3) return null
        val d0 = points.minOf { it.first }
        val span = points.maxOf { it.first }.toEpochDay() - d0.toEpochDay()
        if (span < MIN_WEIGHT_SPAN_DAYS) return null
        val xs = points.map { (it.first.toEpochDay() - d0.toEpochDay()).toDouble() }
        val ys = points.map { it.second }
        val mx = xs.average(); val my = ys.average()
        val den = xs.sumOf { (it - mx) * (it - mx) }
        if (den == 0.0) return null
        return xs.indices.sumOf { (xs[it] - mx) * (ys[it] - my) } / den
    }

    /**
     * One learning step. [days] covers the lookback window (complete days only, today
     * excluded); [weights] are readings inside the same window; [bmr] fills days where the
     * tracker reports active calories but no total.
     */
    fun learn(
        previous: ActivityLearningState,
        days: List<ActivityDay>,
        weights: List<Pair<LocalDate, Double>>,
        bmr: Double,
        today: LocalDate,
    ): ActivityLearningState {
        val burns = days.mapNotNull { it.burn(bmr) }
        val recentBurns = days.takeLast(14).mapNotNull { it.burn(bmr) }
        val measured = recentBurns.takeIf { it.size >= 3 }?.average()?.roundToInt()

        val intakes = days.mapNotNull { it.intakeKcal?.takeIf { k -> k >= MIN_LOGGED_KCAL } }
        val slope = weightSlopePerDay(weights)
        val balance = if (intakes.size >= MIN_INTAKE_DAYS && slope != null) {
            (intakes.average() - slope * KCAL_PER_KG).roundToInt()
        } else null

        // Compare like with like: the balance window's measured burn, not just the last 14 days.
        val windowMeasured = burns.takeIf { it.size >= 7 }?.average()
        val alreadyToday = previous.updatedDay == today.toString()
        val factor = if (!alreadyToday && balance != null && windowMeasured != null && windowMeasured > 0) {
            val target = (balance / windowMeasured).coerceIn(MIN_FACTOR, MAX_FACTOR)
            (previous.factor + RATE * (target - previous.factor)).coerceIn(MIN_FACTOR, MAX_FACTOR)
        } else previous.factor
        val learnedSteps = if (!alreadyToday && balance != null && windowMeasured != null) 1 else 0

        return previous.copy(
            updatedDay = today.toString(),
            measuredTdee = measured,
            balanceTdee = balance,
            factor = factor,
            learnedTdee = measured?.let { (it * factor).roundToInt() },
            daysWithBurn = burns.size,
            daysWithIntake = intakes.size,
            learningDays = previous.learningDays + learnedSteps,
        )
    }

    /** "reads 8% high" style description of the factor; null when within ±2%. */
    fun factorPercent(factor: Double): Int? {
        val pct = ((1.0 / factor - 1.0) * 100).roundToInt()
        return pct.takeIf { abs(it) >= 2 }
    }
}
