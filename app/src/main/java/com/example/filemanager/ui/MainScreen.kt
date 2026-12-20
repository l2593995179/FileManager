package com.example.filemanager.ui

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckBox
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.ContentPaste
import androidx.compose.material.icons.filled.CopyAll
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Sort
import androidx.compose.material.icons.filled.StackedBarChart
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.ViewList
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.Snackbar
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.filemanager.data.FileItem
import com.example.filemanager.viewmodel.FileViewModel
import com.example.filemanager.viewmodel.Screen
import com.example.filemanager.viewmodel.Tab as VmTab
import com.example.filemanager.viewmodel.ViewMode
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

private data class DrawerEntry(val key: String, val label: String, val icon: ImageVector)

private val drawerEntries = listOf(
    DrawerEntry("home", "首页", Icons.Filled.Home),
    DrawerEntry("files", "文件管理", Icons.Filled.Folder),
    DrawerEntry("storage", "存储", Icons.Filled.Storage),
    DrawerEntry("cat:images", "图片", Icons.Filled.Image),
    DrawerEntry("cat:videos", "视频", Icons.Filled.Movie),
    DrawerEntry("cat:audios", "音频", Icons.Filled.AudioFile),
    DrawerEntry("cat:docs", "文档", Icons.Filled.Description),
    DrawerEntry("cat:download", "下载", Icons.Filled.Download),
    DrawerEntry("browser", "浏览器", Icons.Filled.Public),
    DrawerEntry("http", "HTTP 文件共享", Icons.Filled.Dns),
    DrawerEntry("scan", "扫一扫", Icons.Filled.QrCodeScanner),
    DrawerEntry("vault", "保险库", Icons.Filled.Lock),
    DrawerEntry("apps", "应用管理", Icons.Filled.Apps),
    DrawerEntry("favorite", "收藏", Icons.Filled.Bookmark),
    DrawerEntry("recent", "最近", Icons.Filled.History),
    DrawerEntry("recycle", "回收站", Icons.Filled.DeleteSweep),
    DrawerEntry("analysis", "空间分析", Icons.Filled.StackedBarChart),
    DrawerEntry("settings", "设置", Icons.Filled.Settings)
)

