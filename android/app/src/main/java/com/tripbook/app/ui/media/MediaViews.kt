package com.tripbook.app.ui.media

import android.widget.VideoView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.tripbook.app.data.model.NoteBlock
import java.io.File

/** 媒体工具：图片（含 GIF/动态 WebP 自动播放）、视频/Live Photo 动态部分（循环静音自动播放）。 */

fun isVideoName(name: String): Boolean {
    val n = name.lowercase()
    return n.endsWith(".mp4") || n.endsWith(".mov") || n.endsWith(".m4v") || n.endsWith(".webm") || n.endsWith(".3gp")
}

@Composable
fun MediaImage(file: File, modifier: Modifier = Modifier, contentScale: ContentScale = ContentScale.Crop) {
    val ctx = LocalContext.current
    AsyncImage(
        model = ImageRequest.Builder(ctx).data(file).crossfade(false).build(),
        contentDescription = null,
        modifier = modifier,
        contentScale = contentScale,
    )
}

/** 缩略图：图片/动图/视频首帧（视频叠加播放角标） */
@Composable
fun MediaThumb(file: File, modifier: Modifier = Modifier, video: Boolean = false) {
    Box(modifier) {
        MediaImage(file, Modifier.matchParentSize(), ContentScale.Crop)
        if (video) {
            Box(
                Modifier.matchParentSize().background(Color.Black.copy(alpha = 0.3f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(Icons.Filled.PlayArrow, null, Modifier.size(24.dp), tint = Color.White)
            }
        }
    }
}

/** 视频播放：进页即自动播放，循环、静音（Live Photo 效果）；可点击取消静音 */
@Composable
fun VideoPlayer(file: File, modifier: Modifier = Modifier, loop: Boolean = true, muted: Boolean = true) {
    var soundOn by remember { mutableStateOf(!muted) }
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            VideoView(ctx).apply {
                tag = "miles_video"
                setOnPreparedListener { mp ->
                    mp.isLooping = loop
                    val vol = if (soundOn) 1f else 0f
                    mp.setVolume(vol, vol)
                    start()
                }
                setVideoPath(file.path)
            }
        },
        update = { vv ->
            if (vv.tag == "miles_video") {
                // 声音开关切换时更新音量，不重启播放
                runCatching {
                    val field = VideoView::class.java.getDeclaredField("mMediaPlayer")
                    field.isAccessible = true
                    val mp = field.get(vv) as? android.media.MediaPlayer
                    val vol = if (soundOn) 1f else 0f
                    mp?.setVolume(vol, vol)
                }
            }
        },
    )
}

@Composable
private fun ZoomableMedia(file: File, modifier: Modifier = Modifier) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    Box(
        modifier
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, _ ->
                    scale = (scale * zoom).coerceIn(1f, 5f)
                    offset = if (scale > 1f) offset + pan else Offset.Zero
                }
            }
            .pointerInput(Unit) {
                detectTapGestures(onDoubleTap = {
                    if (scale > 1f) { scale = 1f; offset = Offset.Zero } else scale = 2.5f
                })
            },
        contentAlignment = Alignment.Center,
    ) {
        MediaImage(
            file,
            Modifier.fillMaxSize().graphicsLayer {
                scaleX = scale
                scaleY = scale
                translationX = offset.x
                translationY = offset.y
            },
            ContentScale.Fit,
        )
    }
}

/** 全屏媒体查看：横向翻页、双指缩放、双击放大、视频/动图自动播放 */
@Composable
fun MediaViewerDialog(media: List<String>, startIndex: Int, mediaDir: File, onDismiss: () -> Unit) {
    if (media.isEmpty()) return
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        val pager = rememberPagerState(initialPage = startIndex.coerceIn(0, media.size - 1)) { media.size }
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            HorizontalPager(state = pager, modifier = Modifier.fillMaxSize()) { page ->
                val name = media[page]
                val file = File(mediaDir, name)
                if (isVideoName(name)) {
                    VideoPlayer(file, Modifier.fillMaxSize(), loop = true, muted = false)
                } else {
                    ZoomableMedia(file, Modifier.fillMaxSize())
                }
            }
            Row(
                Modifier.fillMaxWidth().align(Alignment.TopCenter).padding(start = 8.dp, end = 8.dp, top = 28.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Filled.Close, "close", tint = Color.White)
                }
                Spacer(Modifier.weight(1f))
                Text(
                    "${pager.currentPage + 1} / ${media.size}",
                    color = Color.White,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(end = 12.dp),
                )
            }
        }
    }
}

/** 备注正文：按 note_blocks 原顺序渲染文字与图片/视频（微信公众号式图文穿插） */
@Composable
fun NoteBlocksView(
    blocks: List<NoteBlock>,
    mediaDir: File,
    onOpenMedia: (List<String>, Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val media = blocks.filter { it.type != "text" && !it.media.isNullOrBlank() }.map { it.media!! }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        blocks.forEach { nb ->
            when {
                nb.type == "text" -> if (!nb.content.isNullOrBlank()) {
                    Text(
                        nb.content,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        lineHeight = 22.sp,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                !nb.media.isNullOrBlank() -> {
                    val idx = media.indexOf(nb.media)
                    val file = File(mediaDir, nb.media)
                    Box(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable {
                            if (idx >= 0) onOpenMedia(media, idx)
                        }
                    ) {
                        if (nb.type == "video") {
                            VideoPlayer(file, Modifier.fillMaxWidth().aspectRatio(16f / 9f), loop = true, muted = true)
                        } else {
                            MediaImage(file, Modifier.fillMaxWidth().heightIn(max = 420.dp), ContentScale.Fit)
                        }
                    }
                }
            }
        }
    }
}
