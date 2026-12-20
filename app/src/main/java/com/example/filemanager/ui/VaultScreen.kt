package com.example.filemanager.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import kotlinx.coroutines.delay

/**
 * 保险库：未设 PIN 时引导设置；已设 PIN 且未解锁时要求输入。
 * 解锁后由 MainScreen 渲染文件列表 + 底栏操作。
 * 安全策略：连续 5 次密码错误锁定 30 秒；忘记密码只能清空保险库（文件永久丢失，不可找回）。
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
    var showForgot by remember { mutableStateOf(false) }
    var remainingMs by remember { mutableStateOf(vm.vaultLockRemainingMs()) }
    val hasPin = vm.hasVaultPin()

    // 锁定倒计时：每秒刷新
    LaunchedEffect(remainingMs > 0L, vm.vaultLockUntil.value) {
        if (vm.vaultLockRemainingMs() > 0L) {
            while (true) {
                remainingMs = vm.vaultLockRemainingMs()
                if (remainingMs <= 0L) break
                delay(250)
            }
        } else {
            remainingMs = 0L
        }
    }
    val locked = remainingMs > 0L
    val lockSeconds = ((remainingMs + 999) / 1000).toInt()

    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(Icons.Filled.Lock, contentDescription = null, tint = Accent, modifier = Modifier.padding(bottom = 16.dp))
        Text(if (hasPin) "输入保险库密码" else "设置保险库密码（至少 4 位数字）", fontSize = 17.sp, color = MaterialTheme.colorScheme.onSurface)

        if (!hasPin) {
            // 设置密码页风险提示
            Text(
                "重要提示：密码由你自行保管，系统不保存明文、也不提供找回渠道。\n忘记密码后只能清空保险库，库内文件将被永久删除且无法恢复。",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.fillMaxWidth().padding(top = 10.dp)
            )
        }

        OutlinedTextField(
            value = pin,
            onValueChange = { if (it.length <= 8 && it.all { c -> c.isDigit() }) pin = it },
            label = { Text("密码") },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
            enabled = !locked,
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

        if (locked) {
            Text(
                "密码错误次数过多，请 ${lockSeconds} 秒后再试（剩余 ${lockSeconds}s）",
                color = MaterialTheme.colorScheme.error,
                fontSize = 13.sp,
                modifier = Modifier.padding(top = 10.dp)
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
                    if (locked) { error = "已锁定，请稍后再试"; return@Button }
                    if (!vm.verifyVaultPin(pin)) {
                        val left = vm.vaultLockRemainingMs()
                        error = if (left > 0L) {
                            remainingMs = left
                            "密码错误次数过多，已锁定 ${((left + 999) / 1000)} 秒"
                        } else {
                            "密码错误，还可尝试 ${5 - vm.vaultFailCount.value} 次"
                        }
                    } else {
                        error = null
                    }
                }
                pin = ""; confirm = ""
            },
            enabled = !locked && vm.busy.value == null,
            modifier = Modifier.fillMaxWidth().padding(top = 16.dp)
        ) { Text(if (hasPin) "解锁" else "设置并进入") }

        if (hasPin) {
            TextButton(onClick = { showForgot = true }, enabled = vm.busy.value == null) {
                Text("忘记密码？", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }

    if (showForgot) {
        AlertDialog(
            onDismissRequest = { showForgot = false },
            title = { Text("忘记密码") },
            text = {
                Text("保险库密码无法找回或重置。\n\n唯一办法是清空保险库并重新设置密码：保险库内的全部文件将被永久删除，无法恢复。\n\n确定要清空保险库吗？")
            },
            confirmButton = {
                TextButton(onClick = {
                    showForgot = false
                    pin = ""; confirm = ""; error = null
                    vm.resetVault()
                }) { Text("确认清空", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { showForgot = false }) { Text("取消") } }
        )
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
