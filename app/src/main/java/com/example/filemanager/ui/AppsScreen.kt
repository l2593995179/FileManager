package com.example.filemanager.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.filemanager.ui.components.AppIcon
import com.example.filemanager.viewmodel.AppEntry
import com.example.filemanager.viewmodel.FileViewModel

@Composable
fun AppsScreen(vm: FileViewModel) {
    val context = LocalContext.current
    val apps = vm.apps.value
    if (apps.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("未找到用户应用", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    LazyColumn {
        items(apps, key = { it.packageName }) { app ->
            AppRow(
                app = app,
                vm = vm,
                onExtract = { vm.extractApk(app) },
                onShare = {
                    vm.extractApk(app) { f ->
                        if (f != null) {
                            try {
                                val uri = androidx.core.content.FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", f)
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "application/vnd.android.package-archive"
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                context.startActivity(Intent.createChooser(intent, "分享 APK"))
                            } catch (_: Exception) { vm.showMessage("无法分享此应用") }
                        }
                    }
                },
                onOpen = {
                    try {
                        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                            data = Uri.parse("package:${app.packageName}")
                        }
                        context.startActivity(intent)
                    } catch (_: Exception) { vm.showMessage("无法打开应用详情") }
                }
            )
        }
    }
}

@Composable
private fun AppRow(app: AppEntry, vm: FileViewModel, onExtract: () -> Unit, onShare: () -> Unit, onOpen: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        AppIcon(packageName = app.packageName, label = app.label, size = 44.dp)
        Column(modifier = Modifier.weight(1f).padding(horizontal = 12.dp)) {
            Text(app.label, fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${app.versionName} · ${vm.repo.humanSize(app.size)}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Column(horizontalAlignment = Alignment.End) {
            OutlinedButton(onClick = onExtract) { Text("提取", fontSize = 12.sp) }
            Row(modifier = Modifier.padding(top = 4.dp)) {
                Button(onClick = onShare, modifier = Modifier.padding(end = 4.dp)) { Text("分享", fontSize = 12.sp) }
                OutlinedButton(onClick = onOpen) { Text("详情", fontSize = 12.sp) }
            }
        }
    }
}
