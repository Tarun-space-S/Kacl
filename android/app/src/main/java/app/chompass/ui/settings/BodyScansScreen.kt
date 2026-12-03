package app.chompass.ui.settings

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.FitnessCenter
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.chompass.AppContainer
import app.chompass.R
import app.chompass.export.BodyMetricsImportResult
import app.chompass.export.InBodyCsvParser
import app.chompass.export.InBodyPdfReader
import app.chompass.export.InBodyReportParser
import app.chompass.models.BodyFatMethod
import app.chompass.models.Gender
import app.chompass.models.InBodyAnalysis
import app.chompass.models.InBodyScan
import app.chompass.services.BodyScanReminderWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Kacl: InBody scans — import (CSV / PDF / image), analysis, history and scan reminders. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BodyScansScreen(container: AppContainer, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val store = container.inBodyScans
    val scans by store.scans.collectAsState()
    val profile by container.prefs.userProfile.collectAsState(initial = null)
    val reminderDays by store.reminderDays.collectAsState(initial = 28)
    var status by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { store.load() }
    var notifAllowed by remember {
        mutableStateOf(
            androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.POST_NOTIFICATIONS) ==
                android.content.pm.PackageManager.PERMISSION_GRANTED,
        )
    }
    val notifPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        notifAllowed = granted
        if (granted) scope.launch { BodyScanReminderWorker.checkAndNotify(context) }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            status = context.getString(R.string.body_scan_reading)
            status = runCatching { importScan(context, container, uri) }
                .getOrElse { context.getString(R.string.body_scan_import_failed, it.localizedMessage ?: "") }
        }
    }

    val zone = ZoneId.systemDefault()
    val dateFmt = remember { DateTimeFormatter.ofPattern("d MMM yyyy", Locale.getDefault()) }
    fun day(s: InBodyScan) = Instant.ofEpochMilli(s.takenAt).atZone(zone).toLocalDate()
    val report = remember(scans, profile) {
        InBodyAnalysis.analyse(scans, profile?.gender ?: Gender.MALE, profile?.trainingMode)
    }

    SettingsSubScreen(title = stringResource(R.string.body_scan_title), onBack = onBack) {
        SectionCard(title = stringResource(R.string.body_scan_add_section)) {
            Text(
                stringResource(R.string.body_scan_add_blurb),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )
            SettingRow(
                stringResource(R.string.body_scan_add),
                status ?: stringResource(R.string.body_scan_add_formats),
                icon = Icons.Outlined.UploadFile,
            ) {
                picker.launch(arrayOf("text/csv", "text/comma-separated-values", "text/plain", "application/pdf", "image/*", "application/octet-stream"))
            }
        }

        if (report != null) {
            val s = report.latest
            SectionCard(title = stringResource(R.string.body_scan_latest, day(s).format(dateFmt))) {
                FlowRow(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Metric("Weight", s.weightKg, "kg", report.sincePrevious?.weight)
                    Metric("Muscle (SMM)", s.skeletalMuscleMassKg, "kg", report.sincePrevious?.muscle)
                    Metric("Body fat", s.bodyFatMassKg, "kg", report.sincePrevious?.fat)
                    Metric("Body fat %", s.pbf, "%", report.sincePrevious?.pbf)
                    Metric("Lean mass", s.leanMassKg, "kg", null)
                    Metric("BMR", s.bmrKcal, "kcal", null, decimals = 0)
                    Metric("Visceral fat", s.visceralFatLevel, "lvl", null, decimals = 0)
                    Metric("InBody score", s.inBodyScore, "", null, decimals = 0)
                }
            }
            SectionCard(title = stringResource(R.string.body_scan_analysis)) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    report.insights.forEach { Text("• $it", style = MaterialTheme.typography.bodyMedium) }
                }
                HorizontalDivider()
                SettingRow(
                    stringResource(R.string.body_scan_apply),
                    stringResource(R.string.body_scan_apply_sub),
                    icon = Icons.Outlined.Calculate,
                ) {
                    scope.launch {
                        container.profileRepository.current()?.let { p ->
                            container.profileRepository.save(p.copy(bodyFatMethod = BodyFatMethod.BIA_EIGHT).recalculatedFromFormulas())
                            status = context.getString(R.string.body_scan_applied, p.copy(bodyFatMethod = BodyFatMethod.BIA_EIGHT).recalculatedFromFormulas().effectiveCalories)
                        }
                    }
                }
                val suggested = report.suggestedMode
                if (suggested != null && suggested != profile?.trainingMode) {
                    HorizontalDivider()
                    SettingRow(
                        stringResource(R.string.body_scan_switch_mode, stringResource(suggested.displayNameRes)),
                        stringResource(suggested.subtitleRes),
                        icon = Icons.Outlined.FitnessCenter,
                    ) {
                        scope.launch {
                            container.profileRepository.current()?.let { p ->
                                container.profileRepository.save(p.withTrainingMode(suggested))
                            }
                        }
                    }
                }
            }
            SectionCard(title = stringResource(R.string.body_scan_history, scans.size)) {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                    Row(Modifier.fillMaxWidth().padding(bottom = 4.dp)) {
                        HistoryCell("Date", 1.4f, header = true); HistoryCell("Weight", 1f, header = true)
                        HistoryCell("Muscle", 1f, header = true); HistoryCell("Fat %", 1f, header = true)
                    }
                    scans.sortedByDescending { it.takenAt }.forEach { sc ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                            HistoryCell(day(sc).format(dateFmt), 1.4f)
                            HistoryCell(sc.weightKg.fmt(), 1f)
                            HistoryCell(sc.skeletalMuscleMassKg.fmt(), 1f)
                            HistoryCell(sc.pbf.fmt(), 1f)
                        }
                    }
                }
            }
        }

        SectionCard(title = stringResource(R.string.body_scan_reminder_section)) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                Text(stringResource(R.string.body_scan_reminder_blurb), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 8.dp)) {
                    app.chompass.data.InBodyScanStore.REMINDER_OPTIONS.forEach { d ->
                        FilterChip(
                            selected = reminderDays == d,
                            onClick = { scope.launch { store.setReminderDays(d) } },
                            label = { Text(when (d) { 0 -> stringResource(R.string.body_scan_reminder_off); 7 -> stringResource(R.string.body_scan_reminder_week); else -> stringResource(R.string.body_scan_reminder_weeks, d / 7) }) },
                        )
                    }
                }
                val last = scans.maxOfOrNull { it.takenAt }?.let { Instant.ofEpochMilli(it).atZone(zone).toLocalDate() }
                val due = if (reminderDays > 0) BodyScanReminderWorker.dueDate(last, reminderDays) else null
                if (due != null) {
                    Text(stringResource(R.string.body_scan_next_due, due.format(dateFmt)), modifier = Modifier.padding(top = 8.dp),
                        style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                }
            }
            if (reminderDays > 0 && !notifAllowed) {
                HorizontalDivider()
                SettingRow(
                    stringResource(R.string.body_scan_allow_notifications),
                    stringResource(R.string.body_scan_allow_notifications_sub),
                    icon = Icons.Outlined.NotificationsActive,
                ) { notifPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS) }
            }
        }
    }
}

