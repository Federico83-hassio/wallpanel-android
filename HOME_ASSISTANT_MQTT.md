# Home Assistant & MQTT Automation Guide

Complete reference, best practices, and ready-to-use **Home Assistant** YAML examples for **WallPanel Android** (`v0.18+`).

> All examples assume `Base Topic` is set to `wallpanel/mywallpanel/` (the default). Replace `wallpanel/mywallpanel/` with your tablet's configured `mqttBaseTopic`.

---

## 1. MQTT Topics Overview

| Direction | Topic | Payload |
| --- | --- | --- |
| HA → Tablet | `wallpanel/mywallpanel/command` | JSON object with one or more commands |
| Tablet → HA | `wallpanel/mywallpanel/state` | Retained JSON with `screenOn`, `brightness`, `volume`, `battery`, `dashboard`, `activeNotifications`, `ttsReady`, `deviceOwner`, etc. |
| Tablet → HA | `wallpanel/mywallpanel/event/notify` | JSON emitted when a user taps **Done** / dismisses a pop-up (`{"id":"...","title":"...","action":"dismissed","timestamp":"11:45"}`) |
| Tablet → HA | `wallpanel/mywallpanel/sensor/motion` | `{"value": true/false}` |
| Tablet → HA | `wallpanel/mywallpanel/sensor/face` | `{"value": true/false}` |
| Tablet → HA | `wallpanel/mywallpanel/sensor/qrcode` | `{"value": "..."}` |
| Tablet → HA | `wallpanel/mywallpanel/sensor/<type>` | Device sensors (`battery`, `light`, `temperature`, `pressure`, `magneticField`) |

---

## 2. MQTT Auto-Discovery (Zero Manual Config)

Enable **Home Assistant Discovery** in WallPanel (`http://<tablet-ip>:2971` → **Settings → MQTT & Home Assistant**). Home Assistant automatically creates native entities for your tablet:

- **Controls:** `select.dashboard_preset`, `text.url`, `text.launch_url`, `number.brightness`, `number.volume`, `number.zoom`, `switch.fullscreen`, `switch.dark_theme`, `switch.screensaver`, `switch.prevent_sleep`, `switch.camera`
- **Buttons:** `button.reload`, `button.relaunch_home`, `button.wake_screen`, `button.clear_cache`, `button.clear_notifications`, `button.restart_app`, `button.lock_screen` *(Device Owner)*, `button.reboot_tablet` *(Device Owner)*
- **Sensors:** `sensor.battery`, `binary_sensor.charging`, `binary_sensor.screen_on`, `binary_sensor.device_owner`, `sensor.active_notifications`, `sensor.wifi_rssi`, plus hardware sensors (`light`, `motion`, `face`, `qrcode`)

---

## 3. All Supported MQTT Commands (`wallpanel/mywallpanel/command`)

You can combine multiple keys in a single JSON payload:

```json
{
  "wake": true,
  "wakeTime": 30,
  "brightness": 180,
  "volume": 60,
  "screensaver": false,
  "dashboard": "Cameras",
  "speak": "Someone is at the front door"
}
```

### Navigation & Dashboard
- `"url": "https://..."` — Open URL temporarily
- `"launchUrl": "https://..."` — Change & save Home launch URL
- `"dashboard": "Cameras"` *(or index `0`, `1`...)* — Switch to a saved dashboard preset
- `"relaunch": true` — Return to Home launch URL
- `"reload": true` — Reload current page
- `"goBack": true` / `"goForward": true` — WebView history navigation
- `"clearCache": true` — Clear WebView cache
- `"eval": "document.location.reload()"` — Run JavaScript in dashboard