private fun currentDrawerKey(vm: FileViewModel): String = when (vm.screen.value) {
    Screen.MAIN -> when {
        vm.tab.value == VmTab.HOME -> "home"
        vm.categoryKey.value != null -> "cat:${vm.categoryKey.value}"
        else -> "files"
    }
    Screen.BROWSER -> "browser"
    Screen.SCAN -> "scan"
    Screen.HTTP -> "http"
    Screen.VAULT -> "vault"
    Screen.APPS -> "apps"
    Screen.FAVORITE -> "favorite"
    Screen.RECENT -> "recent"
    Screen.RECYCLE -> "recycle"
    Screen.ANALYSIS -> "analysis"
    Screen.SETTINGS -> "settings"
    else -> "files"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScreen(vm: FileViewModel) {
    val context = LocalContext.current
    var previewFile by remember { mutableStateOf<FileItem?>(null) }
    var detailsFile by remember { mutableStateOf<FileItem?>(null) }
    var showNewFolder by remember { mutableStateOf(false) }
    var showNewFile by remember { mutableStateOf(false) }
    var showRename by remember { mutableStateOf(false) }
    var showBatchRename by remember { mutableStateOf(false) }
    var showSort by remember { mutableStateOf(false) }
    var showEmptyRecycleConfirm by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var purgeTargets by remember { mutableStateOf<List<FileItem>>(emptyList()) }
    var pendingPasteTarget by remember { mutableStateOf<File?>(null) }
    var pasteConflictNames by remember { mutableStateOf<List<String>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }

    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val openDrawer: () -> Unit = { scope.launch { drawerState.open() } }
    val closeDrawer: () -> Unit = { scope.launch { drawerState.close() } }

    fun handleDrawerItem(key: String) {
        closeDrawer()
        when {
            key == "home" -> {
                vm.openScreen(Screen.MAIN)
                vm.tab.value = VmTab.HOME
            }
            key == "files" -> {
                vm.currentPath.value = vm.repo.root.absolutePath
                vm.openScreen(Screen.MAIN)
                vm.tab.value = VmTab.FILES
            }
            key == "storage" -> {
                vm.openScreen(Screen.MAIN)
                vm.tab.value = VmTab.HOME
            }
            key.startsWith("cat:") -> {
                vm.openCategory(key.removePrefix("cat:"))
            }
            key == "browser" -> vm.openBrowserWith(null)
            key == "http" -> vm.openScreen(Screen.HTTP)
            key == "scan" -> vm.openScreen(Screen.SCAN)
            key == "vault" -> vm.openScreen(Screen.VAULT)
            key == "apps" -> vm.openScreen(Screen.APPS)
            key == "favorite" -> vm.openScreen(Screen.FAVORITE)
            key == "recent" -> vm.openScreen(Screen.RECENT)
            key == "recycle" -> vm.openScreen(Screen.RECYCLE)
            key == "analysis" -> vm.openScreen(Screen.ANALYSIS)
            key == "settings" -> vm.openScreen(Screen.SETTINGS)
        }
    }

    fun handleBack() {
        when {
            busyActive(vm) -> return
            searching -> searching = false
            vm.screen.value != Screen.MAIN -> {
                if (vm.screen.value == Screen.VAULT) vm.lockVault()
                vm.openScreen(Screen.MAIN)
            }
            vm.tab.value == VmTab.FILES -> {
                if (!vm.goUp()) vm.tab.value = VmTab.HOME
            }
            else -> {
                // 主页标签点顶部返回：切到文件列表根目录
                vm.tab.value = VmTab.FILES
                vm.currentPath.value = vm.repo.root.absolutePath
                vm.categoryKey.value = null
                vm.selection.value = emptySet()
                vm.refresh()
            }
        }
    }

    fun handlePaste() {
        val target = vm.currentFile()
        val conflicts = vm.pasteConflicts(target)
        if (conflicts.isNotEmpty()) {
            pendingPasteTarget = target
            pasteConflictNames = conflicts
        } else {
            vm.paste(target)
        }
    }

    // 自动清除消息
    val msg = vm.message.value
    LaunchedEffect(msg) {
        if (msg != null) { delay(2800); vm.clearMessage() }
    }

    val isSubScreen = vm.screen.value == Screen.APPS || vm.screen.value == Screen.SETTINGS ||
        vm.screen.value == Screen.HTTP || vm.screen.value == Screen.SCAN
    val vaultLocked = vm.screen.value == Screen.VAULT && !vm.vaultUnlocked.value

    // 返回键：优先关闭预览/弹窗 → 关闭搜索 → 退出子页面 → 目录上一级（历史栈）→ 文件标签回主页 → 交还系统
    BackHandler(
        enabled = previewFile != null || detailsFile != null || searching || showSort || showNewFolder || showNewFile ||
            showRename || showBatchRename || showDeleteConfirm || showEmptyRecycleConfirm || purgeTargets.isNotEmpty() ||
            pasteConflictNames.isNotEmpty() ||
            (vm.screen.value != Screen.MAIN && vm.screen.value != Screen.BROWSER) ||
            (vm.screen.value == Screen.MAIN && vm.tab.value == VmTab.FILES)
    ) {
        when {
            previewFile != null -> previewFile = null
            detailsFile != null -> detailsFile = null
            showSort -> showSort = false
            showNewFolder -> showNewFolder = false
            showNewFile -> showNewFile = false
            showRename -> showRename = false
            showBatchRename -> showBatchRename = false
            showDeleteConfirm -> showDeleteConfirm = false
            showEmptyRecycleConfirm -> showEmptyRecycleConfirm = false
            purgeTargets.isNotEmpty() -> purgeTargets = emptyList()
            pasteConflictNames.isNotEmpty() -> { pasteConflictNames = emptyList(); pendingPasteTarget = null }
            else -> handleBack()
        }
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        gesturesEnabled = previewFile == null && vm.screen.value != Screen.BROWSER,
        drawerContent = {
            ModalDrawerSheet {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.08f))
                        .padding(start = 18.dp, top = 26.dp, bottom = 16.dp, end = 18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(Accent),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Filled.Folder, contentDescription = null, tint = Color.White, modifier = Modifier.size(30.dp))
                    }
                    Column(modifier = Modifier.padding(start = 14.dp)) {
                        Text("文件管理器", fontSize = 19.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                        Text("v2.2 · 本地文件管理 · 无广告", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 2.dp))
                    }
                }
                HorizontalDivider()
                val selectedKey = currentDrawerKey(vm)
                LazyColumn(modifier = Modifier.fillMaxSize()) {
                    items(drawerEntries, key = { it.key }) { entry ->
                        val selected = entry.key == selectedKey
                        NavigationDrawerItem(
                            label = {
                                Text(
                                    entry.label,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                                    fontSize = 15.sp
                                )
                            },
                            selected = selected,
                            onClick = { handleDrawerItem(entry.key) },
                            icon = { Icon(entry.icon, contentDescription = entry.label) },
                            colors = NavigationDrawerItemDefaults.colors(
                                selectedContainerColor = Accent.copy(alpha = 0.15f),
                                selectedIconColor = Accent,
                                selectedTextColor = Accent
                            ),
                            modifier = Modifier.padding(NavigationDrawerItemDefaults.ItemPadding).padding(vertical = 1.dp)
                        )
                    }
                }
            }
        }
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.fillMaxSize()) {
                if (vm.screen.value == Screen.BROWSER) {
                    BrowserScreen(
                        vm = vm,
                        initialUrl = vm.pendingBrowserUrl.value,
                        onExit = { vm.pendingBrowserUrl.value = null; vm.openScreen(Screen.MAIN) }
                    )
                } else if (isSubScreen || vaultLocked) {
                    SubScreen(title = barTitle(vm), onBack = {
                        if (vm.screen.value == Screen.VAULT) vm.lockVault()
                        vm.openScreen(Screen.MAIN)
                    }, onMenu = openDrawer) {
                        when (vm.screen.value) {
                            Screen.APPS -> AppsScreen(vm)
                            Screen.SETTINGS -> SettingsScreen(vm)
                            Screen.HTTP -> HttpServerScreen(vm)
                            Screen.SCAN -> ScanScreen(vm)
                            else -> VaultScreen(vm)
                        }
                    }
                } else {
                    TopBar(
                        vm = vm,
                        searching = searching,
                        onMenu = openDrawer,
                        onSearchToggle = { searching = it },
                        onNewFolder = { showNewFolder = true },
                        onNewFile = { showNewFile = true },
                        onSort = { showSort = true },
                        onForward = { vm.goForward() },
                        onBack = { handleBack() }
                    )

                    if (vm.screen.value == Screen.MAIN) {
                        TabRow(
                            selectedTabIndex = if (vm.tab.value == VmTab.HOME) 0 else 1,
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = Color.White
                        ) {
                            Tab(selected = vm.tab.value == VmTab.HOME, onClick = { vm.tab.value = VmTab.HOME }, text = { Text("主页", fontSize = 14.sp) })
                            Tab(selected = vm.tab.value == VmTab.FILES, onClick = { vm.tab.value = VmTab.FILES }, text = { Text("文件", fontSize = 14.sp) })
                        }
                    }

                    Box(modifier = Modifier.weight(1f)) {
                        if (vm.screen.value == Screen.MAIN && vm.tab.value == VmTab.HOME) {
                            HomeScreen(
                                vm = vm,
                                onFeature = { feature -> handleFeature(vm, feature) },
                                onCategory = { vm.openCategory(it) }
                            )
                        } else if (vm.dualPane.value && vm.screen.value == Screen.MAIN) {
                            DualPaneContent(vm, onOpenFile = { previewFile = it })
                        } else {
                            FileList(vm, onOpenFile = { previewFile = it })
                        }
                    }

                    BottomToolbar(
                        vm = vm,
                        onDetails = { detailsFile = vm.selectedItems().firstOrNull() },
                        onRename = { showRename = true },
                        onBatchRename = { showBatchRename = true },
                        onShare = { shareSelected(context, vm) },
                        onVault = { vm.moveToVault(vm.selectedItems()) },
                        onEmptyRecycle = { showEmptyRecycleConfirm = true },
                        onDelete = { showDeleteConfirm = true },
                        onPurge = { targets -> purgeTargets = targets },
                        onPaste = { handlePaste() }
                    )
                }
            }

            // 底部消息提示
            if (msg != null) {
                Snackbar(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(16.dp)
                ) { Text(msg) }
            }

            // 操作进行中遮罩（防重复点击）
            val busyLabel = vm.busy.value
            if (busyLabel != null) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.35f))
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { },
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        modifier = Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.surface)
                            .padding(horizontal = 28.dp, vertical = 22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        CircularProgressIndicator(color = Accent, strokeWidth = 3.dp, modifier = Modifier.size(36.dp))
                        Text(busyLabel, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(top = 12.dp))
                    }
                }
            }
        }

        previewFile?.let { item ->
            PreviewScreen(item = item, vm = vm, onBack = { previewFile = null })
        }
        detailsFile?.let { item ->
            DetailsDialog(item = item, onDismiss = { detailsFile = null })
        }
        if (showNewFolder) NewNameDialog(title = "新建文件夹", placeholder = "文件夹名称", onConfirm = { vm.newFolder(it); showNewFolder = false }, onDismiss = { showNewFolder = false })
        if (showNewFile) NewNameDialog(title = "新建文件", placeholder = "文件名称", onConfirm = { vm.newFile(it); showNewFile = false }, onDismiss = { showNewFile = false })
        if (showRename) NewNameDialog(title = "重命名", placeholder = "新名称", onConfirm = { vm.renameSelected(it); showRename = false }, onDismiss = { showRename = false })
        if (showBatchRename) BatchRenameDialog(vm = vm, onDismiss = { showBatchRename = false })
        if (showSort) SortDialog(vm = vm, onDismiss = { showSort = false })

        // 删除确认
        if (showDeleteConfirm) {
            val count = vm.selection.value.size
            AlertDialog(
                onDismissRequest = { showDeleteConfirm = false },
                title = { Text("删除确认") },
                text = { Text("确定将选中的 $count 项移入回收站吗？移入后可在回收站还原。") },
                confirmButton = {
                    TextButton(onClick = { showDeleteConfirm = false; vm.deleteSelected() }) { Text("移入回收站") }
                },
                dismissButton = { TextButton(onClick = { showDeleteConfirm = false }) { Text("取消") } }
            )
        }

        // 回收站彻底删除确认
        if (purgeTargets.isNotEmpty()) {
            AlertDialog(
                onDismissRequest = { purgeTargets = emptyList() },
                title = { Text("彻底删除确认") },
                text = { Text("将永久删除 ${purgeTargets.size} 项（${purgeTargets.take(3).joinToString("、") { it.name }}${if (purgeTargets.size > 3) " 等" else ""}），删除后无法恢复。") },
                confirmButton = {
                    TextButton(onClick = {
                        val list = purgeTargets
                        purgeTargets = emptyList()
                        list.forEach { vm.purgeRecycle(it.path) }
                        vm.clearSelection()
                    }) { Text("彻底删除", color = MaterialTheme.colorScheme.error) }
                },
                dismissButton = { TextButton(onClick = { purgeTargets = emptyList() }) { Text("取消") } }
            )
        }

        // 清空回收站确认
        if (showEmptyRecycleConfirm) {
            AlertDialog(
                onDismissRequest = { showEmptyRecycleConfirm = false },
                title = { Text("清空回收站") },
                text = { Text("回收站内文件将被彻底删除，无法恢复。") },
                confirmButton = { TextButton(onClick = { vm.emptyRecycle(); showEmptyRecycleConfirm = false }) { Text("清空") } },
                dismissButton = { TextButton(onClick = { showEmptyRecycleConfirm = false }) { Text("取消") } }
            )
        }

        // 粘贴覆盖确认
        if (pasteConflictNames.isNotEmpty() && pendingPasteTarget != null) {
            val target = pendingPasteTarget!!
            AlertDialog(
                onDismissRequest = { pasteConflictNames = emptyList(); pendingPasteTarget = null },
                title = { Text("覆盖确认") },
                text = {
                    Text("目标目录已存在同名项目：\n${pasteConflictNames.take(8).joinToString("\n")}${if (pasteConflictNames.size > 8) "\n…等 ${pasteConflictNames.size} 项" else ""}\n\n覆盖后原文件将被替换且无法恢复，是否覆盖？")
                },
                confirmButton = {
                    TextButton(onClick = {
                        pasteConflictNames = emptyList()
                        pendingPasteTarget = null
                        vm.paste(target, overwrite = true)
                    }) { Text("覆盖", color = MaterialTheme.colorScheme.error) }
                },
                dismissButton = {
                    TextButton(onClick = {
                        pasteConflictNames = emptyList()
                        pendingPasteTarget = null
                        vm.paste(target, overwrite = false)
                    }) { Text("保留两者（自动改名）") }
                }
            )
        }
    }
}

