@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package us.chongxi.cirrus.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Build
import android.text.format.DateUtils
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import us.chongxi.cirrus.R
import us.chongxi.cirrus.transfer.TransferJob
import java.io.File

@Composable
internal fun PreviewDownloadDialog(job: TransferJob, onCancel: () -> Unit) {
    val total = job.total?.takeIf { it > 0 }
    val progress = total?.let { (job.done.toFloat() / it).coerceIn(0f, 1f) }
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(job.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(stringResource(R.string.preview_preparing))
                if (progress == null) {
                    LinearWavyProgressIndicator(Modifier.fillMaxWidth())
                } else {
                    LinearWavyProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onCancel) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

@Composable
internal fun FilePreview(
    state: CirrusState,
    model: CirrusViewModel,
    snackbar: SnackbarHostState,
) {
    if (state.previewImages.isNotEmpty()) {
        GalleryViewer(
            images = state.previewImages,
            start = state.previewStart,
            onEnsure = model::ensurePreviewImage,
            onClose = model::consumePreview,
        )
        return
    }
    val preview = state.preview ?: return
    val onClose = model::consumePreview
    val context = LocalContext.current
    val unavailable = stringResource(R.string.preview_unavailable)
    val image = preview.mime.startsWith("image/")
    val audio = preview.mime.startsWith("audio/")
    var externalFailed by remember(preview) { mutableStateOf(false) }
    if (!image && !audio) {
        LaunchedEffect(preview) {
            val opened = openExternally(context, preview)
            if (!opened) snackbar.showSnackbar(unavailable)
            onClose()
        }
        return
    }

    if (audio) {
        Dialog(onDismissRequest = onClose) {
            Surface(
                modifier = Modifier.widthIn(max = 440.dp).fillMaxWidth(),
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            preview.name,
                            modifier = Modifier.weight(1f),
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        IconButton(onClick = {
                            if (openExternally(context, preview)) onClose() else externalFailed = true
                        }) {
                            Icon(CirrusIcons.OpenExternal, stringResource(R.string.preview_open_external))
                        }
                        IconButton(onClick = onClose) {
                            Icon(Icons.Rounded.Close, stringResource(R.string.action_close))
                        }
                    }
                    if (externalFailed) Text(unavailable, color = MaterialTheme.colorScheme.error)
                    Box(Modifier.fillMaxWidth().padding(top = 8.dp), contentAlignment = Alignment.Center) {
                        AudioPreview(preview.path)
                    }
                }
            }
        }
        return
    }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            ImagePreview(preview.path, preview.name)
            // A photo viewer keeps its chrome light and floating so the image owns the screen.
            Surface(
                shape = CircleShape,
                color = Color.Black.copy(alpha = 0.45f),
                contentColor = Color.White,
                modifier = Modifier.align(Alignment.TopCenter)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                    .padding(top = 12.dp),
            ) {
                Text(
                    preview.name,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(max = 320.dp).padding(horizontal = 18.dp, vertical = 10.dp),
                )
            }
            HorizontalFloatingToolbar(
                expanded = true,
                modifier = Modifier.align(Alignment.BottomCenter)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                    .padding(bottom = 24.dp),
            ) {
                IconButton(onClick = onClose) {
                    Icon(Icons.Rounded.Close, stringResource(R.string.action_close))
                }
                IconButton(onClick = {
                    if (openExternally(context, preview)) onClose() else externalFailed = true
                }) {
                    Icon(CirrusIcons.OpenExternal, stringResource(R.string.preview_open_external))
                }
            }
            if (externalFailed) {
                Text(
                    unavailable,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.align(Alignment.BottomCenter)
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom))
                        .padding(bottom = 110.dp),
                )
            }
        }
    }
}

