package com.example.filemanager.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.filemanager.viewmodel.FileViewModel
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import java.net.NetworkInterface

@Composable
fun HttpServerScreen(vm: FileViewModel) {
    var ips by remember { mutableStateOf(localIps()) }
    val running = vm.httpRunning.value
    val url = if (ips.isNotEmpty()) "http://${ips.first()}:8080" else "http://<本机IP>:8080"
    val qr = remember(url, running) { if (running) generateQr(url) else null }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Top
    ) {
        Text("HTTP / WebDAV 服务端", fontSize = 18.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface)
        Text(
            if (running) "运行中" else "已停止",
            fontSize = 14.sp,
            color = if (running) Accent else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp)
        )

        if (running) {
            Text(url, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(top = 16.dp))
            Text("电脑浏览器打开上面的地址，即可下载/上传/管理文件；支持 WebDAV 客户端挂载。", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
            qr?.let {
                Image(
                    bitmap = it.asImageBitmap(),
                    contentDescription = "二维码",
                    modifier = Modifier.size(220.dp).padding(top = 16.dp)
                )
            }
        }

        if (ips.isNotEmpty()) {
            Text("本机地址：", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 16.dp))
            ips.forEach { Text(it, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface) }
        } else {
            Text("未检测到局域网 IP，请先连接 WiFi", fontSize = 13.sp, color = MaterialTheme.colorScheme.error, modifier = Modifier.padding(top = 16.dp))
        }

        Button(
            onClick = {
                if (running) vm.stopHttp() else vm.startHttp()
                ips = localIps()
            },
            modifier = Modifier.fillMaxWidth().padding(top = 24.dp)
        ) { Text(if (running) "停止服务" else "启动服务") }
        Text("端口：8080 · 共享目录：内部存储根目录", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 12.dp))
    }
}

private fun localIps(): List<String> {
    val result = mutableListOf<String>()
    try {
        val interfaces = NetworkInterface.getNetworkInterfaces()
        while (interfaces.hasMoreElements()) {
            val nif = interfaces.nextElement()
            if (!nif.isUp || nif.isLoopback) continue
            for (addr in nif.inetAddresses) {
                if (!addr.isLoopbackAddress && addr.hostAddress?.contains(':') == false) {
                    result.add(addr.hostAddress!!)
                }
            }
        }
    } catch (_: Exception) {}
    return result
}

private fun generateQr(text: String): Bitmap? {
    return try {
        val size = 480
        val matrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size)
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        for (x in 0 until size) {
            for (y in 0 until size) {
                bmp.setPixel(x, y, if (matrix[x, y]) 0xFF000000.toInt() else 0xFFFFFFFF.toInt())
            }
        }
        bmp
    } catch (_: Exception) { null }
}
