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

package xyz.wallpanel.app.utils

import java.util.*

/**
 * Just a utility class to work with the specific settings of the MQTT
 */
class MqttUtils {
    companion object {

        const val PORT = 1883
        const val TOPIC_COMMAND = "command"
        const val COMMAND_STATE = "state"
        const val VALUE = "value"
        const val COMMAND_SENSOR_FACE = "sensor/face"
        const val COMMAND_SENSOR_QR_CODE = "sensor/qrcode"
        const val COMMAND_SENSOR_MOTION = "sensor/motion"
        const val STATE_CURRENT_URL = "currentUrl"
        const val STATE_LAUNCH_URL = "launchUrl"
        const val STATE_SCREEN_ON = "screenOn"
        const val STATE_SCREENSAVER = "screensaver"
        const val STATE_WAKE = "wake"
        const val STATE_CAMERA = "camera"
        const val STATE_MOTION = "motion"
        const val STATE_BRIGHTNESS = "brightness"
        const val STATE_VOLUME = "volume"
        const val STATE_FULLSCREEN = "fullscreen"
        const val STATE_DARK_THEME = "darkTheme"
        const val STATE_PREVENT_SLEEP = "preventSleep"
        const val STATE_ZOOM = "zoom"
        const val STATE_DASHBOARD = "dashboard"
        const val STATE_BATTERY = "battery"
        const val STATE_CHARGING = "charging"
        const val STATE_IP_ADDRESS = "ipAddress"
        const val STATE_WIFI_RSSI = "wifiRssi"
        const val STATE_APP_VERSION = "appVersion"
        const val STATE_MODEL = "model"
        const val STATE_MQTT_CONNECTED = "mqttConnected"
        const val STATE_ACTIVE_NOTIFICATIONS = "activeNotifications"
        const val TOPIC_EVENT_NOTIFY = "event/notify"
        const val COMMAND_SENSOR = "sensor/"
        const val COMMAND_URL = "url"
        const val COMMAND_LAUNCH_URL = "launchUrl"
        const val COMMAND_DASHBOARD = "dashboard"
        const val COMMAND_CAMERA = "camera"
        const val COMMAND_SETTINGS = "settings"
        const val COMMAND_RELAUNCH = "relaunch"
        const val COMMAND_WAKE = "wake"
        const val COMMAND_WAKETIME = "wakeTime"
        const val COMMAND_SCREENSAVER = "screensaver"
        const val COMMAND_BRIGHTNESS = "brightness"
        const val COMMAND_NOTIFICATION = "notification"
        const val COMMAND_NOTIFY = "notify"
        const val COMMAND_CLEAR_NOTIFY = "clearNotify"
        const val COMMAND_ALERT = "alert"
        const val COMMAND_CLEAR_ALERT = "clearAlert"
        const val COMMAND_TOAST = "toast"
        const val COMMAND_RELOAD = "reload"
        const val COMMAND_CLEAR_CACHE = "clearCache"
        const val COMMAND_EVAL = "eval"
        const val COMMAND_AUDIO = "audio"
        const val COMMAND_SPEAK = "speak"
        const val COMMAND_VOLUME = "volume"
        const val COMMAND_FULLSCREEN = "fullscreen"
        const val COMMAND_DARK_THEME = "darkTheme"
        const val COMMAND_PREVENT_SLEEP = "preventSleep"
        const val COMMAND_ZOOM = "zoom"
        const val COMMAND_GO_BACK = "goBack"
        const val COMMAND_GO_FORWARD = "goForward"
        const val COMMAND_LAUNCH_APP = "launchApp"
        const val COMMAND_REBOOT = "reboot"
        const val COMMAND_LOCK_SCREEN = "lockScreen"
        const val COMMAND_RESTART_APP = "restartApp"
        const val COMMAND_OTA_URL = "otaUrl"

        private val topicsList = ArrayList<String>()

        init {
            topicsList.add(TOPIC_COMMAND)
        }

        /**
         * We need to make an array of listeners to pass to the subscribe topics.
         * @param length
         * @return
         */
        /*fun getMqttMessageListeners(length: Int, listener: MQTTService.MqttManagerListener?): Array<IMqttMessageListener?> {
            val mqttMessageListeners = arrayOfNulls<IMqttMessageListener>(length)
            for (i in 0 until length) {
                val mqttMessageListener = IMqttMessageListener { topic, message ->
                    val payload = String(message.payload, Charset.forName("UTF-8"))
                    Timber.i("Subscribe Topic: " + topic + "  Payload: " + payload)
                    Timber.i("Subscribe Topic Listener: " + listener!!)
                    listener.subscriptionMessage(message.id.toString(), topic, payload)
                }
                mqttMessageListeners[i] = mqttMessageListener
            }
            return mqttMessageListeners
        }*/

        /**
         * Generate an array of QOS values for subscribing to multiple topics.
         * @param length
         * @return
         */
        fun getQos(length: Int): IntArray {
            val qos = IntArray(length)
            for (i in 0 until length) {
                qos[i] = 0
            }
            return qos
        }

    }
}