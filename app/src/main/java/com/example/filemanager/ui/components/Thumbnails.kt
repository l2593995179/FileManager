package com.example.filemanager.ui.components

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.drawable.Drawable
import android.media.MediaMetadataRetriever
import android.os.Build
import android.provider.MediaStore
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.drawable.toBitmap
import com.example.filemanager.data.FileItem
import com.example.filemanager.data.FileRepository
import com.example.filemanager.ui.Accent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File

/** 缩略图内存缓存：按字节数计，24MB 上限，避免滚动时反复解码。 */
object ThumbCache {
    private val cache = object : LruCache<String, Bitmap>(24 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    fun get(key: String): Bitmap? = try { cache.get(key) } catch (_: Throwable) { null }
    fun put(key: String, value: Bitmap) { try { cache.put(key, value) } catch (_: Throwable) {} }
}

/** 同时最多 4 个解码任务，防止快速滑动列表时把 CPU / 内存打满导致卡顿。 */
private val decodeGate = Semaphore(4)

private const val THUMB_PX = 224

/**
 * 异步加载缩略图。key 为 null 或加载失败时返回 null，由调用方回退到类型图标。
 * key 里带 mtime / size，文件被替换后缓存自然失效。
 */
@Composable
fun rememberThumb(key: String?, loader: () -> Bitmap?): Bitmap? {
    if (key == null) return null
    val state = produceState<Bitmap?>(initialValue = ThumbCache.get(key), key1 = key) {
        if (value != null) return@produceState
        value = withContext(Dispatchers.IO) {
            decodeGate.withPermit {
                ThumbCache.get(key) ?: try {
                    loader()?.also { ThumbCache.put(key, it) }
                } catch (_: Throwable) {
                    null
                }
            }
        }
    }
    return state.value
}

/** 图片缩略图：API 28+ 用 ImageDecoder（自动处理 EXIF 旋转、按目标尺寸采样），低版本回退 BitmapFactory。 */
fun loadImageThumb(file: File): Bitmap? {
    if (!file.isFile || file.length() <= 0L) return null
    if (Build.VERSION.SDK_INT >= 28) {
        try {
            val source = ImageDecoder.createSource(file)
            val decoded = ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val maxDim = maxOf(info.size.width, info.size.height)
                if (maxDim > THUMB_PX) {
                    decoder.setTargetSampleSize((maxDim / THUMB_PX).coerceAtLeast(1))
                }
            }
            if (decoded != null) return decoded
        } catch (_: Throwable) {
            // 个别厂商 ROM 的 ImageDecoder 会抛异常，回退到 BitmapFactory
        }
    }
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(file.path, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > THUMB_PX * 2) sample *= 2
    val opts = BitmapFactory.Options().apply {
        inSampleSize = sample
        inPreferredConfig = Bitmap.Config.RGB_565
    }
    return BitmapFactory.decodeFile(file.path, opts)
}

/**
 * 视频封面：多级回退，尽量保证每个视频都能出封面
 * 1) API 29+ 先查 MediaStore 的视频 ID，用系统缩略图服务 loadThumbnail（和相册同源，兼容 HEVC/10bit，自带缓存与旋转）
 * 2) 回退 MediaMetadataRetriever：先 getScaledFrameAtTime 取 0 秒关键帧，再 getFrameAtTime 0 秒，再取 1 秒处帧
 * 3) 按旋转元数据摆正方向，并缩到封面尺寸
 */
