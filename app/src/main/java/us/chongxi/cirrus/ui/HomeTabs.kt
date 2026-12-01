@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package us.chongxi.cirrus.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import us.chongxi.cirrus.R
import us.chongxi.cirrus.ui.theme.AppLanguage
import us.chongxi.cirrus.ui.theme.ThemeMode

internal enum class HomeTab { DRIVE, PHOTOS, ACCOUNT }

private enum class DrivePage { MENU, BROWSER, LIBRARY }

@Composable
internal fun CirrusHome(
    state: CirrusState,
    model: CirrusViewModel,
    copyDiagnostics: () -> Unit,
    signOut: () -> Unit,
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
    language: AppLanguage,
    onLanguageChange: (AppLanguage) -> Unit,
) {
    var tabName by rememberSaveable { mutableStateOf(HomeTab.DRIVE.name) }
    var showBrowser by rememberSaveable { mutableStateOf(false) }
    var showTransfers by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(state.pendingUpload) {
        if (state.pendingUpload != null) {
            if (state.library != null) model.closeLibrary()
            tabName = HomeTab.DRIVE.name
            showBrowser = true
        }
    }

    val tab = HomeTab.entries.firstOrNull { it.name == tabName } ?: HomeTab.DRIVE
    BackHandler(enabled = tab != HomeTab.DRIVE) { tabName = HomeTab.DRIVE.name }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val showNavigationRail = maxWidth > maxHeight && maxHeight >= 600.dp
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.surface,
            // The navigation bar owns the bottom system inset; the tab bodies below opt out of insets
            // so nothing is padded twice.
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            bottomBar = {
                if (!showNavigationRail) {
                    AppNavigationBar(
                        selected = tab,
                        transferCount = state.transferActive,
                        onSelect = { tabName = it.name },
                    )
                }
            },
        ) { padding ->
            Row(Modifier.fillMaxSize().padding(padding)) {
                if (showNavigationRail) {
                    AppNavigationRail(
                        selected = tab,
                        transferCount = state.transferActive,
                        onSelect = { tabName = it.name },
                    )
                }
                AnimatedContent(
                    targetState = tab,
                    modifier = Modifier.weight(1f).fillMaxHeight().let { base ->
                        if (showNavigationRail) base.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)) else base
                    },
                    transitionSpec = {
                        // Fade-through between sibling destinations: outgoing only fades (90ms), incoming
                        // fades and scales in (210ms) after a 90ms delay. No scale on the exit, and both
                        // halves use tween so they finish in step.
                        val enter = fadeIn(tween(durationMillis = 210, delayMillis = 90)) +
                            scaleIn(tween(durationMillis = 210, delayMillis = 90), initialScale = 0.92f)
                        val exit = fadeOut(tween(durationMillis = 90))
                        enter togetherWith exit
                    },
                    label = "homeTab",
                ) { current ->
                    when (current) {
                        HomeTab.DRIVE -> DrivePages(
                            state = state,
                            model = model,
                            copyDiagnostics = copyDiagnostics,
                            showBrowser = showBrowser,
                            onBrowse = { showBrowser = true },
                            onBackToMenu = { showBrowser = false },
                            onTransfers = { showTransfers = true },
                        )
                        HomeTab.PHOTOS -> PhotosScreen(
                            state = state,
                            model = model,
                        )
                        HomeTab.ACCOUNT -> AccountScreen(
                            state = state,
                            model = model,
                            signOut = signOut,
                            themeMode = themeMode,
                            onThemeModeChange = onThemeModeChange,
                            language = language,
                            onLanguageChange = onLanguageChange,
                        )
                    }
                }
            }
        }
    }
    if (showTransfers) {
        TransferHistorySheet(state, model) { showTransfers = false }
    }
}

