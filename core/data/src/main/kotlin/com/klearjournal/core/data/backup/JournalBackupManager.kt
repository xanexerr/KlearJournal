package com.klearjournal.core.data.backup

import android.content.Context
import android.net.Uri
import com.klearjournal.core.data.local.EntryTagCrossRef
import com.klearjournal.core.data.local.JournalAttachmentEntity
import com.klearjournal.core.data.local.JournalDao
import com.klearjournal.core.data.local.JournalEntryEntity
import com.klearjournal.core.data.local.JournalTagEntity
import com.klearjournal.core.data.local.toDomain
import com.klearjournal.core.data.media.PrivateMediaStore
import com.klearjournal.core.rustbridge.JournalCryptoEngine
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.time.LocalDate
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class JournalBackupManager(
    private val context: Context,
    private val journalDao: JournalDao,
    private val mediaStore: PrivateMediaStore,
    private val cryptoEngine: JournalCryptoEngine,
) {
    suspend fun exportMarkdownZip(outputUri: Uri): Int = withContext(Dispatchers.IO) {
        val entries = journalDao.getAllEntriesSnapshot().map { it.toDomain() }
        val exportedMedia = HashSet<String>()

        context.contentResolver.openOutputStream(outputUri)?.use { out ->
            ZipOutputStream(out).use { zip ->
                for (entry in entries) {
                    val dateStr = LocalDate.ofEpochDay(entry.entryDateEpochDay).toString()
                    val safeTitle = entry.title.ifBlank { "entry_${entry.entryId}" }
                        .replace(Regex("[^a-zA-Z0-9\\u0E00-\\u0E7F _-]"), "_")
                        .take(40)
                    val md = buildString {
                        appendLine("---")
                        appendLine("date: $dateStr")
                        entry.mood?.let { appendLine("mood: ${it.emoji} ${it.label}") }
                        if (entry.tags.isNotEmpty()) {
                            appendLine("tags: [${entry.tags.joinToString(", ") { it.name }}]")
                        }
                        appendLine("---")
                        appendLine()
                        if (entry.title.isNotBlank()) {
                            appendLine("# ${entry.title}")
                            appendLine()
                        }
                        appendLine(entry.body)
                        if (entry.attachments.isNotEmpty()) {
                            appendLine()
                            for (att in entry.attachments) {
                                val fileName = File(att.filePath).name
                                appendLine("![](media/$fileName)")
                            }
                        }
                    }

                    zip.putNextEntry(ZipEntry("entries/${dateStr}_${entry.entryId}_$safeTitle.md"))
                    zip.write(md.toByteArray(Charsets.UTF_8))
                    zip.closeEntry()

                    for (att in entry.attachments) {
                        val file = File(att.filePath)
                        if (file.exists() && exportedMedia.add(file.name)) {
                            zip.putNextEntry(ZipEntry("entries/media/${file.name}"))
                            FileInputStream(file).use { it.copyTo(zip) }
                            zip.closeEntry()
                        }
                    }
                }
            }
        }
        entries.size
    }

    suspend fun exportEncryptedBackup(outputUri: Uri, passphrase: String): Int = withContext(Dispatchers.IO) {
        val entries = journalDao.getAllEntriesSnapshot().map { it.toDomain() }
        val tmpZip = File(context.cacheDir, "kj_plain_${System.currentTimeMillis()}.zip")
        val tmpEnc = File(context.cacheDir, "kj_enc_${System.currentTimeMillis()}.kjbak")

        try {
            val rootJson = JSONObject().apply {
                put("version", 1)
                put("exportedAtMs", System.currentTimeMillis())
                val arr = JSONArray()
                for (entry in entries) {
                    val obj = JSONObject().apply {
                        put("title", entry.title)
                        put("body", entry.body)
                        put("mood", entry.mood?.code ?: JSONObject.NULL)
                        put("entryDateEpochDay", entry.entryDateEpochDay)
                        put("createdAtMs", entry.createdAtMs)
                        put("updatedAtMs", entry.updatedAtMs)
                        put("isPinned", entry.isPinned)
                        put("locationLabel", entry.locationLabel ?: JSONObject.NULL)
                        put("tags", JSONArray(entry.tags.map { it.name }))
                        val attArr = JSONArray()
                        for (att in entry.attachments) {
                            attArr.put(
                                JSONObject().apply {
                                    put("fileName", File(att.filePath).name)
                                    put("sha256", att.sha256)
                                    put("width", att.width)
                                    put("height", att.height)
                                    put("sortOrder", att.sortOrder)
                                },
                            )
                        }
                        put("attachments", attArr)
                    }
                    arr.put(obj)
                }
                put("entries", arr)
            }

            val addedMedia = HashSet<String>()
            ZipOutputStream(FileOutputStream(tmpZip)).use { zip ->
                zip.putNextEntry(ZipEntry("backup.json"))
                zip.write(rootJson.toString(2).toByteArray(Charsets.UTF_8))
                zip.closeEntry()

                for (entry in entries) {
                    for (att in entry.attachments) {
                        val file = File(att.filePath)
                        if (file.exists() && addedMedia.add(file.name)) {
                            zip.putNextEntry(ZipEntry("media/${file.name}"))
                            FileInputStream(file).use { it.copyTo(zip) }
                            zip.closeEntry()
                        }
                    }
                }
            }

            cryptoEngine.encryptBackupFile(tmpZip.absolutePath, tmpEnc.absolutePath, passphrase)

            context.contentResolver.openOutputStream(outputUri)?.use { out ->
                FileInputStream(tmpEnc).use { it.copyTo(out) }
            }
            entries.size
        } finally {
            runCatching { tmpZip.delete() }
            runCatching { tmpEnc.delete() }
        }
    }

    suspend fun restoreEncryptedBackup(inputUri: Uri, passphrase: String): Int = withContext(Dispatchers.IO) {
        val tmpEnc = File(context.cacheDir, "kj_restore_enc_${System.currentTimeMillis()}.kjbak")
        val tmpZip = File(context.cacheDir, "kj_restore_plain_${System.currentTimeMillis()}.zip")

        try {
            context.contentResolver.openInputStream(inputUri)?.use { input ->
                FileOutputStream(tmpEnc).use { input.copyTo(it) }
            } ?: error("Cannot read backup file")

            cryptoEngine.decryptBackupFile(tmpEnc.absolutePath, tmpZip.absolutePath, passphrase)

            var jsonText: String? = null
            ZipInputStream(FileInputStream(tmpZip)).use { zis ->
                var zipEntry = zis.nextEntry
                while (zipEntry != null) {
                    if (zipEntry.name == "backup.json") {
                        jsonText = zis.readBytes().toString(Charsets.UTF_8)
                    } else if (zipEntry.name.startsWith("media/") && !zipEntry.isDirectory) {
                        val fileName = File(zipEntry.name).name
                        val dest = File(mediaStore.mediaDir, fileName)
                        if (!dest.exists()) {
                            FileOutputStream(dest).use { zis.copyTo(it) }
                        }
                    }
                    zis.closeEntry()
                    zipEntry = zis.nextEntry
                }
            }

            val payload = JSONObject(jsonText ?: error("Backup missing backup.json"))
            val entriesArr = payload.getJSONArray("entries")
            var restored = 0

            for (i in 0 until entriesArr.length()) {
                val obj = entriesArr.getJSONObject(i)
                val entryId = journalDao.upsertEntry(
                    JournalEntryEntity(
                        title = obj.optString("title", ""),
                        body = obj.optString("body", ""),
                        mood = obj.optString("mood").takeIf { it.isNotBlank() && it != "null" },
                        entryDateEpochDay = obj.getLong("entryDateEpochDay"),
                        createdAtMs = obj.optLong("createdAtMs", System.currentTimeMillis()),
                        updatedAtMs = obj.optLong("updatedAtMs", System.currentTimeMillis()),
                        isPinned = obj.optBoolean("isPinned", false),
                        locationLabel = obj.optString("locationLabel").takeIf { it.isNotBlank() && it != "null" },
                    ),
                )

                val tagsArr = obj.optJSONArray("tags")
                if (tagsArr != null) {
                    val refs = mutableListOf<EntryTagCrossRef>()
                    for (t in 0 until tagsArr.length()) {
                        val tagName = tagsArr.getString(t).trim()
                        if (tagName.isEmpty()) continue
                        val existing = journalDao.findTagByName(tagName)
                        val tagId = existing?.tagId ?: journalDao.insertTag(JournalTagEntity(name = tagName))
                        refs.add(EntryTagCrossRef(entryId = entryId, tagId = tagId))
                    }
                    if (refs.isNotEmpty()) journalDao.insertEntryTags(refs)
                }

                val attArr = obj.optJSONArray("attachments")
                if (attArr != null) {
                    val atts = mutableListOf<JournalAttachmentEntity>()
                    for (a in 0 until attArr.length()) {
                        val attObj = attArr.getJSONObject(a)
                        val fileName = attObj.getString("fileName")
                        val file = File(mediaStore.mediaDir, fileName)
                        if (file.exists()) {
                            atts.add(
                                JournalAttachmentEntity(
                                    entryId = entryId,
                                    filePath = file.absolutePath,
                                    sha256 = attObj.optString("sha256", ""),
                                    width = attObj.optInt("width", 0),
                                    height = attObj.optInt("height", 0),
                                    sortOrder = attObj.optInt("sortOrder", a),
                                ),
                            )
                        }
                    }
                    if (atts.isNotEmpty()) journalDao.insertAttachments(atts)
                }
                restored++
            }
            restored
        } finally {
            runCatching { tmpEnc.delete() }
            runCatching { tmpZip.delete() }
        }
    }
}