private fun busyActive(vm: FileViewModel): Boolean = vm.busy.value != null

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SubScreen(title: String, onBack: () -> Unit, onMenu: () -> Unit, content: @Composable () -> Unit) {
    Column(modifier = Modifier.fillMaxSize()) {
        TopAppBar(
            title = { Text(title, fontSize = 17.sp, fontWeight = FontWeight.Medium) },
            navigationIcon = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onMenu) { Icon(Icons.Filled.Menu, contentDescription = "侧边栏", tint = Color.White) }
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回", tint = Color.White) }
                }
            },
            colors = androidx.compose.material3.TopAppBarDefaults.topAppBarColors(
                containerColor = MaterialTheme.colorScheme.primary,
                titleContentColor = Color.White,
                actionIconContentColor = Color.White
            )
        )
        Box(modifier = Modifier.weight(1f)) { content() }
    }
}

@Composable
private fun FileList(vm: FileViewModel, onOpenFile: (FileItem) -> Unit) {
    if (vm.viewMode.value == ViewMode.LIST) FileListView(vm, onOpenFile) else FileGridView(vm, onOpenFile)
}

/** 双窗格真双栏：宽屏左右并排，窄屏（<600dp）切单栏 + 左右切换按钮。 */
@Composable
private fun DualPaneContent(vm: FileViewModel, onOpenFile: (FileItem) -> Unit) {
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        if (maxWidth < 600.dp) {
            var rightActive by remember { mutableStateOf(false) }
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.Center
                ) {
                    PaneSwitch("左窗格", !rightActive, Modifier.weight(1f)) { rightActive = false }
                    Box(Modifier.width(6.dp))
                    PaneSwitch("右窗格", rightActive, Modifier.weight(1f)) { rightActive = true }
                }
                Box(modifier = Modifier.weight(1f)) {
                    if (rightActive) RightPaneList(vm, onOpenFile) else FileList(vm, onOpenFile)
                }
            }
        } else {
            Row(modifier = Modifier.fillMaxSize()) {
                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    FileList(vm, onOpenFile)
                }
                Box(modifier = Modifier.width(1.dp).fillMaxHeight().background(MaterialTheme.colorScheme.outlineVariant))
                Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                    RightPaneList(vm, onOpenFile)
                }
            }
        }
    }
}

