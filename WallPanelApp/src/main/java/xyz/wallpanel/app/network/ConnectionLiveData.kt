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

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.lifecycle.MutableLiveData
import timber.log.Timber
import java.util.concurrent.atomic.AtomicBoolean

class ConnectionLiveData(context: Context) : MutableLiveData<Boolean>() {

    private val connectivityManager =
        context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            Timber.d("Network Connected")
            hasNetwork.set(true)
            postValue(true)
        }

        override fun onLost(network: Network) {
            val stillConnected = isCurrentlyConnected()
            if (!stillConnected && hasNetwork.get()) {
                Timber.d("Network Disconnected")
                hasNetwork.set(false)
                postValue(false)
            }
        }

        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
            val validated = networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            if (validated && !hasNetwork.get()) {
                Timber.d("Network Connected (capabilities)")
                hasNetwork.set(true)
                postValue(true)
            }
        }
    }

    private fun isCurrentlyConnected(): Boolean {
        val activeNetwork = connectivityManager.activeNetwork ?: return false
        val capabilities = connectivityManager.getNetworkCapabilities(activeNetwork) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    override fun onActive() {
        super.onActive()
        val connected = isCurrentlyConnected()
        hasNetwork.set(connected)
        postValue(connected)
        try {
            connectivityManager.registerDefaultNetworkCallback(networkCallback)
        } catch (e: Exception) {
            Timber.e(e, "Failed to register network callback")
        }
    }

    override fun onInactive() {
        super.onInactive()
        try {
            connectivityManager.unregisterNetworkCallback(networkCallback)
        } catch (e: Exception) {
            Timber.w(e, "Failed to unregister network callback")
        }
    }

    companion object {
        var hasNetwork = AtomicBoolean(true)
    }
}
