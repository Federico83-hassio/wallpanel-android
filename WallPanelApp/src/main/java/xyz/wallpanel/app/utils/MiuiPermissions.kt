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

    /** Names of the missing MIUI permissions (empty if not MIUI or all granted/unknown). */
    fun missingOps(context: Context, isItalian: Boolean): List<String> {
        if (!isMiui()) return emptyList()
        val out = mutableListOf<String>()
        if (isOpAllowed(context, OP_SHOW_WHEN_LOCKED) == false) {
            out.add(if (isItalian) "Mostra nella schermata di blocco" else "Show on lock screen")
        }
        if (isOpAllowed(context, OP_BACKGROUND_POPUP) == false) {
            out.add(if (isItalian) "Mostra finestre popup in background" else "Display pop-up windows while running in background")
        }
        if (isOpAllowed(context, OP_AUTOSTART) == false) {
            out.add(if (isItalian) "Avvio automatico" else "Autostart")
        }
        return out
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
}
