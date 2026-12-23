package xyz.wallpanel.app.ui.views

import android.animation.ObjectAnimator
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Outline
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.os.Handler
import android.os.Looper
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import org.json.JSONArray
import org.json.JSONObject
import timber.log.Timber
import xyz.wallpanel.app.R
import java.net.HttpURLConnection
import java.net.URL
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.Executors
import javax.net.ssl.HostnameVerifier
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

data class PopupNotification(
    val id: String,
    val title: String,
    val message: String,
    val icon: String = "info",
    val type: String = "info",
    val position: String = "top",
    val durationSec: Int = 0,
    val sound: String = "chime",
    val actionLabel: String = "",
    val actionUrl: String = "",
    val actionEvent: String = "",
    val action2Label: String = "",
    val action2Event: String = "",
    val imageUrl: String = "",
    val dismissLabel: String = "",
    val timestamp: String = SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("title", title)
        put("message", message)
        put("icon", icon)
        put("type", type)
        put("position", position)
        put("duration", durationSec)
        put("timestamp", timestamp)
        if (imageUrl.isNotEmpty()) {
            put("imageUrl", imageUrl)
        }
    }

    companion object {
        fun fromJson(json: JSONObject): PopupNotification {
            val id = json.optString("id", "").trim().ifEmpty {
                json.optString("tag", "").trim().ifEmpty { UUID.randomUUID().toString() }
            }
            val title = json.optString("title", "").trim().ifEmpty { "Notifica" }
            val message = json.optString("message", "").trim()
            val icon = json.optString("icon", "").trim().ifEmpty {
                json.optString("type", "info").trim()
            }
            val type = json.optString("type", "info").trim()
            val position = json.optString("position", "top").trim().lowercase(Locale.ROOT)
            val durationSec = json.optInt("duration", 0).coerceAtLeast(0)
            val sound = json.optString("sound", "chime").trim().lowercase(Locale.ROOT)
            val actionLabel = json.optString("actionLabel", "").trim()
            val actionUrl = json.optString("actionUrl", "").trim()
            val actionEvent = json.optString("actionEvent", "").trim()
            val action2Label = json.optString("action2Label", "").trim()
            val action2Event = json.optString("action2Event", "").trim()
            val imageUrl = json.optString("imageUrl", "").trim().ifEmpty {
                json.optString("image", "").trim()
            }
            val dismissLabel = json.optString("dismissLabel", "").trim()
            return PopupNotification(
                id = id,
                title = title,
                message = message,
                icon = icon,
                type = type,
                position = position,
                durationSec = durationSec,
                sound = sound,
                actionLabel = actionLabel,
                actionUrl = actionUrl,
                actionEvent = actionEvent,
                action2Label = action2Label,
                action2Event = action2Event,
                imageUrl = imageUrl,
                dismissLabel = dismissLabel
            )
        }
    }
}

