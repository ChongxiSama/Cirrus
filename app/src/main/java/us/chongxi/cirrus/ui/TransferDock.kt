@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class,
    androidx.compose.material3.ExperimentalMaterial3Api::class,
)

package us.chongxi.cirrus.ui

import android.content.Context
import android.text.format.Formatter
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ContainedLoadingIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
    val progress = if (total > 0L) (doneBytes.toFloat() / total).coerceIn(0f, 1f) else null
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
                    if (active.isNotEmpty()) {
                        if (progress == null) LoadingIndicator(Modifier.size(32.dp))
                        else ContainedLoadingIndicator(progress = { progress }, modifier = Modifier.size(40.dp))
                    } else {
                        Icon(
                            if (failed.isNotEmpty()) Icons.Rounded.Warning else Icons.Rounded.Check,
                            null, tint = content, modifier = Modifier.size(28.dp),
                        )
                    }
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
                    if (active.isNotEmpty()) {
                        item { SectionLabel(stringResource(R.string.transfer_section_active)) }
                        items(active, key = { it.id }) { job ->
                            TransferRow(job, model, active.any { it.rootId == job.id })
                        }
                    }
                    if (failed.isNotEmpty()) {
                        item { SectionLabel(stringResource(R.string.transfer_section_failed)) }
                        items(failed, key = { it.id }) { job ->
                            TransferRow(job, model, active.any { it.rootId == job.id })
                        }
                    }
                    if (done.isNotEmpty()) {
                        item { SectionLabel(stringResource(R.string.transfer_section_done)) }
                        items(done.take(20), key = { it.id }) { job ->
                            TransferRow(job, model, active.any { it.rootId == job.id })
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

@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 4.dp, top = 12.dp, bottom = 4.dp),
    )
}

@Composable
private fun TransferRow(job: TransferJob, model: CirrusViewModel, hasActiveChildren: Boolean) {
    val context = LocalContext.current
    val icon = when (job.kind) {
        TransferKind.UPLOAD, TransferKind.FOLDER_UPLOAD -> CirrusIcons.Upload
        TransferKind.DOWNLOAD, TransferKind.FOLDER_DOWNLOAD -> CirrusIcons.Download
        TransferKind.PREVIEW -> CirrusIcons.File
    }
    ListItem(
        headlineContent = {
            Text(title(job, context), maxLines = 1, overflow = TextOverflow.Ellipsis)
        },
        supportingContent = {
            Text(detail(job, context), maxLines = 2, overflow = TextOverflow.Ellipsis)
        },
        leadingContent = {
            Box(
                Modifier.size(40.dp).clip(MaterialTheme.shapes.medium)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(22.dp))
            }
        },
        trailingContent = {
            Row {
                if (job.status == TransferStatus.FAILED) {
                    IconButton(onClick = { model.retryTransfer(job.id) }) {
                        Icon(Icons.Rounded.Refresh, stringResource(R.string.action_retry))
                    }
                }
                val cancellable = job.status == TransferStatus.QUEUED || job.status == TransferStatus.RUNNING ||
                    hasActiveChildren
                if (cancellable) {
                    IconButton(onClick = { model.cancelTransfer(job.id) }) {
                        Icon(Icons.Rounded.Close, stringResource(R.string.transfer_cancel))
                    }
                }
            }
        },
        modifier = Modifier.fillMaxWidth(),
    )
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
        val percent = job.total?.takeIf { it > 0L }?.let { (job.done * 100 / it).toInt() }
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
        listOfNotNull(percent?.let { context.getString(R.string.transfer_percent, it) }, size, speed, eta).joinToString(" · ")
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
