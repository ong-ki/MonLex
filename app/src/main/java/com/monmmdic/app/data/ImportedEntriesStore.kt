package com.monmmdic.app.data

import com.monmmdic.app.model.MonEntry
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.nio.ByteBuffer

/**
 * Words the user added, and any imported by earlier versions, in one app-private JSON [file], in the same format as the bundled asset.
 * Callers must serialize access.
 */
internal class ImportedEntriesStore(private val file: File) {

    /** Returns the stored entries, or `null` if the file exists but cannot be read or parsed. */
    fun read(): List<MonEntry>? {
        if (!file.exists()) return emptyList()
        return try {
            val json = Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(file.readBytes()))
            DictionaryRepository.parseEntriesFromJson(json.toString()).map { it.copy(verified = false) }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Atomically replaces the stored entries: a crash leaves either the old or the new file.
     * Pass [keepExisting] when [read] returned `null`: the unreadable file is then moved aside
     * instead of being overwritten.
     *
     * @throws IOException if the entries could not be stored.
     */
    fun write(entries: List<MonEntry>, keepExisting: Boolean = false) {
        val temp = File(file.path + ".tmp")
        try {
            FileOutputStream(temp).use { output ->
                output.write(toJson(entries).toByteArray(Charsets.UTF_8))
                output.fd.sync()
            }
            if (keepExisting) moveAside()
            if (!temp.renameTo(file)) throw IOException("Could not replace ${file.name}")
        } finally {
            temp.delete() // No-op after a successful rename.
        }
    }

    private fun moveAside() {
        val copy = File(file.path + ".unreadable-" + System.currentTimeMillis())
        if (copy.exists() || !file.renameTo(copy)) {
            throw IOException("Could not keep a copy of ${file.name}")
        }
    }

    companion object {
        const val FILE_NAME: String = "imported_entries.json"

        /** Inverse of [DictionaryRepository.parseEntriesFromJson]. User entries are never verified. */
        fun toJson(entries: List<MonEntry>): String {
            val array = JSONArray()
            for (entry in entries) {
                array.put(
                    JSONObject()
                        .put("id", entry.id)
                        .put("monWord", entry.monWord)
                        .put("normalizedKey", entry.normalizedKey)
                        .put("burmeseMeaning", entry.burmeseMeaning)
                        .put("partOfSpeech", entry.partOfSpeech)
                        .put("exampleMon", entry.exampleMon)
                        .put("exampleBurmese", entry.exampleBurmese)
                        .put("category", entry.category)
                        .put("letter", entry.letter)
                        .put("notes", entry.notes)
                        .put("verified", false)
                )
            }
            return array.toString()
        }
    }
}
