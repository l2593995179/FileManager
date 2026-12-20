package com.example.filemanager

import android.content.Context
import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import com.example.filemanager.data.FileItem
import com.example.filemanager.ui.components.ThumbCache
import com.example.filemanager.ui.components.appPackageForDir
import com.example.filemanager.ui.components.loadImageThumb
import com.example.filemanager.ui.components.loadVideoThumb
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ThumbnailsTest {

    private fun dirItem(path: String): FileItem =
        FileItem(file = File(path), isDir = true, size = 0L, lastModified = 0L, ext = "")

    @Test
    fun appDirUnderAndroidDataGetsPackageName() {
        assertEquals("com.tencent.mm", appPackageForDir(dirItem("/storage/emulated/0/Android/data/com.tencent.mm")))
        assertEquals("com.tencent.mm", appPackageForDir(dirItem("/storage/emulated/0/Android/obb/com.tencent.mm")))
        assertEquals("com.foo.bar", appPackageForDir(dirItem("/data/app/com.foo.bar-abc123==")))
    }

    @Test
    fun nonAppDirReturnsNull() {
        assertNull(appPackageForDir(dirItem("/storage/emulated/0/Download/com.tencent.mm")))
        assertNull(appPackageForDir(dirItem("/storage/emulated/0/Android/data/com.tencent.mm/files")))
        assertNull(appPackageForDir(dirItem("/storage/emulated/0/Android/data/not a package")))
        val file = FileItem(file = File("/storage/emulated/0/Android/data/com.tencent.mm"), isDir = false, size = 1L, lastModified = 0L, ext = "txt")
        assertNull(appPackageForDir(file))
    }

    @Test
    fun imageThumbDecodesAndCaches() {
        val file = File.createTempFile("thumb_test", ".png")
        try {
            val bmp = Bitmap.createBitmap(64, 48, Bitmap.Config.ARGB_8888)
            bmp.eraseColor(0xFF00AAFF.toInt())
            file.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            val thumb = loadImageThumb(file)
            assertNotNull(thumb)
            assertTrue(thumb!!.width in 1..224 && thumb.height in 1..224)
            val key = "test:${file.path}"
            ThumbCache.put(key, thumb)
            assertEquals(thumb, ThumbCache.get(key))
        } finally {
            file.delete()
        }
    }

    @Test
    fun invalidVideoReturnsNullWithoutCrash() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val file = File.createTempFile("thumb_bad", ".mp4")
        try {
            file.writeText("not a video")
            assertNull(loadVideoThumb(context, file))
        } finally {
            file.delete()
        }
    }
}
