package app.chompass.models

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ActivityLearningTest {
    private val today = LocalDate.of(2026, 12, 3)
    private val start = today.minusDays(28)

    private fun days(burn: Int, intake: Int?) = (0 until 28).map {
        ActivityDay(date = start.plusDays(it.toLong()).toString(), totalKcal = burn, activeKcal = 400, intakeKcal = intake)
    }

    /** Weight losing [kgPerWeek] steadily across the window. */
    private fun weights(kgPerWeek: Double) = (0 until 28 step 3).map {
        start.plusDays(it.toLong()) to 75.0 - kgPerWeek / 7.0 * it
    }

    @Test
    fun trackerReadingHighPullsFactorDown() {
        // Tracker says 2800/day, but eating 2300 while losing 0.25 kg/week means real
        // maintenance ≈ 2300 + 275 = 2575, so the tracker reads ~9% high.
        val s = ActivityLearning.learn(ActivityLearningState(), days(2800, 2300), weights(0.25), bmr = 1700.0, today = today)
        assertNotNull(s.balanceTdee)
        assertEquals(2575.0, s.balanceTdee!!.toDouble(), 15.0)
        assertTrue(s.factor < 1.0)
        assertTrue(s.factor > 0.97) // one day moves it only ~15% of the way
        assertEquals((2800 * s.factor).toInt().toDouble(), s.learnedTdee!!.toDouble(), 1.0)
        assertEquals(1, s.learningDays)
    }

    @Test
    fun learnsOncePerDayAndConvergesOverDays() {
        var s = ActivityLearningState()
        repeat(30) { i ->
            s = ActivityLearning.learn(s, days(2800, 2300), weights(0.25), 1700.0, today.plusDays(i.toLong()))
        }
        assertEquals(2575.0 / 2800.0, s.factor, 0.01)
        // Same day again: no further learning step.
        val again = ActivityLearning.learn(s, days(2800, 2300), weights(0.25), 1700.0, today.plusDays(29))
        assertEquals(s.factor, again.factor, 1e-9)
        assertEquals(s.learningDays, again.learningDays)
    }

    @Test
    fun withoutFoodLogsKeepsMeasuredBurn() {
        val s = ActivityLearning.learn(ActivityLearningState(), days(2600, null), weights(0.0), 1700.0, today)
        assertNull(s.balanceTdee)
        assertEquals(1.0, s.factor, 1e-9)
        assertEquals(2600, s.learnedTdee)
    }

    @Test
    fun activeOnlyDaysUseBmrPlusActive() {
        val d = (0 until 14).map { ActivityDay(date = start.plusDays(it.toLong()).toString(), totalKcal = null, activeKcal = 500) }
        val s = ActivityLearning.learn(ActivityLearningState(), d, emptyList(), 1700.0, today)
        assertEquals(2200, s.measuredTdee)
    }

    @Test
    fun factorIsClamped() {
        var s = ActivityLearningState()
        repeat(60) { i -> s = ActivityLearning.learn(s, days(4000, 1500), weights(0.0), 1700.0, today.plusDays(i.toLong())) }
        assertEquals(ActivityLearning.MIN_FACTOR, s.factor, 1e-3)
        assertEquals(10, ActivityLearning.factorPercent(1 / 1.10)!!)
    }
}
