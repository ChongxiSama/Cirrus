@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
)

package us.chongxi.cirrus.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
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
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import us.chongxi.cirrus.R
import us.chongxi.cirrus.api.FamilyInfo
import us.chongxi.cirrus.api.FamilyMemberProfile
import us.chongxi.cirrus.api.IcloudPlanInfo
import us.chongxi.cirrus.ui.theme.AppLanguage
import us.chongxi.cirrus.ui.theme.ThemeMode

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
        model.refreshFamily()
        model.refreshIcloudPlan()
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
                onOpenDevices = { pageName = AccountPage.DEVICES.name },
                onOpenRecovery = { pageName = AccountPage.RECOVERY.name },
            )
            AccountPage.DEVICES -> DevicesPage(model) { pageName = AccountPage.MAIN.name }
            AccountPage.RECOVERY -> RecoveryPage(model) { pageName = AccountPage.MAIN.name }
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

private enum class AccountPage { MAIN, SETTINGS, ABOUT, DEVICES, RECOVERY }

@Composable
private fun AccountMain(
    state: CirrusState,
    model: CirrusViewModel,
    onOpenSettings: () -> Unit,
    onOpenAbout: () -> Unit,
    onOpenDevices: () -> Unit,
    onOpenRecovery: () -> Unit,
) {
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    var familySheetOpen by remember { mutableStateOf(false) }
    var planSheetOpen by remember { mutableStateOf(false) }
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
                isRefreshing = state.storageLoading || state.familyLoading || state.planLoading,
                onRefresh = {
                    model.refreshStorage(force = true)
                    model.refreshAvatar(force = true)
                    model.refreshFamily(force = true)
                    model.refreshIcloudPlan(force = true)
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
                            onOpenFamily = { familySheetOpen = true },
                            onRefresh = { model.refreshStorage(force = true) },
                        )
                    }
                    item { SectionLabel(stringResource(R.string.account_section_icloud)) }
                    item {
                        IcloudServicesGroup(
                            family = state.family,
                            plan = state.icloudPlan,
                            onOpenFamily = { familySheetOpen = true },
                            onOpenPlan = { planSheetOpen = true },
                            onOpenDevices = onOpenDevices,
                            onOpenRecovery = onOpenRecovery,
                        )
                    }
                    item { SectionLabel(stringResource(R.string.account_section_app)) }
                    item {
                        AppEntriesGroup(
                            onOpenSettings = onOpenSettings,
                            onOpenAbout = onOpenAbout,
                        )
                    }
                }
            }
        }
    }
    if (familySheetOpen) {
        FamilyMembersSheet(
            storage = state.storage,
            family = state.family,
            onClose = { familySheetOpen = false },
        )
    }
    if (planSheetOpen) {
        state.icloudPlan?.let { plan ->
            IcloudPlusSheet(plan = plan, onClose = { planSheetOpen = false })
        }
    }
}

private data class AccountEntryItem(
    val icon: ImageVector,
    val title: String,
    val summary: String,
    val onClick: () -> Unit,
    val trailing: (@Composable () -> Unit)? = null,
)

