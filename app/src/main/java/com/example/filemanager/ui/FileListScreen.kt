package com.example.filemanager.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.filemanager.data.FileItem
import com.example.filemanager.ui.components.FileIcon
import com.example.filemanager.viewmodel.FileViewModel
import java.io.File

@Composable
fun FileListView(vm: FileViewModel, onOpenFile: (FileItem) -> Unit) {
    val key = "list|" + vm.scrollKey()
    val state = remember(key) { LazyListState(firstVisibleItemIndex = vm.scrollIndexFor(key).coerceAtLeast(0)) }
    DisposableEffect(key) {
        onDispose { vm.saveScrollIndex(key, state.firstVisibleItemIndex) }
    }
    LazyColumn(state = state) {
        items(vm.items.value, key = { it.path }) { item ->
            FileRow(item, vm, onOpenFile)
        }
    }
}

@Composable
fun FileGridView(vm: FileViewModel, onOpenFile: (FileItem) -> Unit) {
    val key = "grid|" + vm.scrollKey()
    val state = remember(key) { LazyGridState(firstVisibleItemIndex = vm.scrollIndexFor(key).coerceAtLeast(0)) }
    DisposableEffect(key) {
        onDispose { vm.saveScrollIndex(key, state.firstVisibleItemIndex) }
    }
    LazyVerticalGrid(columns = GridCells.Fixed(4), state = state) {
        items(vm.items.value, key = { it.path }) { item ->
            FileGridCell(item, vm, onOpenFile)
        }
    }
}

@Composable
fun fileSubtitle(vm: FileViewModel, item: FileItem): String {
    val type = vm.repo.typeLabel(item)
    val size = if (item.isDir) "" else " · ${vm.repo.humanSize(item.size)}"
    val date = try { vm.repo.formatDate(item.lastModified) } catch (_: Throwable) { "" }
    return if (date.isBlank()) "$type$size" else "$type$size · $date"
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FileRow(item: FileItem, vm: FileViewModel, onOpenFile: (FileItem) -> Unit) {
    val selected = vm.selection.value.contains(item.path)
    val onSelect: () -> Unit = { vm.toggleSelect(item.path) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surface)
            .combinedClickable(
                onClick = {
                    if (vm.selection.value.isNotEmpty()) onSelect()
                    else if (item.isDir) vm.enter(item) else { vm.openItem(item); onOpenFile(item) }
                },
                onLongClick = onSelect
            )
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        FileIcon(item, size = 44.dp)
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(horizontal = 14.dp)
        ) {
            Text(
                text = item.name,
                fontSize = 15.sp,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = fileSubtitle(vm, item),
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            imageVector = if (item.isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
            contentDescription = "收藏",
            tint = if (item.isFavorite) Color(0xFFFFA32F) else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .size(22.dp)
                .clickable { vm.toggleFavorite(item) }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FileGridCell(item: FileItem, vm: FileViewModel, onOpenFile: (FileItem) -> Unit) {
    val selected = vm.selection.value.contains(item.path)
    Column(
        modifier = Modifier
            .padding(6.dp)
            .background(if (selected) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surface)
            .combinedClickable(
                onClick = {
                    if (vm.selection.value.isNotEmpty()) vm.toggleSelect(item.path)
                    else if (item.isDir) vm.enter(item) else { vm.openItem(item); onOpenFile(item) }
                },
                onLongClick = { vm.toggleSelect(item.path) }
            )
            .padding(vertical = 12.dp, horizontal = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        FileIcon(item, size = 56.dp)
        Text(
            text = item.name,
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 8.dp)
        )
    }
}

// ===================== 双窗格右侧独立窗格 =====================

@Composable
fun RightPaneList(vm: FileViewModel, onOpenFile: (FileItem) -> Unit) {
    Column(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .padding(start = 10.dp, end = 2.dp, top = 2.dp, bottom = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            val folderName = try { File(vm.rightPath.value).name.ifBlank { "/" } } catch (_: Throwable) { "/" }
            Text(
                text = "右窗格 · $folderName",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            IconButton(
                onClick = { vm.rightGoUp() },
                enabled = try { File(vm.rightPath.value).parentFile != null } catch (_: Throwable) { false },
                modifier = Modifier.size(34.dp)
            ) {
                Icon(Icons.Filled.ArrowUpward, contentDescription = "右窗格上一级", tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(18.dp))
            }
            IconButton(onClick = { vm.refreshRight() }, modifier = Modifier.size(34.dp)) {
                Icon(Icons.Filled.Refresh, contentDescription = "刷新右窗格", tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(18.dp))
            }
        }
        if (vm.rightItems.value.isEmpty()) {
            Column(
                modifier = Modifier.fillMaxSize().padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text("空文件夹", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            LazyColumn {
                items(vm.rightItems.value, key = { "R:" + it.path }) { item ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                if (item.isDir) vm.enterRight(item) else { vm.openItem(item); onOpenFile(item) }
                            }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FileIcon(item, size = 38.dp)
                        Column(modifier = Modifier.weight(1f).padding(start = 10.dp)) {
                            Text(item.name, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(fileSubtitle(vm, item), fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}
