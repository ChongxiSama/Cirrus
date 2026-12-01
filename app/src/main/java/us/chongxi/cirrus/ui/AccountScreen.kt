@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
)

package us.chongxi.cirrus.ui

import android.content.Context
import android.graphics.BitmapFactory
import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import us.chongxi.cirrus.R
import us.chongxi.cirrus.api.AccountProfile
import us.chongxi.cirrus.api.FamilyMember
import us.chongxi.cirrus.api.StorageCategory
import us.chongxi.cirrus.api.StorageUsage
import us.chongxi.cirrus.ui.theme.AppLanguage
import us.chongxi.cirrus.ui.theme.ThemeMode
import kotlin.math.roundToInt

/** Account tab: identity, connection state, iCloud storage, and entries to Settings/About. */
@Composable
internal fun AccountScreen(
    state: CirrusState,
    model: CirrusViewModel,
    signOut: () -> Unit,
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
    language: AppLanguage,
    onLanguageChange: (AppLanguage) -> Unit,
) {
    var pageName by rememberSaveable { mutableStateOf(AccountPage.MAIN.name) }
    val page = AccountPage.entries.firstOrNull { it.name == pageName } ?: AccountPage.MAIN
    var confirmClearCache by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        model.refreshStorage()
        model.refreshAvatar()
        model.refreshCacheSize()
    }
    // HomeTabs owns the tab-level back handler; this one only intercepts while a sub-page is open.
    BackHandler(enabled = page != AccountPage.MAIN) { pageName = AccountPage.MAIN.name }

    val motion = MaterialTheme.motionScheme
    AnimatedContent(
        targetState = page,
        transitionSpec = {
            val forward = targetState.ordinal > initialState.ordinal
            val sign = if (forward) 1 else -1
            (slideInHorizontally(motion.defaultSpatialSpec()) { sign * it / 6 } + fadeIn(motion.defaultEffectsSpec())) togetherWith
                (slideOutHorizontally(motion.defaultSpatialSpec()) { -sign * it / 12 } + fadeOut(motion.fastEffectsSpec()))
        },
        modifier = Modifier.fillMaxSize(),
        label = "accountPage",
    ) { current ->
        when (current) {
            AccountPage.MAIN -> AccountMain(
                state = state,
                model = model,
                onOpenSettings = { pageName = AccountPage.SETTINGS.name },
                onOpenAbout = { pageName = AccountPage.ABOUT.name },
            )
            AccountPage.SETTINGS -> AccountSettingsPage(
                state = state,
                themeMode = themeMode,
                onThemeModeChange = onThemeModeChange,
                language = language,
                onLanguageChange = onLanguageChange,
                onClearCache = { confirmClearCache = true },
                signOut = signOut,
                onBack = { pageName = AccountPage.MAIN.name },
            )
            AccountPage.ABOUT -> AccountAboutPage(
                onBack = { pageName = AccountPage.MAIN.name },
            )
        }
    }

    if (confirmClearCache) {
        AlertDialog(
            onDismissRequest = { confirmClearCache = false },
            icon = { Icon(Icons.Rounded.Warning, null) },
            title = { Text(stringResource(R.string.cache_clear_title)) },
            text = { Text(stringResource(R.string.cache_clear_message)) },
            confirmButton = {
                TextButton(
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        confirmClearCache = false
                        model.clearCache()
                    },
                ) { Text(stringResource(R.string.cache_clear_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearCache = false }) {
                    Text(stringResource(R.string.action_cancel))
                }
            },
        )
    }
}

private enum class AccountPage { MAIN, SETTINGS, ABOUT }

