@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
)

package us.chongxi.cirrus.ui

import android.graphics.BitmapFactory
import android.text.format.Formatter
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import us.chongxi.cirrus.R
import us.chongxi.cirrus.api.FamilyInfo
import us.chongxi.cirrus.api.IcloudPlanInfo
import us.chongxi.cirrus.api.StoragePlanSource
import us.chongxi.cirrus.api.StorageUsage
import us.chongxi.cirrus.api.SubscriptionFeature

@Composable
internal fun FamilyMembersSheet(
    storage: StorageUsage?,
    family: FamilyInfo?,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    val familyColor = storage?.familyColor?.let(::parseDisplayColor) ?: Color(0xFFFF6482)
    val totalText = storage?.let { planSize(it.total) }
    val storageMembers = storage?.familyMembers.orEmpty()
    val profileByDsid = family?.members.orEmpty().associateBy { it.dsid }
    val profileByName = family?.members.orEmpty().associateBy { it.name.lowercase() }

    data class MergedMember(
        val name: String,
        val subtitle: String?,
        val bytes: Long?,
        val photoBytes: ByteArray?,
    )

    val merged = remember(storageMembers, family) {
        if (storageMembers.isNotEmpty()) {
            val matchedProfiles = mutableSetOf<String>()
            val list = storageMembers.sortedByDescending { it.bytes }.map { sm ->
                val profile = sm.dsid?.let { profileByDsid[it] } ?: profileByName[sm.name.lowercase()]
                if (profile != null) matchedProfiles += profile.dsid
                val subtitle = when {
                    profile?.isOrganizer == true -> context.getString(R.string.family_organizer)
                    profile?.appleId != null && !profile.appleId.equals(sm.name, ignoreCase = true) -> profile.appleId
                    else -> null
                }
                MergedMember(sm.name, subtitle, sm.bytes, profile?.photoBytes)
            }
            val extra = family?.members.orEmpty().filter { it.dsid !in matchedProfiles }.map { p ->
                val subtitle = if (p.isOrganizer) context.getString(R.string.family_organizer) else p.appleId
                MergedMember(p.name, subtitle, null, p.photoBytes)
            }
            list + extra
        } else {
            family?.members.orEmpty().map { p ->
                val subtitle = if (p.isOrganizer) context.getString(R.string.family_organizer) else p.appleId
                MergedMember(p.name, subtitle, null, p.photoBytes)
            }
        }
    }

    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onClose, sheetState = sheetState) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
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
                    if (totalText != null) {
                        Text(
                            stringResource(R.string.storage_family_shared, totalText),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            Surface(
                shape = MaterialTheme.shapes.large,
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    merged.forEachIndexed { index, member ->
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            MemberAvatar(name = member.name, photoBytes = member.photoBytes, size = 36.dp)
                            Column(Modifier.weight(1f)) {
                                Text(
                                    member.name.ifBlank { stringResource(R.string.storage_family_member) },
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                member.subtitle?.let { sub ->
                                    Text(
                                        sub,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                            if (member.bytes != null) {
                                Text(
                                    Formatter.formatShortFileSize(context, member.bytes),
                                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.End,
                                    maxLines = 1,
                                    modifier = Modifier.width(76.dp),
                                )
                            }
                        }
                        if (index < merged.lastIndex) {
                            HorizontalDivider(
                                modifier = Modifier.padding(horizontal = 14.dp),
                                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun IcloudPlusSheet(plan: IcloudPlanInfo, onClose: () -> Unit) {
    val rows = remember(plan.features) {
        plan.features.distinctBy { it.key }
            .sortedWith(compareByDescending<SubscriptionFeature> { it.key == "cloud.storage" }.thenByDescending { it.canUse })
    }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(onDismissRequest = onClose, sheetState = sheetState) {
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.Star,
                        null,
                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(stringResource(R.string.icloud_plus_title), style = MaterialTheme.typography.titleLargeEmphasized)
                    plan.price?.let { price ->
                        val label = when (plan.renewalPeriod) {
                            "MONTHLY" -> stringResource(R.string.price_monthly, price)
                            "YEARLY" -> stringResource(R.string.price_yearly, price)
                            else -> price
                        }
                        Text(
                            label,
                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                planSourceLabel(plan.source)?.let { label ->
                    Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer) {
                        Text(
                            label,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        )
                    }
                }
            }
            if (rows.isNotEmpty()) {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        rows.forEachIndexed { index, feature ->
                            FeatureRow(feature)
                            if (index < rows.lastIndex) {
                                HorizontalDivider(
                                    modifier = Modifier.padding(horizontal = 14.dp),
                                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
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
private fun FeatureRow(feature: SubscriptionFeature) {
    val dotColor = if (feature.canUse) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
    val rightText = when {
        feature.limit != null && !feature.limitUnits.isNullOrBlank() -> "${feature.limit} ${feature.limitUnits}"
        feature.limit != null -> feature.limit.toString()
        feature.canUse -> stringResource(R.string.icloud_plus_enabled)
        else -> stringResource(R.string.icloud_plus_unavailable)
    }
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.size(8.dp).clip(CircleShape).background(dotColor))
        Text(
            featureLabel(feature.key),
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Text(
            rightText,
            style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
            color = if (feature.canUse) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.End,
            maxLines = 1,
            modifier = Modifier.widthIn(min = 64.dp),
        )
    }
}

@Composable
private fun featureLabel(key: String): String = when (key) {
    "cloud.storage" -> stringResource(R.string.feature_cloud_storage)
    "networking.privacy.subscriber", "icloud.private.relay", "private.relay" -> stringResource(R.string.feature_private_relay)
    "mail.hide-my-email.create", "hide.my.email" -> stringResource(R.string.feature_hide_my_email)
    "mail.custom-domains.transfer", "custom.email.domain" -> stringResource(R.string.feature_custom_email)
    "home.cameras", "homekit.cameras" -> stringResource(R.string.feature_homekit_video)
    "mail.custom-domains.purchase" -> stringResource(R.string.feature_domain_purchase)
    "networking.privacy.attestation" -> stringResource(R.string.feature_private_attestation)
    "apps.rsvp.create-event" -> stringResource(R.string.feature_invites)
    else -> key.replace('.', ' ').replaceFirstChar { it.uppercase() }
}

@Composable
internal fun planSourceLabel(source: StoragePlanSource?): String? = when (source) {
    StoragePlanSource.APPLE_ONE -> stringResource(R.string.plan_source_apple_one)
    StoragePlanSource.FAMILY_SHARED -> stringResource(R.string.plan_source_family)
    StoragePlanSource.PURCHASED -> stringResource(R.string.plan_source_purchased)
    StoragePlanSource.COMPED -> stringResource(R.string.plan_source_comped)
    StoragePlanSource.MANAGED -> stringResource(R.string.plan_source_managed)
    StoragePlanSource.UNKNOWN, null -> null
}

@Composable
internal fun MemberAvatar(name: String, photoBytes: ByteArray?, size: Dp) {
    val photo = remember(photoBytes) {
        photoBytes?.let { bytes ->
            runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap() }.getOrNull()
        }
    }
    Box(
        Modifier.size(size).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        if (photo != null) {
            Image(
                photo,
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
            )
        } else {
            Text(
                initialsFor(name, null),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
                maxLines = 1,
            )
        }
    }
}

@Composable
internal fun ChoiceSheet(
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
