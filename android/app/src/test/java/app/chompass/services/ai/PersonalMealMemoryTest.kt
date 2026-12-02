package app.chompass.services.ai

import app.chompass.models.FoodConstituent
import app.chompass.models.FoodEntry
import app.chompass.models.FoodSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.temporal.ChronoUnit

class PersonalMealMemoryTest {
    private val now = Instant.parse("2026-12-02T12:00:00Z")

    private fun entry(name: String, note: String?, kcal: Int, daysAgo: Long, parts: List<FoodConstituent> = emptyList()) =
        FoodEntry(
            name = name, calories = kcal, protein = 30.0, carbs = 60.0, fat = 15.0,
            timestamp = now.minus(daysAgo, ChronoUnit.DAYS), source = FoodSource.SNAP_FOOD,
            servingSizeGrams = 400.0, customNote = note, constituents = parts,
        )

    private val chickenRice = entry(
        "Chicken rice bowl", "200g basmati rice, 150g chicken breast, 1 tsp ghee", 610, 3,
        listOf(FoodConstituent("Basmati rice", 260, 5.0, 56.0, 1.0, 200.0), FoodConstituent("Chicken breast", 250, 46.0, 0.0, 5.0, 150.0)),
    )
    private val oats = entry("Overnight oats", "60g oats, whey scoop, banana", 480, 1)

    @Test
    fun picksMealsThatShareTheUsersWords() {
        val hits = PersonalMealMemory.select(listOf(oats, chickenRice), "rice with chicken and ghee", now)
        assertEquals(listOf("Chicken rice bowl"), hits.map { it.entry.name })
    }

    @Test
    fun newerCorrectionOfSameMealWins() {
        val older = chickenRice.copy(calories = 500, timestamp = now.minus(20, ChronoUnit.DAYS))
        val hits = PersonalMealMemory.select(listOf(older, chickenRice), "chicken rice", now)
        assertEquals(1, hits.size)
        assertEquals(610, hits.single().entry.calories)
    }

    @Test
    fun noMatchOrEmptyQueryGivesNoBlock() {
        assertTrue(PersonalMealMemory.select(listOf(oats), "paneer tikka", now).isEmpty())
        assertTrue(PersonalMealMemory.select(listOf(oats), "  ", now).isEmpty())
        assertNull(PersonalMealMemory.promptBlock(emptyList()))
    }

    @Test
    fun promptBlockListsConfirmedNumbersInsideDataTags() {
        val block = PersonalMealMemory.promptBlock(PersonalMealMemory.select(listOf(chickenRice), "chicken rice", now))!!
        assertTrue(block.contains("610 kcal"))
        assertTrue(block.contains("Basmati rice 200 g"))
        assertTrue(block.contains("<user_data>"))
    }
}
