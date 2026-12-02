package app.chompass.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Analytics
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import app.chompass.R
import app.chompass.services.ai.ModelAccuracyCheck
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.File
import java.time.YearMonth
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Settings → AI: re-runs up to 8 saved photo meals through the active model (meal memory off)
 * and shows how far its estimates land from the calories the user saved.
 */
@Composable
internal fun AccuracyCheckRow(vm: SettingsViewModel, model: String) {
    val scope = rememberCoroutineScope()
    var progress by remember { mutableStateOf<String?>(null) }
    var report by remember { mutableStateOf<ModelAccuracyCheck.Report?>(null) }
    var noMeals by remember { mutableStateOf(false) }
    val running = progress != null

    SettingRow(
        stringResource(R.string.accuracy_check_title),
        progress ?: stringResource(R.string.accuracy_check_subtitle),
        icon = Icons.Outlined.Analytics,
    ) {
        if (running) return@SettingRow
        scope.launch {
            val now = YearMonth.now()
            val entries = vm.container.prefs.foodEntriesForMonths((0L..2L).map { now.minusMonths(it) }).first()
            val meals = ModelAccuracyCheck.pickMeals(entries)
            if (meals.isEmpty()) { noMeals = true; return@launch }
            val imagesDir = File(vm.container.appContext.filesDir, "fudai-food-images")
            progress = "0 / ${meals.size}"
            report = runCatching {
                ModelAccuracyCheck.run(
                    meals, model,
                    loadJpeg = { name -> File(imagesDir, name).takeIf { it.isFile }?.readBytes() },
                    estimateKcal = { jpeg, note ->
                        vm.container.foodAnalysis.analyzeFood(jpeg, note, usePersonalMemory = false).calories
                    },
                    onProgress = { done, total -> progress = "$done / $total" },
                )
            }.getOrNull()
            progress = null
        }
    }

    if (noMeals) {
        AlertDialog(
            onDismissRequest = { noMeals = false },
            confirmButton = { TextButton(onClick = { noMeals = false }) { Text(stringResource(android.R.string.ok)) } },
            title = { Text(stringResource(R.string.accuracy_check_title)) },
            text = { Text(stringResource(R.string.accuracy_check_no_meals)) },
        )
    }

    report?.let { r ->
        AlertDialog(
            onDismissRequest = { report = null },
            confirmButton = { TextButton(onClick = { report = null }) { Text(stringResource(android.R.string.ok)) } },
            title = { Text(stringResource(R.string.accuracy_check_title)) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    Text(r.summary())
                    r.rows.forEach { row ->
                        val line = if (row.failed || row.estimatedKcal == null) {
                            "${row.name}: saved ${row.savedKcal} kcal, model failed"
                        } else {
                            val pct = ((row.estimatedKcal - row.savedKcal) * 100.0 / row.savedKcal).roundToInt()
                            String.format(Locale.US, "%s: saved %d, model %d kcal (%+d%%)", row.name, row.savedKcal, row.estimatedKcal, pct)
                        }
                        Text(line)
                    }
                    Text(stringResource(R.string.accuracy_check_footer))
                }
            },
        )
    }
}
