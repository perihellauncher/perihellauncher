// SPDX-License-Identifier: GPL-3.0-or-later
package io.github.perihellauncher.data

import android.app.job.JobInfo
import android.app.job.JobScheduler
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/** How often Perihel saves a backup by itself. */
enum class BackupEvery(val days: Int) { OFF(0), DAILY(1), WEEKLY(7) }

/**
 * The automatic backup: where it goes ([target], a folder or one file the user picked), how
 * often, how many are kept in a folder, and how the last one went.
 */
data class AutoBackupConfig(
    val every: BackupEvery = BackupEvery.OFF,
    val target: Uri? = null,
    val folder: Boolean = true,
    val keep: Int = AutoBackup.DEFAULT_KEEP,
    val lastTime: Long = 0L,
    val lastError: BackupError? = null,
    val lastHash: String? = null,
)

/** Why the last automatic backup failed. */
enum class BackupError { MISSING, ACCESS, OTHER }

/** One backup file in the chosen folder. */
data class BackupFile(val name: String, val uri: Uri, val modified: Long)

// Kept apart from the stores in a backup: the picked folder only means something on this phone.
private val Context.autoBackupDataStore by preferencesDataStore(name = "autobackup")

/**
 * Writes a fresh backup to the place the user picked once, every day or week, through Android's
 * job scheduler (at night, when the phone rests). Only when something changed since the last
 * one; a folder keeps the last few. Needs no internet.
 */
object AutoBackup {
    const val DEFAULT_KEEP = 5
    const val MAX_KEEP = 10
    private const val JOB_ID = 6_500
    private const val AUTO_PREFIX = "perihel-backup-auto-"
    private const val MIME = "application/json"
    private val stamp = DateTimeFormatter.ofPattern("yyyy-MM-dd-HHmmss")

    private val everyKey = stringPreferencesKey("every")
    private val targetKey = stringPreferencesKey("target")
    private val folderKey = booleanPreferencesKey("folder")
    private val keepKey = intPreferencesKey("keep")
    private val lastTimeKey = longPreferencesKey("last_time")
    private val lastErrorKey = stringPreferencesKey("last_error")
    private val lastHashKey = stringPreferencesKey("last_hash")

    fun config(context: Context): Flow<AutoBackupConfig> = context.autoBackupDataStore.data.map { p ->
        AutoBackupConfig(
            every = BackupEvery.entries.firstOrNull { it.name == p[everyKey] } ?: BackupEvery.OFF,
            target = p[targetKey]?.let(Uri::parse),
            folder = p[folderKey] ?: true,
            keep = (p[keepKey] ?: DEFAULT_KEEP).coerceIn(1, MAX_KEEP),
            lastTime = p[lastTimeKey] ?: 0L,
            lastError = p[lastErrorKey]?.let { v -> BackupError.entries.firstOrNull { it.name == v } ?: BackupError.OTHER },
            lastHash = p[lastHashKey],
        )
    }.distinctUntilChanged()

    suspend fun setEvery(context: Context, every: BackupEvery) {
        context.autoBackupDataStore.edit { it[everyKey] = every.name }
        schedule(context, every)
    }

    suspend fun setKeep(context: Context, keep: Int) {
        context.autoBackupDataStore.edit { it[keepKey] = keep.coerceIn(1, MAX_KEEP) }
    }

    /** A folder ([folder]) or one file the user picked; Perihel keeps the right to write there. */
    suspend fun setTarget(context: Context, uri: Uri, folder: Boolean) {
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        val old = config(context).first().target
        runCatching { context.contentResolver.takePersistableUriPermission(uri, flags) }
        if (old != null && old != uri) runCatching { context.contentResolver.releasePersistableUriPermission(old, flags) }
        context.autoBackupDataStore.edit {
            it[targetKey] = uri.toString()
            it[folderKey] = folder
            // A new place gets a backup the next time, even when nothing changed.
            it.remove(lastHashKey)
            it.remove(lastErrorKey)
        }
    }

    /** The job is there when it should be, after an update or a restore. */
    suspend fun ensureScheduled(context: Context) {
        val every = config(context).first().every
        val pending = context.getSystemService(JobScheduler::class.java).getPendingJob(JOB_ID)
        if ((every == BackupEvery.OFF) != (pending == null)) schedule(context, every)
    }

