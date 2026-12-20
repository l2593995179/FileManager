package com.example.filemanager.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.filemanager.data.FileItem
import com.example.filemanager.data.FileRepository

@Composable
fun DetailsDialog(item: FileItem, onDismiss: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val repo = remember(context) { FileRepository(context) }
    var md5 by remember { mutableStateOf("计算中…") }

    LaunchedEffect(item.path) {
        md5 = if (item.isDir) "—" else try {
            kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { repo.md5(item.file) }
        } catch (_: Throwable) { "无法计算" }
    }

    val rows = listOf(
        "名称" to item.name,
        "路径" to item.path,
        "类型" to if (item.isDir) "文件夹" else item.ext.ifEmpty { "文件" },
        "大小" to if (item.isDir) "${item.file.listFiles()?.size ?: 0} 项" else repo.humanSize(item.size),
        "修改时间" to repo.formatDate(item.lastModified),
        "MD5" to md5
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("详情") },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                rows.forEach { (k, v) ->
                    Column(modifier = Modifier.padding(vertical = 6.dp)) {
                        Text(k, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(v, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("关闭") } }
    )
}
