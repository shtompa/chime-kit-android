package com.chimekit.internal

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Monitors default network availability once per call session.
 *
 * Fixes the `android-main` leak where `ConnectivityManager.registerDefaultNetworkCallback`
 * was called on every `MeetingFragment.onResume()` and never unregistered.
 */
internal class NetworkMonitor(
    context: Context,
    private val onAvailable: () -> Unit,
    private val onLost: () -> Unit
) {
    private val connectivityManager =
        context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    private val isRegistered = AtomicBoolean(false)

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            onAvailable()
        }

        override fun onLost(network: Network) {
            onLost()
        }

        override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
            if (capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) {
                onAvailable()
            }
        }
    }

    /**
     * Registers the network callback once (safe to call multiple times).
     */
    fun start() {
        val manager = connectivityManager ?: return
        if (!isRegistered.compareAndSet(false, true)) return
        runCatching { manager.registerDefaultNetworkCallback(callback) }
            .onFailure { isRegistered.set(false) }
    }

    /**
     * Unregisters the network callback idempotently.
     */
    fun stop() {
        if (!isRegistered.compareAndSet(true, false)) return
        runCatching { connectivityManager?.unregisterNetworkCallback(callback) }
    }
}
