package de.fisch981.gitsyncer.data

import android.content.Context
import android.content.SharedPreferences
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import de.fisch981.gitsyncer.model.GitRepositoryConfig
import de.fisch981.gitsyncer.model.SshKeyEntry
import de.fisch981.gitsyncer.model.SyncProgressState
import de.fisch981.gitsyncer.sync.SyncScheduler
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class RepositoryStore(private val context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("gitsyncer_prefs", Context.MODE_PRIVATE)
    private val gson = Gson()

    private val _repositories = MutableStateFlow<List<GitRepositoryConfig>>(emptyList())
    val repositories: StateFlow<List<GitRepositoryConfig>> = _repositories.asStateFlow()

    private val _sshKeys = MutableStateFlow<List<SshKeyEntry>>(emptyList())
    val sshKeys: StateFlow<List<SshKeyEntry>> = _sshKeys.asStateFlow()

    private val _githubToken = MutableStateFlow("")
    val githubToken: StateFlow<String> = _githubToken.asStateFlow()

    private val _githubUser = MutableStateFlow("")
    val githubUser: StateFlow<String> = _githubUser.asStateFlow()

    private val defaultStoragePath = "${android.os.Environment.getExternalStorageDirectory().absolutePath}/Documents/GitSync"
    private val _defaultBaseDir = MutableStateFlow(defaultStoragePath)
    val defaultBaseDir: StateFlow<String> = _defaultBaseDir.asStateFlow()

    private val _appLanguage = MutableStateFlow("system")
    val appLanguage: StateFlow<String> = _appLanguage.asStateFlow()

    private val _notifyOnlyOnChanges = MutableStateFlow(true)
    val notifyOnlyOnChanges: StateFlow<Boolean> = _notifyOnlyOnChanges.asStateFlow()

    private val _syncProgress = MutableStateFlow<Map<String, SyncProgressState>>(emptyMap())
    val syncProgress: StateFlow<Map<String, SyncProgressState>> = _syncProgress.asStateFlow()

    init {
        loadRepositories()
        loadSshKeys()
        loadGlobalSettings()
    }

    private fun loadGlobalSettings() {
        _githubToken.value = prefs.getString(KEY_GITHUB_TOKEN, "") ?: ""
        _githubUser.value = prefs.getString(KEY_GITHUB_USER, "") ?: ""
        _defaultBaseDir.value = prefs.getString(KEY_BASE_DIR, defaultStoragePath) ?: defaultStoragePath
        _appLanguage.value = prefs.getString(KEY_APP_LANGUAGE, "system") ?: "system"
        _notifyOnlyOnChanges.value = prefs.getBoolean(KEY_NOTIFY_ONLY_ON_CHANGES, true)
    }

    @Synchronized
    fun setAppLanguage(lang: String) {
        _appLanguage.value = lang
        prefs.edit().putString(KEY_APP_LANGUAGE, lang).apply()
    }

    @Synchronized
    fun setNotifyOnlyOnChanges(enabled: Boolean) {
        _notifyOnlyOnChanges.value = enabled
        prefs.edit().putBoolean(KEY_NOTIFY_ONLY_ON_CHANGES, enabled).apply()
    }

    @Synchronized
    fun setGithubCredentials(token: String, user: String) {
        _githubToken.value = token
        _githubUser.value = user
        prefs.edit()
            .putString(KEY_GITHUB_TOKEN, token)
            .putString(KEY_GITHUB_USER, user)
            .apply()
    }

    @Synchronized
    fun setDefaultBaseDir(path: String) {
        val cleanPath = path.trim().trimEnd('/', '\\')
        _defaultBaseDir.value = cleanPath
        prefs.edit().putString(KEY_BASE_DIR, cleanPath).apply()
    }

    @Synchronized
    private fun loadRepositories() {
        val json = prefs.getString(KEY_REPOSITORIES, null)
        val list: List<GitRepositoryConfig> = if (!json.isNullOrBlank()) {
            try {
                val type = object : TypeToken<List<GitRepositoryConfig>>() {}.type
                gson.fromJson(json, type) ?: emptyList()
            } catch (e: Exception) {
                emptyList()
            }
        } else {
            emptyList()
        }
        _repositories.value = list.sortedWith(
            compareByDescending<GitRepositoryConfig> { it.isEnabled }
                .thenBy { it.name.lowercase() }
        )
    }

    @Synchronized
    private fun loadSshKeys() {
        val json = prefs.getString(KEY_SSH_KEYS, null)
        val list: List<SshKeyEntry> = if (!json.isNullOrBlank()) {
            try {
                val type = object : TypeToken<List<SshKeyEntry>>() {}.type
                gson.fromJson(json, type) ?: emptyList()
            } catch (e: Exception) {
                emptyList()
            }
        } else {
            emptyList()
        }
        _sshKeys.value = list
    }

    @Synchronized
    fun saveRepository(repo: GitRepositoryConfig) {
        val current = _repositories.value.toMutableList()
        val index = current.indexOfFirst { it.id == repo.id }
        if (index >= 0) {
            current[index] = repo
        } else {
            current.add(repo)
        }
        val sorted = current.sortedWith(
            compareByDescending<GitRepositoryConfig> { it.isEnabled }
                .thenBy { it.name.lowercase() }
        )
        _repositories.value = sorted
        prefs.edit().putString(KEY_REPOSITORIES, gson.toJson(sorted)).apply()
    }

    @Synchronized
    fun updateRepoSyncStatus(
        repoId: String,
        status: String,
        errorMessage: String? = null,
        timestamp: Long = System.currentTimeMillis()
    ) {
        val current = _repositories.value.toMutableList()
        val index = current.indexOfFirst { it.id == repoId }
        if (index >= 0) {
            val updated = current[index].copy(
                lastSyncStatus = status,
                lastSyncTimestamp = timestamp,
                lastErrorMessage = errorMessage
            )
            current[index] = updated
            val sorted = current.sortedWith(
                compareByDescending<GitRepositoryConfig> { it.isEnabled }
                    .thenBy { it.name.lowercase() }
            )
            _repositories.value = sorted
            prefs.edit().putString(KEY_REPOSITORIES, gson.toJson(sorted)).apply()
        }
        if (status != "RUNNING") {
            clearSyncProgress(repoId)
        }
    }

    @Synchronized
    fun updateSyncProgress(
        repoId: String,
        percent: Int?,
        message: String = "",
        releaseId: Long? = null
    ) {
        val clamped = percent?.coerceIn(0, 100)
        val updated = _syncProgress.value.toMutableMap()
        updated[repoId] = SyncProgressState(
            percent = clamped,
            message = message,
            releaseId = releaseId
        )
        _syncProgress.value = updated
    }

    @Synchronized
    fun clearSyncProgress(repoId: String) {
        if (_syncProgress.value.containsKey(repoId)) {
            val updated = _syncProgress.value.toMutableMap()
            updated.remove(repoId)
            _syncProgress.value = updated
        }
    }

    @Synchronized
    fun updateRepoReleaseInfo(
        repoId: String,
        releaseTag: String,
        assetMeta: String
    ) {
        val current = _repositories.value.toMutableList()
        val index = current.indexOfFirst { it.id == repoId }
        if (index >= 0) {
            val updated = current[index].copy(
                lastReleaseTag = releaseTag,
                lastReleaseAssetMeta = assetMeta
            )
            current[index] = updated
            val sorted = current.sortedWith(
                compareByDescending<GitRepositoryConfig> { it.isEnabled }
                    .thenBy { it.name.lowercase() }
            )
            _repositories.value = sorted
            prefs.edit().putString(KEY_REPOSITORIES, gson.toJson(sorted)).apply()
        }
    }

    @Synchronized
    fun toggleReleaseApksOnly(repoId: String): Boolean {
        val current = _repositories.value.toMutableList()
        val index = current.indexOfFirst { it.id == repoId }
        if (index >= 0) {
            val newState = !current[index].releaseApksOnly
            val updated = current[index].copy(releaseApksOnly = newState)
            current[index] = updated
            val sorted = current.sortedWith(
                compareByDescending<GitRepositoryConfig> { it.isEnabled }
                    .thenBy { it.name.lowercase() }
            )
            _repositories.value = sorted
            prefs.edit().putString(KEY_REPOSITORIES, gson.toJson(sorted)).apply()
            SyncScheduler.scheduleRepo(context, updated)
            return newState
        }
        return false
    }

    @Synchronized
    fun deleteRepository(repoId: String) {
        val current = _repositories.value.toMutableList()
        current.removeAll { it.id == repoId }
        val sorted = current.sortedWith(
            compareByDescending<GitRepositoryConfig> { it.isEnabled }
                .thenBy { it.name.lowercase() }
        )
        _repositories.value = sorted
        prefs.edit().putString(KEY_REPOSITORIES, gson.toJson(sorted)).apply()
    }

    @Synchronized
    fun toggleRepositoryEnabled(repoId: String): Boolean {
        val current = _repositories.value.toMutableList()
        val index = current.indexOfFirst { it.id == repoId }
        if (index >= 0) {
            val newState = !current[index].isEnabled
            val updated = current[index].copy(isEnabled = newState)
            current[index] = updated
            val sorted = current.sortedWith(
                compareByDescending<GitRepositoryConfig> { it.isEnabled }
                    .thenBy { it.name.lowercase() }
            )
            _repositories.value = sorted
            prefs.edit().putString(KEY_REPOSITORIES, gson.toJson(sorted)).apply()
            SyncScheduler.scheduleRepo(context, updated)
            return newState
        }
        return false
    }

    @Synchronized
    fun setRepositoryEnabled(repoId: String, enabled: Boolean) {
        val current = _repositories.value.toMutableList()
        val index = current.indexOfFirst { it.id == repoId }
        if (index >= 0) {
            val updated = current[index].copy(isEnabled = enabled)
            current[index] = updated
            val sorted = current.sortedWith(
                compareByDescending<GitRepositoryConfig> { it.isEnabled }
                    .thenBy { it.name.lowercase() }
            )
            _repositories.value = sorted
            prefs.edit().putString(KEY_REPOSITORIES, gson.toJson(sorted)).apply()
            SyncScheduler.scheduleRepo(context, updated)
        }
    }

    @Synchronized
    fun enableAllRepositories(): Int {
        val current = _repositories.value
        val newlyEnabled = mutableListOf<GitRepositoryConfig>()
        val updatedList = current.map { repo ->
            if (!repo.isEnabled) {
                val enabledRepo = repo.copy(isEnabled = true)
                newlyEnabled.add(enabledRepo)
                enabledRepo
            } else {
                repo
            }
        }
        if (newlyEnabled.isEmpty()) return 0
        val sorted = updatedList.sortedWith(
            compareByDescending<GitRepositoryConfig> { it.isEnabled }
                .thenBy { it.name.lowercase() }
        )
        _repositories.value = sorted
        prefs.edit().putString(KEY_REPOSITORIES, gson.toJson(sorted)).apply()
        newlyEnabled.forEach { SyncScheduler.scheduleRepo(context, it) }
        return newlyEnabled.size
    }

    fun getRepository(id: String): GitRepositoryConfig? {
        return _repositories.value.firstOrNull { it.id == id }
    }

    @Synchronized
    fun saveSshKey(key: SshKeyEntry) {
        val current = _sshKeys.value.toMutableList()
        val index = current.indexOfFirst { it.id == key.id }
        if (index >= 0) {
            current[index] = key
        } else {
            current.add(key)
        }
        _sshKeys.value = current
        prefs.edit().putString(KEY_SSH_KEYS, gson.toJson(current)).apply()
    }

    @Synchronized
    fun deleteSshKey(keyId: String) {
        val current = _sshKeys.value.toMutableList()
        current.removeAll { it.id == keyId }
        _sshKeys.value = current
        prefs.edit().putString(KEY_SSH_KEYS, gson.toJson(current)).apply()
    }

    fun getSshKey(id: String?): SshKeyEntry? {
        if (id == null) return null
        return _sshKeys.value.firstOrNull { it.id == id }
    }

    companion object {
        private const val KEY_REPOSITORIES = "repositories"
        private const val KEY_SSH_KEYS = "ssh_keys"
        private const val KEY_GITHUB_TOKEN = "global_github_token"
        private const val KEY_GITHUB_USER = "global_github_user"
        private const val KEY_BASE_DIR = "default_base_dir"
        private const val KEY_APP_LANGUAGE = "app_language"
        private const val KEY_NOTIFY_ONLY_ON_CHANGES = "notify_only_on_changes"

        @Volatile
        private var INSTANCE: RepositoryStore? = null

        fun getInstance(context: Context): RepositoryStore {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: RepositoryStore(context.applicationContext).also { INSTANCE = it }
            }
        }
    }
}