@Composable
private fun DrivePages(
    state: CirrusState,
    model: CirrusViewModel,
    copyDiagnostics: () -> Unit,
    showBrowser: Boolean,
    onBrowse: () -> Unit,
    onBackToMenu: () -> Unit,
    onTransfers: () -> Unit,
) {
    val page = when {
        state.library != null -> DrivePage.LIBRARY
        showBrowser -> DrivePage.BROWSER
        else -> DrivePage.MENU
    }
    var outgoingLibrary by remember { mutableStateOf(state.library) }
    SideEffect { state.library?.let { outgoingLibrary = it } }
    val motion = MaterialTheme.motionScheme
    AnimatedContent(
        targetState = page,
        modifier = Modifier.fillMaxSize(),
        transitionSpec = {
            val direction = if (targetState == DrivePage.MENU) {
                AnimatedContentTransitionScope.SlideDirection.End
            } else {
                AnimatedContentTransitionScope.SlideDirection.Start
            }
            val enter = slideIntoContainer(direction, animationSpec = motion.defaultSpatialSpec()) { it / 5 } +
                fadeIn(motion.defaultEffectsSpec())
            val exit = slideOutOfContainer(direction, animationSpec = motion.defaultSpatialSpec()) { it / 5 } +
                fadeOut(motion.defaultEffectsSpec())
            enter togetherWith exit
        },
        label = "drivePage",
    ) { destination ->
        when (destination) {
            DrivePage.MENU -> DriveHomeMenu(state, model, copyDiagnostics, onBrowse, onTransfers)
            DrivePage.BROWSER -> DriveBrowser(state, model, copyDiagnostics, destination == page, onBackToMenu)
            DrivePage.LIBRARY -> LibraryScreen(
                state.copy(library = state.library ?: outgoingLibrary),
                model,
                copyDiagnostics,
                navigationActive = destination == page,
                onBrowseFolder = onBrowse,
            )
        }
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
private fun DriveHomeMenu(
    state: CirrusState,
    model: CirrusViewModel,
    copyDiagnostics: () -> Unit,
    onBrowse: () -> Unit,
    onTransfers: () -> Unit,
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(state.notice) {
        state.notice?.let {
            snackbar.showSnackbar(it)
            model.consumeNotice()
        }
    }
    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbar) },
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text(stringResource(R.string.drive_home_title)) },
                scrollBehavior = scrollBehavior,
                actions = {
                    IconButton(onClick = onTransfers) {
                        BadgedBox(badge = {
                            if (state.transferActive > 0) Badge { Text(state.transferActive.toString()) }
                        }) {
                            Icon(CirrusIcons.Download, stringResource(R.string.menu_transfer_history))
                        }
                    }
                },
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            LazyColumn(
                modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth(),
                contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                state.error?.let { message ->
                    item {
                        ErrorCard(
                            message,
                            onDismiss = model::dismissError,
                            onRetry = if (state.canRetry) model::retryLast else null,
                            onDiagnostics = copyDiagnostics,
                            onSignIn = if (state.sessionExpired) model::signOut else null,
                        )
                    }
                }
                item { BrowseFilesCard(onBrowse) }
                item {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
                    ) {
                        DriveHomeEntry(R.string.menu_recent, CirrusIcons.Recent, 0, 4, enabled = !state.busy) {
                            model.openLibrary(LibraryKind.RECENT)
                        }
                        DriveHomeEntry(R.string.menu_favorites, Icons.Rounded.Star, 1, 4, enabled = !state.busy) {
                            model.openLibrary(LibraryKind.FAVORITES)
                        }
                        DriveHomeEntry(R.string.library_shared_title, CirrusIcons.Shared, 2, 4, enabled = !state.busy) {
                            model.openLibrary(LibraryKind.SHARED_WITH_ME)
                        }
                        DriveHomeEntry(R.string.menu_trash, Icons.Rounded.Delete, 3, 4, enabled = !state.busy) {
                            model.openLibrary(LibraryKind.TRASH)
                        }
                    }
                }
            }
            // Transfers keep running while the user is on the menu, so their progress and failures
            // stay visible here too instead of only inside the browser.
            Box(
                Modifier.align(Alignment.BottomCenter)
                    .widthIn(max = 680.dp).fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                TransferDock(state, model)
            }
        }
    }
}

