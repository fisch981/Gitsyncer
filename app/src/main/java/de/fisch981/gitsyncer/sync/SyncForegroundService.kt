package de.fisch981.gitsyncer.sync

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import de.fisch981.gitsyncer.MainActivity
import de.fisch981.gitsyncer.data.RepositoryStore
import de.fisch981.gitsyncer.git.GitManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

class SyncForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var progressObserverJob: Job? = null
    private var lastNotifyMs: Long = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        createChannel()
        val notification = buildNotification(
            title = "GitSyncer",
            text = "Synchronisation läuft...",
            percent = null
        )

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (e: Throwable) {
            e.printStackTrace()
        }

        val repoStore = RepositoryStore.getInstance(applicationContext)
        if (progressObserverJob == null) {
            progressObserverJob = serviceScope.launch {
                repoStore.syncProgress.collectLatest { progressMap ->
                    val entry = progressMap.entries.firstOrNull()
                    if (entry != null) {
                        val now = System.currentTimeMillis()
                        val pct = entry.value.percent
                        if (pct == 100 || (now - lastNotifyMs) >= 500L) {
                            lastNotifyMs = now
                            val repoName = repoStore.getRepository(entry.key)?.name ?: "GitSyncer"
                            val message = entry.value.message.ifBlank {
                                if (pct != null) "$pct %" else "Synchronisation läuft..."
                            }
                            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                            manager.notify(
                                NOTIFICATION_ID,
                                buildNotification("GitSync: $repoName", message, pct)
                            )
                        }
                    } else if (activeSyncCount.get() <= 0) {
                        stopForegroundAndSelf()
                    }
                }
            }
        }

        if (activeSyncCount.get() <= 0 && repoStore.syncProgress.value.isEmpty()) {
            stopForegroundAndSelf()
        }

        return START_NOT_STICKY
    }

    private fun buildNotification(title: String, text: String, percent: Int?) =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setContentTitle(title)
            .setContentText(text)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setAutoCancel(false)
            .setContentIntent(
                PendingIntent.getActivity(
                    this,
                    NOTIFICATION_ID,
                    Intent(this, MainActivity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    },
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            )
            .apply {
                if (percent != null) {
                    setProgress(100, percent.coerceIn(0, 100), false)
                } else {
                    setProgress(0, 0, true)
                }
            }
            .build()

    private fun stopForegroundAndSelf() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                stopForeground(STOP_FOREGROUND_REMOVE)
            } else {
                @Suppress("DEPRECATION")
                stopForeground(true)
            }
        } catch (_: Throwable) {}
        stopSelf()
    }

    override fun onDestroy() {
        progressObserverJob?.cancel()
        progressObserverJob = null
        serviceScope.cancel()
        super.onDestroy()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "GitSyncer Vordergrund-Synchronisation",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Hält aktive Synchronisationen und große APK-Downloads beim App-Wechsel stabil am Laufen"
            }
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }

    companion object {
        const val CHANNEL_ID = "gitsyncer_foreground_channel"
        const val NOTIFICATION_ID = 9812

        val appSyncScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

        private val activeSyncCount = AtomicInteger(0)
        private val activeRepoJobs = ConcurrentHashMap<String, Job>()

        @Volatile
        private var syncAllJob: Job? = null

        fun acquire(context: Context) {
            val appCtx = context.applicationContext
            val count = activeSyncCount.incrementAndGet()
            if (count == 1) {
                try {
                    val intent = Intent(appCtx, SyncForegroundService::class.java)
                    ContextCompat.startForegroundService(appCtx, intent)
                } catch (e: Throwable) {
                    e.printStackTrace()
                }
            }
        }

        fun release(context: Context) {
            val appCtx = context.applicationContext
            val remaining = activeSyncCount.updateAndGet { current ->
                if (current > 0) current - 1 else 0
            }
            if (remaining == 0) {
                try {
                    appCtx.stopService(Intent(appCtx, SyncForegroundService::class.java))
                } catch (e: Throwable) {
                    e.printStackTrace()
                }
            }
        }

        fun launchRepoTask(
            context: Context,
            repoId: String,
            block: suspend CoroutineScope.() -> Unit
        ): Job {
            val appCtx = context.applicationContext
            acquire(appCtx)
            val job = appSyncScope.launch {
                try {
                    block()
                } finally {
                    activeRepoJobs.remove(repoId)
                    release(appCtx)
                }
            }
            activeRepoJobs[repoId] = job
            return job
        }

        fun launchBatchTask(
            context: Context,
            block: suspend CoroutineScope.() -> Unit
        ): Job {
            val appCtx = context.applicationContext
            acquire(appCtx)
            val job = appSyncScope.launch {
                try {
                    block()
                } finally {
                    syncAllJob = null
                    release(appCtx)
                }
            }
            syncAllJob = job
            return job
        }

        fun cancelRepoTask(context: Context, repoId: String, localPath: String? = null) {
            val appCtx = context.applicationContext
            GitManager.cancelSync(repoId, localPath)
            RepositoryStore.getInstance(appCtx).clearSyncProgress(repoId)
            activeRepoJobs.remove(repoId)?.cancel()
        }

        fun cancelBatchTask(context: Context) {
            syncAllJob?.cancel()
            syncAllJob = null
            val appCtx = context.applicationContext
            val store = RepositoryStore.getInstance(appCtx)
            store.repositories.value.forEach { repo ->
                if (repo.lastSyncStatus == "RUNNING" || store.syncProgress.value.containsKey(repo.id)) {
                    GitManager.cancelSync(repo.id, repo.localPath)
                    store.clearSyncProgress(repo.id)
                }
            }
        }
    }
}
