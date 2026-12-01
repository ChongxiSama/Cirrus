@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
)

package us.chongxi.cirrus.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import us.chongxi.cirrus.R
import us.chongxi.cirrus.api.AccountArchive
import us.chongxi.cirrus.api.AccountDevice
import us.chongxi.cirrus.api.ArchiveListing
import us.chongxi.cirrus.api.ArchiveService
import java.text.DateFormat
import java.time.Instant
import java.util.Date

private fun displayDate(value: String): String = runCatching {
    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date.from(Instant.parse(value)))
}.getOrDefault(value)

@Composable
internal fun DevicesPage(model: CirrusViewModel, back: () -> Unit) {
    var revision by remember { mutableIntStateOf(0) }
    var devices by remember { mutableStateOf<List<AccountDevice>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }
    LaunchedEffect(revision) {
        loading = true
        error = null
        try {
            devices = model.accountDevices()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = model.messageFor(e)
        } finally {
            loading = false
        }
    }
    DetailPage(
        title = stringResource(R.string.account_devices),
        onBack = back,
        actions = {
            IconButton(onClick = { revision++ }, enabled = !loading) {
                Icon(Icons.Rounded.Refresh, stringResource(R.string.menu_refresh))
            }
        },
    ) {
        if (loading && devices == null) {
            item {
                Box(Modifier.fillMaxWidth().padding(vertical = 48.dp), contentAlignment = Alignment.Center) {
                    LoadingIndicator()
                }
            }
        }
        error?.let { message ->
            item {
                ErrorCard(message, onDismiss = { error = null }, onRetry = { revision++ })
            }
        }
        if (!loading && devices?.isEmpty() == true && error == null) {
            item {
                EmptyInfoCard(stringResource(R.string.no_devices))
            }
        }
        val list = devices.orEmpty()
        if (list.isNotEmpty()) {
            item {
                val itemColors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
                ) {
                    list.forEachIndexed { index, device ->
                        val meta = listOf(device.model, device.os).filter(String::isNotBlank).joinToString(" · ")
                        val backupText = if (device.backup.isBlank()) {
                            stringResource(R.string.no_backup)
                        } else {
                            stringResource(R.string.latest_backup, displayDate(device.backup))
                        }
                        SegmentedListItem(
                            shapes = ListItemDefaults.segmentedShapes(index, list.size),
                            colors = itemColors,
                            leadingContent = {
                                Box(
                                    Modifier.size(36.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.primaryContainer),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        CirrusIcons.Cloud,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            },
                            content = {
                                Text(device.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            },
                            supportingContent = {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    if (meta.isNotBlank()) {
                                        Text(meta, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    }
                                    Text(
                                        backupText,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun RecoveryPage(model: CirrusViewModel, back: () -> Unit) {
    var kind by rememberSaveable { mutableStateOf(ArchiveService.CONTACTS) }
    key(kind) { RecoveryServicePage(model, kind, { kind = it }, back) }
}

@Composable
private fun RecoveryServicePage(
    model: CirrusViewModel,
    kind: ArchiveService,
    select: (ArchiveService) -> Unit,
    back: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var listing by remember { mutableStateOf<ArchiveListing?>(null) }
    var revision by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var submitting by remember { mutableStateOf(false) }
    var submitted by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var selected by remember { mutableStateOf<AccountArchive?>(null) }
    val kindLabel = stringResource(if (kind == ArchiveService.CONTACTS) R.string.archive_contacts else R.string.archive_calendars)

    LaunchedEffect(revision) {
        try {
            do {
                error = null
                loading = true
                val current = model.accountArchives(kind)
                listing = current
                loading = false
                if (!current.busy) break
                delay(10_000)
            } while (true)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = model.messageFor(e)
        } finally {
            loading = false
        }
    }

    DetailPage(
        title = stringResource(R.string.account_recovery),
        onBack = back,
        actions = {
            IconButton(onClick = { revision++ }, enabled = !loading && !submitting) {
                Icon(Icons.Rounded.Refresh, stringResource(R.string.menu_refresh))
            }
        },
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (option in ArchiveService.entries) {
                    FilterChip(
                        selected = option == kind,
                        onClick = { select(option) },
                        enabled = !submitting,
                        label = {
                            Text(stringResource(if (option == ArchiveService.CONTACTS) R.string.archive_contacts else R.string.archive_calendars))
                        },
                    )
                }
            }
        }
        error?.let { message ->
            item {
                ErrorCard(message, onDismiss = { error = null }, onRetry = { revision++ })
            }
        }
        if (listing?.busy == true) {
            item { StatusBanner(stringResource(R.string.archive_busy)) }
        } else if (submitted) {
            item { StatusBanner(stringResource(R.string.archive_submitted)) }
        }
        if (loading || submitting) {
            item {
                Box(Modifier.fillMaxWidth().padding(vertical = 32.dp), contentAlignment = Alignment.Center) {
                    LoadingIndicator()
                }
            }
        } else if (listing?.archives?.isEmpty() == true && error == null) {
            item {
                EmptyInfoCard(stringResource(R.string.archive_none))
            }
        }
        val archives = listing?.archives.orEmpty()
        if (archives.isNotEmpty()) {
            item {
                val itemColors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap),
                ) {
                    archives.forEachIndexed { index, archive ->
                        SegmentedListItem(
                            shapes = ListItemDefaults.segmentedShapes(index, archives.size),
                            colors = itemColors,
                            leadingContent = {
                                Box(
                                    Modifier.size(36.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.secondaryContainer),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Icon(
                                        CirrusIcons.Recent,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            },
                            content = { Text(displayDate(archive.date)) },
                            trailingContent = {
                                FilledTonalButton(
                                    enabled = !submitting && !loading && listing?.busy == false && error == null,
                                    onClick = { selected = archive },
                                ) {
                                    Text(stringResource(R.string.archive_restore))
                                }
                            },
                        )
                    }
                }
            }
        }
    }

    selected?.let { archive ->
        AlertDialog(
            onDismissRequest = { selected = null },
            title = { Text(stringResource(R.string.archive_restore)) },
            text = { Text(stringResource(R.string.archive_confirm, kindLabel, displayDate(archive.date))) },
            confirmButton = {
                TextButton(
                    onClick = {
                        selected = null
                        if (!submitting) {
                            submitting = true
                            scope.launch {
                                try {
                                    val busy = model.restoreAccountArchive(kind, archive.id)
                                    listing = listing?.copy(busy = busy)
                                    submitted = true
                                    revision++
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    error = model.messageFor(e)
                                } finally {
                                    submitting = false
                                }
                            }
                        }
                    },
                ) { Text(stringResource(R.string.archive_restore)) }
            },
            dismissButton = {
                TextButton(onClick = { selected = null }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}

@Composable
private fun StatusBanner(message: String) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.padding(16.dp),
        )
    }
}

@Composable
private fun EmptyInfoCard(message: String) {
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(2.dp))
        }
    }
}
