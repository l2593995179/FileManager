package com.example.filemanager

import com.example.filemanager.preview.DocumentText
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

class DocumentTextTest {

    private fun zipOf(name: String, entries: Map<String, String>): File {
        val f = File.createTempFile("doc_", name)
        ZipOutputStream(FileOutputStream(f)).use { zos ->
            entries.forEach { (path, content) ->
                zos.putNextEntry(ZipEntry(path))
                zos.write(content.toByteArray())
                zos.closeEntry()
            }
        }
        return f
    }

    @Test
    fun extractsDocxParagraphs() {
        val f = zipOf(".docx", mapOf(
            "word/document.xml" to "<w:document><w:body><w:p><w:r><w:t>第一段</w:t></w:r></w:p><w:p><w:r><w:t>Hello</w:t></w:r><w:r><w:t> World</w:t></w:r></w:p></w:body></w:document>"
        ))
        val text = DocumentText.extract(f)
        assertTrue(text.contains("第一段"))
        assertTrue(text.contains("Hello World"))
    }

    @Test
    fun extractsXlsxCells() {
        val f = zipOf(".xlsx", mapOf(
            "xl/sharedStrings.xml" to "<sst><si><t>名称</t></si><si><t>数量</t></si></sst>",
            "xl/worksheets/sheet1.xml" to "<worksheet><sheetData><row><c t=\"s\"><v>0</v></c><c t=\"s\"><v>1</v></c></row><row><c><v>42</v></c></row></sheetData></worksheet>"
        ))
        val text = DocumentText.extract(f)
        assertTrue(text.contains("名称"))
        assertTrue(text.contains("数量"))
        assertTrue(text.contains("42"))
    }

    @Test
    fun extractsPptxSlides() {
        val f = zipOf(".pptx", mapOf(
            "ppt/slides/slide1.xml" to "<p:sld><a:t>标题一</a:t><a:t>内容</a:t></p:sld>"
        ))
        val text = DocumentText.extract(f)
        assertTrue(text.contains("标题一"))
        assertTrue(text.contains("第 1 页"))
    }

    @Test
    fun invalidFileReturnsErrorText() {
        val f = File.createTempFile("bad_", ".docx").apply { writeText("not a zip") }
        val text = DocumentText.extract(f)
        assertTrue(text.contains("解析失败"))
    }
}
