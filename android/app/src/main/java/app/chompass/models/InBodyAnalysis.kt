package app.chompass.models

import java.util.Locale
import kotlin.math.abs

/**
 * Plain-language read of the user's body-composition scans: what changed since the last scan
 * and since the first one, whether it looks like fat loss / muscle gain / recomposition, the
 * left-right balance of arms and legs, and what that means for the training mode. Pure and
 * deterministic (no AI), so it is instant, offline and unit-tested.
 */
object InBodyAnalysis {

    enum class Trend { RECOMP, LEAN_GAIN, FAT_GAIN_WITH_MUSCLE, CUT_CLEAN, CUT_MUSCLE_LOSS, FAT_GAIN_MUSCLE_LOSS, STABLE }

    data class Delta(val weight: Double?, val muscle: Double?, val fat: Double?, val pbf: Double?, val days: Long)

    data class Report(
        val latest: InBodyScan,
        val sincePrevious: Delta?,
        val sinceFirst: Delta?,
        val trend: Trend?,
        val insights: List<String>,
        val suggestedMode: TrainingMode?,
    )

    private fun delta(a: InBodyScan, b: InBodyScan) = Delta(
        weight = diff(b.weightKg, a.weightKg),
        muscle = diff(b.skeletalMuscleMassKg, a.skeletalMuscleMassKg),
        fat = diff(b.bodyFatMassKg, a.bodyFatMassKg),
        pbf = diff(b.pbf, a.pbf),
        days = (b.takenAt - a.takenAt) / 86_400_000L,
    )

    private fun diff(x: Double?, y: Double?) = if (x != null && y != null) x - y else null

    /** Changes under these sizes are within normal BIA day-to-day noise. */
    private const val MUSCLE_NOISE = 0.3
    private const val FAT_NOISE = 0.4

    fun trendOf(d: Delta): Trend {
        val m = d.muscle ?: 0.0
        val f = d.fat ?: 0.0
        val mUp = m > MUSCLE_NOISE; val mDown = m < -MUSCLE_NOISE
        val fUp = f > FAT_NOISE; val fDown = f < -FAT_NOISE
        return when {
            mUp && fDown -> Trend.RECOMP
            mUp && fUp -> Trend.FAT_GAIN_WITH_MUSCLE
            mUp -> Trend.LEAN_GAIN
            fDown && mDown -> Trend.CUT_MUSCLE_LOSS
            fDown -> Trend.CUT_CLEAN
            fUp && mDown -> Trend.FAT_GAIN_MUSCLE_LOSS
            fUp -> Trend.FAT_GAIN_WITH_MUSCLE
            else -> Trend.STABLE
        }
    }

