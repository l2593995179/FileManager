package com.example.filemanager.data

import android.content.Context
import android.os.Environment
import android.os.StatFs
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

class FileRepository(private val context: Context) {

    private val prefs = context.getSharedPreferences("fm_prefs", Context.MODE_PRIVATE)
    val root: File = Environment.getExternalStorageDirectory()
    val recycleDir = File(root, ".fm_recycle")
    val vaultDir = File(root, ".fm_vault")

    companion object {
        val IMAGE_EXT = setOf("jpg", "jpeg", "png", "gif", "bmp", "webp", "heic", "heif", "avif", "svg", "ico", "apng")
        val VIDEO_EXT = setOf("mp4", "mkv", "avi", "mov", "wmv", "flv", "webm", "m4v", "3gp", "ts")
        val AUDIO_EXT = setOf("mp3", "wav", "flac", "aac", "ogg", "m4a", "wma", "opus", "amr")
        val DOC_EXT = setOf("pdf", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt", "md", "html", "htm", "csv", "rtf", "epub", "json", "xml", "apk")
        val ARCHIVE_EXT = setOf("zip", "rar", "7z", "tar", "gz", "bz2")
        private val dateFormat: ThreadLocal<SimpleDateFormat> = ThreadLocal.withInitial { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()) }
    }

    // ---------- listing ----------

    fun listDir(dir: File): List<FileItem> {
        val files = dir.listFiles() ?: return emptyList()
        return files
            .filter { it.path != recycleDir.path && it.path != vaultDir.path }
            .map { FileItem.from(it, favorites().contains(it.path)) }
    }

    fun listCategory(extSet: Set<String>): List<FileItem> {
        val result = mutableListOf<FileItem>()
        val scanDirs = listOf(
            File(root, "Pictures"), File(root, "DCIM"), File(root, "Movies"),
            File(root, "Music"), File(root, "Download"), File(root, "Documents")
        )
        val seen = HashSet<String>()
        scanDirs.forEach { d ->
            try {
                if (!d.exists() || d.isFile) return@forEach
                d.walkTopDown().maxDepth(5).forEach { f ->
                    val ext = if (f.name.contains(".")) f.name.substringAfterLast('.').lowercase() else ""
                    if (f.isFile && extSet.contains(ext) && seen.add(f.path)) {
                        result.add(FileItem.from(f))
                    }
                }
            } catch (_: Throwable) {}
        }
        return result.sortedByDescending { it.lastModified }
    }

    // ---------- favorites & recent ----------

    fun favorites(): Set<String> = prefs.getStringSet("favorites", emptySet()) ?: emptySet()

    fun toggleFavorite(path: String) {
        val set = HashSet(favorites())
        if (!set.add(path)) set.remove(path)
        prefs.edit().putStringSet("favorites", set).apply()
    }

    fun isFavorite(path: String) = favorites().contains(path)

    fun recent(): List<String> {
        val arr = JSONArray(prefs.getString("recent", "[]"))
        return (0 until arr.length()).map { arr.getString(it) }
    }

    fun addRecent(path: String) {
        val list = recent().filter { it != path }.toMutableList()
        list.add(0, path)
        while (list.size > 50) list.removeAt(list.size - 1)
        val arr = JSONArray()
        list.forEach { arr.put(it) }
        prefs.edit().putString("recent", arr.toString()).apply()
    }

    fun clearRecent() = prefs.edit().remove("recent").apply()

    // ---------- create / rename ----------

    fun createFolder(parent: File, name: String): File? {
        val dir = File(parent, name)
        return if (dir.mkdir()) dir else null
    }

    fun createFile(parent: File, name: String): File? {
        val f = File(parent, name)
        return try { if (f.createNewFile()) f else null } catch (_: Exception) { null }
    }

    fun rename(src: File, newName: String): Boolean {
        val dst = File(src.parentFile, newName)
        return try { src.renameTo(dst) } catch (_: Exception) { false }
    }

    // ---------- recycle bin ----------

    private data class RecycleEntry(val path: String, val parent: String, val deletedAt: Long)

    private fun recycleEntries(): MutableList<RecycleEntry> {
        val arr = JSONArray(prefs.getString("recycle", "[]"))
        val list = mutableListOf<RecycleEntry>()
        for (i in 0 until arr.length()) {
            val o = arr.getJSONObject(i)
            list.add(RecycleEntry(o.getString("path"), o.getString("parent"), o.getLong("deletedAt")))
        }
        return list
    }

    private fun saveRecycle(list: List<RecycleEntry>) {
        val arr = JSONArray()
        list.forEach { e ->
            arr.put(JSONObject().put("path", e.path).put("parent", e.parent).put("deletedAt", e.deletedAt))
        }
        prefs.edit().putString("recycle", arr.toString()).apply()
    }