/** Full-screen pager over the images of one folder; each page caches lazily when it is reached. */
@Composable
private fun GalleryViewer(
    images: List<PreviewImage>,
    start: Int,
    onEnsure: (String) -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val unavailable = stringResource(R.string.preview_unavailable)
    val pagerState = rememberPagerState(
        initialPage = start.coerceIn(0, (images.size - 1).coerceAtLeast(0)),
    ) { images.size }
    var chromeVisible by remember { mutableStateOf(true) }
    var shareFailed by remember { mutableStateOf(false) }
    val current = images.getOrNull(pagerState.currentPage)

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { page ->
                val image = images.getOrNull(page) ?: return@HorizontalPager
                LaunchedEffect(page) { onEnsure(image.item.id) }
                val path = image.path
                if (path != null) {
                    ImagePreview(path, image.item.name) { chromeVisible = !chromeVisible }
                } else {
                    Box(
                        Modifier.fillMaxSize().clickable { chromeVisible = !chromeVisible },
                        contentAlignment = Alignment.Center,
                    ) {
                        if (image.loading) {
                            LoadingIndicator(Modifier.size(48.dp), color = Color.White)
                        } else {
                            Text(
                                stringResource(R.string.preview_media_failed),
                                color = Color.White,
                                modifier = Modifier.padding(24.dp),
                            )
                        }
                    }
                }
            }
            AnimatedVisibility(
                visible = chromeVisible,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.TopCenter),
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.45f),
                    contentColor = Color.White,
                    modifier = Modifier
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                        .padding(top = 12.dp),
                ) {
                    Text(
                        current?.item?.name.orEmpty(),
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 320.dp).padding(horizontal = 18.dp, vertical = 10.dp),
                    )
                }
            }
            AnimatedVisibility(
                visible = chromeVisible,
                enter = fadeIn(),
                exit = fadeOut(),
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    if (shareFailed) {
                        Text(
                            unavailable,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(bottom = 8.dp),
                        )
                    }
                    HorizontalFloatingToolbar(
                        expanded = true,
                        modifier = Modifier
                            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                            .padding(bottom = 24.dp),
                    ) {
                        IconButton(onClick = onClose) {
                            Icon(Icons.Rounded.Close, stringResource(R.string.action_close))
                        }
                        val path = current?.path
                        IconButton(
                            enabled = path != null,
                            onClick = {
                                shareFailed = path == null ||
                                    !shareFile(context, path, current.item.previewMime() ?: "*/*")
                            },
                        ) {
                            Icon(CirrusIcons.Shared, stringResource(R.string.preview_share))
                        }
                    }
                }
            }
        }
    }
}

private fun shareFile(context: Context, path: String, mime: String): Boolean = runCatching {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", File(path))
    val send = Intent(Intent.ACTION_SEND)
        .setType(mime)
        .putExtra(Intent.EXTRA_STREAM, uri)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}.isSuccess

private fun openExternally(context: Context, preview: PreviewFile): Boolean = runCatching {
    val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", File(preview.path))
    context.startActivity(
        Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, preview.mime)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
    )
}.isSuccess

@Composable
private fun ImagePreview(path: String, name: String, onTap: () -> Unit = {}) {
    var loading by remember(path) { mutableStateOf(true) }
    var bitmap by remember(path) { mutableStateOf<Bitmap?>(null) }
    val reveal = remember(path) { Animatable(0f) }
    LaunchedEffect(path) {
        bitmap = withContext(Dispatchers.IO) {
            runCatching { decodePreviewImage(path) }.getOrNull()
        }
        loading = false
    }
    LaunchedEffect(bitmap) {
        if (bitmap != null) reveal.animateTo(1f, tween(240))
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val decoded = bitmap
        when {
            loading -> CircularProgressIndicator(color = Color.White)
            decoded == null -> Text(
                stringResource(R.string.preview_media_failed),
                color = Color.White,
                modifier = Modifier.padding(24.dp),
            )
            else -> ZoomablePhoto(
                decoded,
                name,
                onTap,
                Modifier.graphicsLayer {
                    alpha = reveal.value
                    val scale = 0.96f + 0.04f * reveal.value
                    scaleX = scale
                    scaleY = scale
                },
            )
        }
    }
}

