package com.example.filemanager.ui

import android.app.DownloadManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Environment
import android.view.KeyEvent
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import android.webkit.WebViewDatabase
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Tab
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.filemanager.browser.AdBlocker
import com.example.filemanager.data.BrowserRepository
import com.example.filemanager.viewmodel.FileViewModel
import org.json.JSONArray
import org.json.JSONTokener
import java.io.ByteArrayInputStream
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class BrowserDialog { NONE, MENU, TABS, BOOKMARKS, HISTORY, DOWNLOADS, SCRIPTS, ADD_SCRIPT, SOURCE, SNIFF, FIND, SETTINGS }

data class BrowserTab(
    val id: Int,
    var url: String = "",
    var title: String = "新标签页",
    var incognito: Boolean = false
)

data class DownloadEntry(val title: String, val status: Int, val uri: String?, val size: Long)

// ===================== 状态与逻辑 =====================

class BrowserState(val context: Context, val vm: FileViewModel) {
    val repo = BrowserRepository(context)
    var webView: WebView? = null

    var showHome by mutableStateOf(true)
    var currentUrl by mutableStateOf("")
    var urlInput by mutableStateOf("")
    var pageTitle by mutableStateOf("")
    var progress by mutableIntStateOf(0)
    var loading by mutableStateOf(false)
    var canGoBack by mutableStateOf(false)
    var canGoForward by mutableStateOf(false)

    var adBlock by mutableStateOf(repo.adBlock)
    var noImage by mutableStateOf(repo.noImage)
    var nightMode by mutableStateOf(repo.nightMode)
    var desktopUa by mutableStateOf(repo.desktopUa)
    var incognito by mutableStateOf(false)
    var engine by mutableStateOf(repo.searchEngine)
    var textZoom by mutableIntStateOf(repo.textZoom)
    var customUa by mutableStateOf(repo.customUa)

    var dialog by mutableStateOf(BrowserDialog.NONE)

    val bookmarks: SnapshotStateList<BrowserRepository.Bookmark> = mutableStateListOf()
    val tabs: SnapshotStateList<BrowserTab> = mutableStateListOf()
    val sniffUrls: SnapshotStateList<String> = mutableStateListOf()
    var sourceText by mutableStateOf("")
    var tabSeq by mutableIntStateOf(1)
    var activeTab by mutableIntStateOf(0)

    init {
        refreshBookmarks()
        newTab(false)
    }

    fun refreshBookmarks() {
        bookmarks.clear()
        bookmarks.addAll(repo.bookmarks())
    }

    // ---------- 地址处理 ----------

    fun normalize(raw: String): String {
        val s = raw.trim()
        if (s.startsWith("http://") || s.startsWith("https://") || s.startsWith("file://") || s.startsWith("about:")) return s
        val looksDomain = s.contains(".") && !s.contains(" ")
        if (looksDomain) return "https://$s"
        return searchUrl(s)
    }

    fun searchUrl(q: String): String {
        val enc = try { URLEncoder.encode(q, "UTF-8") } catch (_: Throwable) { q }
        return when (engine) {
            "bing" -> "https://cn.bing.com/search?q=$enc"
            "google" -> "https://www.google.com/search?q=$enc"
            "duckduckgo" -> "https://duckduckgo.com/?q=$enc"
            else -> "https://www.baidu.com/s?wd=$enc"
        }
    }

    fun load(input: String) {
        val raw = input.trim()
        if (raw.isEmpty()) return
        val url = normalize(raw)
        showHome = false
        currentUrl = url
        urlInput = url
        loading = true
        webView?.loadUrl(url)
    }

    fun reload() {
        if (showHome) return
        webView?.reload()
    }

    fun goHome() {
        showHome = true
        currentUrl = ""
        urlInput = ""
        pageTitle = ""
        canGoBack = false
        canGoForward = false
        loading = false
        updateActiveTab()
    }

    // ---------- 标签 ----------

    fun newTab(incognitoTab: Boolean = false) {
        tabs.add(BrowserTab(tabSeq++, "", "新标签页", incognitoTab))
        activeTab = tabs.lastIndex
        switchToTab(activeTab)
    }

    fun switchToTab(index: Int) {
        if (index !in tabs.indices) return
        activeTab = index
        val t = tabs[index]
        incognito = t.incognito
        if (t.url.isBlank()) {
            showHome = true
            currentUrl = ""
            urlInput = ""
            pageTitle = ""
            canGoBack = false
            canGoForward = false
            loading = false
        } else {
            showHome = false
            currentUrl = t.url
            urlInput = t.url
            loading = true
            webView?.loadUrl(t.url)
        }
    }

    fun closeTab(index: Int) {
        if (index !in tabs.indices) return
        tabs.removeAt(index)
        if (tabs.isEmpty()) {
            newTab(false)
            return
        }
        val target = index.coerceAtMost(tabs.lastIndex)
        activeTab = -1
        switchToTab(target)
    }