    fun deleteToRecycle(items: List<FileItem>): Boolean {
        recycleDir.mkdirs()
        val list = recycleEntries()
        var ok = true
        items.forEach { item ->
            val stamp = System.currentTimeMillis().toString()
            val dst = File(recycleDir, "${stamp}_${item.name}")
            try {
                val moved = item.file.renameTo(dst)
                if (moved) list.add(RecycleEntry(dst.path, item.file.parent ?: root.path, System.currentTimeMillis()))
                else ok = false
            } catch (_: Exception) { ok = false }
        }
        saveRecycle(list)
        return ok
    }

    fun recycleItems(): List<FileItem> {
        return recycleEntries().mapNotNull { e ->
            val f = File(e.path)
            if (f.exists()) FileItem.from(f) else null
        }
    }

    fun restore(path: String): Boolean {
        val list = recycleEntries()
        val entry = list.firstOrNull { it.path == path } ?: return false
        val src = File(path)
        val dst = File(entry.parent, src.name.substringAfter("_", src.name))
        val moved = try { src.renameTo(dst) } catch (_: Exception) { false }
        if (moved) {
            list.remove(entry); saveRecycle(list)
        }
        return moved
    }

    fun purge(path: String): Boolean {
        val f = File(path)
        val ok = try { f.deleteRecursively() } catch (_: Exception) { false }
        if (ok) {
            val list = recycleEntries().filter { it.path != path }; saveRecycle(list)
        }
        return ok
    }

    fun emptyRecycle() {
        recycleDir.listFiles()?.forEach { it.deleteRecursively() }
        saveRecycle(emptyList())
    }

    // ---------- paste ----------

    fun paste(srcs: List<File>, target: File, cut: Boolean, overwrite: Boolean = false): Boolean {
        var ok = true
        srcs.forEach { src ->
            val dst = File(target, src.name)
            val finalDst = when {
                dst.exists() && overwrite -> {
                    try { dst.deleteRecursively() } catch (_: Exception) {}
                    dst
                }
                dst.exists() -> File(target, "${src.nameWithoutExt()}_${System.currentTimeMillis()}${src.extWithDot()}")
                else -> dst
            }
            try {
                if (cut) {
                    if (!src.renameTo(finalDst)) ok = false
                } else {
                    if (src.isDirectory) copyDir(src, finalDst) else copyFile(src, finalDst)
                }
            } catch (_: Exception) { ok = false }
        }
        return ok
    }

    /** 粘贴前检查目标目录里会同名冲突的项目。 */
    fun pasteConflicts(srcs: List<File>, target: File): List<String> =
        srcs.filter { File(target, it.name).exists() }.map { it.name }

    /** 估算一组文件/目录总大小（用于存储空间检查）。 */
    fun totalSizeOf(files: List<File>): Long {
        var sum = 0L
        files.forEach { f ->
            try {
                if (f.isDirectory) sum += dirSize(f) else sum += f.length()
            } catch (_: Throwable) {}
        }
        return sum
    }

    private fun copyFile(src: File, dst: File) {
        FileInputStream(src).use { input -> FileOutputStream(dst).use { output -> input.copyTo(output) } }
    }

    private fun copyDir(src: File, dst: File) {
        dst.mkdirs()
        src.listFiles()?.forEach { child ->
            if (child.isDirectory) copyDir(child, File(dst, child.name)) else copyFile(child, File(dst, child.name))
        }
    }

    // ---------- archive ----------

    fun zip(srcs: List<File>, targetZip: File): Boolean {
        return try {
            ZipOutputStream(FileOutputStream(targetZip)).use { zos ->
                srcs.forEach { src -> addZipEntry(zos, src, src.name) }
            }
            true
        } catch (_: Exception) { false }
    }

    private fun addZipEntry(zos: ZipOutputStream, file: File, base: String) {
        if (file.isDirectory) {
            zos.putNextEntry(ZipEntry("$base/"))
            zos.closeEntry()
            file.listFiles()?.forEach { addZipEntry(zos, it, "$base/${it.name}") }
        } else {
            zos.putNextEntry(ZipEntry(base))
            FileInputStream(file).use { it.copyTo(zos) }
            zos.closeEntry()
        }
    }

    fun extract(zip: File, targetDir: File): Boolean {
        return try {
            ZipFile(zip).use { zf ->
                targetDir.mkdirs()
                zf.entries().iterator().forEach { entry ->
                    val dst = File(targetDir, entry.name)
                    if (entry.isDirectory) { dst.mkdirs(); return@forEach }
                    dst.parentFile?.mkdirs()
                    zf.getInputStream(entry).use { input -> FileOutputStream(dst).use { output -> input.copyTo(output) } }
                }
            }
            true
        } catch (_: Exception) { false }
    }

    // ---------- vault ----------

    fun vaultPin(): String? = prefs.getString("vault_pin", null)

    fun setPin(pin: String) = prefs.edit().putString("vault_pin", sha256(pin)).apply()

    fun checkPin(pin: String) = vaultPin() == sha256(pin)

