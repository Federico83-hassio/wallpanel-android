# Changelog — WallPanel Android (Modernized Fork)

Every release APK is archived in `releases/` as `WallPanel-v<versionName>-<versionCode>.apk` and tagged in git.

---

## v0.20.1 (`versionCode: 20102`) — 2026-12-28
**APK:** `releases/WallPanel-v0.20.1-20102.apk`

### Reliability, Power & Android 14–16 Camera Recovery
- **Persistent CPU & High-Perf Wi-Fi Locks (`WallPanelService.kt`)**:
  - Added a persistent `PowerManager.PARTIAL_WAKE_LOCK` (`wallPanel:cpuWakeLock`) alongside the temporary screen wake lock so Linux deep-suspend cannot freeze MQTT keepalive timers during multi-hour screen-off standby.
  - Upgraded `WifiLock` from deprecated `WIFI_MODE_FULL` to `WIFI_MODE_FULL_HIGH_PERF` (automatically promoted to low-latency on Android 16) so incoming MQTT wake commands respond reliably.
- **Android 14–16 CameraX Auto-Recovery (`CameraReader.kt`, `WallPanelService.kt`)**:
  - Cleanly stops CameraX on `ACTION_SCREEN_OFF` (Android 14+) and restarts it automatically on `ACTION_SCREEN_ON` / `ACTION_USER_PRESENT` instead of leaving evicted zombie sessions.
  - Added `lastFrameElapsedMs` / `isFrameStale(5000ms)` tracking: `GET /camera/stream` and `GET /camera/snapshot` now auto-heal stale camera sessions on demand.
- **Field-verified 53h+ soak test:** Tested continuously on Xiaomi Pad 5 (`nabu`) running **crDroid 12.14 (Android 16)** with hybrid screensaver + real standby + external Zigbee PIR MQTT wake — zero crashes, zero ANRs, live MJPEG stream verified advancing after wake.

---

## v0.20.0 (`versionCode: 20016`) — 2026-12-23
**APK:** `releases/WallPanel-v0.20.0-20016.apk`

### New Camera Engine & Reliability
- **AndroidX CameraX 1.4.1 (`CameraReader.kt`, `LiveCameraActivity.kt`, `build.gradle`)**:
  - Replaced legacy `Camera1` + `play-services-vision` `CameraSource` default pipeline with **CameraX `ImageAnalysis`** (`STRATEGY_KEEP_ONLY_LATEST`) and live `PreviewView` in *Camera Test*.
  - Hardware FPS cap via `Camera2Interop.Extender` (picks the lowest supported sensor FPS range), reusable Y-plane luma buffer, and sub-sampled luminance check for lower CPU usage.
  - **Live resolution selector (`cameraResolution`):** switch between `320x240` (Low CPU), `640x480` (Balanced, default), and `1280x720` (HD) straight from *Settings → Camera* or `POST /api/settings` with hot-reload.
  - **Optional Legacy Camera1 toggle (`useLegacyCamera`):** switchable in *Settings → Camera* (`LegacyCamera1Reader.kt`) with matching `CameraSourcePreview` support.
  - *Note:* CameraX automatically handles sensor rotation (`cameraRotate: 0` is recommended instead of `-180` used by legacy Camera1).
- **Critical MJPEG / Snapshot Buffer-Reuse Fix (`WallPanelService.kt`)**:
  - Fixed `AndroidAsync` reclaiming and overwriting `latestJpegFrame` with incoming HTTP request buffers by using `copyOf()` on frame storage and writes.

### Pop-up Notifications, Screensaver & Diagnostics
- **Snapshot Image & MQTT Action Buttons in Pop-ups (`PopupNotificationManager.kt`, `item_popup_notification.xml`, `remote_panel.html`)**:
  - Added `imageUrl` (alias `image`) with async download, `inSampleSize` downscaling (`<= 1280px`), rounded corners, and self-signed HTTPS support following `ignoreSSLErrors`.
  - Added `actionEvent` and optional second emerald button (`action2Label` / `action2Event`) publishing to `<baseTopic>event/notify`.
