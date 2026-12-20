package com.example.filemanager.preview

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import java.io.File
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction

/** 外挂字幕处理：同目录自动匹配、手动导入、GBK/UTF-16 自动转 UTF-8。 */
object SubtitleUtil {
    val SUB_EXT = setOf("srt", "ass", "ssa", "vtt", "sub")

    fun extOf(name: String): String =
        if (name.contains(".")) name.substringAfterLast('.').lowercase() else ""

    /** 同目录字幕文件，名字与视频完全一致的排最前。 */
    fun findSubtitleFiles(video: File): List<File> {
        val dir = video.parentFile ?: return emptyList()
        val base = video.nameWithoutExtension
        return try {
            dir.listFiles()
                ?.filter { it.isFile && extOf(it.name) in SUB_EXT }
                ?.sortedWith(compareBy({ if (it.nameWithoutExtension == base) 0 else 1 }, { it.name.lowercase() }))
                ?: emptyList()
        } catch (_: Throwable) {
            emptyList()
        }
    }

    fun mimeFor(file: File): String = when (extOf(file.name)) {
        "vtt" -> "text/vtt"
        "ass", "ssa" -> "text/x-ssa"
        else -> "application/x-subrip"
    }

    /** 把字幕整理成播放器可解析的 UTF-8 文件：本身是 UTF-8 且无 BOM 的本地文件直接用原文件，否则转码写到缓存目录。 */
    fun prepare(context: Context, source: File): File? {
        return try {
            normalize(context, source.readBytes(), source.name, source)
        } catch (_: Throwable) {
            null
        }
    }

    /** 通过系统文件选择器选进来的字幕（content://）先读进缓存再规范化。 */
    fun importFromUri(context: Context, uri: Uri): File? {
        return try {
            val name = queryDisplayName(context, uri) ?: "subtitle_${System.currentTimeMillis()}.srt"
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
            normalize(context, bytes, name, null)
        } catch (_: Throwable) {
            null
        }
    }

    private fun normalize(context: Context, raw: ByteArray, name: String, original: File?): File? {
        if (raw.isEmpty()) return null
        val hasBom = (raw.size >= 3 && raw[0] == 0xEF.toByte() && raw[1] == 0xBB.toByte() && raw[2] == 0xBF.toByte()) ||
            (raw.size >= 2 && ((raw[0] == 0xFF.toByte() && raw[1] == 0xFE.toByte()) || (raw[0] == 0xFE.toByte() && raw[1] == 0xFF.toByte())))
        if (original != null && !hasBom && isUtf8(raw)) return original
        val text = decodeText(raw) ?: return null
        val dir = File(context.cacheDir, "subtitles").apply { runCatching { mkdirs() } }
        val ext = extOf(name).ifEmpty { "srt" }
        val base = name.substringBeforeLast('.', name)
            .replace(Regex("[^a-zA-Z0-9_\\-\\u4e00-\\u9fa5]"), "_")
            .take(40)
        val out = File(dir, "${base}_${Integer.toHexString(name.hashCode() xor raw.size)}.$ext")
        out.writeText(text, Charsets.UTF_8)
        return out
    }

    private fun isUtf8(raw: ByteArray): Boolean {
        return try {
            Charsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT)
                .decode(ByteBuffer.wrap(raw))
            true
        } catch (_: CharacterCodingException) {
            false
        }
    }

    private fun decodeText(raw: ByteArray): String? {
        if (raw.size >= 3 && raw[0] == 0xEF.toByte() && raw[1] == 0xBB.toByte() && raw[2] == 0xBF.toByte()) {
            return String(raw, 3, raw.size - 3, Charsets.UTF_8)
        }
        if (raw.size >= 2 && raw[0] == 0xFF.toByte() && raw[1] == 0xFE.toByte()) {
            return String(raw, 2, raw.size - 2, Charsets.UTF_16LE)
        }
        if (raw.size >= 2 && raw[0] == 0xFE.toByte() && raw[1] == 0xFF.toByte()) {
            return String(raw, 2, raw.size - 2, Charsets.UTF_16BE)
        }
        if (isUtf8(raw)) return String(raw, Charsets.UTF_8)
        return try {
            String(raw, Charset.forName("GBK"))
        } catch (_: Throwable) {
            String(raw, Charsets.UTF_8)
        }
    }

    private fun queryDisplayName(context: Context, uri: Uri): String? {
        return try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) c.getString(0) else null
            } ?: uri.lastPathSegment?.substringAfterLast('/')
        } catch (_: Throwable) {
            uri.lastPathSegment?.substringAfterLast('/')
        }
    }
}
