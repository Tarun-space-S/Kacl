package app.chompass.models

import kotlin.math.roundToInt

/**
 * "Should I eat more or less?" for one meal, before it is logged. Pure and deterministic —
 * no AI call, so it works offline and instantly.
 *
 * The day's budget (already including Health Connect activity credit when the home gauge does)
 * is split across meal slots ([shareOf]). The meal is compared with its slot's share, but the
 * share is first re-scaled to what is actually left today, so a light breakfast lets lunch grow
 * and an over-budget day shrinks dinner. Tolerances depend on [TrainingMode]: a cut is strict
 * about going over, a bulk is strict about going under.
 */
object MealGuidance {

    enum class Verdict { REDUCE, ON_TRACK, INCREASE }

    data class Result(
        val verdict: Verdict,
        /** kcal to remove (REDUCE) or add (INCREASE); 0 when on track. */
        val kcalDelta: Int,
        val mealTargetKcal: Int,
        val remainingAfterKcal: Int,
        /** Extra protein grams worth adding to this meal; 0 when protein is fine. */
        val proteinShortG: Int,
    )

    fun shareOf(mealType: String): Double = when (mealType) {
        MealType.BREAKFAST.id -> 0.25
        MealType.LUNCH.id -> 0.35
        MealType.DINNER.id -> 0.30
        MealType.SNACK.id -> 0.10
        else -> 0.20
    }

    /** Share of the day that is still ahead once [mealType] starts (this slot included). */
    private fun shareFromSlotOn(mealType: String): Double = when (mealType) {
        MealType.BREAKFAST.id -> 1.0
        MealType.LUNCH.id -> 0.75
        MealType.SNACK.id -> 0.40
        MealType.DINNER.id -> 0.30
        else -> 0.50
    }

    private fun tolerances(mode: TrainingMode?): Pair<Double, Double> = when (mode) {
        TrainingMode.CUT -> 1.10 to 0.60
        TrainingMode.LEAN_BUILD -> 1.15 to 0.80
        TrainingMode.BULK -> 1.25 to 0.85
        null -> 1.15 to 0.70
    }

    fun evaluate(
        mealKcal: Int,
        mealProteinG: Double,
        mealType: String,
        consumedBeforeKcal: Int,
        consumedBeforeProteinG: Double,
        dayBudgetKcal: Int,
        dayProteinG: Int,
        mode: TrainingMode?,
    ): Result? {
        if (dayBudgetKcal <= 0 || mealKcal < 0) return null
        val share = shareOf(mealType)
        val ahead = shareFromSlotOn(mealType)
        val leftBefore = (dayBudgetKcal - consumedBeforeKcal).coerceAtLeast(0)
        // This slot's fair part of what is left; never below a third of its normal share.
        val target = maxOf(leftBefore * (share / ahead).coerceAtMost(1.0), dayBudgetKcal * share / 3)
            .roundToInt()
        val remainingAfter = dayBudgetKcal - consumedBeforeKcal - mealKcal
        val (over, under) = tolerances(mode)
        val proteinTarget = maxOf(
            (dayProteinG - consumedBeforeProteinG).coerceAtLeast(0.0) * (share / ahead).coerceAtMost(1.0),
            dayProteinG * share * 0.5,
        )
        val proteinShort = if (mealType != MealType.SNACK.id && mealProteinG < proteinTarget * 0.7) {
            (proteinTarget - mealProteinG).roundToInt()
        } else 0
        // A bulk may run up to 10 % over the day before it is told to hold back.
        val bulkOverOk = mode == TrainingMode.BULK && remainingAfter >= -0.10 * dayBudgetKcal
        val (verdict, delta) = when {
            remainingAfter < 0 && mode != TrainingMode.BULK ->
                Verdict.REDUCE to maxOf(-remainingAfter, mealKcal - target)
            mealKcal > target * over && !bulkOverOk -> Verdict.REDUCE to (mealKcal - target)
            mealKcal < target * under && remainingAfter > 0 ->
                Verdict.INCREASE to minOf(target - mealKcal, remainingAfter)
            else -> Verdict.ON_TRACK to 0
        }
        return Result(
            verdict = verdict,
            kcalDelta = delta.coerceAtLeast(0),
            mealTargetKcal = target,
            remainingAfterKcal = remainingAfter,
            proteinShortG = proteinShort,
        )
    }
}
