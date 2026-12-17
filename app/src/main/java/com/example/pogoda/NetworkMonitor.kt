package com.example.pogoda

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.util.Log
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.onEach

class NetworkMonitor(context: Context) {

    companion object {
        const val TAG = "WEATHER_NETWORK"

        fun hasValidatedInternet(capabilities: NetworkCapabilities?): Boolean {
            return capabilities != null &&
                capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
        }
    }

    private val connectivityManager =
        context.applicationContext.getSystemService(ConnectivityManager::class.java)

    fun isCurrentlyOnline(): Boolean {
        val cm = connectivityManager ?: return false
        val activeNetwork = cm.activeNetwork ?: return false
        return hasValidatedInternet(cm.getNetworkCapabilities(activeNetwork))
    }

    val isOnline: Flow<Boolean> = callbackFlow {
        val cm = connectivityManager
        if (cm == null) {
            Log.w(TAG, "ConnectivityManager niedostępny — przyjmuję brak połączenia")
            trySend(false)
            awaitClose { }
            return@callbackFlow
        }

        val initialNetwork = cm.activeNetwork
        val initialCaps = initialNetwork?.let { cm.getNetworkCapabilities(it) }
        val initialOnline = hasValidatedInternet(initialCaps)
        Log.d(
            TAG,
            "Stan początkowy sieci: online=$initialOnline " +
                "(internet=${initialCaps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true}, " +
                "validated=${initialCaps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true})"
        )
        trySend(initialOnline)

        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                val caps = cm.getNetworkCapabilities(network)
                val online = hasValidatedInternet(caps)
                Log.d(
                    TAG,
                    "onAvailable($network): online=$online " +
                        "(internet=${caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true}, " +
                        "validated=${caps?.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED) == true})"
                )
                trySend(online)
            }

            override fun onCapabilitiesChanged(
                network: Network,
                networkCapabilities: NetworkCapabilities
            ) {
                val online = hasValidatedInternet(networkCapabilities)
                Log.d(
                    TAG,
                    "onCapabilitiesChanged($network): online=$online " +
                        "(internet=${networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)}, " +
                        "validated=${networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)})"
                )
                trySend(online)
            }

            override fun onLost(network: Network) {
                val active = cm.activeNetwork
                val stillOnline = if (active == null || active == network) {
                    false
                } else {
                    hasValidatedInternet(cm.getNetworkCapabilities(active))
                }
                Log.d(TAG, "onLost($network): online=$stillOnline")
                trySend(stillOnline)
            }

            override fun onUnavailable() {
                Log.d(TAG, "onUnavailable: online=false")
                trySend(false)
            }
        }

        Log.d(TAG, "Rejestracja DefaultNetworkCallback")
        cm.registerDefaultNetworkCallback(callback)

        awaitClose {
            Log.d(TAG, "Wyrejestrowanie DefaultNetworkCallback")
            try {
                cm.unregisterNetworkCallback(callback)
            } catch (e: IllegalArgumentException) {
                Log.w(TAG, "Callback sieciowy był już wyrejestrowany", e)
            }
        }
    }
        .distinctUntilChanged()
        .onEach { online ->
            Log.i(TAG, "Zmiana stanu dostępu do internetu: online=$online")
        }
}