    fun moveToVault(items: List<FileItem>): Boolean {
        vaultDir.mkdirs()
        var ok = true
        items.forEach { item ->
            val dst = File(vaultDir, item.name)
            val moved = try { item.file.renameTo(dst) } catch (_: Exception) { false }
            if (!moved) ok = false
        }
        return ok
    }

    /** 忘记密码兜底：清空保险库并清除密码（文件永久删除，不可恢复）。 */
    fun resetVault() {
        try { vaultDir.listFiles()?.forEach { it.deleteRecursively() } } catch (_: Throwable) {}
        try { prefs.edit().remove("vault_pin").apply() } catch (_: Throwable) {}
    }

    fun listVault(): List<FileItem> = vaultDir.listFiles()?.map { FileItem.from(it) } ?: emptyList()

    fun restoreVault(name: String, originalParent: File): Boolean {
        val src = File(vaultDir, name)
        return try { src.renameTo(File(originalParent, name)) } catch (_: Exception) { false }
    }

    // ---------- analysis ----------

    fun dirSize(dir: File): Long {
        var size = 0L
        dir.walkTopDown().forEach { f -> if (f.isFile) size += f.length() }
        return size
    }

    data class StorageInfo(val total: Long, val free: Long, val used: Long) {
        val valid: Boolean get() = total > 0L && used in 0L..total
        val usedRatio: Float get() = if (total > 0L) (used.toDouble() / total).toFloat().coerceIn(0f, 1f) else 0f
        val usedPercent: Int get() = (usedRatio * 100).toInt()
    }

    /** 安全读取存储信息：任何异常或非法值都返回 total=0（UI 显示获取失败），保证 used 永远不超过 total。 */
    fun storageInfo(): StorageInfo {
        return try {
            val stat = StatFs(root.absolutePath)
            val blockSize = stat.blockSizeLong
            val total = blockSize * stat.blockCountLong
            val rawFree = blockSize * stat.availableBlocksLong
            if (total <= 0L) return StorageInfo(0L, 0L, 0L)
            val free = rawFree.coerceIn(0L, total)
            val used = (total - free).coerceIn(0L, total)
            StorageInfo(total, free, used)
        } catch (_: Throwable) {
            StorageInfo(0L, 0L, 0L)
        }
    }

    fun storageStats(): Triple<Long, Long, Long> {
        val info = storageInfo()
        return Triple(info.total, info.free, info.used)
    }

    fun freeSpace(): Long = storageInfo().free

    /** 文件类型中文名，用于列表副标题。 */
    fun typeLabel(item: FileItem): String {
        if (item.isDir) return "文件夹"
        return when {
            item.ext == "apk" -> "APK 安装包"
            IMAGE_EXT.contains(item.ext) -> "图片"
            VIDEO_EXT.contains(item.ext) -> "视频"
            AUDIO_EXT.contains(item.ext) -> "音频"
            ARCHIVE_EXT.contains(item.ext) -> "压缩包"
            DOC_EXT.contains(item.ext) -> "文档"
            else -> if (item.ext.isEmpty()) "文件" else "${item.ext.uppercase()} 文件"
        }
    }

    // ---------- misc ----------

    fun savedTheme(): String = prefs.getString("theme_mode", "SYSTEM") ?: "SYSTEM"

    fun saveTheme(mode: String) = prefs.edit().putString("theme_mode", mode).apply()

    // ---------- 视频续播位置 ----------

    private fun vposKey(path: String) = "vpos_" + Integer.toHexString(path.hashCode())

    fun videoPos(path: String): Long = try { prefs.getLong(vposKey(path), 0L) } catch (_: Throwable) { 0L }

    fun saveVideoPos(path: String, ms: Long) {
        try { prefs.edit().putLong(vposKey(path), ms.coerceAtLeast(0L)).apply() } catch (_: Throwable) {}
    }

    fun md5(file: File): String {
        val md = MessageDigest.getInstance("MD5")
        FileInputStream(file).use { input ->
            val buffer = ByteArray(8192)
            while (true) {
                val read = input.read(buffer)
                if (read == -1) break
                md.update(buffer, 0, read)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    fun sha256(input: String): String {
        val md = MessageDigest.getInstance("SHA-256")
        return md.digest(input.toByteArray()).joinToString("") { "%02x".format(it) }
    }

    fun humanSize(bytes: Long): String {
        if (bytes < 1024) return "$bytes B"
        val units = listOf("KB", "MB", "GB", "TB")
        var size = bytes.toDouble() / 1024
        var i = 0
        while (size >= 1024 && i < units.size - 1) { size /= 1024; i++ }
        return String.format(Locale.getDefault(), "%.1f %s", size, units[i])
    }

    fun formatDate(time: Long): String {
        val fmt = dateFormat.get() ?: SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).also { dateFormat.set(it) }
        return fmt.format(Date(time))
    }

}

private fun File.nameWithoutExt(): String =
    if (name.contains(".")) name.substringBeforeLast(".") else name

private fun File.extWithDot(): String =
    if (name.contains(".")) ".${name.substringAfterLast(".")}" else ""
