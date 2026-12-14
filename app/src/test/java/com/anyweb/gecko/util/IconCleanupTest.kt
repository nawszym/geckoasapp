package com.anyweb.gecko.util

import android.content.Context
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class IconCleanupTest {

    private val context: Context
        get() = RuntimeEnvironment.getApplication()

    @Test
    fun deleteIcon_onlyDeletesFilesInsideIconsDir() {
        val iconsDir = File(context.filesDir, "icons").apply { mkdirs() }
        val iconFile = File(iconsDir, "icon-1.png").apply { writeBytes(byteArrayOf(1, 2, 3)) }
        val outsideFile = File(context.filesDir, "keep-me.txt").apply { writeText("important") }

        IconFetcher.deleteIcon(context, iconFile.absolutePath)
        IconFetcher.deleteIcon(context, outsideFile.absolutePath)

        assertFalse(iconFile.exists())
        assertTrue(outsideFile.exists())
    }

    @Test
    fun pruneUnusedIcons_keepsOnlyReferencedFiles() {
        val iconsDir = File(context.filesDir, "icons").apply { mkdirs() }
        val active = File(iconsDir, "active.png").apply { writeBytes(byteArrayOf(1)) }
        val orphan = File(iconsDir, "orphan.png").apply { writeBytes(byteArrayOf(2)) }

        IconFetcher.pruneUnusedIcons(context, setOf(active.absolutePath))

        assertTrue(active.exists())
        assertFalse(orphan.exists())
    }
}
