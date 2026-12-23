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

package xyz.wallpanel.app.ui.activities

import android.annotation.SuppressLint
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewTreeObserver
import android.view.WindowManager
import android.widget.Toast
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.localbroadcastmanager.content.LocalBroadcastManager
import dagger.android.support.DaggerAppCompatActivity
import timber.log.Timber
import xyz.wallpanel.app.AppExceptionHandler
import xyz.wallpanel.app.network.MQTTOptions
import xyz.wallpanel.app.network.WallPanelService
import xyz.wallpanel.app.network.WallPanelService.Companion.BROADCAST_ALERT_MESSAGE
import xyz.wallpanel.app.network.WallPanelService.Companion.BROADCAST_CLEAR_ALERT_MESSAGE
import xyz.wallpanel.app.network.WallPanelService.Companion.BROADCAST_EVENT_SCREEN_TOUCH
import xyz.wallpanel.app.network.WallPanelService.Companion.BROADCAST_SCREEN_BRIGHTNESS_CHANGE
import xyz.wallpanel.app.network.WallPanelService.Companion.BROADCAST_SCREEN_WAKE
import xyz.wallpanel.app.network.WallPanelService.Companion.BROADCAST_SCREEN_WAKE_OFF
import xyz.wallpanel.app.network.WallPanelService.Companion.BROADCAST_SCREEN_WAKE_ON
import xyz.wallpanel.app.network.WallPanelService.Companion.BROADCAST_SERVICE_STARTED
import xyz.wallpanel.app.network.WallPanelService.Companion.BROADCAST_TOAST_MESSAGE
import xyz.wallpanel.app.persistence.Configuration
import xyz.wallpanel.app.utils.DialogUtils
import xyz.wallpanel.app.utils.ScreenUtils
import javax.inject.Inject


abstract class BaseBrowserActivity : DaggerAppCompatActivity() {

    @Inject
    lateinit var dialogUtils: DialogUtils

    @Inject
    lateinit var configuration: Configuration

    @Inject
    lateinit var mqttOptions: MQTTOptions

    @Inject
    lateinit var screenUtils: ScreenUtils

    var mOnScrollChangedListener: ViewTreeObserver.OnScrollChangedListener? = null
    var wallPanelService: Intent? = null
    private var decorView: View? = null
    private val inactivityHandler: Handler = Handler(Looper.getMainLooper())
    private var userPresent: Boolean = false
    private var hasWakeScreen = false
    var displayProgress = true
    var zoomLevel = 1.0f