### Display, Audio & Sensors
- `"wake": true` / `false` — Wake screen (optional `"wakeTime": 60` in seconds)
- `"screensaver": true` / `false` — Show or hide screensaver
- `"brightness": 1..255` — Screen brightness
- `"volume": 0..100` — System media volume (`STREAM_MUSIC`)
- `"zoom": 50..200` — WebView zoom percentage
- `"fullscreen": true` / `false` — Immersive fullscreen
- `"darkTheme": true` / `false` — Dark theme
- `"preventSleep": true` / `false` — Keep screen always on
- `"camera": true` / `false` — Enable/disable camera & detectors
- `"speak": "Hello"` — Speak text using Android TTS
- `"audio": "https://.../chime.mp3"` — Play audio URL
- `"toast": "Saved!"` / `"alert": "Message"` / `"clearAlert": true`

### Pop-up Notifications
- `"notify": { ... }` — Show rich on-screen pop-up (see Section 4)
- `"clearNotify": "washer"` *(or `true` to dismiss all)* — Dismiss pop-up(s)

### System & Device Owner
- `"restartApp": true` — Restart WallPanel app
- `"lockScreen": true` — Turn screen off / lock *(requires Device Admin/Owner)*
- `"reboot": true` — Reboot tablet *(requires Device Owner)*
- `"otaUrl": "http://.../WallPanel.apk"` — Silent APK update *(requires Device Owner)*

---

## 4. Reusable Home Assistant Scripts (Recommended)

Create two reusable scripts in a package (e.g. `packages/wallpanel_notifications.yaml`) so every automation stays clean and readable:

```yaml
script:
  wallpanel_notify:
    alias: "WallPanel — Send Pop-up"
    mode: queued
    fields:
      id:
        description: "Unique ID/tag to update or dismiss a specific pop-up"
        example: "washer"
      title:
        description: "Pop-up title"
        example: "Washing Machine Done"
      message:
        description: "Body text"
        example: "The wash cycle has finished."
      icon:
        description: "washing_machine, dishwasher, dryer, oven, robot, bell, door, camera, water, energy, weather, package, alarm, warning, success, info (or emoji)"
        example: "washing_machine"
      type:
        description: "success, info, warning, alert, purple (or #RRGGBB)"
        example: "success"
      position:
        description: "top, center, bottom"
        example: "top"
      duration:
        description: "Seconds before auto-dismiss (0 = sticky until dismissed)"
        example: 0
      sound:
        description: "none, chime, alert"
        example: "none"
      wake:
        description: "Wake tablet screen"
        example: true
      speak:
        description: "false, true (reads title + message), or custom TTS string"
        example: false
      action_label:
        description: "Optional clickable button label"
        example: "Open Camera"
      action_url:
        description: "URL opened when tapping the action button"
        example: "https://homeassistant.local:8123/dashboard-cameras/0"
    sequence:
      - action: mqtt.publish
        data:
          topic: "wallpanel/mywallpanel/command"
          payload: >-
            {{
              {
                "notify": {
                  "id": id | default(""),
                  "title": title | default("Notification"),
                  "message": message | default(""),
                  "icon": icon | default("info"),
                  "type": type | default("info"),
                  "position": position | default("top"),
                  "duration": (duration | default(0)) | int(0),
                  "sound": sound | default("none"),
                  "wake": wake | default(true),
                  "speak": speak | default(false),
                  "actionLabel": action_label | default(""),
                  "actionUrl": action_url | default("")
                }
              } | to_json
            }}

  wallpanel_clear_notify:
    alias: "WallPanel — Dismiss Pop-up"
    mode: queued
    fields:
      id:
        description: "Notification ID to dismiss (leave empty to dismiss all)"
        example: "washer"
    sequence:
      - action: mqtt.publish
        data:
          topic: "wallpanel/mywallpanel/command"
          payload: >-
            {% if id is defined and (id | string | trim) != "" %}
              {{ {"clearNotify": (id | string | trim)} | to_json }}
            {% else %}
              {"clearNotify": true}
            {% endif %}
```

---

## 5. Practical Automation Examples

### 5.1 Appliance Finished + Auto-Clear When Restarted
Shows a sticky pop-up when the washing machine stops drawing power, and clears it automatically if a new cycle starts:

