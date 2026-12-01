@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
)

package us.chongxi.cirrus.ui

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import us.chongxi.cirrus.R
import us.chongxi.cirrus.api.DriveItem

/**
 * The web client's flat Drive lists: Recently Deleted, favorites, recents and the two sharing
 * lists. They all read like a folder, so one screen serves them; Recently Deleted is the only
 * place with mutations.
 */
@Composable
internal fun LibraryScreen(
    state: CirrusState,
    model: CirrusViewModel,
    copyDiagnostics: () -> Unit,
    navigationActive: Boolean,
    onBrowseFolder: () -> Unit,
) {
    val library = state.library ?: return
    val snackbar = remember { SnackbarHostState() }
    var confirmDelete by remember { mutableStateOf<DriveItem?>(null) }
    var confirmEmpty by remember { mutableStateOf(false) }
    val saveSharedFile = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/octet-stream")) { uri ->
        val item = model.downloadSelection
        model.downloadSelection = null
        if (uri != null && item != null) model.download(item, uri)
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
    // Always consume back while the list is open, so a running action cannot close the activity.
    BackHandler(enabled = navigationActive) { if (!state.busy) model.closeLibrary() }

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text(stringResource(if (library.kind.isShared) R.string.library_shared_title else library.kind.titleRes)) },
                scrollBehavior = scrollBehavior,
                navigationIcon = {
                    IconButton(onClick = model::closeLibrary, enabled = !state.busy) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.cd_back))
                    }
                },
                actions = {
                    if (library.kind == LibraryKind.TRASH) {
                        if (library.items.isNotEmpty()) {
                            TextButton(enabled = !state.busy, onClick = { confirmEmpty = true }) {
                                Text(stringResource(R.string.action_empty_trash))
                            }
                        }
                    } else {
                        IconButton(enabled = !library.loading, onClick = model::refreshLibrary) {
                            Icon(Icons.Rounded.Refresh, stringResource(R.string.cd_refresh_library))
                        }
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (library.kind.isShared) {
                val tabs = listOf(LibraryKind.SHARED_WITH_ME, LibraryKind.SHARED_BY_ME)
                PrimaryTabRow(selectedTabIndex = tabs.indexOf(library.kind)) {
                    tabs.forEach { kind ->
                        Tab(
                            selected = kind == library.kind,
                            onClick = { if (kind != library.kind) model.openLibrary(kind) },
                            text = { Text(stringResource(kind.titleRes)) },
                        )
                    }
                }
            }
            if (library.kind == LibraryKind.TRASH) {
                Surface(
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Text(
                        stringResource(R.string.library_trash_note),
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
            library.error?.let { message ->
                ErrorCard(
                    message,
                    onDismiss = model::dismissLibraryError,
                    onRetry = model::refreshLibrary,
                    onDiagnostics = copyDiagnostics,
                )
            }
            state.error?.let { message ->
                ErrorCard(
                    message,
                    onDismiss = model::dismissError,
                    onRetry = if (state.canRetry) model::retryLast else null,
                    onDiagnostics = copyDiagnostics,
                    onSignIn = if (state.sessionExpired) model::signOut else null,
                )
            }
            Box(Modifier.fillMaxSize()) {
                when {
                    library.loading && library.items.isEmpty() -> LoadingIndicator(Modifier.align(Alignment.Center))
                    library.items.isEmpty() -> EmptyLibrary(library.kind)
                    else -> LazyColumn(
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        itemsIndexed(library.items, key = { _, it -> it.id }) { index, item ->
                            LibraryRow(
                                item = item,
                                index = index,
                                count = library.items.size,
                                trash = library.kind == LibraryKind.TRASH,
                                busy = state.busy,
                                onOpen = {
                                    if (!state.busy) {
                                        if (item.folder) onBrowseFolder()
                                        model.openLibraryItem(item)
                                    }
                                },
                                onDownload = if (library.kind.isShared && !item.folder) {
                                    {
                                        model.downloadSelection = item
                                        saveSharedFile.launch(item.name)
                                    }
                                } else {
                                    null
                                },
                                onRestore = { model.restoreFromTrash(listOf(item)) },
                                onDelete = { confirmDelete = item },
                            )
                        }
                        if (library.nextPage != null) {
                            item {
                                Box(Modifier.fillMaxWidth().padding(12.dp), contentAlignment = Alignment.Center) {
                                    if (library.moreLoading) {
                                        LoadingIndicator(Modifier.size(24.dp))
                                    } else {
                                        TextButton(onClick = model::loadMoreLibrary) {
                                            Text(stringResource(R.string.library_load_more))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    confirmDelete?.let { item ->
        AlertDialog(
            onDismissRequest = { confirmDelete = null },
            icon = { Icon(Icons.Rounded.Warning, null) },
            title = { Text(stringResource(R.string.dialog_delete_forever_title)) },
            text = { Text(stringResource(R.string.dialog_delete_forever_message, item.name)) },
            confirmButton = {
                TextButton(
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    onClick = { confirmDelete = null; model.deleteForever(listOf(item)) },
                ) { Text(stringResource(R.string.action_delete_forever)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDelete = null }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
    if (confirmEmpty) AlertDialog(
        onDismissRequest = { confirmEmpty = false },
        icon = { Icon(Icons.Rounded.Warning, null) },
        title = { Text(stringResource(R.string.dialog_empty_trash_title)) },
        text = { Text(stringResource(R.string.dialog_empty_trash_message, library.items.size)) },
        confirmButton = {
            TextButton(
                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                onClick = { confirmEmpty = false; model.emptyTrash() },
            ) { Text(stringResource(R.string.action_empty_trash)) }
        },
        dismissButton = {
            TextButton(onClick = { confirmEmpty = false }) { Text(stringResource(R.string.action_cancel)) }
        },
    )
}

@Composable
private fun LibraryRow(
    item: DriveItem,
    index: Int,
    count: Int,
    trash: Boolean,
    busy: Boolean,
    onOpen: () -> Unit,
    onDownload: (() -> Unit)?,
    onRestore: () -> Unit,
    onDelete: () -> Unit,
) {
    val context = LocalContext.current
    val kind = item.kind()
    val openable = !trash && (item.folder || item.previewMime() != null)
    var menu by remember { mutableStateOf(false) }
    val shapes = ListItemDefaults.segmentedShapes(index, count)
    val colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)
    val content: @Composable () -> Unit = { Text(item.name, maxLines = 1, overflow = TextOverflow.Ellipsis) }
    val supporting: @Composable () -> Unit = { Text(item.metaLine(context), maxLines = 1, overflow = TextOverflow.Ellipsis) }
    val leading: @Composable () -> Unit = {
        Surface(
            shape = MaterialTheme.shapes.medium,
            color = kind.containerColor(),
            contentColor = kind.contentColor(),
            modifier = Modifier.size(40.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(kind.icon(), null, Modifier.size(22.dp))
            }
        }
    }
    val trailing: @Composable () -> Unit = {
        Box {
            IconButton(onClick = { menu = true }, enabled = !busy) {
                Icon(Icons.Rounded.MoreVert, stringResource(R.string.cd_item_actions, item.name))
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                if (trash) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_restore)) },
                        onClick = { menu = false; onRestore() },
                    )
                    DropdownMenuItem(
                        text = {
                            Text(
                                stringResource(R.string.action_delete_forever),
                                color = MaterialTheme.colorScheme.error,
                            )
                        },
                        onClick = { menu = false; onDelete() },
                    )
                } else {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_open)) },
                        enabled = openable,
                        onClick = { menu = false; onOpen() },
                    )
                    if (onDownload != null) {
                        DropdownMenuItem(
                            text = { Text(stringResource(R.string.action_download)) },
                            onClick = { menu = false; onDownload() },
                        )
                    }
                }
            }
        }
    }
    if (openable) {
        SegmentedListItem(
            onClick = onOpen,
            shapes = shapes,
            colors = colors,
            content = content,
            supportingContent = supporting,
            leadingContent = leading,
            trailingContent = trailing,
        )
    } else {
        SegmentedListItem(
            shapes = shapes,
            colors = colors,
            content = content,
            supportingContent = supporting,
            leadingContent = leading,
            trailingContent = trailing,
        )
    }
}

@Composable
private fun EmptyLibrary(kind: LibraryKind) {
    Column(
        Modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Image(
            painter = painterResource(R.mipmap.ic_launcher_monochrome),
            contentDescription = null,
            colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.onSurfaceVariant),
            modifier = Modifier.size(56.dp),
        )
        Spacer(Modifier.height(12.dp))
        Text(
            stringResource(
                when (kind) {
                    LibraryKind.TRASH -> R.string.library_empty_trash
                    LibraryKind.RECENT -> R.string.library_empty_recent
                    LibraryKind.FAVORITES -> R.string.library_empty_favorites
                    LibraryKind.SHARED_BY_ME -> R.string.library_empty_shared_by_me
                    LibraryKind.SHARED_WITH_ME -> R.string.library_empty_shared_with_me
                },
            ),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
