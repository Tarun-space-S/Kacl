package app.chompass.services.ai

import app.chompass.models.ChatMessage
import app.chompass.models.FoodEntry
import app.chompass.models.FoodSource
import app.chompass.models.TrainingMode
import app.chompass.models.UserProfile
import app.chompass.models.WeightEntry
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class OnDeviceCoachPromptTest {
    private val zone = ZoneOffset.UTC
    private val today = LocalDate.of(2026, 12, 3)
    private fun at(day: LocalDate, hour: Int) = day.atTime(hour, 0).toInstant(zone)

    private val profile = UserProfile(weightKg = 80.0, bodyFatPercentage = 0.18, trainingMode = TrainingMode.CUT)
    private val foods = listOf(
        FoodEntry(name = "Chicken shawarma", calories = 550, protein = 45.0, carbs = 40.0, fat = 25.0,
            timestamp = at(today, 13), source = FoodSource.SNAP_FOOD),
        FoodEntry(name = "Protein bar", calories = 200, protein = 20.0, carbs = 15.0, fat = 7.0,
            timestamp = at(today.minusDays(1), 16), source = FoodSource.SNAP_FOOD),
    )
    private val weights = listOf(
        WeightEntry(date = at(today.minusDays(20), 8), weightKg = 81.0),
        WeightEntry(date = at(today, 8), weightKg = 80.0),
    )

    @Test
    fun systemPromptCarriesPlanTargetsTodayAndTrend() {
        val sys = OnDeviceCoachPrompt.systemPrompt(profile, weights, foods, today, zone)
        assertTrue(sys.contains("cut (fat loss, keep muscle)"))
        assertTrue(sys.contains("${profile.effectiveCalories} kcal"))
        assertTrue(sys.contains("Eaten: 550 kcal"))
        assertTrue(sys.contains("Chicken shawarma: 550 kcal"))
        assertTrue(sys.contains("${today.minusDays(1)}: 200 / 20"))
        assertTrue(sys.contains("Change over ~2 weeks: -1.0 kg"))
        assertFalse("no cloud tool instructions", sys.contains("tool"))
    }

    @Test
    fun userPromptKeepsOnlyRecentTurns() {
        val history = (1..10).map { i ->
            ChatMessage(role = if (i % 2 == 1) ChatMessage.Role.USER else ChatMessage.Role.ASSISTANT, content = "turn $i")
        }
        val prompt = OnDeviceCoachPrompt.userPrompt(history, "What should I eat for dinner?")
        assertFalse(prompt.contains("turn 4"))
        assertTrue(prompt.contains("Coach: turn 10"))
        assertTrue(prompt.trimEnd().endsWith("Coach:"))
    }
}
