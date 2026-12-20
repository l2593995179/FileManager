package com.example.filemanager.viewmodel

import android.app.Application
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.filemanager.data.FileItem
import com.example.filemanager.data.FileRepository
import com.example.filemanager.server.HttpServer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

enum class ViewMode { LIST, GRID }
enum class SortMode { NAME, SIZE, DATE }
enum class Tab { HOME, FILES }
enum class ThemeMode { SYSTEM, LIGHT, DARK }
enum class Screen { MAIN, FAVORITE, RECENT, RECYCLE, VAULT, ANALYSIS, APPS, SETTINGS, HTTP, BROWSER, SCAN }

data class AppEntry(
    val label: String,
    val packageName: String,
    val apkPath: String,
    val size: Long,
    val versionName: String
)

/** 目录导航快照：用于返回/前进时恢复路径、分类与选中状态。 */
data class NavSnapshot(
    val path: String,
    val categoryKey: String?,
    val selection: Set<String>
)

class FileViewModel(app: Application) : AndroidViewModel(app) {

    val repo = FileRepository(app)

    var currentPath = mutableStateOf(repo.root.absolutePath)
    var rightPath = mutableStateOf(repo.root.absolutePath)
    var items = mutableStateOf<List<FileItem>>(emptyList())
    var rightItems = mutableStateOf<List<FileItem>>(emptyList())
    var selection = mutableStateOf<Set<String>>(emptySet())
    var clipboard = mutableStateOf<List<File>>(emptyList())
    var clipboardCut = mutableStateOf(false)
    var searchQuery = mutableStateOf("")
    var viewMode = mutableStateOf(ViewMode.LIST)
    var sortMode = mutableStateOf(SortMode.NAME)
    var tab = mutableStateOf(Tab.HOME)
    var dualPane = mutableStateOf(false)
    var screen = mutableStateOf(Screen.MAIN)
    var categoryKey = mutableStateOf<String?>(null)
    var message = mutableStateOf<String?>(null)
    var themeMode = mutableStateOf(ThemeMode.SYSTEM)
    var loading = mutableStateOf(false)
    var busy = mutableStateOf<String?>(null)
    var storageInfo = mutableStateOf(FileRepository.StorageInfo(0L, 0L, 0L))
    var canGoForward = mutableStateOf(false)
    var pendingBrowserUrl = mutableStateOf<String?>(null)

    // 保险库错误次数限制
    var vaultFailCount = mutableStateOf(0)
    var vaultLockUntil = mutableStateOf(0L)

    // apps
    var apps = mutableStateOf<List<AppEntry>>(emptyList())
    // vault
    var vaultUnlocked = mutableStateOf(false)
    // http server
    var httpRunning = mutableStateOf(false)
    private var httpServer: HttpServer? = null
    private var refreshSeq = 0
    private var rightRefreshSeq = 0

    // 返回/前进栈与滚动位置记忆
    private val backStack = ArrayDeque<NavSnapshot>()
    private val forwardStack = ArrayDeque<NavSnapshot>()
    private val scrollIndex = HashMap<String, Int>()

    init {
        themeMode.value = try { ThemeMode.valueOf(repo.savedTheme()) } catch (_: Exception) { ThemeMode.SYSTEM }
        refresh()
    }

    fun setTheme(mode: ThemeMode) {
        themeMode.value = mode
        repo.saveTheme(mode.name)
    }

    fun currentFile(): File = File(currentPath.value)

    /** 所有目录读取/排序放到 IO 线程，结果回主线程；用序号丢弃过期结果，避免快速切换目录时列表错乱。 */
    fun refresh() {
        val seq = ++refreshSeq
        loading.value = true
        viewModelScope.launch {
            val q = searchQuery.value.trim()
            val result = withContext(Dispatchers.IO) {
                try {
                    val list = when (screen.value) {
                        Screen.MAIN -> dirListing(currentFile())
                        Screen.FAVORITE -> repo.favorites().mapNotNull { p -> File(p).let { if (it.exists()) FileItem.from(it, true) else null } }
                        Screen.RECENT -> repo.recent().mapNotNull { p -> File(p).let { if (it.exists()) FileItem.from(it) else null } }
                        Screen.RECYCLE -> repo.recycleItems()
                        Screen.VAULT -> if (vaultUnlocked.value) repo.listVault() else emptyList()
                        Screen.ANALYSIS -> analysisItems()
                        Screen.APPS, Screen.SETTINGS, Screen.HTTP, Screen.BROWSER, Screen.SCAN -> emptyList()
                    }
                    val filtered = if (q.isNotEmpty()) list.filter { it.name.contains(q, ignoreCase = true) } else list
                    Pair(sort(filtered), repo.storageInfo())
                } catch (_: Throwable) {
                    Pair(emptyList<FileItem>(), FileRepository.StorageInfo(0L, 0L, 0L))
                }
            }
            if (seq == refreshSeq) {
                items.value = result.first
                storageInfo.value = result.second
                loading.value = false
            }
            if (screen.value == Screen.APPS && seq == refreshSeq) loadApps()
            if (dualPane.value && screen.value == Screen.MAIN && seq == refreshSeq) refreshRight()
        }
    }

