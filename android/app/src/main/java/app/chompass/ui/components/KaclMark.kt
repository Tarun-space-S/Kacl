package app.chompass.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.chompass.R

/** Kacl's mark: a puzzle piece with a bitten corner, tinted to the foreground color. */
@Composable
fun KaclMark(
    modifier: Modifier = Modifier,
    playIntro: Boolean = false,
    contentDescription: String? = null,
) {
    val progress = remember { Animatable(if (playIntro) 0f else 1f) }
    LaunchedEffect(playIntro) {
        if (playIntro) progress.animateTo(1f, tween(700, easing = FastOutSlowInEasing))
    }
    Image(
        painter = painterResource(R.drawable.ic_kacl_mark),
        contentDescription = contentDescription,
        colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.onBackground),
        modifier = modifier
            .alpha(progress.value)
            .scale(0.85f + 0.15f * progress.value),
    )
}

/** Mark + "kacl" wordmark + tagline lockup for the About screen. */
@Composable
fun KaclBrandHeader(modifier: Modifier = Modifier) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        KaclMark(Modifier.size(64.dp))
        Spacer(Modifier.height(10.dp))
        Text(
            "kacl",
            fontSize = 28.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.08.em,
            color = MaterialTheme.colorScheme.onBackground,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            stringResource(R.string.about_brand_tagline),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
