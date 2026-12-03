package app.chompass.ui.progress

import androidx.activity.compose.rememberLauncherForActivityResult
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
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
import app.chompass.models.BurnEstimate
import app.chompass.services.health.WorkoutDay
import app.chompass.services.health.DailyActivity
import app.chompass.services.health.DailyEnergyBurn
import app.chompass.ui.components.WeekEnergyStrip
import app.chompass.ui.components.contentMaxWidth
import app.chompass.ui.navigation.BottomNavScrollPadding
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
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
    val weekStartDay by container.prefs.weekStartDay.collectAsState(initial = app.chompass.models.WeekStartDay.MONDAY)
    var selectedDate by remember { mutableStateOf(LocalDate.now()) }
    // The selected day's numbers (Today card), and today's estimate for the chart's last bar.
    var dayEnergy by remember { mutableStateOf<DailyEnergyBurn?>(null) }
    var dayEstimate by remember { mutableStateOf<Pair<BurnEstimate, WorkoutDay>?>(null) }
    var todayEstimate by remember { mutableStateOf<BurnEstimate?>(null) }
    var hasEnergyPermission by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var checkMessage by remember { mutableStateOf<String?>(null) }
    val todayIntake by container.foodRepository.entries.collectAsState(initial = emptyList())

    var syncing by remember { mutableStateOf(false) }
    var syncedAt by remember { mutableStateOf<LocalTime?>(null) }
    var syncFailed by remember { mutableStateOf(false) }

    /** Reads today's burn and activity from Health Connect; [full] also runs the app-wide sync. */
    suspend fun refresh(full: Boolean) {
        learner.load()
        if (!hcEnabled) return
        hasEnergyPermission = runCatching { container.health.hasEnergyRead() }.getOrDefault(false)
        val ok = runCatching {
            if (full) container.syncHealthConnectReads()
            val today = LocalDate.now()
            dayEnergy = container.health.readDailyEnergy(selectedDate)
            dayEstimate = learner.estimateFor(selectedDate)
            todayEstimate = if (selectedDate == today) dayEstimate?.first else learner.estimateFor(today)?.first
            learner.learnIfNeeded(force = full)
        }.isSuccess
        syncFailed = !ok
        if (ok) syncedAt = LocalTime.now()
    }

    LaunchedEffect(hcEnabled, selectedDate) { refresh(full = false) }
    val heartRatePermission = rememberLauncherForActivityResult(container.health.permissionRequestContract()) {
        scope.launch { refresh(full = true) }
    }

    val bmr = profile?.bmr ?: 0.0
    fun burnOf(d: ActivityDay): Int? = d.burn(bmr)
    val today = LocalDate.now()
    val zone = java.time.ZoneId.systemDefault()
    val eatenByDay = todayIntake.groupBy { it.timestamp.atZone(zone).toLocalDate() }
        .mapValues { (_, list) -> list.sumOf { it.calories } }
    val eatenOnDay = eatenByDay[selectedDate] ?: 0
    // Stored complete days plus today so far, so the chart reaches today.
    val allDays = remember(days, todayEstimate, eatenByDay[today]) {
        val todayRow = ActivityDay(
            date = today.toString(),
            steps = 0,
            intakeKcal = eatenByDay[today],
            estimate = todayEstimate,
        )
        days.filter { it.date != today.toString() } + todayRow
    }
    val selectDay: (LocalDate) -> Unit = { if (!it.isAfter(today)) selectedDate = it }

    Scaffold(containerColor = Color.Transparent) { padding ->
        LazyColumn(
            modifier = Modifier.contentMaxWidth().padding(padding),
            contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = BottomNavScrollPadding),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            stringResource(R.string.acttab_title),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold,
                        )
                        val status = when {
                            syncing -> stringResource(R.string.acttab_syncing)
                            syncFailed -> stringResource(R.string.acttab_sync_failed)
                            syncedAt != null -> stringResource(
                                R.string.acttab_synced_at,
                                syncedAt!!.format(DateTimeFormatter.ofPattern("h:mm a", Locale.getDefault())),
                            )
                            else -> null
                        }
                        if (status != null && hcEnabled) {
                            Text(
                                status,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (syncFailed && !syncing) MaterialTheme.colorScheme.error
                                else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    if (hcEnabled) {
                        IconButton(
                            onClick = {
                                scope.launch {
                                    syncing = true
                                    try { refresh(full = true) } finally { syncing = false }
                                }
                            },
                            enabled = !syncing,
                        ) {
                            if (syncing) {
                                CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Outlined.Sync, contentDescription = stringResource(R.string.acttab_sync))
                            }
                        }
                    }
                }
            }

            item {
                WeekEnergyStrip(
                    selectedDate = selectedDate,
                    onSelect = selectDay,
                    weekStartDay = weekStartDay,
                    modifier = Modifier.padding(horizontal = 0.dp),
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
                        val isToday = selectedDate == today
                        Text(
                            if (isToday) stringResource(R.string.acttab_today)
                            else selectedDate.format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.getDefault())),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        val trackerTotal = dayEnergy?.total?.roundToInt()
                        val active = dayEnergy?.active?.roundToInt() ?: 0
                        val est = dayEstimate?.first
                        val shown = est?.total ?: trackerTotal ?: if (active > 0) (bmr.roundToInt() + active) else null
                        Row(verticalAlignment = Alignment.Bottom) {
                            Text(
                                shown?.let { "%,d".format(it) } ?: "—",
                                fontSize = 40.sp,
                                fontWeight = FontWeight.Bold,
                                color = BURN,
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                stringResource(if (isToday) R.string.acttab_kcal_burned_so_far else R.string.acttab_kcal_burned),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(bottom = 8.dp),
                            )
                        }
                        StatBadgeRow(
                            listOf(
                                stringResource(R.string.acttab_workouts) to (est?.workouts?.let { "%,d".format(it) } ?: "—"),
                                stringResource(R.string.acttab_resting) to (est?.resting?.let { "%,d".format(it) } ?: "—"),
                                stringResource(R.string.acttab_walking) to (est?.walking?.let { "%,d".format(it) } ?: "—"),
                                stringResource(R.string.acttab_steps) to (dayEstimate?.second?.totalSteps?.let { "%,d".format(it) } ?: "—"),
                                stringResource(R.string.acttab_eaten) to "%,d".format(eatenOnDay),
                            ),
                        )
                        est?.workoutDetails?.forEach { w ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(w.title, fontWeight = FontWeight.Medium)
                                    Text(
                                        if (w.fromHeartRate && w.avgHr != null) stringResource(R.string.acttab_workout_line_hr, w.minutes, w.avgHr)
                                        else stringResource(R.string.acttab_workout_line_met, w.minutes),
                                        fontSize = 11.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Text("%,d kcal".format(w.kcal), fontWeight = FontWeight.SemiBold, color = BURN)
                            }
                        }
                        val workoutDay = dayEstimate?.second
                        if (workoutDay != null && !workoutDay.hasHeartRate) {
                            Text(
                                stringResource(R.string.acttab_hr_needed),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            OutlinedButton(onClick = {
                                runCatching { heartRatePermission.launch(setOf(container.health.heartRateRead)) }
                            }) { Text(stringResource(R.string.acttab_hr_allow)) }
                        }
                        Text(
                            stringResource(R.string.acttab_source),
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        trackerTotal?.let {
                            Text(
                                stringResource(R.string.acttab_tracker_total, "%,d".format(it)),
                                fontSize = 11.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            // Last 14 complete days: burned vs eaten
            // 14 days ending on the selected day; today's bar is the day so far.
            val recent = allDays.filter { it.date <= selectedDate.toString() }.takeLast(14)
            if (recent.any { burnOf(it) != null }) {
                item {
                    CardSection {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                if (selectedDate == today) stringResource(R.string.acttab_two_weeks)
                                else stringResource(R.string.acttab_two_weeks_to, selectedDate.format(DateTimeFormatter.ofPattern("d MMM", Locale.getDefault()))),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            BurnVsEatenChart(recent, ::burnOf, selected = selectedDate.toString(), onSelect = { selectDay(LocalDate.parse(it)) })
                            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                LegendDot(BURN, stringResource(R.string.acttab_legend_burned))
                                LegendDot(EATEN, stringResource(R.string.acttab_legend_eaten))
                            }
                            val complete = recent.filter { it.date != today.toString() }
                            val burns = complete.mapNotNull(::burnOf)
                            val eaten = complete.mapNotNull { it.intakeKcal?.takeIf { k -> k >= ActivityLearning.MIN_LOGGED_KCAL } }
                            val avgBurn = burns.takeIf { it.isNotEmpty() }?.average()?.roundToInt()
                            val avgEaten = eaten.takeIf { it.isNotEmpty() }?.average()?.roundToInt()
                            val steps = complete.map { it.steps }.filter { it > 0 }.takeIf { it.isNotEmpty() }?.average()?.roundToInt()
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
private fun BurnVsEatenChart(
    days: List<ActivityDay>,
    burnOf: (ActivityDay) -> Int?,
    selected: String,
    onSelect: (String) -> Unit,
) {
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val selectedColor = MaterialTheme.colorScheme.onSurface
    val maxV = (days.mapNotNull(burnOf) + days.mapNotNull { it.intakeKcal }).maxOrNull()?.coerceAtLeast(1) ?: 1
    Column {
        Canvas(
            Modifier.fillMaxWidth().height(140.dp).pointerInput(days) {
                detectTapGestures { pos ->
                    if (days.isEmpty()) return@detectTapGestures
                    val i = (pos.x / (size.width.toFloat() / days.size)).toInt().coerceIn(0, days.size - 1)
                    onSelect(days[i].date)
                }
            },
        ) {
            val n = days.size
            val slot = size.width / n
            val barW = slot * 0.36f
            fun h(v: Int) = size.height * v / (maxV * 1.08f)
            days.forEachIndexed { i, d ->
                val x = slot * i + slot / 2f
                // The selected day stands out; the rest are dimmed.
                val alpha = if (d.date == selected) 1f else 0.45f
                burnOf(d)?.let { b ->
                    drawRoundRect(BURN.copy(alpha = alpha), Offset(x - barW - 1f, size.height - h(b)), Size(barW, h(b)), CornerRadius(6f, 6f))
                }
                d.intakeKcal?.takeIf { it > 0 }?.let { e ->
                    drawRoundRect(EATEN.copy(alpha = alpha), Offset(x + 1f, size.height - h(e)), Size(barW, h(e)), CornerRadius(6f, 6f))
                }
            }
        }
        Row(Modifier.fillMaxWidth()) {
            days.forEach { d ->
                val date = LocalDate.parse(d.date)
                Text(
                    date.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault()),
                    fontSize = 10.sp,
                    fontWeight = if (d.date == selected) FontWeight.Bold else FontWeight.Normal,
                    color = if (d.date == selected) selectedColor else labelColor,
                    modifier = Modifier.weight(1f),
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
        }
    }
}