- **Native 2-Stage Screensaver Deep Dim (`ScreenUtils.kt`, `BaseBrowserActivity.kt`, `Configuration.kt`, `remote_panel.html`)**:
  - Added `screenSaverDeepDimMinutes` (`0` = off) to drop brightness to ~1% (`2/255`) after N continuous minutes in screensaver without overwriting the saved normal brightness.
  - Updating `screenSaverDimValue` via `/api/settings` now immediately recalculates `screenScreenSaverBrightness`.
- **Remote Exit History (`WallPanelService.kt`, `remote_panel.html`)**:
  - Added `GET /api/exit-info` (`ActivityManager.getHistoricalProcessExitReasons`, Android 11+) and a collapsible **Process Exit History** card in *System & OTA* with zero background CPU.
- **WebView Screen-Off Pause & Default Home (`BrowserActivityNative.kt`, `donottranslate.xml`)**:
  - Calls `webView.onPause()` / `onResume()` with Activity lifecycle to cut background dashboard CPU while screen is off.
  - Updated default launch URL for fresh installs to `https://github.com/Federico83-hassio/wallpanel-android`.
  - Beta builds now include `versionBuild` in `versionName` (e.g. `0.20.16-beta`) while stable releases keep clean semver (`0.20.0`).

---

## v0.19.2 (`versionCode: 19204`) — 2026-12-20
**APK:** `releases/WallPanel-v0.19.2-19204.apk`

### Fix & Improvements
- **Xiaomi HyperOS / MIUI Permission Self-Check (`MiuiPermissions.kt`, `WallPanelService.kt`, `BrowserActivityNative.kt`, `remote_panel.html`)**:
  - Detects Xiaomi-specific AppOps reset after app updates that break wake-on-motion: *Show on lock screen* (`10020`), *Display pop-up windows while running in background* (`10021`), and informational *Autostart* (`10008`).
  - Shown in `diagnostics` of `GET /api/state` and in the web *Tablet Health & Permissions Check* (only on Xiaomi/Redmi/POCO devices).
  - Guided setup prompt opens Xiaomi's *Other permissions* editor directly for lock-screen and background-popup permissions (dropping Autostart from the blocking prompt since HyperOS tablets hide WallPanel from that list) and re-checks automatically on resume.
  - Confirmed 15h+ continuous standby stability on Mi Pad 5 with `Face Detection` disabled (`cameraMotionWake` + `350ms` throttling).

---

## v0.19.1 (`versionCode: 19101`) — 2026-12-19
**APK:** `releases/WallPanel-v0.19.1-19101.apk`

### Improvements
- **Zero-Hassle Guided Permissions & Live Health Checklist (`BrowserActivityNative.kt`, `WallPanelService.kt`, `DeviceOwnerManager.kt`, `remote_panel.html`)**:
  - Added `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` and a 1-tap guided setup prompt on first launch when *Display over other apps*, *Modify system settings*, or *Battery optimization exemption* is missing.
  - Device Owner now auto-grants `CAMERA` and `POST_NOTIFICATIONS` on startup and wakes the screen on OTA completion (`OtaUpdateReceiver.kt`) so foreground camera access stays active after updates.
  - Added live `diagnostics` object to `GET /api/state` and a **Tablet Health & Permissions Check** dashboard in *System & OTA* (`remote_panel.html`) showing all 9 critical permissions and service states at a glance.
  - Added automatic camera recovery on `ACTION_SCREEN_ON` after `onCameraError()`.

---

## v0.19.0 (`versionCode: 19001`) — 2026-12-19
**APK:** `releases/WallPanel-v0.19.0-19001.apk`

### New Features
- **1-Click GitHub Releases Update Check & Silent OTA (`WallPanelService.kt`, `remote_panel.html`)**:
  - Added `GET /api/ota/check` endpoint querying the latest GitHub Release and comparing semantic versions.
  - Added **Check GitHub Updates** button in *System & OTA* with 1-click silent installation via Device Owner (`POST /api/ota/url`).
- **JSON Configuration Backup & Restore (`remote_panel.html`)**:
  - Added **Export JSON** and **Import JSON** buttons in *Settings* to back up and restore all settings and dashboard presets in one file.
