package com.example.filemanager.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.filemanager.viewmodel.FileViewModel
import com.example.filemanager.viewmodel.ThemeMode

@Composable
fun SettingsScreen(vm: FileViewModel) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {
        Text("主题", fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(bottom = 4.dp))
        ThemeMode.entries.forEach { mode ->
            val label = when (mode) {
                ThemeMode.SYSTEM -> "跟随系统"
                ThemeMode.LIGHT -> "浅色"
                ThemeMode.DARK -> "深色"
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .selectable(selected = vm.themeMode.value == mode, onClick = { vm.setTheme(mode) }),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RadioButton(selected = vm.themeMode.value == mode, onClick = { vm.setTheme(mode) })
                Text(label, color = MaterialTheme.colorScheme.onSurface)
            }
        }

        Text("数据", fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(top = 24.dp, bottom = 4.dp))
        OutlinedButton(onClick = { vm.repo.clearRecent(); vm.showMessage("最近访问已清除") }) { Text("清除最近访问记录") }

        Text("关于", fontSize = 15.sp, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.padding(top = 24.dp, bottom = 4.dp))
        Text("文件管理器 v2.3（无广告）", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("包名 com.example.filemanager · minSdk 26 · targetSdk 34", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text("自研实现，未包含任何第三方广告 SDK、统计 SDK 或后台联网组件。", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp))
    }
}
