package xyz.wallpanel.app.admin

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import timber.log.Timber
import xyz.wallpanel.app.ui.activities.BrowserActivityNative

class PackageReplacedReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (Intent.ACTION_MY_PACKAGE_REPLACED == intent.action) {
            Timber.i("WallPanel updated via OTA — relaunching BrowserActivityNative")
            try {
                val launch = Intent(context, BrowserActivityNative::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                }
                context.startActivity(launch)
            } catch (e: Exception) {
                Timber.e(e, "Failed to auto-relaunch WallPanel after OTA update")
            }
        }
    }
}
