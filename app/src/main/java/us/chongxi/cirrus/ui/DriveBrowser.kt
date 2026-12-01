@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package us.chongxi.cirrus.ui

import android.content.Context
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuGroup
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenuPopup
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FabPosition
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButtonMenu
import androidx.compose.material3.FloatingActionButtonMenuItem
import androidx.compose.material3.FloatingToolbarDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.HorizontalFloatingToolbar
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuDefaults
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.ToggleFloatingActionButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.launch
import us.chongxi.cirrus.R
import us.chongxi.cirrus.api.DriveItem
import us.chongxi.cirrus.api.ICloudClient
import us.chongxi.cirrus.transfer.TransferStatus
import java.text.Collator
import java.text.DateFormat
import java.util.Calendar
import java.util.Date

private enum class FolderPhase { SKELETON, EMPTY, LIST }

/** The folder view choices outlive the process; a file browser that forgets them is annoying. */
private object BrowserPreference {
    private const val FILE = "cirrus_folder_view"

    private fun prefs(context: android.content.Context) =
        context.getSharedPreferences(FILE, android.content.Context.MODE_PRIVATE)

    fun sort(context: android.content.Context): SortField =
        runCatching { SortField.valueOf(prefs(context).getString("sort", null).orEmpty()) }.getOrDefault(SortField.NAME)

    fun descending(context: android.content.Context): Boolean =
        prefs(context).getBoolean("descending", false)

    fun foldersFirst(context: android.content.Context): Boolean =
        prefs(context).getBoolean("folders_first", true)

    fun gridView(context: android.content.Context): Boolean? =
        prefs(context).takeIf { it.contains("grid_view") }?.getBoolean("grid_view", false)

    fun saveGridView(context: android.content.Context, enabled: Boolean) {
        prefs(context).edit().putBoolean("grid_view", enabled).apply()
    }

    fun saveSort(context: android.content.Context, field: SortField, descending: Boolean) {
        prefs(context).edit().putString("sort", field.name).putBoolean("descending", descending).apply()
    }

