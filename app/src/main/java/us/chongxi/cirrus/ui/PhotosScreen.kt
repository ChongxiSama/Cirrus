@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
)

package us.chongxi.cirrus.ui

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.text.format.DateUtils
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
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
import androidx.core.content.FileProvider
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
import java.io.File
import java.util.Calendar
import kotlin.math.abs

private enum class PhotosSection(val label: Int) {
    LIBRARY(R.string.photos_filter_all),
    ALBUMS(R.string.photos_filter_albums),
    FAVORITES(R.string.photos_filter_favorites),
}

@Stable
private class PhotoFeedState {
    val items = mutableStateListOf<PhotoItem>()
    val seen = mutableSetOf<String>()
    var next by mutableStateOf<PhotoCursor?>(null)
    var loading by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var initialized by mutableStateOf(false)
    var loadTrigger by mutableIntStateOf(0)

    fun reset() {
        items.clear()
        seen.clear()
        next = null
        error = null
        initialized = false
        loadTrigger++
    }
}

@Stable
private class AlbumsState {
    var list by mutableStateOf<List<PhotoAlbum>?>(null)
    val covers = mutableStateMapOf<String, String?>()
    var loading by mutableStateOf(false)
    var error by mutableStateOf<String?>(null)
    var initialized by mutableStateOf(false)
    var loadTrigger by mutableIntStateOf(0)

    fun reset() {
        error = null
        initialized = false
        loadTrigger++
    }
}

