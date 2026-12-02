package app.chompass.ui.home

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.chompass.R
import java.util.Locale
import kotlin.math.roundToInt

/** Kacl "Neon macros" palette: bright on pure black. */
internal object NeonMacroColors {
    val Protein = Color(0xFF7C8CFF)
    val Carbs = Color(0xFFF5C04A)
    val Fat = Color(0xFFFF6B8B)
    val Track = Color(0xFF1C1C1C)
}

internal data class NeonMacro(val label: String, val current: Double, val goal: Int, val color: Color) {
    val fraction: Float get() = if (goal <= 0) 0f else (current / goal).toFloat().coerceIn(0f, 1f)
}

/**
 * Home hero for the Neon macros look: three concentric rings (protein outer, carbs middle,
 * fat inner) on black, with calories left as the headline and a coloured legend.
 */
@Composable
internal fun NeonMacroHero(
    caloriesEaten: Int,
    calorieGoal: Int,
    macros: List<NeonMacro>,
    modifier: Modifier = Modifier,
) {
    val left = calorieGoal - caloriesEaten
    val ringsLabel = macros.joinToString { "${it.label} ${it.current.roundToInt()} of ${it.goal} g" }
    Row(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        NeonRings(
            macros,
            Modifier
                .size(156.dp)
                .semantics { contentDescription = ringsLabel },
        )
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                String.format(Locale.getDefault(), "%,d", kotlin.math.abs(left)),
                fontSize = 40.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (left < 0) NeonMacroColors.Fat else MaterialTheme.colorScheme.onBackground,
            )
            Text(
                stringResource(if (left < 0) R.string.neon_kcal_over else R.string.neon_kcal_left),
                fontSize = 13.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                stringResource(R.string.neon_kcal_of, caloriesEaten, calorieGoal),
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 8.dp),
            )
            macros.forEach { m ->
                Text(
                    "${m.label}  ${m.current.roundToInt()} / ${m.goal} g",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = m.color,
                )
            }
        }
    }
}

@Composable
private fun NeonRings(macros: List<NeonMacro>, modifier: Modifier) {
    val animated = macros.map { m ->
        val f by animateFloatAsState(m.fraction, tween(900), label = "neonRing")
        f
    }
    Canvas(modifier) {
        val stroke = size.minDimension * 0.085f
        val gap = stroke * 0.45f
        macros.forEachIndexed { i, m ->
            val inset = stroke / 2 + i * (stroke + gap)
            val diameter = size.minDimension - inset * 2
            if (diameter <= 0f) return@forEachIndexed
            val topLeft = Offset(inset, inset)
            val arcSize = Size(diameter, diameter)
            drawArc(NeonMacroColors.Track, 0f, 360f, false, topLeft, arcSize, style = Stroke(stroke))
            val sweep = 360f * animated[i]
            if (sweep > 0f) {
                drawArc(m.color, -90f, sweep, false, topLeft, arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
            }
        }
    }
}

/** Schematic thumbnail for the calorie-layout picker. */
@Composable
internal fun NeonRingsWire() {
    val colors = listOf(NeonMacroColors.Protein, NeonMacroColors.Carbs, NeonMacroColors.Fat)
    val fractions = listOf(0.8f, 0.3f, 0.65f)
    Canvas(Modifier.size(64.dp)) {
        val stroke = size.minDimension * 0.1f
        colors.forEachIndexed { i, c ->
            val inset = stroke / 2 + i * stroke * 1.5f
            val d = size.minDimension - inset * 2
            drawArc(NeonMacroColors.Track, 0f, 360f, false, Offset(inset, inset), Size(d, d), style = Stroke(stroke))
            drawArc(c, -90f, 360f * fractions[i], false, Offset(inset, inset), Size(d, d), style = Stroke(stroke, cap = StrokeCap.Round))
        }
    }
}