    fun updateActiveTab() {
        if (activeTab in tabs.indices) {
            tabs[activeTab].url = if (showHome) "" else currentUrl
            tabs[activeTab].title = if (showHome) "新标签页" else pageTitle.ifBlank { currentUrl }
            tabs[activeTab].incognito = incognito
        }
    }

    // ---------- 设置开关 ----------

    fun setNight(on: Boolean) {
        nightMode = on
        repo.nightMode = on
        webView?.let { if (on) applyNightMode(it) else removeNightMode(it) }
    }

    fun updateNoImage(on: Boolean) {
        noImage = on
        repo.noImage = on
        webView?.settings?.blockNetworkImage = on
        reload()
    }

    fun updateDesktopUa(on: Boolean) {
        desktopUa = on
        repo.desktopUa = on
        webView?.settings?.userAgentString = uaString()
        reload()
    }

    fun updateAdBlock(on: Boolean) {
        adBlock = on
        repo.adBlock = on
        reload()
    }

    fun updateEngine(e: String) {
        engine = e
        repo.searchEngine = e
    }

    fun updateTextZoom(z: Int) {
        textZoom = z.coerceIn(60, 200)
        repo.textZoom = textZoom
        webView?.settings?.textZoom = textZoom
    }

    fun updateCustomUa(ua: String) {
        customUa = ua.trim()
        repo.customUa = customUa
        webView?.settings?.userAgentString = uaString()
        reload()
    }

    fun uaString(): String {
        if (customUa.isNotBlank()) return customUa
        if (desktopUa) return DESKTOP_UA
        return try { WebSettings.getDefaultUserAgent(context) } catch (_: Throwable) { "Mozilla/5.0 (Linux; Android) AppleWebKit/537.36 Chrome/120 Mobile Safari/537.36" }
    }

    fun applyNightMode(wv: WebView) {
        if (!nightMode) return
        try { wv.evaluateJavascript(NIGHT_JS, null) } catch (_: Throwable) {}
    }

    fun removeNightMode(wv: WebView) {
        try { wv.evaluateJavascript("(function(){var s=document.getElementById('__fm_night');if(s&&s.parentNode)s.parentNode.removeChild(s);})();", null) } catch (_: Throwable) {}
    }

    // ---------- 书签 ----------

    fun isCurrentBookmarked(): Boolean = currentUrl.isNotBlank() && bookmarks.any { it.url == currentUrl }

    fun addCurrentBookmark() {
        if (showHome || currentUrl.isBlank()) return
        repo.addBookmark(pageTitle.ifBlank { currentUrl }, currentUrl)
        refreshBookmarks()
        vm.showMessage("已添加书签")
    }

    fun removeCurrentBookmark() {
        repo.removeBookmark(currentUrl)
        refreshBookmarks()
        vm.showMessage("已移除书签")
    }

    // ---------- 分享/复制/外部打开 ----------

