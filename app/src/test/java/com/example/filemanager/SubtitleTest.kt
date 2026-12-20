package com.example.filemanager

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.filemanager.preview.SubtitleUtil
import com.example.filemanager.ui.formatTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.nio.charset.Charset

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SubtitleTest {

    @Test
    fun findSubtitleFilesPrefersSameBaseName() {
        val dir = File.createTempFile("subdir", "").let { val f = File(it.path + "_d"); it.delete(); f.mkdirs(); f }
        try {
            File(dir, "movie.mp4").writeText("x")
            File(dir, "movie.srt").writeText("1")
            File(dir, "other.ass").writeText("2")
            File(dir, "readme.txt").writeText("3")
            val found = SubtitleUtil.findSubtitleFiles(File(dir, "movie.mp4"))
            assertEquals(listOf("movie.srt", "other.ass"), found.map { it.name })
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test
    fun utf8SubtitleKeepsOriginalFile() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val f = File.createTempFile("sub_utf8", ".srt")
        try {
            f.writeText("1\n00:00:01,000 --> 00:00:02,000\n你好，世界\n", Charsets.UTF_8)
            val out = SubtitleUtil.prepare(context, f)
            assertNotNull(out)
            assertSame(f, out)
        } finally {
            f.delete()
        }
    }

    @Test
    fun gbkSubtitleIsConvertedToUtf8() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val f = File.createTempFile("sub_gbk", ".srt")
        try {
            val text = "1\n00:00:01,000 --> 00:00:02,000\n这是一条GBK编码的中文字幕\n"
            f.writeBytes(text.toByteArray(Charset.forName("GBK")))
            val out = SubtitleUtil.prepare(context, f)
            assertNotNull(out)
            assertFalse(out === f)
            val readBack = out!!.readText(Charsets.UTF_8)
            assertTrue(readBack.contains("这是一条GBK编码的中文字幕"))
        } finally {
            f.delete()
        }
    }

    @Test
    fun mimeTypesByExtension() {
        assertEquals("application/x-subrip", SubtitleUtil.mimeFor(File("a.srt")))
        assertEquals("text/vtt", SubtitleUtil.mimeFor(File("a.VTT")))
        assertEquals("text/x-ssa", SubtitleUtil.mimeFor(File("a.ass")))
        assertEquals("text/x-ssa", SubtitleUtil.mimeFor(File("a.ssa")))
    }

    @Test
    fun formatTimeWorks() {
        assertEquals("00:00", formatTime(0))
        assertEquals("01:05", formatTime(65_000))
        assertEquals("1:01:01", formatTime(3_661_000))
        assertEquals("00:00", formatTime(-5))
    }
}
