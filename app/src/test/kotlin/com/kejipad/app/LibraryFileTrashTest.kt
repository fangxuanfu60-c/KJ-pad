package com.kejipad.app

import com.kejipad.app.storage.LIBRARY_TRASH_FOLDER
import com.kejipad.app.storage.LibraryBatchException
import com.kejipad.app.storage.LibraryBatchIssue
import com.kejipad.app.storage.LibraryFileTrash
import com.kejipad.app.storage.LibraryTrashStatus
import com.kejipad.app.storage.planLibraryBatch
import java.io.DataOutputStream
import java.io.File
import java.util.UUID
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class LibraryFileTrashTest {
    @get:Rule val temp = TemporaryFolder()

    private fun sample(root: File, course: String, name: String, text: String) =
        File(File(root, "SyntheticTerm/$course").apply { mkdirs() }, name).apply { writeText(text) }

    @Test fun twoSameNamesRestoreToExactOriginalLocationsAfterReopen() {
        val root = temp.newFolder("library")
        val a = sample(root, "CourseA", "lecture.txt", "one")
        val b = sample(root, "CourseB", "lecture.txt", "two")
        assertEquals(listOf(LibraryTrashStatus.MOVED, LibraryTrashStatus.MOVED),
            LibraryFileTrash(root).move(listOf(a, b)).map { it.status })
        assertFalse(a.exists())
        assertFalse(b.exists())
        val afterReopen = LibraryFileTrash(root, preferHardLink = false)
        val content = afterReopen.contents()
        assertEquals(0, content.unreadable)
        assertEquals(setOf("SyntheticTerm/CourseA/lecture.txt", "SyntheticTerm/CourseB/lecture.txt"),
            content.items.map { it.original }.toSet())
        assertNotEquals(content.items[0].id, content.items[1].id)
        for (entry in content.items) assertEquals(LibraryTrashStatus.RESTORED, afterReopen.restore(entry.id).status)
        assertEquals("one", a.readText())
        assertEquals("two", b.readText())
        assertTrue(afterReopen.contents().items.isEmpty())
    }

    @Test fun protectedActiveFilesAndOutsidePathsAreNeverTouched() {
        val root = temp.newFolder("library")
        val protected = sample(root, "CourseA", "recording.m4a", "protected")
        val active = sample(root, "CourseA", "attachment.txt", "active")
        val outside = File(temp.newFolder("other"), "outside.txt").apply { writeText("outside") }
        val trash = LibraryFileTrash(root)
        assertEquals(listOf(LibraryTrashStatus.PROTECTED, LibraryTrashStatus.OUTSIDE),
            trash.move(listOf(protected, outside), setOf(protected.canonicalFile)).map { it.status })
        assertEquals(LibraryTrashStatus.PROTECTED, trash.move(listOf(active), blocked = { true }).single().status)
        assertEquals(listOf("protected", "active", "outside"), listOf(protected, active, outside).map(File::readText))
        assertTrue(trash.contents().items.isEmpty())
    }

    @Test fun restoreConflictKeepsBothAndTrashPayloadCannotBeSharedOrZipped() {
        val root = temp.newFolder("library")
        val original = sample(root, "CourseA", "lecture.txt", "archived")
        val trash = LibraryFileTrash(root)
        assertEquals(LibraryTrashStatus.MOVED, trash.move(listOf(original)).single().status)
        val entry = trash.contents().items.single()
        val payload = File(root, "$LIBRARY_TRASH_FOLDER/${entry.id}/payload")
        assertEquals(LibraryTrashStatus.OUTSIDE, trash.move(listOf(payload)).single().status)
        val rejected = runCatching { planLibraryBatch(root, listOf(payload)) }.exceptionOrNull()
        assertEquals(LibraryBatchIssue.OUTSIDE_LIBRARY, (rejected as LibraryBatchException).issue)
        original.writeText("new file")
        assertEquals(LibraryTrashStatus.CONFLICT, trash.restore(entry.id).status)
        assertEquals(LibraryTrashStatus.CONFLICT, LibraryFileTrash(root, preferHardLink = false).restore(entry.id).status)
        assertEquals("new file", original.readText())
        assertEquals("archived", payload.readText())
    }

    @Test fun tamperedMetadataCannotRestoreOutsideAndPartialTransactionsDoNotAppear() {
        val root = temp.newFolder("library")
        val trashDir = File(root, LIBRARY_TRASH_FOLDER).apply { mkdir() }
        val forged = File(trashDir, UUID.randomUUID().toString()).apply { mkdir() }
        val payload = File(forged, "payload").apply { writeText("retained") }
        DataOutputStream(File(forged, "entry").outputStream()).use {
            it.writeInt(1)
            it.writeUTF("../outside/file.txt")
            it.writeLong(1000)
            it.writeLong(payload.length())
        }
        File(trashDir, UUID.randomUUID().toString()).apply { mkdir() }.resolve("entry").writeText("metadata only")
        val trash = LibraryFileTrash(root)
        assertEquals(1, trash.contents().unreadable)
        assertTrue(trash.contents().items.isEmpty())
        assertEquals(LibraryTrashStatus.MISSING, trash.restore(forged.name).status)
        assertEquals("retained", payload.readText())
        assertFalse(File(root.parentFile, "outside/file.txt").exists())
    }
}
