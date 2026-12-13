package de.fisch981.gitsyncer

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import de.fisch981.gitsyncer.model.GitRepositoryConfig
import de.fisch981.gitsyncer.model.SshKeyEntry
import de.fisch981.gitsyncer.ui.screens.RepositoryCard
import de.fisch981.gitsyncer.ui.theme.GermanStrings
import de.fisch981.gitsyncer.ui.theme.GitGreen
import de.fisch981.gitsyncer.ui.theme.GitSyncerTheme
import de.fisch981.gitsyncer.ui.theme.LocalAppStrings
import org.junit.Assume
import org.junit.Rule
import org.junit.Test

class AppScreenshotsTest {

    @get:Rule
    val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_6,
        theme = "android:Theme.Material.NoActionBar"
    )

    private fun assumeRecordMode() {
        val isRecording = System.getProperty("paparazzi.test.record") == "true"
        Assume.assumeTrue("Run via recordPaparazziDebug to regenerate screenshots", isRecording)
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Test
    fun dashboard() {
        assumeRecordMode()
        val now = 1797170400000L
        val sampleRepos = listOf(
            GitRepositoryConfig(
                id = "1",
                name = "Obsidian Vault",
                remoteUrl = "https://github.com/fisch981/obsidian-vault.git",
                localPath = "/storage/emulated/0/Documents/Notes/ObsidianVault",
                branch = "main",
                isEnabled = true,
                lastSyncStatus = "SUCCESS",
                lastSyncTimestamp = now
            ),
            GitRepositoryConfig(
                id = "2",
                name = "MinimalLauncher",
                remoteUrl = "https://github.com/fisch981/MinimalLauncher.git",
                localPath = "/storage/emulated/0/Download/GitSync/MinimalLauncher",
                releaseApksOnly = true,
                lastReleaseTag = "v1.5.2",
                isEnabled = true,
                lastSyncStatus = "SUCCESS",
                lastSyncTimestamp = now
            ),
            GitRepositoryConfig(
                id = "3",
                name = "HomeLab-Notes",
                remoteUrl = "git@github.com:fisch981/homelab-notes.git",
                localPath = "/storage/emulated/0/Documents/GitSync/HomeLab-Notes",
                branch = "main",
                isEnabled = false,
                lastSyncStatus = "IDLE",
                lastSyncTimestamp = now
            )
        )

        paparazzi.snapshot {
            GitSyncerTheme(darkTheme = true) {
                CompositionLocalProvider(LocalAppStrings provides GermanStrings) {
                    val strings = LocalAppStrings.current
                    Scaffold(
                        topBar = {
                            TopAppBar(
                                title = {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            Icons.Default.SyncAlt,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(28.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(strings.dashboardTitle, fontWeight = FontWeight.Bold)
                                    }
                                },
                                actions = {
                                    IconButton(onClick = {}) {
                                        Icon(Icons.Default.Add, contentDescription = strings.addRepository)
                                    }
                                    IconButton(onClick = {}) {
                                        Icon(Icons.Default.Sync, contentDescription = strings.syncAllActive)
                                    }
                                    IconButton(onClick = {}) {
                                        Icon(Icons.Default.VpnKey, contentDescription = strings.sshKeysTitle)
                                    }
                                    IconButton(onClick = {}) {
                                        Icon(Icons.Default.Settings, contentDescription = strings.settingsTitle)
                                    }
                                }
                            )
                        }
                    ) { padding ->
                        LazyColumn(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(padding)
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            items(sampleRepos, key = { it.id }) { repo ->
                                RepositoryCard(
                                    repo = repo,
                                    onOpen = {},
                                    onEdit = {},
                                    onToggleEnabled = {},
                                    onSync = {},
                                    onCancel = {}
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Test
    fun settings() {
        assumeRecordMode()
        paparazzi.snapshot {
            GitSyncerTheme(darkTheme = true) {
                CompositionLocalProvider(LocalAppStrings provides GermanStrings) {
                    val strings = LocalAppStrings.current
                    Scaffold(
                        topBar = {
                            TopAppBar(
                                title = { Text(strings.settingsTitle) },
                                navigationIcon = {
                                    IconButton(onClick = {}) {
                                        Icon(Icons.Default.ArrowBack, contentDescription = strings.back)
                                    }
                                }
                            )
                        }
                    ) { padding ->
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(padding)
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            // Language Card
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                            ) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.Language, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(strings.languageSectionTitle, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        FilterChip(
                                            selected = true,
                                            onClick = {},
                                            label = { Text(strings.languageSystem, fontSize = 12.sp) },
                                            leadingIcon = { Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                        )
                                        FilterChip(selected = false, onClick = {}, label = { Text(strings.languageGerman, fontSize = 12.sp) })
                                        FilterChip(selected = false, onClick = {}, label = { Text(strings.languageEnglish, fontSize = 12.sp) })
                                    }
                                }
                            }

                            // Notifications Card
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                            ) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.NotificationsActive, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(strings.notificationsSectionTitle, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                                    }
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                                            Text(strings.notifyOnlyOnChangesTitle, fontWeight = FontWeight.SemiBold)
                                            Text(
                                                strings.notifyOnlyOnChangesDesc,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Switch(checked = true, onCheckedChange = {})
                                    }
                                }
                            }

                            // GitHub Account Card
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                            ) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.AccountCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text(strings.githubAccountSectionTitle, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                                    }
                                    Surface(
                                        shape = MaterialTheme.shapes.small,
                                        color = GitGreen.copy(alpha = 0.15f),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = GitGreen, modifier = Modifier.size(20.dp))
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text("${strings.tokenValid} @fisch981", color = GitGreen, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
                                        }
                                    }
                                }
                            }

                            // About Card
                            Card(modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(strings.aboutTitle, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                                    Text("${strings.versionLabel} ${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})", style = MaterialTheme.typography.bodySmall)
                                    Text("${strings.packageNameLabel} de.fisch981.gitsyncer", style = MaterialTheme.typography.bodySmall)
                                    Text(strings.gitEngineLabel, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Test
    fun repo_detail() {
        assumeRecordMode()
        paparazzi.snapshot {
            GitSyncerTheme(darkTheme = true) {
                CompositionLocalProvider(LocalAppStrings provides GermanStrings) {
                    val strings = LocalAppStrings.current
                    Scaffold(
                        topBar = {
                            TopAppBar(
                                title = { Text("MinimalLauncher") },
                                navigationIcon = {
                                    IconButton(onClick = {}) {
                                        Icon(Icons.Default.ArrowBack, contentDescription = strings.back)
                                    }
                                },
                                actions = {
                                    IconButton(onClick = {}) {
                                        Icon(Icons.Default.Sync, contentDescription = strings.syncNow)
                                    }
                                    IconButton(onClick = {}) {
                                        Icon(Icons.Default.Edit, contentDescription = strings.edit)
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
                            TabRow(selectedTabIndex = 0) {
                                Tab(selected = true, onClick = {}, text = { Text(String.format(strings.tabReleaseApks, 1)) })
                                Tab(selected = false, onClick = {}, text = { Text(strings.tabOverview) })
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(strings.downloadedApksTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                                Card(modifier = Modifier.fillMaxWidth()) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                            Icon(Icons.Default.Android, contentDescription = null, tint = GitGreen)
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Column {
                                                Text("MinimalLauncher-release.apk", fontWeight = FontWeight.SemiBold)
                                                Text("v1.5.2 • 8.4 MB", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                        }
                                        Button(onClick = {}) {
                                            Text(strings.installApk)
                                        }
                                    }
                                }

                                HorizontalDivider()
                                Text(strings.availableReleasesTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

                                listOf("v1.5.2" to "2026-12-13", "v1.5.1" to "2026-12-12").forEach { (tag, date) ->
                                    Card(modifier = Modifier.fillMaxWidth()) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().padding(14.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column {
                                                Text(tag, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                                                Text(date, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                            OutlinedButton(onClick = {}) {
                                                Text(if (tag == "v1.5.2") strings.downloadAgain else strings.downloadAction)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Test
    fun ssh_keys() {
        assumeRecordMode()
        val keys = listOf(
            SshKeyEntry(
                id = "1",
                name = "GitHub Mobile",
                publicKey = "ssh-ed25519 AAAAC3NzaC1lZDI1NTE5AAAAIExampleKeyForGitSyncerScreenshots fisch981",
                privateKey = "",
                keyType = "Ed25519"
            ),
            SshKeyEntry(
                id = "2",
                name = "GitLab Work",
                publicKey = "ssh-rsa AAAAB3NzaC1yc2EAAAADAQABAAACAQExampleWorkKeyForGitSyncer fisch981",
                privateKey = "",
                keyType = "RSA 4096"
            )
        )

        paparazzi.snapshot {
            GitSyncerTheme(darkTheme = true) {
                CompositionLocalProvider(LocalAppStrings provides GermanStrings) {
                    val strings = LocalAppStrings.current
                    Scaffold(
                        topBar = {
                            TopAppBar(
                                title = { Text(strings.sshKeysTitle) },
                                navigationIcon = {
                                    IconButton(onClick = {}) {
                                        Icon(Icons.Default.ArrowBack, contentDescription = strings.back)
                                    }
                                }
                            )
                        }
                    ) { padding ->
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(padding)
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(onClick = {}, modifier = Modifier.weight(1f)) {
                                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(strings.generateSshKey, maxLines = 1)
                                }
                                OutlinedButton(onClick = {}, modifier = Modifier.weight(1f)) {
                                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(strings.importSshKey, maxLines = 1)
                                }
                            }

                            keys.forEach { key ->
                                Card(modifier = Modifier.fillMaxWidth()) {
                                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Icon(Icons.Default.VpnKey, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Column {
                                                    Text(key.name, fontWeight = FontWeight.Bold)
                                                    Text(key.keyType, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                }
                                            }
                                            Row {
                                                IconButton(onClick = {}) {
                                                    Icon(Icons.Default.ContentCopy, contentDescription = strings.copy)
                                                }
                                                IconButton(onClick = {}) {
                                                    Icon(Icons.Default.DeleteOutline, contentDescription = strings.delete, tint = MaterialTheme.colorScheme.error)
                                                }
                                            }
                                        }
                                        Text(
                                            text = key.publicKey,
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 11.sp,
                                            maxLines = 2,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
