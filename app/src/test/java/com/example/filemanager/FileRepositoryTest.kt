package com.example.filemanager

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.filemanager.data.FileItem
import com.example.filemanager.data.FileRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FileRepositoryTest {

    private lateinit var repo: FileRepository
    private lateinit var work: File

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        repo = FileRepository(context)
        work = File(repo.root, "fm_test_${System.currentTimeMillis()}")
        work.mkdirs()
    }

    @Test
    fun createRenameZipExtractFlow() {
        val folder = repo.createFolder(work, "docs")
        assertNotNull(folder)
        val file = repo.createFile(folder!!, "a.txt")
        assertNotNull(file)
        file!!.writeText("hello world")

        assertTrue(repo.rename(file, "b.txt"))
        val renamed = File(folder, "b.txt")
        assertTrue(renamed.exists())

        val zipFile = File(work, "out.zip")
        assertTrue(repo.zip(listOf(renamed), zipFile))
        assertTrue(zipFile.exists() && zipFile.length() > 0)

        val outDir = File(work, "extracted")
        assertTrue(repo.extract(zipFile, outDir))
        val extracted = File(outDir, "b.txt")
        assertTrue(extracted.exists())
        assertEquals("hello world", extracted.readText())
    }

    @Test
    fun recycleDeleteRestorePurgeFlow() {
        val file = File(work, "trash.txt").apply { writeText("x") }
        val item = FileItem.from(file)
        assertTrue(repo.deleteToRecycle(listOf(item)))
        assertFalse(file.exists())
        val recycle = repo.recycleItems()
        assertTrue(recycle.any { it.path.contains("trash.txt") })
        val recycled = recycle.first { it.path.contains("trash.txt") }

        assertTrue(repo.restore(recycled.path))
        assertTrue(file.exists())

        // 再删一次并彻底删除
        assertTrue(repo.deleteToRecycle(listOf(FileItem.from(file))))
        val recycled2 = repo.recycleItems().first { it.path.contains("trash.txt") }
        assertTrue(repo.purge(recycled2.path))
        assertTrue(repo.recycleItems().none { it.path.contains("trash.txt") })
    }

    @Test
    fun vaultMoveAndRestoreFlow() {
        val file = File(work, "secret.txt").apply { writeText("s") }
        assertTrue(repo.moveToVault(listOf(FileItem.from(file))))
        assertFalse(file.exists())
        assertTrue(repo.listVault().any { it.name == "secret.txt" })
        assertTrue(repo.restoreVault("secret.txt", repo.root))
        assertTrue(File(repo.root, "secret.txt").exists())
        File(repo.root, "secret.txt").delete()
    }

    @Test
    fun pasteCopyAndCutFlow() {
        val srcDir = File(work, "src").apply { mkdirs() }
        val dstDir = File(work, "dst").apply { mkdirs() }
        val src = File(srcDir, "p.txt").apply { writeText("paste") }
        assertTrue(repo.paste(listOf(src), dstDir, cut = false))
        assertTrue(src.exists())
        assertTrue(File(dstDir, "p.txt").exists())
        assertEquals("paste", File(dstDir, "p.txt").readText())

        assertTrue(repo.paste(listOf(src), dstDir, cut = true))
        assertFalse(src.exists())
    }

    @Test
    fun md5AndSizeFormat() {
        val file = File(work, "abc.txt").apply { writeText("abc") }
        assertEquals("900150983cd24fb0d6963f7d28e17f72", repo.md5(file))
        assertEquals("1.0 KB", repo.humanSize(1024))
        assertEquals("512 B", repo.humanSize(512))
    }

    @Test
    fun pinHashAndVerify() {
        repo.setPin("1234")
        assertTrue(repo.checkPin("1234"))
        assertFalse(repo.checkPin("0000"))
        assertTrue(repo.vaultPin() != null && repo.vaultPin() != "1234")
    }
}
