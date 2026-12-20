# WallPanel Android (Fork Modernizzato)

🇮🇹 **Italiano** | 🇬🇧 [English](README.md)

Un fork modernizzato e mantenuto di [TheTimeWalker/wallpanel-android](https://github.com/TheTimeWalker/wallpanel-android) per tablet Android 8–15 (SDK 35) — testato su Xiaomi HyperOS, dispositivi Android 13–15 e Waydroid, progettato per una profonda integrazione con **Home Assistant**.

> **Nota sul progetto originale:** Il repository `TheTimeWalker/wallpanel-android` è stato archiviato nel 2022. Questo fork aggiorna l'intera toolchain (Gradle 8.10, AGP 8.7, Kotlin 1.9, Java 17, Android SDK 35), risolve i problemi di compatibilità su Android moderno / HyperOS e aggiunge un pannello web di controllo remoto completo, controllo Home Assistant via MQTT Auto-Discovery, notifiche pop-up native, streaming MJPEG moderno e aggiornamenti OTA silenziosi tramite Device Owner.

---

## Screenshot (Pannello Web di Controllo Remoto)

Tutti gli screenshot qui sotto mostrano la Web UI offline integrata (`http://<ip-tablet>:2971`) con dati dimostrativi:

| Plance & Preset | Controlli & Audio |
| :---: | :---: |
| ![Plance](docs/screenshots/01-dashboards.jpg) | ![Controlli e Audio](docs/screenshots/02-controls-audio.jpg) |

| Notifiche Pop-up | Sistema, Diagnostica & OTA |
| :---: | :---: |
| ![Notifiche](docs/screenshots/03-notifications.jpg) | ![Sistema e OTA](docs/screenshots/07-system-ota.jpg) |

| Impostazioni — MQTT & Home Assistant | Impostazioni — Fotocamera & Movimento |
| :---: | :---: |
| ![Impostazioni MQTT](docs/screenshots/04-settings-mqtt.jpg) | ![Impostazioni Fotocamera](docs/screenshots/05-settings-camera.jpg) |

<details>
<summary>Altri screenshot (Impostazioni Generali)</summary>

![Impostazioni Generali](docs/screenshots/06-settings-general.jpg)

</details>

---

## Funzionalità principali

### Compatibilità Android moderno & HyperOS
- Supporta **Android 8.0+ (`minSdk 26`)**, compilato con **Android 15 (`compileSdk 35`, `targetSdk 34`)**.
- Rimossi Firebase/Crashlytics, LeakCanary in release, `RenderScript` e vecchie librerie deprecate.
- Risolti i problemi di Android 13–15: tipi di Foreground Service (`camera`, `dataSync`, `specialUse`), permesso `POST_NOTIFICATIONS`, `PendingIntent.FLAG_IMMUTABLE`, fullscreen immersivo con `WindowInsetsControllerCompat` e crash su `onTrimMemory` in HyperOS.

### Pannello Web di Controllo Remoto (`http://<ip-tablet>:2971`)
- Interfaccia web offline integrata direttamente nel tablet sulla porta `2971` (attiva di default), con **navigazione a sezioni nella barra superiore** (*Plance*, *Controlli & Audio*, *Notifiche*, *Impostazioni*, *Sistema & OTA*) e selettore lingua automatico **EN / IT**.
- Controllo completo in tempo reale: cambio URL, gestione **Preset Plance** persistenti, ricarica, svuota cache, luminosità, volume multimediale reale di sistema, fullscreen, tema scuro, zoom, sveglia/screensaver e test TTS.
- Editor completo delle **Additional Settings** (MQTT, HTTP/MJPEG, Fotocamera/Movimento/Volto/QR, Sensori, Schermo/Screensaver, Generale e toggle PIN impostazioni) con applicazione immediata a caldo.
- REST API con CORS abilitato: `GET /api/state`, `POST /api/command`, `GET/POST /api/dashboards`, `GET/POST /api/settings`, `POST /api/notify`, `POST /api/notify/clear`, `POST /api/system/*`, `POST /api/ota/*`.

### Integrazione profonda Home Assistant (MQTT Auto-Discovery)
- Crea automaticamente entità native su Home Assistant (`select`, `text`, `number`, `switch`, `button`, `binary_sensor`, `sensor`) per:
  - Selettore plance salvate (`select.dashboard_preset`) e cambio URL (`text`)
  - Luminosità, volume di sistema, zoom, fullscreen, tema scuro, screensaver, fotocamera
  - Batteria, stato ricarica, Wi-Fi RSSI, sensori luce/temperatura/pressione, rilevamento movimento/volto/QR
  - Conteggio notifiche pop-up attive e pulsante Chiudi tutte
  - Stato Device Owner e pulsanti Riavvia App, Blocca Schermo e Riavvia Tablet

### Notifiche Pop-up Native per Smart Home
- Banner overlay a schermo (in alto, al centro o in basso) ideali per elettrodomestici (lavatrice, asciugatrice, lavastoviglie), campanello o allarmi.
- Supporta sostituzione/impilamento per `id`, orario `HH:mm`, 16 icone integrate, stili colore, modalità persistente (`duration: 0`) o chiusura automatica con barra di avanzamento, sveglia schermo, suono/TTS opzionali e pulsanti azione cliccabili (es. *Apri Telecamera*).
- Attivabili via REST (`POST /api/notify`) o MQTT (`<baseTopic>command` con `notify` / `clearNotify`).

### Sintesi Vocale (TTS) affidabile su Android 11+
- Aggiunta la visibilità `<queries>` per i motori TTS su Android 11+ (`com.google.android.tts`, eSpeak NG, ecc.).
- Riscritto `TextToSpeechModule` su Main Looper con coda messaggi, `AudioAttributes` su `STREAM_MUSIC`, fallback lingua e diagnostica live `ttsReady` / `ttsStatus` in `/api/state`.

### Streaming Fotocamera MJPEG moderno & Snapshot
- Sostituita la vecchia pipeline `RenderScript` + `AsyncTask` con `android.graphics.YuvImage` nativo e rotazione tramite `DisplayManager` su executor dedicato.
- Risolto il blocco `Max streams exceeded` grazie alla chiusura automatica dei socket disconnessi e alla sostituzione del client più vecchio.
- Espone sia **`GET /camera/stream`** (`multipart/x-mixed-replace; boundary=jpgboundary`) sia **`GET /camera/snapshot`** (`image/jpeg`).

### Device Owner: Riavvio remoto, Blocco & Aggiornamenti OTA silenziosi
- Include `DeviceAdminReceiver` (`xyz.wallpanel.app/.admin.WallPanelAdminReceiver`) e riavvio automatico dell'app al termine di un aggiornamento (`ACTION_MY_PACKAGE_REPLACED`).
- Attivando una sola volta Device Owner via ADB, sblocca:
  - **Riavvio completo del tablet** e **Blocco schermo** dal pannello web, REST API o Home Assistant.
  - **Aggiornamenti APK OTA silenziosi** direttamente dal browser (`POST /api/ota/upload` o `POST /api/ota/url`) — senza dover più toccare fisicamente il tablet a muro.

---

## Avviso di sicurezza

> [!WARNING]
> Il server HTTP locale sulla porta **`2971`** **non** prevede autenticazione. È pensato esclusivamente per **reti domestiche locali fidate (LAN)** dietro il proprio router/firewall. Non esporre mai la porta `2971` direttamente su Internet.

---

## Avvio rapido

1. Scarica l'ultimo APK dalla sezione **Releases** (oppure compilalo localmente con Docker — vedi sotto) e installalo sul tuo tablet Android 8.0+.
2. Apri WallPanel e concedi i permessi richiesti (Fotocamera, Notifiche, Mostra sopra altre app, Modifica impostazioni di sistema).
3. Apri `http://<ip-tablet>:2971` da qualsiasi browser nella tua rete locale per configurare URL di Home Assistant, broker MQTT, preset delle plance, fotocamera e impostazioni avanzate.

---

## Attivazione Device Owner (Opzionale — per Riavvio e OTA silenzioso)

Android permette di impostare un Device Owner solo quando **non ci sono account utente** (Google, Xiaomi, ecc.) configurati sul dispositivo (es. dopo un ripristino ai dati di fabbrica o dopo averli rimossi temporaneamente). Una volta attivato, potrai riaggiungere l'account Google per gli aggiornamenti di Play Store e WebView.

1. Abilita **Opzioni sviluppatore → Debug USB** sul tablet.
2. Installa WallPanel e aprilo una volta.
3. Collega il tablet via USB (o ADB wireless) ed esegui dal PC:
   ```bash
   adb shell dpm set-device-owner xyz.wallpanel.app/.admin.WallPanelAdminReceiver
   ```
4. Verifica su `http://<ip-tablet>:2971` nella sezione **Sistema & OTA** che **Device Owner: ATTIVO** sia verde.

---

## Esempi Home Assistant

### Inviare una notifica Pop-up via MQTT
```yaml
service: mqtt.publish
data:
  topic: "wallpanel/mywallpanel/command"
  payload: >
    {
      "notify": {
        "id": "lavatrice",
        "title": "Lavatrice terminata",
        "message": "Il ciclo di lavaggio è finito.",
        "icon": "washing_machine",
        "type": "success",
        "duration": 0,
        "sound": "none",
        "wake": true
      }
    }
```

### Aggiungere la fotocamera del tablet su Home Assistant (MJPEG)
In Home Assistant → **Impostazioni → Dispositivi e servizi → Aggiungi integrazione → Telecamera IP MJPEG**:
- **URL MJPEG:** `http://<ip-tablet>:2971/camera/stream`
- **URL immagine statica:** `http://<ip-tablet>:2971/camera/snapshot`

---

## Compilazione da sorgenti (Docker — Consigliato)

Non è necessario installare Java o Android SDK sul PC. Compila l'immagine Docker inclusa una sola volta e genera APK riproducibili:

```bash
# 1. Crea l'immagine di build (JDK 17 + Android SDK 35)
docker build -t wallpanel-android-builder .

# 2. Compila l'APK release (archiviato automaticamente in ./releases/)
docker run --rm -u $(id -u):$(id -g) \
  -e GRADLE_USER_HOME=/workspace/.gradle-cache \
  -e ANDROID_USER_HOME=/workspace/.gradle-cache/.android \
  -e HOME=/workspace/.gradle-cache \
  -v "$(pwd):/workspace" \
  wallpanel-android-builder ./gradlew assembleRelease --no-daemon
```

### Firma APK personalizzata (Opzionale)
Di default `assembleRelease` firma con la debug keystore per semplificare gli aggiornamenti locali. Per firmare con una tua release keystore, imposta:

```bash
WALLPANEL_KEYSTORE_PATH=/percorso/release.keystore
WALLPANEL_KEYSTORE_PASSWORD=...
WALLPANEL_KEY_ALIAS=...
WALLPANEL_KEY_PASSWORD=...
```

Consulta [CHANGELOG.md](CHANGELOG.md) per la cronologia completa delle versioni e [HOME_ASSISTANT_MQTT.md](HOME_ASSISTANT_MQTT.md) per il riferimento completo ai comandi MQTT ed esempi pronti di automazioni Home Assistant.

---

## Crediti & Licenza

Rilasciato sotto **[Apache License 2.0](LICENSE)**.

Progetto originale e manutentori precedenti:
- [TheTimeWalker](https://github.com/TheTimeWalker/wallpanel-android)
- [ThanksMister](https://github.com/thanksmister/wallpanel-android)
- [quadportnick](https://github.com/WallPanel-Project/wallpanel-android) (WallPanel / HomeDash originale)