```yaml
automation:
  - id: wallpanel_washer_done
    alias: "WallPanel — Washer Done"
    mode: single
    triggers:
      - trigger: state
        entity_id: binary_sensor.washer_running
        from: "on"
        to: "off"
        for:
          minutes: 3
        id: finished
      - trigger: state
        entity_id: binary_sensor.washer_running
        from: "off"
        to: "on"
        for:
          minutes: 1
        id: started
    actions:
      - choose:
          - conditions:
              - condition: trigger
                id: finished
            sequence:
              - action: script.wallpanel_notify
                data:
                  id: "washer"
                  title: "Washing Machine Done"
                  message: "Cycle finished — time to unload!"
                  icon: "washing_machine"
                  type: "success"
                  position: "top"
                  duration: 0
                  sound: "chime"
                  wake: true
          - conditions:
              - condition: trigger
                id: started
            sequence:
              - action: script.wallpanel_clear_notify
                data:
                  id: "washer"
```

### 5.2 Doorbell Ring with "Open Camera" Action Button
Displays a centered alert for 30 seconds and lets you jump straight to your camera dashboard:

```yaml
  - id: wallpanel_doorbell_ring
    alias: "WallPanel — Doorbell"
    mode: restart
    triggers:
      - trigger: state
        entity_id: binary_sensor.front_doorbell_ringing
        from: "off"
        to: "on"
    actions:
      - action: script.wallpanel_notify
        data:
          id: "doorbell"
          title: "Someone is at the door!"
          message: "Front entrance doorbell pressed."
          icon: "bell"
          type: "warning"
          position: "center"
          duration: 30
          sound: "chime"
          wake: true
          speak: "Someone is at the front door"
          action_label: "Open Camera"
          action_url: "http://homeassistant.local:8123/lovelace/cameras?kiosk"
```

### 5.3 Switch Dashboard Automatically on Alarm / Event, Then Return Home
Temporarily switches to the Cameras dashboard when driveway motion is detected, waits 45 seconds, and returns to Home:

```yaml
  - id: wallpanel_auto_camera_view
    alias: "WallPanel — Auto Camera View on Driveway Motion"
    mode: restart
    triggers:
      - trigger: state
        entity_id: binary_sensor.driveway_motion
        to: "on"
    actions:
      - action: mqtt.publish
        data:
          topic: "wallpanel/mywallpanel/command"
          payload: '{"wake": true, "dashboard": "Cameras"}'
      - delay:
          seconds: 45
      - action: mqtt.publish
        data:
          topic: "wallpanel/mywallpanel/command"
          payload: '{"relaunch": true}'
```

### 5.4 Day / Night Brightness & Dark Theme Schedule
Dims the tablet at night and restores brightness in the morning:

```yaml
  - id: wallpanel_day_night_mode
    alias: "WallPanel — Day/Night Brightness"
    triggers:
      - trigger: time
        at: "22:30:00"
        id: night
      - trigger: time
        at: "07:00:00"
        id: day
    actions:
      - choose:
          - conditions:
              - condition: trigger
                id: night
            sequence:
              - action: mqtt.publish
                data:
                  topic: "wallpanel/mywallpanel/command"
                  payload: '{"brightness": 25, "darkTheme": true, "volume": 30}'
          - conditions:
              - condition: trigger
                id: day
            sequence:
              - action: mqtt.publish
                data:
                  topic: "wallpanel/mywallpanel/command"
                  payload: '{"brightness": 160, "volume": 75}'
```

### 5.5 React When User Taps "Done" on a Pop-up (`event/notify`)
Every time a pop-up is dismissed on the tablet, WallPanel publishes to `wallpanel/mywallpanel/event/notify`. You can use it in Home Assistant to turn off a reminder boolean or log acknowledgment:

```yaml
  - id: wallpanel_popup_acknowledged
    alias: "WallPanel — Pop-up Dismissed Handler"
    triggers:
      - trigger: mqtt
        topic: "wallpanel/mywallpanel/event/notify"
    actions:
      - if:
          - condition: template
            value_template: "{{ trigger.payload_json.id == 'washer' and trigger.payload_json.action == 'dismissed' }}"
        then:
          - action: input_boolean.turn_off
            target:
              entity_id: input_boolean.washer_reminder
```

