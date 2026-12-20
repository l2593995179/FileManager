package com.example.filemanager.ui.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Android
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.size
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.filemanager.data.FileItem
import com.example.filemanager.data.FileRepository
import com.example.filemanager.ui.FolderBlue

@Composable
fun FileTypeIcon(item: FileItem, open: Boolean = false, tint: Color? = null, iconSize: Dp = 36.dp) {
    val (icon, color) = when {
        item.isDir -> (if (open) Icons.Filled.FolderOpen else Icons.Filled.Folder) to FolderBlue
        item.ext == "apk" -> Icons.Filled.Android to Color(0xFF34C759)
        FileRepository.IMAGE_EXT.contains(item.ext) -> Icons.Filled.Image to Color(0xFF378AFF)
        FileRepository.VIDEO_EXT.contains(item.ext) -> Icons.Filled.Movie to Color(0xFFFFA32F)
        FileRepository.AUDIO_EXT.contains(item.ext) -> Icons.Filled.MusicNote to Color(0xFF93F03B)
        FileRepository.DOC_EXT.contains(item.ext) -> Icons.Filled.Description to Color(0xFF2563EB)
        FileRepository.ARCHIVE_EXT.contains(item.ext) -> Icons.Filled.FolderZip to Color(0xFF9552EA)
        else -> Icons.Filled.InsertDriveFile to Color(0xFF9AA0A8)
    }
    Icon(
        imageVector = icon,
        contentDescription = item.name,
        tint = tint ?: color,
        modifier = Modifier.size(iconSize)
    )
}
