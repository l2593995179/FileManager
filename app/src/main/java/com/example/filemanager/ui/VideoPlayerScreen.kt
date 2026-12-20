package com.example.filemanager.ui

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.ActivityInfo
import android.media.AudioManager
import android.net.Uri
import android.os.SystemClock
import android.view.TextureView
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Flip
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.FileProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.media3.common.C
import androidx.media3.common.text.CueGroup
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import com.example.filemanager.data.FileItem
import com.example.filemanager.preview.SubtitleUtil
import com.example.filemanager.viewmodel.FileViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 专业视频播放器：
 * - 手势：双指缩放(0.5x-5x)/拖动平移、左右滑动快进快退、左半屏上下滑调亮度、右半屏上下滑调音量、
 *   长按临时倍速、双击左右快退/快进 10 秒、双击中间暂停/播放、单击显隐控制栏
 * - 画面：水平/垂直镜像、旋转 90°、缩放 +/- 及复位
 * - 播放：0.5x-3x 倍速菜单、进度条拖拽、缓冲进度、上一集/下一集、自动续播记忆
 * - 字幕：自动匹配同目录同名 srt/ass/ssa/vtt，支持手动选文件、关闭字幕，GBK/UTF-16 自动转码
 */
@OptIn(UnstableApi::class)
@Composable
fun VideoPlayerScreen(
    item: FileItem,
    hasPrev: Boolean,
    hasNext: Boolean,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    vm: FileViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val repo = vm.repo
    val activity = remember { context.findActivity() }
    val audioManager = remember { context.getSystemService(Context.AUDIO_SERVICE) as AudioManager }

    val player = remember { ExoPlayer.Builder(context).build() }
    DisposableEffect(player) {
        onDispose {
            try { repo.saveVideoPos(item.path, player.currentPosition.coerceAtLeast(0)) } catch (_: Throwable) {}
            try { player.release() } catch (_: Throwable) {}
        }
    }

    // 全屏沉浸 + 退出时恢复系统栏/方向/亮度
    DisposableEffect(Unit) {
        val window = activity?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        val origOrientation = activity?.requestedOrientation
        try {
            controller?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller?.hide(WindowInsetsCompat.Type.systemBars())
        } catch (_: Throwable) {}
        onDispose {
            try { controller?.show(WindowInsetsCompat.Type.systemBars()) } catch (_: Throwable) {}
            try {
                if (activity != null && origOrientation != null) activity.requestedOrientation = origOrientation
            } catch (_: Throwable) {}
            try {
                window?.let { w ->
                    val lp = w.attributes
                    lp.screenBrightness = WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE
                    w.attributes = lp
                }
            } catch (_: Throwable) {}
        }
    }

    // ---- 播放状态 ----
    var isPlaying by remember { mutableStateOf(true) }
    var buffering by remember { mutableStateOf(false) }
    var ended by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var bufferedMs by remember { mutableLongStateOf(0L) }
    var speed by remember { mutableFloatStateOf(1f) }
    var boosting by remember { mutableStateOf(false) }
    val prefs = remember { context.getSharedPreferences("fm_prefs", Context.MODE_PRIVATE) }
    var longPressSpeed by remember { mutableFloatStateOf(prefs.getFloat("longpress_speed", 2f)) }
    var cueText by remember { mutableStateOf("") }
    var controlsVisible by remember { mutableStateOf(true) }

    // ---- 画面变换 ----
    var containerW by remember { mutableFloatStateOf(1f) }
    var containerH by remember { mutableFloatStateOf(1f) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    var mirrorH by remember { mutableStateOf(false) }
    var mirrorV by remember { mutableStateOf(false) }
    var rotation by remember { mutableStateOf(0) }
    var landscape by remember { mutableStateOf(false) }

    // ---- 手势反馈 ----
    var hint by remember { mutableStateOf<String?>(null) }
    var seekPreview by remember { mutableStateOf<Long?>(null) }

    // ---- 亮度 / 音量 ----
    var brightness by remember {
        mutableFloatStateOf(
            activity?.window?.attributes?.screenBrightness?.takeIf { it >= 0f } ?: 0.5f
        )
    }
    var volume by remember {
        val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        mutableFloatStateOf(if (max > 0) audioManager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / max else 0f)
    }

    fun applyBrightness(v: Float) {
        try {
            val w = activity?.window ?: return
            val lp = w.attributes
            lp.screenBrightness = v.coerceIn(0.01f, 1f)
            w.attributes = lp
        } catch (_: Throwable) {}
    }

    fun applyVolume(v: Float) {
        try {
            val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, (v.coerceIn(0f, 1f) * max).roundToInt(), 0)
        } catch (_: Throwable) {}
    }

    // ---- 字幕 ----
    val subtitleCandidates = remember(item.path) { SubtitleUtil.findSubtitleFiles(item.file) }
    var subtitleSource by remember(item.path) { mutableStateOf(subtitleCandidates.firstOrNull()) }
    var subtitleOn by remember(item.path) { mutableStateOf(subtitleCandidates.isNotEmpty()) }
    var activeSubtitle by remember(item.path) { mutableStateOf<File?>(null) }
    var subtitleResolved by remember(item.path) { mutableStateOf(false) }

    LaunchedEffect(item.path, subtitleSource, subtitleOn) {
        subtitleResolved = false
        activeSubtitle = withContext(Dispatchers.IO) {
            if (subtitleOn) subtitleSource?.let { SubtitleUtil.prepare(context, it) } else null
        }
        subtitleResolved = true
    }

    val subtitlePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            val f = SubtitleUtil.importFromUri(context, uri)
            if (f != null) {
                subtitleSource = f
                subtitleOn = true
                vm.showMessage("已加载字幕：${f.name}")
            } else {
                vm.showMessage("字幕导入失败")
            }
        }
    }

    // ---- 弹窗 ----
    var showSpeedDialog by remember { mutableStateOf(false) }
    var showSubtitleDialog by remember { mutableStateOf(false) }
    var showDisplayDialog by remember { mutableStateOf(false) }

    // ---- 播放器事件 ----
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) { isPlaying = playing }
            override fun onPlaybackStateChanged(state: Int) {
                buffering = state == Player.STATE_BUFFERING
                if (state == Player.STATE_ENDED) ended = true
                if (state == Player.STATE_READY) errorText = null
            }
            override fun onPlayerError(error: PlaybackException) {
                errorText = error.errorCodeName
                buffering = false
            }
            override fun onCues(cueGroup: CueGroup) {
                cueText = cueGroup.cues.mapNotNull { it.text?.toString()?.trim() }.filter { it.isNotEmpty() }.joinToString("\n")
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }

    // ---- 载入媒体：首次自动续播，切换字幕后保留当前进度 ----
    var mediaPrepared by remember(item.path) { mutableStateOf(false) }
    var resumeHintShown by remember(item.path) { mutableStateOf(false) }
    LaunchedEffect(item.path, activeSubtitle, subtitleResolved) {
        if (!subtitleResolved) return@LaunchedEffect
        try {
            val resumePos = if (!mediaPrepared) repo.videoPos(item.path).coerceAtLeast(0L) else player.currentPosition
            val wasPlaying = if (!mediaPrepared) true else player.playWhenReady
            ended = false
            errorText = null
            player.setMediaItem(buildVideoMediaItem(item.file, activeSubtitle))
            player.prepare()
            if (resumePos > 0L) player.seekTo(resumePos)
            player.setPlaybackSpeed(speed)
            player.playWhenReady = wasPlaying
            mediaPrepared = true
            if (!resumeHintShown && resumePos > 5000L) {
                resumeHintShown = true
                vm.showMessage("已从 ${formatTime(resumePos)} 继续播放")
            }
        } catch (t: Throwable) {
            errorText = t.javaClass.simpleName
        }
    }

    // ---- 进度轮询 + 每 2 秒保存续播位置 + 自动隐藏手势提示 ----
    LaunchedEffect(player) {
        var tick = 0
        while (isActive) {
            val d = player.duration
            durationMs = if (d in 1..Long.MAX_VALUE) d else 0L
            val pos = player.currentPosition.coerceAtLeast(0L)
            positionMs = pos
            bufferedMs = player.bufferedPosition.coerceAtLeast(0L)
            if (++tick % 10 == 0 && mediaPrepared) {
                try { repo.saveVideoPos(item.path, pos) } catch (_: Throwable) {}
            }
            delay(200)
        }
    }

    LaunchedEffect(hint) {
        if (hint != null) { delay(900); hint = null }
    }

    LaunchedEffect(controlsVisible, isPlaying, showSpeedDialog, showSubtitleDialog, showDisplayDialog) {
        if (controlsVisible && isPlaying && !showSpeedDialog && !showSubtitleDialog && !showDisplayDialog) {
            delay(4200)
            controlsVisible = false
        }
    }

    fun togglePlay() {
        try {
            when {
                player.playbackState == Player.STATE_ENDED || ended -> {
                    ended = false
                    player.seekTo(0)
                    player.play()
                }
                player.isPlaying -> player.pause()
                else -> player.play()
            }
        } catch (_: Throwable) {}
    }

    // ================= UI =================
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .onSizeChanged {
                containerW = it.width.toFloat().coerceAtLeast(1f)
                containerH = it.height.toFloat().coerceAtLeast(1f)
            }
    ) {
        // 视频画面 + 手势层
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clipToBounds()
                .pointerInput(item.path) {
                    val slop = viewConfiguration.touchSlop
                    val doubleTapDist = 90.dp.toPx()
                    var lastTapAt = 0L
                    var lastTapPos = Offset.Zero
                    coroutineScope {
                        val gestureScope = this
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            var mode = 0 // 0 未定 1 快进快退 2 亮度 3 音量 4 缩放 5 长按倍速
                            var totalDx = 0f
                            var totalDy = 0f
                            var boostOn = false
                            val startPosition = try { player.currentPosition } catch (_: Throwable) { 0L }
                            val startBrightness = brightness
                            val startVolume = volume
                            val w = containerW.coerceAtLeast(1f)
                            val h = containerH.coerceAtLeast(1f)

                            val holdJob = gestureScope.launch {
                                delay(420)
                                if (mode == 0) {
                                    mode = 5
                                    boostOn = true
                                    boosting = true
                                    try { player.setPlaybackSpeed(longPressSpeed) } catch (_: Throwable) {}
                                }
                            }

                            while (true) {
                                val event = awaitPointerEvent()
                                val pressed = event.changes.filter { it.pressed }
                                if (pressed.isEmpty()) break
                                if (pressed.size >= 2) {
                                    holdJob.cancel()
                                    if (boostOn) {
                                        boostOn = false
                                        boosting = false
                                        try { player.setPlaybackSpeed(speed) } catch (_: Throwable) {}
                                    }
                                    mode = 4
                                    val zoomChange = event.calculateZoom()
                                    val panChange = event.calculatePan()
                                    if (zoomChange != 1f && zoomChange > 0f) {
                                        zoom = (zoom * zoomChange).coerceIn(0.5f, 5f)
                                    }
                                    if (zoom > 1f) {
                                        pan += panChange
                                        val maxX = w * (zoom - 1f) / 2f
                                        val maxY = h * (zoom - 1f) / 2f
                                        pan = Offset(pan.x.coerceIn(-maxX, maxX), pan.y.coerceIn(-maxY, maxY))
                                    } else {
                                        pan = Offset.Zero
                                    }
                                    event.changes.forEach { it.consume() }
                                    continue
                                }
                                if (mode == 5) {
                                    event.changes.forEach { it.consume() }
                                    continue
                                }
                                val c = pressed.first()
                                val dx = c.positionChange().x
                                val dy = c.positionChange().y
                                totalDx += dx
                                totalDy += dy
                                if (mode == 0) {
                                    if (abs(totalDx) > slop || abs(totalDy) > slop) {
                                        holdJob.cancel()
                                        mode = when {
                                            abs(totalDx) > abs(totalDy) -> 1
                                            down.position.x < w / 2f -> 2
                                            else -> 3
                                        }
                                    }
                                }
                                when (mode) {
                                    1 -> {
                                        if (durationMs > 0) {
                                            val delta = (totalDx / w) * durationMs * 0.5f
                                            seekPreview = (startPosition + delta).toLong().coerceIn(0L, durationMs)
                                        }
                                    }
                                    2 -> {
                                        val v = (startBrightness - totalDy / h).coerceIn(0f, 1f)
                                        brightness = v
                                        applyBrightness(v)
                                        hint = "亮度 ${(v * 100).roundToInt()}%"
                                    }
                                    3 -> {
                                        val v = (startVolume - totalDy / h).coerceIn(0f, 1f)
                                        volume = v
                                        applyVolume(v)
                                        hint = "音量 ${(v * 100).roundToInt()}%"
                                    }
                                }
                                if (mode != 0) event.changes.forEach { it.consume() }
                            }
                            holdJob.cancel()

                            if (boostOn) {
                                boosting = false
                                try { player.setPlaybackSpeed(speed) } catch (_: Throwable) {}
                            } else when (mode) {
                                1 -> {
                                    seekPreview?.let { target ->
                                        try { player.seekTo(target) } catch (_: Throwable) {}
                                    }
                                    seekPreview = null
                                }
                                2, 3, 4 -> {}
                                else -> {
                                    val now = SystemClock.uptimeMillis()
                                    if (now - lastTapAt <= 300 && (down.position - lastTapPos).getDistance() < doubleTapDist) {
                                        lastTapAt = 0L
                                        val x = down.position.x
                                        when {
                                            x < w * 0.35f -> {
                                                try { player.seekTo((player.currentPosition - 10_000L).coerceAtLeast(0L)) } catch (_: Throwable) {}
                                                hint = "快退 10 秒"
                                            }
                                            x > w * 0.65f -> {
                                                try { player.seekTo(player.currentPosition + 10_000L) } catch (_: Throwable) {}
                                                hint = "快进 10 秒"
                                            }
                                            else -> togglePlay()
                                        }
                                    } else {
                                        lastTapAt = now
                                        lastTapPos = down.position
                                        controlsVisible = !controlsVisible
                                    }
                                }
                            }
                        }
                    }
                }
        ) {
            AndroidView(
                factory = { ctx -> TextureView(ctx).also { tv -> player.setVideoTextureView(tv) } },
                onRelease = { tv -> try { player.clearVideoTextureView(tv) } catch (_: Throwable) {} },
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = zoom * (if (mirrorH) -1f else 1f)
                        scaleY = zoom * (if (mirrorV) -1f else 1f)
                        translationX = pan.x
                        translationY = pan.y
                        rotationZ = rotation.toFloat()
                    }
            )
        }

        // 字幕
        if (cueText.isNotEmpty() && subtitleOn) {
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(start = 20.dp, end = 20.dp, bottom = if (controlsVisible) 132.dp else 30.dp)
            ) {
                Text(
                    text = cueText,
                    color = Color.White,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Medium,
                    style = TextStyle(shadow = Shadow(Color.Black, offset = Offset(0f, 2f), blurRadius = 8f)),
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color.Black.copy(alpha = 0.32f))
                        .padding(horizontal = 12.dp, vertical = 5.dp)
                )
            }
        }

        // 手势提示 / 快进快退预览 / 长按倍速标识
        seekPreview?.let { target ->
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.Black.copy(alpha = 0.65f))
                    .padding(horizontal = 22.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(formatTime(target), color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Text("/ ${formatTime(durationMs)}", color = Color.White.copy(alpha = 0.75f), fontSize = 13.sp)
                val diff = target - positionMs
                Text(
                    text = if (diff >= 0) "快进 +${diff / 1000} 秒" else "快退 ${diff / 1000} 秒",
                    color = Color(0xFF7CC4FF),
                    fontSize = 13.sp,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }
        }
        hint?.let { text ->
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 64.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Color.Black.copy(alpha = 0.6f))
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Text(text, color = Color.White, fontSize = 13.sp)
            }
        }
        if (boosting) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 110.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Accent.copy(alpha = 0.88f))
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Text("倍速播放中 ${formatSpeed(longPressSpeed)}x · 松手恢复", color = Color.White, fontSize = 13.sp)
            }
        }
        if (zoom != 1f) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 112.dp, end = 16.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(Color.Black.copy(alpha = 0.55f))
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text("缩放 ${"%.2f".format(zoom)}x", color = Color.White, fontSize = 12.sp)
            }
        }

        // 缓冲
        if (buffering && !ended && errorText == null) {
            CircularProgressIndicator(
                modifier = Modifier
                    .align(Alignment.Center)
                    .size(46.dp),
                color = Color.White,
                strokeWidth = 3.dp
            )
        }

        // 播放结束
        if (ended) {
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.Black.copy(alpha = 0.6f))
                    .padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("播放结束", color = Color.White, fontSize = 16.sp)
                Row(modifier = Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    OutlinedButton(onClick = {
                        ended = false
                        try { player.seekTo(0); player.play() } catch (_: Throwable) {}
                    }) { Text("重播", color = Color.White) }
                    if (hasNext) {
                        OutlinedButton(onClick = onNext) { Text("下一个", color = Color.White) }
                    }
                }
            }
        }

        // 播放错误
        errorText?.let { err ->
            Column(
                modifier = Modifier
                    .align(Alignment.Center)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.Black.copy(alpha = 0.75f))
                    .padding(22.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text("无法播放此视频", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text(err, color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
                Row(modifier = Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(onClick = {
                        errorText = null
                        try { player.prepare(); player.playWhenReady = true } catch (_: Throwable) {}
                    }) { Text("重试", color = Color.White) }
                    OutlinedButton(onClick = { openWithExternalApp(context, item.file, vm) }) { Text("其他应用打开", color = Color.White) }
                    OutlinedButton(onClick = onBack) { Text("返回", color = Color.White) }
                }
            }
        }

        // 顶部栏
        AnimatedVisibility(visible = controlsVisible, modifier = Modifier.align(Alignment.TopCenter)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.45f))
                    .padding(horizontal = 4.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = {
                    try { repo.saveVideoPos(item.path, player.currentPosition.coerceAtLeast(0)) } catch (_: Throwable) {}
                    onBack()
                }) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回", tint = Color.White) }
                Text(
                    text = item.name,
                    color = Color.White,
                    fontSize = 15.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(horizontal = 4.dp)
                )
                IconButton(onClick = { showDisplayDialog = true }) {
                    Icon(Icons.Filled.Flip, contentDescription = "画面设置", tint = Color.White)
                }
                IconButton(onClick = {
                    landscape = !landscape
                    try {
                        activity?.requestedOrientation = if (landscape) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
                    } catch (_: Throwable) {}
                }) {
                    Icon(Icons.Filled.ScreenRotation, contentDescription = "横竖屏", tint = Color.White)
                }
            }
        }

        // 底部控制栏
        AnimatedVisibility(visible = controlsVisible, modifier = Modifier.align(Alignment.BottomCenter)) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color.Black.copy(alpha = 0.5f))
                    .navigationBarsPadding()
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                // 进度条
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(formatTime(seekPreview ?: positionMs), color = Color.White, fontSize = 12.sp)
                    Spacer(Modifier.width(8.dp))
                    val sliderValue = (seekPreview ?: positionMs).toFloat().coerceIn(0f, maxOf(durationMs, 1L).toFloat())
                    Slider(
                        value = sliderValue,
                        onValueChange = { seekPreview = it.toLong() },
                        onValueChangeFinished = {
                            seekPreview?.let { try { player.seekTo(it) } catch (_: Throwable) {} }
                            seekPreview = null
                        },
                        valueRange = 0f..maxOf(durationMs, 1L).toFloat(),
                        colors = SliderDefaults.colors(
                            thumbColor = Color.White,
                            activeTrackColor = Accent,
                            inactiveTrackColor = Color.White.copy(alpha = 0.3f)
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(formatTime(durationMs), color = Color.White, fontSize = 12.sp)
                }
                // 功能按钮
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PlayerTool(Icons.Filled.SkipPrevious, "上一集", enabled = hasPrev) { onPrev() }
                    PlayerTool(
                        if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        if (isPlaying) "暂停" else "播放",
                        big = true
                    ) { togglePlay() }
                    PlayerTool(Icons.Filled.SkipNext, "下一集", enabled = hasNext) { onNext() }
                    PlayerTool(Icons.Filled.Speed, "倍速 ${formatSpeed(speed)}x") { showSpeedDialog = true }
                    PlayerTool(Icons.Filled.Subtitles, "字幕") { showSubtitleDialog = true }
                    PlayerTool(Icons.Filled.Flip, "镜像", highlighted = mirrorH || mirrorV) {
                        mirrorH = !mirrorH
                        hint = if (mirrorH) "水平镜像 开" else "水平镜像 关"
                    }
                    PlayerTool(Icons.Filled.Add, "画面", highlighted = zoom != 1f || rotation != 0) { showDisplayDialog = true }
                }
            }
        }

    }

    // ---- 倍速弹窗 ----
    if (showSpeedDialog) {
        val speeds = listOf(0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f, 2.5f, 3f, 4f)
        val boostSpeeds = listOf(1.5f, 2f, 2.5f, 3f, 4f)
        AlertDialog(
            onDismissRequest = { showSpeedDialog = false },
            title = { Text("播放倍速") },
            text = {
                Column {
                    speeds.chunked(3).forEach { row ->
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                            row.forEach { s ->
                                val selected = abs(s - speed) < 0.001f
                                if (selected) {
                                    androidx.compose.material3.Button(
                                        onClick = { showSpeedDialog = false },
                                        modifier = Modifier.padding(4.dp)
                                    ) { Text("${formatSpeed(s)}x") }
                                } else {
                                    OutlinedButton(
                                        onClick = {
                                            speed = s
                                            try { player.setPlaybackSpeed(s) } catch (_: Throwable) {}
                                            showSpeedDialog = false
                                        },
                                        modifier = Modifier.padding(4.dp)
                                    ) { Text("${formatSpeed(s)}x") }
                                }
                            }
                        }
                    }
                    Text(
                        "默认长按倍速",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(top = 14.dp, bottom = 4.dp)
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                        boostSpeeds.forEach { bs ->
                            val picked = abs(bs - longPressSpeed) < 0.001f
                            if (picked) {
                                androidx.compose.material3.Button(
                                    onClick = {},
                                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                    modifier = Modifier.padding(2.dp)
                                ) { Text("${formatSpeed(bs)}x", fontSize = 12.sp) }
                            } else {
                                OutlinedButton(
                                    onClick = {
                                        longPressSpeed = bs
                                        try { prefs.edit().putFloat("longpress_speed", bs).apply() } catch (_: Throwable) {}
                                    },
                                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                    modifier = Modifier.padding(2.dp)
                                ) { Text("${formatSpeed(bs)}x", fontSize = 12.sp) }
                            }
                        }
                    }
                    Text(
                        "播放时长按画面即按此档位倍速，松手恢复原速",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                }
            },
            confirmButton = {}
        )
    }

    // ---- 字幕弹窗 ----
    if (showSubtitleDialog) {
        AlertDialog(
            onDismissRequest = { showSubtitleDialog = false },
            title = { Text("外挂字幕") },
            text = {
                Column(modifier = Modifier.heightIn(max = 380.dp)) {
                    SubtitleOption(
                        title = "关闭字幕",
                        selected = !subtitleOn,
                        onClick = {
                            subtitleOn = false
                            cueText = ""
                            showSubtitleDialog = false
                        }
                    )
                    if (subtitleCandidates.isNotEmpty()) {
                        Text("同目录字幕", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp, bottom = 4.dp))
                        LazyColumn(modifier = Modifier.heightIn(max = 180.dp)) {
                            items(subtitleCandidates, key = { it.path }) { f ->
                                SubtitleOption(
                                    title = f.name,
                                    selected = subtitleOn && subtitleSource?.path == f.path,
                                    onClick = {
                                        subtitleSource = f
                                        subtitleOn = true
                                        showSubtitleDialog = false
                                    }
                                )
                            }
                        }
                    } else {
                        Text(
                            "未发现同目录同名 .srt/.ass/.vtt 字幕",
                            fontSize = 12.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                    }
                    SubtitleOption(
                        title = "从文件选择字幕…",
                        selected = false,
                        onClick = {
                            showSubtitleDialog = false
                            try { subtitlePicker.launch(arrayOf("*/*")) } catch (_: Throwable) { vm.showMessage("无法打开文件选择器") }
                        }
                    )
                    if (subtitleSource != null && subtitleOn) {
                        Text(
                            "当前：${subtitleSource!!.name}（GBK/UTF-16 自动转码）",
                            fontSize = 11.sp,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showSubtitleDialog = false }) { Text("关闭") } }
        )
    }

    // ---- 画面设置弹窗 ----
    if (showDisplayDialog) {
        AlertDialog(
            onDismissRequest = { showDisplayDialog = false },
            title = { Text("画面设置") },
            text = {
                Column {
                    ToggleRow("水平镜像（左右翻转）", mirrorH) { mirrorH = it }
                    ToggleRow("垂直镜像（上下翻转）", mirrorV) { mirrorV = it }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        OutlinedButton(onClick = { zoom = (zoom - 0.25f).coerceIn(0.5f, 5f); if (zoom <= 1f) pan = Offset.Zero }) {
                            Text("－", fontSize = 16.sp)
                        }
                        Text("缩放 ${"%.2f".format(zoom)}x", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurface)
                        OutlinedButton(onClick = { zoom = (zoom + 0.25f).coerceIn(0.5f, 5f) }) {
                            Text("＋", fontSize = 16.sp)
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { rotation = (rotation + 90) % 360 }, modifier = Modifier.weight(1f)) {
                            Text("旋转 90°", fontSize = 13.sp)
                        }
                        OutlinedButton(onClick = { zoom = 1f; pan = Offset.Zero; rotation = 0; mirrorH = false; mirrorV = false }, modifier = Modifier.weight(1f)) {
                            Text("画面复位", fontSize = 13.sp)
                        }
                    }
                    Text(
                        "双指捏合缩放 0.5x–5x，放大后单指拖动平移",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 10.dp)
                    )
                }
            },
            confirmButton = { TextButton(onClick = { showDisplayDialog = false }) { Text("完成") } }
        )
    }
}

