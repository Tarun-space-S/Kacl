package app.chompass.models

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BurnEstimateTest {
    @Test
    fun restDayIsBmrPlusWalking() {
        val e = BurnEstimator.estimate(1690.0, 1.0, totalSteps = 2000, workouts = emptyList(), weightKg = 70.0, age = 24, male = true)
        assertEquals(1690, e.resting)
        assertEquals(0, e.workouts)
        assertEquals(70, e.walking) // 2000 × 0.035
        assertEquals(1760, e.total)
    }

    @Test
    fun todayCountsOnlyElapsedRestingHours() {
        val e = BurnEstimator.estimate(1680.0, 2.0 / 24.0, 0, emptyList(), 70.0, 24, true)
        assertEquals(140, e.resting)
    }

    @Test
    fun heartRateWorkoutUsesKeytelMinusResting() {
        val w = WorkoutInput("Football", minutes = 79.0, avgHr = 135.0, met = 7.0, steps = 6000)
        val e = BurnEstimator.estimate(1690.0, 1.0, totalSteps = 10000, workouts = listOf(w), weightKg = 70.0, age = 24, male = true)
        val d = e.workoutDetails.single()
        assertTrue(d.fromHeartRate)
        // Keytel at 135 bpm ≈ 11.6 kcal/min gross, minus ≈1.17 resting → ≈ 820 kcal for 79 min.
        assertEquals(820.0, d.kcal.toDouble(), 30.0)
        assertEquals(140, e.walking) // only the 4000 steps outside the session
    }

    @Test
    fun expectedWorkoutStepsStayOutOfWalking() {
        // The watch wrote the day's steps as one record, so none fall inside the session.
        val w = WorkoutInput("Football", 79.0, avgHr = 148.0, met = 7.0, steps = 0, expectedSteps = 79 * 90)
        val e = BurnEstimator.estimate(1690.0, 1.0, totalSteps = 10000, workouts = listOf(w), weightKg = 70.0, age = 24, male = true)
        assertEquals(((10000 - 79 * 90) * 0.035).toInt().toDouble(), e.walking.toDouble(), 1.0)
    }

    @Test
    fun lowOrMissingHeartRateFallsBackToMet() {
        val noHr = WorkoutInput("Walk", 60.0, avgHr = null, met = 3.5, steps = 0)
        val lowHr = WorkoutInput("Yoga", 60.0, avgHr = 80.0, met = 2.5, steps = 0)
        val e = BurnEstimator.estimate(1680.0, 1.0, 0, listOf(noHr, lowHr), 70.0, 24, true)
        assertFalse(e.workoutDetails[0].fromHeartRate)
        assertEquals(175, e.workoutDetails[0].kcal) // (3.5×70/60 − 1.1667) × 60
        assertEquals(105, e.workoutDetails[1].kcal) // (2.5×70/60 − 1.1667) × 60
    }

    @Test
    fun implausibleHeartRateIsCapped() {
        assertEquals(BurnEstimator.MAX_KCAL_PER_MIN, BurnEstimator.keytelKcalPerMin(260.0, 90.0, 40, true), 1e-9)
    }
}