@Composable
private fun PaneSwitch(label: String, active: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(if (active) Accent else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(label, fontSize = 13.sp, color = if (active) Color.White else MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = if (active) FontWeight.Bold else FontWeight.Normal)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TopBar(
    vm: FileViewModel,
    searching: Boolean,
    onMenu: () -> Unit,
    onSearchToggle: (Boolean) -> Unit,
    onNewFolder: () -> Unit,
    onNewFile: () -> Unit,
    onSort: () -> Unit,
    onForward: () -> Unit,
    onBack: () -> Unit
) {
    TopAppBar(
        title = {
            if (searching) {
                TextField(
                    value = vm.searchQuery.value,
                    onValueChange = { vm.searchQuery.value = it; vm.refresh() },
                    placeholder = { Text("搜索", fontSize = 14.sp) },
                    singleLine = true
                )
            } else {
                Text(barTitle(vm), fontSize = 17.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            }
        },
        navigationIcon = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onMenu) { Icon(Icons.Filled.Menu, contentDescription = "侧边栏", tint = Color.White) }
                IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回", tint = Color.White) }
            }
        },
        actions = {
            if (vm.screen.value == Screen.MAIN && vm.canGoForward.value) {
                IconButton(onClick = onForward) { Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "前进", tint = Color.White) }
            }
            if (vm.screen.value == Screen.RECYCLE && vm.items.value.isNotEmpty()) {
                IconButton(onClick = { vm.items.value.forEach { vm.restoreRecycle(it.path) } }) { Icon(Icons.Filled.Restore, contentDescription = "全部还原", tint = Color.White) }
            }
            IconButton(onClick = { onSearchToggle(!searching) }) { Icon(Icons.Filled.Search, contentDescription = "搜索", tint = Color.White) }
            if (vm.screen.value == Screen.MAIN) {
                IconButton(onClick = onNewFolder) { Icon(Icons.Filled.CreateNewFolder, contentDescription = "新建文件夹", tint = Color.White) }
                IconButton(onClick = onNewFile) { Icon(Icons.Filled.Description, contentDescription = "新建文件", tint = Color.White) }
                IconButton(onClick = onSort) { Icon(Icons.Filled.Sort, contentDescription = "排序", tint = Color.White) }
                IconButton(onClick = { vm.viewMode.value = if (vm.viewMode.value == ViewMode.LIST) ViewMode.GRID else ViewMode.LIST }) {
                    Icon(if (vm.viewMode.value == ViewMode.LIST) Icons.Filled.GridView else Icons.Filled.ViewList, contentDescription = "视图", tint = Color.White)
                }
            }
        },
        colors = androidx.compose.material3.TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.primary,
            titleContentColor = Color.White,
            actionIconContentColor = Color.White
        )
    )
}