    private fun schedule(context: Context, every: BackupEvery) {
        val scheduler = context.getSystemService(JobScheduler::class.java)
        if (every == BackupEvery.OFF) {
            scheduler.cancel(JOB_ID)
            return
        }
        val period = every.days * DAY_MS
        val job = JobInfo.Builder(JOB_ID, ComponentName(context, AutoBackupJob::class.java))
            .setPeriodic(period, minOf(period / 2, FLEX_MS))
            .setRequiresDeviceIdle(true)
            .setRequiresBatteryNotLow(true)
            .setPersisted(true)
            .build()
        scheduler.schedule(job)
    }

    /**
     * Saves a backup now. Without [force] nothing is written when the setup did not change since
     * the last backup. Returns false when it failed; the reason is kept for the settings.
     */
    suspend fun run(context: Context, force: Boolean): Boolean = withContext(Dispatchers.IO) {
        val config = config(context).first()
        val target = config.target ?: return@withContext false
        val text = Backup.snapshot(context)
        val hash = sha256(text)
        if (!force && hash == config.lastHash && config.lastError == null) return@withContext true
        val result = runCatching {
            if (config.folder) writeToFolder(context, target, text, config.keep) else Backup.write(context, target, text)
        }
        context.autoBackupDataStore.edit {
            it[lastTimeKey] = System.currentTimeMillis()
            val error = result.exceptionOrNull()
            if (error == null) {
                it[lastHashKey] = hash
                it.remove(lastErrorKey)
            } else {
                it[lastErrorKey] = errorKind(error).name
            }
        }
        result.isSuccess
    }

    private fun writeToFolder(context: Context, tree: Uri, text: String, keep: Int) {
        val resolver = context.contentResolver
        val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val name = AUTO_PREFIX + LocalDateTime.now().format(stamp) + ".json"
        val file = DocumentsContract.createDocument(resolver, parent, MIME, name) ?: error("Cannot make a file in the folder")
        Backup.write(context, file, text)
        // Only the automatic backups count; one made by hand in the same folder stays.
        list(context, tree).filter { it.name.startsWith(AUTO_PREFIX) }
            .sortedWith(compareByDescending<BackupFile> { it.modified }.thenByDescending { it.name })
            .drop(keep)
            .forEach { runCatching { DocumentsContract.deleteDocument(resolver, it.uri) } }
    }

    /** The Perihel backups in the folder [tree], newest first. */
    fun list(context: Context, tree: Uri): List<BackupFile> {
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val columns = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
        )
        val files = mutableListOf<BackupFile>()
        context.contentResolver.query(children, columns, null, null, null)?.use { cursor ->
            while (cursor.moveToNext()) {
                val name = cursor.getString(1) ?: continue
                if (!name.startsWith("perihel-backup") || !name.endsWith(".json")) continue
                files += BackupFile(name, DocumentsContract.buildDocumentUriUsingTree(tree, cursor.getString(0)), cursor.getLong(2))
            }
        }
        return files.sortedByDescending { it.modified }
    }

    /** A name to show for the picked folder or file. */
    fun targetName(context: Context, uri: Uri, folder: Boolean): String {
        if (folder) {
            val id = runCatching { DocumentsContract.getTreeDocumentId(uri) }.getOrNull() ?: return uri.toString()
            return id.substringAfterLast(':').ifEmpty { id }.substringAfterLast('/').ifEmpty { id }
        }
        return runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            }
        }.getOrNull() ?: uri.lastPathSegment ?: uri.toString()
    }

    /** Why a backup failed, in words the settings can show. */
    private fun errorKind(error: Throwable): BackupError = when {
        error is SecurityException -> BackupError.ACCESS
        error is java.io.FileNotFoundException -> BackupError.MISSING
        error.message?.contains("Missing file", ignoreCase = true) == true -> BackupError.MISSING
        error is IllegalArgumentException -> BackupError.MISSING
        else -> BackupError.OTHER
    }

    private fun sha256(text: String): String =
        MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }

    private const val DAY_MS = 24L * 60 * 60 * 1000
    private const val FLEX_MS = 12L * 60 * 60 * 1000
}
