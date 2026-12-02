package app.chompass.services.ai

import app.chompass.models.FoodEntry
import app.chompass.models.FoodSource
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class ModelAccuracyCheckTest {
    private fun meal(name: String, kcal: Int, img: String?, minutesAgo: Long) = FoodEntry(
        name = name, calories = kcal, protein = 0.0, carbs = 0.0, fat = 0.0,
        timestamp = Instant.parse("2026-12-03T12:00:00Z").minusSeconds(minutesAgo * 60),
        source = FoodSource.SNAP_FOOD, imageFilename = img, customNote = "note $name",
    )

    @Test
    fun picksNewestDistinctPhotoMeals() {
        val meals = listOf(
            meal("Shawarma", 550, "a.jpg", 10), meal("shawarma", 500, "b.jpg", 100),
            meal("Typed toast", 200, null, 5), meal("Bar", 400, "c.jpg", 20),
        )
        assertEquals(listOf("Shawarma", "Bar"), ModelAccuracyCheck.pickMeals(meals).map { it.name })
    }

    @Test
    fun scoresErrorsAndCountsFailures() = runBlocking {
        val meals = listOf(meal("A", 500, "a.jpg", 1), meal("B", 400, "b.jpg", 2), meal("C", 300, "missing.jpg", 3))
        val estimates = mapOf("note A" to 550, "note B" to 200)
        val report = ModelAccuracyCheck.run(
            meals, "gemma-4-E4B-it",
            loadJpeg = { f -> if (f == "missing.jpg") null else ByteArray(1) },
            estimateKcal = { _, note -> estimates.getValue(note!!) },
        )
        // A: 10 % off, B: 50 % off, C: no image -> failed
        assertEquals(0.30, report.meanAbsError!!, 1e-9)
        assertEquals(1, report.withinTwentyPercent)
        assertEquals(1, report.failedCount)
        assertTrue(report.summary().startsWith("gemma-4-E4B-it: average error 30%"))
    }
}
