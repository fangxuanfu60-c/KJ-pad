package com.kejipad.app.ai

import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.apache.commons.compress.archivers.tar.TarConstants
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.security.MessageDigest

class OfflineModelArchiveTest {
    @get:Rule val temp = TemporaryFolder()

    private fun archive(vararg files: Pair<String, ByteArray>): File = temp.newFile().also { file ->
        TarArchiveOutputStream(BZip2CompressorOutputStream(file.outputStream())).use { tar ->
            for ((name, data) in files) {
                val entry = TarArchiveEntry(name).apply { size = data.size.toLong() }
                tar.putArchiveEntry(entry)
                tar.write(data)
                tar.closeArchiveEntry()
            }
        }
    }

    private fun checksum(file: File): String =
        MessageDigest.getInstance("SHA-256").digest(file.readBytes()).joinToString("") { "%02x".format(it) }

    @Test fun syntheticSpeechAndPunctuationArchivesVerifyAndExtract() {
        val speech = archive("sense/model.int8.onnx" to byteArrayOf(1, 2), "sense/tokens.txt" to "fixture".toByteArray())
        val punct = archive("punct/model.int8.onnx" to byteArrayOf(3, 4))
        val speechDir = File(temp.root, "speech")
        val punctDir = File(temp.root, "punct")
        OfflineModelArchive.verifyAndExtract(speech, speechDir, checksum(speech))
        OfflineModelArchive.verifyAndExtract(punct, punctDir, checksum(punct))
        assertEquals("fixture", File(speechDir, "sense/tokens.txt").readText())
        assertEquals(3, File(punctDir, "punct/model.int8.onnx").readBytes().first().toInt())
    }

    @Test fun digestFailureIsRejectedBeforeExtractionForEitherArtifact() {
        val a = archive("one/model.int8.onnx" to byteArrayOf(1))
        val b = archive("two/model.int8.onnx" to byteArrayOf(2))
        val first = File(temp.root, "bad-speech")
        val second = File(temp.root, "bad-punct")
        assertTrue(runCatching { OfflineModelArchive.verifyAndExtract(a, first, checksum(b)) }.isFailure)
        assertTrue(runCatching { OfflineModelArchive.verifyAndExtract(b, second, checksum(a)) }.isFailure)
        assertFalse(first.exists())
        assertFalse(second.exists())
    }

    @Test fun traversalLinksAndDuplicateFilesAreRejected() {
        val badPath = archive("../escape.txt" to byteArrayOf(1))
        val duplicates = archive("a.txt" to byteArrayOf(1), "a.txt" to byteArrayOf(2))
        for (flag in listOf(TarConstants.LF_LINK, TarConstants.LF_SYMLINK)) {
            val linked = temp.newFile()
            TarArchiveOutputStream(BZip2CompressorOutputStream(linked.outputStream())).use { tar ->
                val entry = TarArchiveEntry("model.int8.onnx", flag).apply { linkName = "other" }
                tar.putArchiveEntry(entry)
                tar.closeArchiveEntry()
            }
            assertTrue(runCatching {
                OfflineModelArchive.verifyAndExtract(linked, File(temp.root, "linked-$flag"), checksum(linked))
            }.isFailure)
        }
        assertTrue(runCatching { OfflineModelArchive.verifyAndExtract(badPath, File(temp.root, "traversal"), checksum(badPath)) }.isFailure)
        assertTrue(runCatching { OfflineModelArchive.verifyAndExtract(duplicates, File(temp.root, "duplicates"), checksum(duplicates)) }.isFailure)
        assertFalse(File(temp.root, "escape.txt").exists())
    }

    @Test fun repackedSenseVoiceCanInstallOnlyThePinnedWeightAndVocabulary() {
        val model = temp.newFile().apply { writeBytes(byteArrayOf(7, 8, 9)) }
        val tokens = temp.newFile().apply { writeText("test words") }
        val pins = mapOf("model.int8.onnx" to checksum(model), "tokens.txt" to checksum(tokens))
        val mirror = archive("renamed/model.int8.onnx" to model.readBytes(),
            "renamed/tokens.txt" to tokens.readBytes(), "extra.py" to "do not install".toByteArray())
        val dir = File(temp.root, "repacked")
        OfflineModelArchive.verifyAndExtract(mirror, dir, "f".repeat(64), pins)
        assertEquals(setOf("model.int8.onnx", "tokens.txt"), dir.list()!!.toSet())
        assertEquals(pins["model.int8.onnx"], checksum(File(dir, "model.int8.onnx")))
        assertTrue(runCatching {
            OfflineModelArchive.verifyAndExtract(mirror, File(temp.root, "wrong"), "f".repeat(64),
                pins + ("tokens.txt" to "f".repeat(64)))
        }.isFailure)
        val traversal = archive("../escape.txt" to byteArrayOf(1), "renamed/model.int8.onnx" to model.readBytes(),
            "renamed/tokens.txt" to tokens.readBytes())
        assertTrue(runCatching {
            OfflineModelArchive.verifyAndExtract(traversal, File(temp.root, "mirror-traversal"), "f".repeat(64), pins)
        }.isFailure)
        assertFalse(File(temp.root, "escape.txt").exists())
    }

    @Test fun offlineModelDownloadNeverFollowsAnUnexpectedHostOrPlaintext() {
        val official = OfflineModelArchive.checkedUrl(LocalSherpaAsrEngine.DEFAULT_SENSEVOICE_INT8_URL)
        val cdn = OfflineModelArchive.checkedRedirect(official, official, "https://release-assets.githubusercontent.com/example")
        assertEquals("release-assets.githubusercontent.com", cdn.host)
        assertTrue(runCatching { OfflineModelArchive.checkedRedirect(official, cdn, "http://release-assets.githubusercontent.com/example") }.isFailure)
        assertTrue(runCatching { OfflineModelArchive.checkedRedirect(official, official, "https://untrusted.example.invalid/model") }.isFailure)
        val domestic = "http://124.221.70.20/models/sensevoice-int8.tar.bz2"
        assertTrue(runCatching { OfflineModelArchive.checkedUrl(domestic) }.isFailure)
        val domesticPinned = OfflineModelArchive.checkedUrl(domestic, domestic)
        assertTrue(runCatching { OfflineModelArchive.checkedRedirect(domesticPinned, domesticPinned, "/other") }.isFailure)
        val mirror = OfflineModelArchive.checkedUrl("https://mirror.example.invalid/model")
        assertEquals("/same", OfflineModelArchive.checkedRedirect(mirror, mirror, "/same").encodedPath)
        assertTrue(runCatching { OfflineModelArchive.checkedRedirect(mirror, mirror, "https://release-assets.githubusercontent.com/example") }.isFailure)
        assertTrue(runCatching { OfflineModelArchive.checkedUrl("https://fake:fake@mirror.example.invalid/model") }.isFailure)
    }
}
