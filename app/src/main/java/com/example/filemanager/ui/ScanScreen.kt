package com.example.filemanager.ui

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.filemanager.viewmodel.FileViewModel
import com.journeyapps.barcodescanner.ScanContract
import com.journeyapps.barcodescanner.ScanOptions

private fun isHttpUrl(text: String): Boolean {
    val t = text.trim().lowercase()
    return t.startsWith("http://") || t.startsWith("https://")
}

private fun safeLaunchUri(context: Context, uri: Uri): Boolean = try {
    context.startActivity(Intent(Intent.ACTION_VIEW, uri))
    true
} catch (_: Throwable) { false }

/**
 * 扫一扫：相机权限申请 → 扫码（zxing-android-embedded）→ 链接直接进内置浏览器，普通文本可复制/搜索；
 * 支持手动输入作为兜底，无相机或权限被拒时给出说明与去设置入口。
 */
@Composable
fun ScanScreen(vm: FileViewModel) {
    val context = LocalContext.current
    var hasPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        )
    }
    var permissionDenied by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var showManual by remember { mutableStateOf(false) }
    var manualText by remember { mutableStateOf("") }
    val hasCamera = remember {
        try {
            context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA_ANY) ||
                context.packageManager.hasSystemFeature(PackageManager.FEATURE_CAMERA)
        } catch (_: Throwable) { true }
    }

    fun consume(text: String) {
        val value = text.trim()
        if (value.isEmpty()) return
        if (isHttpUrl(value)) {
            vm.openBrowserWith(value)
        } else {
            result = value
            error = null
        }
    }

    val scanLauncher = rememberLauncherForActivityResult(ScanContract()) { r ->
        val contents = r.contents
        if (!contents.isNullOrBlank()) consume(contents) else error = "未识别到二维码/条形码内容，请重试"
    }

    fun launchScan() {
        if (!hasCamera) { error = "当前设备没有可用的相机，无法扫码"; return }
        try {
            val options = ScanOptions()
                .setDesiredBarcodeFormats(ScanOptions.ALL_CODE_TYPES)
                .setPrompt("将二维码或条形码放入框内，即可自动扫描")
                .setBeepEnabled(true)
                .setOrientationLocked(false)
            scanLauncher.launch(options)
        } catch (e: Throwable) {
            error = "无法启动扫码：${e.message ?: "未知错误"}"
        }
    }

    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        hasPermission = granted
        if (granted) {
            permissionDenied = false
            launchScan()
        } else {
            permissionDenied = true
            error = "未授予相机权限，无法扫码"
        }
    }

    fun startScan() {
        error = null
        if (hasPermission) {
            launchScan()
        } else {
            permLauncher.launch(Manifest.permission.CAMERA)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Top
    ) {
        Box(
            modifier = Modifier
                .padding(top = 24.dp)
                .size(96.dp)
                .clip(RoundedCornerShape(24.dp))
                .background(Accent.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.Filled.QrCodeScanner, contentDescription = null, tint = Accent, modifier = Modifier.size(52.dp))
        }
        Text("扫一扫", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(top = 16.dp))
        Text(
            "扫描二维码或条形码：网址将直接在浏览器中打开，其他文本可复制或搜索。",
            fontSize = 13.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 6.dp)
        )

        Button(onClick = { startScan() }, modifier = Modifier.fillMaxWidth().padding(top = 24.dp)) {
            Icon(Icons.Filled.QrCodeScanner, contentDescription = null)
            Text("  开始扫描")
        }
        OutlinedButton(onClick = { showManual = true }, modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) {
            Text("手动输入内容")
        }

        if (!hasCamera) {
            InfoCard(
                text = "未检测到相机硬件，无法使用扫码功能。请使用「手动输入内容」。",
                error = true
            )
        }

        if (permissionDenied) {
            InfoCard(
                text = "相机权限被拒绝。你可以重新授权，或前往系统设置开启本应用的相机权限。",
                error = true
            )
            Row(modifier = Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = {
                        hasPermission = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
                        if (hasPermission) { permissionDenied = false; launchScan() }
                    },
                    modifier = Modifier.weight(1f)
                ) { Text("我已授权，重试") }
                Button(
                    onClick = {
                        try {
                            context.startActivity(
                                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                            )
                        } catch (_: Throwable) {}
                    },
                    modifier = Modifier.weight(1f)
                ) { Text("去设置开启") }
            }
        }

        error?.let {
            InfoCard(text = it, error = true)
        }

        result?.let { text ->
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 16.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .padding(14.dp)
            ) {
                Text("扫描结果", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                SelectionContainer {
                    Text(text, fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(top = 6.dp))
                }
                Row(modifier = Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = {
                            try {
                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                cm.setPrimaryClip(ClipData.newPlainText("扫描结果", text))
                                vm.showMessage("已复制到剪贴板")
                            } catch (_: Throwable) { vm.showMessage("复制失败") }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text(" 复制")
                    }
                    OutlinedButton(
                        onClick = {
                            val ok = safeLaunchUri(context, Uri.parse("https://www.baidu.com/s?wd=" + Uri.encode(text)))
                            if (!ok) vm.showMessage("没有可用的浏览器")
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Filled.OpenInBrowser, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text(" 搜索")
                    }
                }
            }
        }
    }

    if (showManual) {
        AlertDialog(
            onDismissRequest = { showManual = false },
            title = { Text("手动输入") },
            text = {
                OutlinedTextField(
                    value = manualText,
                    onValueChange = { manualText = it },
                    label = { Text("链接或任意文本") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    val t = manualText.trim()
                    showManual = false
                    if (t.isNotEmpty()) consume(t)
                    manualText = ""
                }) { Text("确定") }
            },
            dismissButton = { TextButton(onClick = { showManual = false }) { Text("取消") } }
        )
    }
}

@Composable
private fun InfoCard(text: String, error: Boolean = false) {
    Text(
        text = text,
        fontSize = 13.sp,
        color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp)
    )
}
