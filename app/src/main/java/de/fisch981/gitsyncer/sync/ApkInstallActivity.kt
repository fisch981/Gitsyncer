package de.fisch981.gitsyncer.sync

import android.app.Activity
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.core.content.FileProvider
import de.fisch981.gitsyncer.MainActivity
import java.io.File

class ApkInstallActivity : Activity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val notifId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, -1)
        if (notifId != -1) {
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.cancel(notifId)
        }

        val apkPath = intent.getStringExtra(EXTRA_APK_PATH)
        val folderPath = intent.getStringExtra(EXTRA_FOLDER_PATH)
        val repoId = intent.getStringExtra(EXTRA_REPO_ID)

        var launched = false
        if (!apkPath.isNullOrBlank()) {
            val apkFile = File(apkPath)
            if (apkFile.exists() && apkFile.isFile) {
                try {
                    val uri = FileProvider.getUriForFile(
                        this,
                        "${packageName}.fileprovider",
                        apkFile
                    )
                    val installIntent = Intent(Intent.ACTION_VIEW).apply {
                        setDataAndType(uri, "application/vnd.android.package-archive")
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    startActivity(installIntent)
                    launched = true
                } catch (_: Exception) {
                }
            }
        }

        if (!launched && !folderPath.isNullOrBlank()) {
            MainActivity.openFolderInFileManager(this, folderPath, repoId)
        }

        finish()
    }

    companion object {
        const val EXTRA_NOTIFICATION_ID = "notification_id"
        const val EXTRA_APK_PATH = "apk_path"
        const val EXTRA_FOLDER_PATH = "folder_path"
        const val EXTRA_REPO_ID = "repo_id"

        fun createIntent(
            context: Context,
            notificationId: Int,
            apkPath: String,
            folderPath: String,
            repoId: String
        ): Intent {
            return Intent(context, ApkInstallActivity::class.java).apply {
                action = "de.fisch981.gitsyncer.ACTION_INSTALL_APK_$notificationId"
                putExtra(EXTRA_NOTIFICATION_ID, notificationId)
                putExtra(EXTRA_APK_PATH, apkPath)
                putExtra(EXTRA_FOLDER_PATH, folderPath)
                putExtra(EXTRA_REPO_ID, repoId)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
        }
    }
}
