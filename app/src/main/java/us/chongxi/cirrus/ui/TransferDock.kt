@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class,
)

package us.chongxi.cirrus.ui

import android.content.Context
import android.text.format.Formatter
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedListItem
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import us.chongxi.cirrus.R
import us.chongxi.cirrus.transfer.FailureKind
import us.chongxi.cirrus.transfer.TransferFailure
import us.chongxi.cirrus.transfer.TransferJob
import us.chongxi.cirrus.transfer.TransferKind
import us.chongxi.cirrus.transfer.TransferStatus

@Composable
internal fun TransferDock(state: CirrusState, model: CirrusViewModel) {
    val active = state.transfers.filter { it.active }
    val failed = state.transfers.filter { it.status == TransferStatus.FAILED }
    val done = state.transfers.filter { it.status == TransferStatus.DONE }
    var open by remember { mutableStateOf(false) }
    val showDock = active.isNotEmpty() || failed.isNotEmpty()
    if (!showDock && !open) return
    val measured = active.filter { (it.total ?: 0L) > 0L }
    val total = measured.sumOf { it.total ?: 0L }
    val doneBytes = measured.sumOf { it.done.coerceIn(0L, it.total ?: 0L) }
    val progress = if (measured.size == active.size) transferProgress(doneBytes, total) else null
    val colors = MaterialTheme.colorScheme
    val failedOnly = active.isEmpty() && failed.isNotEmpty()
    val container = if (failedOnly) colors.errorContainer else colors.surfaceContainerHigh
    val content = if (failedOnly) colors.onErrorContainer else colors.onSurface
    if (showDock) {
        Surface(
            shape = MaterialTheme.shapes.extraLarge,
            color = container,
            shadowElevation = 8.dp,
            modifier = Modifier.fillMaxWidth().clip(MaterialTheme.shapes.extraLarge).clickable { open = true },
        ) {
            Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                    val icon = if (failedOnly) Icons.Rounded.Warning else batchIcon(active)
                    Icon(icon, null, tint = content, modifier = Modifier.size(24.dp))
                }
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    val transferring = active.filter { it.kind != TransferKind.PREVIEW }
                    Text(
                        when {
                            transferring.isNotEmpty() -> pluralStringResource(R.plurals.plural_dock_active, transferring.size, transferring.size)
                            active.isNotEmpty() -> stringResource(R.string.transfer_preview)
                            else -> pluralStringResource(R.plurals.plural_dock_failed, failed.size, failed.size)
                        },
                        style = MaterialTheme.typography.titleSmall,
                        color = content,
                        maxLines = 1,
                    )
                    Text(
                        dockDetail(active, failed, doneBytes, total, progress),
                        style = MaterialTheme.typography.bodySmall,
                        color = content.copy(alpha = 0.82f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (active.isNotEmpty()) {
                        TransferProgressBar(progress, Modifier.fillMaxWidth().padding(top = 5.dp))
                    }
                }
                Icon(CirrusIcons.ChevronRight, null, tint = content, modifier = Modifier.size(20.dp))
            }
        }
    }
    if (open) {
        TransferSheet(active, failed, done, model) { open = false }
    }
}

@Composable
private fun dockDetail(active: List<TransferJob>, failed: List<TransferJob>, doneBytes: Long, total: Long, progress: Float?): String {
    val context = LocalContext.current
    val doneText = Formatter.formatShortFileSize(context, doneBytes)
    val totalText = Formatter.formatShortFileSize(context, total)
    val progressText = progress?.let {
        stringResource(R.string.transfer_dock_detail, doneText, totalText, (it * 100).toInt())
    }
    val transferredText = stringResource(R.string.transfer_transferred, doneText)
    val failedText = pluralStringResource(R.plurals.plural_failed_count, failed.size, failed.size)
    val parties = buildList {
        if (active.isNotEmpty()) {
            if (progressText != null) add(progressText) else if (doneBytes > 0L) add(transferredText)
        }
        if (failed.isNotEmpty()) add(failedText)
    }
    return parties.joinToString(" · ")
}

@Composable
internal fun TransferHistorySheet(state: CirrusState, model: CirrusViewModel, onClose: () -> Unit) {
    TransferSheet(
        active = state.transfers.filter { it.active },
        failed = state.transfers.filter { it.status == TransferStatus.FAILED },
        done = state.transfers.filter { it.status == TransferStatus.DONE },
        model = model,
        onClose = onClose,
    )
}