    fun shareUrl() {
        if (currentUrl.isBlank()) return
        try {
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, currentUrl)
            }
            context.startActivity(Intent.createChooser(send, "分享链接"))
        } catch (_: Throwable) { vm.showMessage("分享失败") }
    }

    fun copyUrl() {
        if (currentUrl.isBlank()) return
        try {
            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("url", currentUrl))
            vm.showMessage("链接已复制")
        } catch (_: Throwable) { vm.showMessage("复制失败") }
    }

    fun openExternal() {
        if (currentUrl.isBlank()) return
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(currentUrl)))
        } catch (_: Throwable) { vm.showMessage("没有可用的浏览器") }
    }

    // ---------- 源码 / 嗅探 / 查找 ----------

    private fun decodeJsString(result: String?): String {
        if (result.isNullOrEmpty() || result == "null") return ""
        return try { JSONTokener(result).nextValue() as? String ?: result } catch (_: Throwable) { result }
    }

    fun requestSource() {
        val wv = webView ?: return
        try {
            wv.evaluateJavascript("(function(){try{return document.documentElement.outerHTML||''}catch(e){return ''}})()") { result ->
                sourceText = decodeJsString(result)
                dialog = BrowserDialog.SOURCE
            }
        } catch (_: Throwable) { vm.showMessage("获取源码失败") }
    }

    fun requestSniff() {
        val wv = webView ?: return
        val js = "(function(){var r=[];var els=document.querySelectorAll('video,audio,source,img');for(var i=0;i<els.length;i++){var e=els[i];var u=e.currentSrc||e.src||e.getAttribute('src');if(u&&u.indexOf('data:')!==0&&r.indexOf(u)<0)r.push(u);}return JSON.stringify(r);})()"
        try {
            wv.evaluateJavascript(js) { res ->
                sniffUrls.clear()
                val decoded = decodeJsString(res)
                try {
                    val arr = JSONArray(decoded)
                    for (i in 0 until arr.length()) sniffUrls.add(arr.getString(i))
                } catch (_: Throwable) {}
                dialog = BrowserDialog.SNIFF
            }
        } catch (_: Throwable) { vm.showMessage("嗅探失败") }
    }

    fun findText(text: String) {
        if (text.isEmpty()) return
        val esc = text.replace("\\", "\\\\").replace("'", "\\'").replace("\n", "\\n")
        val js = "(function(){try{if(window.find('$esc')){var s=window.getSelection();if(s&&s.anchorNode&&s.anchorNode.parentElement)s.anchorNode.parentElement.scrollIntoView({block:'center'});return true}return false}catch(e){return false}})()"
        try { webView?.evaluateJavascript(js, null) } catch (_: Throwable) {}
    }

    // ---------- 用户脚本 ----------

    fun injectScripts(wv: WebView) {
        try {
            repo.scripts().forEach { s ->
                if (s.code.isNotBlank()) {
                    try { wv.evaluateJavascript("(function(){try{\n" + s.code + "\n}catch(e){}})();", null) } catch (_: Throwable) {}
                }
            }
        } catch (_: Throwable) {}
    }

    // ---------- 下载 ----------

    fun download(url: String, contentDisposition: String?, mime: String?) {
        if (url.startsWith("data:") || url.startsWith("blob:")) {
            vm.showMessage("暂不支持此类链接直接下载")
            return
        }
        try {
            val name = android.webkit.URLUtil.guessFileName(url, contentDisposition, mime)
            val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            val req = DownloadManager.Request(Uri.parse(url))
                .setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, name)
                .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                .setTitle(name)
            if (!mime.isNullOrBlank()) req.setMimeType(mime)
            dm.enqueue(req)
            vm.showMessage("开始下载：$name（保存到 Download）")
        } catch (_: Throwable) {
            vm.showMessage("下载失败")
        }
    }

    fun queryDownloads(): List<DownloadEntry> {
        val out = mutableListOf<DownloadEntry>()
        try {
            val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            dm.query(DownloadManager.Query())?.use { c ->
                val iTitle = c.getColumnIndex(DownloadManager.COLUMN_TITLE)
                val iStatus = c.getColumnIndex(DownloadManager.COLUMN_STATUS)
                val iUri = c.getColumnIndex(DownloadManager.COLUMN_LOCAL_URI)
                val iSize = c.getColumnIndex(DownloadManager.COLUMN_TOTAL_SIZE_BYTES)
                while (c.moveToNext()) {
                    out.add(
                        DownloadEntry(
                            title = if (iTitle >= 0) c.getString(iTitle) ?: "" else "",
                            status = if (iStatus >= 0) c.getInt(iStatus) else 0,
                            uri = if (iUri >= 0) c.getString(iUri) else null,
                            size = if (iSize >= 0) c.getLong(iSize) else 0L
                        )
                    )
                }
            }
        } catch (_: Throwable) {}
        return out.reversed()
    }

    // ---------- 清除数据 ----------

    fun clearBrowsingData() {
        try { webView?.clearHistory(); webView?.clearCache(true); webView?.clearFormData() } catch (_: Throwable) {}
        try {
            CookieManager.getInstance().removeAllCookies(null)
            CookieManager.getInstance().flush()
        } catch (_: Throwable) {}
        try { WebStorage.getInstance().deleteAllData() } catch (_: Throwable) {}
        try {
            WebViewDatabase.getInstance(context).clearFormData()
            WebViewDatabase.getInstance(context).clearHttpAuthUsernamePassword()
            WebViewDatabase.getInstance(context).clearUsernamePassword()
        } catch (_: Throwable) {}
        repo.clearHistory()
        canGoBack = false
        canGoForward = false
        vm.showMessage("已清除浏览数据（书签保留）")
    }

    // ---------- WebView 创建 ----------

    fun createWebView(ctx: Context): WebView {
        val wv = WebView(ctx)
        wv.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            setSupportZoom(true)
            builtInZoomControls = true
            displayZoomControls = false
            loadWithOverviewMode = true
            useWideViewPort = true
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            textZoom = this@BrowserState.textZoom
            userAgentString = this@BrowserState.uaString()
            blockNetworkImage = this@BrowserState.noImage
            cacheMode = WebSettings.LOAD_DEFAULT
            javaScriptCanOpenWindowsAutomatically = true
            mediaPlaybackRequiresUserGesture = false
        }
        wv.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
                val u = request?.url?.toString() ?: return null
                if (this@BrowserState.adBlock && AdBlocker.shouldBlock(u)) {
                    return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
                }
                return super.shouldInterceptRequest(view, request)
            }

            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                val u = request?.url?.toString() ?: return false
                if (!u.startsWith("http://") && !u.startsWith("https://") && !u.startsWith("file://") && !u.startsWith("about:")) {
                    try { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u))) } catch (_: Throwable) {}
                    return true
                }
                if (this@BrowserState.adBlock && AdBlocker.shouldBlock(u)) return true
                return false
            }

            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                loading = true
                if (!url.isNullOrBlank()) {
                    currentUrl = url
                    urlInput = url
                }
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                loading = false
                val w = view ?: return
                if (!url.isNullOrBlank()) {
                    currentUrl = url
                    urlInput = url
                }
                canGoBack = w.canGoBack()
                canGoForward = w.canGoForward()
                pageTitle = w.title ?: ""
                updateActiveTab()
                applyNightMode(w)
                injectScripts(w)
                if (this@BrowserState.incognito.not() && !url.isNullOrBlank() && url.startsWith("http")) {
                    repo.addHistory(pageTitle, url)
                }
            }

            override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: WebResourceError?) {
                if (request?.isForMainFrame == true) {
                    loading = false
                    vm.showMessage("页面加载失败：${error?.description ?: "网络错误"}")
                }
            }
        }
        wv.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                progress = newProgress
            }

            override fun onReceivedTitle(view: WebView?, title: String?) {
                if (!title.isNullOrBlank()) {
                    pageTitle = title
                    updateActiveTab()
                }
            }
        }
        wv.setDownloadListener { url, _, contentDisposition, mimeType, _ ->
            download(url, contentDisposition, mimeType)
        }
        wv.setOnKeyListener { _, keyCode, event ->
            if (keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_DOWN && wv.canGoBack()) {
                wv.goBack()
                true
            } else false
        }
        webView = wv
        return wv
    }

    companion object {
        const val DESKTOP_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/122.0.0.0 Safari/537.36"

        const val NIGHT_JS =
            "(function(){try{var id='__fm_night';if(document.getElementById(id))return;var s=document.createElement('style');s.id=id;s.textContent='html{filter:invert(1) hue-rotate(180deg)!important;background:#fff!important}img,video,iframe,canvas,picture,svg{filter:invert(1) hue-rotate(180deg)!important}';document.documentElement.appendChild(s);}catch(e){}})();"
    }
}

