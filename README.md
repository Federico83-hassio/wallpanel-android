# WallPanel Android (Modernized Fork)

🇬🇧 **English** | 🇮🇹 [Italiano](README.it.md)

A modernized, actively updated fork of [TheTimeWalker/wallpanel-android](https://github.com/TheTimeWalker/wallpanel-android) for Android 8–16 (SDK 35) tablets — tested on Xiaomi HyperOS, crDroid 12 (Android 16), and Waydroid, and designed for deep **Home Assistant** integration.

> **Upstream Notice:** The original `TheTimeWalker/wallpanel-android` repository was archived in 2022. This fork updates the toolchain (Gradle 8.10, AGP 8.7, Kotlin 1.9, Java 17, Android SDK 35), fixes modern Android / HyperOS issues, and adds a full Web Remote Control Panel, Home Assistant MQTT Auto-Discovery controls, native pop-up notifications, modern MJPEG streaming, and Device Owner silent OTA updates.

---

## Screenshots (Web Remote Control Panel)

All screenshots below show the embedded offline Web UI (`http://<tablet-ip>:2971`) with demo data:

| Dashboards & Presets | Controls & Audio |
| :---: | :---: |
| ![Dashboards](docs/screenshots/01-dashboards.jpg) | ![Controls and Audio](docs/screenshots/02-controls-audio.jpg) |

| Pop-up Notifications | System, Diagnostics & OTA |
| :---: | :---: |
| ![Notifications](docs/screenshots/03-notifications.jpg) | ![System and OTA](docs/screenshots/07-system-ota.jpg) |

| Settings — MQTT & Home Assistant | Settings — Camera & Motion |
| :---: | :---: |
| ![Settings MQTT](docs/screenshots/04-settings-mqtt.jpg) | ![Settings Camera](docs/screenshots/05-settings-camera.jpg) |

<details>
<summary>More screenshots (General Settings)</summary>

![Settings General](docs/screenshots/06-settings-general.jpg)

</details>

---

## Key Features

### Modern Android & HyperOS Compatibility
- Targets **Android 8.0+ (`minSdk 26`)**, compiled against **Android 15 (`compileSdk 35`, `targetSdk 34`)**.
- Removed deprecated Firebase/Crashlytics, LeakCanary in release, `RenderScript`, and legacy support libraries.
- Fixed Android 13–15 foreground service types (`camera`, `dataSync`, `specialUse`), `POST_NOTIFICATIONS`, `PendingIntent.FLAG_IMMUTABLE`, `WindowInsetsControllerCompat` immersive fullscreen, and HyperOS memory trim crashes.

### Embedded Web Remote Control Panel (`http://<tablet-ip>:2971`)
- Built-in offline web UI served directly by the tablet on port `2971` (enabled by default), with **top-bar section navigation** (*Dashboards*, *Controls & Audio*, *Notifications*, *Settings*, *System & OTA*) and an automatic **EN / IT language switch**.
- Full live dashboard control: switch URLs, manage persistent **Dashboard Presets**, reload, clear cache, adjust brightness, real system media volume, fullscreen, dark theme, zoom, wake/screensaver, and TTS test.
- Complete **Additional Settings** editor (MQTT, HTTP/MJPEG, Camera/Motion/Face/QR, Sensors, Screen/Screensaver, General & Settings PIN toggle) with instant live hot-reload.
- CORS-enabled REST API: `GET /api/state`, `POST /api/command`, `GET/POST /api/dashboards`, `GET/POST /api/settings`, `POST /api/notify`, `POST /api/notify/clear`, `POST /api/system/*`, `POST /api/ota/*`.

### Deep Home Assistant MQTT Auto-Discovery
- Automatically creates native Home Assistant entities (`select`, `text`, `number`, `switch`, `button`, `binary_sensor`, `sensor`) for:
  - Dashboard preset selector (`select.dashboard_preset`) & URL text input
  - Brightness, system volume, zoom, fullscreen, dark theme, screensaver, camera stream
  - Battery, charging, Wi-Fi RSSI, light/temperature/pressure sensors, motion/face/QR binary sensors
  - Active pop-up notifications count & Clear All button
  - Device Owner status, Restart App, Lock Screen, and Reboot Tablet buttons

### Native Smart Home Pop-up Notifications
- Full-screen overlay banners (top, center, or bottom) ideal for appliance alerts, doorbell rings, or alarms.
- Supports ID/tag replacement & stacking, `HH:mm` timestamp, 16 built-in icons, color presets, persistent (`duration: 0`) or countdown auto-dismiss, optional wake/sound/TTS, and clickable action buttons (e.g. *Open Camera*).
- Triggerable via REST (`POST /api/notify`) or MQTT (`<baseTopic>command` with `notify` / `clearNotify`).

### Reliable Text-to-Speech (Android 11+)
- Added Android 11+ `<queries>` package visibility for TTS engines (`com.google.android.tts`, eSpeak NG, etc.).
- Rebuilt `TextToSpeechModule` on Main Looper with message queueing, `AudioAttributes` on `STREAM_MUSIC`, locale fallback, and live `ttsReady` / `ttsStatus` diagnostics in `/api/state`.

### Modern Camera MJPEG Stream & Snapshot
- Replaced deprecated `RenderScript` + `AsyncTask` pipeline with native `android.graphics.YuvImage` + `DisplayManager` rotation on a dedicated executor.
- Fixed `Max streams exceeded` hangs via socket close callbacks and oldest-client eviction.
- Exposes both **`GET /camera/stream`** (`multipart/x-mixed-replace; boundary=jpgboundary`) and **`GET /camera/snapshot`** (`image/jpeg`).

### Device Owner: Remote Reboot, Lock & Silent OTA Updates
- Includes `DeviceAdminReceiver` (`xyz.wallpanel.app/.admin.WallPanelAdminReceiver`) and automatic relaunch after app updates (`ACTION_MY_PACKAGE_REPLACED`).
- When granted Device Owner once via ADB, unlocks:
  - Remote **Reboot Tablet** & **Lock Screen** from the web UI, REST API, or Home Assistant.
  - **Silent OTA APK updates** directly from the browser (`POST /api/ota/upload` or `POST /api/ota/url`) — no need to physically touch the wall-mounted tablet ever again.

---

## Security Notice

> [!WARNING]
> The local HTTP server on port **`2971`** does **not** enforce authentication. It is intended exclusively for **trusted local home networks (LAN)** behind your router/firewall. Never expose port `2971` directly to the public internet.

---

## Quick Start

1. Download the latest APK from **Releases** (or build it locally with Docker — see below) and install it on your Android 8.0+ tablet.
2. Open WallPanel and grant requested permissions (Camera, Notifications, Display over other apps, Modify system settings).
3. Open `http://<tablet-ip>:2971` from any browser on your LAN to configure your Home Assistant URL, MQTT broker, dashboard presets, camera, and additional settings.

---

## Enabling Device Owner (Optional — for Reboot & Silent OTA)

Android only allows setting a Device Owner when **no user accounts** (Google, Xiaomi, etc.) are configured on the device (e.g. after a factory reset or after temporarily removing accounts). Once activated, you can re-add your Google account if needed for Play Store / WebView updates.

1. Enable **Developer Options → USB Debugging** on the tablet.
2. Install WallPanel and open it once.
3. Connect via USB (or wireless ADB) and run:
   ```bash
   adb shell dpm set-device-owner xyz.wallpanel.app/.admin.WallPanelAdminReceiver
   ```
4. Verify in `http://<tablet-ip>:2971` under **System & OTA** that **Device Owner: ACTIVE** is green.

---

## Practical Tips & Recommended Wall-Mount Setup

### 1. Android 14–16 Background Camera Limit
Starting with Android 14 (including pure AOSP ROMs like crDroid and LineageOS), `CameraService` blocks camera access whenever the display is physically turned off (`isUidVisible = 0`).
- **Camera motion detection works** while the screen is on or showing the **Screensaver** (including dimmed / deep-dimmed states).
- **Camera motion cannot wake a physically off screen** on Android 14–16. `v0.20.1` automatically stops CameraX on `SCREEN_OFF` and recovers it on `SCREEN_ON` so live streaming never stays frozen.

### 2. Best 24/7 Setup on AOSP / crDroid / LineageOS (Hybrid Mode)
Combine camera motion during screensaver with real display standby + an external Zigbee/mmWave PIR sensor in Home Assistant:
- In WallPanel: `appPreventSleep: false`, **Web/Clock Screensaver** after `60s` (`screenSaverDimValue: 50`, `screenSaverDeepDimMinutes: 0`), `cameraEnabled: true`, `cameraMotionWake: true`.
- In Android Display Settings: set **Screen timeout** to **`5–6 minutes`** (`1 min` dashboard + `4–5 min` screensaver before physical standby).
- In Home Assistant, wake the tablet via MQTT (and reload the dashboard only when waking from standby):
  ```yaml
  alias: WallPanel Tablet - Wake on PIR Motion
  mode: restart
  triggers:
    - trigger: state
      entity_id: binary_sensor.your_motion_sensor
      to: "on"
  actions:
    - action: mqtt.publish
      data:
        topic: "wallpanel/mywallpanel/command"
        payload: >-
          {% if is_state('binary_sensor.my_tablet_screen_on', 'off') %}
            {"wake": true, "wakeTime": 90, "reload": true}
          {% else %}
            {"wake": true, "wakeTime": 90}
          {% endif %}
  ```
- Since `v0.20.1`, a persistent `PARTIAL_WAKE_LOCK` + high-perf `WifiLock` keeps MQTT responsive even after 6+ hours of continuous standby.

### 3. Xiaomi HyperOS / MIUI Workaround
HyperOS aggressively kills background apps using the camera when the display is off (`ScreenOffCPUCheckKill`).
- **Recommended on stock HyperOS:** keep `appPreventSleep: true`, enable **Screensaver** + **2-Stage Deep Dim** (`screenSaverDeepDimMinutes: 5` → drops brightness to ~1% without changing your normal brightness), and disable **Face Detection**.
- **Long-term fix:** if your tablet supports a clean AOSP ROM (e.g. **crDroid**), switching eliminates OEM background kills completely.

### 4. Camera Tuning
- Keep **CameraX** (`useLegacyCamera: false`) with **`cameraRotate: 0`** (unlike legacy Camera1, CameraX auto-handles sensor orientation).
- Use **`640x480`** (balanced) or **`320x240`** (lower CPU).
- **`cameraMotionLeniency`:** lower value = higher sensitivity (`8–12` for dim rooms, `20` default).

### 5. Device Owner Note
Enable Device Owner on a clean/account-free tablet (`dpm set-device-owner ...`). Keep in mind that while Device Owner is active, Android may block adding OEM accounts (such as Xiaomi Account), OEM Unlocking, or normal app uninstallation until Device Owner is cleared.

---

## Home Assistant Examples

### Send a Pop-up Notification via MQTT
```yaml
service: mqtt.publish
data:
  topic: "wallpanel/mywallpanel/command"
  payload: >
    {
      "notify": {
        "id": "washer",
        "title": "Washing Machine Done",
        "message": "The laundry cycle has finished.",
        "icon": "washing_machine",
        "type": "success",
        "duration": 0,
        "sound": "none",
        "wake": true
      }
    }
```

### Add the Tablet Camera to Home Assistant (MJPEG)
In Home Assistant → **Settings → Devices & Services → Add Integration → MJPEG IP Camera**:
- **MJPEG URL:** `http://<tablet-ip>:2971/camera/stream`
- **Still Image URL:** `http://<tablet-ip>:2971/camera/snapshot`

---

## Building from Source (Docker — Recommended)

No local Java or Android SDK installation required. Build the included Docker image once and compile reproducible release APKs:

```bash
# 1. Build the builder image (JDK 17 + Android SDK 35)
docker build -t wallpanel-android-builder .

# 2. Build the release APK (automatically archived to ./releases/)
docker run --rm -u $(id -u):$(id -g) \
  -e GRADLE_USER_HOME=/workspace/.gradle-cache \
  -e ANDROID_USER_HOME=/workspace/.gradle-cache/.android \
  -e HOME=/workspace/.gradle-cache \
  -v "$(pwd):/workspace" \
  wallpanel-android-builder ./gradlew assembleRelease --no-daemon
```

### Custom Release Signing (Optional)
By default, `assembleRelease` signs with the debug keystore so local upgrades stay simple. To sign with your own release keystore, pass:

```bash
WALLPANEL_KEYSTORE_PATH=/path/to/release.keystore
WALLPANEL_KEYSTORE_PASSWORD=...
WALLPANEL_KEY_ALIAS=...
WALLPANEL_KEY_PASSWORD=...
```

See [CHANGELOG.md](CHANGELOG.md) for the complete version history, and [HOME_ASSISTANT_MQTT.md](HOME_ASSISTANT_MQTT.md) for the full MQTT command reference and ready-to-use Home Assistant automation examples.

---

## Credits & License

Licensed under the **[Apache License 2.0](LICENSE)**.

Original project & maintainers:
- [TheTimeWalker](https://github.com/TheTimeWalker/wallpanel-android)
- [ThanksMister](https://github.com/thanksmister/wallpanel-android)
- [quadportnick](https://github.com/WallPanel-Project/wallpanel-android) (original WallPanel / HomeDash)