@Composable
private fun TransferSheet(
    active: List<TransferJob>,
    failed: List<TransferJob>,
    done: List<TransferJob>,
    model: CirrusViewModel,
    onClose: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var confirmCancel by remember { mutableStateOf(false) }
    // Batches with live or failed work open by default; completed history stays folded. The user
    // can still collapse a running batch without it springing open again.
    var collapsedBatches by remember { mutableStateOf(emptySet<Long>()) }
    var manuallyExpanded by remember { mutableStateOf(emptySet<Long>()) }
    val batches = (active + failed + done).groupBy { it.batch }.toSortedMap(compareByDescending { it })
    ModalBottomSheet(onDismissRequest = onClose, sheetState = sheetState) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 720.dp).fillMaxWidth().padding(horizontal = 20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.transfer_sheet_title),
                        style = MaterialTheme.typography.titleLargeEmphasized,
                        modifier = Modifier.weight(1f),
                    )
                    if (active.isNotEmpty()) {
                        TextButton(onClick = { confirmCancel = true }) {
                            Text(stringResource(R.string.transfer_cancel_all))
                        }
                    }
                }
                LazyColumn(
                    Modifier.fillMaxWidth().heightIn(max = 480.dp),
                    contentPadding = PaddingValues(bottom = 28.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    if (active.isEmpty() && failed.isEmpty() && done.isEmpty()) {
                        item {
                            Text(
                                stringResource(R.string.transfer_sheet_empty),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 24.dp),
                            )
                        }
                    }
                    batches.entries.forEachIndexed { batchIndex, (batch, jobs) ->
                        if (batchIndex > 0) {
                            item(key = "gap-$batch") { Spacer(Modifier.height(10.dp)) }
                        }
                        // A one-file batch is its own task: a group header above it would only repeat
                        // the same file name and progress.
                        if (jobs.size <= 1) {
                            val job = jobs.first()
                            item(key = job.id) {
                                TransferRow(
                                    job = job,
                                    model = model,
                                    hasActiveChildren = active.any { it.rootId == job.id },
                                    index = 0,
                                    count = 1,
                                    modifier = Modifier.animateItem(),
                                )
                            }
                        } else {
                            val autoExpand = jobs.any { it.active || it.status == TransferStatus.FAILED }
                            val expanded = if (batch in collapsedBatches) false else autoExpand || batch in manuallyExpanded
                            item(key = "batch-$batch") {
                                BatchHeader(
                                    jobs = jobs,
                                    expanded = expanded,
                                    onToggle = {
                                        if (expanded) {
                                            collapsedBatches = collapsedBatches + batch
                                            manuallyExpanded = manuallyExpanded - batch
                                        } else {
                                            manuallyExpanded = manuallyExpanded + batch
                                            collapsedBatches = collapsedBatches - batch
                                        }
                                    },
                                    onRetry = { model.retryTransferBatch(batch) },
                                    modifier = Modifier.animateItem(),
                                )
                            }
                            if (expanded) {
                                itemsIndexed(jobs, key = { _, job -> job.id }) { index, job ->
                                    TransferRow(
                                        job = job,
                                        model = model,
                                        hasActiveChildren = active.any { it.rootId == job.id },
                                        index = index,
                                        count = jobs.size,
                                        nested = true,
                                        modifier = Modifier.animateItem(),
                                    )
                                }
                            }
                        }
                    }
                    if (failed.isNotEmpty() || done.isNotEmpty()) {
                        item {
                            Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                                TextButton(onClick = { model.clearTransferHistory() }) {
                                    Text(stringResource(R.string.transfer_clear_history))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    if (confirmCancel) {
        AlertDialog(
            onDismissRequest = { confirmCancel = false },
            title = { Text(stringResource(R.string.transfer_cancel_all_title)) },
            text = {
                Text(
                    pluralStringResource(
                        R.plurals.plural_cancel_all_message,
                        active.size,
                        active.size,
                    ),
                )
            },
            confirmButton = {
                TextButton(
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                    onClick = {
                        confirmCancel = false
                        model.cancelAllTransfers()
                    },
                ) { Text(stringResource(R.string.transfer_cancel_all)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmCancel = false }) { Text(stringResource(R.string.action_cancel)) }
            },
        )
    }
}

/** One batch of transfers: an expandable summary block plus its file rows. */
@Composable
private fun BatchHeader(
    jobs: List<TransferJob>,
    expanded: Boolean,
    onToggle: () -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val failedCount = jobs.count { it.status == TransferStatus.FAILED }
    val doneCount = jobs.count { it.status == TransferStatus.DONE }
    val finished = doneCount == jobs.size
    val inProgress = jobs.any { it.active }
    val progress = when {
        finished -> 1f
        jobs.all { (it.total ?: 0L) > 0L } -> {
            val total = jobs.sumOf { it.total ?: 0L }
            val transferred = jobs.sumOf {
                val size = it.total ?: 0L
                if (it.status == TransferStatus.DONE) size else it.done.coerceIn(0L, size)
            }
            transferProgress(transferred, total)
        }
        else -> null
    }
    val percent = progress?.let { (it * 100).toInt() }
    val icon = batchIcon(jobs)
    val chevron by animateFloatAsState(if (expanded) 90f else 0f, tween(200), label = "batchChevron")
    val summary = buildString {
        append(stringResource(R.string.transfer_batch_summary, doneCount, jobs.size))
        if (failedCount > 0) {
            append(" · ")
            append(stringResource(R.string.transfer_batch_failed, failedCount))
        }
    }
    val statusColor = when {
        failedCount > 0 -> MaterialTheme.colorScheme.error
        finished -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    SegmentedListItem(
        onClick = onToggle,
        shapes = ListItemDefaults.segmentedShapes(index = 0, count = 1),
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh),
        modifier = modifier,
        leadingContent = {
            Box(
                Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    icon, null,
                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier.size(22.dp),
                )
            }
        },
        content = {
            Text(
                jobs.first().folderName.ifBlank { stringResource(R.string.icloud_drive_root) },
                style = MaterialTheme.typography.titleMediumEmphasized,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        },
        supportingContent = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(summary, style = MaterialTheme.typography.bodySmall, color = statusColor)
                if (inProgress || finished) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        TransferProgressBar(progress, Modifier.weight(1f))
                        if (percent != null) {
                            Text(
                                stringResource(R.string.transfer_percent, percent),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (failedCount > 0) {
                    IconButton(onClick = onRetry) {
                        Icon(Icons.Rounded.Refresh, stringResource(R.string.transfer_retry_failed))
                    }
                }
                Icon(
                    CirrusIcons.ChevronRight, null,
                    modifier = Modifier.size(20.dp).rotate(chevron),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
    )
}

@Composable
private fun TransferRow(
    job: TransferJob,
    model: CirrusViewModel,
    hasActiveChildren: Boolean,
    index: Int,
    count: Int,
    modifier: Modifier = Modifier,
    nested: Boolean = false,
) {
    val context = LocalContext.current
    val icon = when (job.kind) {
        TransferKind.UPLOAD, TransferKind.FOLDER_UPLOAD -> CirrusIcons.Upload
        TransferKind.DOWNLOAD, TransferKind.FOLDER_DOWNLOAD -> CirrusIcons.Download
        TransferKind.PREVIEW -> CirrusIcons.File
    }
    val failed = job.status == TransferStatus.FAILED
    val running = job.status == TransferStatus.RUNNING
    val done = job.status == TransferStatus.DONE
    val progress = when {
        done -> 1f
        running -> transferProgress(job.done, job.total)
        else -> null
    }
    val percent = job.total?.takeIf { it > 0L }?.let { (job.done * 100 / it).toInt() }
    val summary = detail(job, context)
    val cancellable = job.status == TransferStatus.QUEUED || running || hasActiveChildren
    SegmentedListItem(
        shapes = if (nested) ListItemDefaults.segmentedShapes(index = 0, count = 1)
        else ListItemDefaults.segmentedShapes(index, count),
        // A nested row sits on the sheet itself and is indented under its batch, so parent and
        // child never read as siblings.
        colors = if (nested) {
            ListItemDefaults.colors(containerColor = Color.Transparent)
        } else {
            ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surfaceContainerHigh)
        },
        contentPadding = if (nested) {
            PaddingValues(start = 52.dp, end = 8.dp, top = 4.dp, bottom = 4.dp)
        } else {
            ListItemDefaults.ContentPadding
        },
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        leadingContent = {
            if (nested) {
                Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
            } else {
                Box(
                    Modifier.size(36.dp).clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(20.dp))
                }
            }
        },
        content = {
            Text(
                title(job, context),
                style = if (nested) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodyLarge,
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        },
        supportingContent = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (summary.isNotEmpty()) {
                    Text(
                        summary,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (running || done) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        TransferProgressBar(progress, Modifier.weight(1f))
                        if (percent != null) {
                            Text(
                                stringResource(R.string.transfer_percent, percent),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        },
        trailingContent = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (failed) {
                    IconButton(onClick = { model.retryTransfer(job.id) }) {
                        Icon(Icons.Rounded.Refresh, stringResource(R.string.action_retry))
                    }
                }
                if (cancellable) {
                    IconButton(onClick = { model.cancelTransfer(job.id) }) {
                        Icon(Icons.Rounded.Close, stringResource(R.string.transfer_cancel))
                    }
                }
            }
        },
    )
}

private fun batchIcon(jobs: List<TransferJob>): ImageVector = when {
    jobs.all { it.kind == TransferKind.UPLOAD || it.kind == TransferKind.FOLDER_UPLOAD } -> CirrusIcons.Upload
    jobs.all { it.kind == TransferKind.PREVIEW } -> CirrusIcons.File
    else -> CirrusIcons.Download
}

private fun transferProgress(done: Long, total: Long?): Float? =
    total?.takeIf { it > 0L }?.let { (done.toFloat() / it).coerceIn(0f, 1f) }

@Composable
private fun TransferProgressBar(progress: Float?, modifier: Modifier) {
    if (progress == null) {
        LinearWavyProgressIndicator(modifier)
    } else {
        LinearWavyProgressIndicator(progress = { progress }, modifier = modifier)
    }
}

private fun title(job: TransferJob, context: Context): String = when (job.kind) {
    TransferKind.FOLDER_UPLOAD -> context.getString(R.string.transfer_folder_upload, job.name)
    TransferKind.FOLDER_DOWNLOAD -> context.getString(R.string.transfer_folder_download, job.name)
    TransferKind.PREVIEW -> job.name
    else -> job.name
}

private fun detail(job: TransferJob, context: Context): String = when {
    job.status == TransferStatus.FAILED -> transferFailureText(job.failure, context)
    job.status == TransferStatus.DONE -> context.getString(R.string.transfer_status_done)
    job.status == TransferStatus.QUEUED -> context.getString(R.string.transfer_status_waiting)
    job.kind == TransferKind.FOLDER_UPLOAD || job.kind == TransferKind.FOLDER_DOWNLOAD ->
        context.getString(R.string.transfer_status_planning)
    job.kind == TransferKind.PREVIEW -> context.getString(R.string.transfer_preview)
    else -> {
        val size = job.total?.takeIf { it > 0L }?.let { total ->
            context.getString(
                R.string.transfer_progress_size,
                Formatter.formatShortFileSize(context, job.done.coerceAtMost(total)),
                Formatter.formatShortFileSize(context, total),
            )
        } ?: job.done.takeIf { it > 0L }?.let {
            context.getString(R.string.transfer_transferred, Formatter.formatShortFileSize(context, it))
        }
        val speed = job.bytesPerSecond.takeIf { it > 0L }?.let { rate ->
            context.getString(R.string.transfer_speed, Formatter.formatShortFileSize(context, rate))
        }
        val eta = job.etaMillis?.let { remaining ->
            context.getString(R.string.transfer_remaining, formatDuration(remaining))
        }
        listOfNotNull(size, speed, eta).joinToString(" · ")
    }
}

private fun formatDuration(millis: Long): String {
    val total = (millis / 1000L).coerceAtLeast(0L)
    val hours = total / 3600
    val minutes = total % 3600 / 60
    val seconds = total % 60
    return when {
        hours > 0 -> String.format(java.util.Locale.ROOT, "%d:%02d:%02d", hours, minutes, seconds)
        minutes > 0 -> String.format(java.util.Locale.ROOT, "%d:%02d", minutes, seconds)
        else -> String.format(java.util.Locale.ROOT, "0:%02d", seconds)
    }
}

internal fun transferFailureText(failure: TransferFailure?, context: Context): String {
    if (failure == null) return context.getString(R.string.transfer_failure_unknown)
    return when (failure.kind) {
        FailureKind.SESSION -> context.getString(R.string.transfer_failure_session)
        FailureKind.PERMISSION -> context.getString(R.string.transfer_failure_permission)
        FailureKind.DNS -> context.getString(R.string.transfer_failure_dns)
        FailureKind.NETWORK -> context.getString(R.string.transfer_failure_network)
        FailureKind.TIMEOUT -> context.getString(R.string.transfer_failure_timeout)
        FailureKind.TLS -> context.getString(R.string.transfer_failure_tls)
        FailureKind.IO -> context.getString(R.string.transfer_failure_io)
        FailureKind.STORAGE -> context.getString(R.string.transfer_failure_storage)
        FailureKind.SERVICE -> context.getString(R.string.transfer_failure_service)
        FailureKind.APPLE -> if (failure.status > 0) {
            context.getString(R.string.transfer_failure_apple, failure.status)
        } else {
            context.getString(R.string.transfer_failure_unknown)
        }
        FailureKind.DATA -> context.getString(R.string.transfer_failure_data)
        FailureKind.INVALID -> context.getString(R.string.transfer_failure_invalid)
        FailureKind.REPLACE_TRASH -> context.getString(R.string.transfer_failure_replace_trash, failure.detail.orEmpty())
        FailureKind.REPLACE_RENAME -> context.getString(R.string.transfer_failure_replace_rename, failure.detail.orEmpty())
        FailureKind.TOO_DEEP -> context.getString(R.string.transfer_failure_too_deep)
        FailureKind.NAME_CONFLICT -> context.getString(R.string.transfer_failure_name_conflict)
        FailureKind.INCOMPLETE_LIST -> context.getString(R.string.transfer_failure_incomplete_list)
        FailureKind.PARTIAL_DESTINATION -> context.getString(R.string.transfer_failure_partial_destination)
        FailureKind.UNKNOWN -> context.getString(R.string.transfer_failure_unknown)
    }
}