@Composable
private fun AccountMain(
    state: CirrusState,
    model: CirrusViewModel,
    onOpenSettings: () -> Unit,
    onOpenAbout: () -> Unit,
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text(stringResource(R.string.tab_account)) },
                scrollBehavior = scrollBehavior,
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            PullToRefreshBox(
                isRefreshing = state.storageLoading,
                onRefresh = {
                    model.refreshStorage(force = true)
                    model.refreshAvatar(force = true)
                    model.refreshCacheSize()
                },
                modifier = Modifier.fillMaxSize(),
            ) {
                LazyColumn(
                    modifier = Modifier
                        .widthIn(max = 840.dp)
                        .fillMaxWidth()
                        .fillMaxHeight()
                        .align(Alignment.TopCenter),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item {
                        AccountStorageCard(
                            profile = state.profile,
                            avatarBytes = state.avatar,
                            storage = state.storage,
                            loading = state.storageLoading,
                            updatedAt = state.storageAt,
                            onRefresh = { model.refreshStorage(force = true) },
                        )
                    }
                    item { EntriesCard(onOpenSettings, onOpenAbout) }
                }
            }
        }
    }
}

@Composable
private fun DetailPage(title: String, onBack: () -> Unit, content: LazyListScope.() -> Unit) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.surface,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            LargeFlexibleTopAppBar(
                title = { Text(title) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.cd_back))
                    }
                },
                scrollBehavior = scrollBehavior,
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            LazyColumn(
                modifier = Modifier
                    .widthIn(max = 840.dp)
                    .fillMaxWidth()
                    .fillMaxHeight()
                    .align(Alignment.TopCenter),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                content = content,
            )
        }
    }
}

@Composable
private fun AccountSettingsPage(
    state: CirrusState,
    themeMode: ThemeMode,
    onThemeModeChange: (ThemeMode) -> Unit,
    language: AppLanguage,
    onLanguageChange: (AppLanguage) -> Unit,
    onClearCache: () -> Unit,
    signOut: () -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    var appearanceOpen by remember { mutableStateOf(false) }
    var languageOpen by remember { mutableStateOf(false) }
    DetailPage(title = stringResource(R.string.account_section_settings), onBack = onBack) {
        item { SectionLabel(stringResource(R.string.settings_section_general)) }
        item {
            Column(
                Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
            ) {
                SettingEntry(
                    icon = CirrusIcons.Palette,
                    title = stringResource(R.string.settings_appearance),
                    value = themeModeLabel(themeMode),
                    index = 0,
                    count = 2,
                    onClick = { appearanceOpen = true },
                )
                SettingEntry(
                    icon = CirrusIcons.Translate,
                    title = stringResource(R.string.settings_language),
                    value = languageLabel(language),
                    index = 1,
                    count = 2,
                    onClick = { languageOpen = true },
                )
            }
        }
        item { SectionLabel(stringResource(R.string.settings_section_storage)) }
        item {
            val status = when {
                state.cacheBusy -> stringResource(R.string.settings_cache_working)
                state.transferActive > 0 -> stringResource(R.string.settings_cache_busy)
                else -> stringResource(R.string.settings_cache_support)
            }
            SegmentedListItem(
                shapes = ListItemDefaults.segmentedShapes(index = 0, count = 1),
                colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                leadingContent = { SettingIcon(CirrusIcons.Storage) },
                content = { Text(stringResource(R.string.settings_cache)) },
                supportingContent = {
                    Text(status, color = MaterialTheme.colorScheme.onSurfaceVariant)
                },
                trailingContent = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        if (state.cacheBusy) {
                            LoadingIndicator(Modifier.size(18.dp))
                        } else {
                            Text(
                                Formatter.formatShortFileSize(context, state.cacheBytes),
                                style = MaterialTheme.typography.titleSmall,
                            )
                            TextButton(
                                onClick = onClearCache,
                                enabled = state.transferActive == 0,
                                colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                            ) { Text(stringResource(R.string.settings_clear_cache)) }
                        }
                    }
                },
            )
        }
        item { SectionLabel(stringResource(R.string.settings_section_account)) }
        item {
            SegmentedListItem(
                onClick = signOut,
                shapes = ListItemDefaults.segmentedShapes(index = 0, count = 1),
                colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.errorContainer),
                leadingContent = {
                    Box(
                        Modifier.size(36.dp).clip(CircleShape)
                            .background(MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            CirrusIcons.Logout, null,
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                },
                content = {
                    Text(stringResource(R.string.settings_signout), color = MaterialTheme.colorScheme.onErrorContainer)
                },
                supportingContent = {
                    Text(
                        stringResource(R.string.settings_signout_support),
                        color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.8f),
                    )
                },
                trailingContent = {
                    Icon(
                        CirrusIcons.ChevronRight, null,
                        tint = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.size(20.dp),
                    )
                },
            )
        }
    }
    if (appearanceOpen) {
        ChoiceSheet(
            title = stringResource(R.string.settings_appearance),
            options = ThemeMode.entries.map { themeModeLabel(it) },
            selected = ThemeMode.entries.indexOf(themeMode),
            onSelect = { onThemeModeChange(ThemeMode.entries[it]) },
            onClose = { appearanceOpen = false },
        )
    }
    if (languageOpen) {
        ChoiceSheet(
            title = stringResource(R.string.settings_language),
            options = AppLanguage.entries.map { languageLabel(it) },
            selected = AppLanguage.entries.indexOf(language),
            onSelect = { onLanguageChange(AppLanguage.entries[it]) },
            onClose = { languageOpen = false },
        )
    }
}

