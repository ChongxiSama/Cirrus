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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.foundation.lazy.grid.GridItemSpan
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
import androidx.compose.material3.IconToggleButton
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

@Composable
internal fun MoveSheet(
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
internal fun StatusCard(status: String) {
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
internal fun Breadcrumbs(path: List<FolderLocation>, enabled: Boolean, onGo: (Int) -> Unit) {
    val listState = rememberLazyListState()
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
internal fun BrowserControlBar(
    sort: SortField,
    descending: Boolean,
    foldersFirst: Boolean,
    showGrid: Boolean,
    onSelectSort: (SortField) -> Unit,
    onToggleDescending: () -> Unit,
    onToggleFoldersFirst: () -> Unit,
    onSelectView: (Boolean) -> Unit,
) {
    var sortMenu by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Box {
            Surface(
                onClick = { sortMenu = true },
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        CirrusIcons.Sort,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "${stringResource(sort.labelRes)} ${if (descending) "↓" else "↑"}",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                    )
                }
            }
            DropdownMenuPopup(expanded = sortMenu, onDismissRequest = { sortMenu = false }) {
                val sortCount = SortField.entries.size
                DropdownMenuGroup(shapes = MenuDefaults.groupShape(0, 2)) {
                    SortField.entries.forEachIndexed { index, field ->
                        DropdownMenuItem(
                            text = { Text(stringResource(field.labelRes)) },
                            shape = MenuDefaults.itemShape(index, sortCount).shape,
                            leadingIcon = { RadioButton(selected = sort == field, onClick = null) },
                            onClick = { onSelectSort(field); sortMenu = false },
                        )
                    }
                }
                Spacer(Modifier.height(MenuDefaults.GroupSpacing))
                DropdownMenuGroup(shapes = MenuDefaults.groupShape(1, 2)) {
                    DropdownMenuItem(
                        text = { Text(stringResource(if (descending) R.string.menu_sort_ascending else R.string.menu_sort_descending)) },
                        shape = MenuDefaults.itemShape(0, 2).shape,
                        onClick = { onToggleDescending(); sortMenu = false },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.menu_folders_first)) },
                        shape = MenuDefaults.itemShape(1, 2).shape,
                        leadingIcon = { Checkbox(checked = foldersFirst, onCheckedChange = null) },
                        onClick = { onToggleFoldersFirst(); sortMenu = false },
                    )
                }
            }
        }
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Row(
                modifier = Modifier.padding(3.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                listOf(false to CirrusIcons.ViewList, true to CirrusIcons.GridView).forEach { (grid, icon) ->
                    val active = showGrid == grid
                    val label = stringResource(if (grid) R.string.view_grid else R.string.view_list)
                    Surface(
                        onClick = { onSelectView(grid) },
                        shape = CircleShape,
                        color = if (active) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
                    ) {
                        Box(
                            modifier = Modifier.size(width = 36.dp, height = 28.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                icon,
                                contentDescription = label,
                                modifier = Modifier.size(18.dp),
                                tint = if (active) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun FileList(
    rows: List<DriveItem>,
    selected: Set<String>,
    listState: LazyListState,
    header: (@Composable () -> Unit)? = null,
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
            if (header != null) {
                item(key = "list_header") {
                    header()
                }
            }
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
internal fun FileGrid(
    rows: List<DriveItem>,
    gridState: LazyGridState,
    selected: Set<String>,
    header: (@Composable () -> Unit)? = null,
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
            columns = GridCells.Adaptive(minSize = 112.dp),
            state = gridState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 112.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (header != null) {
                item(key = "grid_header", span = { GridItemSpan(maxLineSpan) }) {
                    header()
                }
            }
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
            .padding(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TypeBadge(item.kind(), 40.dp)
            Spacer(Modifier.weight(1f))
            if (selectionMode) {
                Checkbox(checked = selected, onCheckedChange = null)
            } else {
                Box {
                    IconButton(
                        onClick = onMenu,
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            Icons.Rounded.MoreVert,
                            stringResource(R.string.cd_item_actions, item.name),
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    menu()
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            item.name,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            item.metaLine(context),
            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

internal fun folderSubtitle(context: Context, state: CirrusState): String {
    val parts = mutableListOf(
        context.resources.getQuantityString(R.plurals.plural_files_count, state.items.size, state.items.size),
    )
    val bytes = state.items.sumOf { if (it.folder) 0L else it.size ?: 0L }
    if (bytes > 0L) parts += Formatter.formatShortFileSize(context, bytes)
    state.cacheAt?.let { at -> parts += context.getString(R.string.files_updated_at, timeText(at)) }
    return parts.joinToString(" · ")
}

internal fun timeText(millis: Long): String {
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
            Text(
                item.metaLine(context),
                style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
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

@Composable
internal fun FolderSkeleton() {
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
internal fun EmptyState(searching: Boolean, readOnly: Boolean, onUpload: () -> Unit, onCreateFolder: () -> Unit) {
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
internal fun DetailsSheet(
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
internal fun NameDialog(title: String, initialName: String, dismiss: () -> Unit, confirm: (String) -> Unit) {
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