class PopupNotificationManager(
    private val context: Context,
    private val topContainer: LinearLayout,
    private val centerOverlay: View,
    private val centerContainer: LinearLayout,
    private val bottomContainer: LinearLayout,
    private val listener: Listener,
    private val ignoreSSLErrors: Boolean = true
) {

    interface Listener {
        fun onNotificationStateChanged(active: List<PopupNotification>)
        fun onNotificationEvent(notification: PopupNotification, action: String)
        fun onNotificationActionUrl(url: String)
    }

    private data class ActiveEntry(
        val notification: PopupNotification,
        val view: View,
        val container: LinearLayout,
        var dismissRunnable: Runnable? = null,
        var progressAnimator: ObjectAnimator? = null
    )

    private val handler = Handler(Looper.getMainLooper())
    private val imageExecutor = Executors.newCachedThreadPool()
    private val activeMap = LinkedHashMap<String, ActiveEntry>()

    init {
        centerOverlay.setOnClickListener {
            // Do not dismiss persistent center notifications accidentally on scrim tap;
            // only dismiss non-persistent ones if tapped outside.
            val toDismiss = activeMap.values
                .filter { it.container == centerContainer && it.notification.durationSec > 0 }
                .map { it.notification.id }
            toDismiss.forEach { dismiss(it, "dismissed") }
        }
    }

    fun show(notification: PopupNotification) {
        handler.post {
            // Remove previous card with the same ID cleanly before re-adding
            removeEntryImmediate(notification.id)

            val container = when (notification.position) {
                "center" -> centerContainer
                "bottom" -> bottomContainer
                else -> topContainer
            }

            val cardView = buildCardView(notification, container)
            val maxWidthPx = dp(680)
            val lp = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                gravity = android.view.Gravity.CENTER_HORIZONTAL
                bottomMargin = dp(10)
            }
            val displayWidth = context.resources.displayMetrics.widthPixels
            if (displayWidth > maxWidthPx + dp(64)) {
                lp.width = maxWidthPx
            }
            cardView.layoutParams = lp

            container.addView(cardView, 0)
            updateCenterOverlayVisibility()

            // Entrance animation
            cardView.alpha = 0f
            cardView.translationY = if (notification.position == "bottom") dp(32).toFloat() else -dp(32).toFloat()
            cardView.animate()
                .alpha(1f)
                .translationY(0f)
                .setDuration(260L)
                .setInterpolator(DecelerateInterpolator())
                .start()

            val entry = ActiveEntry(notification, cardView, container)

            if (notification.durationSec > 0) {
                val durationMs = notification.durationSec * 1000L
                val progressBar = cardView.findViewById<ProgressBar>(R.id.popupProgress)
                progressBar.visibility = View.VISIBLE
                progressBar.progress = 1000
                val animator = ObjectAnimator.ofInt(progressBar, "progress", 1000, 0).apply {
                    duration = durationMs
                    interpolator = LinearInterpolator()
                    start()
                }
                entry.progressAnimator = animator

                val runnable = Runnable { dismiss(notification.id, "expired") }
                entry.dismissRunnable = runnable
                handler.postDelayed(runnable, durationMs)
            }

            activeMap[notification.id] = entry
            playSound(notification.sound)
            notifyStateChanged()
        }
    }

    fun dismiss(id: String, reason: String = "dismissed") {
        handler.post {
            val entry = activeMap.remove(id) ?: return@post
            entry.dismissRunnable?.let { handler.removeCallbacks(it) }
            entry.progressAnimator?.cancel()

            entry.view.animate()
                .alpha(0f)
                .translationY(if (entry.notification.position == "bottom") dp(24).toFloat() else -dp(24).toFloat())
                .setDuration(180L)
                .withEndAction {
                    entry.container.removeView(entry.view)
                    updateCenterOverlayVisibility()
                }
                .start()

            listener.onNotificationEvent(entry.notification, reason)
            notifyStateChanged()
        }
    }

    fun clearAll(reason: String = "cleared") {
        handler.post {
            if (activeMap.isEmpty()) return@post
            val entries = activeMap.values.toList()
            activeMap.clear()
            for (entry in entries) {
                entry.dismissRunnable?.let { handler.removeCallbacks(it) }
                entry.progressAnimator?.cancel()
                entry.container.removeView(entry.view)
                listener.onNotificationEvent(entry.notification, reason)
            }
            updateCenterOverlayVisibility()
            notifyStateChanged()
        }
    }

    fun getActiveJson(): JSONArray {
        val arr = JSONArray()
        for (entry in activeMap.values) {
            arr.put(entry.notification.toJson())
        }
        return arr
    }

    fun destroy() {
        for (entry in activeMap.values) {
            entry.dismissRunnable?.let { handler.removeCallbacks(it) }
            entry.progressAnimator?.cancel()
        }
        activeMap.clear()
        imageExecutor.shutdownNow()
    }

    private fun removeEntryImmediate(id: String) {
        val existing = activeMap.remove(id) ?: return
        existing.dismissRunnable?.let { handler.removeCallbacks(it) }
        existing.progressAnimator?.cancel()
        existing.container.removeView(existing.view)
        updateCenterOverlayVisibility()
    }

    private fun updateCenterOverlayVisibility() {
        centerOverlay.visibility = if (centerContainer.childCount > 0) View.VISIBLE else View.GONE
    }

    private fun notifyStateChanged() {
        listener.onNotificationStateChanged(activeMap.values.map { it.notification })
    }

    private fun buildCardView(n: PopupNotification, parent: ViewGroup): View {
        val view = LayoutInflater.from(context).inflate(R.layout.item_popup_notification, parent, false)
        val accentColor = resolveAccentColor(n.type)

        val cardRoot = view.findViewById<LinearLayout>(R.id.popupCardRoot)
        cardRoot.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(18).toFloat()
            setColor(Color.parseColor("#F51E293B"))
            setStroke(dp(1), Color.argb(140, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor)))
        }

        val accentBar = view.findViewById<View>(R.id.popupAccentBar)
        accentBar.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(4).toFloat()
            setColor(accentColor)
        }

        val iconView = view.findViewById<TextView>(R.id.popupIcon)
        iconView.text = resolveIconEmoji(n.icon)
        iconView.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(Color.argb(45, Color.red(accentColor), Color.green(accentColor), Color.blue(accentColor)))
        }

        view.findViewById<TextView>(R.id.popupTitle).text = n.title
        view.findViewById<TextView>(R.id.popupTime).text = n.timestamp

        val messageView = view.findViewById<TextView>(R.id.popupMessage)
        if (n.message.isNotEmpty()) {
            messageView.text = n.message
            messageView.visibility = View.VISIBLE
        } else {
            messageView.visibility = View.GONE
        }

        val progressBar = view.findViewById<ProgressBar>(R.id.popupProgress)
        progressBar.progressTintList = ColorStateList.valueOf(accentColor)
        progressBar.progressBackgroundTintList = ColorStateList.valueOf(Color.parseColor("#334155"))

        val action2Btn = view.findViewById<TextView>(R.id.popupAction2Btn)
        if (n.action2Label.isNotEmpty()) {
            action2Btn.visibility = View.VISIBLE
            action2Btn.text = n.action2Label
            action2Btn.background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(10).toFloat()
                setColor(Color.parseColor("#065F46"))
                setStroke(dp(1), Color.parseColor("#10B981"))
            }
            action2Btn.setOnClickListener {
                dismiss(n.id, n.action2Event.ifEmpty { "action2_clicked" })
            }
        }

        val actionBtn = view.findViewById<TextView>(R.id.popupActionBtn)
        if (n.actionLabel.isNotEmpty()) {
            actionBtn.visibility = View.VISIBLE
            actionBtn.text = n.actionLabel
            actionBtn.background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(10).toFloat()
                setColor(Color.parseColor("#334155"))
                setStroke(dp(1), Color.parseColor("#64748B"))
            }
            actionBtn.setOnClickListener {
                if (n.actionUrl.isNotEmpty()) {
                    listener.onNotificationActionUrl(n.actionUrl)
                }
                dismiss(n.id, n.actionEvent.ifEmpty { "action_clicked" })
            }
        }

        val imageView = view.findViewById<ImageView>(R.id.popupImage)
        if (n.imageUrl.isNotEmpty()) {
            loadImageAsync(n, view, imageView)
        }

        val dismissBtn = view.findViewById<TextView>(R.id.popupDismissBtn)
        dismissBtn.text = n.dismissLabel.ifEmpty { if (n.durationSec == 0) "Fatto" else "OK" }
        dismissBtn.background = GradientDrawable().apply {
            shape = GradientDrawable.RECTANGLE
            cornerRadius = dp(10).toFloat()
            setColor(accentColor)
        }
        dismissBtn.setOnClickListener {
            dismiss(n.id, "dismissed")
        }

        return view
    }

    private fun loadImageAsync(n: PopupNotification, cardView: View, imageView: ImageView) {
        imageExecutor.execute {
            try {
                val conn = (URL(n.imageUrl).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 5000
                    readTimeout = 6000
                    instanceFollowRedirects = true
                }
                if (conn is HttpsURLConnection && ignoreSSLErrors) {
                    val trustAllCerts = arrayOf<TrustManager>(object : X509TrustManager {
                        override fun checkClientTrusted(chain: Array<X509Certificate>, authType: String) {}
                        override fun checkServerTrusted(chain: Array<X509Certificate>, authType: String) {}
                        override fun getAcceptedIssuers(): Array<X509Certificate> = arrayOf()
                    })
                    val sslContext = SSLContext.getInstance("TLS")
                    sslContext.init(null, trustAllCerts, SecureRandom())
                    conn.sslSocketFactory = sslContext.socketFactory
                    conn.hostnameVerifier = HostnameVerifier { _, _ -> true }
                }
                val code = conn.responseCode
                if (code !in 200..299) {
                    Timber.w("Popup image HTTP %d for %s", code, n.imageUrl)
                    conn.disconnect()
                    return@execute
                }
                val bytes = conn.inputStream.use { it.readBytes() }
                conn.disconnect()
                if (bytes.isEmpty()) return@execute

                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                var sampleSize = 1
                while (bounds.outWidth / sampleSize > 1280 || bounds.outHeight / sampleSize > 1280) {
                    sampleSize *= 2
                }
                val opts = BitmapFactory.Options().apply { inSampleSize = sampleSize }
                val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) ?: return@execute

                handler.post {
                    if (activeMap[n.id]?.view === cardView) {
                        val radiusPx = dp(12).toFloat()
                        imageView.outlineProvider = object : ViewOutlineProvider() {
                            override fun getOutline(view: View, outline: Outline) {
                                outline.setRoundRect(0, 0, view.width, view.height, radiusPx)
                            }
                        }
                        imageView.clipToOutline = true
                        imageView.setImageBitmap(bitmap)
                        imageView.visibility = View.VISIBLE
                    } else {
                        bitmap.recycle()
                    }
                }
            } catch (e: Exception) {
                Timber.w(e, "Failed loading popup image: %s", n.imageUrl)
            }
        }
    }

    private fun playSound(sound: String) {
        if (sound.isEmpty() || sound == "none" || sound == "silent" || sound == "false") return
        try {
            val type = when (sound) {
                "alarm", "alert" -> RingtoneManager.TYPE_ALARM
                else -> RingtoneManager.TYPE_NOTIFICATION
            }
            val uri = RingtoneManager.getDefaultUri(type)
                ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
            if (uri != null) {
                val ringtone = RingtoneManager.getRingtone(context.applicationContext, uri)
                if (ringtone != null) {
                    ringtone.play()
                    if (type == RingtoneManager.TYPE_ALARM) {
                        handler.postDelayed({ try { ringtone.stop() } catch (_: Exception) {} }, 2500L)
                    }
                    return
                }
            }
        } catch (e: Exception) {
            Timber.w(e, "Ringtone playback failed, falling back to ToneGenerator")
        }

        try {
            val tone = if (sound == "alarm" || sound == "alert") {
                ToneGenerator.TONE_CDMA_ALERT_CALL_GUARD
            } else {
                ToneGenerator.TONE_PROP_BEEP2
            }
            val tg = ToneGenerator(AudioManager.STREAM_MUSIC, 80)
            tg.startTone(tone, 350)
            handler.postDelayed({ try { tg.release() } catch (_: Exception) {} }, 600L)
        } catch (e: Exception) {
            Timber.w(e, "ToneGenerator fallback failed")
        }
    }

    private fun resolveAccentColor(type: String): Int {
        if (type.startsWith("#")) {
            return try {
                Color.parseColor(type)
            } catch (_: Exception) {
                Color.parseColor("#38BDF8")
            }
        }
        return when (type.lowercase(Locale.ROOT)) {
            "success", "ok", "done" -> Color.parseColor("#22C55E")
            "warning", "warn" -> Color.parseColor("#F59E0B")
            "alert", "error", "danger", "alarm" -> Color.parseColor("#EF4444")
            "purple", "accent" -> Color.parseColor("#A855F7")
            else -> Color.parseColor("#38BDF8")
        }
    }

    private fun resolveIconEmoji(icon: String): String {
        return when (icon.lowercase(Locale.ROOT)) {
            "washing_machine", "washer", "lavatrice", "laundry" -> "\uD83E\uDDFA" // 🧺
            "dishwasher", "lavastoviglie" -> "\uD83C\uDF7D\uFE0F" // 🍽️
            "dryer", "asciugatrice" -> "\uD83D\uDC55" // 👕
            "oven", "forno", "kitchen", "cucina" -> "\u2668\uFE0F" // ♨️
            "coffee", "caffe" -> "\u2615" // ☕
            "bell", "doorbell", "campanello" -> "\uD83D\uDD14" // 🔔
            "door", "porta", "window", "finestra" -> "\uD83D\uDEAA" // 🚪
            "camera", "telecamera" -> "\uD83D\uDCF7" // 📷
            "alarm", "allarme", "alert", "error", "danger" -> "\uD83D\uDEA8" // 🚨
            "warning", "warn" -> "\u26A0\uFE0F" // ⚠️
            "success", "check", "done", "ok" -> "\u2705" // ✅
            "weather", "rain", "meteo" -> "\uD83C\uDF27\uFE0F" // 🌧️
            "energy", "power", "energia", "solar" -> "\u26A1" // ⚡
            "water", "leak", "acqua" -> "\uD83D\uDCA7" // 💧
            "temp", "climate", "clima" -> "\uD83C\uDF21\uFE0F" // 🌡️
            "package", "delivery", "pacco" -> "\uD83D\uDCE6" // 📦
            "robot", "vacuum", "aspirapolvere" -> "\uD83E\uDD16" // 🤖
            "info", "" -> "\u2139\uFE0F" // ℹ️
            else -> icon
        }
    }

    private fun dp(value: Int): Int = (value * context.resources.displayMetrics.density).toInt()
}
