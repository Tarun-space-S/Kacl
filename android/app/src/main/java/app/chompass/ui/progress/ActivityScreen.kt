package app.chompass.ui.progress

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.chompass.AppContainer
import app.chompass.R
import app.chompass.models.ActivityDay
import app.chompass.models.ActivityLearning
import app.chompass.services.health.DailyActivity
import app.chompass.services.health.DailyEnergyBurn
import app.chompass.ui.components.contentMaxWidth
import app.chompass.ui.navigation.BottomNavScrollPadding
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

private val BURN = Color(0xFFFF8A3D)
private val EATEN = Color(0xFF7C8CFF)
private val GOOD = Color(0xFF3DDC97)

/**
 * Kacl: Activity tab. Today's burn from Health Connect (Google Fit / watch), the last two weeks
 * of burned vs eaten, what the daily learner has worked out about your real maintenance, and
 * the weekly target adjustment that uses it.
 */
@Composable
fun ActivityScreen(container: AppContainer, onOpenHealthSettings: () -> Unit) {
    val scope = rememberCoroutineScope()
    val learner = container.activityLearning
    val state by learner.state.collectAsState()
    val days by learner.days.collectAsState()
    val profile by container.prefs.userProfile.collectAsState(initial = null)
    val hcEnabled by container.prefs.healthConnectEnabled.collectAsState(initial = false)
    val adaptiveOn by container.prefs.adaptiveGoalsEnabled.collectAsState(initial = false)
    val energyOn by container.prefs.healthEnergyGoalsEnabled.collectAsState(initial = false)
    val lastCheck by container.prefs.adaptiveGoalsLastCheckDay.collectAsState(initial = null)
    var todayEnergy by remember { mutableStateOf<DailyEnergyBurn?>(null) }
    var todayActivity by remember { mutableStateOf<DailyActivity?>(null) }
    var hasEnergyPermission by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var checkMessage by remember { mutableStateOf<String?>(null) }
    val todayIntake by container.foodRepository.entries.collectAsState(initial = emptyList())

    LaunchedEffect(hcEnabled) {
        learner.load()
        if (!hcEnabled) return@LaunchedEffect
        hasEnergyPermission = runCatching { container.health.hasEnergyRead() }.getOrDefault(false)
        val today = LocalDate.now()
        todayEnergy = runCatching { container.health.readDailyEnergy(today) }.getOrNull()
        todayActivity = runCatching { container.health.readDailyActivity(1).lastOrNull() }.getOrNull()
        runCatching { learner.learnIfNeeded() }
    }

    val bmr = profile?.bmr ?: 0.0
    fun burnOf(d: ActivityDay): Int? =
        d.totalKcal?.takeIf { it > 0 } ?: d.activeKcal.takeIf { it > 0 }?.let { (bmr + it).roundToInt() }
    val today = LocalDate.now()
    val eatenToday = todayIntake.filter {
        it.timestamp.atZone(java.time.ZoneId.systemDefault()).toLocalDate() == today
    }.sumOf { it.calories }

    Scaffold(containerColor = Color.Transparent) { padding ->
        LazyColumn(
            modifier = Modifier.contentMaxWidth().padding(padding),
            contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = BottomNavScrollPadding),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                Text(
                    stringResource(R.string.acttab_title),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                )
            }

            if (!hcEnabled || !hasEnergyPermission) {
                item {
                    CardSection {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(stringResource(R.string.acttab_connect_title), fontWeight = FontWeight.SemiBold)
                            Text(
                                stringResource(R.string.acttab_connect_body),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Button(onClick = onOpenHealthSettings) { Text(stringResource(R.string.acttab_connect_button)) }
                        }
                    }
                }
            }

            // Today
            item {
                CardSection {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(stringResource(R.string.acttab_today), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        val total = todayEnergy?.total?.roundToInt()
                        val active = todayEnergy?.active?.roundToInt() ?: 0
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                (total ?: if (active > 0) (bmr.roundToInt() + active) else null)?.let { "%,d".format(it) } ?: "—",
                                fontSize = 40.sp,
                                fontWeight = FontWeight.Bold,
                                color = BURN,
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                stringResource(R.string.acttab_kcal_burned_so_far),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(bottom = 8.dp),
                            )
                        }
                        StatBadgeRow(
                            listOf(
                                stringResource(R.string.acttab_active) to "%,d".format(active),
                                stringResource(R.string.acttab_resting) to (total?.let { "%,d".format((it - active).coerceAtLeast(0)) } ?: "—"),
                                stringResource(R.string.acttab_steps) to (todayActivity?.steps?.let { "%,d".format(it) } ?: "—"),
                                stringResource(R.string.acttab_exercise_min) to (todayActivity?.exerciseMinutes?.toString() ?: "—"),
                                stringResource(R.string.acttab_eaten) to "%,d".format(eatenToday),
                            ),
                        )
                        Text(
                            stringResource(R.string.acttab_source),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // Last 14 complete days: burned vs eaten
            val recent = days.takeLast(14)
            if (recent.any { burnOf(it) != null }) {
                item {
                    CardSection {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(stringResource(R.string.acttab_two_weeks), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            BurnVsEatenChart(recent, ::burnOf)
                            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                LegendDot(BURN, stringResource(R.string.acttab_legend_burned))
                                LegendDot(EATEN, stringResource(R.string.acttab_legend_eaten))
                            }
                            val burns = recent.mapNotNull(::burnOf)
                            val eaten = recent.mapNotNull { it.intakeKcal?.takeIf { k -> k >= ActivityLearning.MIN_LOGGED_KCAL } }
                            val avgBurn = burns.takeIf { it.isNotEmpty() }?.average()?.roundToInt()
                            val avgEaten = eaten.takeIf { it.isNotEmpty() }?.average()?.roundToInt()
                            val steps = recent.map { it.steps }.filter { it > 0 }.takeIf { it.isNotEmpty() }?.average()?.roundToInt()
                            StatBadgeRow(
                                listOf(
                                    stringResource(R.string.acttab_avg_burn) to (avgBurn?.let { "%,d".format(it) } ?: "—"),
                                    stringResource(R.string.acttab_avg_eaten) to (avgEaten?.let { "%,d".format(it) } ?: "—"),
                                    stringResource(R.string.acttab_avg_balance) to (if (avgBurn != null && avgEaten != null) "%+,d".format(avgEaten - avgBurn) else "—"),
                                    stringResource(R.string.acttab_avg_steps) to (steps?.let { "%,d".format(it) } ?: "—"),
                                ),
                            )
                        }
                    }
                }
            }

            // What Kacl learned
            item {
                CardSection {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.acttab_learned_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        LearnedRow(stringResource(R.string.acttab_learned_measured), state.measuredTdee, stringResource(R.string.acttab_learned_measured_sub))
                        LearnedRow(stringResource(R.string.acttab_learned_balance), state.balanceTdee,
                            if (state.balanceTdee != null) stringResource(R.string.acttab_learned_balance_sub, state.daysWithIntake)
                            else stringResource(R.string.acttab_learned_balance_need, ActivityLearning.MIN_INTAKE_DAYS))
                        LearnedRow(stringResource(R.string.acttab_learned_maintenance), state.learnedTdee,
                            ActivityLearning.factorPercent(state.factor)?.let { pct ->
                                if (pct > 0) stringResource(R.string.acttab_learned_reads_high, pct)
                                else stringResource(R.string.acttab_learned_reads_low, -pct)
                            } ?: stringResource(if (state.learningDays > 0) R.string.acttab_learned_accurate else R.string.acttab_learned_uncorrected), highlight = true)
                        Text(
                            stringResource(R.string.acttab_learned_footer, state.learningDays, state.updatedDay ?: "—"),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            // Weekly target adjustment
            item {
                CardSection {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(stringResource(R.string.acttab_weekly_title), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                                Text(
                                    stringResource(R.string.acttab_weekly_sub),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = adaptiveOn && energyOn,
                                onCheckedChange = { on ->
                                    scope.launch {
                                        container.prefs.setAdaptiveGoalsEnabled(on)
                                        container.prefs.setHealthEnergyGoalsEnabled(on)
                                    }
                                },
                            )
                        }
                        profile?.let { p ->
                            Text(
                                stringResource(R.string.acttab_weekly_current, p.effectiveCalories),
                                fontWeight = FontWeight.Medium,
                            )
                        }
                        val last = lastCheck?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                        val fmt = DateTimeFormatter.ofPattern("EEE d MMM", Locale.getDefault())
                        if (adaptiveOn && energyOn) {
                            Text(
                                if (last != null) stringResource(R.string.acttab_weekly_dates, last.format(fmt), last.plusDays(7).format(fmt))
                                else stringResource(R.string.acttab_weekly_never),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        (checkMessage ?: state.lastWeeklyMessage)?.let {
                            Text(it, style = MaterialTheme.typography.bodySmall)
                        }
                        OutlinedButton(
                            enabled = !busy && adaptiveOn && energyOn,
                            onClick = {
                                busy = true
                                scope.launch {
                                    runCatching { learner.learnIfNeeded(force = true) }
                                    val r = runCatching { container.refreshAdaptiveGoalsIfNeeded(force = true) }.getOrNull()
                                    checkMessage = r?.message
                                    busy = false
                                }
                            },
                        ) { Text(stringResource(if (busy) R.string.acttab_weekly_checking else R.string.acttab_weekly_check_now)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun LearnedRow(label: String, value: Int?, sub: String, highlight: Boolean = false) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, fontWeight = if (highlight) FontWeight.SemiBold else FontWeight.Normal)
            Text(sub, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text(
            value?.let { "%,d kcal".format(it) } ?: "—",
            fontWeight = FontWeight.SemiBold,
            color = if (highlight && value != null) GOOD else MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(8.dp).background(color, CircleShape))
        Spacer(Modifier.width(6.dp))
        Text(label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun BurnVsEatenChart(days: List<ActivityDay>, burnOf: (ActivityDay) -> Int?) {
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val maxV = (days.mapNotNull(burnOf) + days.mapNotNull { it.intakeKcal }).maxOrNull()?.coerceAtLeast(1) ?: 1
    Column {
        Canvas(Modifier.fillMaxWidth().height(140.dp)) {
            val n = days.size
            val slot = size.width / n
            val barW = slot * 0.36f
            fun h(v: Int) = size.height * v / (maxV * 1.08f)
            days.forEachIndexed { i, d ->
                val x = slot * i + slot / 2f
                burnOf(d)?.let { b ->
                    drawRoundRect(BURN, Offset(x - barW - 1f, size.height - h(b)), Size(barW, h(b)), CornerRadius(6f, 6f))
                }
                d.intakeKcal?.takeIf { it > 0 }?.let { e ->
                    drawRoundRect(EATEN, Offset(x + 1f, size.height - h(e)), Size(barW, h(e)), CornerRadius(6f, 6f))
                }
            }
        }
        Row(Modifier.fillMaxWidth()) {
            days.forEach { d ->
                val date = LocalDate.parse(d.date)
                Text(
                    date.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault()),
                    fontSize = 10.sp,
                    color = labelColor,
                    modifier = Modifier.weight(1f),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
        }
    }
}
