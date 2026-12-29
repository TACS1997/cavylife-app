package com.cavylife

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.io.InputStream
import java.io.OutputStream
import java.time.LocalDate
import java.util.concurrent.TimeUnit
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** A backup is a zip with data.json and, given [photos] (their folder), the pictures of the notes in notes/. */
fun writeBackup(s: AppState, out: OutputStream, photos: java.io.File? = null) {
    ZipOutputStream(out).use { z ->
        z.putNextEntry(ZipEntry("data.json"))
        z.write(s.toJson().toByteArray())
        z.closeEntry()
        if (photos != null) for (f in s.notes.items.flatMap { it.photos }.distinct().map { java.io.File(photos, it) }.filter { it.isFile }) {
            z.putNextEntry(ZipEntry("notes/" + f.name)); f.inputStream().use { it.copyTo(z) }; z.closeEntry()
        }
    }
}

private val NOTE_PHOTO = Regex("""notes/\d+\.jpg""") // nothing else is written: a name can't lead out of the folder

/** Throws IllegalArgumentException for anything that isn't a CavyLife backup, so nothing gets replaced. */
fun readBackup(input: InputStream, photos: java.io.File? = null): AppState {
    try {
        var s: AppState? = null
        ZipInputStream(input).use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                // A backup always has a profile; an empty or foreign data.json would wipe everything.
                if (e.name == "data.json") { s = parseState(z.readBytes().decodeToString()).takeIf { it.profile != null } ?: break; if (photos == null) return s }
                // data.json comes first, so pictures are only written for a real backup.
                else if (s != null && photos != null && NOTE_PHOTO.matches(e.name)) java.io.File(photos, e.name.substringAfter('/')).outputStream().use { z.copyTo(it) }
            }
        }
        if (s != null) return s
    } catch (e: Exception) {
        throw IllegalArgumentException("not a CavyLife backup", e)
    }
    throw IllegalArgumentException("not a CavyLife backup")
}

private val BACKUP_NAME = Regex("""CavyLife-backup-\d{4}-\d{2}-\d{2}( \(\d+\))?\.zip""")

/** Daily backups beyond the newest [keep] (names sort by date). */
fun filesToDelete(names: List<String>, keep: Int = 14): List<String> =
    names.filter { BACKUP_NAME.matches(it) }.sorted().dropLast(keep)

object Backups {
    fun schedule(ctx: Context, runNow: Boolean = false) {
        val wm = WorkManager.getInstance(ctx)
        // Daily since 1.103; the name stays so UPDATE turns the weekly job of older versions into this one.
        wm.enqueueUniquePeriodicWork("weekly-backup", ExistingPeriodicWorkPolicy.UPDATE,
            PeriodicWorkRequestBuilder<BackupWorker>(1, TimeUnit.DAYS).build())
        if (runNow) wm.enqueue(OneTimeWorkRequestBuilder<BackupWorker>().build())
    }

    /** Write today's backup into the chosen folder and prune old ones. Returns false if the folder is gone. */
    fun writeToFolder(ctx: Context): Boolean {
        val s = App.store.state.value
        if (s.profile == null) return true // an empty app is not a backup: keep the good ones
        val tree = Uri.parse(s.settings.backupTree ?: return false)
        val cr = ctx.contentResolver
        val parent = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val doc = DocumentsContract.createDocument(cr, parent, "application/zip", "CavyLife-backup-${LocalDate.now()}.zip") ?: return false
        cr.openOutputStream(doc)?.use { writeBackup(s, it, noteDir(ctx)) } ?: return false
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        val found = mutableMapOf<String, String>()
        cr.query(children, arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use {
            while (it.moveToNext()) found[it.getString(1)] = it.getString(0)
        }
        for (n in filesToDelete(found.keys.toList())) DocumentsContract.deleteDocument(cr, DocumentsContract.buildDocumentUriUsingTree(tree, found[n]))
        App.store.update { it.copy(settings = it.settings.copy(lastBackupAt = System.currentTimeMillis())) }
        App.store.flush()
        return true
    }
}

class BackupWorker(ctx: Context, p: WorkerParameters) : CoroutineWorker(ctx, p) {
    override suspend fun doWork(): Result =
        try { if (Backups.writeToFolder(applicationContext)) Result.success() else Result.failure() } catch (e: Exception) { Result.retry() }
}
