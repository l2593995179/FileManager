package com.example.filemanager.preview

import java.io.File
import java.util.zip.ZipFile

/** 纯 Java 的 Office OpenXML 文本提取（docx / xlsx / pptx），不依赖第三方库。 */
object DocumentText {

    fun extract(file: File): String {
        return try {
            when (file.extension.lowercase()) {
                "docx" -> extractDocx(file)
                "xlsx" -> extractXlsx(file)
                "pptx" -> extractPptx(file)
                else -> "不支持的格式"
            }
        } catch (e: Exception) {
            "解析失败：${e.message ?: e.javaClass.simpleName}"
        }
    }

    private fun extractDocx(file: File): String {
        val sb = StringBuilder()
        ZipFile(file).use { zip ->
            val entry = zip.getEntry("word/document.xml") ?: return "无效的 docx 文件"
            val xml = zip.getInputStream(entry).bufferedReader().readText()
            // 段落按 </w:p> 换行，<w:t> 内为文本
            val paragraphs = Regex("<w:p[ >].*?</w:p>", RegexOption.DOT_MATCHES_ALL).findAll(xml)
            paragraphs.forEach { m ->
                val texts = Regex("<w:t[^>]*>(.*?)</w:t>", RegexOption.DOT_MATCHES_ALL).findAll(m.value).map { it.groupValues[1] }.toList()
                sb.append(texts.joinToString("")).append("\n")
            }
            if (sb.isBlank()) sb.append(stripAllTags(xml))
        }
        return sb.toString().take(20000)
    }

    private fun extractXlsx(file: File): String {
        val sb = StringBuilder()
        ZipFile(file).use { zip ->
            val shared = mutableListOf<String>()
            zip.getEntry("xl/sharedStrings.xml")?.let { e ->
                val xml = zip.getInputStream(e).bufferedReader().readText()
                Regex("<si>(.*?)</si>", RegexOption.DOT_MATCHES_ALL).findAll(xml).forEach { si ->
                    val text = Regex("<t[^>]*>(.*?)</t>", RegexOption.DOT_MATCHES_ALL).findAll(si.groupValues[1]).joinToString("") { it.groupValues[1] }
                    shared.add(text)
                }
            }
            val sheets = zip.entries().asSequence().filter { it.name.startsWith("xl/worksheets/sheet") && it.name.endsWith(".xml") }.sortedBy { it.name }
            sheets.forEach { e ->
                val xml = zip.getInputStream(e).bufferedReader().readText()
                sb.append("【${e.name.substringAfterLast('/')}】\n")
                Regex("<row[^>]*>(.*?)</row>", RegexOption.DOT_MATCHES_ALL).findAll(xml).forEach { row ->
                    val cells = Regex("<c[^>]*?(?: t=\"([^\"]*)\")?[^>]*>(.*?)</c>", RegexOption.DOT_MATCHES_ALL).findAll(row.groupValues[1]).map { c ->
                        val type = c.groupValues[1]
                        val v = Regex("<v>(.*?)</v>").find(c.groupValues[2])?.groupValues?.get(1) ?: ""
                        if (type == "s") shared.getOrNull(v.toIntOrNull() ?: -1) ?: v else v
                    }.toList()
                    if (cells.any { it.isNotBlank() }) sb.append(cells.joinToString("\t")).append("\n")
                }
                sb.append("\n")
            }
        }
        return sb.toString().take(20000)
    }

    private fun extractPptx(file: File): String {
        val sb = StringBuilder()
        ZipFile(file).use { zip ->
            val slides = zip.entries().asSequence().filter { it.name.matches(Regex("ppt/slides/slide\\d+\\.xml")) }.sortedBy { it.name }
            slides.forEachIndexed { i, e ->
                val xml = zip.getInputStream(e).bufferedReader().readText()
                val texts = Regex("<a:t>(.*?)</a:t>", RegexOption.DOT_MATCHES_ALL).findAll(xml).map { it.groupValues[1] }.toList()
                sb.append("—— 第 ${i + 1} 页 ——\n").append(texts.joinToString("\n")).append("\n\n")
            }
        }
        return sb.toString().take(20000)
    }

    private fun stripAllTags(xml: String): String =
        xml.replace(Regex("<[^>]+>"), " ").replace(Regex("\\s+"), " ").trim()
}
