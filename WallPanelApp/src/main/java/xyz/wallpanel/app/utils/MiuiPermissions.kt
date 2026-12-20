package xyz.wallpanel.app.utils

import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Process
import android.provider.Settings
import timber.log.Timber

/**
 * Helpers for Xiaomi HyperOS / MIUI specific permissions (custom AppOps) that are NOT part of stock Android
 * but are required for reliable screen wake / background start on these devices.
 * They are reset to "ignore" by the system after each app update.
 */
object MiuiPermissions {

    const val OP_AUTOSTART = 10008
    const val OP_SHOW_WHEN_LOCKED = 10020
    const val OP_BACKGROUND_POPUP = 10021

    fun isMiui(): Boolean {
        val m = Build.MANUFACTURER.lowercase()
        return m.contains("xiaomi") || m.contains("redmi") || m.contains("poco")
    }

    /**
     * @return true if allowed, false if denied/ignored/ask, null if the state cannot be determined.
     */
    fun isOpAllowed(context: Context, op: Int): Boolean? {
        return try {
            val aom = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
            val method = AppOpsManager::class.java.getMethod(
                "checkOpNoThrow",
                Int::class.javaPrimitiveType,
                Int::class.javaPrimitiveType,
                String::class.java
            )
            val mode = method.invoke(aom, op, Process.myUid(), context.packageName) as Int
            mode == AppOpsManager.MODE_ALLOWED
        } catch (e: Throwable) {
            Timber.d(e, "Cannot read MIUI op $op")
            null
        }
    }

    /** Names of missing MIUI "Other permissions" (lock screen & background popup). */
    fun missingOtherPermOps(context: Context, isItalian: Boolean): List<String> {
        if (!isMiui()) return emptyList()
        val out = mutableListOf<String>()
        if (isOpAllowed(context, OP_SHOW_WHEN_LOCKED) == false) {
            out.add(if (isItalian) "Mostra nella schermata di blocco" else "Show on lock screen")
        }
        if (isOpAllowed(context, OP_BACKGROUND_POPUP) == false) {
            out.add(if (isItalian) "Mostra finestre popup in background" else "Display pop-up windows while running in background")
        }
        return out
    }

    /** True if Xiaomi Autostart op is explicitly denied and the device exposes an Autostart settings screen. */
    fun isAutostartMissing(context: Context): Boolean {
        if (!isMiui()) return false
        return isOpAllowed(context, OP_AUTOSTART) == false && hasAutostartScreen(context)
    }

    private fun autostartIntent(): Intent {
        return Intent("miui.intent.action.OP_AUTO_START").apply {
            setClassName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity")
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    private fun hasAutostartScreen(context: Context): Boolean {
        return try {
            autostartIntent().resolveActivity(context.packageManager) != null
        } catch (_: Exception) {
            false
        }
    }

    /** Opens Xiaomi's Autostart management screen, falling back to app details. */
    fun launchAutostartSettings(context: Context) {
        try {
            context.startActivity(autostartIntent())
        } catch (e: Exception) {
            Timber.w(e, "MIUI autostart screen not available, opening app details")
            openAppDetails(context)
        }
    }

    /** Opens the Xiaomi "Other permissions" editor for this app, falling back to the standard app details page. */
    fun launchPermissionEditor(context: Context) {
        val editor = Intent("miui.intent.action.APP_PERM_EDITOR").apply {
            setClassName("com.miui.securitycenter", "com.miui.permcenter.permissions.PermissionsEditorActivity")
            putExtra("extra_pkgname", context.packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            context.startActivity(editor)
        } catch (e: Exception) {
            Timber.w(e, "MIUI permission editor not available, opening app details")
            openAppDetails(context)
        }
    }

    private fun openAppDetails(context: Context) {
        try {
            context.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (e2: Exception) {
            Timber.e(e2, "Cannot open app details settings")
        }
    }
}