    fun saveFoldersFirst(context: android.content.Context, value: Boolean) {
        prefs(context).edit().putBoolean("folders_first", value).apply()
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun DriveBrowser(
    state: CirrusState,
    model: CirrusViewModel,
    copyDiagnostics: () -> Unit,
    navigationActive: Boolean,
    onBackToMenu: () -> Unit,
) {
    val context = LocalContext.current
    val directory = state.path.last()
    val readOnly = directory.shareId != null
    val snackbar = remember { SnackbarHostState() }
    val scrollPositions = rememberSaveableStateHolder()
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    var searchActive by remember(directory.id) { mutableStateOf(false) }
    var query by remember(directory.id) { mutableStateOf("") }
    var searchDetails by remember(directory.id) { mutableStateOf<DriveSearchResult?>(null) }
    var searchCloud by remember(directory.id) { mutableStateOf(true) }
    val searchFocusManager = LocalFocusManager.current
    var submittedQuery by remember(directory.id) { mutableStateOf("") }
    var searchAttempt by remember(directory.id) { mutableIntStateOf(0) }
    var searchProgress by remember(directory.id, searchCloud, submittedQuery, searchAttempt) {
        mutableStateOf<DriveSearchProgress?>(null)
    }

    fun submitCloudSearch() {
        if (query.isBlank()) return
        searchFocusManager.clearFocus()
        submittedQuery = query.trim()
        searchAttempt++
    }

    LaunchedEffect(searchActive, searchCloud, submittedQuery, searchAttempt) {
        val term = submittedQuery
        if (searchActive && searchCloud && term.isNotEmpty()) {
            model.searchDrive(term).collect { searchProgress = it }
        }
    }
    var selected by remember(directory.id) { mutableStateOf(emptySet<String>()) }
    var gridPreference by remember(context) { mutableStateOf(BrowserPreference.gridView(context)) }
    var sort by remember { mutableStateOf(BrowserPreference.sort(context)) }
    var descending by remember { mutableStateOf(BrowserPreference.descending(context)) }
    var foldersFirst by remember { mutableStateOf(BrowserPreference.foldersFirst(context)) }
    var menuExpanded by remember { mutableStateOf(false) }
    var addButtonHeight by remember { mutableIntStateOf(0) }
    var appMenu by remember { mutableStateOf(false) }
    var transferSheet by remember { mutableStateOf(false) }
    var rowMenu by remember(directory.id) { mutableStateOf<String?>(null) }
    var details by remember(directory.id) { mutableStateOf<DriveItem?>(null) }
    var create by remember(directory.id) { mutableStateOf(false) }
    var rename by remember(directory.id) { mutableStateOf<DriveItem?>(null) }
    var trash by remember(directory.id) { mutableStateOf(emptyList<DriveItem>()) }
    var moving by remember(directory.id) { mutableStateOf(emptyList<DriveItem>()) }
    val searchFocus = remember { FocusRequester() }

    // Enter transition for folder navigation: forward slides in from the end, back from the start.
    var lastDepth by remember { mutableIntStateOf(state.path.size) }
    val depth = state.path.size
    val enterOffset = remember(directory.id) { Animatable(if (depth >= lastDepth) 48f else -48f) }
    val enterAlpha = remember(directory.id) { Animatable(0f) }
    val spatialSpec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    val effectsSpec = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    val sizeSpec = MaterialTheme.motionScheme.defaultSpatialSpec<IntSize>()
    LaunchedEffect(directory.id) {
        lastDepth = depth
        launch { enterOffset.animateTo(0f, spatialSpec) }
        enterAlpha.animateTo(1f, effectsSpec)
    }

    val download = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        val item = model.downloadSelection
        model.downloadSelection = null
        if (uri != null && item != null) model.download(item, uri)
    }
    val upload = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) model.enqueueUploads(uris)
    }
    val pickFile = { upload.launch(arrayOf("*/*")) }
    val uploadFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { tree ->
        if (tree != null) model.uploadFolder(tree)
    }

    LaunchedEffect(state.notice) {
        state.notice?.let { snackbar.showSnackbar(it); model.consumeNotice() }
    }
    val pendingPreview = state.pendingPreview?.let { request ->
        state.transfers.firstOrNull { it.id == request.id } ?: request
    }
    if (pendingPreview != null) {
        PreviewDownloadDialog(pendingPreview) { model.cancelTransfer(pendingPreview.id) }
    }
    FilePreview(state, model, snackbar)
    LaunchedEffect(searchActive) {
        if (searchActive) runCatching { searchFocus.requestFocus() }
    }
    LaunchedEffect(sort, descending) { BrowserPreference.saveSort(context, sort, descending) }
    LaunchedEffect(foldersFirst) { BrowserPreference.saveFoldersFirst(context, foldersFirst) }

    val selection = state.items.filter { it.id in selected }
    val selectionEditable = !readOnly && selection.none { it.shareId != null }
    val downloadTree = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { tree ->
        if (tree != null) {
            model.downloadAll(selection, tree)
            selected = emptySet()
        }
    }
    val rows = remember(state.items, query, sort, descending, foldersFirst) {
        sortItems(state.items, query, sort, descending, foldersFirst)
    }

    val openItem: (DriveItem) -> Unit = { item ->
        if (item.folder) model.open(item)
        else if (item.previewMime() != null) model.preview(item)
        else details = item
    }

    fun toggle(item: DriveItem) {
        selected = if (item.id in selected) selected - item.id else selected + item.id
    }
    fun chooseDestination(items: List<DriveItem>) {
        if (items.isEmpty()) return
        moving = items
        model.browseMoveDestination(state.path.take(1))
    }
    fun leaveSearch() {
        searchActive = false
        query = ""
        submittedQuery = ""
    }
    val fileMenu: @Composable (DriveItem) -> Unit = { item ->
        DropdownMenu(expanded = rowMenu == item.id, onDismissRequest = { rowMenu = null }) {
            if (item.folder) DropdownMenuItem(text = { Text(stringResource(R.string.action_open)) },
                onClick = { rowMenu = null; model.open(item) })
            else DropdownMenuItem(text = { Text(stringResource(R.string.action_download)) },
                onClick = { rowMenu = null; model.downloadSelection = item; download.launch(item.name) })
            DropdownMenuItem(text = { Text(stringResource(R.string.action_details)) }, onClick = { rowMenu = null; details = item })
            if (!readOnly && item.shareId == null) {
                DropdownMenuItem(text = { Text(stringResource(R.string.action_rename)) }, onClick = { rowMenu = null; rename = item })
                DropdownMenuItem(text = { Text(stringResource(R.string.action_move)) },
                    onClick = { rowMenu = null; chooseDestination(listOf(item)) })
                DropdownMenuItem(text = { Text(stringResource(R.string.action_trash)) }, onClick = { rowMenu = null; trash = listOf(item) })
            }
        }
    }

    // Back must never fall through to the Activity while work is running: this used to close the
    // app when the user pressed back during a folder read.
    BackHandler(enabled = navigationActive) {
        when {
            menuExpanded -> menuExpanded = false
            selection.isNotEmpty() -> selected = emptySet()
            searchActive -> leaveSearch()
            state.busy -> Unit
            state.path.size > 1 -> model.back()
            else -> onBackToMenu()
        }
    }

    val showGrid = gridPreference ?: (LocalConfiguration.current.screenWidthDp >= 760)
    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            AnimatedContent(
                targetState = searchActive,
                transitionSpec = { fadeIn(effectsSpec) togetherWith fadeOut(effectsSpec) },
                label = "topBar",
            ) { searching ->
            if (searching) {
                TopAppBar(
                    navigationIcon = {
                        IconButton(onClick = { leaveSearch() }) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.cd_back))
                        }
                    },
                    title = {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth().padding(end = 4.dp),
                        ) {
                            TextField(
                                value = query,
                                onValueChange = { query = it; submittedQuery = "" },
                                placeholder = {
                                    Text(
                                        stringResource(if (searchCloud) R.string.search_cloud_folders else R.string.search_placeholder),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                                keyboardOptions = KeyboardOptions(imeAction = if (searchCloud) ImeAction.Search else ImeAction.Done),
                                keyboardActions = KeyboardActions(onSearch = { submitCloudSearch() }),
                                singleLine = true,
                                colors = TextFieldDefaults.colors(
                                    focusedContainerColor = Color.Transparent,
                                    unfocusedContainerColor = Color.Transparent,
                                    focusedIndicatorColor = Color.Transparent,
                                    unfocusedIndicatorColor = Color.Transparent,
                                ),
                                modifier = Modifier.fillMaxWidth().focusRequester(searchFocus),
                            )
                        }
                    },
                    actions = {
                        if (searchCloud && query.isNotBlank()) {
                            IconButton(onClick = { submitCloudSearch() }) {
                                Icon(Icons.Rounded.Search, stringResource(R.string.search_submit_cloud))
                            }
                        }
                        if (query.isNotEmpty()) {
                            val matchCount = if (searchCloud) searchProgress?.matches?.size ?: 0 else rows.size
                            Text(
                                pluralStringResource(R.plurals.plural_files_matches, matchCount, matchCount),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(end = 6.dp),
                            )
                            IconButton(onClick = { query = ""; submittedQuery = "" }) {
                                Icon(Icons.Rounded.Close, stringResource(R.string.cd_clear_query))
                            }
                        }
                    },
                )
            } else {
                LargeFlexibleTopAppBar(
                    title = {
                        Text(
                            if (selection.isEmpty()) directory.name
                            else pluralStringResource(R.plurals.plural_files_selected, selection.size, selection.size),
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    },
                    subtitle = {
                        Text(
                            folderSubtitle(context, state),
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    },
                    navigationIcon = {
                        when {
                            selection.isNotEmpty() -> IconButton(onClick = { selected = emptySet() }) {
                                Icon(Icons.Rounded.Close, stringResource(R.string.cd_cancel_selection))
                            }
                            else -> IconButton(
                                enabled = !state.busy,
                                onClick = if (state.path.size > 1) model::back else onBackToMenu,
                            ) {
                                val label = if (state.path.size > 1) R.string.cd_parent_folder else R.string.cd_back
                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(label))
                            }
                        }
                    },
                    actions = {
                        if (selection.isEmpty()) {
                            IconButton(onClick = { searchCloud = true; searchActive = true }) {
                                Icon(Icons.Rounded.Search, stringResource(R.string.cd_search))
                            }
                            IconButton(onClick = { transferSheet = true }) {
                                Icon(CirrusIcons.Download, stringResource(R.string.menu_transfer_history))
                            }
                            Box {
                                IconButton(onClick = { appMenu = true }) { Icon(Icons.Rounded.MoreVert, stringResource(R.string.cd_more)) }
                                DropdownMenuPopup(expanded = appMenu, onDismissRequest = { appMenu = false }) {
                                    val actionCount = if (state.path.size > 1) 2 else 1
                                    DropdownMenuGroup(shapes = MenuDefaults.groupShape(0, 3)) {
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.menu_refresh)) },
                                            shape = MenuDefaults.itemShape(0, actionCount).shape,
                                            enabled = !state.busy,
                                            onClick = { appMenu = false; model.refresh() },
                                        )
                                        if (state.path.size > 1) {
                                            DropdownMenuItem(
                                                text = { Text(stringResource(R.string.menu_trash)) },
                                                shape = MenuDefaults.itemShape(1, actionCount).shape,
                                                onClick = { appMenu = false; model.openLibrary(LibraryKind.TRASH) },
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(MenuDefaults.GroupSpacing))
                                    DropdownMenuGroup(shapes = MenuDefaults.groupShape(1, 3)) {
                                        listOf(false, true).forEachIndexed { index, grid ->
                                            DropdownMenuItem(
                                                text = { Text(stringResource(if (grid) R.string.view_grid else R.string.view_list)) },
                                                shape = MenuDefaults.itemShape(index, 2).shape,
                                                leadingIcon = { RadioButton(selected = grid == showGrid, onClick = null) },
                                                onClick = {
                                                    gridPreference = grid
                                                    BrowserPreference.saveGridView(context, grid)
                                                    appMenu = false
                                                },
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(MenuDefaults.GroupSpacing))
                                    val sortCount = SortField.entries.size + 2
                                    DropdownMenuGroup(shapes = MenuDefaults.groupShape(2, 3)) {
                                        SortField.entries.forEachIndexed { index, field ->
                                            DropdownMenuItem(
                                                text = { Text(stringResource(field.labelRes)) },
                                                shape = MenuDefaults.itemShape(index, sortCount).shape,
                                                leadingIcon = { RadioButton(selected = sort == field, onClick = null) },
                                                onClick = { sort = field; descending = field != SortField.NAME; appMenu = false },
                                            )
                                        }
                                        DropdownMenuItem(
                                            text = { Text(stringResource(if (descending) R.string.menu_sort_ascending else R.string.menu_sort_descending)) },
                                            shape = MenuDefaults.itemShape(SortField.entries.size, sortCount).shape,
                                            onClick = { descending = !descending; appMenu = false },
                                        )
                                        DropdownMenuItem(
                                            text = { Text(stringResource(R.string.menu_folders_first)) },
                                            shape = MenuDefaults.itemShape(SortField.entries.size + 1, sortCount).shape,
                                            leadingIcon = { Checkbox(checked = foldersFirst, onCheckedChange = null) },
                                            onClick = { foldersFirst = !foldersFirst; appMenu = false },
                                        )
                                    }
                                }
                            }
                        }
                    },
                    scrollBehavior = scrollBehavior,
                )
            }
            }
        },
        floatingActionButtonPosition = FabPosition.Start,
        floatingActionButton = {
            val showAdd = selection.isEmpty() && !searchActive && !readOnly
            val showDock = state.transfers.any { it.active || it.status == TransferStatus.FAILED }
            // Material 3 places the toggle 16 dp above the bottom of its menu layout.
            val menuButtonBottomInset = with(LocalDensity.current) { 16.dp.roundToPx() }
            // The slot starts 16 dp inside Scaffold. Leave room for that offset and the end margin.
            Row(
                Modifier.fillMaxWidth().padding(end = 32.dp, bottom = if (selection.isNotEmpty()) 80.dp else 0.dp),
            ) {
                Box(
                    Modifier.weight(1f)
                        .alignBy { it.measuredHeight / 2 }
                        .padding(end = if (showAdd && showDock) 12.dp else 0.dp),
                ) {
                    Box(Modifier.widthIn(max = 400.dp)) {
                        TransferDock(state, model)
                    }
                }
                if (showAdd) {
                    FloatingActionButtonMenu(
                        modifier = Modifier.alignBy { measured ->
                            val buttonHeight = addButtonHeight.takeIf { it > 0 }
                                ?: (measured.measuredHeight - menuButtonBottomInset).coerceAtLeast(0)
                            measured.measuredHeight - menuButtonBottomInset - buttonHeight / 2
                        },
                        expanded = menuExpanded,
                        button = {
                            ToggleFloatingActionButton(
                                modifier = Modifier.onSizeChanged { addButtonHeight = it.height },
                                checked = menuExpanded,
                                onCheckedChange = { menuExpanded = it },
                            ) {
                                Icon(
                                    Icons.Rounded.Add,
                                    contentDescription = stringResource(if (menuExpanded) R.string.cd_close_menu else R.string.cd_open_menu),
                                    modifier = Modifier.rotate(45f * checkedProgress),
                                )
                            }
                        },
                    ) {
                        FloatingActionButtonMenuItem(
                            onClick = { menuExpanded = false; pickFile() },
                            text = { Text(stringResource(R.string.fab_upload)) },
                            icon = { Icon(CirrusIcons.Upload, null) },
                        )
                        FloatingActionButtonMenuItem(
                            onClick = { menuExpanded = false; uploadFolder.launch(null) },
                            text = { Text(stringResource(R.string.fab_upload_folder)) },
                            icon = { Icon(CirrusIcons.Folder, null) },
                        )
                        FloatingActionButtonMenuItem(
                            onClick = { menuExpanded = false; create = true },
                            text = { Text(stringResource(R.string.fab_new_folder)) },
                            icon = { Icon(CirrusIcons.NewFolder, null) },
                        )
                    }
                }
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
            val expanded = maxWidth >= 760.dp
            // On tablets and foldables the list keeps a readable measure instead of stretching
            // every file name across the whole window.
            Column(
                Modifier.widthIn(max = if (expanded) 1200.dp else 840.dp)
                    .fillMaxWidth().fillMaxHeight().align(Alignment.TopCenter),
            ) {
                AnimatedVisibility(
                    visible = !searchActive && state.path.size > 1,
                    enter = fadeIn(effectsSpec) + expandVertically(sizeSpec),
                    exit = fadeOut(effectsSpec) + shrinkVertically(sizeSpec),
                ) {
                    Breadcrumbs(state.path, enabled = !state.busy, onGo = model::goToAncestor)
                }
                AnimatedVisibility(
                    visible = state.busy,
                    enter = fadeIn(effectsSpec) + expandVertically(sizeSpec),
                    exit = fadeOut(effectsSpec) + shrinkVertically(sizeSpec),
                ) {
                    if (state.status.isNotEmpty()) {
                        StatusCard(state.status)
                    } else {
                        LinearWavyProgressIndicator(Modifier.fillMaxWidth())
                    }
                }
                AnimatedContent(
                    targetState = state.error,
                    transitionSpec = { fadeIn(effectsSpec) togetherWith fadeOut(effectsSpec) },
                    label = "errorCard",
                ) { message ->
                    if (message != null) {
                        ErrorCard(
                            message,
                            onDismiss = model::dismissError,
                            onRetry = if (state.canRetry) model::retryLast else null,
                            onDiagnostics = copyDiagnostics,
                            onSignIn = if (state.sessionExpired) model::signOut else null,
                        )
                    }
                }
                AnimatedVisibility(
                    visible = !state.complete && state.items.isNotEmpty(),
                    enter = fadeIn(effectsSpec) + expandVertically(sizeSpec),
                    exit = fadeOut(effectsSpec) + shrinkVertically(sizeSpec),
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceContainerHigh,
                        shape = MaterialTheme.shapes.large,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    ) {
                        val expected = state.expectedCount
                        Text(
                            if (expected != null && expected > state.items.size)
                                stringResource(R.string.files_partial_progress, state.items.size, expected)
                            else stringResource(R.string.files_partial_notice),
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                        )
                    }
                }
                AnimatedVisibility(
                    visible = state.cacheStale,
                    enter = fadeIn(effectsSpec) + expandVertically(sizeSpec),
                    exit = fadeOut(effectsSpec) + shrinkVertically(sizeSpec),
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        shape = MaterialTheme.shapes.large,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    ) {
                        Row(
                            Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                Icons.Rounded.Warning, null,
                                tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    stringResource(R.string.cache_stale_title),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                )
                                state.cacheAt?.let { at ->
                                    Text(
                                        stringResource(R.string.cache_stale_message, timeText(at)),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.8f),
                                    )
                                }
                            }
                            TextButton(onClick = model::refresh) { Text(stringResource(R.string.action_retry)) }
                        }
                    }
                }
                if (searchActive) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilterChip(
                            selected = searchCloud,
                            onClick = { searchCloud = true; selected = emptySet() },
                            label = { Text(stringResource(R.string.search_use_cloud)) },
                        )
                        FilterChip(
                            selected = !searchCloud,
                            onClick = { searchCloud = false; submittedQuery = ""; selected = emptySet() },
                            label = { Text(stringResource(R.string.search_use_current)) },
                        )
                    }
                }
                if (searchActive && searchCloud) {
                    val progress = searchProgress
                    val matches = progress?.matches.orEmpty()
                    LazyColumn(
                        modifier = Modifier.weight(1f).fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
                    ) {
                        item {
                            Text(
                                when {
                                    submittedQuery.isBlank() -> stringResource(R.string.search_cloud_hint)
                                    progress?.finished != true -> stringResource(R.string.search_cloud_running, progress?.scannedFolders ?: 0)
                                    progress.incomplete -> stringResource(R.string.search_cloud_incomplete)
                                    else -> stringResource(R.string.search_cloud_complete, progress.scannedFolders)
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(bottom = 4.dp),
                            )
                        }
                        if (submittedQuery.isNotBlank() && progress?.finished != true) {
                            item { LinearWavyProgressIndicator(Modifier.fillMaxWidth().padding(bottom = 4.dp)) }
                        }
                        when {
                            progress?.finished == true && matches.isEmpty() -> item {
                                Text(stringResource(R.string.empty_search_title), Modifier.padding(vertical = 8.dp))
                            }
                            else -> itemsIndexed(matches) { index, result ->
                                SegmentedListItem(
                                    onClick = {
                                        val item = result.item
                                        when {
                                            item.folder -> {
                                                leaveSearch()
                                                model.openDriveSearchResult(result)
                                            }
                                            item.previewMime() != null -> model.preview(item)
                                            else -> searchDetails = result
                                        }
                                    },
                                    shapes = ListItemDefaults.segmentedShapes(index, matches.size),
                                    colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                                    content = { Text(result.item.name) },
                                    supportingContent = { Text(result.parent.joinToString(" / ") { it.name }) },
                                    trailingContent = if (result.item.folder) null else {
                                        {
                                            IconButton(onClick = {
                                                leaveSearch()
                                                model.openDriveSearchResult(result)
                                            }) {
                                                Icon(CirrusIcons.Folder, stringResource(R.string.search_open_location))
                                            }
                                        }
                                    },
                                )
                            }
                        }
                    }
                } else PullToRefreshBox(
                    isRefreshing = state.refreshing,
                    onRefresh = model::refresh,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                ) {
                    Box(
                        Modifier.fillMaxSize().graphicsLayer {
                            translationX = enterOffset.value.dp.toPx()
                            alpha = enterAlpha.value
                        },
                    ) {
                        val phase = when {
                            state.items.isEmpty() && state.busy -> FolderPhase.SKELETON
                            rows.isEmpty() -> FolderPhase.EMPTY
                            else -> FolderPhase.LIST
                        }
                        AnimatedContent(
                            targetState = phase,
                            modifier = Modifier.fillMaxSize(),
                            transitionSpec = { fadeIn(effectsSpec) togetherWith fadeOut(effectsSpec) },
                            label = "folderContent",
                        ) { current ->
                            when (current) {
                                FolderPhase.SKELETON -> FolderSkeleton()
                                FolderPhase.EMPTY -> LazyColumn(Modifier.fillMaxSize()) {
                                    item {
                                        Box(Modifier.fillParentMaxSize(), contentAlignment = Alignment.Center) {
                                            EmptyState(
                                                searching = query.isNotBlank(),
                                                readOnly = readOnly,
                                                onUpload = pickFile,
                                                onCreateFolder = { create = true },
                                            )
                                        }
                                    }
                                }
                                FolderPhase.LIST -> scrollPositions.SaveableStateProvider(directory.id) {
                                    val listState = rememberLazyListState()
                                    val gridState = rememberLazyGridState()
                                    if (showGrid) {
                                        FileGrid(
                                            rows = rows,
                                            gridState = gridState,
                                            selected = selected,
                                            onOpen = openItem,
                                            onToggle = { toggle(it) },
                                            onMenu = { rowMenu = it.id },
                                            menu = fileMenu,
                                        )
                                    } else {
                                        FileList(
                                            rows = rows,
                                            selected = selected,
                                            listState = listState,
                                            onOpen = openItem,
                                            onToggle = { toggle(it) },
                                            onMenu = { rowMenu = it.id },
                                            menu = fileMenu,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
            AnimatedVisibility(
                visible = selection.isNotEmpty(),
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp).zIndex(1f),
                enter = fadeIn(effectsSpec) + slideInVertically(MaterialTheme.motionScheme.defaultSpatialSpec<IntOffset>()) { it / 2 },
                exit = fadeOut(effectsSpec) + slideOutVertically(MaterialTheme.motionScheme.defaultSpatialSpec<IntOffset>()) { it / 2 },
            ) {
                HorizontalFloatingToolbar(
                    expanded = true,
                    colors = FloatingToolbarDefaults.vibrantFloatingToolbarColors(),
                    leadingContent = {
                        IconButton(onClick = { selected = emptySet() }) {
                            Icon(Icons.Rounded.Close, stringResource(R.string.cd_cancel_selection))
                        }
                    },
                    content = {
                        Text(pluralStringResource(R.plurals.plural_files_count, selection.size, selection.size), style = MaterialTheme.typography.titleMedium, maxLines = 1)
                        Spacer(Modifier.width(16.dp))
                        IconButton(enabled = !state.busy, onClick = { downloadTree.launch(null) }) {
                            Icon(CirrusIcons.Download, stringResource(R.string.cd_download_selected))
                        }
                        IconButton(enabled = !state.busy && selectionEditable, onClick = { chooseDestination(selection) }) {
                            Icon(CirrusIcons.Move, stringResource(R.string.action_move))
                        }
                        IconButton(enabled = !state.busy && selectionEditable, onClick = { trash = selection }) {
                            Icon(Icons.Rounded.Delete, stringResource(R.string.action_delete))
                        }
                        IconButton(enabled = !state.busy && rows.isNotEmpty(), onClick = {
                            selected = if (rows.all { it.id in selected }) selected - rows.map { it.id }.toSet()
                            else selected + rows.map { it.id }
                        }) {
                            val allSelected = rows.isNotEmpty() && rows.all { it.id in selected }
                            Icon(
                                if (allSelected) Icons.Rounded.Close else Icons.Rounded.Check,
                                stringResource(if (allSelected) R.string.action_deselect_all else R.string.action_select_all),
                            )
                        }
                    },
                )
            }
            }
        }
    }

    details?.let { item ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(onDismissRequest = { details = null }, sheetState = sheetState) {
            DetailsSheet(
                item = item,
                location = state.path.joinToString(" / ") { it.name },
                canEdit = !readOnly && item.shareId == null,
                onDownload = { details = null; model.downloadSelection = item; download.launch(item.name) },
                onRename = { details = null; rename = item },
                onMove = { details = null; chooseDestination(listOf(item)) },
                onTrash = { details = null; trash = listOf(item) },
            )
        }
    }

    searchDetails?.let { result ->
        AlertDialog(
            onDismissRequest = { searchDetails = null },
            title = { Text(result.item.name) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(result.item.metaLine(context))
                    Text(result.parent.joinToString(" / ") { it.name })
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    searchDetails = null
                    leaveSearch()
                    model.openDriveSearchResult(result)
                }) { Text(stringResource(R.string.search_open_location)) }
            },
            dismissButton = {
                TextButton(onClick = { searchDetails = null }) { Text(stringResource(R.string.action_close)) }
            },
        )
    }
    if (transferSheet) {
        TransferHistorySheet(state, model) { transferSheet = false }
    }

    state.moveDestination?.let { destination ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = model::closeMoveDestination,
            sheetState = sheetState,
        ) {
            MoveSheet(
                destination = destination,
                currentFolderId = directory.id,
                movingCount = moving.size,
                movingIds = moving.map { it.id }.toSet(),
                busy = state.busy,
                onBack = { model.browseMoveDestination(destination.path.dropLast(1)) },
                onEnter = { folder -> model.browseMoveDestination(destination.path + FolderLocation(folder.id, folder.name, folder.shareId)) },
                onClose = model::closeMoveDestination,
                onRetry = model::retryMoveDestination,
                onConfirm = {
                    model.move(moving, destination.path.last().id)
                    moving = emptyList()
                    selected = emptySet()
                },
            )
        }
    }

    if (create) NameDialog(stringResource(R.string.dialog_new_folder_title), "", { create = false }) { model.createFolder(it) }
    rename?.let { item ->
        NameDialog(stringResource(R.string.dialog_rename_title), item.name, { rename = null }, { if (it != item.name) model.rename(item, it) })
    }
    if (trash.isNotEmpty()) AlertDialog(
        onDismissRequest = { trash = emptyList() },
        icon = { Icon(Icons.Rounded.Warning, null) },
        title = { Text(stringResource(R.string.trash_dialog_title)) },
        text = { Text(pluralStringResource(R.plurals.plural_trash_selected, trash.size, trash.size)) },
        confirmButton = {
            TextButton(
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                onClick = { model.trash(trash); trash = emptyList(); selected = emptySet() },
            ) {
                Text(stringResource(R.string.action_trash))
            }
        },
        dismissButton = { TextButton(onClick = { trash = emptyList() }) { Text(stringResource(R.string.action_cancel)) } },
    )

    state.pendingFolderUpload?.let { pending ->
        AlertDialog(
            onDismissRequest = model::cancelFolderUpload,
            icon = { Icon(Icons.Rounded.Warning, null) },
            title = { Text(stringResource(R.string.folder_upload_conflict_title, pending.name)) },
            text = { Text(stringResource(R.string.folder_upload_conflict_message)) },
            confirmButton = {
                TextButton(onClick = { model.resolveFolderUpload(true) }) {
                    Text(stringResource(R.string.folder_upload_replace))
                }
            },
            dismissButton = {
                TextButton(onClick = { model.resolveFolderUpload(false) }) {
                    Text(stringResource(R.string.folder_upload_keep_both))
                }
            },
        )
    }

    state.pendingUpload?.let { pending ->
        var choices by remember(pending) { mutableStateOf(emptyMap<Int, UploadConflictChoice>()) }
        AlertDialog(
            onDismissRequest = model::cancelPendingUpload,
            title = { Text(stringResource(R.string.upload_conflict_title)) },
            text = {
                Column {
                    var bulkMenu by remember { mutableStateOf(false) }
                    Box {
                        TextButton(onClick = { bulkMenu = true }) {
                            Text(stringResource(R.string.upload_apply_to_all))
                        }
                        DropdownMenu(expanded = bulkMenu, onDismissRequest = { bulkMenu = false }) {
                            UploadConflictChoice.entries.forEach { choice ->
                                DropdownMenuItem(
                                    text = { Text(stringResource(choice.label())) },
                                    enabled = choice != UploadConflictChoice.REPLACE || pending.conflicts.values.all { it != null },
                                    onClick = {
                                        choices = pending.conflicts.keys.associateWith { choice }
                                        bulkMenu = false
                                    },
                                )
                            }
                        }
                    }
                    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 280.dp)) {
                        pending.conflicts.forEach { (index, replaceTarget) ->
                            item(key = index) {
                                var menu by remember { mutableStateOf(false) }
                                Text(pending.names[index], style = MaterialTheme.typography.bodyMedium)
                                Box {
                                    val current = choices[index] ?: UploadConflictChoice.KEEP_BOTH
                                    TextButton(onClick = { menu = true }) {
                                        Text(stringResource(current.label()) + " ▾")
                                    }
                                    DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                        UploadConflictChoice.entries.forEach { choice ->
                                            DropdownMenuItem(
                                                text = { Text(stringResource(choice.label())) },
                                                enabled = choice != UploadConflictChoice.REPLACE || replaceTarget != null,
                                                onClick = {
                                                    choices = choices + (index to choice)
                                                    menu = false
                                                },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { model.resolveUploadConflicts(choices) }) {
                    Text(stringResource(R.string.action_upload))
                }
            },
            dismissButton = { TextButton(onClick = model::cancelPendingUpload) { Text(stringResource(R.string.action_cancel)) } },
        )
    }
}

private fun UploadConflictChoice.label(): Int = when (this) {
    UploadConflictChoice.KEEP_BOTH -> R.string.folder_upload_keep_both
    UploadConflictChoice.SKIP -> R.string.upload_skip_conflict
    UploadConflictChoice.REPLACE -> R.string.folder_upload_replace
}

/**
 * Destination picker. It browses like the main list — enter a folder, go back, see where you are —
 * and keeps "move here" as one persistent action instead of a dialog confirm button.
 */
@Composable
private fun MoveSheet(
    destination: MoveDestination,
    currentFolderId: String,
    movingCount: Int,
    movingIds: Set<String>,
    busy: Boolean,
    onBack: () -> Unit,
    onEnter: (DriveItem) -> Unit,
    onClose: () -> Unit,
    onRetry: () -> Unit,
    onConfirm: () -> Unit,
) {
    val target = destination.path.lastOrNull() ?: FolderLocation(ICloudClient.ROOT, "")
    val path = destination.path.joinToString(" / ") { it.name }
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(enabled = !destination.loading && destination.path.size > 1, onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.move_dialog_parent))
            }
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.move_dialog_title), style = MaterialTheme.typography.titleLargeEmphasized,
                    maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(path, style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, stringResource(R.string.action_close)) }
        }
        Spacer(Modifier.height(8.dp))
        val moveSpatial = MaterialTheme.motionScheme.defaultSpatialSpec<IntOffset>()
        val moveEffects = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
        destination.error?.let { message ->
            Surface(
                color = MaterialTheme.colorScheme.errorContainer,
                shape = MaterialTheme.shapes.large,
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
            ) {
                Row(Modifier.padding(start = 16.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.weight(1f).padding(vertical = 12.dp),
                    )
                    TextButton(onClick = onRetry) { Text(stringResource(R.string.action_retry)) }
                }
            }
        }
        AnimatedContent(
            targetState = destination,
            modifier = Modifier.weight(1f, fill = false),
            transitionSpec = {
                val forward = targetState.path.size >= initialState.path.size
                (slideInHorizontally(moveSpatial) { width -> if (forward) width / 8 else -width / 8 } + fadeIn(moveEffects))
                    .togetherWith(
                        slideOutHorizontally(moveSpatial) { width -> if (forward) -width / 8 else width / 8 } + fadeOut(moveEffects),
                    )
            },
            label = "moveDestination",
        ) { current ->
            val folders = current.folders
            when {
                current.loading -> Box(
                    Modifier.fillMaxWidth().heightIn(min = 160.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    LoadingIndicator(Modifier.size(32.dp))
                }
                folders.isEmpty() -> Box(
                    Modifier.fillMaxWidth().heightIn(min = 160.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(stringResource(R.string.move_sheet_empty), style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                else -> LazyColumn(Modifier.fillMaxWidth().heightIn(max = 380.dp)) {
                    items(folders, key = { it.id }) { folder ->
                        ListItem(
                            headlineContent = { Text(folder.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            leadingContent = { TypeBadge(FileKind.FOLDER, 40.dp) },
                            modifier = Modifier
                                .clip(MaterialTheme.shapes.medium)
                                .combinedClickable(
                                    enabled = !current.loading && current.error == null && folder.id !in movingIds && folder.shareId == null,
                                    onClick = { onEnter(folder) },
                                    onLongClick = {},
                                ),
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Button(
            onClick = onConfirm,
            enabled = !busy && !destination.loading && destination.error == null &&
                target.id != currentFolderId && target.id !in movingIds && target.shareId == null && movingCount > 0,
            modifier = Modifier.fillMaxWidth().height(56.dp),
        ) {
            Text(stringResource(R.string.move_dialog_here))
        }
        if (target.id == currentFolderId) {
            Text(
                stringResource(R.string.move_here_current),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp),
            )
        } else if (target.id in movingIds) {
            Text(
                stringResource(R.string.move_into_self),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 6.dp),
            )
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun StatusCard(status: String) {
    val effects = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    Surface(
        color = MaterialTheme.colorScheme.secondaryContainer,
        shape = MaterialTheme.shapes.large,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
    ) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LoadingIndicator(Modifier.size(26.dp))
            Spacer(Modifier.width(14.dp))
            AnimatedContent(
                targetState = status,
                modifier = Modifier.weight(1f),
                transitionSpec = { fadeIn(effects) togetherWith fadeOut(effects) },
                label = "statusText",
            ) { text ->
                Text(
                    text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
        }
    }
}

@Composable
private fun Breadcrumbs(path: List<FolderLocation>, enabled: Boolean, onGo: (Int) -> Unit) {
    val listState = rememberLazyListState()
    // Deep paths put the current folder off-screen; keep it in view.
    LaunchedEffect(path.lastOrNull()?.id) {
        if (path.isNotEmpty()) listState.animateScrollToItem(path.lastIndex)
    }
    LazyRow(
        state = listState,
        contentPadding = PaddingValues(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        itemsIndexed(path, key = { _, folder -> folder.id }) { index, folder ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (index > 0) {
                    Icon(CirrusIcons.ChevronRight, null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(14.dp))
                }
                Box(
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .clip(CircleShape)
                        .combinedClickable(enabled = enabled && index < path.lastIndex, onClick = { onGo(index) }, onLongClick = {})
                        .padding(horizontal = 12.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        folder.name,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (index == path.lastIndex) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.primary,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun FileList(
    rows: List<DriveItem>,
    selected: Set<String>,
    listState: LazyListState,
    onOpen: (DriveItem) -> Unit,
    onToggle: (DriveItem) -> Unit,
    onMenu: (DriveItem) -> Unit,
    menu: @Composable (DriveItem) -> Unit,
) {
    val selectionMode = selected.isNotEmpty()
    Surface(
        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 4.dp, end = 4.dp, top = 8.dp, bottom = 112.dp),
        ) {
            items(rows, key = { it.id }) { item ->
                Box(Modifier.animateItem()) {
                    FileRow(
                        item = item,
                        selected = item.id in selected,
                        selectionMode = selectionMode,
                        onOpen = { onOpen(item) },
                        onToggle = { onToggle(item) },
                        onMenu = { onMenu(item) },
                        menu = { menu(item) },
                    )
                }
            }
        }
    }
}

@Composable
private fun FileGrid(
    rows: List<DriveItem>,
    gridState: LazyGridState,
    selected: Set<String>,
    onOpen: (DriveItem) -> Unit,
    onToggle: (DriveItem) -> Unit,
    onMenu: (DriveItem) -> Unit,
    menu: @Composable (DriveItem) -> Unit,
) {
    val selectionMode = selected.isNotEmpty()
    Surface(
        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 136.dp),
            state = gridState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 112.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            gridItems(rows, key = { it.id }) { item ->
                FileTile(
                    item = item,
                    selected = item.id in selected,
                    selectionMode = selectionMode,
                    onOpen = { onOpen(item) },
                    onToggle = { onToggle(item) },
                    onMenu = { onMenu(item) },
                    menu = { menu(item) },
                )
            }
        }
    }
}

@Composable
private fun FileTile(
    item: DriveItem,
    selected: Boolean,
    selectionMode: Boolean,
    onOpen: () -> Unit,
    onToggle: () -> Unit,
    onMenu: () -> Unit,
    menu: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val container by animateColorAsState(
        if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
        MaterialTheme.motionScheme.defaultEffectsSpec(),
        label = "tileSelection",
    )
    Column(
        Modifier.fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(container)
            .combinedClickable(
                onLongClickLabel = stringResource(R.string.cd_long_press_select),
                onLongClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onToggle()
                },
                onClick = { if (selectionMode) onToggle() else onOpen() },
            )
            .padding(14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TypeBadge(item.kind(), 52.dp)
            Spacer(Modifier.weight(1f))
            if (selectionMode) {
                Checkbox(checked = selected, onCheckedChange = null)
            } else {
                Box {
                    IconButton(onClick = onMenu) {
                        Icon(Icons.Rounded.MoreVert, stringResource(R.string.cd_item_actions, item.name))
                    }
                    menu()
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(
            item.name,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            item.metaLine(context),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun folderSubtitle(context: Context, state: CirrusState): String {
    val parts = mutableListOf(
        context.resources.getQuantityString(R.plurals.plural_files_count, state.items.size, state.items.size),
    )
    val bytes = state.items.sumOf { if (it.folder) 0L else it.size ?: 0L }
    if (bytes > 0L) parts += Formatter.formatShortFileSize(context, bytes)
    state.cacheAt?.let { at -> parts += context.getString(R.string.files_updated_at, timeText(at)) }
    return parts.joinToString(" · ")
}

private fun timeText(millis: Long): String {
    val now = Calendar.getInstance()
    val then = Calendar.getInstance().apply { timeInMillis = millis }
    val sameDay = now.get(Calendar.YEAR) == then.get(Calendar.YEAR) &&
        now.get(Calendar.DAY_OF_YEAR) == then.get(Calendar.DAY_OF_YEAR)
    return if (sameDay) {
        DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(millis))
    } else {
        DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(millis))
    }
}

@Composable
private fun FileRow(
    item: DriveItem,
    selected: Boolean,
    selectionMode: Boolean,
    onOpen: () -> Unit,
    onToggle: () -> Unit,
    onMenu: () -> Unit,
    menu: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val containerColor by animateColorAsState(
        if (selected) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
        MaterialTheme.motionScheme.defaultEffectsSpec(),
        label = "rowSelection",
    )
    val corner by animateDpAsState(
        if (selected) 20.dp else 12.dp,
        MaterialTheme.motionScheme.defaultSpatialSpec(),
        label = "rowCorner",
    )
    ListItem(
        headlineContent = { Text(item.name, maxLines = 2, overflow = TextOverflow.Ellipsis) },
        supportingContent = {
            Text(item.metaLine(context), maxLines = 1, overflow = TextOverflow.Ellipsis)
        },
        leadingContent = { TypeBadge(item.kind()) },
        trailingContent = {
            if (selectionMode) {
                Checkbox(checked = selected, onCheckedChange = null)
            } else {
                Box {
                    IconButton(onClick = onMenu) {
                        Icon(Icons.Rounded.MoreVert, stringResource(R.string.cd_item_actions, item.name))
                    }
                    menu()
                }
            }
        },
        colors = ListItemDefaults.colors(
            containerColor = containerColor,
        ),
        modifier = Modifier
            .padding(horizontal = 4.dp, vertical = 1.dp)
            .clip(RoundedCornerShape(corner))
            .combinedClickable(
                onLongClickLabel = stringResource(R.string.cd_long_press_select),
                onLongClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onToggle()
                },
                onClick = { if (selectionMode) onToggle() else onOpen() },
            ),
    )
}

@Composable
internal fun TypeBadge(kind: FileKind, size: Dp = 44.dp) {
    Box(
        Modifier.size(size).clip(MaterialTheme.shapes.medium).background(kind.containerColor()),
        contentAlignment = Alignment.Center,
    ) {
        Icon(kind.icon(), null, tint = kind.contentColor(), modifier = Modifier.size(size * 0.52f))
    }
}

/**
 * Placeholder rows for a folder that is still loading. A centred spinner tells the user nothing
 * about what is coming; a shape-matched skeleton keeps the layout from jumping when data lands.
 */@Composable
private fun FolderSkeleton() {
    val transition = rememberInfiniteTransition(label = "skeleton")
    val alpha by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.8f,
        animationSpec = infiniteRepeatable(tween(durationMillis = 900, easing = LinearEasing), RepeatMode.Reverse),
        label = "skeletonAlpha",
    )
    val block = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = alpha)
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp)) {
        repeat(7) { index ->
            Row(
                Modifier.fillMaxWidth().padding(vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(44.dp).clip(MaterialTheme.shapes.medium).background(block))
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(
                        Modifier.fillMaxWidth(if (index % 3 == 0) 0.45f else 0.7f)
                            .height(14.dp).clip(MaterialTheme.shapes.small).background(block),
                    )
                    Box(Modifier.fillMaxWidth(0.32f).height(11.dp).clip(MaterialTheme.shapes.small).background(block))
                }
            }
        }
    }
}

@Composable
private fun EmptyState(searching: Boolean, readOnly: Boolean, onUpload: () -> Unit, onCreateFolder: () -> Unit) {
    val shape = MaterialShapes.SoftBurst.toShape()
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 32.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            Modifier.size(140.dp).clip(shape).background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                if (searching) Icons.Rounded.Search else CirrusIcons.Folder, null,
                tint = MaterialTheme.colorScheme.onPrimaryContainer, modifier = Modifier.size(56.dp),
            )
        }
        Spacer(Modifier.height(24.dp))
        Text(
            stringResource(if (searching) R.string.empty_search_title else R.string.empty_folder_title),
            style = MaterialTheme.typography.headlineSmallEmphasized,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(if (searching) R.string.empty_search_hint else R.string.empty_folder_hint),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (!searching && !readOnly) {
            Spacer(Modifier.height(24.dp))
            FilledTonalButton(onClick = onUpload) {
                Icon(CirrusIcons.Upload, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.fab_upload))
            }
            TextButton(onClick = onCreateFolder) { Text(stringResource(R.string.fab_new_folder)) }
        }
    }
}

@Composable
private fun DetailsSheet(
    item: DriveItem,
    location: String,
    canEdit: Boolean,
    onDownload: () -> Unit,
    onRename: () -> Unit,
    onMove: () -> Unit,
    onTrash: () -> Unit,
) {
    val context = LocalContext.current
    val kind = item.kind()
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(start = 24.dp, end = 24.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TypeBadge(kind, 64.dp)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(item.name, style = MaterialTheme.typography.titleLargeEmphasized, maxLines = 3, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(4.dp))
                Text(item.metaLine(context), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(2.dp))
                Text(stringResource(R.string.details_location, location), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        if (!item.folder) {
            FilledTonalButton(onClick = onDownload, modifier = Modifier.fillMaxWidth()) {
                Icon(CirrusIcons.Download, null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.action_download))
            }
        }
        HorizontalDivider()
        if (canEdit) {
            SheetAction(CirrusIcons.File, stringResource(R.string.action_rename)) { onRename() }
            SheetAction(CirrusIcons.Move, stringResource(R.string.action_move)) { onMove() }
            SheetAction(Icons.Rounded.Delete, stringResource(R.string.action_trash), destructive = true) { onTrash() }
        }
    }
}

@Composable
private fun SheetAction(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String,
    destructive: Boolean = false, onClick: () -> Unit) {
    val color = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
    Row(
        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium)
            .combinedClickable(onClick = onClick, onLongClick = {})
            .padding(vertical = 14.dp, horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = color, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(16.dp))
        Text(label, color = color, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun NameDialog(title: String, initialName: String, dismiss: () -> Unit, confirm: (String) -> Unit) {
    var value by remember(initialName) { mutableStateOf(initialName) }
    val name = value.trim()
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value, { value = it },
                label = { Text(stringResource(R.string.dialog_name_label)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotEmpty() && name !in listOf(".", "..") && '/' !in name && name != initialName.trim(),
                onClick = { confirm(name); dismiss() },
            ) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = { TextButton(onClick = dismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}