- **Automatic Screen-Off CPU Power Saving (`MotionDetector.kt`, `CameraReader.kt`, `WallPanelService.kt`)**:
  - Automatically throttles `MotionDetector` frame analysis to ~3 checks/second (`350ms` interval) when the display is off, reducing standby CPU usage by ~70% to prevent OEM background kills (such as HyperOS `ScreenOffCPUCheckKill`) while keeping full-speed detection when awake.

---

## v0.18.3 (`versionCode: 18301`) — 2026-12-19
**APK:** `releases/WallPanel-v0.18.3-18301.apk`

### Fix
- **Eliminated ANR Freezes Under Continuous Camera / Screen Events (`CameraReader.kt`, `WallPanelService.kt`)**:
  - **On-demand MJPEG encoding:** `StreamingDetector` now encodes NV21 frames to JPEG/Bitmap only when at least one `/camera/stream` client is connected (or when `/camera/snapshot` requests a frame), eliminating continuous background JPEG/Bitmap CPU load when idle.
  - **Debounced `turnScreenOnNow`:** Added a 2-second cooldown on `startActivity` wake triggers so high-FPS motion/face callbacks cannot flood the Activity manager and cause `FocusEvent` ANRs.
  - **Non-blocking `screenStateReceiver`:** Deferred `publishApplicationState(force = true)` via `wakeScreenHandler.post` so `SCREEN_ON`/`SCREEN_OFF` broadcasts return immediately without risking broadcast ANRs.

---

## v0.18.2 (`versionCode: 18201`) — 2026-12-19
**APK:** `releases/WallPanel-v0.18.2-18201.apk`

### Fix
- **Reliable Display Wake from Screen-Off (`WallPanelService.kt`, `BaseBrowserActivity.kt`)**:
  - Replaced single-shot `FULL_WAKE_LOCK` check with a non-reference-counted `SCREEN_BRIGHT_WAKE_LOCK | ACQUIRE_CAUSES_WAKEUP | ON_AFTER_RELEASE` helper (`turnScreenOnNow`) that releases and re-acquires cleanly so `ACQUIRE_CAUSES_WAKEUP` always fires.
  - When the display is physically off on Android 10–15 / HyperOS, `turnScreenOnNow` also brings `BrowserActivityNative` to the front (`setTurnScreenOn(true)` + `setShowWhenLocked(true)`), guaranteeing physical display wake from `wake`, pop-up notifications, motion, and face detection.
  - Moved `LocalBroadcastManager` receiver registration in `BaseBrowserActivity` from `onResume`/`onPause` to `onCreate`/`onDestroy` so commands and pop-up notifications are no longer dropped while the screen is off.

---

## v0.18.1 (`versionCode: 18101`) — 2026-12-18
**APK:** `releases/WallPanel-v0.18.1-18101.apk`

### Fix
- **SSL Error Crash (`InternalWebClient.kt`)**: Fixed an upstream `UninitializedPropertyAccessException: lateinit property dialogUtils has not been initialized` crash when loading HTTPS dashboards with self-signed/untrusted certificates. When `ignoreSSLErrors` is enabled, `handler.proceed()` is now called directly; when disabled, a native `AlertDialog.Builder` prompt is shown safely.

---

## v0.18.0 (`versionCode: 18001`) — 2026-12-18
**APK:** `releases/WallPanel-v0.18.0-18001.apk`

### Highlights
- **Redesigned Web Remote Control Panel (`remote_panel.html`)**:
  - Replaced the long vertical scroll layout with a **sticky header and top navigation bar** switching between 5 clean sections: **Dashboards**, **Controls & Audio**, **Notifications** (with live active notification badge), **Settings**, and **System & OTA**.
  - Added full **English / Italian (EN / IT)** localization with automatic browser-language detection and a top-bar language switch persisted in `localStorage`.
- **Generalist Public Distribution**:
  - Removed device-specific version suffixes (`v0.18.0` instead of `-mipad5`) and placeholder defaults (`wallpanel/mywallpanel/`, `WallPanel Tablet`).
  - Added optional environment-variable release signing in `WallPanelApp/build.gradle` and GitHub Actions CI/CD workflow (`.github/workflows/build-release.yml`).

---

## v0.17.1-mipad5 (`versionCode: 17101`) — 2026-12-18
**APK:** `releases/WallPanel-v0.17.1-mipad5-17101.apk`

