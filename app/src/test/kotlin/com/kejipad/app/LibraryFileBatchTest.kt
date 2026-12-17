package com.kejipad.app

import com.kejipad.app.storage.LibraryBatchException
import com.kejipad.app.storage.LibraryBatchIssue
import com.kejipad.app.storage.planLibraryBatch
import com.kejipad.app.storage.visibleLibrarySelection
import com.kejipad.app.storage.writeLibraryZip
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.zip.ZipInputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class LibraryFileBatchTest {
    @get:Rule val fixture = TemporaryFolder()

    private fun expect(issue: LibraryBatchIssue, block: () -> Unit) {
        try { block(); fail("Expected $issue") }
        catch (error: LibraryBatchException) { assertEquals(issue, error.issue) }
    }

    @Test fun selectionCannotIncludeHiddenOrRemovedFiles() {
        assertEquals(listOf("shown-2", "shown-1"),
            visibleLibrarySelection(setOf("hidden", "shown-1", "shown-2"), listOf("shown-2", "shown-1", "shown-2")))
        assertEquals(emptyList<String>(), visibleLibrarySelection(setOf("old-folder"), emptyList()))
    }

    @Test fun zipStreamsUniqueFlatEntriesAndDoesNotModifyOriginals() {
        val root = fixture.newFolder("library")
        val a = File(File(root, "term-a").apply { mkdir() }, "Lecture.txt").apply { writeText("第一份虚构文件") }
        val b = File(File(root, "term-b").apply { mkdir() }, "lecture.txt").apply { writeText("第二份虚构文件") }
        val entries = planLibraryBatch(root, listOf(a, a, b))
        val bytes = ByteArrayOutputStream()
        writeLibraryZip(entries, bytes)
        val found = linkedMapOf<String, String>()
        ZipInputStream(ByteArrayInputStream(bytes.toByteArray())).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                assertTrue(!entry.name.contains('/') && !entry.name.contains('\\'))
                found[entry.name] = String(zip.readBytes(), Charsets.UTF_8)
            }
        }
        assertEquals(mapOf("Lecture.txt" to "第一份虚构文件", "lecture (2).txt" to "第二份虚构文件"), found)
        assertEquals("第一份虚构文件", a.readText())
        assertEquals("第二份虚构文件", b.readText())
    }

    @Test fun rejectsTraversalMissingFilesAndOversizedBatchBeforeOpeningOutput() {
        val root = fixture.newFolder("library")
        val peer = fixture.newFolder("library-copy")
        File(peer, "ignore.txt").writeText("outside")
        val outsideByTraversal = File(root, "../library-copy/ignore.txt")
        expect(LibraryBatchIssue.OUTSIDE_LIBRARY) { planLibraryBatch(root, listOf(outsideByTraversal)) }
        expect(LibraryBatchIssue.MISSING) { planLibraryBatch(root, listOf(File(root, "deleted.txt"))) }
        val a = File(root, "a.txt").apply { writeText("1234") }
        val b = File(root, "b.txt").apply { writeText("567") }
        expect(LibraryBatchIssue.TOO_LARGE) { planLibraryBatch(root, listOf(a, b), maxBytes = 6) }
        expect(LibraryBatchIssue.TOO_MANY) { planLibraryBatch(root, listOf(a, b), maxFiles = 1) }
    }

    @Test fun modifiedSourceIsNeverSilentlyArchived() {
        val root = fixture.newFolder("library")
        val source = File(root, "changed.txt").apply { writeText("draft") }
        val planned = planLibraryBatch(root, listOf(source))
        source.appendText(" updated")
        expect(LibraryBatchIssue.MODIFIED) { writeLibraryZip(planned, ByteArrayOutputStream()) }
        assertEquals("draft updated", source.readText())
    }
}