private fun barTitle(vm: FileViewModel): String = when (vm.screen.value) {
    Screen.MAIN -> if (vm.categoryKey.value != null) when (vm.categoryKey.value) {
        "images" -> "图片"
        "videos" -> "视频"
        "audios" -> "音频"
        "docs" -> "文档"
        "download" -> "下载"
        else -> vm.currentFile().name
    } else vm.currentFile().name.ifEmpty { "存储" }
    Screen.FAVORITE -> "收藏"
    Screen.RECENT -> "最近访问"
    Screen.RECYCLE -> "回收站"
    Screen.VAULT -> "私密保险库"
    Screen.ANALYSIS -> "空间分析"
    Screen.APPS -> "应用管理"
    Screen.SETTINGS -> "设置"
    Screen.HTTP -> "HTTP 服务"
    Screen.BROWSER -> "浏览器"
    Screen.SCAN -> "扫一扫"
}

@Composable
private fun BottomToolbar(
    vm: FileViewModel,
    onDetails: () -> Unit,
    onRename: () -> Unit,
    onBatchRename: () -> Unit,
    onShare: () -> Unit,
    onVault: () -> Unit,
    onEmptyRecycle: () -> Unit,
    onDelete: () -> Unit,
    onPurge: (List<FileItem>) -> Unit,
    onPaste: () -> Unit
) {
    val sel = vm.selection.value.isNotEmpty()
    val enabled = vm.busy.value == null
    Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 2.dp) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            when {
                vm.screen.value == Screen.RECYCLE -> {
                    val selItems = vm.selectedItems()
                    ToolIcon(Icons.Filled.Restore, "还原", enabled = enabled) { selItems.forEach { vm.restoreRecycle(it.path) }; vm.clearSelection() }
                    ToolIcon(Icons.Filled.Delete, "彻底删除", enabled = enabled) { if (selItems.isNotEmpty()) onPurge(selItems) }
                    ToolIcon(Icons.Filled.CheckBox, "全选", enabled = enabled) { vm.items.value.forEach { vm.toggleSelect(it.path) } }
                    ToolIcon(Icons.Filled.DeleteSweep, "清空", enabled = enabled) { onEmptyRecycle() }
                }
                vm.screen.value == Screen.VAULT -> {
                    if (vm.vaultUnlocked.value) {
                        val selItems = vm.selectedItems()
                        ToolIcon(Icons.Filled.Restore, "还原到根目录", enabled = enabled) { selItems.forEach { vm.restoreFromVault(it.name) }; vm.clearSelection() }
                        ToolIcon(Icons.Filled.CheckBox, "全选", enabled = enabled) { vm.items.value.forEach { vm.toggleSelect(it.path) } }
                        ToolIcon(Icons.Filled.Lock, "锁定", enabled = enabled) { vm.lockVault() }
                    }
                }
                sel -> {
                    ToolIcon(Icons.Filled.CopyAll, "复制", enabled = enabled) { vm.copySelected() }
                    ToolIcon(Icons.Filled.ContentCut, "剪切", enabled = enabled) { vm.cutSelected() }
                    ToolIcon(Icons.Filled.DriveFileRenameOutline, "重命名", enabled = enabled && vm.selection.value.size == 1) { onRename() }
                    ToolIcon(Icons.Filled.Lock, "保险库", enabled = enabled) { onVault() }
                    ToolIcon(Icons.Filled.FolderZip, "压缩", enabled = enabled) { vm.compressSelected() }
                    ToolIcon(Icons.Filled.Share, "分享", enabled = enabled) { onShare() }
                    ToolIcon(Icons.Filled.Delete, "删除", enabled = enabled) { onDelete() }
                    ToolIcon(Icons.Filled.Check, "取消", enabled = enabled) { vm.clearSelection() }
                }
                else -> {
                    ToolIcon(Icons.Filled.CheckBox, "全选", enabled = enabled) { vm.items.value.forEach { vm.toggleSelect(it.path) } }
                    ToolIcon(Icons.Filled.ContentPaste, "粘贴", enabled = enabled && vm.clipboard.value.isNotEmpty()) { onPaste() }
                    ToolIcon(Icons.Filled.DriveFileRenameOutline, "批量重命名", enabled = enabled && vm.items.value.isNotEmpty() && vm.screen.value == Screen.MAIN) {
                        vm.items.value.forEach { vm.toggleSelect(it.path) }; onBatchRename()
                    }
                    ToolIcon(Icons.Filled.Info, "详情", enabled = enabled && vm.items.value.isNotEmpty()) { vm.items.value.firstOrNull()?.let { onDetails() } }
                }
            }
        }
    }
}

