package xyz.wallpanel.app.admin

import android.app.AlarmManager
import android.app.PendingIntent
import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import android.os.Handler
import android.os.Looper
import timber.log.Timber
import xyz.wallpanel.app.ui.activities.BrowserActivityNative
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.Executors
import kotlin.system.exitProcess

class DeviceOwnerManager(private val context: Context) {

    private val appContext = context.applicationContext
    private val dpm = appContext.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
    private val adminComponent = WallPanelAdminReceiver.getComponentName(appContext)
    private val executor = Executors.newSingleThreadExecutor()

    fun isDeviceOwner(): Boolean {
        return try {
            dpm.isDeviceOwnerApp(appContext.packageName)
        } catch (_: Exception) {
            false
        }
    }

    fun isDeviceAdmin(): Boolean {
        return try {
            dpm.isAdminActive(adminComponent)
        } catch (_: Exception) {
            false
        }
    }

    fun ensureDeviceOwnerPermissions() {
        if (!isDeviceOwner()) return
        val perms = mutableListOf(android.Manifest.permission.CAMERA)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            perms.add(android.Manifest.permission.POST_NOTIFICATIONS)
        }
        perms.forEach { perm ->
            try {
                dpm.setPermissionGrantState(
                    adminComponent,
                    appContext.packageName,
                    perm,
                    DevicePolicyManager.PERMISSION_GRANT_STATE_GRANTED
                )
            } catch (e: Exception) {
                Timber.w(e, "Could not auto-grant $perm as Device Owner")
            }
        }
    }

    fun rebootDevice(): Pair<Boolean, String> {
        if (!isDeviceOwner()) {
            return false to "Modalità Device Owner non attiva sul tablet"
        }
        return try {
            Timber.i("Rebooting device via DevicePolicyManager")
            Handler(Looper.getMainLooper()).postDelayed({
                try {
                    dpm.reboot(adminComponent)
                } catch (e: Exception) {
                    Timber.e(e, "DevicePolicyManager.reboot() failed")
                }
            }, 400L)
            true to "Riavvio del tablet avviato"
        } catch (e: Exception) {
            Timber.e(e, "Failed to reboot device")
            false to "Errore riavvio: ${e.message}"
        }
    }

    fun lockScreen(): Pair<Boolean, String> {
        if (!isDeviceOwner() && !isDeviceAdmin()) {
            return false to "Richiede Device Owner o Amministratore dispositivo"
        }
        return try {
            Timber.i("Locking screen via DevicePolicyManager")
            dpm.lockNow()
            true to "Schermo bloccato"
        } catch (e: Exception) {
            Timber.e(e, "Failed to lock screen")
            false to "Errore blocco schermo: ${e.message}"
        }
    }

    fun restartApp(): Pair<Boolean, String> {
        return try {
            Timber.i("Restarting WallPanel app")
            val intent = Intent(appContext, BrowserActivityNative::class.java).apply {
                addFlags(
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
                        or Intent.FLAG_ACTIVITY_CLEAR_TASK
                        or Intent.FLAG_ACTIVITY_NEW_TASK
                )
            }
            val pendingIntent = PendingIntent.getActivity(
                appContext,
                9911,
                intent,
                PendingIntent.FLAG_ONE_SHOT or PendingIntent.FLAG_IMMUTABLE
            )
            val alarmManager = appContext.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            alarmManager.set(AlarmManager.RTC, System.currentTimeMillis() + 1200L, pendingIntent)
            Handler(Looper.getMainLooper()).postDelayed({
                exitProcess(0)
            }, 400L)
            true to "Riavvio di WallPanel in corso"
        } catch (e: Exception) {
            Timber.e(e, "Failed to restart app")
            false to "Errore riavvio app: ${e.message}"
        }
    }

    fun installApkFromUrl(apkUrl: String): Pair<Boolean, String> {
        val cleanUrl = apkUrl.trim()
        if (!cleanUrl.startsWith("http://") && !cleanUrl.startsWith("https://")) {
            return false to "URL non valido (deve iniziare con http:// o https://)"
        }
        lastOtaStatus = "downloading"
        executor.execute {
            val destFile = File(appContext.cacheDir, "wallpanel_ota_url.apk")
            try {
                if (destFile.exists()) destFile.delete()
                val conn = (URL(cleanUrl).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 15000
                    readTimeout = 60000
                    instanceFollowRedirects = true
                }
                val code = conn.responseCode
                if (code !in 200..299) {
                    lastOtaStatus = "error: HTTP $code durante download APK"
                    conn.disconnect()
                    return@execute
                }
                conn.inputStream.use { input ->
                    FileOutputStream(destFile).use { output ->
                        input.copyTo(output, 65536)
                    }
                }
                conn.disconnect()
                installApkFromFile(destFile)
            } catch (e: Exception) {
                Timber.e(e, "OTA download failed")
                lastOtaStatus = "error: ${e.message}"
            }
        }
        return true to "Download e installazione OTA avviati"
    }

    fun installApkFromFile(apkFile: File): Pair<Boolean, String> {
        if (!apkFile.exists() || apkFile.length() < 1024) {
            lastOtaStatus = "error: file APK vuoto o non trovato"
            return false to "File APK non valido o vuoto"
        }
        // Verify ZIP/APK magic header ("PK\x03\x04")
        val header = ByteArray(4)
        FileInputStream(apkFile).use { it.read(header) }
        if (header[0] != 0x50.toByte() || header[1] != 0x4B.toByte()) {
            lastOtaStatus = "error: il file caricato non è un APK valido"
            return false to "Il file caricato non è un APK valido"
        }

        lastOtaStatus = "installing"
        return try {
            val packageInstaller = appContext.packageManager.packageInstaller
            val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
            params.setAppPackageName(appContext.packageName)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                params.setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
            val sessionId = packageInstaller.createSession(params)
            val session = packageInstaller.openSession(sessionId)

            session.openWrite("wallpanel_ota", 0, apkFile.length()).use { out ->
                FileInputStream(apkFile).use { input ->
                    input.copyTo(out, 65536)
                }
                session.fsync(out)
            }

            val callbackIntent = Intent(appContext, OtaUpdateReceiver::class.java)
            val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            } else {
                PendingIntent.FLAG_UPDATE_CURRENT
            }
            val pendingIntent = PendingIntent.getBroadcast(
                appContext,
                sessionId,
                callbackIntent,
                flags
            )
            session.commit(pendingIntent.intentSender)
            session.close()
            Timber.i("OTA PackageInstaller session committed (sessionId=$sessionId, deviceOwner=${isDeviceOwner()})")
            val msg = if (isDeviceOwner()) {
                "Installazione OTA silenziosa avviata (l'app si riavvierà da sola)"
            } else {
                "Installazione avviata (richiede conferma sul tablet perché Device Owner non è attivo)"
            }
            true to msg
        } catch (e: Exception) {
            Timber.e(e, "Failed to install APK via PackageInstaller")
            lastOtaStatus = "error: ${e.message}"
            false to "Errore installazione APK: ${e.message}"
        }
    }

    companion object {
        @Volatile
        var lastOtaStatus: String = "idle"
    }
}
