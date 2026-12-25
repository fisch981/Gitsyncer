package de.fisch981.gitsyncer.ui.screens

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import de.fisch981.gitsyncer.data.GitHubApiClient
import de.fisch981.gitsyncer.data.GitHubRelease
import de.fisch981.gitsyncer.data.RepositoryStore
import de.fisch981.gitsyncer.git.GitManager
import de.fisch981.gitsyncer.model.*
import de.fisch981.gitsyncer.sync.SyncForegroundService
import de.fisch981.gitsyncer.ui.components.FillProgressButton
import de.fisch981.gitsyncer.ui.components.GlidePillSegmentedControl
import de.fisch981.gitsyncer.ui.components.SkeletonCardList
import de.fisch981.gitsyncer.ui.components.SquashSwitch
import de.fisch981.gitsyncer.ui.theme.AppStrings
import de.fisch981.gitsyncer.ui.theme.GitGreen
import de.fisch981.gitsyncer.ui.theme.GitOrange
import de.fisch981.gitsyncer.ui.theme.GitRed
import de.fisch981.gitsyncer.ui.theme.LocalAppStrings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

private fun installApkFile(context: Context, apkFile: File, strings: AppStrings) {
    if (!apkFile.exists()) {
        Toast.makeText(context, strings.apkFileNotFound, Toast.LENGTH_SHORT).show()
        return
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
        Toast.makeText(context, strings.allowInstallFromSource, Toast.LENGTH_LONG).show()
        val permIntent = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.parse("package:${context.packageName}")
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(permIntent)
        return
    }
    try {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile)
        val installIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(installIntent)
    } catch (e: Exception) {
        Toast.makeText(context, String.format(strings.installFailed, e.localizedMessage), Toast.LENGTH_LONG).show()
    }
}