    private fun dirListing(dir: File): List<FileItem> {
        val key = categoryKey.value ?: return repo.listDir(dir)
        return when (key) {
            "images" -> repo.listCategory(FileRepository.IMAGE_EXT)
            "videos" -> repo.listCategory(FileRepository.VIDEO_EXT)
            "audios" -> repo.listCategory(FileRepository.AUDIO_EXT)
            "docs" -> repo.listCategory(FileRepository.DOC_EXT)
            "download" -> File(dir, "Download").listFiles()?.map { FileItem.from(it) } ?: emptyList()
            else -> repo.listDir(dir)
        }
    }

    private fun analysisItems(): List<FileItem> {
        return try {
            repo.root.listFiles()
                ?.filter { it.isDirectory && it.path != repo.recycleDir.path && it.path != repo.vaultDir.path }
                ?.map { d ->
                    val size = try { repo.dirSize(d) } catch (_: Throwable) { 0L }
                    FileItem.from(d).copy(size = size)
                }
                ?.sortedByDescending { it.size }
                ?: emptyList()
        } catch (_: Throwable) { emptyList() }
    }

    private fun sort(list: List<FileItem>): List<FileItem> = when (sortMode.value) {
        SortMode.NAME -> list.sortedWith(compareByDescending<FileItem> { it.isDir }.thenBy { it.name.lowercase() })
        SortMode.SIZE -> list.sortedWith(compareByDescending { it.size })
        SortMode.DATE -> list.sortedWith(compareByDescending { it.lastModified })
    }

    // ---------- 目录导航 / 返回栈 / 前进 ----------

    private fun snapshot() = NavSnapshot(currentPath.value, categoryKey.value, selection.value)

    private fun applySnapshot(s: NavSnapshot) {
        currentPath.value = s.path
        categoryKey.value = s.categoryKey
        selection.value = s.selection
        searchQuery.value = ""
        refresh()
    }

    private fun syncCanForward() {
        canGoForward.value = forwardStack.isNotEmpty()
    }

    fun scrollKey(): String = "${screen.value}|${currentPath.value}|${categoryKey.value}"

    fun scrollIndexFor(key: String): Int = scrollIndex[key] ?: 0

    fun saveScrollIndex(key: String, index: Int) {
        scrollIndex[key] = index
    }

    fun enter(item: FileItem) {
        if (!item.isDir || screen.value != Screen.MAIN) return
        backStack.addLast(snapshot())
        forwardStack.clear()
        syncCanForward()
        categoryKey.value = null
        currentPath.value = item.path
        selection.value = emptySet()
        searchQuery.value = ""
        refresh()
    }

    fun enterPath(path: String) {
        backStack.addLast(snapshot())
        forwardStack.clear()
        syncCanForward()
        currentPath.value = path
        screen.value = Screen.MAIN
        categoryKey.value = null
        selection.value = emptySet()
        searchQuery.value = ""
        refresh()
    }

    /**
     * 返回上一级：优先回退历史栈（恢复路径、分类、选中状态），再到父目录。
     * 返回 false 表示已经到存储根目录、无路可退。
     */
    fun goUp(): Boolean {
        if (screen.value != Screen.MAIN) return false
        if (categoryKey.value != null) {
            forwardStack.clear()
            syncCanForward()
            categoryKey.value = null
            selection.value = emptySet()
            refresh()
            return true
        }
        if (backStack.isNotEmpty()) {
            forwardStack.addLast(snapshot())
            applySnapshot(backStack.removeLast())
            syncCanForward()
            return true
        }
        val parent = currentFile().parentFile ?: return false
        forwardStack.clear()
        syncCanForward()
        currentPath.value = parent.absolutePath
        selection.value = emptySet()
        refresh()
        return true
    }