@Composable
private fun ZoomablePhoto(
    bitmap: Bitmap,
    name: String,
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var viewport by remember { mutableStateOf(IntSize.Zero) }
    var zoom by remember(bitmap, viewport) { mutableStateOf(1f) }
    var offset by remember(bitmap, viewport) { mutableStateOf(Offset.Zero) }
    val center = Offset(viewport.width / 2f, viewport.height / 2f)
    val fit = minOf(viewport.width.toFloat() / bitmap.width, viewport.height.toFloat() / bitmap.height)

    fun transform(anchor: Offset, pan: Offset, targetZoom: Float) {
        val nextZoom = targetZoom.coerceIn(1f, 4f)
        val ratio = nextZoom / zoom
        val nextOffset = offset * ratio + (center - anchor) * (ratio - 1f) + pan
        val limitX = ((bitmap.width * fit * nextZoom - viewport.width) / 2f).coerceAtLeast(0f)
        val limitY = ((bitmap.height * fit * nextZoom - viewport.height) / 2f).coerceAtLeast(0f)
        offset = Offset(nextOffset.x.coerceIn(-limitX, limitX), nextOffset.y.coerceIn(-limitY, limitY))
        zoom = nextZoom
    }

    // At fit scale a single finger must reach the pager, so only two-pointer gestures are consumed
    // here; once zoomed in, panning takes over the image.
    val gesture = if (zoom > 1f) {
        Modifier.pointerInput(bitmap, viewport) {
            detectTransformGestures { anchor, pan, scale, _ -> transform(anchor, pan, zoom * scale) }
        }
    } else {
        Modifier.pointerInput(bitmap, viewport) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                do {
                    val event = awaitPointerEvent()
                    if (event.changes.count { it.pressed } > 1) {
                        val zoomChange = event.calculateZoom()
                        if (zoomChange != 1f) {
                            transform(
                                event.calculateCentroid(useCurrent = true),
                                event.calculatePan(),
                                zoom * zoomChange,
                            )
                            event.changes.forEach { it.consume() }
                        }
                    }
                } while (event.changes.any { it.pressed })
            }
        }
    }
    Box(
        modifier.fillMaxSize().padding(8.dp).onSizeChanged { viewport = it }.clipToBounds()
            .then(gesture)
            .pointerInput(bitmap, viewport, zoom) {
                detectTapGestures(
                    onTap = { onTap() },
                    onDoubleTap = { transform(it, Offset.Zero, if (zoom > 1f) 1f else 2.5f) },
                )
            },
    ) {
        Image(
            bitmap = remember(bitmap) { bitmap.asImageBitmap() },
            contentDescription = name,
            modifier = Modifier.fillMaxSize().graphicsLayer {
                scaleX = zoom
                scaleY = zoom
                translationX = offset.x
                translationY = offset.y
            },
            contentScale = ContentScale.Fit,
        )
    }
}

private fun decodePreviewImage(path: String): Bitmap? {
    val maxDimension = 2048
    if (Build.VERSION.SDK_INT >= 28) {
        return ImageDecoder.decodeBitmap(ImageDecoder.createSource(File(path))) { decoder, info, _ ->
            val size = info.size
            val divisor = maxOf(size.width, size.height).toDouble() / maxDimension
            if (divisor > 1.0) {
                decoder.setTargetSize((size.width / divisor).toInt().coerceAtLeast(1), (size.height / divisor).toInt().coerceAtLeast(1))
            }
        }
    }
    val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeFile(path, options)
    var sample = 1
    while (maxOf(options.outWidth, options.outHeight) / sample > maxDimension) sample *= 2
    options.inJustDecodeBounds = false
    options.inSampleSize = sample
    return BitmapFactory.decodeFile(path, options)
}