@Composable
private fun PlayerTool(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    enabled: Boolean = true,
    big: Boolean = false,
    highlighted: Boolean = false,
    onClick: () -> Unit
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.size(if (big) 52.dp else 44.dp)) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = when {
                    !enabled -> Color.White.copy(alpha = 0.3f)
                    highlighted -> Accent
                    else -> Color.White
                },
                modifier = Modifier.size(if (big) 34.dp else 24.dp)
            )
        }
        Text(
            text = label,
            color = when {
                !enabled -> Color.White.copy(alpha = 0.3f)
                highlighted -> Accent
                else -> Color.White.copy(alpha = 0.85f)
            },
            fontSize = 10.sp,
            maxLines = 1
        )
    }
}

@Composable
private fun SubtitleOption(title: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            fontSize = 14.sp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (selected) Icon(Icons.Filled.Check, contentDescription = "已选", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

private fun buildVideoMediaItem(video: File, subtitle: File?): MediaItem {
    val builder = MediaItem.Builder().setUri(Uri.fromFile(video))
    if (subtitle != null) {
        builder.setSubtitleConfigurations(
            listOf(
                MediaItem.SubtitleConfiguration.Builder(Uri.fromFile(subtitle))
                    .setMimeType(SubtitleUtil.mimeFor(subtitle))
                    .setLanguage("und")
                    .setSelectionFlags(C.SELECTION_FLAG_DEFAULT)
                    .build()
            )
        )
    }
    return builder.build()
}

private fun formatSpeed(s: Float): String =
    if (s == s.toInt().toFloat()) s.toInt().toString() else s.toString()

fun formatTime(ms: Long): String {
    val total = (ms.coerceAtLeast(0L)) / 1000
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s)
}

private fun openWithExternalApp(context: Context, file: File, vm: FileViewModel) {
    try {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "video/*")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "用其他应用播放"))
    } catch (_: ActivityNotFoundException) {
        vm.showMessage("没有可用的视频播放器")
    } catch (_: Throwable) {
        vm.showMessage("无法调用其他应用")
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
