package dev.hamon.wifi.update

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class UpdateInstaller(private val context: Context) {
    suspend fun install(file: File) = withContext(Dispatchers.IO) {
        check(context.packageManager.canRequestPackageInstalls())
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            setSize(file.length())
            if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_REQUIRED)
        }
        val sessionId = installer.createSession(params)
        try {
            installer.openSession(sessionId).use { session ->
                session.openWrite("base.apk", 0, file.length()).use { output ->
                    file.inputStream().use { it.copyTo(output) }; session.fsync(output)
                }
                val callback = Intent(context, UpdateInstallReceiver::class.java).setAction("${context.packageName}.INSTALL_RESULT")
                val mutable = if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
                val sender = PendingIntent.getBroadcast(context, sessionId, callback, PendingIntent.FLAG_UPDATE_CURRENT or mutable).intentSender
                check(context.getSharedPreferences("hamon_update", Context.MODE_PRIVATE).edit().putBoolean("reopen", true).commit())
                session.commit(sender)
            }
        } catch (exception: Exception) {
            context.getSharedPreferences("hamon_update", Context.MODE_PRIVATE).edit().putBoolean("reopen", false).commit()
            installer.abandonSession(sessionId)
            throw exception
        }
    }
}

class UpdateInstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val prefs = context.getSharedPreferences("hamon_update", Context.MODE_PRIVATE)
        if (intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            if (prefs.getBoolean("reopen", false)) {
                prefs.edit().putBoolean("reopen", false).apply()
                context.packageManager.getLaunchIntentForPackage(context.packageName)?.let { launch ->
                    try { context.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)) }
                    catch (_: RuntimeException) { /* Installer's Open action remains available. */ }
                }
            }
            return
        }
        if (intent.action != "${context.packageName}.INSTALL_RESULT") return
        when (intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirmation: Intent? = if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                    else @Suppress("DEPRECATION") intent.getParcelableExtra(Intent.EXTRA_INTENT)
                try { confirmation?.let { context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } }
                catch (_: RuntimeException) { prefs.edit().putBoolean("reopen", false).apply() }
            }
            PackageInstaller.STATUS_SUCCESS -> Unit
            else -> prefs.edit().putBoolean("reopen", false).apply()
        }
    }
}