    fun goForward() {
        if (forwardStack.isEmpty()) return
        backStack.addLast(snapshot())
        applySnapshot(forwardStack.removeLast())
        syncCanForward()
    }

    // ---------- 右侧窗格（双窗格独立浏览） ----------

    fun enterRight(item: FileItem) {
        if (!item.isDir) return
        rightPath.value = item.path
        rightItems.value = emptyList()
        refreshRight()
    }

    fun rightGoUp(): Boolean {
        val parent = File(rightPath.value).parentFile ?: return false
        rightPath.value = parent.absolutePath
        refreshRight()
        return true
    }

    fun refreshRight() {
        val seq = ++rightRefreshSeq
        val path = rightPath.value
        viewModelScope.launch {
            val list = withContext(Dispatchers.IO) {
                try {
                    sort(repo.listDir(File(path)))
                } catch (_: Throwable) {
                    emptyList()
                }
            }
            if (seq == rightRefreshSeq && rightPath.value == path) rightItems.value = list
        }
    }

    // ---------- 页面/分类切换 ----------

    fun openScreen(s: Screen) {
        if (screen.value == Screen.VAULT && s != Screen.VAULT) vaultUnlocked.value = false
        screen.value = s
        categoryKey.value = null
        selection.value = emptySet()
        searchQuery.value = ""
        refresh()
    }

    fun openCategory(key: String) {
        categoryKey.value = key
        screen.value = Screen.MAIN
        tab.value = Tab.FILES
        selection.value = emptySet()
        searchQuery.value = ""
        refresh()
    }

    fun openBrowserWith(url: String?) {
        pendingBrowserUrl.value = url
        openScreen(Screen.BROWSER)
    }

    fun toggleSelect(path: String) {
        val set = HashSet(selection.value)
        if (!set.add(path)) set.remove(path)
        selection.value = set
    }

    fun clearSelection() { selection.value = emptySet() }

    fun selectedItems() = items.value.filter { selection.value.contains(it.path) }

    // ---------- 剪贴板 / 粘贴 ----------

    fun copySelected() {
        if (selection.value.isEmpty()) return
        clipboard.value = selectedItems().map { it.file }
        clipboardCut.value = false
        message.value = "已复制 ${clipboard.value.size} 项"
    }

    fun cutSelected() {
        if (selection.value.isEmpty()) return
        clipboard.value = selectedItems().map { it.file }
        clipboardCut.value = true
        message.value = "已剪切 ${clipboard.value.size} 项"
    }

    fun pasteConflicts(target: File): List<String> {
        if (clipboard.value.isEmpty()) return emptyList()
        return try { repo.pasteConflicts(clipboard.value, target) } catch (_: Throwable) { emptyList() }
    }

    fun paste(target: File, overwrite: Boolean = false) {
        if (clipboard.value.isEmpty() || busy.value != null) return
        val srcs = clipboard.value
        val cut = clipboardCut.value
        busy.value = "正在粘贴…"
        viewModelScope.launch {
            try {
                val need = withContext(Dispatchers.Default) {
                    try { repo.totalSizeOf(srcs) } catch (_: Throwable) { 0L }
                }
                val free = storageInfo.value.free
                if (!cut && !overwrite && need > 0L && free in 1 until need) {
                    message.value = "粘贴失败：存储空间不足（需要 ${repo.humanSize(need)}，剩余 ${repo.humanSize(free)}）"
                    return@launch
                }
                val ok = withContext(Dispatchers.IO) {
                    try { repo.paste(srcs, target, cut, overwrite) } catch (_: Throwable) { false }
                }
                if (ok) {
                    if (cut) clipboard.value = emptyList()
                    clipboardCut.value = false
                    message.value = "粘贴完成"
                } else {
                    message.value = "粘贴失败：权限不足、文件被占用或存储空间不足"
                }
            } finally {
                busy.value = null
                refresh()
            }
        }
    }

    // ---------- 文件操作 ----------