    fun analyse(scans: List<InBodyScan>, gender: Gender, mode: TrainingMode?): Report? {
        val sorted = scans.sortedBy { it.takenAt }
        val latest = sorted.lastOrNull() ?: return null
        val previous = sorted.getOrNull(sorted.size - 2)
        val first = sorted.first().takeIf { sorted.size > 2 }
        val sincePrev = previous?.let { delta(it, latest) }
        val sinceFirst = first?.let { delta(it, latest) }
        val trend = sincePrev?.let(::trendOf)
        val out = mutableListOf<String>()

        sincePrev?.let { d ->
            out += "Since your last scan (${d.days} days): " + listOfNotNull(
                d.weight?.let { "weight ${signed(it)} kg" },
                d.muscle?.let { "muscle ${signed(it)} kg" },
                d.fat?.let { "fat ${signed(it)} kg" },
            ).joinToString(", ") + "."
            out += when (trend) {
                Trend.RECOMP -> "Recomposition: you added muscle and lost fat at the same time. Keep doing what you're doing."
                Trend.LEAN_GAIN -> "Lean gain: muscle went up with little fat. A clean lean-mass build."
                Trend.FAT_GAIN_WITH_MUSCLE -> {
                    val ratio = if ((d.muscle ?: 0.0) > 0.05) (d.fat ?: 0.0) / (d.muscle ?: 1.0) else null
                    "Fat went up faster than muscle" + (ratio?.let { " (about ${fmt(it)} kg fat per kg muscle)" } ?: "") +
                        ". If you're building, trim the surplus a little; if you meant to maintain, you're eating slightly over."
                }
                Trend.CUT_CLEAN -> "Clean cut: fat came down and muscle held. Good."
                Trend.CUT_MUSCLE_LOSS -> "You lost fat but also muscle. Keep protein high (about 2.2 g/kg), keep lifting heavy, and slow the deficit."
                Trend.FAT_GAIN_MUSCLE_LOSS -> "Muscle down and fat up: check training consistency, sleep and protein before changing calories."
                Trend.STABLE, null -> "Muscle and fat are stable (changes are within normal scan-to-scan noise)."
            }
        }
        sinceFirst?.let { d ->
            out += "Since your first scan (${d.days} days ago): " + listOfNotNull(
                d.muscle?.let { "muscle ${signed(it)} kg" },
                d.fat?.let { "fat ${signed(it)} kg" },
                d.pbf?.let { "body fat ${signed(it)} pts" },
            ).joinToString(", ") + "."
        }

        val pbf = latest.pbf
        val (lowPbf, highPbf) = if (gender == Gender.MALE) 10.0 to 20.0 else 18.0 to 28.0
        if (pbf != null) {
            out += when {
                pbf < lowPbf -> "Body fat ${fmt(pbf)}% is below the usual healthy range (${lowPbf.toInt()}–${highPbf.toInt()}%). Avoid cutting further."
                pbf > highPbf -> "Body fat ${fmt(pbf)}% is above the usual range (${lowPbf.toInt()}–${highPbf.toInt()}%). A cut would help most."
                else -> "Body fat ${fmt(pbf)}% is in the healthy range (${lowPbf.toInt()}–${highPbf.toInt()}%)."
            }
        }
        latest.visceralFatLevel?.let { v ->
            out += if (v < 10) "Visceral fat level ${v.toInt()} is low (under 10 is healthy)." else
                "Visceral fat level ${v.toInt()} is high (10+). Prioritise fat loss and daily activity."
        }
        out += balanceNotes(latest)

        val suggested = pbf?.let {
            when {
                it > highPbf - 2 -> TrainingMode.CUT
                it < lowPbf + 2 -> TrainingMode.LEAN_BUILD
                trend == Trend.FAT_GAIN_WITH_MUSCLE || trend == Trend.FAT_GAIN_MUSCLE_LOSS -> TrainingMode.LEAN_BUILD
                else -> TrainingMode.LEAN_BUILD
            }
        }
        if (suggested != null && suggested != mode) {
            out += "Suggested training mode: ${suggested.name.lowercase().replace('_', ' ')}" +
                (mode?.let { " (you're on ${it.name.lowercase().replace('_', ' ')})" } ?: "") + "."
        }
        return Report(latest, sincePrev, sinceFirst, trend, out, suggested)
    }

    /** Left/right lean differences above 5% are worth evening out. */
    internal fun balanceNotes(s: InBodyScan): List<String> {
        val lean = s.segmentLeanKg
        if (lean.size < 5) return emptyList()
        val notes = mutableListOf<String>()
        fun check(right: Double?, left: Double?, part: String) {
            if (right == null || left == null || right <= 0 || left <= 0) return
            val gap = abs(right - left) / maxOf(right, left)
            if (gap > 0.05) {
                val weaker = if (right < left) "right" else "left"
                notes += "Your $weaker $part has ${fmt(gap * 100)}% less lean mass than the other side. Add some single-${part} work."
            }
        }
        check(lean[0], lean[1], "arm")
        check(lean[3], lean[4], "leg")
        if (notes.isEmpty()) notes += "Arms and legs are evenly balanced left to right."
        return notes
    }

    private fun fmt(v: Double) = String.format(Locale.US, "%.1f", v)
    private fun signed(v: Double) = String.format(Locale.US, "%+.1f", v)
}
