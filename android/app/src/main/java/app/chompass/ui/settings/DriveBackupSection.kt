package app.chompass.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudUpload
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.chompass.AppContainer
import app.chompass.R
import app.chompass.models.LocaleFormat
import app.chompass.sync.DriveBackup
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.Instant

/** Settings → Sync: back up to a file in Google Drive (see [DriveBackup]). */
@Composable
internal fun DriveBackupSection(container: AppContainer) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = container.prefs
    var fileName by remember { mutableStateOf<String?>(null) }
    var auto by remember { mutableStateOf(true) }
    var lastAt by remember { mutableStateOf<String?>(null) }
    var status by remember { mutableStateOf<String?>(null) }

    suspend fun refresh() {
        fileName = DriveBackup.name(prefs).first()
        auto = DriveBackup.auto(prefs).first()
        lastAt = DriveBackup.lastAt(prefs).first()
    }
    LaunchedEffect(Unit) { refresh() }

    suspend fun runBackup() {
        status = "…"
        val error = DriveBackup.backupNow(context, prefs) {
            container.syncRepository.exportDocumentJson(emitPhotos = false)
        }
        status = error?.let { context.getString(R.string.drive_backup_failed, it) }
            ?: context.getString(R.string.drive_backup_done)
        refresh()
    }

    val createFile = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            DriveBackup.choose(context, prefs, uri)
            runBackup()
        }
    }

    SectionCard(title = stringResource(R.string.drive_backup_section)) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
            Text(
                stringResource(R.string.drive_backup_blurb),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        SettingRow(
            stringResource(R.string.drive_backup_file),
            fileName ?: stringResource(R.string.drive_backup_choose),
            icon = Icons.Outlined.Description,
        ) { createFile.launch(DriveBackup.SUGGESTED_NAME) }
        if (fileName != null) {
            HorizontalDivider()
            ToggleRow(
                stringResource(R.string.drive_backup_daily),
                auto,
                onChange = { on -> auto = on; scope.launch { DriveBackup.setAuto(prefs, on) } },
            )
            HorizontalDivider()
            val lastText = lastAt?.let {
                runCatching { LocaleFormat.mediumDateTimeZoned().format(Instant.parse(it)) }.getOrNull()
            }
            SettingRow(
                stringResource(R.string.drive_backup_now),
                status ?: lastText?.let { stringResource(R.string.drive_backup_last, it) } ?: "",
                icon = Icons.Outlined.CloudUpload,
            ) { scope.launch { runBackup() } }
        }
    }
}
