@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
)

package us.chongxi.cirrus.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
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
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import us.chongxi.cirrus.R
import us.chongxi.cirrus.api.PhotoAlbum
import us.chongxi.cirrus.api.PhotoCursor
import us.chongxi.cirrus.api.PhotoItem
import kotlin.math.abs

private enum class PhotosSection(val label: Int) {
    LIBRARY(R.string.photos_filter_all),
    ALBUMS(R.string.photos_filter_albums),
    FAVORITES(R.string.photos_filter_favorites),
}

@Composable
internal fun PhotosScreen(state: CirrusState, model: CirrusViewModel) {
    var section by rememberSaveable { mutableStateOf(PhotosSection.LIBRARY) }
    var albumId by rememberSaveable { mutableStateOf<String?>(null) }
    var albumName by rememberSaveable { mutableStateOf("") }
    var manual by rememberSaveable { mutableStateOf(false) }
    var generation by remember { mutableIntStateOf(0) }
    var refreshing by remember { mutableStateOf(false) }
    val album = albumId?.let { PhotoAlbum(it, albumName, manual) }
    val thumbnails = remember(model) { ThumbnailCache() }
    val unnamed = stringResource(R.string.photos_unnamed_album)
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val effects = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()

    BackHandler(album != null) { albumId = null }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            LargeFlexibleTopAppBar(
                title = {
                    Text(
                        album?.name?.ifBlank { unnamed } ?: stringResource(R.string.photos_title),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                scrollBehavior = scrollBehavior,
                navigationIcon = {
                    if (album != null) {
                        IconButton(onClick = { albumId = null }) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.cd_back))
                        }
                    }
                },
                actions = {
                    IconButton(
                        onClick = { generation++ },
                        enabled = !state.busy && !refreshing,
                    ) {
                        Icon(Icons.Rounded.Refresh, stringResource(R.string.menu_refresh))
                    }
                },
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            PullToRefreshBox(
                isRefreshing = refreshing,
                onRefresh = {
                    refreshing = true
                    generation++
                },
                modifier = Modifier.fillMaxSize(),
            ) {
                Column(
                    Modifier.widthIn(max = 1040.dp)
                        .fillMaxWidth()
                        .fillMaxHeight()
                        .align(Alignment.TopCenter),
                ) {
                    if (album == null) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            PhotosSection.entries.forEach { choice ->
                                FilterChip(
                                    selected = section == choice,
                                    onClick = {
                                        section = choice
                                        albumId = null
                                    },
                                    label = { Text(stringResource(choice.label)) },
                                )
                            }
                        }
                    }
                    AnimatedContent(
                        targetState = Triple(section, albumId, generation),
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        transitionSpec = { fadeIn(effects) togetherWith fadeOut(effects) },
                        label = "photosContent",
                    ) { (currentSection, currentAlbumId, _) ->
                        val currentAlbum = currentAlbumId?.let { PhotoAlbum(it, albumName, manual) }
                        if (currentSection == PhotosSection.ALBUMS && currentAlbum == null) {
                            AlbumList(
                                model = model,
                                onLoaded = { refreshing = false },
                                open = { selected ->
                                    albumName = selected.name
                                    manual = selected.manual
                                    albumId = selected.id
                                },
                            )
                        } else {
                            PhotoGrid(
                                model = model,
                                thumbnails = thumbnails,
                                favorites = currentSection == PhotosSection.FAVORITES,
                                album = currentAlbum,
                                onLoaded = { refreshing = false },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AlbumList(
    model: CirrusViewModel,
    onLoaded: () -> Unit,
    open: (PhotoAlbum) -> Unit,
) {
    var albums by remember { mutableStateOf<List<PhotoAlbum>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(true) }

    LaunchedEffect(attempt) {
        loading = true
        error = null
        try {
            albums = model.photoAlbums()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = model.messageFor(e)
        } finally {
            loading = false
            onLoaded()
        }
    }

    val list = albums
    when {
        loading && list == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            LoadingIndicator()
        }
        error != null && list.isNullOrEmpty() -> Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.TopCenter) {
            ErrorCard(error.orEmpty(), onDismiss = { error = null }, onRetry = { attempt++ })
        }
        list.isNullOrEmpty() -> PhotosEmptyState()
        else -> LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
        ) {
            itemsIndexed(list, key = { _, it -> it.id }) { index, album ->
                val title = album.name.ifBlank { stringResource(R.string.photos_unnamed_album) }
                SegmentedListItem(
                    onClick = { open(album) },
                    shapes = ListItemDefaults.segmentedShapes(index, list.size),
                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                    leadingContent = {
                        Box(
                            Modifier.size(40.dp)
                                .clip(MaterialTheme.shapes.medium)
                                .background(MaterialTheme.colorScheme.primaryContainer),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                CirrusIcons.Image,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    },
                    content = {
                        Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    },
                    trailingContent = {
                        Icon(CirrusIcons.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    },
                )
            }
        }
    }
}

@Composable
private fun PhotoGrid(
    model: CirrusViewModel,
    thumbnails: ThumbnailCache,
    favorites: Boolean,
    album: PhotoAlbum?,
    onLoaded: () -> Unit,
) {
    val items = remember { mutableStateListOf<PhotoItem>() }
    val seen = remember { mutableSetOf<String>() }
    val grid = rememberLazyGridState()
    var next by remember { mutableStateOf<PhotoCursor?>(null) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var attempt by remember { mutableIntStateOf(0) }
    var viewerIndex by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(attempt) {
        loading = true
        error = null
        try {
            val page = model.photoPage(favorites, album, next)
            items.addAll(page.items.filter { seen.add(it.id) })
            next = page.next
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = model.messageFor(e)
        } finally {
            loading = false
            onLoaded()
        }
    }

    LaunchedEffect(next, loading, error) {
        if (next != null && !loading && error == null) {
            snapshotFlow {
                items.isEmpty() || (grid.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1) >= items.size - 8
            }.first { it }
            attempt++
        }
    }

    when {
        loading && items.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            LoadingIndicator()
        }
        error != null && items.isEmpty() -> Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.TopCenter) {
            ErrorCard(error.orEmpty(), onDismiss = { error = null }, onRetry = { attempt++ })
        }
        items.isEmpty() -> PhotosEmptyState()
        else -> LazyVerticalGrid(
            columns = GridCells.Adaptive(108.dp),
            state = grid,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 12.dp, top = 8.dp, end = 12.dp, bottom = 32.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            itemsIndexed(items, key = { _, photo -> photo.id }) { index, photo ->
                val url = photo.thumbnail
                val bitmap by produceState<Bitmap?>(null, url) {
                    value = null
                    if (url != null) value = thumbnails.load(url, model, maxDim = 512)
                }
                Box(
                    Modifier.fillMaxWidth()
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .clickable { viewerIndex = index },
                    contentAlignment = Alignment.Center,
                ) {
                    val image = bitmap
                    if (image != null) {
                        Image(
                            image.asImageBitmap(),
                            contentDescription = stringResource(R.string.photos_thumbnail, index + 1),
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop,
                        )
                    } else {
                        Icon(
                            CirrusIcons.Image,
                            contentDescription = stringResource(R.string.photos_thumbnail, index + 1),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
            }
            if (loading || error != null) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Box(
                        Modifier.fillMaxWidth().padding(vertical = 16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (error != null) {
                            ErrorCard(error.orEmpty(), onDismiss = { error = null }, onRetry = { attempt++ })
                        } else {
                            LoadingIndicator(Modifier.size(28.dp))
                        }
                    }
                }
            }
        }
    }

    viewerIndex?.let { startIndex ->
        PhotoLightbox(
            items = items,
            start = startIndex,
            thumbnails = thumbnails,
            model = model,
            onClose = { viewerIndex = null },
        )
    }
}

@Composable
private fun PhotosEmptyState() {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            Modifier.size(112.dp)
                .clip(MaterialShapes.Clover4Leaf.toShape())
                .background(colors.tertiaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                CirrusIcons.Image,
                contentDescription = null,
                tint = colors.onTertiaryContainer,
                modifier = Modifier.size(44.dp),
            )
        }
        Spacer(Modifier.height(20.dp))
        Text(
            stringResource(R.string.photos_empty),
            style = MaterialTheme.typography.titleMediumEmphasized,
            color = colors.onSurface,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun PhotoLightbox(
    items: List<PhotoItem>,
    start: Int,
    thumbnails: ThumbnailCache,
    model: CirrusViewModel,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val pagerState = rememberPagerState(initialPage = start.coerceIn(0, (items.size - 1).coerceAtLeast(0))) { items.size }
    var chromeVisible by remember { mutableStateOf(true) }
    var backdropAlpha by remember { mutableFloatStateOf(1f) }
    val effects = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    val current = items.getOrNull(pagerState.currentPage)

    val saveLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/jpeg")) { uri ->
        val url = current?.previewUrl ?: current?.thumbnail ?: return@rememberLauncherForActivityResult
        if (uri != null) {
            val bytes = thumbnails.raw(url)
            if (bytes != null) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                }
            }
        }
    }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = backdropAlpha))) {
            HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { page ->
                val photo = items.getOrNull(page) ?: return@HorizontalPager
                val url = photo.previewUrl ?: photo.thumbnail
                val thumbUrl = photo.thumbnail
                val thumbBitmap = remember(thumbUrl) { thumbUrl?.let { thumbnails.peek(it) } }
                val highRes by produceState<Bitmap?>(thumbBitmap, url) {
                    if (url != null) {
                        thumbnails.load(url, model, maxDim = 2048)?.let { value = it }
                    }
                }
                val shown = highRes
                if (shown != null) {
                    LightboxPhoto(
                        bitmap = shown,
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
                        LoadingIndicator(Modifier.size(48.dp), color = Color.White)
                    }
                }
            }

            AnimatedVisibility(
                visible = chromeVisible && items.size > 1,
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
                        "${pagerState.currentPage + 1} / ${items.size}",
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
                    )
                }
            }

            AnimatedVisibility(
                visible = chromeVisible,
                enter = fadeIn(effects),
                exit = fadeOut(effects),
                modifier = Modifier.align(Alignment.BottomCenter),
            ) {
                HorizontalFloatingToolbar(
                    expanded = true,
                    modifier = Modifier
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                        .padding(bottom = 24.dp),
                ) {
                    IconButton(onClick = onClose) {
                        Icon(Icons.Rounded.Close, stringResource(R.string.action_close))
                    }
                    IconButton(
                        enabled = (current?.previewUrl ?: current?.thumbnail) != null,
                        onClick = { saveLauncher.launch("photo_${pagerState.currentPage + 1}.jpg") },
                    ) {
                        Icon(CirrusIcons.Download, stringResource(R.string.action_download))
                    }
                }
            }
        }
    }
}