@Composable
private fun AudioPreview(path: String) {
    val audioManager = LocalContext.current.getSystemService(AudioManager::class.java)
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var player by remember(path) { mutableStateOf<MediaPlayer?>(null) }
    var focus by remember(path) { mutableStateOf<AudioFocusRequest?>(null) }
    var ready by remember(path) { mutableStateOf(false) }
    var failed by remember(path) { mutableStateOf(false) }
    var playing by remember(path) { mutableStateOf(false) }
    var position by remember(path) { mutableStateOf(0) }
    var duration by remember(path) { mutableStateOf(0) }
    var scrub by remember(path) { mutableStateOf<Float?>(null) }
    var focusDenied by remember(path) { mutableStateOf(false) }

    fun seekTo(target: Int) {
        val destination = target.coerceIn(0, duration)
        if (runCatching { checkNotNull(player).seekTo(destination) }.isSuccess) {
            position = destination
        } else {
            failed = true
        }
    }

    fun pause() {
        if (playing) {
            runCatching {
                player?.let {
                    it.pause()
                    position = it.currentPosition
                }
            }
        }
        playing = false
        focus?.let { audioManager?.abandonAudioFocusRequest(it) }
    }

    DisposableEffect(path, lifecycle, audioManager) {
        val media = MediaPlayer()
        player = media
        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA)
            .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
            .build()
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(attributes)
            .setWillPauseWhenDucked(true)
            .setOnAudioFocusChangeListener { change -> if (change < 0) pause() }
            .build()
        focus = request
        media.setOnPreparedListener {
            duration = it.duration.coerceAtLeast(0)
            ready = true
        }
        media.setOnCompletionListener {
            playing = false
            position = duration
            audioManager?.abandonAudioFocusRequest(request)
        }
        media.setOnErrorListener { _, _, _ ->
            playing = false
            failed = true
            audioManager?.abandonAudioFocusRequest(request)
            true
        }
        failed = runCatching {
            media.setAudioAttributes(attributes)
            media.setDataSource(path)
            media.prepareAsync()
        }.isFailure
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_STOP) pause() }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            audioManager?.abandonAudioFocusRequest(request)
            media.release()
        }
    }

    LaunchedEffect(playing) {
        while (playing) {
            position = runCatching { player?.currentPosition }.getOrNull() ?: position
            delay(250)
        }
    }

    when {
        failed -> Text(stringResource(R.string.preview_media_failed), Modifier.padding(24.dp))
        !ready -> CircularProgressIndicator()
        else -> Column(
            Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (duration > 0) {
                Column {
                    Slider(
                        value = scrub ?: position.toFloat().coerceIn(0f, duration.toFloat()),
                        onValueChange = { scrub = it },
                        onValueChangeFinished = {
                            scrub?.let { seekTo(it.toInt()) }
                            scrub = null
                        },
                        valueRange = 0f..duration.toFloat(),
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        val style = MaterialTheme.typography.labelLarge
                        Text(DateUtils.formatElapsedTime(((scrub?.toInt() ?: position) / 1_000).toLong()), style = style)
                        Text(DateUtils.formatElapsedTime((duration / 1_000).toLong()), style = style)
                    }
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilledTonalIconButton(enabled = duration > 0 && position > 0, onClick = { seekTo(position - 10_000) }) {
                    Icon(CirrusIcons.ReplayTen, stringResource(R.string.preview_back_ten))
                }
                FilledIconButton(
                    modifier = Modifier.size(56.dp),
                    onClick = {
                        focusDenied = false
                        if (playing) {
                            pause()
                        } else if (focus?.let { audioManager?.requestAudioFocus(it) } == AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
                            if (duration > 0 && position >= duration) seekTo(0)
                            playing = !failed && runCatching { checkNotNull(player).start() }.isSuccess
                            if (!playing) {
                                pause()
                                failed = true
                            }
                        } else {
                            focusDenied = true
                        }
                    },
                ) {
                    Icon(
                        if (playing) CirrusIcons.Pause else CirrusIcons.Play,
                        stringResource(if (playing) R.string.preview_pause else R.string.preview_play),
                    )
                }
                FilledTonalIconButton(enabled = duration > 0 && position < duration, onClick = { seekTo(position + 10_000) }) {
                    Icon(CirrusIcons.ForwardTen, stringResource(R.string.preview_forward_ten))
                }
            }
            if (focusDenied) {
                Text(
                    stringResource(R.string.preview_audio_busy),
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
    }
}
