package com.luminastudio.matter.matter

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import com.luminastudio.matter.domain.model.DiscoveredMdnsBulb
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

/**
 * Local Wi-Fi mDNS browser using Android NsdManager for operational (_matter._tcp.)
 * and commissionable (_matterc._tcp.) Matter devices on the user's LAN.
 */
class LocalMdnsBrowser(private val context: Context) {

    fun browseMatterServices(serviceType: String = SERVICE_OPERATIONAL): Flow<List<DiscoveredMdnsBulb>> =
        callbackFlow {
            val nsdManager = context.getSystemService(Context.NSD_SERVICE) as? NsdManager
            val wifiManager = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            val multicastLock = wifiManager?.createMulticastLock("lumina_matter_mdns")?.apply {
                setReferenceCounted(false)
                runCatching { acquire() }
            }

            if (nsdManager == null) {
                trySend(emptyList())
                multicastLock?.let { if (it.isHeld) runCatching { it.release() } }
                close()
                return@callbackFlow
            }

            val discovered = linkedMapOf<String, DiscoveredMdnsBulb>()

            val discoveryListener = object : NsdManager.DiscoveryListener {
                override fun onDiscoveryStarted(regType: String) = Unit

                override fun onServiceFound(serviceInfo: NsdServiceInfo) {
                    val name = serviceInfo.serviceName
                    discovered[name] = DiscoveredMdnsBulb(
                        instanceName = name,
                        hostAddress = null,
                        port = 5540,
                        nodeIdHex = name.substringAfter("-", missingDelimiterValue = "")
                            .ifBlank { null }
                    )
                    trySend(discovered.values.toList())

                    runCatching {
                        @Suppress("DEPRECATION")
                        nsdManager.resolveService(serviceInfo, object : NsdManager.ResolveListener {
                            override fun onResolveFailed(si: NsdServiceInfo, errorCode: Int) = Unit
                            override fun onServiceResolved(resolved: NsdServiceInfo) {
                                @Suppress("DEPRECATION")
                                val host = resolved.host?.hostAddress
                                discovered[resolved.serviceName] = DiscoveredMdnsBulb(
                                    instanceName = resolved.serviceName,
                                    hostAddress = host,
                                    port = resolved.port,
                                    nodeIdHex = resolved.serviceName
                                        .substringAfter("-", missingDelimiterValue = "")
                                        .ifBlank { null }
                                )
                                trySend(discovered.values.toList())
                            }
                        })
                    }
                }

                override fun onServiceLost(serviceInfo: NsdServiceInfo) {
                    discovered.remove(serviceInfo.serviceName)
                    trySend(discovered.values.toList())
                }

                override fun onDiscoveryStopped(serviceType: String) = Unit
                override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                    trySend(discovered.values.toList())
                }
                override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) = Unit
            }

            runCatching {
                nsdManager.discoverServices(serviceType, NsdManager.PROTOCOL_DNS_SD, discoveryListener)
            }.onFailure {
                trySend(emptyList())
            }

            awaitClose {
                runCatching { nsdManager.stopServiceDiscovery(discoveryListener) }
                multicastLock?.let { if (it.isHeld) runCatching { it.release() } }
            }
        }

    companion object {
        const val SERVICE_OPERATIONAL = "_matter._tcp."
        const val SERVICE_COMMISSIONABLE = "_matterc._tcp."
    }
}