@Composable
internal fun PhotosScreen(state: CirrusState, model: CirrusViewModel) {
    var section by rememberSaveable { mutableStateOf(PhotosSection.LIBRARY) }
    var albumId by rememberSaveable { mutableStateOf<String?>(null) }
    var albumName by rememberSaveable { mutableStateOf("") }
    var manual by rememberSaveable { mutableStateOf(false) }
    var compactGrid by rememberSaveable { mutableStateOf(false) }
    var refreshing by remember { mutableStateOf(false) }
    val album = albumId?.let { PhotoAlbum(it, albumName, manual) }
    val thumbnails = remember(model) { ThumbnailCache() }
    val feeds = remember(model) { mutableStateMapOf<String, PhotoFeedState>() }
    val albumsState = remember(model) { AlbumsState() }
    val scrollHolder = rememberSaveableStateHolder()
    val unnamed = stringResource(R.string.photos_unnamed_album)
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val effects = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()

    val feedKey = when {
        album != null -> "ALBUM:${album.id}"
        section == PhotosSection.FAVORITES -> "FAVORITES"
        else -> "LIBRARY"
    }

    fun triggerRefresh() {
        refreshing = true
        if (section == PhotosSection.ALBUMS && album == null) {
            albumsState.reset()
        } else {
            feeds.getOrPut(feedKey) { PhotoFeedState() }.reset()
        }
    }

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
                    if (album != null || section != PhotosSection.ALBUMS) {
                        IconToggleButton(
                            checked = compactGrid,
                            onCheckedChange = { compactGrid = it },
                        ) {
                            Icon(
                                CirrusIcons.GridView,
                                contentDescription = stringResource(
                                    if (compactGrid) R.string.photos_density_standard else R.string.photos_density_compact,
                                ),
                            )
                        }
                    }
                    IconButton(
                        onClick = ::triggerRefresh,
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
                onRefresh = ::triggerRefresh,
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
                            verticalAlignment = Alignment.CenterVertically,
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
                        targetState = Triple(section, albumId, feedKey),
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        transitionSpec = { fadeIn(effects) togetherWith fadeOut(effects) },
                        label = "photosContent",
                    ) { (currentSection, currentAlbumId, currentFeedKey) ->
                        val currentAlbum = currentAlbumId?.let { PhotoAlbum(it, albumName, manual) }
                        val pageKey = if (currentSection == PhotosSection.ALBUMS && currentAlbum == null) {
                            "ALBUMS"
                        } else {
                            currentFeedKey
                        }
                        scrollHolder.SaveableStateProvider(pageKey) {
                            if (currentSection == PhotosSection.ALBUMS && currentAlbum == null) {
                                AlbumGrid(
                                    model = model,
                                    state = albumsState,
                                    thumbnails = thumbnails,
                                    onLoaded = { refreshing = false },
                                    open = { selected ->
                                        albumName = selected.name
                                        manual = selected.manual
                                        albumId = selected.id
                                    },
                                )
                            } else {
                                val feed = feeds.getOrPut(currentFeedKey) { PhotoFeedState() }
                                PhotoGrid(
                                    model = model,
                                    feed = feed,
                                    thumbnails = thumbnails,
                                    favorites = currentSection == PhotosSection.FAVORITES,
                                    album = currentAlbum,
                                    compactGrid = compactGrid,
                                    onLoaded = { refreshing = false },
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
private fun AlbumGrid(
    model: CirrusViewModel,
    state: AlbumsState,
    thumbnails: ThumbnailCache,
    onLoaded: () -> Unit,
    open: (PhotoAlbum) -> Unit,
) {
    val gridState = rememberLazyGridState()
    LaunchedEffect(state.loadTrigger) {
        if (state.initialized) {
            onLoaded()
            return@LaunchedEffect
        }
        state.loading = true
        state.error = null
        try {
            state.list = model.photoAlbums()
            state.initialized = true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            state.error = model.messageFor(e)
        } finally {
            state.loading = false
            onLoaded()
        }
    }

    val list = state.list
    when {
        state.loading && list == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            LoadingIndicator()
        }
        state.error != null && list.isNullOrEmpty() -> Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.TopCenter) {
            ErrorCard(state.error.orEmpty(), onDismiss = { state.error = null }, onRetry = { state.reset() })
        }
        list.isNullOrEmpty() -> PhotosEmptyState()
        else -> LazyVerticalGrid(
            columns = GridCells.Adaptive(156.dp),
            state = gridState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 32.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            items(list, key = { it.id }) { album ->
                AlbumCard(
                    album = album,
                    coverUrl = state.covers[album.id],
                    hasCoverLoaded = state.covers.containsKey(album.id),
                    onNeedCover = {
                        val page = runCatching { model.photoPage(false, album, null) }.getOrNull()
                        state.covers[album.id] = page?.items?.firstOrNull()?.thumbnail
                    },
                    thumbnails = thumbnails,
                    model = model,
                    onClick = { open(album) },
                )
            }
        }
    }
}

@Composable
private fun AlbumCard(
    album: PhotoAlbum,
    coverUrl: String?,
    hasCoverLoaded: Boolean,
    onNeedCover: suspend () -> Unit,
    thumbnails: ThumbnailCache,
    model: CirrusViewModel,
    onClick: () -> Unit,
) {
    LaunchedEffect(album.id, hasCoverLoaded) {
        if (!hasCoverLoaded) onNeedCover()
    }
    val bitmap by produceState<Bitmap?>(null, coverUrl) {
        value = if (coverUrl != null) thumbnails.load(coverUrl, model, maxDim = 512) else null
    }
    val title = album.name.ifBlank { stringResource(R.string.photos_unnamed_album) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .clickable(onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .clip(MaterialTheme.shapes.large)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            val image = bitmap
            if (image != null) {
                Image(
                    bitmap = image.asImageBitmap(),
                    contentDescription = title,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
            } else {
                Icon(
                    CirrusIcons.Image,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f),
                    modifier = Modifier.size(32.dp),
                )
            }
        }
        Text(
            text = title,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
    }
}

private sealed interface TimelineEntry {
    val key: String

    data class Header(override val key: String, val title: String, val count: Int) : TimelineEntry
    data class Tile(override val key: String, val index: Int, val photo: PhotoItem) : TimelineEntry
}

@Composable
private fun PhotoGrid(
    model: CirrusViewModel,
    feed: PhotoFeedState,
    thumbnails: ThumbnailCache,
    favorites: Boolean,
    album: PhotoAlbum?,
    compactGrid: Boolean,
    onLoaded: () -> Unit,
) {
    val context = LocalContext.current
    val grid = rememberLazyGridState()
    var viewerIndex by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(feed.loadTrigger) {
        if (feed.initialized && feed.next == null) {
            onLoaded()
            return@LaunchedEffect
        }
        if (feed.initialized && feed.items.isNotEmpty() && feed.loadTrigger == 0) {
            onLoaded()
            return@LaunchedEffect
        }
        feed.loading = true
        feed.error = null
        try {
            val page = model.photoPage(favorites, album, feed.next)
            feed.items.addAll(page.items.filter { feed.seen.add(it.id) })
            feed.next = page.next
            feed.initialized = true
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            feed.error = model.messageFor(e)
        } finally {
            feed.loading = false
            onLoaded()
        }
    }

    LaunchedEffect(feed.next, feed.loading, feed.error) {
        if (feed.next != null && !feed.loading && feed.error == null) {
            snapshotFlow {
                feed.items.isEmpty() || (grid.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1) >= feed.items.size - 8
            }.first { it }
            feed.loadTrigger++
        }
    }

    val todayLabel = stringResource(R.string.photos_date_today)
    val yesterdayLabel = stringResource(R.string.photos_date_yesterday)
    val unknownDateLabel = stringResource(R.string.photos_date_unknown)
    val timeline = remember(feed.items.size, todayLabel, yesterdayLabel, unknownDateLabel) {
        buildTimelineEntries(context, feed.items, todayLabel, yesterdayLabel, unknownDateLabel)
    }

    when {
        feed.loading && feed.items.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            LoadingIndicator()
        }
        feed.error != null && feed.items.isEmpty() -> Box(Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.TopCenter) {
            ErrorCard(feed.error.orEmpty(), onDismiss = { feed.error = null }, onRetry = { feed.loadTrigger++ })
        }
        feed.items.isEmpty() -> PhotosEmptyState()
        else -> LazyVerticalGrid(
            columns = GridCells.Adaptive(if (compactGrid) 80.dp else 108.dp),
            state = grid,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 4.dp, top = 4.dp, end = 4.dp, bottom = 32.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            items(
                items = timeline,
                key = { it.key },
                span = { entry ->
                    when (entry) {
                        is TimelineEntry.Header -> GridItemSpan(maxLineSpan)
                        is TimelineEntry.Tile -> GridItemSpan(1)
                    }
                },
            ) { entry ->
                when (entry) {
                    is TimelineEntry.Header -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 10.dp, end = 10.dp, top = 12.dp, bottom = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = entry.title,
                                style = MaterialTheme.typography.titleSmallEmphasized,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = entry.count.toString(),
                                style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    is TimelineEntry.Tile -> {
                        val url = entry.photo.thumbnail
                        val bitmap by produceState<Bitmap?>(null, url) {
                            value = null
                            if (url != null) value = thumbnails.load(url, model, maxDim = 512)
                        }
                        Box(
                            Modifier.fillMaxWidth()
                                .aspectRatio(1f)
                                .clip(RoundedCornerShape(4.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                .clickable { viewerIndex = entry.index },
                            contentAlignment = Alignment.Center,
                        ) {
                            val image = bitmap
                            if (image != null) {
                                Image(
                                    image.asImageBitmap(),
                                    contentDescription = stringResource(R.string.photos_thumbnail, entry.index + 1),
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop,
                                )
                            } else {
                                Icon(
                                    CirrusIcons.Image,
                                    contentDescription = stringResource(R.string.photos_thumbnail, entry.index + 1),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                                    modifier = Modifier.size(22.dp),
                                )
                            }
                        }
                    }
                }
            }
            if (feed.loading || feed.error != null) {
                item(key = "footer", span = { GridItemSpan(maxLineSpan) }) {
                    Box(
                        Modifier.fillMaxWidth().padding(vertical = 16.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (feed.error != null) {
                            ErrorCard(feed.error.orEmpty(), onDismiss = { feed.error = null }, onRetry = { feed.loadTrigger++ })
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
            items = feed.items,
            start = startIndex,
            thumbnails = thumbnails,
            model = model,
            onClose = { viewerIndex = null },
        )
    }
}

private fun buildTimelineEntries(
    context: Context,
    items: List<PhotoItem>,
    todayLabel: String,
    yesterdayLabel: String,
    unknownDateLabel: String,
): List<TimelineEntry> {
    if (items.isEmpty()) return emptyList()
    val now = Calendar.getInstance()
    val todayYear = now.get(Calendar.YEAR)
    val todayDay = now.get(Calendar.DAY_OF_YEAR)
    val yesterday = (now.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -1) }
    val yesterdayYear = yesterday.get(Calendar.YEAR)
    val yesterdayDay = yesterday.get(Calendar.DAY_OF_YEAR)
    val cal = Calendar.getInstance()

    fun dayBucket(ts: Long?): Pair<String, String> {
        if (ts == null || ts <= 0L) return "unknown" to unknownDateLabel
        cal.timeInMillis = ts
        val y = cal.get(Calendar.YEAR)
        val d = cal.get(Calendar.DAY_OF_YEAR)
        val key = "$y-$d"
        val label = when {
            y == todayYear && d == todayDay -> todayLabel
            y == yesterdayYear && d == yesterdayDay -> yesterdayLabel
            y == todayYear -> DateUtils.formatDateTime(
                context,
                ts,
                DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_NO_YEAR or DateUtils.FORMAT_ABBREV_MONTH,
            )
            else -> DateUtils.formatDateTime(
                context,
                ts,
                DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_YEAR or DateUtils.FORMAT_ABBREV_MONTH,
            )
        }
        return key to label
    }

    val grouped = linkedMapOf<String, Pair<String, MutableList<Pair<Int, PhotoItem>>>>()
    items.forEachIndexed { index, item ->
        val (key, label) = dayBucket(item.assetDate)
        grouped.getOrPut(key) { label to mutableListOf() }.second.add(index to item)
    }

    return buildList(items.size + grouped.size) {
        grouped.forEach { (bucketKey, pair) ->
            val (label, entries) = pair
            add(TimelineEntry.Header(key = "header_$bucketKey", title = label, count = entries.size))
            entries.forEach { (idx, photo) ->
                add(TimelineEntry.Tile(key = photo.id, index = idx, photo = photo))
            }
        }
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
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }
    val pagerState = rememberPagerState(initialPage = start.coerceIn(0, (items.size - 1).coerceAtLeast(0))) { items.size }
    var chromeVisible by remember { mutableStateOf(true) }
    var backdropAlpha by remember { mutableFloatStateOf(1f) }
    var actionBusy by remember { mutableStateOf(false) }
    val effects = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    val current = items.getOrNull(pagerState.currentPage)

    val savedMsg = stringResource(R.string.photos_saved)
    val saveFailedMsg = stringResource(R.string.photos_save_failed)
    val shareFailedMsg = stringResource(R.string.photos_share_failed)

    val saveLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("image/jpeg")) { uri ->
        val url = current?.previewUrl ?: current?.thumbnail ?: return@rememberLauncherForActivityResult
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            actionBusy = true
            val ok = try {
                val bytes = thumbnails.fetchRaw(url, model)
                if (bytes != null) {
                    withContext(Dispatchers.IO) {
                        context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) } != null
                    }
                } else false
            } catch (_: Exception) {
                false
            } finally {
                actionBusy = false
            }
            snackbar.showSnackbar(if (ok) savedMsg else saveFailedMsg)
        }
    }

    fun shareCurrent() {
        val url = current?.previewUrl ?: current?.thumbnail ?: return
        val page = pagerState.currentPage
        scope.launch {
            actionBusy = true
            val shared = try {
                val bytes = thumbnails.fetchRaw(url, model)
                if (bytes != null) {
                    withContext(Dispatchers.IO) {
                        val dir = File(context.cacheDir, "share_photos").apply { mkdirs() }
                        val file = File(dir, "photo_${page + 1}.jpg")
                        file.writeBytes(bytes)
                        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
                        val intent = Intent(Intent.ACTION_SEND)
                            .setType("image/jpeg")
                            .putExtra(Intent.EXTRA_STREAM, uri)
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                        context.startActivity(Intent.createChooser(intent, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        true
                    }
                } else false
            } catch (_: Exception) {
                false
            } finally {
                actionBusy = false
            }
            if (!shared) snackbar.showSnackbar(shareFailedMsg)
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

            val dateText = current?.assetDate?.takeIf { it > 0L }?.let { ts ->
                DateUtils.formatDateTime(
                    context,
                    ts,
                    DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_SHOW_YEAR or DateUtils.FORMAT_ABBREV_MONTH,
                )
            }

            AnimatedVisibility(
                visible = chromeVisible && (items.size > 1 || dateText != null),
                enter = fadeIn(effects),
                exit = fadeOut(effects),
                modifier = Modifier.align(Alignment.TopCenter),
            ) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = Color.Black.copy(alpha = 0.5f),
                    contentColor = Color.White,
                    modifier = Modifier
                        .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                        .padding(top = 12.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 18.dp, vertical = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        if (items.size > 1) {
                            Text(
                                "${pagerState.currentPage + 1} / ${items.size}",
                                style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                            )
                        }
                        if (dateText != null) {
                            Text(
                                dateText,
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.8f),
                            )
                        }
                    }
                }
            }

            SnackbarHost(
                hostState = snackbar,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal))
                    .padding(bottom = 96.dp),
            )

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
                        enabled = !actionBusy && (current?.previewUrl ?: current?.thumbnail) != null,
                        onClick = ::shareCurrent,
                    ) {
                        Icon(Icons.Rounded.Share, stringResource(R.string.action_share))
                    }
                    IconButton(
                        enabled = !actionBusy && (current?.previewUrl ?: current?.thumbnail) != null,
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

    suspend fun fetchRaw(url: String, model: CirrusViewModel): ByteArray? =
        rawBytes.get(url) ?: withContext(Dispatchers.IO) {
            rawBytes.get(url) ?: try {
                model.photoThumbnail(url)?.also { rawBytes.put(url, it) }
            } catch (_: java.io.IOException) {
                null
            }
        }

    suspend fun load(url: String, model: CirrusViewModel, maxDim: Int = 512): Bitmap? {
        val cacheKey = "$url@$maxDim"
        return images.get(cacheKey) ?: reads.withPermit {
            images.get(cacheKey) ?: withContext(Dispatchers.IO) {
                val data = fetchRaw(url, model) ?: return@withContext null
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
