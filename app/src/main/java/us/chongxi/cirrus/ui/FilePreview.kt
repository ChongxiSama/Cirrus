@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package us.chongxi.cirrus.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
import android.graphics.ImageDecoder
import android.graphics.pdf.PdfRenderer
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Build
import android.os.ParcelFileDescriptor
import android.text.format.DateUtils
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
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
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import us.chongxi.cirrus.R
import us.chongxi.cirrus.transfer.TransferJob
import java.io.File
import kotlin.math.abs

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
    val video = preview.mime.startsWith("video/")
    val audio = preview.mime.startsWith("audio/")
    val pdf = preview.mime.equals("application/pdf", ignoreCase = true)
    val text = isTextPreviewMime(preview.mime)
    var externalFailed by remember(preview) { mutableStateOf(false) }
    if (!image && !video && !audio && !pdf && !text) {
        LaunchedEffect(preview) {
            val opened = openExternally(context, preview)
            if (!opened) snackbar.showSnackbar(unavailable)
            onClose()
        }
        return
    }

    if (video) {
        VideoPreviewDialog(
            preview = preview,
            externalFailed = externalFailed,
            unavailable = unavailable,
            onShare = {
                if (!shareFile(context, preview.path, preview.mime)) externalFailed = true
            },
            onOpenExternal = {
                if (openExternally(context, preview)) onClose() else externalFailed = true
            },
            onClose = onClose,
        )
        return
    }

    if (pdf) {
        PdfPreviewDialog(
            preview = preview,
            externalFailed = externalFailed,
            unavailable = unavailable,
            onOpenExternal = {
                if (openExternally(context, preview)) onClose() else externalFailed = true
            },
            onClose = onClose,
        )
        return
    }

    if (text) {
        TextPreviewDialog(
            preview = preview,
            externalFailed = externalFailed,
            unavailable = unavailable,
            onOpenExternal = {
                if (openExternally(context, preview)) onClose() else externalFailed = true
            },
            onClose = onClose,
        )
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
    var backdropAlpha by remember { mutableFloatStateOf(1f) }
    val current = images.getOrNull(pagerState.currentPage)
    val effects = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    val saveLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("*/*")) { uri ->
        val path = current?.path ?: return@rememberLauncherForActivityResult
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    File(path).inputStream().use { it.copyTo(out) }
                }
            }
        }
    }

    LaunchedEffect(pagerState.currentPage, images.size) {
        val idx = pagerState.currentPage
        listOf(idx, idx - 1, idx + 1).forEach { neighbor ->
            images.getOrNull(neighbor)?.let { onEnsure(it.item.id) }
        }
    }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = backdropAlpha))) {
            HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { page ->
                val image = images.getOrNull(page) ?: return@HorizontalPager
                val path = image.path
                if (path != null) {
                    ImagePreview(
                        path = path,
                        name = image.item.name,
                        active = page == pagerState.currentPage,
                        onDismissProgress = { progress ->
                            if (page == pagerState.currentPage) {
                                backdropAlpha = (1f - progress * 0.65f).coerceIn(0.35f, 1f)
                            }
                        },
                        onDismiss = onClose,
                        onTap = { chromeVisible = !chromeVisible },
                    )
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
                enter = fadeIn(effects),
                exit = fadeOut(effects),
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
                    Row(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            current?.item?.name.orEmpty(),
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 220.dp),
                        )
                        if (images.size > 1) {
                            Text(
                                "${pagerState.currentPage + 1} / ${images.size}",
                                style = MaterialTheme.typography.labelMedium,
                                color = Color.White.copy(alpha = 0.72f),
                            )
                        }
                    }
                }
            }
            AnimatedVisibility(
                visible = chromeVisible,
                enter = fadeIn(effects),
                exit = fadeOut(effects),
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
                            onClick = { current?.item?.name?.let { saveLauncher.launch(it) } },
                        ) {
                            Icon(CirrusIcons.Download, stringResource(R.string.action_download))
                        }
                        IconButton(
                            enabled = path != null,
                            onClick = {
                                shareFailed = path == null ||
                                    !shareFile(context, path, current.item.previewMime() ?: "*/*")
                            },
                        ) {
                            Icon(CirrusIcons.Shared, stringResource(R.string.preview_share))
                        }
                        IconButton(
                            enabled = path != null,
                            onClick = {
                                if (path != null && current != null) {
                                    val ok = openExternally(
                                        context,
                                        PreviewFile(path, current.item.previewMime() ?: "image/*", current.item.name),
                                    )
                                    if (!ok) shareFailed = true
                                }
                            },
                        ) {
                            Icon(CirrusIcons.OpenExternal, stringResource(R.string.preview_open_external))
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
private fun ImagePreview(
    path: String,
    name: String,
    active: Boolean = true,
    onDismissProgress: (Float) -> Unit = {},
    onDismiss: (() -> Unit)? = null,
    onTap: () -> Unit = {},
) {
    var loading by remember(path) { mutableStateOf(true) }
    var bitmap by remember(path) { mutableStateOf<Bitmap?>(null) }
    val reveal = remember(path) { Animatable(0f) }
    val effects = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    LaunchedEffect(path) {
        bitmap = withContext(Dispatchers.IO) {
            runCatching { decodePreviewImage(path) }.getOrNull()
        }
        loading = false
    }
    LaunchedEffect(bitmap) {
        if (bitmap != null) reveal.animateTo(1f, effects)
    }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val decoded = bitmap
        when {
            loading -> LoadingIndicator(Modifier.size(48.dp), color = Color.White)
            decoded == null -> Text(
                stringResource(R.string.preview_media_failed),
                color = Color.White,
                modifier = Modifier.padding(24.dp),
            )
            else -> ZoomablePhoto(
                bitmap = decoded,
                name = name,
                active = active,
                onDismissProgress = onDismissProgress,
                onDismiss = onDismiss,
                onTap = onTap,
                modifier = Modifier.graphicsLayer {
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
    active: Boolean,
    onDismissProgress: (Float) -> Unit,
    onDismiss: (() -> Unit)?,
    onTap: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val dismissThresholdPx = with(density) { 120.dp.toPx() }
    val spatial = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    val offsetSpatial = MaterialTheme.motionScheme.defaultSpatialSpec<Offset>()

    var viewport by remember { mutableStateOf(IntSize.Zero) }
    val zoomAnim = remember(bitmap, viewport) { Animatable(1f) }
    val offsetAnim = remember(bitmap, viewport) { Animatable(Offset.Zero, Offset.VectorConverter) }
    val dismissY = remember(bitmap) { Animatable(0f) }

    val zoom = zoomAnim.value
    val offset = offsetAnim.value
    val center = Offset(viewport.width / 2f, viewport.height / 2f)
    val fit = if (viewport.width > 0 && viewport.height > 0) {
        minOf(viewport.width.toFloat() / bitmap.width, viewport.height.toFloat() / bitmap.height)
    } else 1f

    LaunchedEffect(active) {
        if (!active && zoomAnim.value != 1f) {
            zoomAnim.snapTo(1f)
            offsetAnim.snapTo(Offset.Zero)
        }
    }

    fun computeTarget(anchor: Offset, pan: Offset, targetZoom: Float): Pair<Float, Offset> {
        val nextZoom = targetZoom.coerceIn(1f, 4f)
        val curZoom = zoomAnim.value.coerceAtLeast(1f)
        val ratio = nextZoom / curZoom
        val nextOffset = offsetAnim.value * ratio + (center - anchor) * (ratio - 1f) + pan
        val limitX = ((bitmap.width * fit * nextZoom - viewport.width) / 2f).coerceAtLeast(0f)
        val limitY = ((bitmap.height * fit * nextZoom - viewport.height) / 2f).coerceAtLeast(0f)
        return nextZoom to Offset(nextOffset.x.coerceIn(-limitX, limitX), nextOffset.y.coerceIn(-limitY, limitY))
    }

    fun snapTransform(anchor: Offset, pan: Offset, targetZoom: Float) {
        val (nextZoom, clampedOffset) = computeTarget(anchor, pan, targetZoom)
        scope.launch {
            zoomAnim.snapTo(nextZoom)
            offsetAnim.snapTo(clampedOffset)
        }
    }

    fun animateTransform(anchor: Offset, targetZoom: Float) {
        val (nextZoom, clampedOffset) = computeTarget(anchor, Offset.Zero, targetZoom)
        scope.launch { zoomAnim.animateTo(nextZoom, spatial) }
        scope.launch { offsetAnim.animateTo(clampedOffset, offsetSpatial) }
    }

    val gesture = if (zoom > 1.02f) {
        Modifier.pointerInput(bitmap, viewport) {
            detectTransformGestures { anchor, pan, scale, _ -> snapTransform(anchor, pan, zoomAnim.value * scale) }
        }
    } else {
        Modifier
            .pointerInput(bitmap, viewport) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        if (event.changes.count { it.pressed } > 1) {
                            val zoomChange = event.calculateZoom()
                            if (zoomChange != 1f) {
                                snapTransform(
                                    event.calculateCentroid(useCurrent = true),
                                    event.calculatePan(),
                                    zoomAnim.value * zoomChange,
                                )
                                event.changes.forEach { it.consume() }
                            }
                        }
                    } while (event.changes.any { it.pressed })
                }
            }
            .let { base ->
                if (onDismiss == null) base else base.pointerInput(bitmap, dismissThresholdPx) {
                    detectVerticalDragGestures(
                        onDragEnd = {
                            if (abs(dismissY.value) > dismissThresholdPx) {
                                onDismiss()
                            } else {
                                onDismissProgress(0f)
                                scope.launch { dismissY.animateTo(0f, spatial) }
                            }
                        },
                        onDragCancel = {
                            onDismissProgress(0f)
                            scope.launch { dismissY.animateTo(0f, spatial) }
                        },
                        onVerticalDrag = { change, dragAmount ->
                            change.consume()
                            val next = dismissY.value + dragAmount
                            scope.launch { dismissY.snapTo(next) }
                            onDismissProgress((abs(next) / dismissThresholdPx).coerceIn(0f, 1f))
                        },
                    )
                }
            }
    }
    Box(
        modifier.fillMaxSize().padding(8.dp).onSizeChanged { viewport = it }.clipToBounds()
            .then(gesture)
            .pointerInput(bitmap, viewport) {
                detectTapGestures(
                    onTap = { onTap() },
                    onDoubleTap = { tap ->
                        animateTransform(tap, if (zoomAnim.value > 1.05f) 1f else 2.5f)
                    },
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
                translationY = offset.y + dismissY.value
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

private fun isTextPreviewMime(mime: String): Boolean {
    val lower = mime.lowercase()
    return lower.startsWith("text/") || lower in setOf(
        "application/json",
        "application/xml",
        "application/javascript",
        "application/x-javascript",
        "application/x-sh",
        "application/x-yaml",
        "application/yaml",
        "application/toml",
        "application/sql",
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TextPreviewDialog(
    preview: PreviewFile,
    externalFailed: Boolean,
    unavailable: String,
    onOpenExternal: () -> Unit,
    onClose: () -> Unit,
) {
    val isMarkdown = preview.name.endsWith(".md", ignoreCase = true) ||
        preview.name.endsWith(".markdown", ignoreCase = true) ||
        preview.mime.equals("text/markdown", ignoreCase = true)
    var renderMarkdown by remember(preview.path) { mutableStateOf(isMarkdown) }
    var content by remember(preview.path) { mutableStateOf<String?>(null) }
    var failed by remember(preview.path) { mutableStateOf(false) }
    LaunchedEffect(preview.path) {
        val loaded = withContext(Dispatchers.IO) {
            runCatching {
                val file = File(preview.path)
                val maxBytes = 512 * 1024
                file.inputStream().use { stream ->
                    val buffer = ByteArray(maxBytes + 1)
                    var read = 0
                    while (read < buffer.size) {
                        val n = stream.read(buffer, read, buffer.size - read)
                        if (n <= 0) break
                        read += n
                    }
                    val text = String(buffer, 0, minOf(read, maxBytes), Charsets.UTF_8)
                    if (read > maxBytes) "$text\n\n…" else text
                }
            }.getOrNull()
        }
        if (loaded != null) content = loaded else failed = true
    }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.surface,
            topBar = {
                TopAppBar(
                    title = { Text(preview.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    navigationIcon = {
                        IconButton(onClick = onClose) {
                            Icon(Icons.Rounded.Close, stringResource(R.string.action_close))
                        }
                    },
                    actions = {
                        if (isMarkdown) {
                            IconToggleButton(checked = !renderMarkdown, onCheckedChange = { renderMarkdown = !it }) {
                                Icon(CirrusIcons.Code, null)
                            }
                        }
                        IconButton(onClick = onOpenExternal) {
                            Icon(CirrusIcons.OpenExternal, stringResource(R.string.preview_open_external))
                        }
                    },
                )
            },
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding)) {
                when {
                    failed -> Text(
                        unavailable,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.align(Alignment.Center).padding(24.dp),
                    )
                    content == null -> LoadingIndicator(Modifier.align(Alignment.Center))
                    else -> Column(
                        Modifier.fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                    ) {
                        if (externalFailed) {
                            Text(
                                unavailable,
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(bottom = 8.dp),
                            )
                        }
                        SelectionContainer {
                            if (renderMarkdown) {
                                MarkdownBody(content.orEmpty())
                            } else {
                                Text(
                                    content.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MarkdownBody(source: String) {
    val blocks = remember(source) { parseMarkdownBlocks(source) }
    val colors = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        blocks.forEach { block ->
            when (block) {
                is MdBlock.Heading -> {
                    val style = when (block.level) {
                        1 -> MaterialTheme.typography.headlineSmallEmphasized
                        2 -> MaterialTheme.typography.titleLargeEmphasized
                        3 -> MaterialTheme.typography.titleMediumEmphasized
                        else -> MaterialTheme.typography.titleSmallEmphasized
                    }
                    Text(
                        inlineMarkdown(block.text, colors.primary, colors.surfaceContainerHighest),
                        style = style,
                        modifier = Modifier.padding(top = if (block.level <= 2) 6.dp else 2.dp),
                    )
                }
                is MdBlock.Code -> Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = colors.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        block.code,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                        modifier = Modifier
                            .horizontalScroll(rememberScrollState())
                            .padding(14.dp),
                    )
                }
                is MdBlock.Quote -> Row(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Box(
                        Modifier.size(3.dp, 20.dp)
                            .background(colors.primary, CircleShape),
                    )
                    Text(
                        inlineMarkdown(block.text, colors.primary, colors.surfaceContainerHighest),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                }
                is MdBlock.ListItem -> Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        block.marker,
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.primary,
                    )
                    Text(
                        inlineMarkdown(block.text, colors.primary, colors.surfaceContainerHighest),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                }
                MdBlock.Divider -> HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                is MdBlock.Paragraph -> Text(
                    inlineMarkdown(block.text, colors.primary, colors.surfaceContainerHighest),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

private sealed interface MdBlock {
    data class Heading(val level: Int, val text: String) : MdBlock
    data class Code(val code: String) : MdBlock
    data class Quote(val text: String) : MdBlock
    data class ListItem(val marker: String, val text: String) : MdBlock
    data object Divider : MdBlock
    data class Paragraph(val text: String) : MdBlock
}

private fun parseMarkdownBlocks(source: String): List<MdBlock> {
    val lines = source.replace("\r\n", "\n").lines()
    val out = mutableListOf<MdBlock>()
    val paragraph = mutableListOf<String>()
    var i = 0
    fun flushParagraph() {
        if (paragraph.isNotEmpty()) {
            out += MdBlock.Paragraph(paragraph.joinToString(" "))
            paragraph.clear()
        }
    }
    while (i < lines.size) {
        val line = lines[i]
        val trimmed = line.trim()
        when {
            trimmed.startsWith("```") -> {
                flushParagraph()
                i++
                val codeLines = mutableListOf<String>()
                while (i < lines.size && !lines[i].trim().startsWith("```")) {
                    codeLines += lines[i]
                    i++
                }
                out += MdBlock.Code(codeLines.joinToString("\n"))
            }
            trimmed.isEmpty() -> flushParagraph()
            trimmed == "---" || trimmed == "***" || trimmed == "___" -> {
                flushParagraph()
                out += MdBlock.Divider
            }
            trimmed.startsWith("#") && trimmed.takeWhile { it == '#' }.length in 1..6 &&
                trimmed.getOrNull(trimmed.takeWhile { it == '#' }.length) == ' ' -> {
                flushParagraph()
                val level = trimmed.takeWhile { it == '#' }.length
                out += MdBlock.Heading(level, trimmed.drop(level + 1).trim())
            }
            trimmed.startsWith("> ") -> {
                flushParagraph()
                out += MdBlock.Quote(trimmed.drop(2))
            }
            trimmed.startsWith("- ") || trimmed.startsWith("* ") -> {
                flushParagraph()
                out += MdBlock.ListItem("•", trimmed.drop(2))
            }
            Regex("^\\d+\\.\\s+.*").matches(trimmed) -> {
                flushParagraph()
                val dot = trimmed.indexOf('.')
                out += MdBlock.ListItem(trimmed.substring(0, dot + 1), trimmed.substring(dot + 1).trimStart())
            }
            else -> paragraph += trimmed
        }
        i++
    }
    flushParagraph()
    return out
}

private fun inlineMarkdown(
    text: String,
    linkColor: Color,
    codeBg: Color,
): AnnotatedString = buildAnnotatedString {
    var i = 0
    while (i < text.length) {
        when {
            text.startsWith("**", i) -> {
                val end = text.indexOf("**", i + 2)
                if (end > i + 2) {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                        append(text.substring(i + 2, end))
                    }
                    i = end + 2
                } else {
                    append(text[i++])
                }
            }
            text[i] == '*' -> {
                val end = text.indexOf('*', i + 1)
                if (end > i + 1) {
                    withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                        append(text.substring(i + 1, end))
                    }
                    i = end + 1
                } else {
                    append(text[i++])
                }
            }
            text[i] == '`' -> {
                val end = text.indexOf('`', i + 1)
                if (end > i + 1) {
                    withStyle(SpanStyle(fontFamily = FontFamily.Monospace, background = codeBg)) {
                        append(text.substring(i + 1, end))
                    }
                    i = end + 1
                } else {
                    append(text[i++])
                }
            }
            text[i] == '[' -> {
                val closeBracket = text.indexOf(']', i + 1)
                val openParen = if (closeBracket > i && text.getOrNull(closeBracket + 1) == '(') closeBracket + 1 else -1
                val closeParen = if (openParen > 0) text.indexOf(')', openParen + 1) else -1
                if (closeParen > openParen) {
                    withStyle(SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline)) {
                        append(text.substring(i + 1, closeBracket))
                    }
                    i = closeParen + 1
                } else {
                    append(text[i++])
                }
            }
            else -> append(text[i++])
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PdfPreviewDialog(
    preview: PreviewFile,
    externalFailed: Boolean,
    unavailable: String,
    onOpenExternal: () -> Unit,
    onClose: () -> Unit,
) {
    var pageCount by remember(preview.path) { mutableIntStateOf(0) }
    var failed by remember(preview.path) { mutableStateOf(false) }
    val holder = remember(preview.path) {
        runCatching {
            val fd = ParcelFileDescriptor.open(File(preview.path), ParcelFileDescriptor.MODE_READ_ONLY)
            val renderer = PdfRenderer(fd)
            fd to renderer
        }.onFailure { failed = true }.getOrNull()
    }
    LaunchedEffect(holder) {
        pageCount = holder?.second?.pageCount ?: 0
    }
    DisposableEffect(holder) {
        onDispose {
            runCatching { holder?.second?.close() }
            runCatching { holder?.first?.close() }
        }
    }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text(preview.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (pageCount > 0) {
                                Text(
                                    "$pageCount",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = onClose) {
                            Icon(Icons.Rounded.Close, stringResource(R.string.action_close))
                        }
                    },
                    actions = {
                        IconButton(onClick = onOpenExternal) {
                            Icon(CirrusIcons.OpenExternal, stringResource(R.string.preview_open_external))
                        }
                    },
                )
            },
        ) { padding ->
            Box(Modifier.fillMaxSize().padding(padding)) {
                if (failed || holder == null) {
                    Text(
                        unavailable,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.align(Alignment.Center).padding(24.dp),
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (externalFailed) {
                            item {
                                Text(unavailable, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        items(pageCount) { pageIndex ->
                            PdfPageItem(renderer = holder.second, pageIndex = pageIndex)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PdfPageItem(renderer: PdfRenderer, pageIndex: Int) {
    var bitmap by remember(renderer, pageIndex) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(renderer, pageIndex) {
        bitmap = withContext(Dispatchers.IO) {
            synchronized(renderer) {
                runCatching {
                    renderer.openPage(pageIndex).use { page ->
                        val targetWidth = 1440
                        val scale = targetWidth.toFloat() / page.width.coerceAtLeast(1)
                        val targetHeight = (page.height * scale).toInt().coerceAtLeast(1)
                        val out = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)
                        out.eraseColor(AndroidColor.WHITE)
                        page.render(out, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                        out.asImageBitmap()
                    }
                }.getOrNull()
            }
        }
    }
    Surface(
        shape = MaterialTheme.shapes.medium,
        color = Color.White,
        shadowElevation = 2.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        val pageBitmap = bitmap
        if (pageBitmap != null) {
            Image(
                bitmap = pageBitmap,
                contentDescription = null,
                contentScale = ContentScale.FillWidth,
                modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium),
            )
        } else {
            Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) {
                LoadingIndicator(Modifier.size(28.dp))
            }
        }
    }
}

@Composable
private fun VideoPreviewDialog(
    preview: PreviewFile,
    externalFailed: Boolean,
    unavailable: String,
    onShare: () -> Unit,
    onOpenExternal: () -> Unit,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val audioManager = context.getSystemService(AudioManager::class.java)
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val effects = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()

    var chromeVisible by remember { mutableStateOf(true) }
    var ready by remember(preview.path) { mutableStateOf(false) }
    var failed by remember(preview.path) { mutableStateOf(false) }
    var playing by remember(preview.path) { mutableStateOf(false) }
    var position by remember(preview.path) { mutableIntStateOf(0) }
    var duration by remember(preview.path) { mutableIntStateOf(0) }
    var scrub by remember(preview.path) { mutableStateOf<Float?>(null) }
    var videoViewRef by remember(preview.path) { mutableStateOf<VideoView?>(null) }
    var focusRequest by remember(preview.path) { mutableStateOf<AudioFocusRequest?>(null) }

    fun abandonFocus() {
        focusRequest?.let { audioManager?.abandonAudioFocusRequest(it) }
    }

    fun pauseVideo() {
        videoViewRef?.let { if (it.isPlaying) it.pause() }
        playing = false
        abandonFocus()
    }

    fun requestAndStart(view: VideoView) {
        val granted = focusRequest?.let {
            audioManager?.requestAudioFocus(it) == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
        } ?: true
        if (granted) {
            view.start()
            playing = true
        }
    }

    DisposableEffect(preview.path) {
        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_MOVIE)
                    .build(),
            )
            .setOnAudioFocusChangeListener { change ->
                if (change == AudioManager.AUDIOFOCUS_LOSS || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT) {
                    pauseVideo()
                }
            }
            .build()
        focusRequest = req
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE) pauseVideo()
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            abandonFocus()
            runCatching { videoViewRef?.stopPlayback() }
        }
    }

    LaunchedEffect(playing, ready) {
        while (playing && ready) {
            videoViewRef?.let { view ->
                position = view.currentPosition.coerceAtLeast(0)
            }
            delay(250)
        }
    }

    fun seekTo(ms: Int) {
        val view = videoViewRef ?: return
        val clamped = ms.coerceIn(0, duration.coerceAtLeast(0))
        view.seekTo(clamped)
        position = clamped
    }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(
            Modifier.fillMaxSize()
                .background(Color.Black)
                .clickable(
                    interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() },
                    indication = null,
                ) { chromeVisible = !chromeVisible },
        ) {
            AndroidView(
                factory = { ctx ->
                    VideoView(ctx).apply {
                        setVideoPath(preview.path)
                        setOnPreparedListener { mp ->
                            duration = mp.duration.coerceAtLeast(0)
                            ready = true
                            requestAndStart(this)
                        }
                        setOnCompletionListener {
                            playing = false
                            position = duration
                            abandonFocus()
                            chromeVisible = true
                        }
                        setOnErrorListener { _, _, _ ->
                            failed = true
                            playing = false
                            abandonFocus()
                            true
                        }
                        videoViewRef = this
                    }
                },
                modifier = Modifier.align(Alignment.Center),
            )

            if (!ready && !failed) {
                LoadingIndicator(Modifier.size(48.dp).align(Alignment.Center), color = Color.White)
            }

            if (failed) {
                Column(
                    Modifier.align(Alignment.Center).padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(stringResource(R.string.preview_media_failed), color = Color.White)
                    TextButton(onClick = onOpenExternal) {
                        Text(stringResource(R.string.preview_open_external), color = MaterialTheme.colorScheme.primaryContainer)
                    }
                }
            }

            AnimatedVisibility(
                visible = chromeVisible,
                enter = fadeIn(effects),
                exit = fadeOut(effects),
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
                        preview.name,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.widthIn(max = 320.dp).padding(horizontal = 18.dp, vertical = 10.dp),
                    )
                }
            }

            AnimatedVisibility(
                visible = chromeVisible,
                enter = fadeIn(effects),
                exit = fadeOut(effects),
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                Surface(
                    shape = MaterialTheme.shapes.extraLarge,
                    color = Color.Black.copy(alpha = 0.68f),
                    contentColor = Color.White,
                    modifier = Modifier
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                        .padding(horizontal = 16.dp, vertical = 20.dp)
                        .widthIn(max = 460.dp)
                        .fillMaxWidth(),
                ) {
                    Column(
                        Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        if (externalFailed) {
                            Text(unavailable, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                        }
                        if (duration > 0) {
                            Slider(
                                value = (scrub ?: position.toFloat()).coerceIn(0f, duration.toFloat()),
                                onValueChange = { scrub = it },
                                onValueChangeFinished = {
                                    scrub?.let { seekTo(it.toInt()) }
                                    scrub = null
                                },
                                valueRange = 0f..duration.toFloat(),
                            )
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(
                                    DateUtils.formatElapsedTime(((scrub?.toInt() ?: position) / 1000).toLong()),
                                    style = MaterialTheme.typography.labelSmall,
                                )
                                Text(
                                    DateUtils.formatElapsedTime((duration / 1000).toLong()),
                                    style = MaterialTheme.typography.labelSmall,
                                )
                            }
                        }
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            IconButton(onClick = onClose) {
                                Icon(Icons.Rounded.Close, stringResource(R.string.action_close))
                            }
                            IconButton(enabled = ready && duration > 0, onClick = { seekTo(position - 10_000) }) {
                                Icon(CirrusIcons.ReplayTen, stringResource(R.string.preview_back_ten))
                            }
                            FilledIconButton(
                                enabled = ready && !failed,
                                onClick = {
                                    val view = videoViewRef ?: return@FilledIconButton
                                    if (playing) {
                                        pauseVideo()
                                    } else {
                                        if (duration > 0 && position >= duration) seekTo(0)
                                        requestAndStart(view)
                                    }
                                },
                            ) {
                                Icon(
                                    if (playing) CirrusIcons.Pause else CirrusIcons.Play,
                                    stringResource(if (playing) R.string.preview_pause else R.string.preview_play),
                                )
                            }
                            IconButton(enabled = ready && duration > 0, onClick = { seekTo(position + 10_000) }) {
                                Icon(CirrusIcons.ForwardTen, stringResource(R.string.preview_forward_ten))
                            }
                            IconButton(onClick = onShare) {
                                Icon(CirrusIcons.Shared, stringResource(R.string.preview_share))
                            }
                            IconButton(onClick = onOpenExternal) {
                                Icon(CirrusIcons.OpenExternal, stringResource(R.string.preview_open_external))
                            }
                        }
                    }
                }
            }
        }
    }
}
