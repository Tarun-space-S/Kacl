package app.chompass.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.chompass.R
import app.chompass.models.MealGuidance
import app.chompass.models.TrainingMode

/** Eat-more / eat-less verdict for the meal under review (see [MealGuidance]). */
@Composable
internal fun MealGuidanceCard(result: MealGuidance.Result, mode: TrainingMode?, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val (title, container, content) = when (result.verdict) {
        MealGuidance.Verdict.REDUCE -> Triple(
            stringResource(R.string.meal_guidance_reduce, result.kcalDelta), colors.errorContainer, colors.onErrorContainer,
        )
        MealGuidance.Verdict.INCREASE -> Triple(
            stringResource(R.string.meal_guidance_increase, result.kcalDelta), colors.tertiaryContainer, colors.onTertiaryContainer,
        )
        MealGuidance.Verdict.ON_TRACK -> Triple(
            stringResource(R.string.meal_guidance_on_track), colors.secondaryContainer, colors.onSecondaryContainer,
        )
    }
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(container)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Text(title, color = content, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        val modeName = mode?.let { stringResource(it.displayNameRes) } ?: stringResource(R.string.meal_guidance_plan)
        Text(
            stringResource(R.string.meal_guidance_detail, modeName, result.mealTargetKcal, result.remainingAfterKcal),
            color = content,
            fontSize = 14.sp,
        )
        if (result.proteinShortG >= 5) {
            Text(
                stringResource(R.string.meal_guidance_protein, result.proteinShortG),
                color = content,
                fontSize = 14.sp,
            )
        }
    }
}