@Composable
private fun SettingEntry(
    icon: ImageVector,
    title: String,
    value: String,
    index: Int,
    count: Int,
    onClick: () -> Unit,
) {
    SegmentedListItem(
        onClick = onClick,
        shapes = ListItemDefaults.segmentedShapes(index, count),
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        leadingContent = { SettingIcon(icon) },
        content = { Text(title) },
        supportingContent = {
            Text(value, color = MaterialTheme.colorScheme.onSurfaceVariant)
        },
        trailingContent = {
            Icon(
                CirrusIcons.ChevronRight, null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp),
            )
        },
    )
}

@Composable
private fun SettingIcon(icon: ImageVector) {
    Box(
        Modifier.size(36.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.size(20.dp))
    }
}

@Composable
private fun ChoiceSheet(
    title: String,
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    onClose: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onClose, sheetState = sheetState) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleLargeEmphasized)
            Column(
                Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
            ) {
                options.forEachIndexed { index, label ->
                    val checked = index == selected
                    SegmentedListItem(
                        selected = checked,
                        onClick = { onSelect(index); onClose() },
                        shapes = ListItemDefaults.segmentedShapes(index, options.size),
                        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
                        leadingContent = { RadioButton(selected = checked, onClick = null) },
                        content = { Text(label) },
                    )
                }
            }
        }
    }
}

@Composable
private fun AccountAboutPage(onBack: () -> Unit) {
    DetailPage(title = stringResource(R.string.account_section_about), onBack = onBack) {
        item { AppDescriptionCard() }
        item { GitHubCard() }
        item { DeveloperCard() }
    }
}

