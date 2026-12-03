package app.chompass.ui.progress

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.chompass.R
import app.chompass.models.InBodyAnalysis
import app.chompass.models.InBodyScan
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/** Which scan value the Progress body-scan chart plots. `goodWhenUp` colours the change. */
private enum class ScanSeries(val label: Int, val unit: String, val color: Color, val goodWhenUp: Boolean?, val pick: (InBodyScan) -> Double?) {
    WEIGHT(R.string.progress_scan_weight, "kg", Color(0xFFE8E8E8), null, { it.weightKg }),
    MUSCLE(R.string.progress_scan_muscle, "kg", Color(0xFF3DDC97), true, { it.skeletalMuscleMassKg }),
    FAT(R.string.progress_scan_fat, "kg", Color(0xFFFF6B8B), false, { it.bodyFatMassKg }),
    PBF(R.string.progress_scan_pbf, "%", Color(0xFFF5C04A), false, { it.pbf }),
    LEAN(R.string.progress_scan_lean, "kg", Color(0xFF7C8CFF), true, { it.leanMassKg }),
}

private val GOOD = Color(0xFF3DDC97)
private val BAD = Color(0xFFFF6B8B)

/**
 * Kacl: body-scan dashboard on Progress. Latest InBody numbers with the change since the
 * previous scan, a chart of one chosen measure across scans in the selected range, the trend
 * in one line, and when the next scan is due. Tapping opens Settings → Body scans.
 */