// ===================== 界面 =====================

@Composable
fun BrowserScreen(vm: FileViewModel, initialUrl: String? = null, onExit: () -> Unit) {
    val context = LocalContext.current
    val state = remember { BrowserState(context, vm) }
    val focusManager = LocalFocusManager.current

    LaunchedEffect(initialUrl) {
        if (!initialUrl.isNullOrBlank()) {
            vm.pendingBrowserUrl.value = null
            state.load(initialUrl)
        }
    }

    BackHandler {
        when {
            state.dialog != BrowserDialog.NONE -> state.dialog = BrowserDialog.NONE
            !state.showHome && state.webView?.canGoBack() == true -> state.webView?.goBack()
            !state.showHome -> state.goHome()
            else -> onExit()
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            try {
                state.webView?.let { wv ->
                    wv.stopLoading()
                    wv.loadUrl("about:blank")
                    wv.removeAllViews()
                    wv.destroy()
                }
            } catch (_: Throwable) {}
            state.webView = null
        }
    }

    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        // 顶部进度条
        if (state.loading && !state.showHome) {
            LinearProgressIndicator(
                progress = { (state.progress.coerceIn(0, 100)) / 100f },
                modifier = Modifier.fillMaxWidth().height(2.dp),
                color = Accent,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )
        }

        // 地址栏
        Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 6.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(20.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(horizontal = 14.dp, vertical = 10.dp)
                ) {
                    if (state.urlInput.isBlank()) {
                        Text("搜索或输入网址", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
                    }
                    BasicTextField(
                        value = state.urlInput,
                        onValueChange = { state.urlInput = it },
                        singleLine = true,
                        textStyle = TextStyle(color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp),
                        cursorBrush = SolidColor(Accent),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go, keyboardType = KeyboardType.Uri),
                        keyboardActions = KeyboardActions(onGo = {
                            state.load(state.urlInput)
                            focusManager.clearFocus()
                        }),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (state.urlInput.isNotEmpty()) {
                    IconButton(onClick = { state.urlInput = "" }, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Filled.Close, contentDescription = "清空", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                    }
                }
                IconButton(onClick = { state.reload() }) {
                    Icon(Icons.Filled.Refresh, contentDescription = "刷新", tint = MaterialTheme.colorScheme.onSurface)
                }
                Box(contentAlignment = Alignment.TopEnd) {
                    IconButton(onClick = { state.dialog = BrowserDialog.TABS }) {
                        Icon(Icons.Filled.Tab, contentDescription = "标签", tint = MaterialTheme.colorScheme.onSurface)
                    }
                    Box(
                        modifier = Modifier
                            .padding(top = 2.dp, end = 0.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Accent)
                            .padding(horizontal = 5.dp, vertical = 1.dp)
                    ) {
                        Text("${state.tabs.size}", color = Color.White, fontSize = 10.sp)
                    }
                }
            }
        }

        // 网页 / 主页
        Box(modifier = Modifier.weight(1f)) {
            AndroidView(
                factory = { ctx -> state.createWebView(ctx) },
                modifier = Modifier.fillMaxSize()
            )
            if (state.showHome) {
                BrowserHome(state)
            }
        }

        // 底部工具栏
        Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 3.dp) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically
            ) {
                BrowserBarButton(Icons.AutoMirrored.Filled.ArrowBack, "后退", enabled = !state.showHome && (state.canGoBack || state.webView?.canGoBack() == true)) { state.webView?.goBack() }
                BrowserBarButton(Icons.AutoMirrored.Filled.ArrowForward, "前进", enabled = !state.showHome && (state.canGoForward || state.webView?.canGoForward() == true)) { state.webView?.goForward() }
                BrowserBarButton(Icons.Filled.Home, "主页", enabled = !state.showHome) { state.goHome() }
                BrowserBarButton(Icons.Filled.Bookmark, "书签") { state.dialog = BrowserDialog.BOOKMARKS }
                BrowserBarButton(Icons.Filled.Menu, "菜单") { state.dialog = BrowserDialog.MENU }
            }
        }
    }

    // ---------- 弹窗 ----------
    when (state.dialog) {
        BrowserDialog.MENU -> BrowserMenuDialog(state, onExit)
        BrowserDialog.TABS -> BrowserTabsDialog(state)
        BrowserDialog.BOOKMARKS -> BrowserBookmarksDialog(state)
        BrowserDialog.HISTORY -> BrowserHistoryDialog(state)
        BrowserDialog.DOWNLOADS -> BrowserDownloadsDialog(state)
        BrowserDialog.SCRIPTS -> BrowserScriptsDialog(state)
        BrowserDialog.ADD_SCRIPT -> BrowserAddScriptDialog(state)
        BrowserDialog.SOURCE -> BrowserSourceDialog(state)
        BrowserDialog.SNIFF -> BrowserSniffDialog(state)
        BrowserDialog.FIND -> BrowserFindDialog(state)
        BrowserDialog.SETTINGS -> BrowserSettingsDialog(state)
        BrowserDialog.NONE -> {}
    }
}

