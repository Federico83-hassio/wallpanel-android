package xyz.wallpanel.app.admin

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.os.Build
import timber.log.Timber

class OtaUpdateReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        val message = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE).orEmpty()

        when (status) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                Timber.i("OTA requires user confirmation (Device Owner not active)")
                DeviceOwnerManager.lastOtaStatus = "pending_user_confirmation"
                val confirmIntent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_INTENT)
                }
                if (confirmIntent != null) {
                    confirmIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    try {
                        context.startActivity(confirmIntent)
                    } catch (e: Exception) {
                        Timber.e(e, "Failed to launch user confirmation dialog for OTA")
                        DeviceOwnerManager.lastOtaStatus = "error: ${e.message}"
                    }
                }
            }
            PackageInstaller.STATUS_SUCCESS -> {
                Timber.i("OTA installation succeeded!")
                DeviceOwnerManager.lastOtaStatus = "success"
            }
            else -> {
                Timber.e("OTA installation failed (status=$status): $message")
                DeviceOwnerManager.lastOtaStatus = "error ($status): ${message.ifEmpty { "install failed" }}"
            }
        }
    }
}
