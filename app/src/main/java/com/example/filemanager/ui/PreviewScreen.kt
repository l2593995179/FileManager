package com.example.filemanager.ui

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import coil.compose.AsyncImage
import com.example.filemanager.data.FileItem
import com.example.filemanager.data.FileRepository
import com.example.filemanager.preview.DocumentText
import com.example.filemanager.viewmodel.FileViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PreviewScreen(item: FileItem, vm: FileViewModel, onBack: () -> Unit) {
    val repo = vm.repo
    var extracted by remember { mutableStateOf(false) }

    // 视频统一走进阶播放器，并支持同目录视频上一集/下一集切换
    var current by remember { mutableStateOf(item) }
    LaunchedEffect(item.path) { current = item }
    if (FileRepository.VIDEO_EXT.contains(current.ext)) {
        val siblings = remember(vm.items.value, current.path) {
            val vids = vm.items.value.filter { !it.isDir && FileRepository.VIDEO_EXT.contains(it.ext) }
            if (vids.any { it.path == current.path }) vids else listOf(current)
        }
        val idx = siblings.indexOfFirst { it.path == current.path }
        key(current.path) {
            VideoPlayerScreen(
                item = current,
                hasPrev = idx > 0,
                hasNext = idx in 0 until siblings.size - 1,
                onPrev = { if (idx > 0) current = siblings[idx - 1] },
                onNext = { if (idx in 0 until siblings.size - 1) current = siblings[idx + 1] },
                vm = vm,
                onBack = onBack
            )
        }
        return
    }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column {
            androidx.compose.material3.TopAppBar(
                title = { Text(item.name, fontSize = 16.sp, maxLines = 1) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回") } },
                actions = {
                    if (FileRepository.ARCHIVE_EXT.contains(item.ext) && item.ext == "zip" && !extracted) {
                        TextButton(onClick = {
                            val ok = repo.extract(item.file, item.file.parentFile ?: repo.root)
                            extracted = ok
                            vm.showMessage(if (ok) "解压完成" else "解压失败")
                        }) { Text("解压") }
                    }
                }
            )
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                when {
                    FileRepository.IMAGE_EXT.contains(item.ext) -> AsyncImage(
                        model = item.file,
                        contentDescription = item.name,
                        modifier = Modifier.fillMaxSize()
                    )
                    FileRepository.AUDIO_EXT.contains(item.ext) -> AudioPreview(item)
                    item.ext == "pdf" -> PdfPreview(item)
                    item.ext in listOf("docx", "xlsx", "pptx") -> OfficePreview(item)
                    FileRepository.DOC_EXT.contains(item.ext) && item.ext !in listOf("apk", "pdf", "docx", "xlsx", "pptx") -> TextPreview(item)
                    FileRepository.ARCHIVE_EXT.contains(item.ext) -> Box(Modifier.padding(24.dp)) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("压缩包", fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurface)
                            Text("点击右上角「解压」可解压到当前目录", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
                        }
                    }
                    else -> Box(Modifier.padding(24.dp)) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                            Text("暂不支持预览此类型", color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(item.ext.ifEmpty { "" }, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PdfPreview(item: FileItem) {
    var pages by remember(item.path) { mutableStateOf<List<Bitmap>?>(null) }
    LaunchedEffect(item.path) {
        val rendered = withContext(Dispatchers.IO) { renderPdf(item) }
        pages = rendered
    }
    val list = pages
    if (list == null) {
        Text("正在解析 PDF…", color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    if (list.isEmpty()) {
        Text("PDF 解析失败或已加密", color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        list.forEachIndexed { i, bmp ->
            Text("第 ${i + 1} 页 / 共 ${list.size} 页", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(4.dp))
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = "第 ${i + 1} 页",
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)
            )
        }
    }
}

private fun renderPdf(item: FileItem): List<Bitmap> {
    val result = mutableListOf<Bitmap>()
    return try {
        val pfd = ParcelFileDescriptor.open(item.file, ParcelFileDescriptor.MODE_READ_ONLY)
        PdfRenderer(pfd).use { renderer ->
            val count = minOf(renderer.pageCount, 10)
            for (i in 0 until count) {
                renderer.openPage(i).use { page ->
                    val scale = 1.5f
                    val w = (page.width * scale).toInt().coerceAtLeast(1)
                    val h = (page.height * scale).toInt().coerceAtLeast(1)
                    val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                    bmp.eraseColor(android.graphics.Color.WHITE)
                    page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    result.add(bmp)
                }
            }
        }
        result
    } catch (_: Exception) { result }
}

@Composable
private fun OfficePreview(item: FileItem) {
    var text by remember(item.path) { mutableStateOf<String?>(null) }
    LaunchedEffect(item.path) {
        text = withContext(Dispatchers.IO) { DocumentText.extract(item.file) }
    }
    val content = text
    if (content == null) {
        Text("正在解析文档…", color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    if (content.isBlank()) {
        Text("未能提取到文本内容", color = MaterialTheme.colorScheme.onSurfaceVariant)
        return
    }
    Text(
        text = content,
        fontSize = 13.sp,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    )
}

@Composable
private fun AudioPreview(item: FileItem) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val player = remember { android.media.MediaPlayer.create(context, android.net.Uri.fromFile(item.file)) }
    var duration by remember { mutableStateOf(player?.duration ?: 0) }
    Column(modifier = Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(item.name, fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurface)
        Text("时长 ${duration / 1000} 秒", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
        androidx.compose.material3.Button(onClick = { player?.start() }, modifier = Modifier.padding(top = 16.dp)) { Text("播放") }
        androidx.compose.material3.Button(onClick = { player?.pause() }, modifier = Modifier.padding(top = 8.dp)) { Text("暂停") }
    }
}

@Composable
private fun TextPreview(item: FileItem) {
    var text by remember(item.path) { mutableStateOf<String?>(null) }
    LaunchedEffect(item.path) {
        text = withContext(Dispatchers.IO) {
            try {
                if (item.file.length() > 512 * 1024) "文件过大，仅支持小文本预览"
                else item.file.readText().take(20000)
            } catch (_: Throwable) { "无法读取文本" }
        }
    }
    val content = text ?: "正在读取…"
    Text(
        text = content,
        fontSize = 13.sp,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    )
}