@Composable
private fun ToolIcon(icon: ImageVector, label: String, enabled: Boolean = true, onClick: () -> Unit) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 2.dp)) {
        IconButton(onClick = onClick, enabled = enabled) {
            Icon(icon, contentDescription = label, tint = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f))
        }
        Text(label, fontSize = 10.sp, color = if (enabled) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f), maxLines = 1)
    }
}

private fun handleFeature(vm: FileViewModel, feature: String) {
    when (feature) {
        "favorite" -> vm.openScreen(Screen.FAVORITE)
        "recent" -> vm.openScreen(Screen.RECENT)
        "recycle" -> vm.openScreen(Screen.RECYCLE)
        "vault" -> vm.openScreen(Screen.VAULT)
        "analysis" -> vm.openScreen(Screen.ANALYSIS)
        "apps" -> vm.openScreen(Screen.APPS)
        "settings" -> vm.openScreen(Screen.SETTINGS)
        "http" -> vm.openScreen(Screen.HTTP)
        "dual" -> {
            val turningOn = !vm.dualPane.value
            vm.dualPane.value = turningOn
            vm.tab.value = VmTab.FILES
            if (turningOn) {
                vm.rightPath.value = vm.currentPath.value
                vm.refreshRight()
                vm.showMessage("双窗格已开启")
            } else {
                vm.showMessage("双窗格已关闭")
            }
        }
        "scan" -> vm.openScreen(Screen.SCAN)
        "browser" -> vm.openBrowserWith(null)
    }
}

private fun shareSelected(context: android.content.Context, vm: FileViewModel) {
    val items = vm.selectedItems()
    if (items.isEmpty()) return
    if (items.size == 1) {
        val uri = androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", items.first().file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "*/*"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "分享"))
    } else {
        val uris = items.map { androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", it.file) }
        val intent = Intent(Intent.ACTION_SEND_MULTIPLE).apply {
            type = "*/*"
            putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "分享"))
    }
}