@Composable
private fun Metric(label: String, value: Double?, unit: String, delta: Double?, decimals: Int = 1) {
    Column(Modifier.width(96.dp)) {
        Text(label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            (value?.let { String.format(Locale.US, "%.${decimals}f", it) } ?: "—") + if (unit.isNotEmpty() && value != null) " $unit" else "",
            fontSize = 18.sp, fontWeight = FontWeight.SemiBold,
        )
        if (delta != null) {
            Text(String.format(Locale.US, "%+.1f", delta), fontSize = 12.sp, color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.HistoryCell(text: String, weight: Float, header: Boolean = false) {
    Text(
        text, Modifier.weight(weight), fontSize = 13.sp,
        fontWeight = if (header) FontWeight.Medium else FontWeight.Normal,
        color = if (header) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
    )
}

private fun Double?.fmt() = this?.let { String.format(Locale.US, "%.1f", it) } ?: "—"

/** Imports one file into the scan store and the body-metrics history; returns a status line. */
private suspend fun importScan(context: Context, container: AppContainer, uri: Uri): String {
    val resolver = context.contentResolver
    val mime = resolver.getType(uri).orEmpty()
    val (scans, result) = when {
        mime.startsWith("image/") -> {
            val jpeg = withContext(Dispatchers.IO) { resolver.openInputStream(uri)?.use { downscaleJpeg(it.readBytes()) } }
                ?: error("Could not read the image")
            val reading = InBodyReportParser.parseAiJson(container.foodAnalysis.readInBodyReport(jpeg))
                ?: error(context.getString(R.string.body_scan_image_unreadable))
            listOf(InBodyCsvParser.fromReading(reading, "image")) to reading.toImportResult()
        }
        InBodyPdfReader.isPdf(context, uri) -> {
            when (val out = InBodyPdfReader.read(context, uri) { container.foodAnalysis.readInBodyReport(it) }) {
                is InBodyPdfReader.Outcome.Read -> listOf(InBodyCsvParser.fromReading(out.reading, "pdf")) to out.reading.toImportResult()
                InBodyPdfReader.Outcome.Unreadable -> error(context.getString(R.string.import_inbody_unreadable))
            }
        }
        else -> {
            val text = withContext(Dispatchers.IO) { resolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } }.orEmpty()
            if (!InBodyCsvParser.looksLikeInBody(text)) error(context.getString(R.string.body_scan_unknown_file))
            val parsed = InBodyCsvParser.parse(text)
            parsed to InBodyCsvParser.toImportResult(parsed)
        }
    }
    if (scans.isEmpty()) error(context.getString(R.string.body_scan_unknown_file))
    val added = container.inBodyScans.merge(scans)
    // A sheet folded into an existing same-day scan adds nothing new to the history.
    val isSheet = scans.first().source != "csv"
    if (result is BodyMetricsImportResult.Success && (!isSheet || added > 0)) {
        container.weightRepository.importFromFile(result.weights)
        container.bodyFatRepository.importFromFile(result.bodyFats)
        container.bodyCompositionRepository.importFromFile(result.compositions)
        container.profileRepository.current()?.let { p ->
            container.profileRepository.save(p.copy(bodyFatMethod = BodyFatMethod.BIA_EIGHT))
        }
    }
    return context.getString(R.string.body_scan_imported, scans.size, added)
}

/** Large screenshots go to the vision model as ~1600 px JPEG. */
private fun downscaleJpeg(bytes: ByteArray): ByteArray {
    val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) ?: return bytes
    val scale = minOf(1f, 1600f / maxOf(bmp.width, bmp.height))
    val scaled = if (scale < 1f) Bitmap.createScaledBitmap(bmp, (bmp.width * scale).toInt(), (bmp.height * scale).toInt(), true) else bmp
    return ByteArrayOutputStream().use { scaled.compress(Bitmap.CompressFormat.JPEG, 90, it); it.toByteArray() }
}