@Composable
private fun BrowseFilesCard(onClick: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.extraLarge,
        color = colors.primaryContainer,
        contentColor = colors.onPrimaryContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.heightIn(min = 112.dp).padding(horizontal = 20.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(shape = CircleShape, color = colors.primary, contentColor = colors.onPrimary) {
                Box(Modifier.size(64.dp), contentAlignment = Alignment.Center) {
                    Icon(CirrusIcons.Folder, null, modifier = Modifier.size(32.dp))
                }
            }
            Spacer(Modifier.size(16.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    stringResource(R.string.drive_browse_files),
                    style = MaterialTheme.typography.titleLargeEmphasized,
                )
                Text(
                    stringResource(R.string.drive_browse_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onPrimaryContainer.copy(alpha = 0.78f),
                )
            }
            Icon(CirrusIcons.ChevronRight, null, modifier = Modifier.size(24.dp))
        }
    }
}

@Composable
private fun DriveHomeEntry(
    label: Int,
    icon: ImageVector,
    index: Int,
    count: Int,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    SegmentedListItem(
        onClick = onClick,
        enabled = enabled,
        shapes = ListItemDefaults.segmentedShapes(index, count),
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        leadingContent = { Icon(icon, null) },
        content = { Text(stringResource(label), style = MaterialTheme.typography.titleMedium) },
        trailingContent = { Icon(CirrusIcons.ChevronRight, null) },
    )
}

@Composable
private fun AppNavigationRail(selected: HomeTab, transferCount: Int, onSelect: (HomeTab) -> Unit) {
    NavigationRail {
        NavigationRailItem(
            selected = selected == HomeTab.DRIVE,
            onClick = { onSelect(HomeTab.DRIVE) },
            icon = {
                BadgedBox(badge = {
                    androidx.compose.animation.AnimatedVisibility(
                        visible = transferCount > 0,
                        enter = fadeIn(tween(150)) + scaleIn(tween(150), initialScale = 0.6f),
                        exit = fadeOut(tween(100)) + scaleOut(tween(100), targetScale = 0.6f),
                    ) {
                        Badge { Text(transferCount.toString()) }
                    }
                }) {
                    Icon(CirrusIcons.Folder, null)
                }
            },
            label = { Text(stringResource(R.string.tab_drive)) },
        )
        NavigationRailItem(
            selected = selected == HomeTab.PHOTOS,
            onClick = { onSelect(HomeTab.PHOTOS) },
            icon = { Icon(CirrusIcons.Image, null) },
            label = { Text(stringResource(R.string.tab_photos)) },
        )
        NavigationRailItem(
            selected = selected == HomeTab.ACCOUNT,
            onClick = { onSelect(HomeTab.ACCOUNT) },
            icon = { Icon(CirrusIcons.Person, null) },
            label = { Text(stringResource(R.string.tab_account)) },
        )
    }
}

@Composable
private fun AppNavigationBar(selected: HomeTab, transferCount: Int, onSelect: (HomeTab) -> Unit) {
    ShortNavigationBar {
        ShortNavigationBarItem(
            selected = selected == HomeTab.DRIVE,
            onClick = { onSelect(HomeTab.DRIVE) },
            icon = {
                // Transfers keep running while the user reads the Account tab.
                BadgedBox(badge = {
                    AnimatedVisibility(
                        visible = transferCount > 0,
                        enter = fadeIn(tween(150)) + scaleIn(tween(150), initialScale = 0.6f),
                        exit = fadeOut(tween(100)) + scaleOut(tween(100), targetScale = 0.6f),
                    ) {
                        Badge { Text(transferCount.toString()) }
                    }
                }) {
                    Icon(CirrusIcons.Folder, null)
                }
            },
            label = { Text(stringResource(R.string.tab_drive)) },
        )
        ShortNavigationBarItem(
            selected = selected == HomeTab.PHOTOS,
            onClick = { onSelect(HomeTab.PHOTOS) },
            icon = { Icon(CirrusIcons.Image, null) },
            label = { Text(stringResource(R.string.tab_photos)) },
        )
        ShortNavigationBarItem(
            selected = selected == HomeTab.ACCOUNT,
            onClick = { onSelect(HomeTab.ACCOUNT) },
            icon = { Icon(CirrusIcons.Person, null) },
            label = { Text(stringResource(R.string.tab_account)) },
        )
    }
}