---

## 6. Tablet Setup & Optimization Guide (Android 12–15 / HyperOS / MIUI)

For rock-solid 24/7 kiosk operation (no background kills, reliable wake-on-motion, working brightness/TTS), configure the tablet as follows:

### 6.1 Android / OEM System Settings (Crucial on Xiaomi HyperOS / MIUI)
1. **Battery & Background Execution:**
   - Go to **Settings → Apps → Manage apps → WallPanel → Battery saver** and select **No restrictions**.
   - **Recommended:** Set WallPanel as the **default Home Launcher** — Android always starts it at boot (even on HyperOS tablets where *Autostart* is hidden) and returns straight to the dashboard.
   - *Why:* OEM watchdogs (such as HyperOS `ScreenOffCPUCheckKill`) automatically kill foreground apps if background CPU exceeds ~6% while the screen is off.
2. **Required App Permissions:**
   - **Camera:** Allow (for motion/face wake and MJPEG stream).
   - **Notifications:** Allow (`POST_NOTIFICATIONS` on Android 13+).
   - **Display over other apps (`SYSTEM_ALERT_WINDOW`):** Allow — required on Android 10+ so WallPanel can bring the dashboard back to the foreground and wake the display from standby.
   - **Modify system settings (`WRITE_SETTINGS`):** Allow — required for WallPanel to adjust system screen brightness.
3. **Do Not Disturb & Lock Screen:**
   - Keep **Do Not Disturb** turned **off** if you want TTS speech or notification chimes to play.
   - Set **Screen lock** to **Swipe / None** (so wake-on-motion opens directly into your dashboard without asking for a PIN) and set Android's **Sleep / Screen timeout** to `1–2 minutes`.
4. **Keep WebView & TTS Updated:**
   - Ensure **Android System WebView** and **Google Speech Recognition & Synthesis** (or eSpeak NG) are updated from the Play Store so modern Home Assistant cards and TTS work smoothly.

### 6.2 Recommended WallPanel Settings (`http://<tablet-ip>:2971` → Settings)
- **Camera FPS:** **`10`** — ideal balance between responsive motion wake / smooth MJPEG and low CPU/heat.
- **Motion Detection:**
  - `cameraMotionWake`: **ON**
  - **Sensitivity / Leniency:** **`10–20`** *(lower = more sensitive; values like `50` often miss normal hand/body movement)*.
  - **Min Luma:** **`100`** (adjust higher if room noise triggers false wakes in the dark).
- **Face Detection:** Keep **OFF** if Motion wake is sufficient — running continuous neural face detection in standby consumes significant CPU.
- **Browser / General:**
  - **Start automatically on boot:** **ON**
  - **WebView hardware acceleration:** **ON**
  - **Ignore SSL errors:** **ON** if using local/self-signed HTTPS certificates.
- **Notifications & MQTT:**
  - Reuse consistent `id` values (e.g. `"washer"`, `"doorbell"`, `"trash"`) so repeated alerts update in place instead of stacking duplicates.
  - Use `"sound": "none"` (or lower `volume` at night) for silent visual-only pop-ups.
  - Use MQTT username/password (and TLS if needed) and keep HTTP port `2971` strictly inside your trusted LAN.

### 6.3 Quick ADB Check & Permission Fix (Optional)
If you ever want to verify or force-grant all permissions and battery whitelist via ADB:

```bash
# Grant overlay + system brightness permissions and battery whitelist
adb shell appops set xyz.wallpanel.app SYSTEM_ALERT_WINDOW allow
adb shell appops set xyz.wallpanel.app WRITE_SETTINGS allow
adb shell dumpsys deviceidle whitelist +xyz.wallpanel.app

# Verify Do Not Disturb is off (0 = off) and check permissions
adb shell settings get global zen_mode
adb shell appops get xyz.wallpanel.app | grep -E "CAMERA|WAKE_LOCK|SYSTEM_ALERT_WINDOW|WRITE_SETTINGS|RUN_ANY_IN_BACKGROUND"
```
