package com.chimekit.internal

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Pure coroutine debouncer preventing transient network switches (for example, Wi-Fi to LTE)
 * from surfacing spurious `ConnectionLost` events.
 */
internal class NetworkLostDebouncer(
    private val scope: CoroutineScope,
    private val debounceMs: Long = 1_500L,
    private val onConfirmedLost: () -> Unit,
    private val onAvailable: () -> Unit
) {
    private var pendingLostJob: Job? = null

    fun signalLost() {
        if (pendingLostJob?.isActive == true) return
        pendingLostJob = scope.launch {
            delay(debounceMs)
            onConfirmedLost()
        }
    }

    fun signalAvailable() {
        pendingLostJob?.cancel()
        pendingLostJob = null
        onAvailable()
    }

    fun cancel() {
        pendingLostJob?.cancel()
        pendingLostJob = null
    }
}

/**
 * Monitors default network availability once per call session and debounces transient drops.
 *
 * Fixes the `android-main` leak where `ConnectivityManager.registerDefaultNetworkCallback`
 * was called on every `MeetingFragment.onResume()` and never unregistered.
 */
internal class NetworkMonitor(
    context: Context,
    private val onAvailable: () -> Unit,
    private val onLost: () -> Unit,
    debounceMs: Long = 1_500L
) {
    private val connectivityManager =
        context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    private val isRegistered = AtomicBoolean(false)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val debouncer = NetworkLostDebouncer(
        scope = scope,
        debounceMs = debounceMs,
        onConfirmedLost = onLost,
        onAvailable = onAvailable
    )

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            debouncer.signalAvailable()
        }

        override fun onLost(network: Network) {
            debouncer.signalLost()
        }

        override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
            if (capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)) {
                debouncer.signalAvailable()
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
     * Unregisters the network callback and cancels any pending drop timer idempotently.
     */
    fun stop() {
        if (!isRegistered.compareAndSet(true, false)) return
        debouncer.cancel()
        scope.cancel()
        runCatching { connectivityManager?.unregisterNetworkCallback(callback) }
    }
}
