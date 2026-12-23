package com.example.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.ui.i18n.getSavedAppLanguage
import com.example.util.UpdateManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File

class UpdateReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        Log.i("UpdateReceiver", "Received broadcast action: $action")
        val language = context.getSavedAppLanguage()

        when (action) {
            "com.example.ACTION_DOWNLOAD_UPDATE" -> {
                val downloadUrl = intent.getStringExtra("EXTRA_DOWNLOAD_URL")
                if (!downloadUrl.isNullOrBlank() && UpdateManager.isTrustedUpdateUrl(downloadUrl)) {
                    val pendingResult = goAsync()
                    CoroutineScope(Dispatchers.IO).launch {
                        try {
                            UpdateManager.downloadUpdateSuspend(
                                context = context,
                                downloadUrl = downloadUrl,
                                language = language,
                                launchInstallerImmediately = false
                            )
                        } finally {
                            pendingResult.finish()
                        }
                    }
                } else {
                    Log.w("UpdateReceiver", "Rejected null or untrusted EXTRA_DOWNLOAD_URL")
                }
            }
            "com.example.ACTION_INSTALL_UPDATE" -> {
                val apkPath = intent.getStringExtra("EXTRA_APK_PATH")
                if (!apkPath.isNullOrBlank()) {
                    val apkFile = File(apkPath)
                    if (UpdateManager.isInsideUpdateDir(context, apkFile)) {
                        UpdateManager.installApk(context, apkFile, language)
                    } else {
                        Log.w("UpdateReceiver", "Rejected untrusted EXTRA_APK_PATH")
                    }
                }
            }
        }
    }
}
