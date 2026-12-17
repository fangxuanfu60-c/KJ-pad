package com.kejipad.app

import android.content.Intent
import android.net.Uri
import androidx.test.platform.app.InstrumentationRegistry
import com.kejipad.app.storage.libraryBatchShareIntent
import com.kejipad.app.storage.planLibraryBatch
import java.io.File
import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LibraryBatchShareIntentTest {
    @Suppress("DEPRECATION")
    @Test fun chooserOnlyGrantsReadsToExplicitlySelectedUris() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val temp = File(context.cacheDir, "batch_test_" + UUID.randomUUID()).apply { mkdir() }
        try {
            val a = File(temp, "one.txt").apply { writeText("one") }
            File(temp, "unselected.txt").writeText("exclude")
            val b = File(temp, "two.txt").apply { writeText("two") }
            val chooser = libraryBatchShareIntent(context, planLibraryBatch(temp, listOf(a, b)))
            assertEquals(Intent.ACTION_CHOOSER, chooser.action)
            val share = requireNotNull(chooser.getParcelableExtra<Intent>(Intent.EXTRA_INTENT))
            assertEquals(Intent.ACTION_SEND_MULTIPLE, share.action)
            val streams = requireNotNull(share.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM))
            assertEquals(2, streams.size)
            assertEquals(2, share.clipData?.itemCount)
            assertEquals(streams, (0 until 2).map { share.clipData!!.getItemAt(it).uri })
            assertTrue(streams.all { it.authority == "${context.packageName}.fileprovider" })
            assertEquals(Intent.FLAG_GRANT_READ_URI_PERMISSION, share.flags and
                (Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION or
                 Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION or Intent.FLAG_GRANT_PREFIX_URI_PERMISSION))
        } finally { temp.deleteRecursively() }
    }
}
