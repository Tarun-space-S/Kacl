package app.chompass.models

import kotlinx.serialization.Serializable

/**
 * One body-composition scan (InBody or similar 8-electrode BIA), as imported from the InBody
 * app's CSV export, a result-sheet PDF, or a photo/screenshot of the sheet. Masses in kg,
 * percentages 0–100. Nulls are values the source didn't report.
 */
@Serializable
data class InBodyScan(
    /** Measurement time, epoch millis. Also the identity: one scan per timestamp. */
    val takenAt: Long,
    val source: String = "csv",
    val weightKg: Double? = null,
    val skeletalMuscleMassKg: Double? = null,
    val bodyFatMassKg: Double? = null,
    val percentBodyFat: Double? = null,
    val bmi: Double? = null,
    val bmrKcal: Double? = null,
    val inBodyScore: Double? = null,
    val fatFreeMassKg: Double? = null,
    val totalBodyWaterL: Double? = null,
    val proteinKg: Double? = null,
    val mineralKg: Double? = null,
    val visceralFatLevel: Double? = null,
    val smi: Double? = null,
    /** Lean mass per segment: right arm, left arm, trunk, right leg, left leg. */
    val segmentLeanKg: List<Double?> = emptyList(),
    /** Fat mass per segment, same order. */
    val segmentFatKg: List<Double?> = emptyList(),
    val recommendedIntakeKcal: Double? = null,
) {
    /** Fat-free mass, reported or derived (weight − fat mass). */
    val leanMassKg: Double?
        get() = fatFreeMassKg ?: if (weightKg != null && bodyFatMassKg != null) weightKg - bodyFatMassKg else null

    val pbf: Double?
        get() = percentBodyFat ?: if (weightKg != null && bodyFatMassKg != null && weightKg > 0) bodyFatMassKg / weightKg * 100 else null
}
