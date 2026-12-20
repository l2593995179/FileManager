package com.example.filemanager.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.filemanager.viewmodel.FileViewModel

@Composable
fun BatchRenameDialog(vm: FileViewModel, onDismiss: () -> Unit) {
    val count = vm.selection.value.size
    var prefix by remember { mutableStateOf("file_") }
    var suffix by remember { mutableStateOf("") }
    var start by remember { mutableStateOf("1") }
    var digits by remember { mutableStateOf("3") }
    val preview = "示例：${prefix}${start.padStart(digits.toIntOrNull() ?: 1, '0')}$suffix（扩展名保留）"

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("批量重命名（$count 项）") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = prefix, onValueChange = { prefix = it }, label = { Text("前缀") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = suffix, onValueChange = { suffix = it }, label = { Text("后缀") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = start,
                        onValueChange = { if (it.length <= 5 && it.all { c -> c.isDigit() }) start = it },
                        label = { Text("起始序号") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = digits,
                        onValueChange = { if (it.length <= 2 && it.all { c -> c.isDigit() }) digits = it },
                        label = { Text("序号位数") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Text(preview, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                vm.batchRename(prefix, suffix, start.toIntOrNull() ?: 1, (digits.toIntOrNull() ?: 1).coerceIn(1, 6))
                onDismiss()
            }) { Text("重命名") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } }
    )
}
