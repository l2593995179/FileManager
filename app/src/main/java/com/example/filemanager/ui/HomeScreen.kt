package com.example.filemanager.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.AudioFile
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.StackedBarChart
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.filemanager.viewmodel.FileViewModel

@Composable
fun HomeScreen(vm: FileViewModel, onFeature: (String) -> Unit, onCategory: (String) -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        MediaRow(onCategory)
        StorageCard(vm)
        FeatureGrid(onFeature)
    }
}

@Composable
private fun MediaRow(onCategory: (String) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        MediaCard("相册", Icons.Filled.Image, Color(0xFF378AFF), Modifier.weight(1f)) { onCategory("images") }
        MediaCard("视频", Icons.Filled.Movie, Color(0xFFFFA32F), Modifier.weight(1f)) { onCategory("videos") }
        MediaCard("音频", Icons.Filled.AudioFile, Color(0xFF93F03B), Modifier.weight(1f)) { onCategory("audios") }
        MediaCard("文档", Icons.Filled.Description, Color(0xFF2563EB), Modifier.weight(1f)) { onCategory("docs") }
    }
}

@Composable
private fun MediaCard(label: String, icon: ImageVector, tint: Color, modifier: Modifier, onClick: () -> Unit) {
    Column(
        modifier = modifier
            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(14.dp))
            .padding(vertical = 16.dp, horizontal = 8.dp)
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .background(tint.copy(alpha = 0.15f), RoundedCornerShape(12.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = label, tint = tint, modifier = Modifier.size(26.dp))
        }
        Text(label, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(top = 10.dp))
    }
}

@Composable
private fun StorageCard(vm: FileViewModel) {
    val info = vm.storageInfo.value
    val valid = info.valid
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(14.dp))
            .padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Folder, contentDescription = null, tint = Accent, modifier = Modifier.size(22.dp))
            Text(" 内部共享存储", fontSize = 15.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
            if (valid) {
                Text("已用 ${info.usedPercent}%", fontSize = 12.sp, color = Accent)
            }
        }
        if (!valid) {
            Text(
                "存储信息获取失败",
                fontSize = 14.sp,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(top = 12.dp)
            )
            Text(
                "无法读取存储容量数据，点击重试",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp)
            )
            androidx.compose.material3.OutlinedButton(
                onClick = { vm.refresh() },
                modifier = Modifier.padding(top = 8.dp)
            ) { Text("重新获取") }
        } else {
            LinearProgressIndicator(
                progress = { info.usedRatio },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
                color = Accent,
                trackColor = MaterialTheme.colorScheme.surfaceVariant
            )
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("已用 ${vm.repo.humanSize(info.used)}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface)
                Text("剩余 ${vm.repo.humanSize(info.free)}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("共 ${vm.repo.humanSize(info.total)}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun FeatureGrid(onFeature: (String) -> Unit) {
    val features = listOf(
        Triple("browser", Icons.Filled.Public, "浏览器"),
        Triple("http", Icons.Filled.Dns, "HTTP 服务"),
        Triple("scan", Icons.Filled.QrCodeScanner, "扫一扫"),
        Triple("apps", Icons.Filled.Apps, "应用管理"),
        Triple("settings", Icons.Filled.Settings, "设置"),
        Triple("favorite", Icons.Filled.Bookmark, "收藏"),
        Triple("recent", Icons.Filled.History, "最近"),
        Triple("dual", Icons.Filled.StackedBarChart, "双窗格"),
        Triple("recycle", Icons.Filled.DeleteSweep, "回收站"),
        Triple("vault", Icons.Filled.Lock, "保险库"),
        Triple("analysis", Icons.Filled.StackedBarChart, "空间分析")
    )
    LazyVerticalGrid(columns = GridCells.Fixed(4), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        items(features.size) { i ->
            val (id, icon, label) = features[i]
            FeatureCell(icon, label) { onFeature(id) }
        }
    }
}

@Composable
private fun FeatureCell(icon: ImageVector, label: String, onClick: () -> Unit) {
    Column(
        modifier = Modifier
            .background(MaterialTheme.colorScheme.surface, RoundedCornerShape(14.dp))
            .padding(vertical = 14.dp)
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, contentDescription = label, tint = Accent, modifier = Modifier.size(26.dp))
        Text(label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(top = 8.dp))
    }
}
