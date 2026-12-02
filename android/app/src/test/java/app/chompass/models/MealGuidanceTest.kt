package app.chompass.models

import app.chompass.models.MealGuidance.Verdict
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MealGuidanceTest {
    private fun eval(
        kcal: Int,
        type: MealType,
        before: Int = 0,
        budget: Int = 2400,
        mode: TrainingMode? = TrainingMode.CUT,
        protein: Double = 40.0,
    ) = MealGuidance.evaluate(kcal, protein, type.id, before, 0.0, budget, 160, mode)!!

    @Test
    fun cut_bigLunchIsTooMuch() {
        // Lunch share 35% of 2400 = 840; 1100 is > 840 * 1.10.
        val r = eval(1100, MealType.LUNCH, before = 600)
        assertEquals(Verdict.REDUCE, r.verdict)
        assertTrue(r.kcalDelta > 0)
    }

    @Test
    fun bulk_smallBreakfastShouldGrow() {
        val r = eval(300, MealType.BREAKFAST, mode = TrainingMode.BULK, budget = 3200)
        assertEquals(Verdict.INCREASE, r.verdict)
        assertEquals(800, r.mealTargetKcal)
        assertEquals(500, r.kcalDelta)
    }

    @Test
    fun normalDinnerIsOnTrack() {
        val r = eval(720, MealType.DINNER, before = 1600)
        assertEquals(Verdict.ON_TRACK, r.verdict)
        assertEquals(80, r.remainingAfterKcal)
    }

    @Test
    fun overDailyBudget_reducesOnCut_butNotOnBulk() {
        assertEquals(Verdict.REDUCE, eval(500, MealType.SNACK, before = 2300).verdict)
        val bulk = eval(250, MealType.SNACK, before = 3100, budget = 3200, mode = TrainingMode.BULK)
        assertEquals(Verdict.ON_TRACK, bulk.verdict)
    }

    @Test
    fun lowProteinMealGetsAProteinHint() {
        val r = eval(800, MealType.LUNCH, before = 500, protein = 10.0)
        assertTrue(r.proteinShortG > 20)
    }

    @Test
    fun noBudgetNoGuidance() {
        assertNull(MealGuidance.evaluate(500, 20.0, MealType.LUNCH.id, 0, 0.0, 0, 150, null))
    }
}
