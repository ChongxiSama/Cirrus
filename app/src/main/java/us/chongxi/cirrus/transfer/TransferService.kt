package us.chongxi.cirrus.transfer

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.text.format.Formatter
import androidx.annotation.RequiresApi
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import us.chongxi.cirrus.CirrusApplication
import us.chongxi.cirrus.MainActivity
import us.chongxi.cirrus.R

internal const val ACTION_CANCEL_TRANSFERS = "us.chongxi.cirrus.action.CANCEL_TRANSFERS"
private const val CHANNEL_ID = "cirrus-transfers"
private const val NOTIFICATION_ID = 41
private const val WAKE_LOCK_TIMEOUT_MS = 6L * 60 * 60 * 1000

internal class TransferService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var manager: TransferManager
    private var wakeLock: PowerManager.WakeLock? = null
    private var foreground = false
    private var hadActive = false
    private var startedAt = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        manager = CirrusApplication.container(this).transfers
        startedAt = System.currentTimeMillis()
        createChannel()
        scope.launch {
            manager.state.collectLatest { snapshot -> onSnapshot(snapshot) }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val snapshot = manager.state.value
        try {
            startForegroundInternal(snapshot)
        } catch (_: Exception) {
            manager.failActive(FailureKind.SERVICE)
            stopSelf()
            return START_NOT_STICKY
        }
        if (snapshot.active > 0) hadActive = true
        manager.resume(startService = false)
        if (manager.state.value.active == 0) {
            releaseWake()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
        return START_STICKY
    }

    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    override fun onTimeout(startId: Int, fgsType: Int) {
        manager.failActive(FailureKind.TIMEOUT)
        releaseWake()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf(startId)
    }

    override fun onDestroy() {
        releaseWake()
        scope.cancel()
        super.onDestroy()
    }

    private fun onSnapshot(snapshot: TransferSnapshot) {
        if (!foreground) return
        if (snapshot.active == 0) {
            if (hadActive) notifyCompletion(snapshot)
            releaseWake()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }
        hadActive = true
        holdWake()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            runCatching { NotificationManagerCompat.from(this).notify(NOTIFICATION_ID, build(snapshot)) }
        }
    }

    private fun notifyCompletion(snapshot: TransferSnapshot) {
        val finished = snapshot.jobs.filter {
            it.kind != TransferKind.PREVIEW && (it.finishedAt ?: 0L) >= startedAt
        }
        val succeeded = finished.count {
            it.status == TransferStatus.DONE && it.kind != TransferKind.FOLDER_UPLOAD && it.kind != TransferKind.FOLDER_DOWNLOAD
        }
        val failed = finished.count { it.status == TransferStatus.FAILED }
        if (succeeded + failed == 0) return
        val parts = buildList {
            if (succeeded > 0) {
                add(resources.getQuantityString(R.plurals.plural_finished_success, succeeded, succeeded))
            }
            if (failed > 0) {
                add(resources.getQuantityString(R.plurals.plural_finished_failure, failed, failed))
            }
        }
        val open = PendingIntent.getActivity(
            this,
            2,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_cirrus_notification)
            .setContentTitle(getString(R.string.notification_finished_title))
            .setContentText(parts.joinToString(" · "))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            runCatching { NotificationManagerCompat.from(this).notify(NOTIFICATION_ID + 1, notification) }
        }
    }

    private fun startForegroundInternal(snapshot: TransferSnapshot) {
        val notification = build(snapshot)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        foreground = true
        holdWake()
    }

    private fun build(snapshot: TransferSnapshot): Notification {
        val title = if (snapshot.active > 0) {
            resources.getQuantityString(R.plurals.plural_notification_title, snapshot.active, snapshot.active)
        } else {
            getString(R.string.notification_transfer_idle)
        }
        val parts = buildList {
            if (snapshot.uploading > 0) {
                add(resources.getQuantityString(R.plurals.plural_notification_uploading, snapshot.uploading, snapshot.uploading))
            }
            if (snapshot.downloading > 0) {
                add(resources.getQuantityString(R.plurals.plural_notification_downloading, snapshot.downloading, snapshot.downloading))
            }
        }.toMutableList()
        if (snapshot.knownTotal > 0) {
            parts += "${snapshot.knownDone * 100 / snapshot.knownTotal}%"
        } else if (snapshot.knownDone > 0) {
            parts += getString(R.string.notification_transferred, Formatter.formatShortFileSize(this, snapshot.knownDone))
        }
        val open = PendingIntent.getActivity(
            this,
            1,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val cancel = PendingIntent.getBroadcast(
            this,
            0,
            Intent(this, TransferActionReceiver::class.java).setAction(ACTION_CANCEL_TRANSFERS),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val percent = if (snapshot.knownTotal > 0) {
            (snapshot.knownDone * 100 / snapshot.knownTotal).toInt().coerceIn(0, 100)
        } else 0
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_cirrus_notification)
            .setContentTitle(title)
            .setContentText(parts.joinToString(" · "))
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setProgress(100, percent, snapshot.knownTotal <= 0)
            .addAction(0, getString(R.string.notification_cancel_all), cancel)
            .build()
    }

    private fun createChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.notification_channel_name),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = getString(R.string.notification_channel_description)
            setShowBadge(false)
        }
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    private fun holdWake() {
        if (wakeLock?.isHeld == true) return
        wakeLock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "cirrus:transfers")
            .apply { setReferenceCounted(false); acquire(WAKE_LOCK_TIMEOUT_MS) }
    }

    private fun releaseWake() {
        runCatching { wakeLock?.takeIf { it.isHeld }?.release() }
        wakeLock = null
    }
}

internal class TransferActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action == ACTION_CANCEL_TRANSFERS) {
            CirrusApplication.container(context).transfers.cancelAll()
        }
    }
}
