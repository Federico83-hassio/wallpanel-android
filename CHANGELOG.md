# Changelog — WallPanel (Mi Pad 5 / HyperOS Personal Edition)

Ogni build viene archiviata in `releases/` con nome `WallPanel-v<versionName>-<versionCode>.apk` e taggata in git su branch `mipad5`.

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