### Fix
- **Streaming Fotocamera MJPEG su Android 13–15 / HyperOS (`CameraReader.kt`, `WallPanelService.kt`)**:
  - Sostituito il vecchio `RenderScript` + `AsyncTask` + `windowService.defaultDisplay` (che fallivano su Android 12+/13+ bloccando per sempre `bitmapComplete = false`) con `android.graphics.YuvImage` nativo, `DisplayManager` e `ExecutorService` con `try/finally`.
  - Risolto il blocco **`Max streams exceeded`**: pulizia automatica dei socket disconnessi tramite `setClosedCallback`, sostituzione del client più vecchio se si raggiunge il limite, scrittura thread-safe su `socket.server.post` e header standard `boundary=jpgboundary` compatibile con Chrome/Firefox/Home Assistant.
  - Aggiunto endpoint **`GET /camera/snapshot`** (restituisce subito l'ultimo fotogramma `image/jpeg`, comodo per Home Assistant e test rapidi) con link nel tab *HTTP & MJPEG* del Pannello Web.

---

## v0.17.0-mipad5 (`versionCode: 17001`) — 2026-12-18
**APK:** `releases/WallPanel-v0.17.0-mipad5-17001.apk`

### Novità
- **Supporto Device Owner & Controllo Remoto di Sistema** (`WallPanelAdminReceiver`, `DeviceOwnerManager`, `OtaUpdateReceiver`, `PackageReplacedReceiver`):
  - **Riavvio reale del tablet** (`DevicePolicyManager.reboot()`) via `/api/system/reboot`, MQTT `{"reboot": true}` e pulsante nativo Home Assistant `button.reboot_tablet`.
  - **Blocco/spegnimento schermo reale** (`lockNow()`) via `/api/system/lock`, MQTT `{"lockScreen": true}` e pulsante HA `button.lock_screen`.
  - **Riavvio app WallPanel** via `/api/system/restart-app`, MQTT `{"restartApp": true}` e pulsante HA `button.restart_app` (funziona anche senza Device Owner).
  - **Aggiornamento APK OTA silenzioso dal browser** (`POST /api/ota/upload` con streaming diretto su file a zero consumo RAM + `POST /api/ota/url` / MQTT `otaUrl`) con **riavvio automatico di WallPanel** al termine (`ACTION_MY_PACKAGE_REPLACED`).
  - Sezione dedicata **Sistema, Riavvio & Aggiornamento OTA** nel Pannello Web (`http://<ip>:2971`) con badge stato Device Owner, progress bar upload APK e guida comando `dpm set-device-owner`, più `binary_sensor.device_owner` in Home Assistant Discovery.

---

## v0.16.2-mipad5 (`versionCode: 16201`) — 2026-12-18
**APK:** `releases/WallPanel-v0.16.2-mipad5-16201.apk`

### Fix
- **Home Assistant `select.dashboard_preset` (`Invalid option: 'Custom'`)**: inclusa `"Custom"` tra le opzioni valide del discovery MQTT (evitando errori nei log di HA quando la dashboard fa redirect o si visita un URL temporaneo non salvato nei preset).

---

## v0.16.1-mipad5 (`versionCode: 16101`) — 2026-12-18
**APK:** `releases/WallPanel-v0.16.1-mipad5-16101.apk`

### Fix
- **PIN Impostazioni attivato per errore dal Pannello Web**: aggiunto il flag esplicito `requireSettingsPin` (**Richiedi PIN per aprire Impostazioni**, nel tab *Generale & Pulsante*), così salvare altre impostazioni dal Pannello Web non attiva mai il blocco PIN se non esplicitamente richiesto, e puoi disattivarlo/attivarlo a piacere da remoto.

---

## v0.16.0-mipad5 (`versionCode: 16001`) — 2026-12-17
**APK:** `releases/WallPanel-v0.16.0-mipad5-16001.apk`

### Novità
- **Additional Settings completi nel Pannello Web HTTP e in `/api/settings`** (organizzati in 6 tab):
  - **MQTT & Home Assistant**: abilita MQTT, broker, porta, versione (`5.0`/`3.1.1`), TLS, base topic, client ID, username, password, HA Discovery, discovery topic, nome dispositivo, entità legacy — con **riconnessione a caldo** immediata al salvataggio.
  - **HTTP & MJPEG**: porta HTTP, REST API, streaming MJPEG, max stream e link diretto a `/camera/stream`.
  - **Fotocamera / Movimento / Volto / QR**: selezione fotocamera rilevata, FPS, rotazione, rilevamento movimento (wake, bright, reset, leniency, min luma), volto (wake, dimensione, rotazione), QR code — con riavvio a caldo della fotocamera.
  - **Sensori**: abilita sensori MQTT, frequenza invio e badge live dei sensori hardware rilevati sul dispositivo.
  - **Schermo & Screensaver** + **Generale & Pulsante Impostazioni**: avvio al boot, accelerazione hardware, barra caricamento, user agent, rotazione immagini screensaver, PIN 4 cifre e posizione/trasparenza/visibilità pulsante impostazioni (applicata live).
- Fix minore in `MQTTModule.kt`: corretta la pulizia di `mqtt3Service` durante il cambio versione MQTT `3.1.1 ↔ 5.0`.

---

## v0.15.1-mipad5 (`versionCode: 15101`) — 2026-12-17
**APK:** `releases/WallPanel-v0.15.1-mipad5-15101.apk`

### Fix
- **Text-to-Speech (TTS) su Android 11–15 / HyperOS**:
  - Aggiunto `<queries>` in `AndroidManifest.xml` per `android.intent.action.TTS_SERVICE` (obbligatorio con `targetSdk >= 30` per collegarsi al motore vocale di sistema) e per `ACTION_MAIN`/`CATEGORY_LAUNCHER` (necessario per `launchApp`).
  - Riscritto `TextToSpeechModule.kt` sul Main Looper con coda messaggi in attesa di init, `AudioAttributes` su `STREAM_MUSIC`, fallback lingua automatico (`default → it → en_US → en`) e retry automatico.
  - Esposti `ttsReady` e `ttsStatus` in `/api/state` e nel Pannello Web per diagnosticare subito se il motore vocale è attivo o assente (es. su Waydroid vanilla senza motore TTS).

---

## v0.15.0-mipad5 (`versionCode: 15001`) — 2026-12-17
**APK:** `releases/WallPanel-v0.15.0-mipad5-15001.apk`

### Novità
- **Notifiche Pop-up Smart Home a schermo** (`PopupNotificationManager` + `item_popup_notification.xml`):
  - Card sovrapposte alla plancia in 3 posizioni (`top`, `center` con overlay dim, `bottom`), leggibili da lontano su tablet a muro.
  - Supporto completo a `id`/tag (stack di più notifiche contemporanee e aggiornamento/chiusura selettiva per `id`), `title`, `message`, `timestamp` automatico `HH:mm`, `icon` (16 icone smart-home predefinite tra cui lavatrice, lavastoviglie, asciugatrice, forno, campanello, porta, acqua, energia, o qualsiasi emoji), `type`/colore (`success`, `info`, `warning`, `alert`, `purple` o hex), `duration` (`0` = persistente fino al tocco su **Fatto**, oppure `>0` s con barra countdown animata), `sound` (`chime`/`alert`/`none`), `wake`, `speak` (TTS) e pulsante azione opzionale (`actionLabel` + `actionUrl`).
  - Nuovi endpoint REST `POST /api/notify` e `POST /api/notify/clear`, comandi JSON `notify` e `clearNotify`, evento MQTT `event/notify` alla conferma/chiusura e nuove entità HA Discovery (`sensor.active_notifications`, `button.clear_notifications`).
  - Sezione **Notifiche Pop-up** nel Pannello Web (`http://<ip>:2971`) con lista pop-up attivi, 5 pulsanti di test rapido 1-click (*Lavatrice*, *Lavastoviglie*, *Asciugatrice*, *Campanello*, *Allarme*) ed esempio YAML per Home Assistant.

---

## v0.14.1-mipad5 (`versionCode: 14101`) — 2026-12-17
**APK:** `releases/WallPanel-v0.14.1-mipad5-14101.apk`

### Fix
- **Server HTTP porta 2971 (`ERR_CONNECTION_REFUSED`)**: rimossa la route wildcard invalida `addAction("*", "*")` in `WallPanelService.startHttp()` che sollevava `PatternSyntaxException` (`^*`) su Android moderno prima di chiamare `listen(2971)`.
- **Servizio HTTP attivo anche in Impostazioni**: `BrowserActivityNative.openSettings()` non spegne più `WallPanelService` all'apertura delle Impostazioni; il servizio si riavvia solo al ritorno alla dashboard per applicare eventuali modifiche.
- **Rilevamento IP su Waydroid/Ethernet**: `HttpSettingsFragment` ora legge l'IPv4 dalle `NetworkInterface` reali anziché solo da `WifiManager`.
- **Versioning automatico**: naming automatico degli APK in Gradle (`WallPanel-v<versionName>-<versionCode>.apk`), copia automatica in `releases/`, branch `mipad5`, tag git e `CHANGELOG.md`.

---

## v0.14.0-mipad5 (`versionCode: 14001`) — 2026-12-17
### Novità
- **Pannello Web di Controllo Remoto integrato** (`http://<ip-tablet>:2971/`, asset `remote_panel.html`) con stato live, cambio URL al volo, salvataggio Home URL, gestione preset plance, slider luminosità/volume/zoom, toggle rapidi, TTS, Alert, Toast, avvio app esterne, JS eval e modifica impostazioni remote.
- **API REST estese** con CORS: `GET /`, `GET /api/state`, `POST /api/command`, `GET/POST /api/dashboards`, `GET/POST /api/settings` (abilitate di default su nuove installazioni).
- **Home Assistant MQTT Auto-Discovery nativo**: entità controllabili `select` (preset plance), `text` (URL, Home URL, TTS, Alert), `number` (Luminosità, Volume, Zoom), `switch` (Wake, Screensaver, Camera, Fullscreen, Dark Theme, Prevent Sleep), `button` (Reload, Relaunch, Clear Cache, Wake, Clear Alert, Go Back, Settings), `binary_sensor` (`Screen On` con receiver di sistema reale) e `sensor` (`Current URL`, `IP Address`, `Wi-Fi Signal`), con `state` pubblicato retained.
- **Volume di sistema reale** (`AudioManager.STREAM_MUSIC`) e **luminosità finestra** immediata anche senza `WRITE_SETTINGS`.
- Fix: spegnere la fotocamera via API/MQTT non spegne più il server HTTP.

---

## v0.13.0-mipad5 (`versionCode: 13001`) — 2026-12-17
### Modernizzazione base & Compatibilità Android 13–15 / HyperOS
- Aggiornati Gradle `8.10.2`, AGP `8.7.3`, Kotlin `1.9.25`, Java `17`, `compileSdk 35`, `targetSdk 34`, `minSdk 26`.
- Aggiornate tutte le dipendenze AndroidX, Dagger `2.52`, HiveMQ MQTT `1.3.3`, Glide `4.16.0`, Timber `5.0.1`; rimossi Firebase/Crashlytics, LeakCanary in release, MultiDex, `android-retrofix` e librerie inutilizzate.
- Fix crash `onTrimMemory` su livelli OEM HyperOS (`WallPanel.kt`).
- Fix `PendingIntent.FLAG_IMMUTABLE` in `AppExceptionHandler.kt`.
- Aggiunto permesso runtime `POST_NOTIFICATIONS` (Android 13+) e `FOREGROUND_SERVICE_SPECIAL_USE` (Android 14+).
- Rimossa richiesta `READ_EXTERNAL_STORAGE` deprecato in `CameraSettingsFragment.kt` e fix NPE in `LiveCameraActivity.kt`.
- Corretta mappatura permessi WebView (`RECORD_AUDIO` / `CAMERA`).
- Fullscreen moderno (`WindowInsetsControllerCompat`), lockscreen moderno (`setShowWhenLocked` / `setTurnScreenOn`), `ConnectionLiveData` su `ConnectivityManager.NetworkCallback`, `SensorReader` su `SENSOR_DELAY_NORMAL`.
- Aggiunto `Dockerfile` con JDK 17 + Android SDK 35 per build locali riproducibili.