@Composable
private fun IcloudServicesGroup(
    family: FamilyInfo?,
    plan: IcloudPlanInfo?,
    onOpenFamily: () -> Unit,
    onOpenPlan: () -> Unit,
    onOpenDevices: () -> Unit,
    onOpenRecovery: () -> Unit,
) {
    val activeFamily = family?.takeIf { it.isMember && it.members.isNotEmpty() }
    val activePlan = plan?.takeIf {
        it.features.isNotEmpty() || it.price != null || planSourceLabel(it.source) != null
    }

    val familySummary = activeFamily?.let { info ->
        val countText = stringResource(R.string.family_member_count, info.members.size)
        if (info.pendingInvitations > 0) {
            "$countText · ${stringResource(R.string.family_pending_invites, info.pendingInvitations)}"
        } else {
            countText
        }
    }

    val planSummary = activePlan?.let { info ->
        val source = planSourceLabel(info.source)
        val price = info.price?.let { raw ->
            when (info.renewalPeriod) {
                "MONTHLY" -> stringResource(R.string.price_monthly, raw)
                "YEARLY" -> stringResource(R.string.price_yearly, raw)
                else -> raw
            }
        }
        val activeCount = info.features.distinctBy { it.key }.count { it.canUse }
        val parts = listOfNotNull(source, price)
        when {
            parts.isNotEmpty() -> parts.joinToString(" · ")
            activeCount > 0 -> stringResource(R.string.icloud_plus_active_count, activeCount)
            else -> stringResource(R.string.icloud_plus_summary_default)
        }
    }

    val items = buildList {
        if (activeFamily != null && familySummary != null) {
            add(
                AccountEntryItem(
                    icon = CirrusIcons.Shared,
                    title = stringResource(R.string.family_card_title),
                    summary = familySummary,
                    onClick = onOpenFamily,
                    trailing = {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            FamilyAvatarStack(activeFamily.members)
                            EntryChevron()
                        }
                    },
                ),
            )
        }
        if (activePlan != null && planSummary != null) {
            add(
                AccountEntryItem(
                    icon = Icons.Rounded.Star,
                    title = stringResource(R.string.icloud_plus_title),
                    summary = planSummary,
                    onClick = onOpenPlan,
                ),
            )
        }
        add(
            AccountEntryItem(
                icon = CirrusIcons.Cloud,
                title = stringResource(R.string.account_devices),
                summary = stringResource(R.string.account_devices_summary),
                onClick = onOpenDevices,
            ),
        )
        add(
            AccountEntryItem(
                icon = CirrusIcons.Recent,
                title = stringResource(R.string.account_recovery),
                summary = stringResource(R.string.account_recovery_summary),
                onClick = onOpenRecovery,
            ),
        )
    }

    SegmentedEntryColumn(items)
}

@Composable
private fun AppEntriesGroup(onOpenSettings: () -> Unit, onOpenAbout: () -> Unit) {
    SegmentedEntryColumn(
        listOf(
            AccountEntryItem(
                icon = Icons.Rounded.Settings,
                title = stringResource(R.string.account_section_settings),
                summary = stringResource(R.string.account_settings_summary),
                onClick = onOpenSettings,
            ),
            AccountEntryItem(
                icon = Icons.Rounded.Info,
                title = stringResource(R.string.account_section_about),
                summary = stringResource(R.string.account_about_summary),
                onClick = onOpenAbout,
            ),
        ),
    )
}

@Composable
private fun SegmentedEntryColumn(items: List<AccountEntryItem>) {
    val colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)
    Column(
        Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
    ) {
        items.forEachIndexed { index, item ->
            SegmentedListItem(
                onClick = item.onClick,
                shapes = ListItemDefaults.segmentedShapes(index, items.size),
                colors = colors,
                leadingContent = { SettingIcon(item.icon) },
                content = {
                    Text(item.title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                },
                supportingContent = {
                    Text(
                        item.summary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
                trailingContent = item.trailing ?: { EntryChevron() },
            )
        }
    }
}

@Composable
private fun FamilyAvatarStack(members: List<FamilyMemberProfile>) {
    val preview = members.take(3)
    val avatarSize = 24.dp
    val step = 16.dp
    val totalWidth = avatarSize + step * (preview.size - 1).coerceAtLeast(0)
    Box(Modifier.width(totalWidth), contentAlignment = Alignment.CenterStart) {
        preview.forEachIndexed { index, member ->
            Box(
                Modifier
                    .offset(x = step * index)
                    .size(avatarSize)
                    .clip(CircleShape)
                    .border(1.5.dp, MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape),
            ) {
                MemberAvatar(name = member.name, photoBytes = member.photoBytes, size = avatarSize)
            }
        }
    }
}

@Composable
private fun EntryChevron() {
    Icon(
        Icons.AutoMirrored.Rounded.KeyboardArrowRight,
        null,
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
internal fun DetailPage(
    title: String,
    onBack: () -> Unit,
    actions: @Composable RowScope.() -> Unit = {},
    content: LazyListScope.() -> Unit,
) {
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
                actions = actions,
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
internal fun SettingIcon(icon: ImageVector) {
    Box(
        Modifier.size(36.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.onSecondaryContainer, modifier = Modifier.size(20.dp))
    }
}

@Composable
internal fun SectionLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 4.dp),
    )
}
