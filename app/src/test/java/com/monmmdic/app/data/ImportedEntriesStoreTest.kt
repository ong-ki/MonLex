package com.monmmdic.app.data

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

/** Uses headwords already in the bundled dictionary, or Latin placeholders. */
class ImportedEntriesStoreTest {

    @get:Rule
    val folder = TemporaryFolder()

    private lateinit var file: File
    private lateinit var store: ImportedEntriesStore

    private val entries = listOf(
        NewWord("ဍုၚ်", "မြို့၊ ပြည်", "နာမ်", "ဍုၚ်မန်", "မွန်ပြည်"),
        NewWord("သ္ၚိ", "အိမ်"),
        NewWord("a", "say \"x\" \\ / one", exampleBurmese = "one\ntwo")
    ).map { (CustomEntries.create(it, emptyList()) as AddWordResult.Added).entry }

    @Before
    fun setUp() {
        file = File(folder.root, ImportedEntriesStore.FILE_NAME)
        store = ImportedEntriesStore(file)
    }

    @Test
    fun roundTripKeepsEveryFieldAndOrder() {
        val withNotes = entries.map { it.copy(notes = "note ${it.id}") }
        assertEquals(3, withNotes.size)
        store.write(withNotes)
        assertEquals(withNotes, ImportedEntriesStore(file).read())
        assertEquals(listOf(file), folder.root.listFiles()!!.toList())
    }

    @Test
    fun userEntriesAreNeverVerified() {
        store.write(entries.map { it.copy(verified = true) })
        assertFalse(store.read()!!.any { it.verified })
        file.writeText(file.readText().replace("\"verified\":false", "\"verified\":true"))
        assertFalse(store.read()!!.any { it.verified })
    }

    @Test
    fun missingFileIsEmptyAndStoredWordsAreDuplicates() {
        assertEquals(emptyList<Any>(), store.read())
        store.write(entries)
        for (word in listOf(NewWord("သ္ၚိ", "အိမ်"), NewWord("ဍုင်", "မြို့၊ပြည်"))) {
            assertEquals(AddWordResult.Duplicate, CustomEntries.create(word, store.read()!!))
        }
    }

    @Test
    fun unreadableFileIsReportedAndKeptWhenWriting() {
        val invalid = listOf(
            "[{\"id\":\"csv_1\",\"monW".toByteArray(),
            "[{\"id\":\"csv_1\"}]".toByteArray(),
            byteArrayOf(0x5B, 0xFF.toByte(), 0x5D)
        )
        for (bytes in invalid) {
            folder.root.listFiles()!!.forEach { it.delete() }
            file.writeBytes(bytes)
            assertNull(store.read())
            assertArrayEquals(bytes, file.readBytes())

            store.write(entries, keepExisting = true)
            assertEquals(entries, store.read())
            val copy = folder.root.listFiles()!!.single { it != file }
            assertArrayEquals(bytes, copy.readBytes())
        }
    }

    @Test
    fun failedWriteThrowsAndKeepsStoredEntries() {
        store.write(entries.take(1))
        File(file.path + ".tmp").mkdir() // Makes the temporary file impossible to open.
        assertThrows(IOException::class.java) { store.write(entries) }
        assertEquals(entries.take(1), store.read())
    }
}