@Composable
private fun EntriesCard(onOpenSettings: () -> Unit, onOpenAbout: () -> Unit) {
    val colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)
    val chevron = @Composable {
        Icon(
            Icons.AutoMirrored.Rounded.KeyboardArrowRight,
            null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    Column(
        Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
    ) {
        SegmentedListItem(
            onClick = onOpenSettings,
            shapes = ListItemDefaults.segmentedShapes(index = 0, count = 2),
            colors = colors,
            leadingContent = { Icon(Icons.Rounded.Settings, null) },
            content = { Text(stringResource(R.string.account_section_settings)) },
            supportingContent = { Text(stringResource(R.string.account_settings_summary)) },
            trailingContent = chevron,
        )
        SegmentedListItem(
            onClick = onOpenAbout,
            shapes = ListItemDefaults.segmentedShapes(index = 1, count = 2),
            colors = colors,
            leadingContent = { Icon(Icons.Rounded.Info, null) },
            content = { Text(stringResource(R.string.account_section_about)) },
            supportingContent = { Text(stringResource(R.string.account_about_summary)) },
            trailingContent = chevron,
        )
    }
}

@Composable
private fun AccountStorageCard(
    profile: AccountProfile?,
    avatarBytes: ByteArray?,
    storage: StorageUsage?,
    loading: Boolean,
    updatedAt: Long,
    onRefresh: () -> Unit,
) {
    val title = profile?.fullName?.takeIf(String::isNotBlank)
        ?: profile?.appleId
        ?: profile?.login
        ?: stringResource(R.string.account_unknown)
    val email = profile?.appleId
    val login = profile?.login
    val initials = remember(title, email, login) { initialsFor(title, email ?: login) }
    val scheme = MaterialTheme.colorScheme
    val avatars = listOf(
        scheme.primaryContainer to scheme.onPrimaryContainer,
        scheme.secondaryContainer to scheme.onSecondaryContainer,
        scheme.tertiaryContainer to scheme.onTertiaryContainer,
    )
    val avatarStyle = avatars[Math.floorMod(initials.hashCode(), avatars.size)]
    val photo = remember(avatarBytes) {
        avatarBytes?.let { bytes ->
            runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap() }.getOrNull()
        }
    }
    val phase = when {
        storage != null -> StoragePhase.READY
        loading -> StoragePhase.LOADING
        else -> StoragePhase.UNAVAILABLE
    }

    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            Modifier.padding(20.dp).animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec()),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(72.dp).clip(MaterialShapes.Clover4Leaf.toShape())
                        .background(avatarStyle.first),
                    contentAlignment = Alignment.Center,
                ) {
                    if (photo != null) {
                        Image(
                            photo,
                            contentDescription = stringResource(R.string.account_photo_description),
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop,
                        )
                    } else {
                        Text(
                            initials,
                            style = MaterialTheme.typography.headlineSmallEmphasized,
                            color = avatarStyle.second,
                            maxLines = 1,
                        )
                    }
                }
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        title,
                        style = MaterialTheme.typography.headlineSmallEmphasized,
                        maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    email?.takeIf { it != title }?.let {
                        Text(
                            it,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                    login?.takeIf { it != title && !it.equals(email, ignoreCase = true) }?.let {
                        Text(
                            stringResource(R.string.account_login_value, it),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            HorizontalDivider()
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.storage_title),
                        style = MaterialTheme.typography.titleMediumEmphasized,
                        modifier = Modifier.weight(1f),
                    )
                    if (storage?.paidQuota == true) {
                        Badge(
                            label = stringResource(R.string.storage_paid_plan),
                            container = MaterialTheme.colorScheme.primaryContainer,
                            content = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Spacer(Modifier.width(4.dp))
                    }
                    IconButton(onClick = onRefresh, enabled = !loading) {
                        Icon(Icons.Rounded.Refresh, stringResource(R.string.cd_refresh_storage))
                    }
                }
                val effects = MaterialTheme.motionScheme
                AnimatedContent(
                    targetState = phase,
                    transitionSpec = { fadeIn(effects.defaultEffectsSpec()) togetherWith fadeOut(effects.fastEffectsSpec()) },
                    label = "storagePhase",
                ) { current ->
                    when (current) {
                        StoragePhase.READY -> storage?.let { StorageDetails(it, updatedAt) }
                        StoragePhase.LOADING -> Row(verticalAlignment = Alignment.CenterVertically) {
                            LoadingIndicator(Modifier.size(22.dp))
                            Spacer(Modifier.width(12.dp))
                            Text(
                                stringResource(R.string.storage_loading),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        StoragePhase.UNAVAILABLE -> Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                stringResource(R.string.storage_unavailable),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f),
                            )
                            TextButton(onClick = onRefresh) { Text(stringResource(R.string.action_retry)) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Badge(label: String, container: Color, content: Color) {
    Surface(shape = CircleShape, color = container) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = content,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
        )
    }
}

private enum class StoragePhase { READY, LOADING, UNAVAILABLE }

/** Quota labels follow Apple's binary units: 200 GiB is sold and displayed as 200 GB. */
private fun planSize(bytes: Long): String {
    val gib = bytes / 1024.0 / 1024.0 / 1024.0
    return if (gib >= 1024) {
        val tib = gib / 1024
        if (tib % 1.0 == 0.0) "${tib.toLong()} TB" else String.format(java.util.Locale.getDefault(), "%.1f TB", tib)
    } else {
        String.format(java.util.Locale.getDefault(), "%.0f GB", gib)
    }
}

/** Sizes that belong to a binary plan label (free/over quota) should read like the plan itself.
 *  Small values stay decimal so they reconcile with the category rows. */
private fun quotaSize(context: Context, bytes: Long): String =
    if (bytes >= 100L * 1024 * 1024 * 1024) planSize(bytes) else Formatter.formatShortFileSize(context, bytes)

@Composable
private fun StorageDetails(usage: StorageUsage, updatedAt: Long) {
    val context = LocalContext.current
    val usedText = Formatter.formatShortFileSize(context, usage.used)
    // iCloud plan labels are binary (200 GB = 200 GiB); the system formatter is decimal and
    // would print the same quota as 215 GB.
    val totalText = planSize(usage.total)
    val personal = storagePersonalBreakdown(usage)
    val familyBytes = usage.familyBytes ?: usage.familyMembers.sumOf { it.bytes }.takeIf { it > 0 }
    val familyColor = parseDisplayColor(usage.familyColor) ?: Color(0xFFFF6482)
    val otherLabel = stringResource(R.string.storage_other)
    var showAll by remember { mutableStateOf(false) }
    var familyOpen by remember { mutableStateOf(false) }

    // The three largest categories explain the bar; everything else folds into Other so the card
    // stays a glance rather than a spreadsheet.
    val collapsedCount = 3
    val visible = if (showAll) personal else personal.take(collapsedCount)
    val residual = (usage.used - personal.sumOf { it.bytes } - (familyBytes ?: 0L)).coerceAtLeast(0)
    val hidden = if (showAll) 0L else personal.drop(visible.size).sumOf { it.bytes }
    val other = hidden + residual
    val canExpand = personal.size > collapsedCount
    val free = (usage.total - usage.used).coerceAtLeast(0)

    val familyItem = familyBytes?.takeIf { it > 0 }?.let {
        StorageLegendItem(
            label = stringResource(R.string.storage_family),
            bytes = it,
            color = familyColor,
            icon = CirrusIcons.Shared,
            family = true,
        )
    }
    val otherItem = if (other > 0) {
        StorageLegendItem(otherLabel, other, MaterialTheme.colorScheme.outline, CirrusIcons.MoreHoriz)
    } else null
    val freeItem = if (free > 0) {
        StorageLegendItem(
            label = stringResource(R.string.storage_free_label),
            bytes = free,
            color = MaterialTheme.colorScheme.outline,
            icon = CirrusIcons.Cloud,
            planScale = true,
        )
    } else null
    // The bar and the rows share one order, so every colour on the bar has a row below it.
    val rows = buildList {
        addAll(visible)
        familyItem?.let(::add)
        otherItem?.let(::add)
        freeItem?.let(::add)
    }
    val barItems = buildList {
        addAll(visible)
        familyItem?.let(::add)
        otherItem?.let(::add)
    }
    val overBy = usage.used - usage.total

    // Called from AnimatedContent, whose scope is a Box: without this Column every child would
    // stack at the same origin and the headline, bar and legend would overlap.
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                percentText(usage.used, usage.total),
                style = MaterialTheme.typography.headlineLargeEmphasized,
                color = MaterialTheme.colorScheme.primary,
            )
            Text(
                stringResource(R.string.storage_used_total, usedText, totalText),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        StorageBar(barItems, usage.used, usage.total, usedText, totalText)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            if (overBy > 0) {
                Text(
                    stringResource(R.string.storage_over_by, quotaSize(context, overBy)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
            Text(
                updatedLabel(updatedAt),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (usage.overQuota || usage.almostFull) {
            Surface(
                shape = MaterialTheme.shapes.large,
                color = if (usage.overQuota) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.tertiaryContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.Warning, null, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Text(
                        stringResource(if (usage.overQuota) R.string.storage_over_quota else R.string.storage_almost_full),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            }
        }
        Column(
            Modifier.fillMaxWidth().animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec()),
            verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
        ) {
            rows.forEachIndexed { index, item ->
                StorageRow(
                    item = item,
                    total = usage.total,
                    index = index,
                    count = rows.size,
                    onFamilyClick = if (item.family) ({ familyOpen = true }) else null,
                )
            }
        }
        if (canExpand) {
            TextButton(onClick = { showAll = !showAll }, contentPadding = PaddingValues(horizontal = 0.dp)) {
                Text(
                    stringResource(
                        if (showAll) R.string.storage_show_less else R.string.storage_show_all,
                        personal.size,
                    ),
                )
            }
        }
    }

    if (familyOpen && familyItem != null) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(onDismissRequest = { familyOpen = false }, sheetState = sheetState) {
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(40.dp).clip(CircleShape).background(familyColor.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(CirrusIcons.Shared, null, tint = familyColor, modifier = Modifier.size(22.dp))
                    }
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(stringResource(R.string.storage_family), style = MaterialTheme.typography.titleLargeEmphasized)
                        Text(
                            stringResource(R.string.storage_family_shared, totalText),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                for (member in usage.familyMembers) FamilyMemberRow(member)
            }
        }
    }
}

@Composable
private fun StorageBar(
    items: List<StorageLegendItem>,
    used: Long,
    total: Long,
    usedText: String,
    totalText: String,
) {
    val track = MaterialTheme.colorScheme.surfaceContainerHighest
    val description = stringResource(R.string.storage_used_total, usedText, totalText)
    val target = if (total > 0) (used.toFloat() / total).coerceIn(0f, 1f) else 0f
    val reveal = remember { Animatable(0f) }
    LaunchedEffect(target) { reveal.animateTo(target, tween(650, easing = FastOutSlowInEasing)) }
    Canvas(
        Modifier.fillMaxWidth().height(18.dp).semantics { stateDescription = description },
    ) {
        val radius = size.height / 2f
        drawRoundRect(color = track, cornerRadius = CornerRadius(radius))
        if (used <= 0 || items.isEmpty()) return@Canvas
        val scale = if (total > 0) total.toFloat() else used.toFloat()
        var x = 0f
        val gap = 2.dp.toPx()
        clipRect(right = size.width * reveal.value) {
            for ((index, item) in items.withIndex()) {
                val end = (x + size.width * (item.bytes.toFloat() / scale)).coerceIn(x, size.width)
                val width = (end - x - if (index < items.lastIndex) gap else 0f).coerceAtLeast(0f)
                if (width > 0f) {
                    drawRoundRect(
                        color = item.color,
                        topLeft = Offset(x, 0f),
                        size = Size(width, size.height),
                        cornerRadius = CornerRadius(radius),
                    )
                }
                x = end
                if (x >= size.width) break
            }
        }
    }
}

@Composable
private fun StorageRow(
    item: StorageLegendItem,
    total: Long,
    index: Int,
    count: Int,
    onFamilyClick: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val numeric = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum")
    val colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)
    val leading: @Composable () -> Unit = {
        Box(
            Modifier.size(36.dp).clip(CircleShape).background(item.color.copy(alpha = 0.18f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(item.icon, null, tint = item.color, modifier = Modifier.size(20.dp))
        }
    }
    val headline: @Composable () -> Unit = {
        Text(
            item.label,
            style = MaterialTheme.typography.bodyLarge,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
        )
    }
    val supporting: @Composable () -> Unit = {
        Text(
            percentText(item.bytes, total),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    val sizeText = if (item.planScale) {
        quotaSize(context, item.bytes)
    } else {
        Formatter.formatShortFileSize(context, item.bytes)
    }
    val trailing: @Composable () -> Unit = {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(sizeText, style = numeric)
            if (onFamilyClick != null) {
                Icon(
                    CirrusIcons.ChevronRight,
                    null,
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
    val shapes = ListItemDefaults.segmentedShapes(index, count)
    if (onFamilyClick != null) {
        SegmentedListItem(
            onClick = onFamilyClick,
            shapes = shapes,
            colors = colors,
            leadingContent = leading,
            content = headline,
            supportingContent = supporting,
            trailingContent = trailing,
        )
    } else {
        SegmentedListItem(
            shapes = shapes,
            colors = colors,
            leadingContent = leading,
            content = headline,
            supportingContent = supporting,
            trailingContent = trailing,
        )
    }
}

@Composable
private fun FamilyMemberRow(member: FamilyMember) {
    val context = LocalContext.current
    val numeric = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum")
    Row(
        Modifier.fillMaxWidth().padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(24.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                initialsFor(member.name, null),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                maxLines = 1,
            )
        }
        Spacer(Modifier.width(10.dp))
        Text(
            member.name.ifBlank { stringResource(R.string.storage_family_member) },
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            Formatter.formatShortFileSize(context, member.bytes),
            style = numeric,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.End,
            modifier = Modifier.widthIn(min = 76.dp),
        )
    }
}

private data class StorageLegendItem(
    val label: String,
    val bytes: Long,
    val color: Color,
    val icon: ImageVector,
    val family: Boolean = false,
    /** Free space is measured against the binary plan label, so it must not use decimal units. */
    val planScale: Boolean = false,
)

private val storageFallbackColors = listOf(
    Color(0xFF4C8DFF), Color(0xFF00B3A4), Color(0xFF9B6DFF),
    Color(0xFF34C759), Color(0xFFFF9F0A), Color(0xFFFF6482),
)

/** Fixed per-category colours keep the bar stable when Apple reorders or adds categories. */
private val storageSemanticColors = mapOf(
    "docs" to Color(0xFF4C8DFF),
    "documents" to Color(0xFF4C8DFF),
    "photos" to Color(0xFF00B3A4),
    "messages" to Color(0xFF9B6DFF),
    "mail" to Color(0xFF34C759),
    "backup" to Color(0xFFFF9F0A),
    "backups" to Color(0xFFFF9F0A),
)

@Composable
private fun storagePersonalBreakdown(usage: StorageUsage): List<StorageLegendItem> =
    usage.categories.sortedByDescending { it.bytes }.map { category ->
        val key = category.key.lowercase()
        val color = storageSemanticColors[key]
            ?: parseDisplayColor(category.color)
            ?: storageFallbackColors[Math.floorMod(key.hashCode(), storageFallbackColors.size)]
        StorageLegendItem(categoryLabel(category), category.bytes, color, categoryIcon(key))
    }

private fun categoryIcon(key: String): ImageVector = when (key) {
    "photos" -> CirrusIcons.Image
    "mail" -> CirrusIcons.Mail
    "backup", "backups" -> CirrusIcons.Cloud
    "messages" -> CirrusIcons.Message
    "docs", "documents" -> CirrusIcons.File
    else -> CirrusIcons.Folder
}

@Composable
private fun categoryLabel(category: StorageCategory): String = when (category.key) {
    "photos" -> stringResource(R.string.storage_media_photos)
    "mail" -> stringResource(R.string.storage_media_mail)
    "backup" -> stringResource(R.string.storage_media_backup)
    "messages" -> stringResource(R.string.storage_media_messages)
    "docs" -> stringResource(R.string.storage_media_docs)
    else -> category.label.ifBlank { category.key }
}

@Composable
private fun percentText(bytes: Long, total: Long): String {
    if (total <= 0) return "—"
    val percent = bytes * 100.0 / total
    return when {
        percent <= 0.0 -> "0%"
        percent < 1.0 -> stringResource(R.string.storage_less_than_one)
        else -> "${percent.roundToInt()}%"
    }
}

@Composable
private fun updatedLabel(at: Long): String =
    if (at <= 0L) {
        stringResource(R.string.storage_never_updated)
    } else {
        stringResource(
            R.string.storage_updated,
            DateUtils.getRelativeTimeSpanString(
                at,
                System.currentTimeMillis(),
                DateUtils.MINUTE_IN_MILLIS,
                DateUtils.FORMAT_ABBREV_RELATIVE,
            ),
        )
    }

@Composable
private fun AppDescriptionCard() {
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BrandMark(64)
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        stringResource(R.string.about_title),
                        style = MaterialTheme.typography.titleLarge,
                        maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        stringResource(R.string.about_open_source),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Text(
                stringResource(R.string.about_description),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun GitHubCard() {
    val uriHandler = LocalUriHandler.current
    val sourceUrl = stringResource(R.string.about_source_url)
    Surface(
        onClick = { uriHandler.openUri(sourceUrl) },
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    stringResource(R.string.about_github),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    stringResource(R.string.about_source_label),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1, overflow = TextOverflow.Ellipsis,
                )
            }
            Icon(
                Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun DeveloperCard() {
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.fillMaxWidth().padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(
                painter = painterResource(R.drawable.dev_avatar),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.size(40.dp).clip(CircleShape),
            )
            Spacer(Modifier.width(14.dp))
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    stringResource(R.string.about_developer),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.about_developer_name),
                        style = MaterialTheme.typography.titleMediumEmphasized,
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        stringResource(R.string.about_developer_handle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 4.dp),
    )
}

@Composable
private fun themeModeLabel(mode: ThemeMode): String = stringResource(
    when (mode) {
        ThemeMode.SYSTEM -> R.string.appearance_system
        ThemeMode.LIGHT -> R.string.appearance_light
        ThemeMode.DARK -> R.string.appearance_dark
    },
)

@Composable
private fun languageLabel(language: AppLanguage): String = stringResource(
    when (language) {
        AppLanguage.SYSTEM -> R.string.language_system
        AppLanguage.ZH -> R.string.language_zh
        AppLanguage.EN -> R.string.language_en
    },
)

private fun initialsFor(name: String?, email: String?): String {
    val source = name?.trim()?.takeIf(String::isNotEmpty)
        ?: email?.substringBefore('@')?.trim()?.takeIf(String::isNotEmpty)
        ?: "?"
    val parts = source.split(Regex("[\\s._-]+")).filter(String::isNotBlank)
    val raw = if (parts.size >= 2) "${parts[0].first()}${parts[1].first()}" else source.take(2)
    return raw.uppercase()
}

private fun parseDisplayColor(raw: String?): Color? {
    val value = raw?.trim()?.takeIf { it.isNotEmpty() && it != "null" } ?: return null
    if (value.startsWith("#")) {
        return runCatching { Color(android.graphics.Color.parseColor(value)) }.getOrNull()
    }
    if (!value.startsWith("rgb", ignoreCase = true)) return null
    val parts = value.substringAfter('(', "").substringBefore(')')
        .trim().split(Regex("[\\s,]+")).mapNotNull { it.toFloatOrNull() }
    if (parts.size < 3) return null
    val alpha = parts.getOrNull(3)?.let { if (it <= 1f) it * 255f else it } ?: 255f
    return Color(
        parts[0].coerceIn(0f, 255f).roundToInt(),
        parts[1].coerceIn(0f, 255f).roundToInt(),
        parts[2].coerceIn(0f, 255f).roundToInt(),
        alpha.coerceIn(0f, 255f).roundToInt(),
    )
}