private fun formatFileSizeMb(bytes: Long): String {
    val mb = bytes / (1024.0 * 1024.0)
    return String.format(Locale.getDefault(), "%.1f MB", mb)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RepoDetailScreen(
    repoId: String,
    onNavigateBack: () -> Unit,
    onEditRepo: () -> Unit
) {
    val context = LocalContext.current
    val appContext = remember(context) { context.applicationContext }
    val coroutineScope = rememberCoroutineScope()
    val repoStore = remember { RepositoryStore.getInstance(appContext) }
    val gitManager = remember { GitManager(appContext) }
    val githubApi = remember { GitHubApiClient() }
    val strings = LocalAppStrings.current

    val repoList by repoStore.repositories.collectAsState()
    val syncProgressMap by repoStore.syncProgress.collectAsState()
    val repo = repoList.firstOrNull { it.id == repoId }

    if (repo == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(strings.repoNotFound)
        }
        return
    }

    var selectedTabIndex by remember { mutableIntStateOf(0) }
    var changes by remember { mutableStateOf<List<FileChange>>(emptyList()) }
    var commits by remember { mutableStateOf<List<CommitInfo>>(emptyList()) }
    var localApks by remember { mutableStateOf<List<File>>(emptyList()) }
    var releases by remember { mutableStateOf<List<GitHubRelease>>(emptyList()) }
    var isFetchingReleases by remember { mutableStateOf(false) }
    var releaseError by remember { mutableStateOf<String?>(null) }
    var showCleanupConfirm by remember { mutableStateOf(false) }

    var isLoading by remember { mutableStateOf(false) }
    var isSyncActionRunning by remember { mutableStateOf(false) }
    var isCommitPushing by remember { mutableStateOf(false) }
    var downloadingReleaseId by remember { mutableStateOf<Long?>(null) }
    var activeSyncJob by remember { mutableStateOf<kotlinx.coroutines.Job?>(null) }
    var commitMessage by remember { mutableStateOf("") }

    // Diff Dialog state
    var selectedDiffFile by remember { mutableStateOf<FileChange?>(null) }
    var diffContent by remember { mutableStateOf("") }
    var isDiffLoading by remember { mutableStateOf(false) }

    fun refreshReleases(targetRepo: GitRepositoryConfig) {
        val parsed = GitHubApiClient.parseOwnerAndRepo(targetRepo.remoteUrl)
        if (parsed == null) {
            releases = emptyList()
            releaseError = strings.error
            return
        }
        coroutineScope.launch {
            isFetchingReleases = true
            releaseError = null
            val token = gitManager.resolveGitHubToken(targetRepo)
            val res = githubApi.listReleases(parsed.first, parsed.second, token, 15)
            isFetchingReleases = false
            res.onSuccess { list ->
                releases = list
            }.onFailure { err ->
                releaseError = err.localizedMessage ?: strings.error
            }
        }
    }

    fun refreshData() {
        val latest = repoStore.getRepository(repo.id) ?: repo
        coroutineScope.launch {
            isLoading = true
            withContext(Dispatchers.IO) {
                if (latest.releaseApksOnly) {
                    localApks = gitManager.getLocalApkFiles(latest.localPath)
                    changes = emptyList()
                    commits = emptyList()
                } else {
                    changes = gitManager.getStatus(latest)
                    commits = gitManager.getLog(latest, 30)
                }
            }
            isLoading = false
        }
        if (latest.releaseApksOnly) {
            refreshReleases(latest)
        }
    }

    val repoProgress = syncProgressMap[repo.id]
    val isRepoRunning = repo.lastSyncStatus == "RUNNING" || repoProgress != null

    fun cancelCurrentSync() {
        activeSyncJob?.cancel()
        activeSyncJob = null
        SyncForegroundService.cancelRepoTask(appContext, repo.id, repo.localPath)
        isLoading = false
        isSyncActionRunning = false
        isCommitPushing = false
        downloadingReleaseId = null
        repoStore.updateRepoSyncStatus(repo.id, "CANCELLED", strings.syncAbortedByUser)
        Toast.makeText(appContext, strings.statusCancelled, Toast.LENGTH_SHORT).show()
        refreshData()
    }

    LaunchedEffect(repo.releaseApksOnly) {
        if (repo.releaseApksOnly && selectedTabIndex > 1) {
            selectedTabIndex = 0
        }
    }

    LaunchedEffect(repoId, repo.releaseApksOnly) {
        refreshData()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(repo.name)
                        if (!repo.isEnabled) {
                            Spacer(modifier = Modifier.width(8.dp))
                            Surface(
                                shape = MaterialTheme.shapes.extraSmall,
                                color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.8f)
                            ) {
                                Text(
                                    text = strings.repoPausedBadge,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.Default.ArrowBack, contentDescription = strings.back)
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            val newState = repoStore.toggleRepositoryEnabled(repo.id)
                            val msg = if (newState) "${repo.name}: ${strings.statusSuccess}" else "${repo.name}: ${strings.repoPausedBadge}"
                            Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                        }
                    ) {
                        Icon(
                            if (repo.isEnabled) Icons.Default.PauseCircleOutline else Icons.Default.PlayCircleOutline,
                            contentDescription = if (repo.isEnabled) strings.pauseSync else strings.resumeSync,
                            tint = if (repo.isEnabled) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary
                        )
                    }
                    if (isLoading || isRepoRunning) {
                        IconButton(
                            onClick = { cancelCurrentSync() }
                        ) {
                            Icon(Icons.Default.Close, contentDescription = strings.cancel, tint = MaterialTheme.colorScheme.error)
                        }
                    } else {
                        IconButton(
                            onClick = {
                                activeSyncJob = SyncForegroundService.launchRepoTask(appContext, repo.id) {
                                    GitManager.resetCancelFlag(repo.id)
                                    isLoading = true
                                    repoStore.updateRepoSyncStatus(repo.id, "RUNNING")
                                    val result = withContext(Dispatchers.IO) {
                                        gitManager.sync(repo)
                                    }
                                    isLoading = false
                                    activeSyncJob = null
                                    val current = repoStore.getRepository(repo.id)
                                    if (current?.lastSyncStatus == "CANCELLED" || GitManager.isSyncCancelled(repo.id)) {
                                        refreshData()
                                        return@launchRepoTask
                                    }
                                    if (result.success) {
                                        repoStore.updateRepoSyncStatus(repo.id, "SUCCESS")
                                        val okMsg = if (repo.releaseApksOnly) result.message else strings.statusSuccess
                                        Toast.makeText(appContext, okMsg, Toast.LENGTH_SHORT).show()
                                    } else {
                                        val status = if (result.conflicts.isNotEmpty()) "CONFLICT" else if (result.message.contains("abgebrochen", ignoreCase = true)) "CANCELLED" else "FAILED"
                                        repoStore.updateRepoSyncStatus(repo.id, status, result.message)
                                        Toast.makeText(appContext, "${strings.warning}: ${result.message}", Toast.LENGTH_LONG).show()
                                    }
                                    refreshData()
                                }
                            }
                        ) {
                            Icon(
                                if (repo.releaseApksOnly) Icons.Default.Download else Icons.Default.Sync,
                                contentDescription = if (repo.releaseApksOnly) strings.releaseDownload else strings.syncNow
                            )
                        }
                    }
                    IconButton(onClick = onEditRepo) {
                        Icon(Icons.Default.Settings, contentDescription = strings.settingsTitle)
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            if (repo.releaseApksOnly) {
                GlidePillSegmentedControl(
                    options = listOf(
                        String.format(strings.tabReleaseApks, localApks.size),
                        strings.tabOverview
                    ),
                    selectedIndex = selectedTabIndex.coerceIn(0, 1),
                    onSelect = { selectedTabIndex = it },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    compact = true
                )
            } else {
                GlidePillSegmentedControl(
                    options = listOf(
                        String.format(strings.tabChanges, changes.size),
                        String.format(strings.tabHistory, commits.size),
                        strings.tabOverview
                    ),
                    selectedIndex = selectedTabIndex.coerceIn(0, 2),
                    onSelect = { selectedTabIndex = it },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    compact = true
                )
            }

            if (isLoading || isFetchingReleases) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            if (repo.releaseApksOnly) {
                when (selectedTabIndex.coerceIn(0, 1)) {
                    0 -> {
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            item {
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = CardDefaults.cardColors(
                                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                                    )
                                ) {
                                    Column(
                                        modifier = Modifier.padding(16.dp),
                                        verticalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                strings.downloadedApksTitle,
                                                fontWeight = FontWeight.Bold,
                                                style = MaterialTheme.typography.titleMedium
                                            )
                                            if (!repo.lastReleaseTag.isNullOrBlank()) {
                                                Surface(
                                                    shape = MaterialTheme.shapes.extraSmall,
                                                    color = MaterialTheme.colorScheme.primaryContainer
                                                ) {
                                                    Text(
                                                        text = repo.lastReleaseTag,
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                        }

                                        if (localApks.isEmpty()) {
                                            Text(
                                                String.format(strings.noLocalApksHint, repo.localPath),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        } else {
                                            val sdf = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault())
                                            localApks.forEach { apkFile ->
                                                Card(modifier = Modifier.fillMaxWidth()) {
                                                    Row(
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .padding(12.dp),
                                                        horizontalArrangement = Arrangement.SpaceBetween,
                                                        verticalAlignment = Alignment.CenterVertically
                                                    ) {
                                                        Column(modifier = Modifier.weight(1f)) {
                                                            Text(
                                                                apkFile.name,
                                                                fontWeight = FontWeight.SemiBold,
                                                                style = MaterialTheme.typography.bodyMedium,
                                                                maxLines = 1,
                                                                overflow = TextOverflow.Ellipsis
                                                            )
                                                            Text(
                                                                "${formatFileSizeMb(apkFile.length())} · ${sdf.format(Date(apkFile.lastModified()))}",
                                                                style = MaterialTheme.typography.bodySmall,
                                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                                            )
                                                        }
                                                        Spacer(modifier = Modifier.width(8.dp))
                                                        Button(
                                                            onClick = { installApkFile(context, apkFile, strings) },
                                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                                        ) {
                                                            Icon(Icons.Default.Android, contentDescription = null, modifier = Modifier.size(16.dp))
                                                            Spacer(modifier = Modifier.width(4.dp))
                                                            Text(strings.installApk)
                                                        }
                                                    }
                                                }
                                            }
                                        }

                                        val isLatestRunning = isRepoRunning && repoProgress?.releaseId == null && downloadingReleaseId == null
                                        FillProgressButton(
                                            isRunning = isLatestRunning,
                                            progress = if (isLatestRunning) repoProgress?.percent else null,
                                            idleIcon = Icons.Default.CloudDownload,
                                            idleText = strings.checkAndDownloadLatestRelease,
                                            modifier = Modifier.fillMaxWidth(),
                                            enabled = !isRepoRunning || isLatestRunning,
                                            onClick = {
                                                if (isLatestRunning) {
                                                    cancelCurrentSync()
                                                } else {
                                                    activeSyncJob = SyncForegroundService.launchRepoTask(appContext, repo.id) {
                                                        GitManager.resetCancelFlag(repo.id)
                                                        isLoading = true
                                                        isSyncActionRunning = true
                                                        repoStore.updateRepoSyncStatus(repo.id, "RUNNING")
                                                        val res = withContext(Dispatchers.IO) {
                                                            gitManager.sync(repo)
                                                        }
                                                        isSyncActionRunning = false
                                                        isLoading = false
                                                        activeSyncJob = null
                                                        if (res.success) {
                                                            repoStore.updateRepoSyncStatus(repo.id, "SUCCESS")
                                                            Toast.makeText(appContext, res.message, Toast.LENGTH_SHORT).show()
                                                        } else {
                                                            val st = if (res.message.contains("abgebrochen", ignoreCase = true)) "CANCELLED" else "FAILED"
                                                            repoStore.updateRepoSyncStatus(repo.id, st, res.message)
                                                            Toast.makeText(appContext, "${strings.error}: ${res.message}", Toast.LENGTH_LONG).show()
                                                        }
                                                        refreshData()
                                                    }
                                                }
                                            }
                                        )
                                    }
                                }
                            }

                            item {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        strings.availableReleasesTitle,
                                        fontWeight = FontWeight.Bold,
                                        style = MaterialTheme.typography.titleMedium
                                    )
                                    IconButton(
                                        onClick = { refreshReleases(repo) },
                                        enabled = !isFetchingReleases
                                    ) {
                                        Icon(Icons.Default.Refresh, contentDescription = strings.refresh)
                                    }
                                }
                            }

                            if (!releaseError.isNullOrBlank()) {
                                item {
                                    Card(
                                        modifier = Modifier.fillMaxWidth(),
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                                    ) {
                                        Text(
                                            text = releaseError!!,
                                            color = MaterialTheme.colorScheme.onErrorContainer,
                                            style = MaterialTheme.typography.bodySmall,
                                            modifier = Modifier.padding(12.dp)
                                        )
                                    }
                                }
                            } else if (isFetchingReleases && releases.isEmpty()) {
                                item {
                                    SkeletonCardList(count = 3)
                                }
                            } else if (!isFetchingReleases && releases.isEmpty()) {
                                item {
                                    Text(
                                        strings.noReleasesFound,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            items(releases, key = { it.id }) { release ->
                                val apkAssets = release.assets.filter { it.name.endsWith(".apk", ignoreCase = true) }
                                val datePart = (release.published_at ?: release.created_at ?: "").take(10)
                                Card(modifier = Modifier.fillMaxWidth()) {
                                    Column(
                                        modifier = Modifier.padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                                modifier = Modifier.weight(1f)
                                            ) {
                                                Surface(
                                                    shape = MaterialTheme.shapes.extraSmall,
                                                    color = MaterialTheme.colorScheme.primaryContainer
                                                ) {
                                                    Text(
                                                        text = release.tag_name,
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }
                                                if (!release.name.isNullOrBlank() && release.name != release.tag_name) {
                                                    Text(
                                                        text = release.name,
                                                        fontWeight = FontWeight.SemiBold,
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                            if (datePart.isNotBlank()) {
                                                Text(
                                                    text = datePart,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }

                                        if (!release.body.isNullOrBlank()) {
                                            Text(
                                                text = release.body.trim(),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 3,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }

                                        if (apkAssets.isEmpty()) {
                                            Text(
                                                strings.noApksInRelease,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.outline
                                            )
                                        } else {
                                            HorizontalDivider()
                                            apkAssets.forEach { asset ->
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            asset.name,
                                                            style = MaterialTheme.typography.bodySmall,
                                                            fontWeight = FontWeight.Medium,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        Text(
                                                            formatFileSizeMb(asset.size),
                                                            style = MaterialTheme.typography.labelSmall,
                                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                                        )
                                                    }
                                                    Spacer(modifier = Modifier.width(8.dp))
                                                    val isThisReleaseRunning = isRepoRunning && (repoProgress?.releaseId == release.id || downloadingReleaseId == release.id)
                                                    FillProgressButton(
                                                        isRunning = isThisReleaseRunning,
                                                        progress = if (isThisReleaseRunning) repoProgress?.percent else null,
                                                        idleIcon = Icons.Default.Download,
                                                        idleText = strings.downloadAction,
                                                        outlined = true,
                                                        enabled = !isRepoRunning || isThisReleaseRunning,
                                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                                        onClick = {
                                                            if (isThisReleaseRunning) {
                                                                cancelCurrentSync()
                                                            } else {
                                                                activeSyncJob = SyncForegroundService.launchRepoTask(appContext, repo.id) {
                                                                    GitManager.resetCancelFlag(repo.id)
                                                                    isLoading = true
                                                                    downloadingReleaseId = release.id
                                                                    repoStore.updateRepoSyncStatus(repo.id, "RUNNING")
                                                                    val res = withContext(Dispatchers.IO) {
                                                                        gitManager.downloadSpecificReleaseApks(repo, release)
                                                                    }
                                                                    downloadingReleaseId = null
                                                                    isLoading = false
                                                                    activeSyncJob = null
                                                                    if (res.success) {
                                                                        repoStore.updateRepoSyncStatus(repo.id, "SUCCESS")
                                                                        Toast.makeText(appContext, res.message, Toast.LENGTH_SHORT).show()
                                                                    } else {
                                                                        val st = if (res.message.contains("abgebrochen", ignoreCase = true)) "CANCELLED" else "FAILED"
                                                                        repoStore.updateRepoSyncStatus(repo.id, st, res.message)
                                                                        Toast.makeText(appContext, "${strings.error}: ${res.message}", Toast.LENGTH_LONG).show()
                                                                    }
                                                                    withContext(Dispatchers.IO) {
                                                                        localApks = gitManager.getLocalApkFiles(repo.localPath)
                                                                    }
                                                                }
                                                            }
                                                        }
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    1 -> {
                        val scrollState = rememberScrollState()
                        val hasLegacyGitDir = File(repo.localPath, ".git").exists()
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(scrollState)
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Card(modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(strings.configDetails, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                                    HorizontalDivider()
                                    DetailRow(strings.detailStatus, if (repo.isEnabled) strings.active else strings.statusPaused)
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(strings.repoActive, fontWeight = FontWeight.Medium)
                                        SquashSwitch(
                                            checked = repo.isEnabled,
                                            onCheckedChange = { repoStore.toggleRepositoryEnabled(repo.id) }
                                        )
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(strings.releaseApksOnlyLabel, fontWeight = FontWeight.Medium)
                                        SquashSwitch(
                                            checked = repo.releaseApksOnly,
                                            onCheckedChange = { repoStore.toggleReleaseApksOnly(repo.id) }
                                        )
                                    }
                                    HorizontalDivider()
                                    DetailRow(strings.detailMode, strings.detailModeApksOnly)
                                    DetailRow(strings.detailLoadedRelease, repo.lastReleaseTag ?: strings.lastSyncNever)
                                    DetailRow(strings.detailRemoteUrl, repo.remoteUrl)
                                    DetailRow(strings.detailLocalPath, repo.localPath)
                                    DetailRow(strings.detailSyncInterval, "${repo.syncIntervalMinutes}m")
                                    DetailRow(strings.detailAutoSync, if (repo.autoSyncEnabled) strings.yes else strings.no)
                                }
                            }

                            Button(
                                onClick = onEditRepo,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.Edit, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(strings.editRepoConfig)
                            }

                            OutlinedButton(
                                onClick = {
                                    activeSyncJob = SyncForegroundService.launchRepoTask(appContext, repo.id) {
                                        GitManager.resetCancelFlag(repo.id)
                                        isLoading = true
                                        repoStore.updateRepoSyncStatus(repo.id, "RUNNING")
                                        val res = withContext(Dispatchers.IO) {
                                            gitManager.forceSyncReleaseApks(repo)
                                        }
                                        isLoading = false
                                        activeSyncJob = null
                                        if (res.success) {
                                            repoStore.updateRepoSyncStatus(repo.id, "SUCCESS")
                                            Toast.makeText(appContext, res.message, Toast.LENGTH_SHORT).show()
                                        } else {
                                            repoStore.updateRepoSyncStatus(repo.id, "FAILED", res.message)
                                            Toast.makeText(appContext, "${strings.error}: ${res.message}", Toast.LENGTH_LONG).show()
                                        }
                                        refreshData()
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                                enabled = !isLoading
                            ) {
                                Icon(Icons.Default.CloudDownload, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(strings.forceRedownloadRelease)
                            }

                            if (hasLegacyGitDir) {
                                OutlinedButton(
                                    onClick = { showCleanupConfirm = true },
                                    modifier = Modifier.fillMaxWidth(),
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                                ) {
                                    Icon(Icons.Default.DeleteOutline, contentDescription = null)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text(strings.cleanOldGitFiles)
                                }
                            }
                        }
                    }
                }
            } else {
                when (selectedTabIndex) {
                    0 -> {
                        // Status & Changes Tab
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(16.dp)
                        ) {
                            // Quick Commit Box
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = commitMessage,
                                        onValueChange = { commitMessage = it },
                                        label = { Text(strings.commitMessagePlaceholder) },
                                        placeholder = { Text(strings.commitMessagePlaceholder) },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        val isPushRunning = isCommitPushing || isRepoRunning
                                        FillProgressButton(
                                            isRunning = isPushRunning,
                                            progress = if (isPushRunning) repoProgress?.percent else null,
                                            idleIcon = Icons.Default.Upload,
                                            idleText = strings.commitAndPush,
                                            modifier = Modifier.weight(1f),
                                            enabled = (!isLoading && changes.isNotEmpty()) || isPushRunning,
                                            onClick = {
                                                if (isPushRunning) {
                                                    cancelCurrentSync()
                                                    return@FillProgressButton
                                                }
                                                if (commitMessage.isBlank()) {
                                                    Toast.makeText(context, strings.pleaseEnterCommitMessage, Toast.LENGTH_SHORT).show()
                                                    return@FillProgressButton
                                                }
                                                SyncForegroundService.launchRepoTask(appContext, repo.id) {
                                                    GitManager.resetCancelFlag(repo.id)
                                                    isLoading = true
                                                    isCommitPushing = true
                                                    val res = withContext(Dispatchers.IO) {
                                                        val tempRepo = repo.copy(autoCommitMessage = commitMessage)
                                                        gitManager.sync(tempRepo)
                                                    }
                                                    isCommitPushing = false
                                                    isLoading = false
                                                    val current = repoStore.getRepository(repo.id)
                                                    if (current?.lastSyncStatus == "CANCELLED" || GitManager.isSyncCancelled(repo.id)) {
                                                        refreshData()
                                                        return@launchRepoTask
                                                    }
                                                    if (res.success) {
                                                        commitMessage = ""
                                                        Toast.makeText(appContext, strings.commitAndPushSuccess, Toast.LENGTH_SHORT).show()
                                                        refreshData()
                                                    } else {
                                                        Toast.makeText(appContext, "${strings.error}: ${res.message}", Toast.LENGTH_LONG).show()
                                                    }
                                                }
                                            }
                                        )

                                        OutlinedButton(
                                            onClick = { refreshData() },
                                            enabled = !isLoading
                                        ) {
                                            Icon(Icons.Default.Refresh, contentDescription = strings.refresh)
                                        }
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(12.dp))

                            if (isLoading && changes.isEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f)
                                ) {
                                    SkeletonCardList(count = 3)
                                }
                            } else if (changes.isEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .weight(1f),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Icon(
                                            Icons.Default.CheckCircle,
                                            contentDescription = null,
                                            tint = GitGreen,
                                            modifier = Modifier.size(48.dp)
                                        )
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Text(strings.workingTreeClean, fontWeight = FontWeight.SemiBold)
                                        Text(strings.workingTreeCleanDesc, style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            } else {
                                LazyColumn(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    items(changes) { change ->
                                        val (badgeColor, badgeText) = when (change.changeType) {
                                            ChangeType.MODIFIED -> GitOrange to "MOD"
                                            ChangeType.ADDED -> GitGreen to "ADD"
                                            ChangeType.DELETED -> GitRed to "DEL"
                                            ChangeType.UNTRACKED -> MaterialTheme.colorScheme.primary to "UNT"
                                            ChangeType.CONFLICT -> GitRed to "CONFLICT"
                                        }

                                        Card(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable {
                                                    selectedDiffFile = change
                                                    isDiffLoading = true
                                                    coroutineScope.launch {
                                                        diffContent = withContext(Dispatchers.IO) {
                                                            gitManager.getDiff(repo, change.path)
                                                        }
                                                        isDiffLoading = false
                                                    }
                                                }
                                        ) {
                                            Row(
                                                modifier = Modifier
                                                    .padding(12.dp)
                                                    .fillMaxWidth(),
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Row(
                                                    modifier = Modifier.weight(1f),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Surface(
                                                        color = badgeColor.copy(alpha = 0.2f),
                                                        shape = MaterialTheme.shapes.small
                                                    ) {
                                                        Text(
                                                            text = badgeText,
                                                            color = badgeColor,
                                                            fontWeight = FontWeight.Bold,
                                                            fontSize = 10.sp,
                                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                        )
                                                    }
                                                    Spacer(modifier = Modifier.width(10.dp))
                                                    Text(
                                                        text = change.path,
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        fontFamily = FontFamily.Monospace,
                                                        maxLines = 1
                                                    )
                                                }

                                                Icon(
                                                    Icons.Default.ChevronRight,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    1 -> {
                        // Commit History Tab
                        if (isLoading && commits.isEmpty()) {
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(16.dp)
                            ) {
                                SkeletonCardList(count = 4)
                            }
                        } else if (commits.isEmpty()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(16.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(strings.noCommitHistory)
                            }
                        } else {
                            LazyColumn(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(commits) { commit ->
                                    val dateStr = SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault())
                                        .format(Date(commit.timestamp))

                                    Card(modifier = Modifier.fillMaxWidth()) {
                                        Column(modifier = Modifier.padding(12.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween
                                            ) {
                                                Text(
                                                    commit.shortId,
                                                    fontFamily = FontFamily.Monospace,
                                                    color = MaterialTheme.colorScheme.primary,
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 12.sp
                                                )
                                                Text(
                                                    dateStr,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            Spacer(modifier = Modifier.height(4.dp))
                                            Text(
                                                commit.message,
                                                fontWeight = FontWeight.SemiBold,
                                                style = MaterialTheme.typography.bodyMedium
                                            )
                                            Spacer(modifier = Modifier.height(2.dp))
                                            Text(
                                                commit.author,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    2 -> {
                        // Overview Tab
                        val scrollState = rememberScrollState()
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .verticalScroll(scrollState)
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Card(modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(strings.configDetails, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                                    HorizontalDivider()
                                    DetailRow(strings.detailStatus, if (repo.isEnabled) strings.active else strings.statusPaused)
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(strings.repoActive, fontWeight = FontWeight.Medium)
                                        SquashSwitch(
                                            checked = repo.isEnabled,
                                            onCheckedChange = {
                                                repoStore.toggleRepositoryEnabled(repo.id)
                                            }
                                        )
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(strings.releaseApksOnlyLabel, fontWeight = FontWeight.Medium)
                                        SquashSwitch(
                                            checked = repo.releaseApksOnly,
                                            onCheckedChange = {
                                                repoStore.toggleReleaseApksOnly(repo.id)
                                            }
                                        )
                                    }
                                    HorizontalDivider()
                                    DetailRow(strings.detailMode, strings.detailModeFullRepo)
                                    DetailRow(strings.detailRemoteUrl, repo.remoteUrl)
                                    DetailRow(strings.detailBranch, repo.branch)
                                    DetailRow(strings.detailLocalPath, repo.localPath)
                                    DetailRow(strings.detailAuthType, repo.authType.name)
                                    DetailRow(strings.detailSyncInterval, "${repo.syncIntervalMinutes}m")
                                    DetailRow(strings.detailAutoSync, if (repo.autoSyncEnabled) strings.yes else strings.no)
                                    DetailRow(strings.detailSyncDirection, repo.syncDirection.name)
                                    DetailRow(strings.detailCommitAuthor, "${repo.authorName} <${repo.authorEmail}>")
                                }
                            }

                            Button(
                                onClick = onEditRepo,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.Edit, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(strings.editRepoConfig)
                            }

                            OutlinedButton(
                                onClick = {
                                    coroutineScope.launch {
                                        isLoading = true
                                        val res = withContext(Dispatchers.IO) {
                                            gitManager.restoreMissingFiles(repo)
                                        }
                                        isLoading = false
                                        if (res.success) {
                                            repoStore.updateRepoSyncStatus(repo.id, "SUCCESS")
                                            Toast.makeText(context, strings.restoreMissingFilesSuccess, Toast.LENGTH_SHORT).show()
                                        } else {
                                            repoStore.updateRepoSyncStatus(repo.id, "FAILED", res.message)
                                            Toast.makeText(context, "${strings.error}: ${res.message}", Toast.LENGTH_LONG).show()
                                        }
                                        refreshData()
                                    }
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Icon(Icons.Default.Download, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(strings.restoreMissingFiles)
                            }

                            OutlinedButton(
                                onClick = {
                                    activeSyncJob = SyncForegroundService.launchRepoTask(appContext, repo.id) {
                                        GitManager.resetCancelFlag(repo.id)
                                        isLoading = true
                                        repoStore.updateRepoSyncStatus(repo.id, "RUNNING")
                                        val res = withContext(Dispatchers.IO) {
                                            gitManager.recloneRepository(repo)
                                        }
                                        isLoading = false
                                        activeSyncJob = null
                                        val current = repoStore.getRepository(repo.id)
                                        if (current?.lastSyncStatus == "CANCELLED" || GitManager.isSyncCancelled(repo.id)) {
                                            refreshData()
                                            return@launchRepoTask
                                        }
                                        if (res.success) {
                                            repoStore.updateRepoSyncStatus(repo.id, "SUCCESS")
                                            Toast.makeText(appContext, strings.cleanRecloneSuccess, Toast.LENGTH_SHORT).show()
                                        } else {
                                            repoStore.updateRepoSyncStatus(repo.id, "FAILED", res.message)
                                            Toast.makeText(appContext, "${strings.error}: ${res.message}", Toast.LENGTH_LONG).show()
                                        }
                                        refreshData()
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
                            ) {
                                Icon(Icons.Default.Refresh, contentDescription = null)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(strings.cleanReclone)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCleanupConfirm) {
        AlertDialog(
            onDismissRequest = { showCleanupConfirm = false },
            title = { Text(strings.cleanOldGitFiles) },
            text = {
                Text(String.format(strings.cleanOldGitFilesDesc, repo.localPath))
            },
            confirmButton = {
                Button(
                    onClick = {
                        showCleanupConfirm = false
                        coroutineScope.launch {
                            isLoading = true
                            val res = withContext(Dispatchers.IO) {
                                gitManager.cleanupLegacyGitRepoFiles(repo)
                            }
                            isLoading = false
                            Toast.makeText(context, res.message, Toast.LENGTH_SHORT).show()
                            refreshData()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                ) {
                    Text(strings.cleanUp)
                }
            },
            dismissButton = {
                TextButton(onClick = { showCleanupConfirm = false }) {
                    Text(strings.cancel)
                }
            }
        )
    }

    // Diff Dialog
    if (selectedDiffFile != null) {
        val file = selectedDiffFile!!
        DiffViewerDialog(
            filePath = file.path,
            diffText = if (isDiffLoading) strings.diffLoading else diffContent,
            isConflict = file.changeType == ChangeType.CONFLICT,
            onDismiss = { selectedDiffFile = null },
            onResolveConflict = { useLocal ->
                coroutineScope.launch {
                    val resolved = withContext(Dispatchers.IO) {
                        gitManager.resolveConflict(repo, file.path, useLocal)
                    }
                    if (resolved) {
                        Toast.makeText(context, strings.conflictResolved, Toast.LENGTH_SHORT).show()
                        selectedDiffFile = null
                        refreshData()
                    }
                }
            },
            isLoading = isDiffLoading
        )
    }
}

@Composable
fun DetailRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        Text(value, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.bodySmall)
    }
}