@Composable
internal fun BodyScanSection(
    scans: List<InBodyScan>,
    report: InBodyAnalysis.Report?,
    timeRange: TimeRange,
    reminderDays: Int,
    onOpen: () -> Unit,
) {
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    fun day(s: InBodyScan) = Instant.ofEpochMilli(s.takenAt).atZone(zone).toLocalDate()
    var seriesName by rememberSaveable { mutableStateOf(ScanSeries.MUSCLE.name) }
    val series = ScanSeries.valueOf(seriesName)
    val dateFmt = remember { DateTimeFormatter.ofPattern("d MMM", Locale.getDefault()) }

    Column(
        Modifier.fillMaxWidth().clickable(onClick = onOpen),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.body_scan_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onOpen) { Text(stringResource(R.string.progress_scan_add)) }
        }

        if (report == null) {
            Text(
                stringResource(R.string.progress_scan_empty),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            return@Column
        }

        val latest = report.latest
        val latestDay = day(latest)
        val ago = ChronoUnit.DAYS.between(latestDay, today)
        val due = if (reminderDays > 0) latestDay.plusDays(reminderDays.toLong()) else null
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.progress_scan_latest, latestDay.format(dateFmt), ago),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            if (due != null) {
                val overdue = !today.isBefore(due)
                Text(
                    if (overdue) stringResource(R.string.progress_scan_overdue)
                    else stringResource(R.string.progress_scan_due, due.format(dateFmt)),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (overdue) BAD else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // Latest values, change since the previous scan underneath.
        val previous = scans.sortedBy { it.takenAt }.dropLast(1).lastOrNull()
        val tiles = listOf(ScanSeries.WEIGHT, ScanSeries.MUSCLE, ScanSeries.FAT, ScanSeries.PBF, ScanSeries.LEAN)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            tiles.forEach { s ->
                val v = s.pick(latest)
                val d = previous?.let { p -> s.pick(p)?.let { pv -> v?.minus(pv) } }
                ScanTile(
                    label = stringResource(s.label),
                    value = v?.let { fmt1(it) } ?: "—",
                    unit = s.unit,
                    delta = d,
                    goodWhenUp = s.goodWhenUp,
                    selected = s == series,
                    accent = s.color,
                    modifier = Modifier.weight(1f),
                ) { seriesName = s.name }
            }
        }

        // Chart of the chosen measure, limited to the selected range.
        val start = timeRange.dateRange(today).first
        val inRange = scans.filter { !day(it).isBefore(start) }
        val plotted = inRange
            .sortedBy { it.takenAt }
            .mapNotNull { s -> series.pick(s)?.let { s.takenAt to it } }
        if (plotted.size < 2) {
            Text(
                stringResource(R.string.progress_scan_range_too_few, plotted.size),
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            ScanLineChart(plotted, series.color)
            Row {
                Text(
                    day(scans.first { it.takenAt == plotted.first().first }).format(dateFmt),
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
                val change = plotted.last().second - plotted.first().second
                Text(
                    stringResource(R.string.progress_scan_range_change, stringResource(series.label), signed(change), series.unit, plotted.size),
                    fontSize = 11.sp,
                    color = changeColor(change, series.goodWhenUp) ?: MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        report.trend?.let { t ->
            Text(
                stringResource(trendLabel(t)),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
            )
        }
    }
}

@Composable
private fun ScanTile(
    label: String,
    value: String,
    unit: String,
    delta: Double?,
    goodWhenUp: Boolean?,
    selected: Boolean,
    accent: Color,
    modifier: Modifier,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(12.dp)
    Column(
        modifier
            .then(
                if (selected) Modifier.androidxBorder(accent, shape) else Modifier,
            )
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(value, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = if (selected) accent else MaterialTheme.colorScheme.onSurface, maxLines = 1)
        Text("$label${if (unit.isNotEmpty()) " $unit" else ""}", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        if (delta != null) {
            Text(
                signed(delta),
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = changeColor(delta, goodWhenUp) ?: MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private fun Modifier.androidxBorder(color: Color, shape: RoundedCornerShape) =
    border(1.dp, color.copy(alpha = 0.7f), shape)

@Composable
private fun ScanLineChart(points: List<Pair<Long, Double>>, color: Color) {
    val grid = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
    Canvas(Modifier.fillMaxWidth().height(120.dp)) {
        val t0 = points.first().first.toDouble()
        val t1 = points.last().first.toDouble().coerceAtLeast(t0 + 1)
        val lo = points.minOf { it.second }
        val hi = points.maxOf { it.second }
        val pad = ((hi - lo) * 0.15).coerceAtLeast(0.2)
        val yLo = lo - pad
        val yHi = hi + pad
        val dot = 3.5.dp.toPx()
        fun x(t: Long) = (dot + (t - t0) / (t1 - t0) * (size.width - 2 * dot)).toFloat()
        fun y(v: Double) = (size.height - (v - yLo) / (yHi - yLo) * size.height).toFloat()
        listOf(0.25f, 0.5f, 0.75f).forEach { f ->
            drawLine(grid, Offset(0f, size.height * f), Offset(size.width, size.height * f), strokeWidth = 1f,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
        }
        val path = Path()
        points.forEachIndexed { i, (t, v) -> if (i == 0) path.moveTo(x(t), y(v)) else path.lineTo(x(t), y(v)) }
        drawPath(path, color, style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round))
        points.forEach { (t, v) -> drawCircle(color, dot, Offset(x(t), y(v))) }
        val (lt, lv) = points.last()
        drawCircle(color.copy(alpha = 0.25f), dot * 2.4f, Offset(x(lt), y(lv)))
    }
}

private fun changeColor(delta: Double, goodWhenUp: Boolean?): Color? {
    if (goodWhenUp == null || kotlin.math.abs(delta) < 0.05) return null
    return if ((delta > 0) == goodWhenUp) GOOD else BAD
}

private fun trendLabel(t: InBodyAnalysis.Trend) = when (t) {
    InBodyAnalysis.Trend.RECOMP -> R.string.progress_scan_trend_recomp
    InBodyAnalysis.Trend.LEAN_GAIN -> R.string.progress_scan_trend_lean_gain
    InBodyAnalysis.Trend.FAT_GAIN_WITH_MUSCLE -> R.string.progress_scan_trend_fat_gain_muscle
    InBodyAnalysis.Trend.CUT_CLEAN -> R.string.progress_scan_trend_cut_clean
    InBodyAnalysis.Trend.CUT_MUSCLE_LOSS -> R.string.progress_scan_trend_cut_muscle_loss
    InBodyAnalysis.Trend.FAT_GAIN_MUSCLE_LOSS -> R.string.progress_scan_trend_fat_gain_muscle_loss
    InBodyAnalysis.Trend.STABLE -> R.string.progress_scan_trend_stable
}

private fun fmt1(v: Double) = String.format(Locale.US, "%.1f", v)
private fun signed(v: Double) = String.format(Locale.US, "%+.1f", v)