    // handler for received data from service
    private val mBroadcastReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (BROADCAST_ACTION_LOAD_URL == intent.action) {
                val url = intent.getStringExtra(BROADCAST_ACTION_LOAD_URL)
                url?.let {
                    loadWebViewUrl(url)
                    stopDisconnectTimer()
                }
            } else if (BROADCAST_ACTION_JS_EXEC == intent.action) {
                val js = intent.getStringExtra(BROADCAST_ACTION_JS_EXEC)
                js?.let {
                    stopDisconnectTimer()
                    evaluateJavascript(js)
                }
            } else if (BROADCAST_ACTION_CLEAR_BROWSER_CACHE == intent.action) {
                Timber.d("Clearing browser cache")
                clearCache()
            } else if (BROADCAST_ACTION_RELOAD_PAGE == intent.action) {
                Timber.d("Browser page reloading.")
                stopDisconnectTimer()
                reload()
            } else if (BROADCAST_ACTION_OPEN_SETTINGS == intent.action) {
                Timber.d("Browser open settings.")
                openSettings()
            } else if (BROADCAST_TOAST_MESSAGE == intent.action && !isFinishing) {
                val message = intent.getStringExtra(BROADCAST_TOAST_MESSAGE)
                stopDisconnectTimer()
                Toast.makeText(applicationContext, message, Toast.LENGTH_SHORT).show()
            } else if (BROADCAST_ALERT_MESSAGE == intent.action && !isFinishing) {
                val message = intent.getStringExtra(BROADCAST_ALERT_MESSAGE)
                stopDisconnectTimer()
                message?.let {
                    dialogUtils.showAlertDialog(this@BaseBrowserActivity, message)
                }
            } else if (BROADCAST_CLEAR_ALERT_MESSAGE == intent.action && !isFinishing) {
                dialogUtils.clearDialogs()
                if (hasWakeScreen.not()) {
                    resetInactivityTimer()
                    resetScreenBrightness(false)
                }
            } else if (BROADCAST_SCREEN_WAKE == intent.action && !isFinishing) {
                stopDisconnectTimer()
            } else if (BROADCAST_SCREEN_WAKE_ON == intent.action && !isFinishing) {
                hasWakeScreen = true
                resetScreenBrightness(false)
                clearInactivityTimer()
                window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            } else if (BROADCAST_SCREEN_WAKE_OFF == intent.action && !isFinishing) {
                hasWakeScreen = false
                resetInactivityTimer()
                if (!configuration.appPreventSleep) {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            } else if (BROADCAST_ACTION_SCREENSAVER_ON == intent.action && !isFinishing) {
                forceShowScreenSaver()
            } else if (BROADCAST_ACTION_SCREENSAVER_OFF == intent.action && !isFinishing) {
                hideScreenSaver()
                if (!hasWakeScreen) {
                    resetInactivityTimer()
                }
            } else if (BROADCAST_ACTION_FULLSCREEN == intent.action && !isFinishing) {
                val enabled = intent.getBooleanExtra(BROADCAST_ACTION_FULLSCREEN, configuration.fullScreen)
                configuration.fullScreen = enabled
                applyFullscreenMode()
            } else if (BROADCAST_ACTION_DARK_THEME == intent.action && !isFinishing) {
                val enabled = intent.getBooleanExtra(BROADCAST_ACTION_DARK_THEME, configuration.useDarkTheme)
                configuration.useDarkTheme = enabled
                if (enabled) setDarkTheme() else setLightTheme()
            } else if (BROADCAST_ACTION_PREVENT_SLEEP == intent.action && !isFinishing) {
                val enabled = intent.getBooleanExtra(BROADCAST_ACTION_PREVENT_SLEEP, configuration.appPreventSleep)
                configuration.appPreventSleep = enabled
                applyKeepScreenOn(enabled || hasWakeScreen)
            } else if (BROADCAST_ACTION_ZOOM == intent.action && !isFinishing) {
                val zoom = intent.getFloatExtra(BROADCAST_ACTION_ZOOM, configuration.testZoomLevel)
                zoomLevel = zoom
                configuration.testZoomLevel = zoom
                applyZoom(zoom)
            } else if (BROADCAST_ACTION_GO_BACK == intent.action && !isFinishing) {
                goBack()
            } else if (BROADCAST_ACTION_GO_FORWARD == intent.action && !isFinishing) {
                goForward()
            } else if (BROADCAST_ACTION_BRIGHTNESS_WINDOW == intent.action && !isFinishing) {
                val brightness = intent.getIntExtra(BROADCAST_ACTION_BRIGHTNESS_WINDOW, -1)
                if (brightness in 1..255) {
                    val lp = window.attributes
                    lp.screenBrightness = brightness / 255f
                    window.attributes = lp
                }
            } else if (BROADCAST_ACTION_NOTIFY == intent.action && !isFinishing) {
                val payload = intent.getStringExtra(BROADCAST_ACTION_NOTIFY)
                val wake = intent.getBooleanExtra(BROADCAST_ACTION_NOTIFY_WAKE, true)
                if (wake) {
                    stopDisconnectTimer()
                    hideScreenSaver()
                }
                payload?.let { showPopupNotification(it) }
            } else if (BROADCAST_ACTION_CLEAR_NOTIFY == intent.action && !isFinishing) {
                val id = intent.getStringExtra(BROADCAST_ACTION_CLEAR_NOTIFY)
                clearPopupNotification(id)
            } else if (BROADCAST_ACTION_REFRESH_UI == intent.action && !isFinishing) {
                refreshUiSettings()
            } else if (BROADCAST_ACTION_RELOAD_PAGE == intent.action && !isFinishing) {
                hideScreenSaver()
            } else if (BROADCAST_SERVICE_STARTED == intent.action && !isFinishing) {
                //firstLoadUrl() // load the url after service started
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        displayProgress = configuration.appShowActivity
        zoomLevel = configuration.testZoomLevel

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
            val keyguardManager = getSystemService(Context.KEYGUARD_SERVICE) as? KeyguardManager
            keyguardManager?.requestDismissKeyguard(this, null)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD
                    or WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED
                    or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }

        decorView = window.decorView

        lifecycle.addObserver(dialogUtils)

        onUserInteraction()

        val filter = IntentFilter().apply {
            addAction(BROADCAST_ACTION_LOAD_URL)
            addAction(BROADCAST_ACTION_JS_EXEC)
            addAction(BROADCAST_ACTION_CLEAR_BROWSER_CACHE)
            addAction(BROADCAST_ACTION_RELOAD_PAGE)
            addAction(BROADCAST_ACTION_OPEN_SETTINGS)
            addAction(BROADCAST_SCREEN_BRIGHTNESS_CHANGE)
            addAction(BROADCAST_CLEAR_ALERT_MESSAGE)
            addAction(BROADCAST_ALERT_MESSAGE)
            addAction(BROADCAST_TOAST_MESSAGE)
            addAction(BROADCAST_SCREEN_WAKE)
            addAction(BROADCAST_SCREEN_WAKE_ON)
            addAction(BROADCAST_SCREEN_WAKE_OFF)
            addAction(BROADCAST_ACTION_SCREENSAVER_ON)
            addAction(BROADCAST_ACTION_SCREENSAVER_OFF)
            addAction(BROADCAST_ACTION_FULLSCREEN)
            addAction(BROADCAST_ACTION_DARK_THEME)
            addAction(BROADCAST_ACTION_PREVENT_SLEEP)
            addAction(BROADCAST_ACTION_ZOOM)
            addAction(BROADCAST_ACTION_GO_BACK)
            addAction(BROADCAST_ACTION_GO_FORWARD)
            addAction(BROADCAST_ACTION_BRIGHTNESS_WINDOW)
            addAction(BROADCAST_ACTION_NOTIFY)
            addAction(BROADCAST_ACTION_CLEAR_NOTIFY)
            addAction(BROADCAST_ACTION_REFRESH_UI)
            addAction(BROADCAST_SERVICE_STARTED)
        }
        LocalBroadcastManager.getInstance(this).registerReceiver(mBroadcastReceiver, filter)

        Thread.setDefaultUncaughtExceptionHandler(AppExceptionHandler(this))
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.getBooleanExtra("wake_trigger", false)) {
            stopDisconnectTimer()
            hideScreenSaver()
            resetScreenBrightness(false)
        }
    }

    override fun onResume() {
        super.onResume()
        resetInactivityTimer()
    }

    override fun onPause() {
        super.onPause()
    }

    override fun onStart() {
        super.onStart()
        if (configuration.hardwareAccelerated && Build.VERSION.SDK_INT > Build.VERSION_CODES.LOLLIPOP_MR1) {
            window.setFlags(
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
            )
        }
        if (configuration.appPreventSleep) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            decorView?.keepScreenOn = true
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            decorView?.keepScreenOn = false
        }
        wallPanelService = Intent(this, WallPanelService::class.java)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                startForegroundService(wallPanelService)
            } else {
                startService(wallPanelService)
            }
        } catch (e: Exception) {
            Timber.e(e, "Failed to start WallPanelService")
        }
        resetScreenBrightness(false)
    }

    override fun onDestroy() {
        super.onDestroy()
        try {
            LocalBroadcastManager.getInstance(this).unregisterReceiver(mBroadcastReceiver)
        } catch (_: Exception) {
        }
        inactivityHandler.removeCallbacks(inactivityCallback)
        cancelDeepDim()
        window.clearFlags(WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED)
        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
    }

    override fun onUserInteraction() {
        onWindowFocusChanged(true)
        Timber.d("onUserInteraction")
        if (!userPresent) {
            userPresent = true
            resetScreenBrightness(false)
            val intent = Intent(BROADCAST_EVENT_SCREEN_TOUCH)
            intent.putExtra(BROADCAST_EVENT_SCREEN_TOUCH, true)
            val bm = LocalBroadcastManager.getInstance(applicationContext)
            bm.sendBroadcast(intent)
        }
        if (hasWakeScreen.not()) {
            resetInactivityTimer()
        }
    }

    fun setDarkTheme() {
        val nightMode = AppCompatDelegate.getDefaultNightMode()
        if (nightMode == AppCompatDelegate.MODE_NIGHT_NO || nightMode == AppCompatDelegate.MODE_NIGHT_UNSPECIFIED) {
            AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_YES)
        }
    }

    fun setLightTheme() {
        val nightMode = AppCompatDelegate.getDefaultNightMode()
        if (nightMode == AppCompatDelegate.MODE_NIGHT_YES || nightMode == AppCompatDelegate.MODE_NIGHT_UNSPECIFIED) {
            AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO)
        }
    }

    private val inactivityCallback = Runnable {
        Timber.d("inactivityCallback")
        dialogUtils.clearDialogs()
        userPresent = false
        showScreenSaver()
    }

    private val deepDimCallback = Runnable {
        Timber.d("deepDimCallback")
        screenUtils.setDeepDimBrightness()
    }

    private fun scheduleDeepDim() {
        inactivityHandler.removeCallbacks(deepDimCallback)
        val mins = configuration.screenSaverDeepDimMinutes
        if (mins > 0) {
            inactivityHandler.postDelayed(deepDimCallback, mins * 60_000L)
        }
    }

    private fun cancelDeepDim() {
        inactivityHandler.removeCallbacks(deepDimCallback)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus) return
        applyFullscreenMode()
    }

    private fun applyFullscreenMode() {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        if (configuration.fullScreen) {
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    private fun applyKeepScreenOn(keepOn: Boolean) {
        if (keepOn) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            decorView?.keepScreenOn = true
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            decorView?.keepScreenOn = false
        }
    }

    private fun broadcastScreensaverState(active: Boolean) {
        val intent = Intent(WallPanelService.BROADCAST_EVENT_SCREENSAVER_STATE)
        intent.putExtra(WallPanelService.BROADCAST_EVENT_SCREENSAVER_STATE, active)
        LocalBroadcastManager.getInstance(applicationContext).sendBroadcast(intent)
    }

    internal fun resetScreen() {
        Timber.d("resetScreen Called")
        val intent = Intent(WallPanelService.BROADCAST_EVENT_SCREEN_TOUCH)
        intent.putExtra(WallPanelService.BROADCAST_EVENT_SCREEN_TOUCH, true)
        val bm = LocalBroadcastManager.getInstance(applicationContext)
        bm.sendBroadcast(intent)
    }

    fun pageLoadComplete(url: String) {
        Timber.d("pageLoadComplete currentUrl $url")
        val intent = Intent(WallPanelService.BROADCAST_EVENT_URL_CHANGE)
        intent.putExtra(WallPanelService.BROADCAST_EVENT_URL_CHANGE, url)
        val bm = LocalBroadcastManager.getInstance(applicationContext)
        bm.sendBroadcast(intent)
        complete()
    }

    private fun resetInactivityTimer() {
        hideScreenSaver()
        inactivityHandler.removeCallbacks(inactivityCallback)
        inactivityHandler.postDelayed(inactivityCallback, configuration.inactivityTime)
    }

    private fun clearInactivityTimer() {
        hideScreenSaver()
        inactivityHandler.removeCallbacks(inactivityCallback)
        cancelDeepDim()
    }

    fun stopDisconnectTimer() {
        Timber.d("stopDisconnectTimer")
        if (userPresent.not()) {
            userPresent = true
            resetScreenBrightness(false)
        }
        if (hasWakeScreen.not()) {
            resetInactivityTimer()
        }
    }

    open fun hideScreenSaver() {
        Timber.d("hideScreenSaver")
        cancelDeepDim()
        val isScreenSaver = dialogUtils.hideScreenSaverDialog()
        if (!configuration.appPreventSleep && !hasWakeScreen) {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        if (isScreenSaver) {
            resetScreenBrightness(false)
            broadcastScreensaverState(false)
        }
    }

    open fun forceShowScreenSaver() {
        if (isFinishing) return
        inactivityHandler.removeCallbacks(inactivityCallback)
        val useClock = configuration.hasClockScreenSaver ||
            (!configuration.webScreenSaver && !configuration.hasScreenSaverWallpaper && !configuration.hasDimScreenSaver)
        if (configuration.hasDimScreenSaver && !configuration.hasClockScreenSaver && !configuration.webScreenSaver && !configuration.hasScreenSaverWallpaper) {
            resetScreenBrightness(true)
            scheduleDeepDim()
            broadcastScreensaverState(true)
        } else {
            dialogUtils.showScreenSaver(
                this@BaseBrowserActivity,
                {
                    cancelDeepDim()
                    dialogUtils.hideScreenSaverDialog()
                    resetScreenBrightness(false)
                    broadcastScreensaverState(false)
                    resetInactivityTimer()
                },
                configuration.webScreenSaver,
                configuration.webScreenSaverUrl,
                configuration.hasScreenSaverWallpaper,
                useClock,
                configuration.imageRotation.toLong(),
                configuration.appPreventSleep
            )
            resetScreenBrightness(true)
            scheduleDeepDim()
            broadcastScreensaverState(true)
        }
    }

    /**
     * Show the screen saver only if the alarm isn't triggered. This shouldn't be an issue
     * with the alarm disabled because the disable time will be longer than this.
     */
    open fun showScreenSaver() {
        if (configuration.hasDimScreenSaver) {
            inactivityHandler.removeCallbacks(inactivityCallback)
            resetScreenBrightness(true)
            scheduleDeepDim()
            broadcastScreensaverState(true)
        } else if ((configuration.hasClockScreenSaver
                    || configuration.webScreenSaver
                    || configuration.hasScreenSaverWallpaper
                    || configuration.hasDimScreenSaver)
            && !isFinishing
        ) {
            inactivityHandler.removeCallbacks(inactivityCallback)
            dialogUtils.showScreenSaver(
                this@BaseBrowserActivity,
                {
                    cancelDeepDim()
                    dialogUtils.hideScreenSaverDialog()
                    resetScreenBrightness(false)
                    broadcastScreensaverState(false)
                    resetInactivityTimer()
                },
                configuration.webScreenSaver,
                configuration.webScreenSaverUrl,
                configuration.hasScreenSaverWallpaper,
                configuration.hasClockScreenSaver,
                configuration.imageRotation.toLong(),
                configuration.appPreventSleep
            )
            resetScreenBrightness(true)
            scheduleDeepDim()
            broadcastScreensaverState(true)
        }
    }

    open fun resetScreenBrightness(screenSaver: Boolean = false) {
        screenUtils.resetScreenBrightness(screenSaver)
    }

    protected abstract fun configureWebSettings(userAgent: String)
    protected abstract fun loadWebViewUrl(url: String)
    protected abstract fun evaluateJavascript(js: String)
    protected abstract fun clearCache()
    protected abstract fun reload()
    protected abstract fun applyZoom(zoom: Float)
    protected abstract fun goBack()
    protected abstract fun goForward()
    protected abstract fun showPopupNotification(jsonPayload: String)
    protected abstract fun clearPopupNotification(id: String?)
    protected abstract fun refreshUiSettings()
    protected abstract fun complete()
    protected abstract fun openSettings()

    companion object {
        const val BROADCAST_ACTION_LOAD_URL = "BROADCAST_ACTION_LOAD_URL"
        const val BROADCAST_ACTION_JS_EXEC = "BROADCAST_ACTION_JS_EXEC"
        const val BROADCAST_ACTION_CLEAR_BROWSER_CACHE = "BROADCAST_ACTION_CLEAR_BROWSER_CACHE"
        const val BROADCAST_ACTION_RELOAD_PAGE = "BROADCAST_ACTION_RELOAD_PAGE"
        const val BROADCAST_ACTION_OPEN_SETTINGS = "BROADCAST_ACTION_OPEN_SETTINGS"
        const val BROADCAST_ACTION_SCREENSAVER_ON = "BROADCAST_ACTION_SCREENSAVER_ON"
        const val BROADCAST_ACTION_SCREENSAVER_OFF = "BROADCAST_ACTION_SCREENSAVER_OFF"
        const val BROADCAST_ACTION_FULLSCREEN = "BROADCAST_ACTION_FULLSCREEN"
        const val BROADCAST_ACTION_DARK_THEME = "BROADCAST_ACTION_DARK_THEME"
        const val BROADCAST_ACTION_PREVENT_SLEEP = "BROADCAST_ACTION_PREVENT_SLEEP"
        const val BROADCAST_ACTION_ZOOM = "BROADCAST_ACTION_ZOOM"
        const val BROADCAST_ACTION_GO_BACK = "BROADCAST_ACTION_GO_BACK"
        const val BROADCAST_ACTION_GO_FORWARD = "BROADCAST_ACTION_GO_FORWARD"
        const val BROADCAST_ACTION_BRIGHTNESS_WINDOW = "BROADCAST_ACTION_BRIGHTNESS_WINDOW"
        const val BROADCAST_ACTION_NOTIFY = "BROADCAST_ACTION_NOTIFY"
        const val BROADCAST_ACTION_NOTIFY_WAKE = "BROADCAST_ACTION_NOTIFY_WAKE"
        const val BROADCAST_ACTION_CLEAR_NOTIFY = "BROADCAST_ACTION_CLEAR_NOTIFY"
        const val BROADCAST_ACTION_REFRESH_UI = "BROADCAST_ACTION_REFRESH_UI"
        const val REQUEST_CODE_PERMISSION_AUDIO = 12
        const val REQUEST_CODE_PERMISSION_CAMERA = 13
    }
}