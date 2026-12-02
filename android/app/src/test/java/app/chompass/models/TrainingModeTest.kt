package app.chompass.models

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt

class TrainingModeTest {
    private fun profile(bodyFat: Double? = 0.18, mode: TrainingMode? = null) = UserProfile(
        gender = Gender.MALE,
        birthday = LocalDate.now().minusYears(30).atStartOfDay(ZoneId.systemDefault()).toInstant(),
        heightCm = 178.0,
        weightKg = 80.0,
        activityLevel = ActivityLevel.MODERATE,
        bodyFatPercentage = bodyFat,
        trainingMode = mode,
    )

    @Test
    fun cut_is20PercentUnderTdee() {
        val p = profile(mode = TrainingMode.CUT)
        assertEquals((p.tdee * -0.20).roundToInt(), p.calorieAdjustment)
        assertEquals(p.tdee.toInt() + p.calorieAdjustment, p.rawDailyCalories)
    }

    @Test
    fun leanBuild_and_bulk_areSurpluses() {
        val lean = profile(mode = TrainingMode.LEAN_BUILD)
        val bulk = profile(mode = TrainingMode.BULK)
        assertEquals((lean.tdee * 0.07).roundToInt(), lean.calorieAdjustment)
        assertEquals((bulk.tdee * 0.15).roundToInt(), bulk.calorieAdjustment)
        assertTrue(bulk.dailyCalories > lean.dailyCalories)
    }

    @Test
    fun usesKatchMcArdle_withInBodyBodyFat() {
        // LBM = 80 * 0.82 = 65.6 -> BMR = 370 + 21.6 * 65.6 = 1786.96
        assertEquals(1786.96, profile(mode = TrainingMode.CUT).bmr, 0.5)
    }

    @Test
    fun protein_usesModeRate_cappedByLeanMass() {
        // CUT: 2.2 * 80 = 176, cap 2.4 * 65.6 = 157.4 -> 157
        assertEquals(157, profile(mode = TrainingMode.CUT).proteinGoal)
        // BULK: 1.8 * 80 = 144, cap 2.2 * 65.6 = 144.3 -> 144
        assertEquals(144, profile(mode = TrainingMode.BULK).proteinGoal)
        // No body fat -> no cap: LEAN_BUILD 2.0 * 80 = 160
        assertEquals(160, profile(bodyFat = null, mode = TrainingMode.LEAN_BUILD).proteinGoal)
    }

    @Test
    fun withTrainingMode_setsGoalAndRecalculates() {
        val p = profile().withTrainingMode(TrainingMode.BULK)
        assertEquals(TrainingMode.BULK, p.trainingMode)
        assertEquals(WeightGoal.GAIN, p.goal)
        assertEquals(p.dailyCalories, p.effectiveCalories)
        assertEquals(GoalSource.FORMULA, p.goalSource)
    }

    @Test
    fun withGoal_clearsTrainingMode() {
        val p = profile(mode = TrainingMode.CUT).withGoal(WeightGoal.MAINTAIN)
        assertNull(p.trainingMode)
        assertEquals(0, p.calorieAdjustment)
    }
}