fun loadVideoThumb(context: Context, file: File): Bitmap? {
    if (!file.isFile || file.length() <= 0L) return null
    if (Build.VERSION.SDK_INT >= 29) {
        try {
            val id = videoMediaStoreId(context, file.path)
            if (id > 0L) {
                val uri = android.content.ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id)
                val bmp = context.contentResolver.loadThumbnail(uri, android.util.Size(THUMB_PX, THUMB_PX), null)
                if (bmp != null && !bmp.isRecycled) return scaleDown(bmp, THUMB_PX)
            }
        } catch (_: Throwable) {
            // MediaStore 没有收录（例如刚拷进来的文件），走下面的解码器
        }
    }
    val mmr = MediaMetadataRetriever()
    try {
        mmr.setDataSource(file.path)
        val rotation = try {
            mmr.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
        } catch (_: Throwable) { 0 }

        var frame: Bitmap? = null
        if (Build.VERSION.SDK_INT >= 27) {
            frame = try {
                mmr.getScaledFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, THUMB_PX, THUMB_PX)
            } catch (_: Throwable) { null }
        }
        if (frame == null) {
            frame = try { mmr.getFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC) } catch (_: Throwable) { null }
        }
        if (frame == null) {
            frame = try { mmr.getFrameAtTime(1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC) } catch (_: Throwable) { null }
        }
        if (frame == null) {
            frame = try { mmr.getFrameAtTime(-1L) } catch (_: Throwable) { null }
        }
        if (frame == null) return null
        val small = scaleDown(frame, THUMB_PX)
        return rotateIfNeeded(small, rotation)
    } finally {
        try { mmr.release() } catch (_: Throwable) {}
    }
}

private fun videoMediaStoreId(context: Context, path: String): Long {
    return try {
        context.contentResolver.query(
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
            arrayOf(MediaStore.Video.Media._ID),
            "${MediaStore.Video.Media.DATA}=?",
            arrayOf(path),
            null
        )?.use { c -> if (c.moveToFirst()) c.getLong(0) else -1L } ?: -1L
    } catch (_: Throwable) { -1L }
}

/** 等比缩小到最大边 maxDim；已足够小则原样返回。 */
private fun scaleDown(src: Bitmap, maxDim: Int): Bitmap {
    val w = src.width
    val h = src.height
    val maxSide = maxOf(w, h)
    if (maxSide <= maxDim) return src
    val scale = maxDim.toFloat() / maxSide
    val out = Bitmap.createScaledBitmap(src, (w * scale).toInt().coerceAtLeast(1), (h * scale).toInt().coerceAtLeast(1), true)
    if (out !== src) src.recycle()
    return out
}

private fun rotateIfNeeded(src: Bitmap, degrees: Int): Bitmap {
    val deg = ((degrees % 360) + 360) % 360
    if (deg == 0) return src
    val m = android.graphics.Matrix().apply { postRotate(deg.toFloat()) }
    return try {
        val out = Bitmap.createBitmap(src, 0, 0, src.width, src.height, m, true)
        if (out !== src) src.recycle()
        out
    } catch (_: Throwable) { src }
}

