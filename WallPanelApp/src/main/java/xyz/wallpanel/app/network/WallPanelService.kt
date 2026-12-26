/*
 * Copyright (c) 2022 WallPanel
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software distributed
 * under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package xyz.wallpanel.app.network

import android.annotation.SuppressLint
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.hardware.display.DisplayManager
import android.media.AudioManager
import android.media.MediaPlayer
import android.net.wifi.WifiManager
import android.os.*
import android.view.Display
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleService
import androidx.lifecycle.Observer
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import com.koushikdutta.async.AsyncServer
import com.koushikdutta.async.ByteBufferList
import com.koushikdutta.async.http.Headers
import com.koushikdutta.async.http.body.AsyncHttpRequestBody
import com.koushikdutta.async.http.body.JSONObjectBody
import com.koushikdutta.async.http.body.StringBody
import com.koushikdutta.async.http.server.AsyncHttpServer
import com.koushikdutta.async.http.server.AsyncHttpServerRequest
import com.koushikdutta.async.http.server.AsyncHttpServerResponse
import com.koushikdutta.async.util.Charsets
import dagger.android.AndroidInjection
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import timber.log.Timber
import xyz.wallpanel.app.R
import xyz.wallpanel.app.admin.DeviceOwnerManager
import xyz.wallpanel.app.modules.*
import xyz.wallpanel.app.persistence.Configuration
import xyz.wallpanel.app.ui.activities.BaseBrowserActivity.Companion.BROADCAST_ACTION_BRIGHTNESS_WINDOW
import xyz.wallpanel.app.ui.activities.BaseBrowserActivity.Companion.BROADCAST_ACTION_CLEAR_BROWSER_CACHE
import xyz.wallpanel.app.ui.activities.BaseBrowserActivity.Companion.BROADCAST_ACTION_CLEAR_NOTIFY
import xyz.wallpanel.app.ui.activities.BaseBrowserActivity.Companion.BROADCAST_ACTION_DARK_THEME
import xyz.wallpanel.app.ui.activities.BaseBrowserActivity.Companion.BROADCAST_ACTION_FULLSCREEN
import xyz.wallpanel.app.ui.activities.BaseBrowserActivity.Companion.BROADCAST_ACTION_GO_BACK
import xyz.wallpanel.app.ui.activities.BaseBrowserActivity.Companion.BROADCAST_ACTION_GO_FORWARD
import xyz.wallpanel.app.ui.activities.BaseBrowserActivity.Companion.BROADCAST_ACTION_JS_EXEC
import xyz.wallpanel.app.ui.activities.BaseBrowserActivity.Companion.BROADCAST_ACTION_LOAD_URL
import xyz.wallpanel.app.ui.activities.BaseBrowserActivity.Companion.BROADCAST_ACTION_NOTIFY
import xyz.wallpanel.app.ui.activities.BaseBrowserActivity.Companion.BROADCAST_ACTION_NOTIFY_WAKE
import xyz.wallpanel.app.ui.activities.BaseBrowserActivity.Companion.BROADCAST_ACTION_OPEN_SETTINGS
import xyz.wallpanel.app.ui.activities.BaseBrowserActivity.Companion.BROADCAST_ACTION_PREVENT_SLEEP
import xyz.wallpanel.app.ui.activities.BaseBrowserActivity.Companion.BROADCAST_ACTION_REFRESH_UI
import xyz.wallpanel.app.ui.activities.BaseBrowserActivity.Companion.BROADCAST_ACTION_RELOAD_PAGE
import xyz.wallpanel.app.ui.activities.BaseBrowserActivity.Companion.BROADCAST_ACTION_SCREENSAVER_OFF
import xyz.wallpanel.app.ui.activities.BaseBrowserActivity.Companion.BROADCAST_ACTION_SCREENSAVER_ON
import xyz.wallpanel.app.ui.activities.BaseBrowserActivity.Companion.BROADCAST_ACTION_ZOOM
import xyz.wallpanel.app.utils.CameraUtils
import xyz.wallpanel.app.utils.MqttUtils
import xyz.wallpanel.app.utils.MqttUtils.Companion.COMMAND_ALERT
import xyz.wallpanel.app.utils.MqttUtils.Companion.COMMAND_AUDIO
import xyz.wallpanel.app.utils.MqttUtils.Companion.COMMAND_BRIGHTNESS
import xyz.wallpanel.app.utils.MqttUtils.Companion.COMMAND_CAMERA
import xyz.wallpanel.app.utils.MqttUtils.Companion.COMMAND_CLEAR_ALERT
import xyz.wallpanel.app.utils.MqttUtils.Companion.COMMAND_CLEAR_CACHE
import xyz.wallpanel.app.utils.MqttUtils.Companion.COMMAND_CLEAR_NOTIFY
import xyz.wallpanel.app.utils.MqttUtils.Companion.COMMAND_DARK_THEME
import xyz.wallpanel.app.utils.MqttUtils.Companion.COMMAND_DASHBOARD
import xyz.wallpanel.app.utils.MqttUtils.Companion.COMMAND_EVAL
import xyz.wallpanel.app.utils.MqttUtils.Companion.COMMAND_FULLSCREEN
import xyz.wallpanel.app.utils.MqttUtils.Companion.COMMAND_GO_BACK
import xyz.wallpanel.app.utils.MqttUtils.Companion.COMMAND_GO_FORWARD
import xyz.wallpanel.app.utils.MqttUtils.Companion.COMMAND_LAUNCH_APP
import xyz.wallpanel.app.utils.MqttUtils.Companion.COMMAND_LAUNCH_URL
import xyz.wallpanel.app.utils.MqttUtils.Companion.COMMAND_LOCK_SCREEN
import xyz.wallpanel.app.utils.MqttUtils.Companion.COMMAND_NOTIFY
import xyz.wallpanel.app.utils.MqttUtils.Companion.COMMAND_OTA_URL
import xyz.wallpanel.app.utils.MqttUtils.Companion.COMMAND_PREVENT_SLEEP
import xyz.wallpanel.app.utils.MqttUtils.Companion.COMMAND_REBOOT
import xyz.wallpanel.app.utils.MqttUtils.Companion.COMMAND_RELAUNCH
import xyz.wallpanel.app.utils.MqttUtils.Companion.COMMAND_RELOAD
import xyz.wallpanel.app.utils.MqttUtils.Companion.COMMAND_RESTART_APP
import xyz.wallpanel.app.utils.MqttUtils.Companion.COMMAND_SCREENSAVER
import xyz.wallpanel.app.utils.MqttUtils.Companion.COMMAND_SENSOR
import xyz.wallpanel.app.utils.MqttUtils.Companion.COMMAND_SENSOR_FACE
import xyz.wallpanel.app.utils.MqttUtils.Companion.COMMAND_SENSOR_MOTION
import xyz.wallpanel.app.utils.MqttUtils.Companion.COMMAND_SENSOR_QR_CODE
import xyz.wallpanel.app.utils.MqttUtils.Companion.COMMAND_SETTINGS
import xyz.wallpanel.app.utils.MqttUtils.Companion.COMMAND_SPEAK
import xyz.wallpanel.app.utils.MqttUtils.Companion.COMMAND_STATE
import xyz.wallpanel.app.utils.MqttUtils.Companion.COMMAND_TOAST
import xyz.wallpanel.app.utils.MqttUtils.Companion.COMMAND_URL
import xyz.wallpanel.app.utils.MqttUtils.Companion.COMMAND_VOLUME
import xyz.wallpanel.app.utils.MqttUtils.Companion.COMMAND_WAKE
import xyz.wallpanel.app.utils.MqttUtils.Companion.COMMAND_WAKETIME
import xyz.wallpanel.app.utils.MqttUtils.Companion.COMMAND_ZOOM
import xyz.wallpanel.app.utils.MqttUtils.Companion.VALUE
import xyz.wallpanel.app.utils.NotificationUtils
import xyz.wallpanel.app.utils.ScreenUtils
import java.io.File
import java.io.IOException
import java.net.Inet4Address
import java.net.NetworkInterface
import java.nio.ByteBuffer
import java.util.*
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject


// TODO move this to internal class within application, no longer run as service
class WallPanelService : LifecycleService(), MQTTModule.MQTTListener {

    @Inject
    lateinit var configuration: Configuration

    private var cameraReader: CameraReader? = null

    @Inject
    lateinit var sensorReader: SensorReader

    @Inject
    lateinit var mqttOptions: MQTTOptions

    @Inject
    lateinit var screenUtils: ScreenUtils

    private val mJpegSockets = java.util.concurrent.CopyOnWriteArrayList<AsyncHttpServerResponse>()
    @Volatile
    private var latestJpegFrame: ByteArray? = null
    private var jpegObserverAttached = false
    private var partialWakeLock: PowerManager.WakeLock? = null
    private var cpuWakeLock: PowerManager.WakeLock? = null
    private var wifiLock: WifiManager.WifiLock? = null
    private var keyguardLock: KeyguardManager.KeyguardLock? = null
    private var audioPlayer: MediaPlayer? = null
    private var audioPlayerBusy: Boolean = false
    private var httpServer: AsyncHttpServer? = null
    private val mBinder = WallPanelServiceBinder()
    private val motionClearHandler = Handler(Looper.getMainLooper())
    private val appStateClearHandler = Handler(Looper.getMainLooper())
    private val qrCodeClearHandler = Handler(Looper.getMainLooper())
    private val faceClearHandler = Handler(Looper.getMainLooper())
    private val wakeScreenHandler = Handler(Looper.getMainLooper())
    private var textToSpeechModule: TextToSpeechModule? = null
    private var mqttModule: MQTTModule? = null
    private var connectionLiveData: ConnectionLiveData? = null
    private var hasNetwork = AtomicBoolean(true)
    private var motionDetected: Boolean = false
    private var appStatePublished: Boolean = false
    private var qrCodeRead: Boolean = false
    private var faceDetected: Boolean = false
    private val reconnectHandler = Handler(Looper.getMainLooper())
    private var appLaunchUrl: String? = null
    private var localBroadCastManager: LocalBroadcastManager? = null
    private var mqttAlertMessageShown = false
    private var mqttConnecting = false
    private var mqttConnected = false
    private var mqttInitConnection = AtomicBoolean(true)
    private var screensaverActive = false
    private var wakeActive = false
    @Volatile
    private var lastWakeAttemptMs: Long = 0L
    @Volatile
    private var cameraNeedsRecovery: Boolean = false
    @Volatile
    private var lastCameraRecoveryAttemptMs: Long = 0L
    private val cameraRecoveryRunnable = Runnable {
        if (isScreenOn && configuration.cameraEnabled) {
            Timber.i("Recovering camera after screen-on / stale frames")
            configureCamera()
        }
    }
    private var systemScreenReceiverRegistered = false
    private var activeNotificationsJson: JSONArray = JSONArray()
    private lateinit var deviceOwnerManager: DeviceOwnerManager

    private val restartMqttRunnable = Runnable {
        clearAlertMessage() // clear any dialogs
        mqttAlertMessageShown = false
        mqttConnecting = false
        //sendToastMessage(getString(R.string.toast_connect_retry))
        mqttModule?.restart()
    }

    inner class WallPanelServiceBinder : Binder() {
        val service: WallPanelService
            get() = this@WallPanelService
    }

    override fun onCreate() {
        super.onCreate()

        Timber.d("onCreate")

        AndroidInjection.inject(this)

        deviceOwnerManager = DeviceOwnerManager(applicationContext)
        deviceOwnerManager.ensureDeviceOwnerPermissions()

        startForeground()

        // prepare the lock types we may use
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager

        //noinspection deprecation
        @Suppress("DEPRECATION")
        partialWakeLock = pm.newWakeLock(
            PowerManager.SCREEN_BRIGHT_WAKE_LOCK or PowerManager.ACQUIRE_CAUSES_WAKEUP or PowerManager.ON_AFTER_RELEASE,
            "wallPanel:screenWakeLock"
        ).apply {
            setReferenceCounted(false)
        }

        // Persistent CPU partial wake lock so MQTT keepalive and HTTP server don't freeze in deep suspend
        cpuWakeLock = pm.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            "wallPanel:cpuWakeLock"
        ).apply {
            setReferenceCounted(false)
        }

        // wifi lock (FULL_HIGH_PERF avoids Android 10+ deprecation no-op of WIFI_MODE_FULL)
        val wifiManager = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        @Suppress("DEPRECATION")
        wifiLock = wifiManager.createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "wallPanel:wifiLock")

        // Some devices/HyperOS restrict deprecated keyguardLock; guard safely
        val permission = "android.permission.DISABLE_KEYGUARD"
        val checkSelfPermission = ContextCompat.checkSelfPermission(this@WallPanelService, permission)
        if (checkSelfPermission == PackageManager.PERMISSION_GRANTED) {
            try {
                @Suppress("DEPRECATION")
                val keyguardManager = getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
                keyguardLock = keyguardManager.newKeyguardLock("ALARM_KEYBOARD_LOCK_TAG")
                keyguardLock?.disableKeyguard()
            } catch (ex: Exception) {
                Timber.w(ex, "Disabling keyguard not supported on this OS")
            }
        }

        this.appLaunchUrl = configuration.appLaunchUrl

        configureMqtt()
        configurePowerOptions()
        configureCamera()
        startHttp()
        configureAudioPlayer()
        configureTextToSpeech()
        startSensors()

        val filter = IntentFilter()
        filter.addAction(BROADCAST_EVENT_URL_CHANGE)
        filter.addAction(BROADCAST_EVENT_SCREEN_TOUCH)
        filter.addAction(BROADCAST_EVENT_SCREENSAVER_STATE)
        filter.addAction(BROADCAST_EVENT_NOTIFY_STATE)
        filter.addAction(BROADCAST_EVENT_NOTIFY_ACTION)
        localBroadCastManager = LocalBroadcastManager.getInstance(this)
        localBroadCastManager?.registerReceiver(mBroadcastReceiver, filter)

        val screenFilter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        try {
            ContextCompat.registerReceiver(
                this,
                screenStateReceiver,
                screenFilter,
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            systemScreenReceiverRegistered = true
        } catch (e: Exception) {
            Timber.w(e, "Failed to register system screen receiver")
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        mqttConnected = false
        mqttModule?.let {
            it.pause()
            mqttModule = null
        }
        if (localBroadCastManager != null) {
            localBroadCastManager?.unregisterReceiver(mBroadcastReceiver)
        }
        if (systemScreenReceiverRegistered) {
            try {
                unregisterReceiver(screenStateReceiver)
            } catch (_: Exception) {
            }
            systemScreenReceiverRegistered = false
        }
        cameraReader?.stopCamera()
        sensorReader.stopReadings()
        stopHttp()
        stopPowerOptions()
        reconnectHandler.removeCallbacksAndMessages(null)
        wakeScreenHandler.removeCallbacks(cameraRecoveryRunnable)
    }

    override fun onBind(intent: Intent): IBinder {
        super.onBind(intent)
        return mBinder
    }

    private val isScreenOn: Boolean
        get() {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.KITKAT_WATCH){
                val powerManager = getSystemService(Context.POWER_SERVICE) as PowerManager
                return powerManager.isScreenOn
            }
            else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.KITKAT_WATCH){
                val displayManager = getSystemService(Context.DISPLAY_SERVICE) as DisplayManager
                for (display in displayManager.displays){
                    return display.state != Display.STATE_OFF
                }
                return false
            }
            return false
        }

    private fun getAppVersionName(): String {
        return try {
            val pInfo: PackageInfo =
                applicationContext.packageManager.getPackageInfo(applicationContext.packageName, 0)
            pInfo.versionName.orEmpty()
        } catch (_: Exception) {
            ""
        }
    }

    private fun getSystemVolumePercent(): Int {
        return try {
            val audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            if (max <= 0) 0 else ((audioManager.getStreamVolume(AudioManager.STREAM_MUSIC) * 100f) / max).toInt()
        } catch (_: Exception) {
            0
        }
    }

    private fun getLocalIpAddress(): String {
        try {
            val interfaces = NetworkInterface.getNetworkInterfaces()
            while (interfaces.hasMoreElements()) {
                val iface = interfaces.nextElement()
                if (!iface.isUp || iface.isLoopback) continue
                val addresses = iface.inetAddresses
                while (addresses.hasMoreElements()) {
                    val addr = addresses.nextElement()
                    if (!addr.isLoopbackAddress && addr is Inet4Address) {
                        return addr.hostAddress.orEmpty()
                    }
                }
            }
        } catch (_: Exception) {
        }
        return ""
    }

    @Suppress("DEPRECATION")
    private fun getWifiRssi(): Int {
        return try {
            val wifiManager = applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            wifiManager.connectionInfo?.rssi ?: -127
        } catch (_: Exception) {
            -127
        }
    }

    private fun getBatterySnapshot(): Pair<Int, Boolean> {
        return try {
            val batteryStatus = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val level = batteryStatus?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = batteryStatus?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
            val pct = if (level >= 0 && scale > 0) (level * 100) / scale else -1
            val status = batteryStatus?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
            val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
            pct to charging
        } catch (_: Exception) {
            -1 to false
        }
    }

    private fun resolveActiveDashboardName(): String {
        val current = appLaunchUrl.orEmpty().trim()
        val match = configuration.getDashboardPresets().firstOrNull { (_, url) ->
            url.trim().equals(current, ignoreCase = true)
        }
        if (match != null) return match.first
        if (current.equals(configuration.appLaunchUrl.trim(), ignoreCase = true)) return "Home"
        return "Custom"
    }

    private fun getDashboardsJsonArray(): JSONArray {
        val arr = JSONArray()
        for ((name, url) in configuration.getDashboardPresets()) {
            arr.put(JSONObject().apply {
                put("name", name)
                put("url", url)
            })
        }
        return arr
    }

    private val state: JSONObject
        get() {
            val state = JSONObject()
            val (batteryLevel, isCharging) = getBatterySnapshot()
            try {
                state.put(MqttUtils.STATE_CURRENT_URL, appLaunchUrl.orEmpty())
                state.put(MqttUtils.STATE_LAUNCH_URL, configuration.appLaunchUrl)
                state.put(MqttUtils.STATE_SCREEN_ON, isScreenOn)
                state.put(MqttUtils.STATE_SCREENSAVER, screensaverActive)
                state.put(MqttUtils.STATE_WAKE, wakeActive)
                state.put(MqttUtils.STATE_CAMERA, configuration.cameraEnabled)
                state.put(MqttUtils.STATE_BRIGHTNESS, screenUtils.getCurrentScreenBrightness())
                state.put(MqttUtils.STATE_VOLUME, getSystemVolumePercent())
                state.put(MqttUtils.STATE_FULLSCREEN, configuration.fullScreen)
                state.put(MqttUtils.STATE_DARK_THEME, configuration.useDarkTheme)
                state.put(MqttUtils.STATE_PREVENT_SLEEP, configuration.appPreventSleep)
                state.put(MqttUtils.STATE_ZOOM, (configuration.testZoomLevel * 100).toInt())
                state.put(MqttUtils.STATE_DASHBOARD, resolveActiveDashboardName())
                state.put(MqttUtils.STATE_BATTERY, batteryLevel)
                state.put(MqttUtils.STATE_CHARGING, isCharging)
                state.put(MqttUtils.STATE_IP_ADDRESS, getLocalIpAddress())
                state.put(MqttUtils.STATE_WIFI_RSSI, getWifiRssi())
                state.put(MqttUtils.STATE_APP_VERSION, getAppVersionName())
                state.put(MqttUtils.STATE_MODEL, Build.MODEL)
                state.put(MqttUtils.STATE_MQTT_CONNECTED, mqttConnected)
                state.put(MqttUtils.STATE_ACTIVE_NOTIFICATIONS, activeNotificationsJson.length())
                state.put("ttsReady", textToSpeechModule?.isInitialized == true)
                state.put("ttsStatus", textToSpeechModule?.statusMessage ?: "not_started")
                state.put("deviceOwner", if (::deviceOwnerManager.isInitialized) deviceOwnerManager.isDeviceOwner() else false)
                state.put("deviceAdmin", if (::deviceOwnerManager.isInitialized) deviceOwnerManager.isDeviceAdmin() else false)
                state.put("otaStatus", DeviceOwnerManager.lastOtaStatus)
                state.put("diagnostics", buildDiagnosticsJson())
            } catch (e: JSONException) {
                e.printStackTrace()
            }
            return state
        }

    private fun buildDiagnosticsJson(): JSONObject {
        val diag = JSONObject()
        try {
            val overlay = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                android.provider.Settings.canDrawOverlays(applicationContext)
            } else true
            val writeSettings = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                android.provider.Settings.System.canWrite(applicationContext)
            } else true
            val pm = getSystemService(Context.POWER_SERVICE) as? PowerManager
            val batteryUnrestricted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && pm != null) {
                pm.isIgnoringBatteryOptimizations(packageName)
            } else true
            val cameraPerm = ContextCompat.checkSelfPermission(
                applicationContext,
                android.Manifest.permission.CAMERA
            ) == PackageManager.PERMISSION_GRANTED
            val notifPerm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                ContextCompat.checkSelfPermission(
                    applicationContext,
                    android.Manifest.permission.POST_NOTIFICATIONS
                ) == PackageManager.PERMISSION_GRANTED
            } else true
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as? android.app.NotificationManager
            val dndOff = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && nm != null) {
                nm.currentInterruptionFilter == android.app.NotificationManager.INTERRUPTION_FILTER_ALL
            } else true

            diag.put("overlayPermission", overlay)
            diag.put("writeSettings", writeSettings)
            diag.put("batteryUnrestricted", batteryUnrestricted)
            diag.put("cameraPermission", cameraPerm)
            diag.put("notificationPermission", notifPerm)
            diag.put("dndOff", dndOff)
            diag.put("deviceOwner", if (::deviceOwnerManager.isInitialized) deviceOwnerManager.isDeviceOwner() else false)
            diag.put("ttsReady", textToSpeechModule?.isInitialized == true)
            diag.put("mqttConnected", mqttConnected)
            if (xyz.wallpanel.app.utils.MiuiPermissions.isMiui()) {
                xyz.wallpanel.app.utils.MiuiPermissions.isOpAllowed(applicationContext, xyz.wallpanel.app.utils.MiuiPermissions.OP_SHOW_WHEN_LOCKED)?.let { diag.put("miuiLockScreen", it) }
                xyz.wallpanel.app.utils.MiuiPermissions.isOpAllowed(applicationContext, xyz.wallpanel.app.utils.MiuiPermissions.OP_BACKGROUND_POPUP)?.let { diag.put("miuiBackgroundPopup", it) }
                xyz.wallpanel.app.utils.MiuiPermissions.isOpAllowed(applicationContext, xyz.wallpanel.app.utils.MiuiPermissions.OP_AUTOSTART)?.let { diag.put("miuiAutostart", it) }
            }
        } catch (_: Exception) {
        }
        return diag
    }

    private fun getAvailableSensorsJson(): JSONArray {
        val arr = JSONArray()
        try {
            for (s in sensorReader.getSensors()) {
                arr.put(JSONObject().apply {
                    put("type", s.sensorType.orEmpty())
                    put("name", s.displayName.orEmpty())
                    put("unit", s.unit.orEmpty())
                })
            }
        } catch (_: Exception) {
        }
        return arr
    }

    private fun getAvailableCamerasJson(): JSONArray {
        val arr = JSONArray()
        try {
            if (ContextCompat.checkSelfPermission(this, android.Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                for (c in CameraUtils.getCameraList(this)) {
                    arr.put(JSONObject().apply {
                        put("id", c.cameraId)
                        put("description", c.description)
                    })
                }
            }
        } catch (_: Exception) {
        }
        return arr
    }

    private fun getSettingsJson(): JSONObject {
        return JSONObject().apply {
            // General & Display
            put("appLaunchUrl", configuration.appLaunchUrl)
            put("browserUserAgent", configuration.browserUserAgent)
            put("inactivityTime", configuration.inactivityTime)
            put("screenSaverDimValue", configuration.screenSaverDimValue)
            put("screenSaverDeepDimMinutes", configuration.screenSaverDeepDimMinutes)
            put("imageRotation", configuration.imageRotation)
            put("fullScreen", configuration.fullScreen)
            put("useDarkTheme", configuration.useDarkTheme)
            put("appPreventSleep", configuration.appPreventSleep)
            put("useScreenBrightness", configuration.useScreenBrightness)
            put("browserRefresh", configuration.browserRefresh)
            put("browserRefreshDisconnect", configuration.browserRefreshDisconnect)
            put("hasClockScreenSaver", configuration.hasClockScreenSaver)
            put("hasDimScreenSaver", configuration.hasDimScreenSaver)
            put("hasScreenSaverWallpaper", configuration.hasScreenSaverWallpaper)
            put("webScreenSaver", configuration.webScreenSaver)
            put("webScreenSaverUrl", configuration.webScreenSaverUrl)
            put("ignoreSSLErrors", configuration.ignoreSSLErrors)
            put("testZoomLevel", configuration.testZoomLevel.toDouble())
            put("startOnBoot", configuration.startOnBoot)
            put("appShowActivity", configuration.appShowActivity)
            put("hardwareAccelerated", configuration.hardwareAccelerated)
            put("settingsCode", configuration.settingsCode)
            put("requireSettingsPin", !configuration.isFirstTime)
            put("settingsDisabled", configuration.settingsDisabled)
            put("settingsTransparent", configuration.settingsTransparent)
            put("settingsLocation", configuration.settingsLocation)

            // Additional Settings: MQTT
            put("mqttEnabled", configuration.mqttEnabled)
            put("mqttBroker", configuration.mqttBroker)
            put("mqttServerPort", configuration.mqttServerPort)
            put("mqttVersion", configuration.mqttVersion)
            put("mqttTlsEnabled", configuration.mqttTlsEnabled)
            put("mqttBaseTopic", configuration.mqttBaseTopic)
            put("mqttClientId", configuration.mqttClientId)
            put("mqttUsername", configuration.mqttUsername)
            put("mqttPassword", configuration.mqttPassword)
            put("mqttDiscovery", configuration.mqttDiscovery)
            put("mqttDiscoveryTopic", configuration.mqttDiscoveryTopic)
            put("mqttDiscoveryDeviceName", configuration.mqttDiscoveryDeviceName)
            put("mqttLegacyDiscoveryEntities", configuration.mqttLegacyDiscoveryEntities)

            // Additional Settings: HTTP & MJPEG
            put("httpPort", configuration.httpPort)
            put("httpRestEnabled", configuration.httpRestEnabled)
            put("httpMJPEGEnabled", configuration.httpMJPEGEnabled)
            put("httpMJPEGMaxStreams", configuration.httpMJPEGMaxStreams)

            // Additional Settings: Camera, Motion, Face, QR
            put("cameraEnabled", configuration.cameraEnabled)
            put("cameraId", configuration.cameraId)
            put("cameraFPS", configuration.cameraFPS.toDouble())
            put("cameraRotate", configuration.cameraRotate.toDouble())
            put("cameraMotionEnabled", configuration.cameraMotionEnabled)
            put("cameraMotionWake", configuration.cameraMotionWake)
            put("cameraMotionBright", configuration.cameraMotionBright)
            put("cameraMotionLeniency", configuration.cameraMotionLeniency)
            put("cameraMotionMinLuma", configuration.cameraMotionMinLuma)
            put("motionResetTime", configuration.motionResetTime)
            put("cameraFaceEnabled", configuration.cameraFaceEnabled)
            put("cameraFaceWake", configuration.cameraFaceWake)
            put("cameraFaceSize", configuration.cameraFaceSize)
            put("cameraFaceRotation", configuration.cameraFaceRotation)
            put("cameraQRCodeEnabled", configuration.cameraQRCodeEnabled)
            put("useLegacyCamera", configuration.useLegacyCamera)
            put("cameraResolution", configuration.cameraResolution)
            put("availableCameras", getAvailableCamerasJson())

            // Additional Settings: Sensors
            put("sensorsEnabled", configuration.sensorsEnabled)
            put("mqttSensorFrequency", configuration.mqttSensorFrequency)
            put("availableSensors", getAvailableSensorsJson())

            put("dashboards", getDashboardsJsonArray())
        }
    }

    private fun applySettingsJson(body: JSONObject): Boolean {
        return try {
            var mqttChanged = false
            var cameraChanged = false
            var sensorsChanged = false
            var httpChanged = false
            var uiChanged = false

            // General & Display
            if (body.has("appLaunchUrl")) {
                val url = body.optString("appLaunchUrl", "").trim()
                if (url.isNotEmpty()) configuration.appLaunchUrl = url
            }
            if (body.has("browserUserAgent")) {
                configuration.browserUserAgent = body.optString("browserUserAgent", "")
            }
            if (body.has("inactivityTime")) {
                val ms = body.optLong("inactivityTime", configuration.inactivityTime)
                if (ms >= 5000L) configuration.inactivityTime = ms
            }
            if (body.has("screenSaverDimValue")) {
                val dim = body.optInt("screenSaverDimValue", configuration.screenSaverDimValue).coerceIn(0, 99)
                configuration.screenSaverDimValue = dim
                val b = configuration.screenBrightness
                if (b in 1..255) {
                    configuration.screenScreenSaverBrightness = if (dim > 0) (b - b * dim / 100).coerceAtLeast(1) else b
                }
            }
            if (body.has("screenSaverDeepDimMinutes")) {
                configuration.screenSaverDeepDimMinutes = body.optInt("screenSaverDeepDimMinutes", configuration.screenSaverDeepDimMinutes).coerceIn(0, 1440)
            }
            if (body.has("imageRotation")) {
                configuration.imageRotation = body.optInt("imageRotation", configuration.imageRotation).coerceIn(1, 1440)
            }
            if (body.has("fullScreen")) {
                setFullscreen(body.getBoolean("fullScreen"))
            }
            if (body.has("useDarkTheme")) {
                setDarkTheme(body.getBoolean("useDarkTheme"))
            }
            if (body.has("appPreventSleep")) {
                setPreventSleep(body.getBoolean("appPreventSleep"))
            }
            if (body.has("useScreenBrightness")) {
                configuration.useScreenBrightness = body.getBoolean("useScreenBrightness")
            }
            if (body.has("browserRefresh")) {
                configuration.browserRefresh = body.getBoolean("browserRefresh")
                uiChanged = true
            }
            if (body.has("browserRefreshDisconnect")) {
                configuration.browserRefreshDisconnect = body.getBoolean("browserRefreshDisconnect")
            }
            if (body.has("hasClockScreenSaver")) {
                configuration.hasClockScreenSaver = body.getBoolean("hasClockScreenSaver")
            }
            if (body.has("hasDimScreenSaver")) {
                configuration.hasDimScreenSaver = body.getBoolean("hasDimScreenSaver")
            }
            if (body.has("hasScreenSaverWallpaper")) {
                configuration.hasScreenSaverWallpaper = body.getBoolean("hasScreenSaverWallpaper")
            }
            if (body.has("webScreenSaver")) {
                configuration.webScreenSaver = body.getBoolean("webScreenSaver")
            }
            if (body.has("webScreenSaverUrl")) {
                configuration.webScreenSaverUrl = body.optString("webScreenSaverUrl", configuration.webScreenSaverUrl)
            }
            if (body.has("ignoreSSLErrors")) {
                configuration.ignoreSSLErrors = body.getBoolean("ignoreSSLErrors")
            }
            if (body.has("testZoomLevel")) {
                val z = body.optDouble("testZoomLevel", configuration.testZoomLevel.toDouble()).toFloat()
                if (z in 0.5f..3.0f) setZoom(z)
            }
            if (body.has("startOnBoot")) {
                configuration.startOnBoot = body.getBoolean("startOnBoot")
            }
            if (body.has("appShowActivity")) {
                configuration.appShowActivity = body.getBoolean("appShowActivity")
                uiChanged = true
            }
            if (body.has("hardwareAccelerated")) {
                configuration.hardwareAccelerated = body.getBoolean("hardwareAccelerated")
            }
            if (body.has("requireSettingsPin")) {
                configuration.isFirstTime = !body.getBoolean("requireSettingsPin")
            }
            if (body.has("settingsCode")) {
                val code = body.optString("settingsCode", "").trim()
                if (code.length == 4 && code.all { it.isDigit() }) {
                    configuration.settingsCode = code
                }
            }
            if (body.has("settingsDisabled")) {
                configuration.settingsDisabled = body.getBoolean("settingsDisabled")
                uiChanged = true
            }
            if (body.has("settingsTransparent")) {
                configuration.settingsTransparent = body.getBoolean("settingsTransparent")
                uiChanged = true
            }
            if (body.has("settingsLocation")) {
                configuration.settingsLocation = body.optInt("settingsLocation", 0).coerceIn(0, 3)
                uiChanged = true
            }

            // Additional Settings: MQTT
            if (body.has("mqttEnabled")) {
                configuration.mqttEnabled = body.getBoolean("mqttEnabled")
                mqttChanged = true
            }
            if (body.has("mqttBroker")) {
                val v = body.optString("mqttBroker", "").trim()
                if (v.isNotEmpty()) {
                    configuration.mqttBroker = v
                    mqttChanged = true
                }
            }
            if (body.has("mqttServerPort")) {
                val p = body.optInt("mqttServerPort", configuration.mqttServerPort)
                if (p in 1..65535) {
                    configuration.mqttServerPort = p
                    mqttChanged = true
                }
            }
            if (body.has("mqttVersion")) {
                val v = body.optString("mqttVersion", "5.0").trim()
                if (v == "5.0" || v == "3.1.1") {
                    configuration.mqttVersion = v
                    mqttChanged = true
                }
            }
            if (body.has("mqttTlsEnabled")) {
                configuration.mqttTlsEnabled = body.getBoolean("mqttTlsEnabled")
                mqttChanged = true
            }
            if (body.has("mqttBaseTopic")) {
                val raw = body.optString("mqttBaseTopic", "").trim()
                if (raw.isNotEmpty()) {
                    configuration.mqttBaseTopic = if (raw.endsWith("/")) raw else "$raw/"
                    mqttChanged = true
                }
            }
            if (body.has("mqttClientId")) {
                val v = body.optString("mqttClientId", "").trim()
                if (v.isNotEmpty()) {
                    configuration.mqttClientId = v
                    mqttChanged = true
                }
            }
            if (body.has("mqttUsername")) {
                configuration.mqttUsername = body.optString("mqttUsername", "")
                mqttChanged = true
            }
            if (body.has("mqttPassword")) {
                configuration.mqttPassword = body.optString("mqttPassword", "")
                mqttChanged = true
            }
            if (body.has("mqttDiscovery")) {
                configuration.mqttDiscovery = body.getBoolean("mqttDiscovery")
                mqttChanged = true
            }
            if (body.has("mqttDiscoveryTopic")) {
                val v = body.optString("mqttDiscoveryTopic", "").trim()
                if (v.isNotEmpty()) {
                    configuration.mqttDiscoveryTopic = v
                    mqttChanged = true
                }
            }
            if (body.has("mqttDiscoveryDeviceName")) {
                val v = body.optString("mqttDiscoveryDeviceName", "").trim()
                if (v.isNotEmpty()) {
                    configuration.mqttDiscoveryDeviceName = v
                    mqttChanged = true
                }
            }
            if (body.has("mqttLegacyDiscoveryEntities")) {
                configuration.mqttLegacyDiscoveryEntities = body.getBoolean("mqttLegacyDiscoveryEntities")
                mqttChanged = true
            }

            // Additional Settings: HTTP & MJPEG
            val oldPort = configuration.httpPort
            if (body.has("httpPort")) {
                val p = body.optInt("httpPort", oldPort)
                if (p in 1024..65535 && p != oldPort) {
                    configuration.httpPort = p
                    httpChanged = true
                }
            }
            if (body.has("httpRestEnabled")) {
                configuration.httpRestEnabled = body.getBoolean("httpRestEnabled")
            }
            if (body.has("httpMJPEGEnabled")) {
                val enabled = body.getBoolean("httpMJPEGEnabled")
                if (enabled != configuration.httpMJPEGEnabled) {
                    configuration.httpMJPEGEnabled = enabled
                    cameraChanged = true
                }
            }
            if (body.has("httpMJPEGMaxStreams")) {
                configuration.httpMJPEGMaxStreams = body.optInt("httpMJPEGMaxStreams", 1).coerceIn(1, 10)
            }

            // Additional Settings: Camera, Motion, Face, QR
            if (body.has("cameraEnabled")) {
                configuration.cameraEnabled = body.getBoolean("cameraEnabled")
                cameraChanged = true
            }
            if (body.has("cameraId")) {
                configuration.cameraId = body.optInt("cameraId", 0).coerceAtLeast(0)
                cameraChanged = true
            }
            if (body.has("cameraFPS")) {
                configuration.cameraFPS = body.optDouble("cameraFPS", 15.0).toFloat().coerceIn(1f, 30f)
                cameraChanged = true
            }
            if (body.has("cameraRotate")) {
                configuration.cameraRotate = body.optDouble("cameraRotate", 0.0).toFloat()
                cameraChanged = true
            }
            if (body.has("cameraMotionEnabled")) {
                configuration.cameraMotionEnabled = body.getBoolean("cameraMotionEnabled")
                cameraChanged = true
            }
            if (body.has("cameraMotionWake")) {
                configuration.cameraMotionWake = body.getBoolean("cameraMotionWake")
            }
            if (body.has("cameraMotionBright")) {
                configuration.cameraMotionBright = body.getBoolean("cameraMotionBright")
            }
            if (body.has("cameraMotionLeniency")) {
                configuration.cameraMotionLeniency = body.optInt("cameraMotionLeniency", 20).coerceIn(1, 100)
                cameraChanged = true
            }
            if (body.has("cameraMotionMinLuma")) {
                configuration.cameraMotionMinLuma = body.optInt("cameraMotionMinLuma", 1000).coerceIn(0, 10000)
                cameraChanged = true
            }
            if (body.has("motionResetTime")) {
                configuration.motionResetTime = body.optInt("motionResetTime", 30).coerceIn(1, 3600)
            }
            if (body.has("cameraFaceEnabled")) {
                configuration.cameraFaceEnabled = body.getBoolean("cameraFaceEnabled")
                cameraChanged = true
            }
            if (body.has("cameraFaceWake")) {
                configuration.cameraFaceWake = body.getBoolean("cameraFaceWake")
            }
            if (body.has("cameraFaceSize")) {
                configuration.cameraFaceSize = body.optInt("cameraFaceSize", 0).coerceIn(0, 100)
            }
            if (body.has("cameraFaceRotation")) {
                configuration.cameraFaceRotation = body.getBoolean("cameraFaceRotation")
            }
            if (body.has("cameraQRCodeEnabled")) {
                configuration.cameraQRCodeEnabled = body.getBoolean("cameraQRCodeEnabled")
                cameraChanged = true
            }
            if (body.has("useLegacyCamera")) {
                configuration.useLegacyCamera = body.getBoolean("useLegacyCamera")
                cameraChanged = true
            }
            if (body.has("cameraResolution")) {
                configuration.cameraResolution = body.optString("cameraResolution", "640x480")
                cameraChanged = true
            }

            // Additional Settings: Sensors
            if (body.has("sensorsEnabled")) {
                configuration.sensorsEnabled = body.getBoolean("sensorsEnabled")
                sensorsChanged = true
            }
            if (body.has("mqttSensorFrequency")) {
                configuration.mqttSensorFrequency = body.optInt("mqttSensorFrequency", 60).coerceIn(5, 86400)
                sensorsChanged = true
            }

            // Apply live hot-reloads on the Main thread
            Handler(Looper.getMainLooper()).post {
                if (uiChanged) {
                    LocalBroadcastManager.getInstance(applicationContext)
                        .sendBroadcast(Intent(BROADCAST_ACTION_REFRESH_UI))
                }
                if (mqttChanged) {
                    reconnectMqttLive()
                }
                if (sensorsChanged) {
                    sensorReader.stopReadings()
                    startSensors()
                    if (configuration.mqttDiscovery && mqttConnected) publishDiscovery()
                }
                if (cameraChanged) {
                    cameraReader?.stopCamera()
                    stopMJPEG()
                    if (configuration.cameraEnabled) {
                        configureCamera()
                        if (configuration.httpMJPEGEnabled) {
                            startHttp()
                        }
                    }
                    if (configuration.mqttDiscovery && mqttConnected) publishDiscovery()
                }
                if (httpChanged) {
                    // Delay slightly so current HTTP response finishes cleanly before rebinding port
                    Handler(Looper.getMainLooper()).postDelayed({
                        stopHttp()
                        startHttp()
                    }, 400L)
                }
                publishApplicationState(force = true)
            }
            true
        } catch (e: Exception) {
            Timber.e(e, "Failed to apply settings JSON")
            false
        }
    }

    private fun reconnectMqttLive() {
        reconnectHandler.removeCallbacksAndMessages(null)
        mqttConnecting = false
        mqttModule?.let {
            try {
                lifecycle.removeObserver(it)
                it.pause()
            } catch (_: Exception) {
            }
            mqttModule = null
        }
        mqttConnected = false
        if (mqttOptions.isValid) {
            mqttModule = MQTTModule(applicationContext, mqttOptions, this@WallPanelService)
            lifecycle.addObserver(mqttModule!!)
            mqttModule?.restart()
        }
    }

    private fun startForeground() {
        // make a continuously running notification
        val notificationUtils = NotificationUtils(applicationContext, application.resources)
        val notification = notificationUtils.createNotification(getString(R.string.wallpanel_service_notification_title), getString(R.string.wallpanel_service_notification_message))
        val foregroundType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        ServiceCompat.startForeground(this, ONGOING_NOTIFICATION_ID, notification, foregroundType)

        // listen for network connectivity changes
        connectionLiveData = ConnectionLiveData(this)
        connectionLiveData?.observe(this, Observer { connected ->
            if (connected!!) {
                handleNetworkConnect()
            } else {
                handleNetworkDisconnect()
            }
        })

        sendServiceStarted()
    }

    private fun handleNetworkConnect() {
        mqttModule?.let {
            if (!hasNetwork()) {
                it.restart()
            }
        }
        hasNetwork.set(true)
    }

    private fun handleNetworkDisconnect() {
        mqttModule?.let {
            if (hasNetwork()) {
                it.pause()
            }
        }
        hasNetwork.set(false)
    }

    private fun hasNetwork(): Boolean {
        return hasNetwork.get()
    }

    @SuppressLint("WakelockTimeout")
    private fun configurePowerOptions() {
        if (partialWakeLock != null && !partialWakeLock!!.isHeld) {
            partialWakeLock!!.acquire(3000)
        }
        try {
            if (cpuWakeLock != null && !cpuWakeLock!!.isHeld) {
                cpuWakeLock!!.acquire()
            }
        } catch (ex: Exception) {
            Timber.w(ex, "Failed to acquire persistent CPU wake lock")
        }
        if (wifiLock != null && !wifiLock!!.isHeld) {
            wifiLock!!.acquire()
        }
        try {
            keyguardLock?.disableKeyguard()
        } catch (ex: Exception) {
            Timber.i("Disabling keyguard didn't work")
            ex.printStackTrace()
        }
    }

    private fun stopPowerOptions() {
        Timber.i("Releasing Screen/WiFi Locks")
        if (partialWakeLock != null && partialWakeLock!!.isHeld) {
            partialWakeLock!!.release()
        }
        try {
            if (cpuWakeLock != null && cpuWakeLock!!.isHeld) {
                cpuWakeLock!!.release()
            }
        } catch (ex: Exception) {
            Timber.w(ex, "Failed to release persistent CPU wake lock")
        }
        if (wifiLock != null && wifiLock!!.isHeld) {
            wifiLock!!.release()
        }
        try {
            keyguardLock!!.reenableKeyguard()
        } catch (ex: Exception) {
            Timber.i("Enabling keyguard didn't work")
            ex.printStackTrace()
        }
    }

    private fun startSensors() {
        if (configuration.sensorsEnabled && mqttOptions.isValid) {
            sensorReader.startReadings(configuration.mqttSensorFrequency, sensorCallback)
        }
    }

    private fun configureMqtt() {
        Timber.d("configureMqtt")
        if (mqttModule == null && mqttOptions.isValid) {
            mqttModule = MQTTModule(this@WallPanelService.applicationContext, mqttOptions, this@WallPanelService)
            lifecycle.addObserver(mqttModule!!)
        }
    }

    override fun onMQTTConnect() {
        Timber.w("onMQTTConnect")
        mqttConnected = true
        if (mqttAlertMessageShown) {
            clearAlertMessage() // clear any dialogs
            mqttAlertMessageShown = false
        }
        clearFaceDetected()
        clearMotionDetected()
        publishApplicationState(force = true)
        if (configuration.sensorsEnabled) {
            sensorReader.refreshSensors()
        }
        if (configuration.mqttDiscovery) {
            publishDiscovery()
        }
        mqttInitConnection.set(false)
    }

    override fun onMQTTDisconnect() {
        Timber.e("onMQTTDisconnect")
        mqttConnected = false
        handleMQTTDisconnected()
    }

    override fun onMQTTException(message: String) {
        Timber.e("onMQTTException: $message")
        mqttConnected = false
        handleMQTTDisconnected()
    }

    private fun handleMQTTDisconnected() {
        if (hasNetwork()) {
            if (mqttInitConnection.get()) {
                mqttInitConnection.set(false)
                sendAlertMessage(getString(R.string.error_mqtt_exception))
                mqttAlertMessageShown = true
            }
            if (!mqttConnecting) {
                reconnectHandler.removeCallbacksAndMessages(null)
                reconnectHandler.postDelayed(restartMqttRunnable, 30000)
                mqttConnecting = true
            }
        }
    }

    override fun onMQTTMessage(id: String, topic: String, payload: String) {
        Timber.i("onMQTTMessage: $id, $topic, $payload")
        processCommand(payload)
    }

    private fun publishCommand(command: String, data: JSONObject) {
        publishMessage("${configuration.mqttBaseTopic}${command}", data.toString(), false)
    }

    private fun publishMessage(topic: String, message: String, retain: Boolean) {
        mqttModule?.publish(topic, message, retain)
    }

    private fun configureCamera() {
        val cameraEnabled = configuration.cameraEnabled
        if (cameraEnabled && cameraReader == null) {
            cameraReader = CameraReader(applicationContext)
            cameraReader?.setScreenActive(isScreenOn)
            cameraReader?.startCamera(cameraDetectorCallback, configuration)
        } else if (cameraEnabled) {
            cameraReader?.setScreenActive(isScreenOn)
            cameraReader?.startCamera(cameraDetectorCallback, configuration)
        }
    }

    private fun configureTextToSpeech() {
        if (textToSpeechModule == null) {
            textToSpeechModule = TextToSpeechModule(applicationContext)
            textToSpeechModule?.let {
                lifecycle.addObserver(it)
                it.start()
            }
        }
    }

    private fun configureAudioPlayer() {
        audioPlayer = MediaPlayer()
        audioPlayer?.setOnPreparedListener { audioPlayer ->
            Timber.d("audioPlayer: File buffered, playing it now")
            audioPlayerBusy = false
            audioPlayer.start()
        }
        audioPlayer?.setOnCompletionListener { audioPlayer ->
            Timber.d("audioPlayer: Cleanup")
            if (audioPlayer.isPlaying) {  // should never happen, just in case
                audioPlayer.stop()
            }
            audioPlayer.reset()
            audioPlayerBusy = false
        }
        audioPlayer?.setOnErrorListener { audioPlayer, i, i1 ->
            Timber.d("audioPlayer: Error playing file")
            audioPlayerBusy = false
            false
        }
    }

    private fun addCorsHeaders(response: AsyncHttpServerResponse) {
        response.headers.set("Access-Control-Allow-Origin", "*")
        response.headers.set("Access-Control-Allow-Methods", "GET, POST, OPTIONS")
        response.headers.set("Access-Control-Allow-Headers", "Content-Type")
        response.headers.set("Cache-Control", "no-store")
    }

    private fun parseRequestJson(request: AsyncHttpServerRequest): JSONObject? {
        return try {
            when (val body = request.body) {
                is JSONObjectBody -> body.get()
                is StringBody -> JSONObject(body.get())
                else -> {
                    val raw = body?.get()?.toString()?.trim().orEmpty()
                    if (raw.isNotEmpty()) JSONObject(raw) else null
                }
            }
        } catch (e: Exception) {
            Timber.e(e, "Failed to parse JSON body")
            null
        }
    }

    private fun sendJson(response: AsyncHttpServerResponse, json: JSONObject, statusCode: Int = 200) {
        addCorsHeaders(response)
        response.code(statusCode)
        response.send("application/json; charset=utf-8", json.toString())
    }

    private fun loadRemotePanelHtml(): String {
        return try {
            applicationContext.assets.open("remote_panel.html").bufferedReader().use { it.readText() }
        } catch (e: Exception) {
            Timber.e(e, "Failed to read remote_panel.html asset")
            "<html><body><h1>WallPanel Remote</h1><p>UI asset not found.</p></body></html>"
        }
    }

    private fun startHttp() {
        if (!configuration.httpEnabled) {
            Timber.d("HTTP server disabled in configuration")
            return
        }

        try {
            if (httpServer == null) {
                Timber.d("startHttp on port ${configuration.httpPort}")

                // Best-effort UTF-8 override for AndroidAsync
                try {
                    val charsetsClass = Charsets::class.java
                    val us_ascii = charsetsClass.getDeclaredField("US_ASCII")
                    us_ascii.isAccessible = true
                    us_ascii.set(Charsets::class.java, Charsets.UTF_8)
                } catch (e: Exception) {
                    Timber.w(e, "Could not override AndroidAsync US_ASCII charset")
                }

                val server = object : AsyncHttpServer() {
                    override fun onUnknownBody(headers: Headers): AsyncHttpRequestBody<*> {
                        val ct = headers.get("Content-Type").orEmpty().lowercase()
                        if (ct.contains("octet-stream") || ct.contains("vnd.android.package-archive")) {
                            return RawFileRequestBody(File(applicationContext.cacheDir, "wallpanel_ota_upload.apk"))
                        }
                        return super.onUnknownBody(headers)
                    }
                }
                server.setErrorCallback { ex ->
                    Timber.e(ex, "AsyncHttpServer error on port ${configuration.httpPort}")
                }
                httpServer = server

                if (configuration.httpRestEnabled) {
                    registerRestRoutes(server)
                }
                if (configuration.httpMJPEGEnabled) {
                    registerMjpegRoutes(server)
                }

                server.listen(AsyncServer.getDefault(), configuration.httpPort)
                Timber.i("Started HTTP server on port ${configuration.httpPort}")
            } else {
                if (configuration.httpMJPEGEnabled) {
                    httpServer?.let { registerMjpegRoutes(it) }
                }
            }
        } catch (e: Exception) {
            Timber.e(e, "Failed to start HTTP server on port ${configuration.httpPort}")
            httpServer = null
        }
    }

    private fun registerRestRoutes(server: AsyncHttpServer) {
        server.addAction("OPTIONS", "/api/.*") { _, response ->
            addCorsHeaders(response)
            response.code(204)
            response.send("")
        }

        server.addAction("GET", "/") { _, response ->
            Timber.i("GET Arrived (/)")
            addCorsHeaders(response)
            response.send("text/html; charset=utf-8", loadRemotePanelHtml())
        }

        server.addAction("GET", "/index.html") { _, response ->
            addCorsHeaders(response)
            response.send("text/html; charset=utf-8", loadRemotePanelHtml())
        }

        server.addAction("POST", "/api/command") { request, response ->
            var result = false
            val body = parseRequestJson(request)
            if (body != null) {
                Timber.i("POST Json Arrived (/api/command)")
                result = processCommand(body)
            }
            val j = JSONObject()
            try {
                j.put("result", result)
                j.put("state", state)
            } catch (e: JSONException) {
                e.printStackTrace()
            }
            sendJson(response, j, if (result) 200 else 400)
        }

        server.addAction("GET", "/api/state") { _, response ->
            Timber.i("GET Arrived (/api/state)")
            val fullState = state
            fullState.put("dashboards", getDashboardsJsonArray())
            fullState.put("notifications", activeNotificationsJson)
            sendJson(response, fullState)
        }

        server.addAction("POST", "/api/notify") { request, response ->
            Timber.i("POST Arrived (/api/notify)")
            val body = parseRequestJson(request)
            val ok = if (body != null) {
                triggerPopupNotification(body)
                true
            } else {
                false
            }
            val res = JSONObject().apply {
                put("result", ok)
                put("activeNotifications", activeNotificationsJson.length())
            }
            sendJson(response, res, if (ok) 200 else 400)
        }

        server.addAction("POST", "/api/notify/clear") { request, response ->
            Timber.i("POST Arrived (/api/notify/clear)")
            val body = parseRequestJson(request)
            val id = body?.optString("id", "")?.trim()?.ifEmpty { null }
            clearPopupNotifications(id)
            val res = JSONObject().apply {
                put("result", true)
            }
            sendJson(response, res)
        }

        server.addAction("GET", "/api/dashboards") { _, response ->
            Timber.i("GET Arrived (/api/dashboards)")
            val res = JSONObject().apply {
                put("dashboards", getDashboardsJsonArray())
                put("launchUrl", configuration.appLaunchUrl)
                put("currentUrl", appLaunchUrl.orEmpty())
            }
            sendJson(response, res)
        }

        server.addAction("POST", "/api/dashboards") { request, response ->
            Timber.i("POST Arrived (/api/dashboards)")
            val body = parseRequestJson(request)
            if (body != null && body.has("dashboards")) {
                val arr = body.optJSONArray("dashboards")
                val list = mutableListOf<Pair<String, String>>()
                if (arr != null) {
                    for (i in 0 until arr.length()) {
                        val item = arr.optJSONObject(i) ?: continue
                        val name = item.optString("name", "").trim()
                        val url = item.optString("url", "").trim()
                        if (name.isNotEmpty() && url.isNotEmpty()) {
                            list.add(name to url)
                        }
                    }
                }
                configuration.setDashboardPresets(list)
                if (configuration.mqttDiscovery) {
                    publishDiscovery()
                }
                publishApplicationState(force = true)
                val res = JSONObject().apply {
                    put("result", true)
                    put("dashboards", getDashboardsJsonArray())
                }
                sendJson(response, res)
            } else {
                sendJson(response, JSONObject().put("result", false).put("error", "Missing dashboards array"), 400)
            }
        }

        server.addAction("GET", "/api/settings") { _, response ->
            Timber.i("GET Arrived (/api/settings)")
            sendJson(response, getSettingsJson())
        }

        server.addAction("POST", "/api/settings") { request, response ->
            Timber.i("POST Arrived (/api/settings)")
            val body = parseRequestJson(request)
            val ok = if (body != null) applySettingsJson(body) else false
            val res = JSONObject().apply {
                put("result", ok)
                put("settings", getSettingsJson())
                put("state", state)
            }
            sendJson(response, res, if (ok) 200 else 400)
        }

        server.addAction("POST", "/api/system/reboot") { _, response ->
            Timber.i("POST Arrived (/api/system/reboot)")
            val (ok, msg) = deviceOwnerManager.rebootDevice()
            sendJson(response, JSONObject().put("result", ok).put("message", msg), if (ok) 200 else 403)
        }

        server.addAction("POST", "/api/system/lock") { _, response ->
            Timber.i("POST Arrived (/api/system/lock)")
            val (ok, msg) = deviceOwnerManager.lockScreen()
            sendJson(response, JSONObject().put("result", ok).put("message", msg), if (ok) 200 else 403)
        }

        server.addAction("POST", "/api/system/restart-app") { _, response ->
            Timber.i("POST Arrived (/api/system/restart-app)")
            val (ok, msg) = deviceOwnerManager.restartApp()
            sendJson(response, JSONObject().put("result", ok).put("message", msg), if (ok) 200 else 500)
        }

        server.addAction("GET", "/api/exit-info") { _, response ->
            Timber.i("GET Arrived (/api/exit-info)")
            val out = JSONObject()
            val items = JSONArray()
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                out.put("supported", true)
                try {
                    val am = getSystemService(Context.ACTIVITY_SERVICE) as android.app.ActivityManager
                    val sdf = java.text.SimpleDateFormat("yyyy-MM-dd HH:mm:ss", java.util.Locale.getDefault())
                    val reasons = am.getHistoricalProcessExitReasons(packageName, 0, 20)
                    for (info in reasons) {
                        val reasonName = when (info.reason) {
                            android.app.ApplicationExitInfo.REASON_EXIT_SELF -> "EXIT_SELF"
                            android.app.ApplicationExitInfo.REASON_SIGNALED -> "SIGNALED"
                            android.app.ApplicationExitInfo.REASON_LOW_MEMORY -> "LOW_MEMORY"
                            android.app.ApplicationExitInfo.REASON_CRASH -> "CRASH"
                            android.app.ApplicationExitInfo.REASON_CRASH_NATIVE -> "CRASH_NATIVE"
                            android.app.ApplicationExitInfo.REASON_ANR -> "ANR"
                            android.app.ApplicationExitInfo.REASON_INITIALIZATION_FAILURE -> "INIT_FAILURE"
                            android.app.ApplicationExitInfo.REASON_PERMISSION_CHANGE -> "PERMISSION_CHANGE"
                            android.app.ApplicationExitInfo.REASON_EXCESSIVE_RESOURCE_USAGE -> "EXCESSIVE_RESOURCE"
                            android.app.ApplicationExitInfo.REASON_USER_REQUESTED -> "USER_REQUESTED"
                            android.app.ApplicationExitInfo.REASON_USER_STOPPED -> "USER_STOPPED"
                            android.app.ApplicationExitInfo.REASON_DEPENDENCY_DIED -> "DEPENDENCY_DIED"
                            android.app.ApplicationExitInfo.REASON_OTHER -> "OTHER_SYSTEM_KILL"
                            else -> "UNKNOWN(${info.reason})"
                        }
                        items.put(JSONObject().apply {
                            put("timestamp", sdf.format(java.util.Date(info.timestamp)))
                            put("epochMs", info.timestamp)
                            put("pid", info.pid)
                            put("process", info.processName ?: "")
                            put("reasonCode", info.reason)
                            put("reason", reasonName)
                            put("description", info.description ?: "")
                            put("importance", info.importance)
                            put("pssMb", (info.pss / 1024L))
                            put("rssMb", (info.rss / 1024L))
                        })
                    }
                } catch (e: Exception) {
                    Timber.w(e, "Failed to read historical process exit reasons")
                    out.put("error", e.message ?: "unknown error")
                }
            } else {
                out.put("supported", false)
            }
            out.put("items", items)
            sendJson(response, out)
        }

        server.addAction("GET", "/api/ota/check") { _, response ->
            Timber.i("GET Arrived (/api/ota/check)")
            Thread {
                val out = JSONObject()
                val current = getAppVersionName()
                out.put("currentVersion", current)
                try {
                    val url = java.net.URL("https://api.github.com/repos/Federico83-hassio/wallpanel-android/releases/latest")
                    val conn = (url.openConnection() as java.net.HttpURLConnection).apply {
                        connectTimeout = 6000
                        readTimeout = 6000
                        setRequestProperty("Accept", "application/vnd.github+json")
                        setRequestProperty("User-Agent", "WallPanel-Android/$current")
                    }
                    val code = conn.responseCode
                    if (code in 200..299) {
                        val body = conn.inputStream.bufferedReader().use { it.readText() }
                        val rel = JSONObject(body)
                        val tag = rel.optString("tag_name", "").trim()
                        val latest = tag.removePrefix("v").removePrefix("V")
                        var apkUrl = ""
                        var apkName = ""
                        val assets = rel.optJSONArray("assets")
                        if (assets != null) {
                            for (i in 0 until assets.length()) {
                                val asset = assets.optJSONObject(i) ?: continue
                                val name = asset.optString("name", "")
                                if (name.endsWith(".apk", ignoreCase = true)) {
                                    apkName = name
                                    apkUrl = asset.optString("browser_download_url", "")
                                    break
                                }
                            }
                        }
                        out.put("result", true)
                        out.put("latestVersion", latest)
                        out.put("tagName", tag)
                        out.put("releaseName", rel.optString("name", tag))
                        out.put("releaseUrl", rel.optString("html_url", ""))
                        out.put("apkName", apkName)
                        out.put("apkUrl", apkUrl)
                        out.put("updateAvailable", compareSemVer(latest, current) > 0)
                        sendJson(response, out, 200)
                    } else {
                        out.put("result", false)
                        out.put("message", "GitHub HTTP $code")
                        sendJson(response, out, 502)
                    }
                    conn.disconnect()
                } catch (e: Exception) {
                    Timber.w(e, "Failed checking GitHub release")
                    out.put("result", false)
                    out.put("message", e.message ?: "Network error")
                    sendJson(response, out, 502)
                }
            }.start()
        }

        server.addAction("POST", "/api/ota/url") { request, response ->
            Timber.i("POST Arrived (/api/ota/url)")
            val body = parseRequestJson(request)
            val url = body?.optString("url", "")?.trim().orEmpty()
            val (ok, msg) = if (url.isNotEmpty()) {
                deviceOwnerManager.installApkFromUrl(url)
            } else {
                false to "Parametro 'url' mancante"
            }
            sendJson(response, JSONObject().put("result", ok).put("message", msg).put("otaStatus", DeviceOwnerManager.lastOtaStatus), if (ok) 200 else 400)
        }

        server.addAction("POST", "/api/ota/upload") { request, response ->
            Timber.i("POST Arrived (/api/ota/upload)")
            val rawBody = request.body
            val uploadedFile = if (rawBody is RawFileRequestBody) rawBody.get() else null
            val (ok, msg) = if (uploadedFile != null && uploadedFile.exists()) {
                deviceOwnerManager.installApkFromFile(uploadedFile)
            } else {
                false to "Caricamento fallito: invia il file .apk con Content-Type: application/octet-stream"
            }
            sendJson(response, JSONObject().put("result", ok).put("message", msg).put("otaStatus", DeviceOwnerManager.lastOtaStatus), if (ok) 200 else 400)
        }

        Timber.i("Enabled REST Endpoints and Remote Web UI on port ${configuration.httpPort}")
    }

    private fun stopHttp() {
        Timber.d("stopHttp")
        httpServer?.let {
            stopMJPEG()
            it.stop()
            httpServer = null
        }
    }

    private fun registerMjpegRoutes(server: AsyncHttpServer) {
        startMJPEG()
        server.removeAction("GET", "/camera/stream")
        server.removeAction("GET", "/camera/snapshot")
        server.addAction("GET", "/camera/stream") { _, response ->
            Timber.i("GET Arrived (/camera/stream)")
            if (isScreenOn && configuration.cameraEnabled && cameraReader?.isFrameStale(5000L) == true) {
                scheduleCameraRecovery(0L)
            }
            startMJPEG(response)
        }
        server.addAction("GET", "/camera/snapshot") { _, response ->
            Timber.i("GET Arrived (/camera/snapshot)")
            addCorsHeaders(response)
            if (isScreenOn && configuration.cameraEnabled && cameraReader?.isFrameStale(5000L) == true) {
                scheduleCameraRecovery(0L)
            }
            cameraReader?.requestSnapshot()
            val frame = latestJpegFrame
            if (frame != null && frame.isNotEmpty()) {
                response.headers.set("Cache-Control", "no-cache, no-store, must-revalidate")
                response.code(200)
                response.send("image/jpeg", frame.copyOf())
            } else {
                response.code(503)
                response.send("text/plain; charset=utf-8", "No camera frame available yet")
            }
        }
        Timber.i("Enabled MJPEG (/camera/stream) and Snapshot (/camera/snapshot) endpoints")
    }

    private fun writeMjpegFrame(socket: AsyncHttpServerResponse, jpeg: ByteArray) {
        socket.server.post {
            if (!socket.isOpen) {
                mJpegSockets.remove(socket)
                return@post
            }
            try {
                val bb = ByteBufferList()
                bb.add(ByteBuffer.wrap("--jpgboundary\r\nContent-Type: image/jpeg\r\n".toByteArray()))
                bb.add(ByteBuffer.wrap(("Content-Length: " + jpeg.size + "\r\n\r\n").toByteArray()))
                bb.add(ByteBuffer.wrap(jpeg.copyOf()))
                bb.add(ByteBuffer.wrap("\r\n".toByteArray()))
                socket.write(bb)
            } catch (e: Exception) {
                Timber.w(e, "Failed writing MJPEG frame, closing client")
                mJpegSockets.remove(socket)
                try {
                    socket.end()
                } catch (_: Exception) {
                }
            }
        }
    }

    private fun startMJPEG() {
        Timber.d("startMJPEG")
        Handler(Looper.getMainLooper()).post {
            cameraReader?.let { reader ->
                if (!jpegObserverAttached) {
                    jpegObserverAttached = true
                    reader.getJpeg().observe(this, Observer { jpeg ->
                        if (jpeg != null && jpeg.isNotEmpty()) {
                            latestJpegFrame = jpeg.copyOf()
                            for (s in mJpegSockets) {
                                if (s.isOpen) {
                                    writeMjpegFrame(s, jpeg)
                                } else {
                                    mJpegSockets.remove(s)
                                }
                            }
                        }
                    })
                }
            }
        }
    }

    // Attempt to restart camera and any optional camera options such as motion and streaming
    private fun restartCamera() {
        configuration.cameraEnabled = true
        configureCamera()
        startHttp()
        publishDiscovery()
        publishApplicationState(force = true)
    }

    // Attempt to stop camera and any optional camera options such as motion and streaming
    private fun stopCamera() {
        Timber.d("stopCamera")
        configuration.cameraEnabled = false
        stopMJPEG()
        cameraReader?.stopCamera()
        publishDiscovery()
        publishApplicationState(force = true)
    }

    private fun stopMJPEG() {
        Timber.d("stopMJPEG Called")
        for (s in mJpegSockets) {
            try {
                s.server.post {
                    try {
                        s.end()
                    } catch (_: Exception) {
                    }
                }
            } catch (_: Exception) {
            }
        }
        mJpegSockets.clear()
        cameraReader?.mjpegStreamingActive = false
        latestJpegFrame = null
        httpServer?.removeAction("GET", "/camera/stream")
        httpServer?.removeAction("GET", "/camera/snapshot")
    }

    private fun startMJPEG(response: AsyncHttpServerResponse) {
        Timber.d("startMJPEG client request")
        // Prune any closed/stale sockets BEFORE checking the limit
        for (s in mJpegSockets) {
            if (!s.isOpen) {
                mJpegSockets.remove(s)
            }
        }
        val maxStreams = configuration.httpMJPEGMaxStreams.coerceAtLeast(1)
        // If at limit, evict the oldest stream so a reconnecting browser/HA is never stuck on "Max streams exceeded"
        while (mJpegSockets.size >= maxStreams) {
            val oldest = mJpegSockets.firstOrNull() ?: break
            mJpegSockets.remove(oldest)
            try {
                oldest.end()
            } catch (_: Exception) {
            }
        }

        Timber.i("Starting new MJPEG stream (active=${mJpegSockets.size + 1}/$maxStreams)")
        addCorsHeaders(response)
        response.headers.set("Cache-Control", "no-cache, no-store, must-revalidate")
        response.headers.set("Connection", "close")
        response.headers.set("Pragma", "no-cache")
        response.setContentType("multipart/x-mixed-replace; boundary=jpgboundary")
        response.code(200)
        response.writeHead()
        response.setClosedCallback {
            mJpegSockets.remove(response)
            if (mJpegSockets.isEmpty()) {
                cameraReader?.mjpegStreamingActive = false
            }
            Timber.i("MJPEG client closed (remaining=${mJpegSockets.size})")
        }
        cameraReader?.mjpegStreamingActive = true
        mJpegSockets.add(response)

        // Immediately push the latest cached frame so browser/HA renders instantly
        latestJpegFrame?.let { frame ->
            writeMjpegFrame(response, frame)
        }
    }

    private fun processCommand(commandJson: JSONObject): Boolean {
        Timber.d("processCommand $commandJson")
        try {
            if (commandJson.has(COMMAND_CAMERA)) {
                val enableCamera = commandJson.getBoolean(COMMAND_CAMERA)
                if (!enableCamera) {
                    stopCamera()
                } else {
                    restartCamera()
                }
            }
            if (commandJson.has(COMMAND_LAUNCH_URL)) {
                val newLaunchUrl = commandJson.getString(COMMAND_LAUNCH_URL).trim()
                if (newLaunchUrl.isNotEmpty()) {
                    configuration.appLaunchUrl = newLaunchUrl
                    appLaunchUrl = newLaunchUrl
                    browseUrl(newLaunchUrl)
                }
            }
            if (commandJson.has(COMMAND_DASHBOARD)) {
                val target = commandJson.get(COMMAND_DASHBOARD)
                val presets = configuration.getDashboardPresets()
                val resolvedUrl: String? = when (target) {
                    is Int -> presets.getOrNull(target)?.second
                    else -> {
                        val name = target.toString().trim()
                        if (name.equals("Home", ignoreCase = true)) {
                            configuration.appLaunchUrl
                        } else {
                            presets.firstOrNull { it.first.equals(name, ignoreCase = true) }?.second
                        }
                    }
                }
                if (!resolvedUrl.isNullOrEmpty()) {
                    appLaunchUrl = resolvedUrl
                    browseUrl(resolvedUrl)
                }
            }
            if (commandJson.has(COMMAND_URL)) {
                val newUrl = commandJson.getString(COMMAND_URL).trim()
                if (newUrl.isNotEmpty()) {
                    appLaunchUrl = newUrl
                    browseUrl(newUrl)
                }
            }
            if (commandJson.has(COMMAND_RELAUNCH)) {
                if (commandJson.getBoolean(COMMAND_RELAUNCH)) {
                    appLaunchUrl = configuration.appLaunchUrl
                    browseUrl(configuration.appLaunchUrl)
                }
            }
            if (commandJson.has(COMMAND_WAKE)) {
                if (commandJson.getBoolean(COMMAND_WAKE)) {
                    val fallback = configuration.inactivityTime / 1000
                    val wakeTime = commandJson.optLong(COMMAND_WAKETIME, fallback) * 1000
                    if (wakeTime > 0) {
                        wakeScreenOn(wakeTime)
                    } else {
                        wakeScreen()
                    }
                } else {
                    wakeScreenOff()
                }
            }
            if (commandJson.has(COMMAND_SCREENSAVER)) {
                setScreensaver(commandJson.getBoolean(COMMAND_SCREENSAVER))
            }
            if (commandJson.has(COMMAND_BRIGHTNESS)) {
                val brightness = commandJson.getInt(COMMAND_BRIGHTNESS)
                changeScreenBrightness(brightness)
            }
            if (commandJson.has(COMMAND_RELOAD)) {
                if (commandJson.getBoolean(COMMAND_RELOAD)) {
                    reloadPage()
                }
            }
            if (commandJson.has(COMMAND_CLEAR_CACHE)) {
                if (commandJson.getBoolean(COMMAND_CLEAR_CACHE)) {
                    clearBrowserCache()
                }
            }
            if (commandJson.has(COMMAND_EVAL)) {
                evalJavascript(commandJson.getString(COMMAND_EVAL))
            }
            if (commandJson.has(COMMAND_AUDIO)) {
                playAudio(commandJson.getString(COMMAND_AUDIO))
            }
            if (commandJson.has(COMMAND_SPEAK)) {
                val msg = commandJson.getString(COMMAND_SPEAK).trim()
                if (msg.isNotEmpty()) {
                    speakMessage(msg)
                }
            }
            if (commandJson.has(COMMAND_ALERT)) {
                val msg = commandJson.getString(COMMAND_ALERT).trim()
                if (msg.isNotEmpty()) {
                    sendAlertMessage(msg)
                }
            }
            if (commandJson.has(COMMAND_CLEAR_ALERT)) {
                if (commandJson.getBoolean(COMMAND_CLEAR_ALERT)) {
                    clearAlertMessage()
                }
            }
            if (commandJson.has(COMMAND_NOTIFY)) {
                val raw = commandJson.get(COMMAND_NOTIFY)
                when (raw) {
                    is JSONObject -> triggerPopupNotification(raw)
                    else -> {
                        val text = raw.toString().trim()
                        if (text.isNotEmpty()) {
                            triggerPopupNotification(JSONObject().apply {
                                put("title", "Notifica")
                                put("message", text)
                            })
                        }
                    }
                }
            }
            if (commandJson.has(COMMAND_CLEAR_NOTIFY)) {
                val raw = commandJson.get(COMMAND_CLEAR_NOTIFY)
                when (raw) {
                    is Boolean -> if (raw) clearPopupNotifications(null)
                    is String -> clearPopupNotifications(raw.trim().ifEmpty { null })
                    else -> clearPopupNotifications(null)
                }
            }
            if (commandJson.has(COMMAND_TOAST)) {
                val msg = commandJson.getString(COMMAND_TOAST).trim()
                if (msg.isNotEmpty()) {
                    sendToastMessage(msg)
                }
            }
            if (commandJson.has(COMMAND_SETTINGS)) {
                if (commandJson.optBoolean(COMMAND_SETTINGS, true)) {
                    openSettings()
                }
            }
            if (commandJson.has(COMMAND_VOLUME)) {
                setVolume(commandJson.getInt(COMMAND_VOLUME))
            }
            if (commandJson.has(COMMAND_FULLSCREEN)) {
                setFullscreen(commandJson.getBoolean(COMMAND_FULLSCREEN))
            }
            if (commandJson.has(COMMAND_DARK_THEME)) {
                setDarkTheme(commandJson.getBoolean(COMMAND_DARK_THEME))
            }
            if (commandJson.has(COMMAND_PREVENT_SLEEP)) {
                setPreventSleep(commandJson.getBoolean(COMMAND_PREVENT_SLEEP))
            }
            if (commandJson.has(COMMAND_ZOOM)) {
                val rawZoom = commandJson.getDouble(COMMAND_ZOOM).toFloat()
                val normalized = if (rawZoom > 10f) rawZoom / 100f else rawZoom
                setZoom(normalized.coerceIn(0.5f, 3.0f))
            }
            if (commandJson.has(COMMAND_GO_BACK)) {
                if (commandJson.getBoolean(COMMAND_GO_BACK)) {
                    goBack()
                }
            }
            if (commandJson.has(COMMAND_GO_FORWARD)) {
                if (commandJson.getBoolean(COMMAND_GO_FORWARD)) {
                    goForward()
                }
            }
            if (commandJson.has(COMMAND_LAUNCH_APP)) {
                val pkg = commandJson.getString(COMMAND_LAUNCH_APP).trim()
                if (pkg.isNotEmpty()) {
                    launchExternalApp(pkg)
                }
            }
            if (commandJson.has(COMMAND_REBOOT)) {
                if (commandJson.optBoolean(COMMAND_REBOOT, false)) {
                    deviceOwnerManager.rebootDevice()
                }
            }
            if (commandJson.has(COMMAND_LOCK_SCREEN)) {
                if (commandJson.optBoolean(COMMAND_LOCK_SCREEN, false)) {
                    deviceOwnerManager.lockScreen()
                }
            }
            if (commandJson.has(COMMAND_RESTART_APP)) {
                if (commandJson.optBoolean(COMMAND_RESTART_APP, false)) {
                    deviceOwnerManager.restartApp()
                }
            }
            if (commandJson.has(COMMAND_OTA_URL)) {
                val otaUrl = commandJson.getString(COMMAND_OTA_URL).trim()
                if (otaUrl.isNotEmpty()) {
                    deviceOwnerManager.installApkFromUrl(otaUrl)
                }
            }
            publishApplicationState(force = true)
        } catch (ex: JSONException) {
            Timber.e("Invalid JSON passed as a command: " + commandJson.toString())
            return false
        }

        return true
    }

    private fun processCommand(command: String): Boolean {
        Timber.d("processCommand Called -> $command")
        return try {
            processCommand(JSONObject(command))
        } catch (ex: JSONException) {
            Timber.e("Invalid JSON passed as a command: $command")
            false
        }
    }

    private fun browseUrl(url: String) {
        Timber.d("browseUrl")
        val intent = Intent(BROADCAST_ACTION_LOAD_URL)
        intent.putExtra(BROADCAST_ACTION_LOAD_URL, url)
        val bm = LocalBroadcastManager.getInstance(applicationContext)
        bm.sendBroadcast(intent)
    }

    private fun playAudio(audioUrl: String) {
        if (audioPlayerBusy) {
            Timber.d("audioPlayer: Cancelling all previous buffers because new audio was requested")
            audioPlayer?.reset()
        } else if (audioPlayer?.isPlaying == true) {
            Timber.d("audioPlayer: Stopping all media playback because new audio was requested")
            audioPlayer?.stop()
            audioPlayer?.reset()
        }
        audioPlayerBusy = true
        try {
            audioPlayer!!.setDataSource(audioUrl)
        } catch (e: IOException) {
            Timber.e("audioPlayer: An error occurred while preparing audio (" + e.message + ")")
            audioPlayerBusy = false
            audioPlayer?.reset()
            return
        }
        audioPlayer?.prepareAsync()
    }

    private fun setVolume(percent: Int) {
        val clamped = percent.coerceIn(0, 100)
        val volFloat = clamped / 100f
        audioPlayer?.setVolume(volFloat, volFloat)
        try {
            val audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val max = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            val target = Math.round((clamped / 100f) * max)
            audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
        } catch (e: Exception) {
            Timber.w(e, "Failed to update system media volume")
        }
    }

    private fun setScreensaver(enable: Boolean) {
        screensaverActive = enable
        val action = if (enable) BROADCAST_ACTION_SCREENSAVER_ON else BROADCAST_ACTION_SCREENSAVER_OFF
        LocalBroadcastManager.getInstance(applicationContext).sendBroadcast(Intent(action))
    }

    private fun setFullscreen(enable: Boolean) {
        configuration.fullScreen = enable
        val intent = Intent(BROADCAST_ACTION_FULLSCREEN).apply {
            putExtra(BROADCAST_ACTION_FULLSCREEN, enable)
        }
        LocalBroadcastManager.getInstance(applicationContext).sendBroadcast(intent)
    }

    private fun setDarkTheme(enable: Boolean) {
        configuration.useDarkTheme = enable
        val intent = Intent(BROADCAST_ACTION_DARK_THEME).apply {
            putExtra(BROADCAST_ACTION_DARK_THEME, enable)
        }
        LocalBroadcastManager.getInstance(applicationContext).sendBroadcast(intent)
    }

    private fun setPreventSleep(enable: Boolean) {
        configuration.appPreventSleep = enable
        val intent = Intent(BROADCAST_ACTION_PREVENT_SLEEP).apply {
            putExtra(BROADCAST_ACTION_PREVENT_SLEEP, enable)
        }
        LocalBroadcastManager.getInstance(applicationContext).sendBroadcast(intent)
    }

    private fun setZoom(zoom: Float) {
        configuration.testZoomLevel = zoom
        val intent = Intent(BROADCAST_ACTION_ZOOM).apply {
            putExtra(BROADCAST_ACTION_ZOOM, zoom)
        }
        LocalBroadcastManager.getInstance(applicationContext).sendBroadcast(intent)
    }

    private fun goBack() {
        LocalBroadcastManager.getInstance(applicationContext).sendBroadcast(Intent(BROADCAST_ACTION_GO_BACK))
    }

    private fun goForward() {
        LocalBroadcastManager.getInstance(applicationContext).sendBroadcast(Intent(BROADCAST_ACTION_GO_FORWARD))
    }

    private fun launchExternalApp(packageName: String) {
        try {
            val launchIntent = packageManager.getLaunchIntentForPackage(packageName)
            if (launchIntent != null) {
                launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                startActivity(launchIntent)
            } else {
                Timber.w("Package not found: $packageName")
                sendToastMessage("App not found: $packageName")
            }
        } catch (e: Exception) {
            Timber.e(e, "Failed to launch external app: $packageName")
        }
    }

    // TODO we need to url decode incoming strings to support other languages
    private fun speakMessage(message: String) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            textToSpeechModule?.speakText(message)
        } else {
            sendAlertMessage("Text to Speech is not supported on this device's version of Android")
        }
    }

    // TODO temporarily wake screen
    @SuppressLint("WakelockTimeout")
    private fun turnScreenOnNow(durationMs: Long) {
        val lockDuration = durationMs.coerceAtLeast(3000L)
        try {
            partialWakeLock?.let { wl ->
                // Always release before re-acquiring so ACQUIRE_CAUSES_WAKEUP fires even if previously held
                if (wl.isHeld) {
                    wl.release()
                }
                wl.acquire(lockDuration)
            }
        } catch (e: Exception) {
            Timber.w(e, "Failed to acquire screen wake lock")
        }
        // On Android 10+/HyperOS, bringing the Activity (with setTurnScreenOn/setShowWhenLocked)
        // to the front guarantees physical display wake even when OEM power management ignores wake locks.
        // Debounce to prevent repeated startActivity calls from 25fps motion/face callbacks causing FocusEvent ANRs.
        val now = System.currentTimeMillis()
        if (!isScreenOn && (now - lastWakeAttemptMs) > 2000L) {
            lastWakeAttemptMs = now
            try {
                val wakeIntent = Intent(
                    applicationContext,
                    xyz.wallpanel.app.ui.activities.BrowserActivityNative::class.java
                ).apply {
                    addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or
                            Intent.FLAG_ACTIVITY_SINGLE_TOP or
                            Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
                    )
                    putExtra("wake_trigger", true)
                }
                startActivity(wakeIntent)
            } catch (e: Exception) {
                Timber.w(e, "Failed to launch BrowserActivityNative for screen wake")
            }
        }
    }

    private fun wakeScreen() {
        turnScreenOnNow(10_000L)
        val intent = Intent(BROADCAST_SCREEN_WAKE)
        val bm = LocalBroadcastManager.getInstance(applicationContext)
        bm.sendBroadcast(intent)
    }

    @SuppressLint("WakelockTimeout")
    private fun wakeScreenOn(wakeTime: Long) {
        wakeActive = true
        turnScreenOnNow(wakeTime)
        wakeScreenHandler.removeCallbacks(clearWakeScreenRunnable)
        wakeScreenHandler.postDelayed(clearWakeScreenRunnable, wakeTime)
        sendWakeScreenOn()
    }

    private val clearWakeScreenRunnable = Runnable {
        wakeScreenOff()
        publishApplicationState(force = true)
    }

    private fun wakeScreenOff() {
        wakeActive = false
        wakeScreenHandler.removeCallbacks(clearWakeScreenRunnable)
        if (partialWakeLock != null && partialWakeLock!!.isHeld) {
            partialWakeLock!!.release()
        }
        sendWakeScreenOff()
    }

    private fun changeScreenBrightness(brightness: Int) {
        val clamped = brightness.coerceIn(1, 255)
        configuration.screenBrightness = clamped
        screenUtils.updateScreenBrightness(clamped)
        val intent = Intent(BROADCAST_ACTION_BRIGHTNESS_WINDOW).apply {
            putExtra(BROADCAST_ACTION_BRIGHTNESS_WINDOW, clamped)
        }
        LocalBroadcastManager.getInstance(applicationContext).sendBroadcast(intent)
        sendScreenBrightnessChange()
    }

    private fun evalJavascript(js: String) {
        val intent = Intent(BROADCAST_ACTION_JS_EXEC)
        intent.putExtra(BROADCAST_ACTION_JS_EXEC, js)
        val bm = LocalBroadcastManager.getInstance(applicationContext)
        bm.sendBroadcast(intent)
    }

    private fun reloadPage() {
        val intent = Intent(BROADCAST_ACTION_RELOAD_PAGE)
        val bm = LocalBroadcastManager.getInstance(applicationContext)
        bm.sendBroadcast(intent)
    }

    private fun openSettings() {
        val intent = Intent(BROADCAST_ACTION_OPEN_SETTINGS)
        val bm = LocalBroadcastManager.getInstance(applicationContext)
        bm.sendBroadcast(intent)
    }

    private fun clearBrowserCache() {
        val intent = Intent(BROADCAST_ACTION_CLEAR_BROWSER_CACHE)
        val bm = LocalBroadcastManager.getInstance(applicationContext)
        bm.sendBroadcast(intent)
    }

    private fun triggerPopupNotification(notifyJson: JSONObject) {
        val wake = notifyJson.optBoolean("wake", true)
        if (wake) {
            configurePowerOptions()
            wakeScreen()
        }
        if (notifyJson.has("speak")) {
            val speakVal = notifyJson.get("speak")
            val textToSpeak = when (speakVal) {
                is Boolean -> if (speakVal) {
                    val t = notifyJson.optString("title", "").trim()
                    val m = notifyJson.optString("message", "").trim()
                    listOf(t, m).filter { it.isNotEmpty() }.joinToString(". ")
                } else ""
                else -> speakVal.toString().trim()
            }
            if (textToSpeak.isNotEmpty()) {
                speakMessage(textToSpeak)
            }
        }
        val intent = Intent(BROADCAST_ACTION_NOTIFY).apply {
            putExtra(BROADCAST_ACTION_NOTIFY, notifyJson.toString())
            putExtra(BROADCAST_ACTION_NOTIFY_WAKE, wake)
        }
        LocalBroadcastManager.getInstance(applicationContext).sendBroadcast(intent)
    }

    private fun clearPopupNotifications(id: String?) {
        val intent = Intent(BROADCAST_ACTION_CLEAR_NOTIFY).apply {
            if (!id.isNullOrBlank()) {
                putExtra(BROADCAST_ACTION_CLEAR_NOTIFY, id)
            }
        }
        LocalBroadcastManager.getInstance(applicationContext).sendBroadcast(intent)
    }

    private fun publishMotionDetected() {
        val delay = (configuration.motionResetTime * 1000).toLong()
        if (!motionDetected) {
            val data = JSONObject()
            try {
                data.put(VALUE, true)
            } catch (ex: JSONException) {
                ex.printStackTrace()
            }
            motionDetected = true
            publishCommand(COMMAND_SENSOR_MOTION, data)
            motionClearHandler.postDelayed({ clearMotionDetected() }, delay)
        }
    }

    private fun publishApplicationState(delay: Int = 300, force: Boolean = false) {
        if (force || !appStatePublished) {
            appStatePublished = true
            publishMessage("${configuration.mqttBaseTopic}${COMMAND_STATE}", state.toString(), true)
            appStateClearHandler.removeCallbacksAndMessages(null)
            appStateClearHandler.postDelayed({ clearPublishApplicationState() }, delay.toLong())
        }
    }

    private fun clearPublishApplicationState() {
        appStatePublished = false
    }

    private fun publishFaceDetected() {
        if (!faceDetected) {
            val data = JSONObject()
            try {
                data.put(MqttUtils.VALUE, true)
            } catch (ex: JSONException) {
                ex.printStackTrace()
            }
            faceDetected = true
            publishCommand(COMMAND_SENSOR_FACE, data)

        }
        faceClearHandler.removeCallbacksAndMessages(null)
        faceClearHandler.postDelayed({ clearFaceDetected() }, 3000)
    }

    private fun getDeviceDiscoveryDef(): JSONObject {
        val deviceJson = JSONObject()
        deviceJson.put("identifiers", listOf("wallpanel_${configuration.mqttClientId}"))
        deviceJson.put("name", configuration.mqttDiscoveryDeviceName)
        deviceJson.put("manufacturer", Build.MANUFACTURER.toLowerCase().capitalize())
        deviceJson.put("model", Build.MODEL)
        return deviceJson
    }

    private fun getSensorDiscoveryDef(displayName: String, stateTopic: String, deviceClass: String?, unit: String?, sensorId: String): JSONObject {
        val discoveryDef = JSONObject()
        if (configuration.mqttLegacyDiscoveryEntities) {
            discoveryDef.put("name", "${configuration.mqttDiscoveryDeviceName} ${displayName}")
        } else {
            discoveryDef.put("name", displayName)
        }
        val originDef = JSONObject()
        var version = ""
        try {
            val pInfo: PackageInfo =
                applicationContext.packageManager.getPackageInfo(applicationContext.packageName, 0)
            version = pInfo.versionName.orEmpty()
        } catch (e: PackageManager.NameNotFoundException) {
            e.printStackTrace()
        }
        originDef.put("name", "WallPanel")
        originDef.put("sw", version)
        originDef.put("url", "https://wallpanel.xyz")
        discoveryDef.put("origin", originDef)
        discoveryDef.put("state_topic", "${configuration.mqttBaseTopic}${stateTopic}")
        if (unit != null) {
            discoveryDef.put("unit_of_measurement", unit)
        }
        discoveryDef.put("value_template", "{{ value_json.value | float }}")
        if (deviceClass != null) {
            discoveryDef.put("device_class", deviceClass)
        }
        discoveryDef.put("unique_id", "wallpanel_${configuration.mqttClientId}_${sensorId}")
        discoveryDef.put("device", getDeviceDiscoveryDef())
        discoveryDef.put("availability_topic", "${configuration.mqttBaseTopic}connection")

        return discoveryDef
    }

    private fun getBinarySensorDiscoveryDef(displayName: String, stateTopic: String, fieldName: String, deviceClass: String, sensorId: String): JSONObject {
        val discoveryDef = JSONObject()
        if (configuration.mqttLegacyDiscoveryEntities) {
            discoveryDef.put("name", "${configuration.mqttDiscoveryDeviceName} ${displayName}")
        } else {
            discoveryDef.put("name", displayName)
        }
        val originDef = JSONObject()
        var version = ""
        try {
            val pInfo: PackageInfo =
                applicationContext.packageManager.getPackageInfo(applicationContext.packageName, 0)
            version = pInfo.versionName.orEmpty()
        } catch (e: PackageManager.NameNotFoundException) {
            e.printStackTrace()
        }
        originDef.put("name", "WallPanel")
        originDef.put("sw", version)
        originDef.put("url", "https://wallpanel.xyz")
        discoveryDef.put("origin", originDef)
        discoveryDef.put("state_topic", "${configuration.mqttBaseTopic}${stateTopic}")
        discoveryDef.put("payload_on", true)
        discoveryDef.put("payload_off", false)
        discoveryDef.put("value_template", "{{ value_json.${fieldName} }}")
        discoveryDef.put("device_class", deviceClass)
        discoveryDef.put("unique_id", "wallpanel_${configuration.mqttClientId}_${sensorId}")
        discoveryDef.put("device", getDeviceDiscoveryDef())
        discoveryDef.put("availability_topic", "${configuration.mqttBaseTopic}connection")

        return discoveryDef
    }

    private fun publishDiscovery() {
        if (configuration.sensorsEnabled) {
            val batteryDiscovery = getSensorDiscoveryDef(getString(R.string.mqtt_sensor_battery_level), "sensor/battery", "battery", "%", "battery")
            publishMessage("${configuration.mqttDiscoveryTopic}/sensor/${configuration.mqttClientId}/battery/config", batteryDiscovery.toString(), true)
            val usbPluggedDiscovery = getBinarySensorDiscoveryDef(getString(R.string.mqtt_sensor_usb_plugged), "sensor/battery", "usbPlugged", "power", "usbPlugged")
            publishMessage("${configuration.mqttDiscoveryTopic}/binary_sensor/${configuration.mqttClientId}/usbPlugged/config", usbPluggedDiscovery.toString(), true)
            val acPluggedDiscovery = getBinarySensorDiscoveryDef(getString(R.string.mqtt_sensor_ac_plugged), "sensor/battery", "acPlugged", "power", "acPlugged")
            publishMessage("${configuration.mqttDiscoveryTopic}/binary_sensor/${configuration.mqttClientId}/acPlugged/config", acPluggedDiscovery.toString(), true)
            val chargeDiscovery = getBinarySensorDiscoveryDef(getString(R.string.mqtt_sensor_charging), "sensor/battery", "charging", "battery_charging", "charging")
            publishMessage("${configuration.mqttDiscoveryTopic}/binary_sensor/${configuration.mqttClientId}/charging/config", chargeDiscovery.toString(), true)
            val sensors = sensorReader.getSensors()
            for (sensor in sensors) {
                if (sensor.sensorType != null) {
                    val sensorDiscoveryDef = getSensorDiscoveryDef(sensor.displayName!!, "sensor/${sensor.sensorType!!}", sensor.deviceClass, sensor.unit, sensor.sensorType!!)
                    publishMessage("${configuration.mqttDiscoveryTopic}/sensor/${configuration.mqttClientId}/${sensor.sensorType!!}/config", sensorDiscoveryDef.toString(), true)
                }
            }

        } else {
            publishMessage("${configuration.mqttDiscoveryTopic}/sensor/${configuration.mqttClientId}/battery/config", "", false)
            publishMessage("${configuration.mqttDiscoveryTopic}/binary_sensor/${configuration.mqttClientId}/usbPlugged/config", "", false)
            publishMessage("${configuration.mqttDiscoveryTopic}/binary_sensor/${configuration.mqttClientId}/acPlugged/config", "", false)
            publishMessage("${configuration.mqttDiscoveryTopic}/binary_sensor/${configuration.mqttClientId}/charging/config", "", false)
            val sensors = sensorReader.getSensors()
            for (sensor in sensors) {
                if (sensor.sensorType != null) {
                    publishMessage("${configuration.mqttDiscoveryTopic}/sensor/${configuration.mqttClientId}/${sensor.sensorType!!}/config", "", false)
                }
            }
        }

        if (configuration.cameraFaceEnabled && configuration.cameraEnabled) {
            val faceDiscovery = getBinarySensorDiscoveryDef(getString(R.string.mqtt_sensor_face_detected), COMMAND_SENSOR_FACE, "value", "occupancy", "face")
            publishMessage("${configuration.mqttDiscoveryTopic}/binary_sensor/${configuration.mqttClientId}/face/config", faceDiscovery.toString(), true)
        } else {
            publishMessage("${configuration.mqttDiscoveryTopic}/binary_sensor/${configuration.mqttClientId}/face/config", "", false)
        }

        if (configuration.cameraMotionEnabled && configuration.cameraEnabled) {
            val motionDiscovery = getBinarySensorDiscoveryDef(getString(R.string.mqtt_sensor_motion_detected), COMMAND_SENSOR_MOTION, "value", "motion", "motion")
            publishMessage("${configuration.mqttDiscoveryTopic}/binary_sensor/${configuration.mqttClientId}/motion/config", motionDiscovery.toString(), true)
        } else {
            publishMessage("${configuration.mqttDiscoveryTopic}/binary_sensor/${configuration.mqttClientId}/motion/config", "", false)
        }

        if (configuration.cameraQRCodeEnabled && configuration.cameraEnabled) {
            val qrDiscovery = JSONObject()
            qrDiscovery.put("topic", "${configuration.mqttBaseTopic}${COMMAND_SENSOR_QR_CODE}")
            qrDiscovery.put("value_template", "{{ value_json.value }}")
            qrDiscovery.put("device", getDeviceDiscoveryDef())
            publishMessage("${configuration.mqttDiscoveryTopic}/tag/${configuration.mqttClientId}/qr/config", qrDiscovery.toString(), true)
        } else {
            publishMessage("${configuration.mqttDiscoveryTopic}/tag/${configuration.mqttClientId}/qr/config", "", false)
        }

        publishRemoteControlDiscovery()
    }

    private fun buildBaseDiscoveryDef(displayName: String, objectId: String): JSONObject {
        val discoveryDef = JSONObject()
        if (configuration.mqttLegacyDiscoveryEntities) {
            discoveryDef.put("name", "${configuration.mqttDiscoveryDeviceName} $displayName")
        } else {
            discoveryDef.put("name", displayName)
        }
        val originDef = JSONObject().apply {
            put("name", "WallPanel")
            put("sw", getAppVersionName())
            put("url", "https://wallpanel.xyz")
        }
        discoveryDef.put("origin", originDef)
        discoveryDef.put("unique_id", "wallpanel_${configuration.mqttClientId}_$objectId")
        discoveryDef.put("device", getDeviceDiscoveryDef())
        discoveryDef.put("availability_topic", "${configuration.mqttBaseTopic}connection")
        return discoveryDef
    }

    private fun publishRemoteControlDiscovery() {
        val discPrefix = configuration.mqttDiscoveryTopic
        val clientId = configuration.mqttClientId
        val stateTopic = "${configuration.mqttBaseTopic}${COMMAND_STATE}"
        val cmdTopic = "${configuration.mqttBaseTopic}${MqttUtils.TOPIC_COMMAND}"

        // State diagnostic sensors
        val screenOnDef = buildBaseDiscoveryDef("Screen On", "screen_on").apply {
            put("state_topic", stateTopic)
            put("value_template", "{{ value_json.screenOn }}")
            put("payload_on", true)
            put("payload_off", false)
            put("device_class", "power")
            put("icon", "mdi:tablet-dashboard")
        }
        publishMessage("$discPrefix/binary_sensor/$clientId/screen_on/config", screenOnDef.toString(), true)

        val currentUrlSensor = buildBaseDiscoveryDef("Current URL", "current_url").apply {
            put("state_topic", stateTopic)
            put("value_template", "{{ value_json.currentUrl | truncate(250, true) }}")
            put("icon", "mdi:web")
        }
        publishMessage("$discPrefix/sensor/$clientId/current_url/config", currentUrlSensor.toString(), true)

        val ipSensor = buildBaseDiscoveryDef("IP Address", "ip_address").apply {
            put("state_topic", stateTopic)
            put("value_template", "{{ value_json.ipAddress }}")
            put("entity_category", "diagnostic")
            put("icon", "mdi:ip-network")
        }
        publishMessage("$discPrefix/sensor/$clientId/ip_address/config", ipSensor.toString(), true)

        val rssiSensor = buildBaseDiscoveryDef("Wi-Fi Signal", "wifi_rssi").apply {
            put("state_topic", stateTopic)
            put("value_template", "{{ value_json.wifiRssi }}")
            put("unit_of_measurement", "dBm")
            put("device_class", "signal_strength")
            put("entity_category", "diagnostic")
        }
        publishMessage("$discPrefix/sensor/$clientId/wifi_rssi/config", rssiSensor.toString(), true)

        val activeNotifySensor = buildBaseDiscoveryDef("Active Notifications", "active_notifications").apply {
            put("state_topic", stateTopic)
            put("value_template", "{{ value_json.activeNotifications | default(0) }}")
            put("icon", "mdi:bell-badge")
        }
        publishMessage("$discPrefix/sensor/$clientId/active_notifications/config", activeNotifySensor.toString(), true)

        val deviceOwnerSensor = buildBaseDiscoveryDef("Device Owner", "device_owner").apply {
            put("state_topic", stateTopic)
            put("value_template", "{{ value_json.deviceOwner | default(false) }}")
            put("payload_on", true)
            put("payload_off", false)
            put("entity_category", "diagnostic")
            put("icon", "mdi:shield-lock")
        }
        publishMessage("$discPrefix/binary_sensor/$clientId/device_owner/config", deviceOwnerSensor.toString(), true)

        // Text entities (URL, Launch URL, TTS Speak, Alert)
        val urlText = buildBaseDiscoveryDef("Browse URL", "browse_url").apply {
            put("state_topic", stateTopic)
            put("value_template", "{{ value_json.currentUrl }}")
            put("command_topic", cmdTopic)
            put("command_template", "{\"url\": {{ value | tojson }}}")
            put("icon", "mdi:link-variant")
        }
        publishMessage("$discPrefix/text/$clientId/browse_url/config", urlText.toString(), true)

        val launchUrlText = buildBaseDiscoveryDef("Home Launch URL", "launch_url").apply {
            put("state_topic", stateTopic)
            put("value_template", "{{ value_json.launchUrl }}")
            put("command_topic", cmdTopic)
            put("command_template", "{\"launchUrl\": {{ value | tojson }}}")
            put("entity_category", "config")
            put("icon", "mdi:home-edit")
        }
        publishMessage("$discPrefix/text/$clientId/launch_url/config", launchUrlText.toString(), true)

        val speakText = buildBaseDiscoveryDef("Speak (TTS)", "speak_tts").apply {
            put("command_topic", cmdTopic)
            put("command_template", "{\"speak\": {{ value | tojson }}}")
            put("icon", "mdi:account-voice")
        }
        publishMessage("$discPrefix/text/$clientId/speak_tts/config", speakText.toString(), true)

        val alertText = buildBaseDiscoveryDef("Alert Popup", "alert_popup").apply {
            put("command_topic", cmdTopic)
            put("command_template", "{\"alert\": {{ value | tojson }}}")
            put("icon", "mdi:message-alert")
        }
        publishMessage("$discPrefix/text/$clientId/alert_popup/config", alertText.toString(), true)

        // Select entity for saved Dashboard Presets
        val optionSet = LinkedHashSet<String>()
        optionSet.add("Home")
        for ((name, _) in configuration.getDashboardPresets()) {
            optionSet.add(name)
        }
        optionSet.add("Custom")
        val options = JSONArray().apply {
            for (opt in optionSet) put(opt)
        }
        val dashboardSelect = buildBaseDiscoveryDef("Dashboard Preset", "dashboard_preset").apply {
            put("state_topic", stateTopic)
            put("value_template", "{{ value_json.dashboard }}")
            put("command_topic", cmdTopic)
            put("command_template", "{\"dashboard\": {{ value | tojson }}}")
            put("options", options)
            put("icon", "mdi:view-dashboard-outline")
        }
        publishMessage("$discPrefix/select/$clientId/dashboard_preset/config", dashboardSelect.toString(), true)

        // Number controls (Brightness, Volume, Zoom)
        val brightnessNum = buildBaseDiscoveryDef("Screen Brightness", "brightness_control").apply {
            put("state_topic", stateTopic)
            put("value_template", "{{ value_json.brightness }}")
            put("command_topic", cmdTopic)
            put("command_template", "{\"brightness\": {{ value | int }}}")
            put("min", 1)
            put("max", 255)
            put("step", 1)
            put("mode", "slider")
            put("icon", "mdi:brightness-6")
        }
        publishMessage("$discPrefix/number/$clientId/brightness_control/config", brightnessNum.toString(), true)

        val volumeNum = buildBaseDiscoveryDef("Media Volume", "volume_control").apply {
            put("state_topic", stateTopic)
            put("value_template", "{{ value_json.volume }}")
            put("command_topic", cmdTopic)
            put("command_template", "{\"volume\": {{ value | int }}}")
            put("min", 0)
            put("max", 100)
            put("step", 5)
            put("unit_of_measurement", "%")
            put("mode", "slider")
            put("icon", "mdi:volume-high")
        }
        publishMessage("$discPrefix/number/$clientId/volume_control/config", volumeNum.toString(), true)

        val zoomNum = buildBaseDiscoveryDef("Page Zoom", "zoom_control").apply {
            put("state_topic", stateTopic)
            put("value_template", "{{ value_json.zoom }}")
            put("command_topic", cmdTopic)
            put("command_template", "{\"zoom\": {{ value | int }}}")
            put("min", 50)
            put("max", 200)
            put("step", 10)
            put("unit_of_measurement", "%")
            put("mode", "slider")
            put("entity_category", "config")
            put("icon", "mdi:magnify")
        }
        publishMessage("$discPrefix/number/$clientId/zoom_control/config", zoomNum.toString(), true)

        // Switches (Wake, Screensaver, Camera, Fullscreen, Dark Theme, Prevent Sleep)
        fun publishSwitch(name: String, id: String, stateKey: String, cmdKey: String, icon: String, category: String? = null) {
            val def = buildBaseDiscoveryDef(name, id).apply {
                put("state_topic", stateTopic)
                put("value_template", "{{ 'ON' if value_json.$stateKey else 'OFF' }}")
                put("command_topic", cmdTopic)
                put("payload_on", "{\"$cmdKey\": true}")
                put("payload_off", "{\"$cmdKey\": false}")
                put("state_on", "ON")
                put("state_off", "OFF")
                put("icon", icon)
                if (category != null) put("entity_category", category)
            }
            publishMessage("$discPrefix/switch/$clientId/$id/config", def.toString(), true)
        }
        publishSwitch("Screen Wake", "wake_switch", "wake", "wake", "mdi:screen-rotation-lock")
        publishSwitch("Screensaver", "screensaver_switch", "screensaver", "screensaver", "mdi:weather-night")
        publishSwitch("Camera", "camera_switch", "camera", "camera", "mdi:camera")
        publishSwitch("Fullscreen", "fullscreen_switch", "fullscreen", "fullscreen", "mdi:fullscreen", "config")
        publishSwitch("Dark Theme", "dark_theme_switch", "darkTheme", "darkTheme", "mdi:theme-light-dark", "config")
        publishSwitch("Keep Screen On", "prevent_sleep_switch", "preventSleep", "preventSleep", "mdi:sleep-off", "config")

        // Buttons (Reload, Relaunch Home, Clear Cache, Wake Pulse, Clear Alert, Go Back, Settings)
        fun publishButton(name: String, id: String, payload: String, icon: String, category: String? = null) {
            val def = buildBaseDiscoveryDef(name, id).apply {
                put("command_topic", cmdTopic)
                put("payload_press", payload)
                put("icon", icon)
                if (category != null) put("entity_category", category)
            }
            publishMessage("$discPrefix/button/$clientId/$id/config", def.toString(), true)
        }
        publishButton("Reload Page", "reload_btn", "{\"reload\": true}", "mdi:refresh")
        publishButton("Relaunch Home", "relaunch_btn", "{\"relaunch\": true}", "mdi:home")
        publishButton("Clear Cache", "clear_cache_btn", "{\"clearCache\": true}", "mdi:broom", "config")
        publishButton("Wake Screen", "wake_btn", "{\"wake\": true}", "mdi:lightbulb-on")
        publishButton("Clear Alert", "clear_alert_btn", "{\"clearAlert\": true}", "mdi:close-box-outline")
        publishButton("Clear Notifications", "clear_notify_btn", "{\"clearNotify\": true}", "mdi:bell-off")
        publishButton("Go Back", "go_back_btn", "{\"goBack\": true}", "mdi:arrow-left")
        publishButton("Open Settings", "settings_btn", "{\"settings\": true}", "mdi:cog", "config")
        publishButton("Restart WallPanel", "restart_app_btn", "{\"restartApp\": true}", "mdi:application-cog", "config")
        publishButton("Lock Screen", "lock_screen_btn", "{\"lockScreen\": true}", "mdi:lock")
        val rebootBtn = buildBaseDiscoveryDef("Reboot Tablet", "reboot_tablet_btn").apply {
            put("command_topic", cmdTopic)
            put("payload_press", "{\"reboot\": true}")
            put("device_class", "restart")
            put("entity_category", "config")
            put("icon", "mdi:restart")
        }
        publishMessage("$discPrefix/button/$clientId/reboot_tablet_btn/config", rebootBtn.toString(), true)
    }

    private fun clearMotionDetected() {
        Timber.d("Clearing motion detected status")
        if (motionDetected) {
            motionDetected = false
            val data = JSONObject()
            try {
                data.put(VALUE, false)
            } catch (ex: JSONException) {
                ex.printStackTrace()
            }
            publishCommand(COMMAND_SENSOR_MOTION, data)
        }
    }

    private fun clearFaceDetected() {
        if (faceDetected) {
            Timber.d("Clearing face detected status")
            val data = JSONObject()
            try {
                data.put(VALUE, false)
            } catch (ex: JSONException) {
                ex.printStackTrace()
            }
            faceDetected = false
            publishCommand(MqttUtils.COMMAND_SENSOR_FACE, data)
        }
    }

    private fun publishQrCode(data: String) {
        if (!qrCodeRead) {
            Timber.d("publishQrCode")
            val jdata = JSONObject()
            try {
                jdata.put(VALUE, data)
            } catch (ex: JSONException) {
                ex.printStackTrace()
            }
            qrCodeRead = true
            sendToastMessage(getString(R.string.toast_qr_code_read))
            publishCommand(COMMAND_SENSOR_QR_CODE, jdata)
            qrCodeClearHandler.postDelayed({ clearQrCodeRead() }, 5000)
        }
    }

    private fun clearQrCodeRead() {
        if (qrCodeRead) {
            qrCodeRead = false
        }
    }

    private fun sendAlertMessage(message: String) {
        Timber.d("sendAlertMessage")
        val intent = Intent(BROADCAST_ALERT_MESSAGE)
        intent.putExtra(BROADCAST_ALERT_MESSAGE, message)
        val bm = LocalBroadcastManager.getInstance(applicationContext)
        bm.sendBroadcast(intent)
    }

    private fun clearAlertMessage() {
        Timber.d("clearAlertMessage")
        val intent = Intent(BROADCAST_CLEAR_ALERT_MESSAGE)
        val bm = LocalBroadcastManager.getInstance(applicationContext)
        bm.sendBroadcast(intent)
    }

    private fun sendWakeScreenOn() {
        Timber.d("sendWakeScreen")
        val intent = Intent(BROADCAST_SCREEN_WAKE_ON)
        val bm = LocalBroadcastManager.getInstance(applicationContext)
        bm.sendBroadcast(intent)
    }

    private fun sendWakeScreenOff() {
        Timber.d("sendWakeScreenOff")
        val intent = Intent(BROADCAST_SCREEN_WAKE_OFF)
        val bm = LocalBroadcastManager.getInstance(applicationContext)
        bm.sendBroadcast(intent)
    }

    private fun sendScreenBrightnessChange() {
        Timber.d("sendWakeScreen")
        val intent = Intent(BROADCAST_SCREEN_BRIGHTNESS_CHANGE)
        val bm = LocalBroadcastManager.getInstance(applicationContext)
        bm.sendBroadcast(intent)
    }

    private fun sendToastMessage(message: String) {
        Timber.d("sendToastMessage")
        val intent = Intent(BROADCAST_TOAST_MESSAGE)
        intent.putExtra(BROADCAST_TOAST_MESSAGE, message)
        val bm = LocalBroadcastManager.getInstance(applicationContext)
        bm.sendBroadcast(intent)
    }

    private fun sendServiceStarted() {
        Timber.d("clearAlertMessage")
        val intent = Intent(BROADCAST_SERVICE_STARTED)
        val bm = LocalBroadcastManager.getInstance(applicationContext)
        bm.sendBroadcast(intent)
    }

    private fun compareSemVer(a: String, b: String): Int {
        val partsA = a.substringBefore("-").split(".").map { it.toIntOrNull() ?: 0 }
        val partsB = b.substringBefore("-").split(".").map { it.toIntOrNull() ?: 0 }
        val maxLen = maxOf(partsA.size, partsB.size)
        for (i in 0 until maxLen) {
            val va = partsA.getOrElse(i) { 0 }
            val vb = partsB.getOrElse(i) { 0 }
            if (va != vb) return va.compareTo(vb)
        }
        return 0
    }

    private fun scheduleCameraRecovery(delayMs: Long) {
        val now = System.currentTimeMillis()
        if (now - lastCameraRecoveryAttemptMs < 5000L) return
        lastCameraRecoveryAttemptMs = now
        wakeScreenHandler.removeCallbacks(cameraRecoveryRunnable)
        wakeScreenHandler.postDelayed(cameraRecoveryRunnable, delayMs)
    }

    private val screenStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            Timber.i("System screen state changed: ${intent.action}")
            wakeScreenHandler.post {
                val active = when (intent.action) {
                    Intent.ACTION_SCREEN_OFF -> false
                    Intent.ACTION_SCREEN_ON, Intent.ACTION_USER_PRESENT -> true
                    else -> isScreenOn
                }
                cameraReader?.setScreenActive(active)
                if (!active) {
                    wakeScreenHandler.removeCallbacks(cameraRecoveryRunnable)
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && configuration.cameraEnabled) {
                        cameraNeedsRecovery = true
                        Timber.i("Stopping CameraX cleanly on SCREEN_OFF (Android 14+)")
                        cameraReader?.stopCamera()
                    }
                } else if (configuration.cameraEnabled && (cameraNeedsRecovery || cameraReader?.isFrameStale(5000L) == true)) {
                    cameraNeedsRecovery = false
                    scheduleCameraRecovery(700L)
                }
                publishApplicationState(force = true)
            }
        }
    }

    private val mBroadcastReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (BROADCAST_EVENT_URL_CHANGE == intent.action) {
                val newUrl = intent.getStringExtra(BROADCAST_EVENT_URL_CHANGE)
                if (!newUrl.isNullOrEmpty()) {
                    appLaunchUrl = newUrl
                    Timber.i("Url changed to $appLaunchUrl")
                    publishApplicationState(force = true)
                }
            } else if (BROADCAST_EVENT_SCREENSAVER_STATE == intent.action) {
                screensaverActive = intent.getBooleanExtra(BROADCAST_EVENT_SCREENSAVER_STATE, false)
                Timber.i("Screensaver active: $screensaverActive")
                publishApplicationState(force = true)
            } else if (BROADCAST_EVENT_NOTIFY_STATE == intent.action) {
                val raw = intent.getStringExtra(BROADCAST_EVENT_NOTIFY_STATE).orEmpty()
                activeNotificationsJson = try {
                    if (raw.isNotEmpty()) JSONArray(raw) else JSONArray()
                } catch (_: Exception) {
                    JSONArray()
                }
                publishApplicationState(force = true)
            } else if (BROADCAST_EVENT_NOTIFY_ACTION == intent.action) {
                val raw = intent.getStringExtra(BROADCAST_EVENT_NOTIFY_ACTION).orEmpty()
                if (raw.isNotEmpty()) {
                    publishMessage("${configuration.mqttBaseTopic}${MqttUtils.TOPIC_EVENT_NOTIFY}", raw, false)
                }
            } else if (BROADCAST_EVENT_SCREEN_TOUCH == intent.action) {
                Timber.i("Screen touched")
                screensaverActive = false
            }
        }
    }

    private val sensorCallback = object : SensorCallback {
        override fun publishSensorData(sensorName: String, sensorData: JSONObject) {
            publishApplicationState()
            publishCommand(COMMAND_SENSOR + sensorName, sensorData)
        }
    }

    private val cameraDetectorCallback = object : CameraCallback {
        override fun onDetectorError() {
            if (configuration.cameraFaceEnabled || configuration.cameraQRCodeEnabled) {
                sendToastMessage(getString(R.string.error_missing_vision_lib))
            }
        }

        override fun onCameraError() {
            cameraNeedsRecovery = true
            sendToastMessage(getString(R.string.toast_camera_source_error))
        }

        override fun onMotionDetected() {
            Timber.i("Motion detected")
            if (configuration.cameraMotionWake) {
                configurePowerOptions()
                wakeScreen()
            }
            publishMotionDetected()
        }

        override fun onTooDark() {
            // Timber.i("Too dark for motion detection")
        }

        override fun onFaceDetected() {
            Timber.i("Face detected")
            Timber.d("configuration.cameraMotionBright ${configuration.cameraMotionBright}")
            if (configuration.cameraFaceWake) {
                configurePowerOptions()
                wakeScreen() // temp turn on screen
            }
            publishFaceDetected()
        }

        override fun onQRCode(data: String) {
            Timber.i("QR Code Received: $data")
            publishQrCode(data)
        }
    }

    companion object {
        const val ONGOING_NOTIFICATION_ID = 1
        const val BROADCAST_EVENT_URL_CHANGE = "BROADCAST_EVENT_URL_CHANGE"
        const val BROADCAST_EVENT_SCREEN_TOUCH = "BROADCAST_EVENT_SCREEN_TOUCH"
        const val BROADCAST_EVENT_SCREENSAVER_STATE = "BROADCAST_EVENT_SCREENSAVER_STATE"
        const val BROADCAST_EVENT_NOTIFY_STATE = "BROADCAST_EVENT_NOTIFY_STATE"
        const val BROADCAST_EVENT_NOTIFY_ACTION = "BROADCAST_EVENT_NOTIFY_ACTION"
        const val SCREEN_WAKE_TIME = 30000L
        const val BROADCAST_ALERT_MESSAGE = "BROADCAST_ALERT_MESSAGE"
        const val BROADCAST_CLEAR_ALERT_MESSAGE = "BROADCAST_CLEAR_ALERT_MESSAGE"
        const val BROADCAST_TOAST_MESSAGE = "BROADCAST_TOAST_MESSAGE"
        const val BROADCAST_SERVICE_STARTED = "BROADCAST_SERVICE_STARTED"
        const val BROADCAST_SCREEN_WAKE = "BROADCAST_SCREEN_WAKE"
        const val BROADCAST_SCREEN_WAKE_ON = "BROADCAST_SCREEN_WAKE_ON"
        const val BROADCAST_SCREEN_WAKE_OFF = "BROADCAST_SCREEN_WAKE_OFF"
        const val BROADCAST_SCREEN_BRIGHTNESS_CHANGE = "BROADCAST_SCREEN_BRIGHTNESS_CHANGE"
        const val BROADCAST_CONNTED = "BROADCAST_SCREEN_BRIGHTNESS_CHANGE"
    }
}