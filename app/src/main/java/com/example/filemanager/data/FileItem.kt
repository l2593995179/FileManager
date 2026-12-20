package com.example.filemanager.data

import java.io.File

data class FileItem(
    val file: File,
    val name: String = file.name,
    val isDir: Boolean,
    val size: Long,
    val lastModified: Long,
    val ext: String,
    val isFavorite: Boolean = false
) {
    val path: String get() = file.path

    companion object {
        fun from(file: File, favorite: Boolean = false): FileItem {
            val name = file.name
            val ext = if (file.isFile && name.contains(".")) {
                name.substringAfterLast('.').lowercase()
            } else ""
            return FileItem(
                file = file,
                name = name,
                isDir = file.isDirectory,
                size = if (file.isFile) file.length() else 0L,
                lastModified = file.lastModified(),
                ext = ext,
                isFavorite = favorite
            )
        }
    }
}
