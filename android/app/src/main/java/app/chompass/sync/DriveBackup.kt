package app.chompass.sync

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.OpenableColumns
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.booleanPreferencesKey
import app.chompass.data.PreferencesStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Kacl: backup to a single file the user creates in Google Drive (or any cloud provider that
 * shows up in Android's file picker). No Google sign-in or Cloud project inside the app: the
 * system picker uses the Google account already on the phone, Kacl keeps a persistable grant to
 * that one document and overwrites it on every backup. The Drive app uploads it when online.
 */
object DriveBackup {
    const val SUGGESTED_NAME = "Kacl-backup.json"

    private val URI = stringPreferencesKey("kaclDriveBackupUri")
    private val NAME = stringPreferencesKey("kaclDriveBackupName")
    private val AUTO = booleanPreferencesKey("kaclDriveBackupAuto")
    private val LAST_AT = stringPreferencesKey("kaclDriveBackupLastAt")
    private val AUTO_DAY = stringPreferencesKey("kaclDriveBackupAutoDay")

    fun uri(prefs: PreferencesStore): Flow<String?> = prefs.dataStore.data.map { it[URI] }
    fun name(prefs: PreferencesStore): Flow<String?> = prefs.dataStore.data.map { it[NAME] }
    fun auto(prefs: PreferencesStore): Flow<Boolean> = prefs.dataStore.data.map { it[AUTO] ?: true }
    fun lastAt(prefs: PreferencesStore): Flow<String?> = prefs.dataStore.data.map { it[LAST_AT] }

    suspend fun setAuto(prefs: PreferencesStore, on: Boolean) { prefs.dataStore.edit { it[AUTO] = on } }

    /** Remembers the document picked with ACTION_CREATE_DOCUMENT and keeps write access across reboots. */
    suspend fun choose(context: Context, prefs: PreferencesStore, uri: Uri) {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        runCatching { context.contentResolver.takePersistableUriPermission(uri, flags) }
        val display = displayName(context, uri) ?: SUGGESTED_NAME
        prefs.dataStore.edit { it[URI] = uri.toString(); it[NAME] = display }
    }

    suspend fun clear(prefs: PreferencesStore) {
        prefs.dataStore.edit { it.remove(URI); it.remove(NAME); it.remove(LAST_AT) }
    }

    private suspend fun displayName(context: Context, uri: Uri): String? = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
        }.getOrNull()
    }

    /** Overwrites the chosen document with [text] and reads it back to verify. */
    suspend fun write(context: Context, uri: Uri, text: String) = withContext(Dispatchers.IO) {
        val resolver = context.contentResolver
        val bytes = text.toByteArray(Charsets.UTF_8)
        // "wt" truncates; some cloud providers only accept "w" (which they treat as a full replace).
        val stream = runCatching { resolver.openOutputStream(uri, "wt") }.getOrNull()
            ?: resolver.openOutputStream(uri, "w")
            ?: error("Could not open the Drive backup file")
        stream.use { it.write(bytes); it.flush() }
        val back = resolver.openInputStream(uri)?.use { it.readBytes() }
        if (back != null && back.size != bytes.size) error("Drive backup verification failed")
    }

    /** Backs up now; returns null on success or an error message. */
    suspend fun backupNow(context: Context, prefs: PreferencesStore, json: suspend () -> String): String? {
        val raw = uri(prefs).first() ?: return "Choose a Drive file first"
        return runCatching {
            write(context, Uri.parse(raw), json())
            prefs.dataStore.edit { it[LAST_AT] = Instant.now().toString() }
        }.exceptionOrNull()?.let { it.localizedMessage ?: it.javaClass.simpleName }
    }

    /** Once per local day on app open, when a file is chosen and daily backup is on. */
    suspend fun maybeAutoBackup(context: Context, prefs: PreferencesStore, json: suspend () -> String) {
        if (uri(prefs).first() == null || !auto(prefs).first()) return
        val today = LocalDate.now(ZoneId.systemDefault()).toString()
        if (prefs.dataStore.data.first()[AUTO_DAY] == today) return
        prefs.dataStore.edit { it[AUTO_DAY] = today }
        backupNow(context, prefs, json)
    }
}
