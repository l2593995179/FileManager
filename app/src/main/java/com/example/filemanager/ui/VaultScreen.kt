package com.example.filemanager.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.filemanager.viewmodel.FileViewModel

/**
 * 保险库：未设 PIN 时引导设置；已设 PIN 且未解锁时要求输入。
 * 解锁后由 MainScreen 渲染文件列表 + 底栏操作。
 * 密码错误只提示重试，不限次数、不锁定；不提供“清空保险库”入口。
 */
@Composable
fun VaultScreen(vm: FileViewModel) {
    if (vm.vaultUnlocked.value) {
        VaultFileList(vm)
        return
    }
    var pin by remember { mutableStateOf("") }
    var confirm by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val hasPin = vm.hasVaultPin()

    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(Icons.Filled.Lock, contentDescription = null, tint = Accent, modifier = Modifier.padding(bottom = 16.dp))
        Text(if (hasPin) "输入保险库密码" else "设置保险库密码（至少 4 位数字）", fontSize = 17.sp, color = MaterialTheme.colorScheme.onSurface)

        if (!hasPin) {
            Text(
                "请牢记密码：系统只保存加密后的校验值，不保存明文。",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp)
            )
        }

        OutlinedTextField(
            value = pin,
            onValueChange = { if (it.length <= 8 && it.all { c -> c.isDigit() }) pin = it },
            label = { Text("密码") },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(top = 16.dp)
        )
        if (!hasPin) {
            OutlinedTextField(
                value = confirm,
                onValueChange = { if (it.length <= 8 && it.all { c -> c.isDigit() }) confirm = it },
                label = { Text("确认密码") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
            )
        }

        error?.let { Text(it, color = MaterialTheme.colorScheme.error, fontSize = 13.sp, modifier = Modifier.padding(top = 8.dp)) }

        Button(
            onClick = {
                if (!hasPin) {
                    if (pin.length < 4) { error = "密码至少 4 位"; return@Button }
                    if (pin != confirm) { error = "两次输入不一致"; return@Button }
                    vm.setVaultPin(pin); error = null
                } else {
                    error = if (vm.verifyVaultPin(pin)) null else "密码错误，请重试"
                }
                pin = ""; confirm = ""
            },
            enabled = vm.busy.value == null,
            modifier = Modifier.fillMaxWidth().padding(top = 16.dp)
        ) { Text(if (hasPin) "解锁" else "设置并进入") }
    }
}

@Composable
private fun VaultFileList(vm: FileViewModel) {
    if (vm.items.value.isEmpty()) {
        Column(
            modifier = Modifier.fillMaxSize().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text("保险库为空", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("在文件列表选中文件后，点底部「保险库」即可移入", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
        }
    } else {
        FileListView(vm) { }
    }
}