// ===================== 主页 =====================

@Composable
private fun BrowserHome(state: BrowserState) {
    val focusManager = LocalFocusManager.current
    val quickSites = listOf(
        "百度" to "https://www.baidu.com",
        "哔哩哔哩" to "https://m.bilibili.com",
        "知乎" to "https://www.zhihu.com",
        "微博" to "https://m.weibo.cn",
        "淘宝" to "https://www.taobao.com",
        "京东" to "https://m.jd.com",
        "GitHub" to "https://github.com",
        "网易云" to "https://music.163.com"
    )
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        Text("浏览器", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
        Text("无广告拦截 · 无图 · 夜间 · 脚本 · 嗅探下载", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))

        // 搜索框
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 14.dp)
                .clip(RoundedCornerShape(22.dp))
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("🔍 ", fontSize = 15.sp)
            Box(modifier = Modifier.weight(1f)) {
                if (state.urlInput.isBlank()) {
                    Text("搜索或输入网址", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
                }
                BasicTextField(
                    value = state.urlInput,
                    onValueChange = { state.urlInput = it },
                    singleLine = true,
                    textStyle = TextStyle(color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp),
                    cursorBrush = SolidColor(Accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = {
                        state.load(state.urlInput)
                        focusManager.clearFocus()
                    }),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }

        // 常用站点
        Text("常用站点", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.padding(top = 20.dp, bottom = 8.dp))
        LazyVerticalGrid(
            columns = GridCells.Fixed(4),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.height(180.dp)
        ) {
            items(quickSites.size) { i ->
                val (name, url) = quickSites[i]
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surface)
                        .clickable { state.load(url) }
                        .padding(vertical = 14.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(name, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }

        // 书签
        Text("书签", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.padding(top = 16.dp, bottom = 8.dp))
        if (state.bookmarks.isEmpty()) {
            Text("还没有书签，浏览网页时点「菜单 → 添加书签」", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                state.bookmarks.forEach { bm ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surface)
                            .clickable { state.load(bm.url) }
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(bm.title, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(bm.url, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

// ===================== 弹窗实现 =====================

@Composable
private fun MenuRow(title: String, enabled: Boolean = true, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick)
            .padding(vertical = 11.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            title,
            fontSize = 14.sp,
            color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun SwitchRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onChange(!checked) }
            .padding(vertical = 4.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(title, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun BrowserMenuDialog(state: BrowserState, onExit: () -> Unit) {
    val hasPage = !state.showHome && state.currentUrl.isNotBlank()
    AlertDialog(
        onDismissRequest = { state.dialog = BrowserDialog.NONE },
        title = { Text("菜单") },
        text = {
            Column(modifier = Modifier.heightIn(max = 500.dp).verticalScroll(rememberScrollState())) {
                if (hasPage) {
                    val marked = state.isCurrentBookmarked()
                    MenuRow(if (marked) "★ 移除书签" else "☆ 添加书签") {
                        if (marked) state.removeCurrentBookmark() else state.addCurrentBookmark()
                        state.dialog = BrowserDialog.NONE
                    }
                }
                MenuRow("书签") { state.dialog = BrowserDialog.BOOKMARKS }
                MenuRow("历史记录") { state.dialog = BrowserDialog.HISTORY }
                MenuRow("下载管理") { state.dialog = BrowserDialog.DOWNLOADS }
                MenuRow("用户脚本") { state.dialog = BrowserDialog.SCRIPTS }
                MenuRow("查找页面", enabled = hasPage) { state.dialog = BrowserDialog.FIND }
                MenuRow("查看源码", enabled = hasPage) { state.requestSource() }
                MenuRow("资源嗅探", enabled = hasPage) { state.requestSniff() }
                MenuRow("分享链接", enabled = hasPage) { state.shareUrl() }
                MenuRow("复制链接", enabled = hasPage) { state.copyUrl() }
                MenuRow("外部浏览器打开", enabled = hasPage) { state.openExternal() }
                Spacer(Modifier.height(6.dp))
                SwitchRow("无痕模式", state.incognito) { on ->
                    state.incognito = on
                    if (state.activeTab in state.tabs.indices) state.tabs[state.activeTab].incognito = on
                    state.vm.showMessage(if (on) "无痕模式已开：不记录历史" else "无痕模式已关")
                }
                SwitchRow("夜间模式", state.nightMode) { state.setNight(it) }
                SwitchRow("无图模式", state.noImage) { state.updateNoImage(it) }
                SwitchRow("桌面版网站", state.desktopUa) { state.updateDesktopUa(it) }
                SwitchRow("广告拦截", state.adBlock) { state.updateAdBlock(it) }
                Spacer(Modifier.height(6.dp))
                MenuRow("浏览器设置") { state.dialog = BrowserDialog.SETTINGS }
                MenuRow("清除浏览数据") {
                    state.clearBrowsingData()
                    state.dialog = BrowserDialog.NONE
                }
                MenuRow("退出浏览器") {
                    state.dialog = BrowserDialog.NONE
                    onExit()
                }
            }
        },
        confirmButton = { TextButton(onClick = { state.dialog = BrowserDialog.NONE }) { Text("关闭") } }
    )
}

@Composable
private fun BrowserTabsDialog(state: BrowserState) {
    AlertDialog(
        onDismissRequest = { state.dialog = BrowserDialog.NONE },
        title = { Text("标签页（${state.tabs.size}）") },
        text = {
            Column {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = {
                        state.newTab(false)
                        state.dialog = BrowserDialog.NONE
                    }) { Text("新建标签", fontSize = 13.sp) }
                    OutlinedButton(onClick = {
                        state.newTab(true)
                        state.dialog = BrowserDialog.NONE
                    }) { Text("无痕标签", fontSize = 13.sp) }
                }
                LazyColumn(modifier = Modifier.heightIn(max = 340.dp).padding(top = 8.dp)) {
                    itemsIndexed(state.tabs, key = { _, t -> t.id }) { idx, tab ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(
                                    if (idx == state.activeTab) Accent.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surface
                                )
                                .clickable {
                                    state.switchToTab(idx)
                                    state.dialog = BrowserDialog.NONE
                                }
                                .padding(start = 10.dp, end = 2.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = (if (tab.incognito) "🕶 " else "") + tab.title,
                                    fontSize = 13.sp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = tab.url.ifBlank { "新标签页" },
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(onClick = { state.closeTab(idx) }) {
                                Icon(Icons.Filled.Close, contentDescription = "关闭标签", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { state.dialog = BrowserDialog.NONE }) { Text("完成") } }
    )
}

@Composable
private fun BrowserBookmarksDialog(state: BrowserState) {
    val hasPage = !state.showHome && state.currentUrl.isNotBlank()
    AlertDialog(
        onDismissRequest = { state.dialog = BrowserDialog.NONE },
        title = { Text("书签") },
        text = {
            Column(modifier = Modifier.heightIn(max = 420.dp)) {
                if (state.bookmarks.isEmpty()) {
                    Text("暂无书签", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 12.dp))
                } else {
                    LazyColumn(modifier = Modifier.heightIn(max = 320.dp)) {
                        items(state.bookmarks, key = { it.url }) { bm ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        state.dialog = BrowserDialog.NONE
                                        state.load(bm.url)
                                    }
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(bm.title, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(bm.url, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                IconButton(onClick = {
                                    state.repo.removeBookmark(bm.url)
                                    state.refreshBookmarks()
                                }) {
                                    Icon(Icons.Filled.Delete, contentDescription = "删除书签", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (hasPage) {
                TextButton(onClick = {
                    state.addCurrentBookmark()
                    state.dialog = BrowserDialog.NONE
                }) { Text("添加当前页") }
            }
        },
        dismissButton = { TextButton(onClick = { state.dialog = BrowserDialog.NONE }) { Text("关闭") } }
    )
}

@Composable
private fun BrowserHistoryDialog(state: BrowserState) {
    val entries = remember { state.repo.history() }
    val fmt = remember { SimpleDateFormat("MM-dd HH:mm", Locale.getDefault()) }
    AlertDialog(
        onDismissRequest = { state.dialog = BrowserDialog.NONE },
        title = { Text("历史记录") },
        text = {
            Column(modifier = Modifier.heightIn(max = 420.dp)) {
                if (entries.isEmpty()) {
                    Text("暂无历史记录", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 12.dp))
                } else {
                    LazyColumn(modifier = Modifier.heightIn(max = 340.dp)) {
                        items(entries, key = { it.url + it.time }) { h ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        state.dialog = BrowserDialog.NONE
                                        state.load(h.url)
                                    }
                                    .padding(vertical = 8.dp)
                            ) {
                                Text(h.title, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${fmt.format(Date(h.time))} · ${h.url}", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (entries.isNotEmpty()) {
                TextButton(onClick = {
                    state.repo.clearHistory()
                    state.dialog = BrowserDialog.NONE
                    state.vm.showMessage("历史记录已清空")
                }) { Text("清空") }
            }
        },
        dismissButton = { TextButton(onClick = { state.dialog = BrowserDialog.NONE }) { Text("关闭") } }
    )
}

@Composable
private fun BrowserDownloadsDialog(state: BrowserState) {
    val downloads = remember { state.queryDownloads() }
    AlertDialog(
        onDismissRequest = { state.dialog = BrowserDialog.NONE },
        title = { Text("下载管理") },
        text = {
            Column(modifier = Modifier.heightIn(max = 420.dp)) {
                if (downloads.isEmpty()) {
                    Text("暂无下载任务", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 12.dp))
                } else {
                    LazyColumn(modifier = Modifier.heightIn(max = 340.dp)) {
                        items(downloads, key = { it.title + it.uri }) { d ->
                            val statusText = when (d.status) {
                                DownloadManager.STATUS_SUCCESSFUL -> "已完成"
                                DownloadManager.STATUS_RUNNING -> "下载中"
                                DownloadManager.STATUS_PENDING -> "等待中"
                                DownloadManager.STATUS_PAUSED -> "已暂停"
                                DownloadManager.STATUS_FAILED -> "失败"
                                else -> ""
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(enabled = d.status == DownloadManager.STATUS_SUCCESSFUL && d.uri != null) {
                                        try {
                                            val intent = Intent(Intent.ACTION_VIEW).apply {
                                                setDataAndType(Uri.parse(d.uri), "*/*")
                                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                            }
                                            state.context.startActivity(intent)
                                        } catch (_: Throwable) { state.vm.showMessage("无法打开文件") }
                                    }
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Filled.Download, contentDescription = null, tint = Accent, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(d.title, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(statusText, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
                Text("已下载文件保存在系统 Download 目录", fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 6.dp))
            }
        },
        confirmButton = { TextButton(onClick = { state.dialog = BrowserDialog.NONE }) { Text("关闭") } }
    )
}

@Composable
private fun BrowserScriptsDialog(state: BrowserState) {
    val scripts = remember { state.repo.scripts() }
    AlertDialog(
        onDismissRequest = { state.dialog = BrowserDialog.NONE },
        title = { Text("用户脚本") },
        text = {
            Column(modifier = Modifier.heightIn(max = 420.dp)) {
                if (scripts.isEmpty()) {
                    Text("暂无脚本。添加的 JS 会在每个网页加载完成后自动执行。", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(vertical = 8.dp))
                } else {
                    LazyColumn(modifier = Modifier.heightIn(max = 320.dp)) {
                        itemsIndexed(scripts) { i, s ->
                            Row(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(s.name, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface)
                                    Text(s.code, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                                IconButton(onClick = {
                                    state.repo.removeScript(i)
                                    state.dialog = BrowserDialog.NONE
                                    state.vm.showMessage("已删除脚本")
                                }) {
                                    Icon(Icons.Filled.Delete, contentDescription = "删除脚本", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { state.dialog = BrowserDialog.ADD_SCRIPT }) { Text("新建脚本") }
        },
        dismissButton = { TextButton(onClick = { state.dialog = BrowserDialog.NONE }) { Text("关闭") } }
    )
}

@Composable
private fun BrowserAddScriptDialog(state: BrowserState) {
    var name by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = { state.dialog = BrowserDialog.SCRIPTS },
        title = { Text("新建脚本") },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("脚本名称") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = code,
                    onValueChange = { code = it },
                    label = { Text("JavaScript 代码") },
                    modifier = Modifier.fillMaxWidth().height(160.dp)
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = code.isNotBlank(),
                onClick = {
                    state.repo.addScript(name, code)
                    state.dialog = BrowserDialog.SCRIPTS
                    state.vm.showMessage("脚本已保存，刷新页面后生效")
                }
            ) { Text("保存") }
        },
        dismissButton = { TextButton(onClick = { state.dialog = BrowserDialog.SCRIPTS }) { Text("取消") } }
    )
}

@Composable
private fun BrowserSourceDialog(state: BrowserState) {
    AlertDialog(
        onDismissRequest = { state.dialog = BrowserDialog.NONE },
        title = { Text("页面源码") },
        text = {
            SelectionContainer {
                Text(
                    text = state.sourceText.ifBlank { "（空）" },
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.heightIn(max = 400.dp).verticalScroll(rememberScrollState())
                )
            }
        },
        confirmButton = { TextButton(onClick = { state.dialog = BrowserDialog.NONE }) { Text("关闭") } }
    )
}

@Composable
private fun BrowserSniffDialog(state: BrowserState) {
    AlertDialog(
        onDismissRequest = { state.dialog = BrowserDialog.NONE },
        title = { Text("资源嗅探（${state.sniffUrls.size}）") },
        text = {
            Column(modifier = Modifier.heightIn(max = 420.dp)) {
                if (state.sniffUrls.isEmpty()) {
                    Text("当前页面没有发现可下载的图片/音视频资源", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    LazyColumn(modifier = Modifier.heightIn(max = 340.dp)) {
                        items(state.sniffUrls) { u ->
                            Row(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(u, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                TextButton(onClick = { state.download(u, null, null) }) { Text("下载", fontSize = 12.sp) }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { state.dialog = BrowserDialog.NONE }) { Text("关闭") } }
    )
}

@Composable
private fun BrowserFindDialog(state: BrowserState) {
    var text by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = { state.dialog = BrowserDialog.NONE },
        title = { Text("查找页面") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text("输入要查找的文字") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Row {
                TextButton(onClick = { state.findText(text) }, enabled = text.isNotBlank()) { Text("查找下一个") }
                TextButton(onClick = { state.dialog = BrowserDialog.NONE }) { Text("关闭") }
            }
        }
    )
}

@Composable
private fun BrowserSettingsDialog(state: BrowserState) {
    var uaInput by remember { mutableStateOf(state.customUa) }
    val engines = listOf("baidu" to "百度", "bing" to "Bing", "google" to "Google", "duckduckgo" to "DuckDuckGo")
    AlertDialog(
        onDismissRequest = { state.dialog = BrowserDialog.NONE },
        title = { Text("浏览器设置") },
        text = {
            Column(modifier = Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState())) {
                Text("默认搜索引擎", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface)
                Row(modifier = Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    engines.forEach { (key, label) ->
                        if (state.engine == key) {
                            Button(onClick = { state.updateEngine(key) }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)) {
                                Text(label, fontSize = 12.sp)
                            }
                        } else {
                            OutlinedButton(onClick = { state.updateEngine(key) }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)) {
                                Text(label, fontSize = 12.sp)
                            }
                        }
                    }
                }
                Text("网页字号", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(top = 14.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(top = 4.dp)) {
                    OutlinedButton(onClick = { state.updateTextZoom(state.textZoom - 10) }) { Text("－", fontSize = 16.sp) }
                    Text("${state.textZoom}%", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface)
                    OutlinedButton(onClick = { state.updateTextZoom(state.textZoom + 10) }) { Text("＋", fontSize = 16.sp) }
                }
                Text("自定义 User-Agent（留空则默认 / 桌面版切换）", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(top = 14.dp))
                OutlinedTextField(
                    value = uaInput,
                    onValueChange = { uaInput = it },
                    placeholder = { Text("Mozilla/5.0 ...", fontSize = 12.sp) },
                    modifier = Modifier.fillMaxWidth().padding(top = 6.dp)
                )
                Row(modifier = Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { state.updateCustomUa(uaInput); state.vm.showMessage("UA 已应用") }) { Text("应用", fontSize = 13.sp) }
                    OutlinedButton(onClick = { uaInput = ""; state.updateCustomUa(""); state.vm.showMessage("已恢复默认 UA") }) { Text("恢复默认", fontSize = 13.sp) }
                }
            }
        },
        confirmButton = { TextButton(onClick = { state.dialog = BrowserDialog.NONE }) { Text("完成") } }
    )
}

@Composable
private fun BrowserBarButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f),
            modifier = Modifier.size(24.dp)
        )
        Text(label, fontSize = 10.sp, color = if (enabled) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f))
    }
}
