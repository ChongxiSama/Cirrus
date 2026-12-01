@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
)

package us.chongxi.cirrus.ui

import android.content.Context
import android.graphics.BitmapFactory
import android.text.format.DateUtils
import android.text.format.Formatter
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.toShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import us.chongxi.cirrus.R
import us.chongxi.cirrus.api.AccountProfile
import us.chongxi.cirrus.api.StorageCategory
import us.chongxi.cirrus.api.StorageUsage
import kotlin.math.roundToInt

@Composable
internal fun AccountStorageCard(
    profile: AccountProfile?,
    avatarBytes: ByteArray?,
    storage: StorageUsage?,
    loading: Boolean,
    updatedAt: Long,
    onOpenFamily: () -> Unit,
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
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    email?.takeIf { it != title }?.let {
                        Text(
                            it,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    login?.takeIf { it != title && !it.equals(email, ignoreCase = true) }?.let {
                        Text(
                            stringResource(R.string.account_login_value, it),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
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
                        StoragePhase.READY -> storage?.let { StorageDetails(it, updatedAt, onOpenFamily = onOpenFamily) }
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

private enum class StoragePhase { READY, LOADING, UNAVAILABLE }

internal fun planSize(bytes: Long): String {
    val gib = bytes / 1024.0 / 1024.0 / 1024.0
    return if (gib >= 1024) {
        val tib = gib / 1024
        if (tib % 1.0 == 0.0) "${tib.toLong()} TB" else String.format(java.util.Locale.getDefault(), "%.1f TB", tib)
    } else {
        String.format(java.util.Locale.getDefault(), "%.0f GB", gib)
    }
}

private fun quotaSize(context: Context, bytes: Long): String =
    if (bytes >= 100L * 1024 * 1024 * 1024) planSize(bytes) else Formatter.formatShortFileSize(context, bytes)

@Composable
private fun StorageDetails(usage: StorageUsage, updatedAt: Long, onOpenFamily: () -> Unit) {
    val context = LocalContext.current
    val usedText = Formatter.formatShortFileSize(context, usage.used)
    val totalText = planSize(usage.total)
    val personal = storagePersonalBreakdown(usage)
    val familyBytes = usage.familyBytes ?: usage.familyMembers.sumOf { it.bytes }.takeIf { it > 0 }
    val familyColor = parseDisplayColor(usage.familyColor) ?: Color(0xFFFF6482)
    val otherLabel = stringResource(R.string.storage_other)
    var showAll by remember { mutableStateOf(false) }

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
    val usedSorted = buildList {
        addAll(visible)
        familyItem?.let(::add)
    }.sortedByDescending { it.bytes }
    val barItems = buildList {
        addAll(usedSorted)
        otherItem?.let(::add)
    }
    val rows = buildList {
        addAll(barItems)
        freeItem?.let(::add)
    }
    val overBy = usage.used - usage.total
    val numericLarge = MaterialTheme.typography.headlineLargeEmphasized.copy(fontFeatureSettings = "tnum")

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    usedText,
                    style = numericLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.alignByBaseline(),
                )
                Text(
                    "/ $totalText",
                    style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.alignByBaseline(),
                )
            }
            Surface(
                shape = CircleShape,
                color = if (usage.overQuota) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer,
                contentColor = if (usage.overQuota) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimaryContainer,
            ) {
                Text(
                    percentText(usage.used, usage.total),
                    style = MaterialTheme.typography.labelLarge.copy(fontFeatureSettings = "tnum"),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }
        StorageBar(barItems, usage.used, usage.total, usedText, totalText)
        Text(
            updatedLabel(updatedAt),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (overBy > 0) {
            Text(
                stringResource(R.string.storage_over_by, quotaSize(context, overBy)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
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
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceContainer,
            modifier = Modifier.fillMaxWidth().animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec()),
        ) {
            Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                rows.forEachIndexed { index, item ->
                    CompactStorageRow(
                        item = item,
                        total = usage.total,
                        onFamilyClick = if (item.family) onOpenFamily else null,
                    )
                    if (index < rows.lastIndex) {
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 14.dp),
                            color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                        )
                    }
                }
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
    val motion = MaterialTheme.motionScheme.slowSpatialSpec<Float>()
    LaunchedEffect(target) { reveal.animateTo(target, motion) }
    Canvas(
        Modifier.fillMaxWidth()
            .height(24.dp)
            .clip(RoundedCornerShape(12.dp))
            .semantics { stateDescription = description },
    ) {
        drawRect(color = track)
        if (used <= 0 || items.isEmpty()) return@Canvas
        val scale = if (total > 0) total.toFloat() else used.toFloat()
        var x = 0f
        val gap = 3.dp.toPx()
        val segRadius = CornerRadius(4.dp.toPx())
        clipRect(right = size.width * reveal.value) {
            for ((index, item) in items.withIndex()) {
                val end = (x + size.width * (item.bytes.toFloat() / scale)).coerceIn(x, size.width)
                val width = (end - x - if (index < items.lastIndex) gap else 0f).coerceAtLeast(0f)
                if (width > 0f) {
                    drawRoundRect(
                        color = item.color,
                        topLeft = Offset(x, 0f),
                        size = Size(width, size.height),
                        cornerRadius = segRadius,
                    )
                }
                x = end
                if (x >= size.width) break
            }
        }
    }
}

@Composable
private fun CompactStorageRow(
    item: StorageLegendItem,
    total: Long,
    onFamilyClick: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val sizeText = if (item.planScale) quotaSize(context, item.bytes) else Formatter.formatShortFileSize(context, item.bytes)
    val numeric = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum")
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .let { if (onFamilyClick != null) it.clickable(onClick = onFamilyClick) else it }
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(item.color))
        Text(
            item.label,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            percentText(item.bytes, total),
            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.End,
            maxLines = 1,
            modifier = Modifier.width(48.dp),
        )
        Text(
            sizeText,
            style = numeric,
            textAlign = TextAlign.End,
            maxLines = 1,
            modifier = Modifier.width(76.dp),
        )
        Box(Modifier.size(16.dp), contentAlignment = Alignment.Center) {
            if (onFamilyClick != null) {
                Icon(
                    CirrusIcons.ChevronRight,
                    null,
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

private data class StorageLegendItem(
    val label: String,
    val bytes: Long,
    val color: Color,
    val icon: ImageVector,
    val family: Boolean = false,
    val planScale: Boolean = false,
)

private val storageFallbackColors = listOf(
    Color(0xFF4C8DFF), Color(0xFF00B3A4), Color(0xFF9B6DFF),
    Color(0xFF34C759), Color(0xFFFF9F0A), Color(0xFFFF6482),
)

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

internal fun initialsFor(name: String?, email: String?): String {
    val source = name?.trim()?.takeIf(String::isNotEmpty)
        ?: email?.substringBefore('@')?.trim()?.takeIf(String::isNotEmpty)
        ?: "?"
    val parts = source.split(Regex("[\\s._-]+")).filter(String::isNotBlank)
    val raw = if (parts.size >= 2) "${parts[0].first()}${parts[1].first()}" else source.take(2)
    return raw.uppercase()
}

internal fun parseDisplayColor(raw: String?): Color? {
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
