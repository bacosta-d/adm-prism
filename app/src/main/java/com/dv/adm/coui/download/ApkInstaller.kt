package com.dv.adm.coui.download

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.widget.Toast
import com.dv.adm.coui.i18n.I18n
import com.dv.adm.coui.i18n.resolveLanguage
import com.dv.adm.coui.settings.SettingsStore

/** Installs a downloaded APK through PackageInstaller (required on modern Android). */
object ApkInstaller {

    /**
     * 交给系统当前选中的「默认安装器」处理：用隐式 ACTION_VIEW 打开 APK，
     * 让用户在系统设置 / 「默认应用」里选定的安装器（如第三方安装器）生效。
     * 没有任何可用处理者时返回 false，调用方再退回 PackageInstaller 会话。
     */
    fun openWithDefaultInstaller(context: Context, uri: Uri): Boolean {
        val view = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        return runCatching {
            context.startActivity(view)
            true
        }.getOrElse {
            android.util.Log.i("ADMInstall", "no installer handled ACTION_VIEW: $it")
            false
        }
    }

    fun install(context: Context, uri: Uri, displayName: String): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.LOLLIPOP) return false
        val installer = context.packageManager.packageInstaller
        return runCatching {
            val params = PackageInstaller.SessionParams(
                PackageInstaller.SessionParams.MODE_FULL_INSTALL,
            ).apply {
                setInstallLocation(android.content.pm.PackageInfo.INSTALL_LOCATION_AUTO)
            }
            val sessionId = installer.createSession(params)
            installer.openSession(sessionId).use { session ->
                val input = context.contentResolver.openInputStream(uri)
                    ?: return false
                input.use { source ->
                    session.openWrite("base.apk", 0, -1).use { output ->
                        source.copyTo(output, 64 * 1024)
                        session.fsync(output)
                    }
                }
                val resultIntent = Intent(context, InstallResultReceiver::class.java)
                    .setAction(ACTION_INSTALL_RESULT)
                val pending = PendingIntent.getBroadcast(
                    context,
                    sessionId,
                    resultIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
                )
                session.commit(pending.intentSender)
            }
            true
        }.getOrElse {
            android.util.Log.w("ADMInstall", "install failed for $displayName", it)
            false
        }
    }

    const val ACTION_INSTALL_RESULT = "com.dv.adm.coui.INSTALL_RESULT"
}

class InstallResultReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val i = I18n(resolveLanguage(SettingsStore.state.value.language))
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, -1)
        val message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
        android.util.Log.i("ADMInstall", "status=$status message=$message")
        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION")
                val confirm = intent.getParcelableExtra(Intent.EXTRA_INTENT) as? Intent
                confirm?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                runCatching { context.startActivity(confirm) }
            }
            PackageInstaller.STATUS_SUCCESS -> {
                Toast.makeText(context, i.t("Installed"), Toast.LENGTH_SHORT).show()
            }
            else -> {
                Toast.makeText(
                    context,
                    "${i.t("Install failed")}: ${message ?: status}",
                    Toast.LENGTH_LONG,
                ).show()
            }
        }
    }
}