@Composable
private fun LightboxPhoto(
    bitmap: Bitmap,
    active: Boolean,
    onDismissProgress: (Float) -> Unit,
    onDismiss: () -> Unit,
    onTap: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val dismissThresholdPx = with(LocalDensity.current) { 120.dp.toPx() }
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
            .pointerInput(bitmap, dismissThresholdPx) {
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

    Box(
        Modifier.fillMaxSize()
            .padding(8.dp)
            .onSizeChanged { viewport = it }
            .clipToBounds()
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
            contentDescription = null,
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

private class ThumbnailCache {
    private val reads = Semaphore(4)
    private val images = object : LruCache<String, Bitmap>(32 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount
    }
    private val rawBytes = object : LruCache<String, ByteArray>(16 * 1024 * 1024) {
        override fun sizeOf(key: String, value: ByteArray) = value.size
    }

    fun peek(url: String): Bitmap? = images.get(url)
    fun raw(url: String): ByteArray? = rawBytes.get(url)

    suspend fun load(url: String, model: CirrusViewModel, maxDim: Int = 512): Bitmap? {
        val cacheKey = "$url@$maxDim"
        return images.get(cacheKey) ?: reads.withPermit {
            images.get(cacheKey) ?: withContext(Dispatchers.IO) {
                val data = rawBytes.get(url) ?: try {
                    model.photoThumbnail(url)?.also { rawBytes.put(url, it) }
                } catch (_: java.io.IOException) {
                    null
                } ?: return@withContext null
                val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(data, 0, data.size, options)
                options.inJustDecodeBounds = false
                options.inSampleSize = 1
                while (maxOf(options.outWidth, options.outHeight) / options.inSampleSize > maxDim) {
                    options.inSampleSize *= 2
                }
                BitmapFactory.decodeByteArray(data, 0, data.size, options)?.also {
                    images.put(cacheKey, it)
                    if (maxDim <= 512) images.put(url, it)
                }
            }
        }
    }
}
