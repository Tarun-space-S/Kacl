package app.chompass.models

import androidx.annotation.StringRes
import app.chompass.R
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Physique-focused plan on top of [WeightGoal]. When a mode is set on [UserProfile.trainingMode]
 * it replaces the kg/week pace: calories become TDEE × (1 + [tdeeFraction]) and protein uses
 * [proteinPerKg] of body weight (still capped by lean mass). Clearing the mode (null) restores
 * the classic lose / maintain / gain behaviour.
 *
 * - CUT: ~20 % deficit, high protein to keep muscle while losing fat.
 * - LEAN_BUILD: small ~7 % surplus — slow muscle gain with minimal fat ("lean bulk"/recomp).
 * - BULK: ~15 % surplus for faster weight and strength gain.
 */
@Serializable
enum class TrainingMode(
    val tdeeFraction: Double,
    val proteinPerKg: Double,
    val weightGoal: WeightGoal,
) {
    @SerialName("cut") CUT(tdeeFraction = -0.20, proteinPerKg = 2.2, weightGoal = WeightGoal.LOSE),
    @SerialName("lean_build") LEAN_BUILD(tdeeFraction = 0.07, proteinPerKg = 2.0, weightGoal = WeightGoal.GAIN),
    @SerialName("bulk") BULK(tdeeFraction = 0.15, proteinPerKg = 1.8, weightGoal = WeightGoal.GAIN);

    @get:StringRes
    val displayNameRes: Int get() = when (this) {
        CUT -> R.string.training_mode_cut
        LEAN_BUILD -> R.string.training_mode_lean_build
        BULK -> R.string.training_mode_bulk
    }

    @get:StringRes
    val subtitleRes: Int get() = when (this) {
        CUT -> R.string.training_mode_cut_subtitle
        LEAN_BUILD -> R.string.training_mode_lean_build_subtitle
        BULK -> R.string.training_mode_bulk_subtitle
    }

    /** Protein cap per kg of lean mass — a cut tolerates a higher ceiling (Helms et al. 2014). */
    val leanMassProteinCapPerKg: Double get() = if (this == CUT) 2.4 else 2.2
}
