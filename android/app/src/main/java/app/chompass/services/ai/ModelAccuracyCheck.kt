package app.chompass.services.ai

import app.chompass.models.FoodEntry
import java.util.Locale
import kotlin.math.abs

/**
 * "How accurate is my AI model on my own food?" Re-runs the user's saved photo meals through the
 * active model (with the same note they wrote, but WITHOUT personal meal memory, which would
 * otherwise hand the model the saved answer) and compares the estimate with the calories the
 * user saved. The saved value is the user's own confirmed number, so the score measures how
 * close the model gets before the user corrects it.
 */
object ModelAccuracyCheck {

    data class Row(val name: String, val savedKcal: Int, val estimatedKcal: Int?, val failed: Boolean = false) {
        /** |estimate − saved| / saved, or null when the run failed. */
        val absError: Double? get() =
            estimatedKcal?.takeIf { !failed && savedKcal > 0 }?.let { abs(it - savedKcal).toDouble() / savedKcal }
    }

    data class Report(val model: String, val rows: List<Row>) {
        private val scored get() = rows.mapNotNull { it.absError }
        val meanAbsError: Double? get() = scored.takeIf { it.isNotEmpty() }?.average()
        val withinTwentyPercent: Int get() = scored.count { it <= 0.20 }
        val scoredCount: Int get() = scored.size
        val failedCount: Int get() = rows.count { it.failed }

        fun summary(): String {
            val mean = meanAbsError ?: return "No meals could be scored."
            return String.format(
                Locale.US, "%s: average error %.0f%%, %d of %d within ±20%%",
                model, mean * 100, withinTwentyPercent, scoredCount,
            )
        }
    }

    /** Newest distinct photo meals with calories, at most [limit]. */
    fun pickMeals(entries: List<FoodEntry>, limit: Int = 8): List<FoodEntry> =
        entries.filter { !it.imageFilename.isNullOrBlank() && it.calories > 0 }
            .sortedByDescending { it.timestamp }
            .distinctBy { it.name.trim().lowercase(Locale.ROOT) }
            .take(limit)

    suspend fun run(
        meals: List<FoodEntry>,
        model: String,
        loadJpeg: (String) -> ByteArray?,
        estimateKcal: suspend (jpeg: ByteArray, note: String?) -> Int,
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> },
    ): Report {
        val rows = meals.mapIndexed { i, meal ->
            onProgress(i, meals.size)
            val jpeg = meal.imageFilename?.let(loadJpeg)
            val estimate = if (jpeg == null) null else runCatching { estimateKcal(jpeg, meal.customNote) }.getOrNull()
            Row(meal.name, meal.calories, estimate, failed = estimate == null)
        }
        onProgress(meals.size, meals.size)
        return Report(model, rows)
    }
}
