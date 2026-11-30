@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package us.chongxi.cirrus.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.ShortNavigationBar
import androidx.compose.material3.ShortNavigationBarItem
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import us.chongxi.cirrus.R
import us.chongxi.cirrus.ui.theme.AppLanguage
import us.chongxi.cirrus.ui.theme.ThemeMode

internal enum class HomeTab { DRIVE, ACCOUNT }

/** The signed-in shell: Drive is the home tab, Account holds the profile, storage and settings. */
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
    val tab = HomeTab.entries.firstOrNull { it.name == tabName } ?: HomeTab.DRIVE
    // Back from a secondary tab returns to Drive before leaving the app.
    BackHandler(enabled = tab == HomeTab.ACCOUNT) { tabName = HomeTab.DRIVE.name }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val wide = maxWidth >= 600.dp
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = MaterialTheme.colorScheme.surface,
            // The navigation bar owns the bottom system inset; the tab bodies below opt out of insets
            // so nothing is padded twice.
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            bottomBar = {
                if (!wide) {
                    AppNavigationBar(
                        selected = tab,
                        transferCount = state.transferActive,
                        onSelect = { tabName = it.name },
                    )
                }
            },
        ) { padding ->
            Row(Modifier.fillMaxSize().padding(padding)) {
                if (wide) {
                    AppNavigationRail(
                        selected = tab,
                        transferCount = state.transferActive,
                        onSelect = { tabName = it.name },
                    )
                }
                AnimatedContent(
                    targetState = tab,
                    modifier = Modifier.weight(1f).fillMaxHeight().let { base ->
                        if (wide) base.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)) else base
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
                        HomeTab.DRIVE -> if (state.library != null) {
                            LibraryScreen(state, model, copyDiagnostics)
                        } else {
                            DriveBrowser(state, model, copyDiagnostics)
                        }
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
            selected = selected == HomeTab.ACCOUNT,
            onClick = { onSelect(HomeTab.ACCOUNT) },
            icon = { Icon(CirrusIcons.Person, null) },
            label = { Text(stringResource(R.string.tab_account)) },
        )
    }
}