    fun renameSelected(newName: String) {
        val sel = selectedItems()
        if (sel.size != 1 || busy.value != null) return
        busy.value = "正在重命名…"
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                try { repo.rename(sel.first().file, newName) } catch (_: Throwable) { false }
            }
            busy.value = null
            message.value = if (ok) "已重命名" else "重命名失败：名称已存在或包含非法字符"
            refresh()
        }
    }

    /** 批量重命名：prefix + 序号 + suffix，扩展名保留 */
    fun batchRename(prefix: String, suffix: String, startIndex: Int, digits: Int) {
        val sel = selectedItems()
        if (sel.isEmpty() || busy.value != null) return
        busy.value = "正在批量重命名…"
        viewModelScope.launch {
            val okCount = withContext(Dispatchers.IO) {
                var count = 0
                sel.forEachIndexed { i, item ->
                    val f = item.file
                    val ext = if (f.isFile && f.name.contains(".")) "." + f.name.substringAfterLast('.') else ""
                    val number = (startIndex + i).toString().padStart(digits, '0')
                    val newName = "$prefix$number$suffix$ext"
                    try { if (repo.rename(f, newName)) count++ } catch (_: Throwable) {}
                }
                count
            }
            busy.value = null
            clearSelection()
            message.value = if (okCount == sel.size) "已重命名 $okCount 项" else "已重命名 $okCount / ${sel.size} 项，部分失败（重名或被占用）"
            refresh()
        }
    }

    fun deleteSelected() {
        val sel = selectedItems()
        if (sel.isEmpty() || busy.value != null) return
        busy.value = "正在移入回收站…"
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                try { repo.deleteToRecycle(sel) } catch (_: Throwable) { false }
            }
            busy.value = null
            clearSelection()
            message.value = if (ok) "已移入回收站" else "删除失败：部分文件无权限或被占用"
            refresh()
        }
    }

    fun compressSelected() {
        val sel = selectedItems()
        if (sel.isEmpty() || busy.value != null) return
        val baseName = if (sel.size == 1) sel.first().name.substringBeforeLast('.', sel.first().name) else "archive_${System.currentTimeMillis()}"
        val zip = File(currentFile(), "$baseName.zip")
        busy.value = "正在压缩…"
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                try { repo.zip(sel.map { it.file }, zip) } catch (_: Throwable) { false }
            }
            busy.value = null
            message.value = if (ok) "已压缩为 ${zip.name}" else "压缩失败：存储空间不足或文件被占用"
            if (!ok) { try { zip.delete() } catch (_: Throwable) {} }
            clearSelection()
            refresh()
        }
    }

    fun toggleFavorite(item: FileItem) {
        repo.toggleFavorite(item.path)
        refresh()
    }

    fun newFolder(name: String) {
        if (busy.value != null) return
        busy.value = "正在创建文件夹…"
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                try { repo.createFolder(currentFile(), name) != null } catch (_: Throwable) { false }
            }
            busy.value = null
            message.value = if (ok) "已新建文件夹" else "新建失败：文件夹已存在、名称为空或无权限"
            refresh()
        }
    }

    fun newFile(name: String) {
        if (busy.value != null) return
        busy.value = "正在创建文件…"
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) {
                try { repo.createFile(currentFile(), name) != null } catch (_: Throwable) { false }
            }
            busy.value = null
            message.value = if (ok) "已新建文件" else "新建失败：文件已存在、名称为空或无权限"
            refresh()
        }
    }

    fun openItem(item: FileItem) {
        if (screen.value != Screen.RECYCLE) repo.addRecent(item.path)
    }

    fun showMessage(msg: String) { message.value = msg }
    fun clearMessage() { message.value = null }

    // ----- recycle -----
    fun restoreRecycle(path: String) {
        if (busy.value != null) return
        busy.value = "正在还原…"
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) { try { repo.restore(path) } catch (_: Throwable) { false } }
            busy.value = null
            message.value = if (ok) "已还原" else "还原失败：原目录不存在、同名文件已存在或无权限"
            refresh()
        }
    }

    fun purgeRecycle(path: String) {
        if (busy.value != null) return
        busy.value = "正在彻底删除…"
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) { try { repo.purge(path) } catch (_: Throwable) { false } }
            busy.value = null
            message.value = if (ok) "已彻底删除" else "删除失败：无权限或文件被占用"
            refresh()
        }
    }

    fun emptyRecycle() {
        if (busy.value != null) return
        busy.value = "正在清空回收站…"
        viewModelScope.launch {
            withContext(Dispatchers.IO) { try { repo.emptyRecycle() } catch (_: Throwable) {} }
            busy.value = null
            message.value = "回收站已清空"
            refresh()
        }
    }

    // ----- vault -----
    fun moveToVault(items: List<FileItem>) {
        if (items.isEmpty() || busy.value != null) return
        busy.value = "正在移入保险库…"
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) { try { repo.moveToVault(items) } catch (_: Throwable) { false } }
            busy.value = null
            message.value = if (ok) "已移入私密保险库" else "移入失败：同名文件已存在或无权限"
            clearSelection()
            refresh()
        }
    }

    fun hasVaultPin(): Boolean = repo.vaultPin() != null

    fun setVaultPin(pin: String): Boolean {
        if (pin.length < 4) return false
        repo.setPin(pin)
        vaultUnlocked.value = true
        vaultFailCount.value = 0
        vaultLockUntil.value = 0L
        refresh()
        return true
    }

    /** 校验密码；连续错误 5 次锁定 30 秒。 */
    fun verifyVaultPin(pin: String): Boolean {
        val now = System.currentTimeMillis()
        if (vaultLockUntil.value > now) return false
        val ok = repo.checkPin(pin)
        if (ok) {
            vaultFailCount.value = 0
            vaultLockUntil.value = 0L
            vaultUnlocked.value = true
            refresh()
        } else {
            val fails = vaultFailCount.value + 1
            if (fails >= 5) {
                vaultFailCount.value = 0
                vaultLockUntil.value = now + 30_000L
            } else {
                vaultFailCount.value = fails
            }
        }
        return ok
    }

    fun vaultLockRemainingMs(): Long = (vaultLockUntil.value - System.currentTimeMillis()).coerceAtLeast(0L)

    /** 忘记密码兜底：清空保险库并重置密码（文件永久删除）。 */
    fun resetVault() {
        if (busy.value != null) return
        busy.value = "正在重置保险库…"
        viewModelScope.launch {
            withContext(Dispatchers.IO) { try { repo.resetVault() } catch (_: Throwable) {} }
            vaultUnlocked.value = false
            vaultFailCount.value = 0
            vaultLockUntil.value = 0L
            busy.value = null
            message.value = "保险库已清空并重置密码"
            refresh()
        }
    }

    fun restoreFromVault(name: String) {
        if (busy.value != null) return
        busy.value = "正在还原…"
        viewModelScope.launch {
            val dst = File(repo.root, name)
            val ok = withContext(Dispatchers.IO) {
                try {
                    if (dst.exists()) false else repo.restoreVault(name, repo.root)
                } catch (_: Throwable) { false }
            }
            busy.value = null
            message.value = if (ok) "已还原到存储根目录" else "还原失败：根目录已存在同名文件或无权限"
            refresh()
        }
    }

    fun lockVault() {
        vaultUnlocked.value = false
        refresh()
    }

    // ----- apps -----
    fun loadApps() {
        viewModelScope.launch {
            val list = withContext(Dispatchers.IO) {
                try {
                    val pm = getApplication<Application>().packageManager
                    pm.getInstalledApplications(PackageManager.GET_META_DATA)
                        .filter { (it.flags and ApplicationInfo.FLAG_SYSTEM) == 0 }
                        .map { ai ->
                            AppEntry(
                                label = pm.getApplicationLabel(ai).toString(),
                                packageName = ai.packageName,
                                apkPath = ai.sourceDir,
                                size = try { File(ai.sourceDir).length() } catch (_: Throwable) { 0L },
                                versionName = try { pm.getPackageInfo(ai.packageName, 0).versionName ?: "" } catch (_: Exception) { "" }
                            )
                        }
                        .sortedBy { it.label.lowercase() }
                } catch (_: Throwable) { emptyList() }
            }
            apps.value = list
        }
    }

    fun extractApk(app: AppEntry, onDone: (File?) -> Unit = {}) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { extractApkBlocking(app) }
            message.value = if (result != null) "已提取到 ${result.path}" else "提取失败：存储空间不足或无权限"
            onDone(result)
        }
    }

    private fun extractApkBlocking(app: AppEntry): File? {
        return try {
            val outDir = File(repo.root, "Download/Extracted")
            outDir.mkdirs()
            val dst = File(outDir, "${app.label}_${app.versionName}.apk")
            File(app.apkPath).copyTo(dst, overwrite = true)
            dst
        } catch (_: Throwable) { null }
    }

    // ----- http server -----
    fun startHttp(): Boolean {
        if (httpRunning.value) return true
        val server = HttpServer(repo.root)
        val ok = try { server.start() } catch (_: Throwable) { false }
        if (ok) { httpServer = server; httpRunning.value = true; message.value = "HTTP 服务已启动" }
        else message.value = "端口 8080 被占用，启动失败"
        return ok
    }

    fun stopHttp() {
        try { httpServer?.stop() } catch (_: Throwable) {}
        httpServer = null
        httpRunning.value = false
        message.value = "HTTP 服务已停止"
    }

    override fun onCleared() {
        try { httpServer?.stop() } catch (_: Throwable) {}
        super.onCleared()
    }
}
