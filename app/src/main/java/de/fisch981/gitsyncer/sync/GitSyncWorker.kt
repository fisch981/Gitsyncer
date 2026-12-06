package de.fisch981.gitsyncer.sync

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import de.fisch981.gitsyncer.MainActivity
import de.fisch981.gitsyncer.data.RepositoryStore
import de.fisch981.gitsyncer.git.GitManager
import de.fisch981.gitsyncer.model.GitRepositoryConfig
import de.fisch981.gitsyncer.model.SyncResult
import de.fisch981.gitsyncer.ui.theme.AppStrings
import de.fisch981.gitsyncer.ui.theme.getAppStrings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class GitSyncWorker(
    private val context: Context,
    params: WorkerParameters
) : CoroutineWorker(context, params) {

    private val repoStore = RepositoryStore.getInstance(context)
    private val gitManager = GitManager(context)
    private val notificationManager =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    private var lastProgressNotifyMs: Long = 0L

    init {
        ensureNotificationChannels(context)
    }

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val targetRepoId = inputData.getString("repo_id")
        val isManual = inputData.getBoolean("manual_trigger", targetRepoId == null)
        val reposToSync = if (targetRepoId != null) {
            val r = repoStore.getRepository(targetRepoId)
            if (r != null && r.isEnabled) listOf(r) else emptyList()
        } else {
            // Bei manuellem Start (z.B. Schnellzugriffsleiste/One-Shot): ALLE aktiven (isEnabled) Repos syncen
            if (isManual) {
                repoStore.repositories.value.filter { it.isEnabled }.sortedBy { it.name.lowercase() }
            } else {
                repoStore.repositories.value.filter { it.isEnabled && it.autoSyncEnabled }.sortedBy { it.name.lowercase() }
            }
        }

        if (reposToSync.isEmpty()) {
            return@withContext Result.success()
        }

        if (!hasValidatedInternet()) {
            return@withContext if (!isManual) Result.retry() else Result.success()
        }

        val notifyOnlyOnChanges = repoStore.notifyOnlyOnChanges.value
        val strings = getAppStrings(repoStore.appLanguage.value)
        var anyFailed = false
        var hadTransientNetworkError = false

        for ((index, repo) in reposToSync.withIndex()) {
            if (GitManager.isSyncCancelled(repo.id)) continue
            val previousStatus = if (repo.lastSyncStatus == "RUNNING") "IDLE" else repo.lastSyncStatus
            val previousError = repo.lastErrorMessage
            repoStore.updateRepoSyncStatus(repo.id, "RUNNING")
            val progressTitle = if (reposToSync.size > 1) {
                "(${index + 1}/${reposToSync.size}) ${repo.name}"
            } else {
                repo.name
            }
            showProgressNotification(progressTitle, strings.notifSyncing, force = (index == 0))

            val result = gitManager.sync(repo) { message, _ ->
                showProgressNotification(progressTitle, message)
            }

            if (GitManager.isSyncCancelled(repo.id) || result.message.contains("abgebrochen", ignoreCase = true)) {
                repoStore.updateRepoSyncStatus(repo.id, "CANCELLED", strings.statusCancelled)
                continue
            }

            if (result.success) {
                repoStore.updateRepoSyncStatus(repo.id, "SUCCESS")
                val apkUpdatePending = repo.releaseApksOnly &&
                    isApkUpdatePending(context, findLatestApk(repo, result.downloadedApkPath))
                if (!notifyOnlyOnChanges || result.hasChanges || apkUpdatePending) {
                    showCompletionNotification(context, repo, result, strings, apkUpdatePending)
                }
            } else if (GitManager.isOfflineOrDnsError(result.message)) {
                // Transient offline/DNS error (e.g. Battery Saver): restore previous status silently and stop batch
                repoStore.updateRepoSyncStatus(repo.id, previousStatus, previousError, repo.lastSyncTimestamp)
                hadTransientNetworkError = true
                break
            } else {
                anyFailed = true
                val status = if (result.conflicts.isNotEmpty()) "CONFLICT" else "FAILED"
                repoStore.updateRepoSyncStatus(repo.id, status, result.message)
                showCompletionNotification(context, repo, result, strings)
            }
        }

        // Laufende Fortschritts-Benachrichtigung nach Abschluss entfernen
        notificationManager.cancel(NOTIFICATION_ID_PROGRESS)

        if ((anyFailed || hadTransientNetworkError) && !isManual) Result.retry() else Result.success()
    }

    private fun hasValidatedInternet(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return true
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    private fun showProgressNotification(repoName: String, message: String, force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!force && (now - lastProgressNotifyMs) < 1000L) {
            return
        }
        lastProgressNotifyMs = now
        val notification = NotificationCompat.Builder(context, CHANNEL_ID_PROGRESS)
            .setSmallIcon(android.R.drawable.stat_notify_sync)
            .setContentTitle("GitSync: $repoName")
            .setContentText(message)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setAutoCancel(false)
            .build()

        notificationManager.notify(NOTIFICATION_ID_PROGRESS, notification)
    }

    companion object {
        const val CHANNEL_ID_PROGRESS = "gitsyncer_progress_channel"
        const val CHANNEL_ID_COMPLETED = "gitsyncer_sync_channel"
        const val NOTIFICATION_ID_PROGRESS = 9811

        fun ensureNotificationChannels(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                val progressChannel = NotificationChannel(
                    CHANNEL_ID_PROGRESS,
                    "GitSync Hintergrund-Fortschritt",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Zeigt laufende Synchronisationsvorgänge an"
                }
                manager.createNotificationChannel(progressChannel)

                val completedChannel = NotificationChannel(
                    CHANNEL_ID_COMPLETED,
                    "GitSync Benachrichtigungen",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply {
                    description = "Benachrichtigungen über fertige Downloads, Sync-Ergebnisse und Fehler"
                }
                manager.createNotificationChannel(completedChannel)
            }
        }

        fun findLatestApk(repo: GitRepositoryConfig, downloadedPath: String?): File? {
            if (!downloadedPath.isNullOrBlank()) {
                val f = File(downloadedPath)
                if (f.exists() && f.isFile) return f
            }
            val dir = File(repo.localPath)
            if (!dir.exists() || !dir.isDirectory) return null
            return dir.listFiles()
                ?.filter { it.isFile && it.extension.equals("apk", ignoreCase = true) }
                ?.maxByOrNull { it.lastModified() }
        }

        fun isApkUpdatePending(context: Context, apkFile: File?): Boolean {
            if (apkFile == null || !apkFile.exists()) return false
            return try {
                val pm = context.packageManager
                val archiveInfo = pm.getPackageArchiveInfo(apkFile.absolutePath, 0) ?: return false
                val pkgName = archiveInfo.packageName ?: return false
                val apkVersionCode = PackageInfoCompat.getLongVersionCode(archiveInfo)
                val installedInfo = pm.getPackageInfo(pkgName, 0)
                val installedVersionCode = PackageInfoCompat.getLongVersionCode(installedInfo)
                apkVersionCode > installedVersionCode
            } catch (_: PackageManager.NameNotFoundException) {
                false
            } catch (_: Exception) {
                false
            }
        }

        fun showCompletionNotification(
            context: Context,
            repo: GitRepositoryConfig,
            result: SyncResult,
            strings: AppStrings,
            apkUpdatePending: Boolean = false
        ) {
            ensureNotificationChannels(context)
            val notificationManager =
                context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val notifId = repoNotificationId(repo.id)
            val isError = !result.success
            val apkFile = if (repo.releaseApksOnly) findLatestApk(repo, result.downloadedApkPath) else null

            val pendingIntent = if (isError) {
                val intent = Intent(context, MainActivity::class.java).apply {
                    action = "EDIT_REPO"
                    putExtra("route", "edit_repo/${repo.id}")
                    putExtra("repo_id", repo.id)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                }
                PendingIntent.getActivity(
                    context,
                    notifId + 1,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                )
            } else if (repo.releaseApksOnly) {
                if (apkFile != null && apkFile.exists()) {
                    try {
                        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile)
                        val installIntent = Intent(Intent.ACTION_VIEW).apply {
                            setDataAndType(uri, "application/vnd.android.package-archive")
                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        PendingIntent.getActivity(
                            context,
                            notifId + 2,
                            installIntent,
                            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                        )
                    } catch (_: Exception) {
                        createFolderPendingIntent(context, repo, notifId + 2)
                    }
                } else {
                    createFolderPendingIntent(context, repo, notifId + 2)
                }
            } else {
                createFolderPendingIntent(context, repo, notifId + 3)
            }

            val icon = when {
                isError -> android.R.drawable.stat_notify_error
                repo.releaseApksOnly -> android.R.drawable.stat_sys_download_done
                else -> android.R.drawable.stat_notify_sync
            }

            val apkVersionName = try {
                apkFile?.let { context.packageManager.getPackageArchiveInfo(it.absolutePath, 0)?.versionName }
            } catch (_: Exception) { null }

            val versionTag = result.releaseTag
                ?: repo.lastReleaseTag
                ?: apkVersionName?.let { if (it.startsWith("v", ignoreCase = true)) it else "v$it" }

            val title = when {
                isError -> strings.notifSyncFailedTitle.format(repo.name)
                repo.releaseApksOnly -> {
                    if (!versionTag.isNullOrBlank()) {
                        strings.notifApkDownloadedTitleWithVersion.format(repo.name, versionTag)
                    } else {
                        strings.notifApkDownloadedTitle.format(repo.name)
                    }
                }
                result.hasChanges -> strings.notifSyncedTitle.format(repo.name)
                else -> strings.notifUpToDateTitle.format(repo.name)
            }

            val text = when {
                isError -> "${result.message} • ${strings.notifTapForSettings}"
                repo.releaseApksOnly -> {
                    val apkName = apkFile?.name
                    val base = if (!result.hasChanges && apkUpdatePending) {
                        if (!versionTag.isNullOrBlank()) {
                            strings.notifReleaseDownloaded.format(versionTag)
                        } else {
                            strings.notifApkDownloaded
                        }
                    } else if (result.message.isNotBlank()) {
                        result.message
                    } else {
                        if (!versionTag.isNullOrBlank()) {
                            strings.notifReleaseDownloaded.format(versionTag)
                        } else {
                            strings.notifApkDownloaded
                        }
                    }
                    if (apkName != null && !base.contains(apkName)) {
                        "$base ($apkName) • ${strings.notifTapToInstall}"
                    } else {
                        "$base • ${strings.notifTapToInstall}"
                    }
                }
                else -> "${result.message} • ${strings.notifTapToOpenFolder}"
            }

            val builder = NotificationCompat.Builder(context, CHANNEL_ID_COMPLETED)
                .setSmallIcon(icon)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setPriority(if (isError) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
                .setAutoCancel(true)
                .setContentIntent(pendingIntent)

            if (!isError && repo.releaseApksOnly && pendingIntent != null) {
                val installLabel = if (!versionTag.isNullOrBlank()) {
                    strings.notifActionInstallWithVersion.format(versionTag)
                } else {
                    strings.notifActionInstall
                }
                builder.addAction(android.R.drawable.stat_sys_download_done, installLabel, pendingIntent)
            } else if (!isError && !repo.releaseApksOnly && pendingIntent != null) {
                builder.addAction(android.R.drawable.ic_menu_agenda, strings.notifActionOpenFolder, pendingIntent)
            } else if (isError && pendingIntent != null) {
                builder.addAction(android.R.drawable.ic_menu_preferences, strings.notifActionSettings, pendingIntent)
            }

            notificationManager.notify(notifId, builder.build())
        }

        private fun createFolderPendingIntent(
            context: Context,
            repo: GitRepositoryConfig,
            requestCode: Int
        ): PendingIntent {
            val folder = File(repo.localPath)
            if (!folder.exists()) {
                folder.mkdirs()
            }

            val primaryPrefix = "/storage/emulated/0/"
            val isPrimary = folder.absolutePath.startsWith(primaryPrefix)

            var targetIntent: Intent? = null

            if (isPrimary) {
                val relPath = Uri.encode("primary:" + folder.absolutePath.removePrefix(primaryPrefix))
                val documentsUri = Uri.parse("content://com.android.externalstorage.documents/document/$relPath")
                val viewIntent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(documentsUri, "vnd.android.document/directory")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    putExtra("org.openintents.extra.ABSOLUTE_PATH", folder.absolutePath)
                }
                if (viewIntent.resolveActivity(context.packageManager) != null) {
                    targetIntent = viewIntent
                }
            }

            if (targetIntent == null) {
                targetIntent = Intent(context, MainActivity::class.java).apply {
                    action = "OPEN_FOLDER"
                    putExtra("route", "open_folder")
                    putExtra("folder_path", folder.absolutePath)
                    putExtra("repo_id", repo.id)
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                }
            }

            return PendingIntent.getActivity(
                context,
                requestCode,
                targetIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        private fun repoNotificationId(repoId: String): Int {
            return (repoId.hashCode() and 0x3FFFFFFF) + 10000
        }
    }
}