private fun drawableToBitmap(d: Drawable, px: Int): Bitmap {
    return try {
        d.toBitmap(px, px, Bitmap.Config.ARGB_8888)
    } catch (_: Throwable) {
        val bmp = Bitmap.createBitmap(px, px, Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(bmp)
        d.setBounds(0, 0, px, px)
        d.draw(canvas)
        bmp
    }
}

/** 读取 APK 文件里的应用图标（不解包安装）。 */
fun loadApkIcon(context: Context, path: String): Bitmap? {
    val pm = context.packageManager
    val info: PackageInfo = try {
        if (Build.VERSION.SDK_INT >= 33) {
            pm.getPackageArchiveInfo(path, PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageArchiveInfo(path, 0)
        }
    } catch (_: Throwable) { null } ?: return null
    val ai = info.applicationInfo ?: return null
    ai.sourceDir = path
    ai.publicSourceDir = path
    return try { drawableToBitmap(pm.getApplicationIcon(ai), 96) } catch (_: Throwable) { null }
}

/** 按包名读取已安装应用图标，用于 Android/data、Android/obb 下的包名文件夹。 */
fun loadPackageIcon(context: Context, packageName: String): Bitmap? {
    return try {
        drawableToBitmap(context.packageManager.getApplicationIcon(packageName), 96)
    } catch (_: Throwable) { null }
}

private val packageNameRegex = Regex("^[a-zA-Z][a-zA-Z0-9_]*(\\.[a-zA-Z][a-zA-Z0-9_]*)+$")

/** 判断文件夹是否是某个应用的专属目录（Android/data/<pkg>、Android/obb/<pkg>、data/app/<pkg>-xxx）。 */
fun appPackageForDir(item: FileItem): String? {
    if (!item.isDir) return null
    val parentPath = (item.file.parent ?: return null).replace('\\', '/')
    if (parentPath.endsWith("/Android/data") || parentPath.endsWith("/Android/obb")) {
        return item.name.takeIf { packageNameRegex.matches(it) }
    }
    if (parentPath.endsWith("/data/app") || parentPath.contains("/data/app/")) {
        val base = item.name.substringBeforeLast('-')
        return base.takeIf { packageNameRegex.matches(it) }
    }
    return null
}

/**
 * 统一的文件图标 / 封面：
 * - 图片：真实图片缩略图（失败回退图片图标）
 * - 视频：首帧缩略图 + 播放角标（失败回退视频图标）
 * - APK：APK 内应用图标
 * - Android/data、Android/obb 包名文件夹：对应已装应用图标
 * - 其他：矢量类型图标
 */
@Composable
fun FileIcon(item: FileItem, size: Dp = 44.dp, open: Boolean = false) {
    val ctx = LocalContext.current
    val shape = RoundedCornerShape(6.dp)
    val key: String
    val loader: () -> Bitmap?

    when {
        item.isDir -> {
            val pkg = appPackageForDir(item)
            if (pkg == null) {
                PlaceholderTile(item = item, size = size, open = open)
                return
            }
            key = "pkg:${item.name}"
            loader = { loadPackageIcon(ctx, pkg) }
        }
        FileRepository.IMAGE_EXT.contains(item.ext) -> {
            key = "img:${item.path}:${item.lastModified}:${item.size}"
            loader = { loadImageThumb(item.file) }
        }
        FileRepository.VIDEO_EXT.contains(item.ext) -> {
            key = "vid:${item.path}:${item.lastModified}:${item.size}"
            loader = { loadVideoThumb(ctx, item.file) }
        }
        item.ext == "apk" -> {
            key = "apk:${item.path}:${item.lastModified}:${item.size}"
            loader = { loadApkIcon(ctx, item.path) }
        }
        else -> {
            PlaceholderTile(item = item, size = size, open = open)
            return
        }
    }

    val bmp = rememberThumb(key, loader)
    if (bmp == null || bmp.isRecycled) {
        PlaceholderTile(item = item, size = size, open = open)
        return
    }
    Box(modifier = Modifier.size(size), contentAlignment = Alignment.Center) {
        Image(
            bitmap = bmp.asImageBitmap(),
            contentDescription = item.name,
            contentScale = if (item.ext == "apk") ContentScale.Fit else ContentScale.Crop,
            modifier = Modifier.size(size).clip(shape)
        )
        if (!item.isDir && FileRepository.VIDEO_EXT.contains(item.ext)) {
            Box(
                modifier = Modifier
                    .size(size * 0.46f)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.45f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = "视频",
                    tint = Color.White,
                    modifier = Modifier.size(size * 0.32f)
                )
            }
        }
    }
}

/** 统一尺寸/圆角/底色的占位图标：缩略图未加载完或加载失败时显示，保证列表行高与对齐一致。 */
@Composable
private fun PlaceholderTile(item: FileItem, size: Dp, open: Boolean = false) {
    Box(
        modifier = Modifier
            .size(size)
            .clip(RoundedCornerShape(6.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)),
        contentAlignment = Alignment.Center
    ) {
        FileTypeIcon(item = item, open = open, iconSize = size * 0.58f)
    }
}

/** 应用管理列表里的应用图标，加载失败显示首字母。 */
@Composable
fun AppIcon(packageName: String, label: String, size: Dp = 44.dp) {
    val ctx = LocalContext.current
    val bmp = rememberThumb("app:$packageName") { loadPackageIcon(ctx, packageName) }
    if (bmp != null && !bmp.isRecycled) {
        Image(
            bitmap = bmp.asImageBitmap(),
            contentDescription = label,
            contentScale = ContentScale.Fit,
            modifier = Modifier.size(size).clip(RoundedCornerShape(10.dp))
        )
    } else {
        Box(
            modifier = Modifier
                .size(size)
                .clip(RoundedCornerShape(10.dp))
                .background(Accent.copy(alpha = 0.15f)),
            contentAlignment = Alignment.Center
        ) {
            Text(label.take(1), color = Accent, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        }
    }
}
