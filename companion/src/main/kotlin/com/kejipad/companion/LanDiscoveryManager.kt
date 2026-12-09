package com.kejipad.companion

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import com.kejipad.remotecam.protocol.RemoteCameraProtocol
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.nio.charset.StandardCharsets
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Dual LAN/Hotspot discovery broadcaster:
 * 1) Android NsdManager (mDNS `_kejipadcam._tcp.`)
 * 2) UDP multicast (`224.0.0.167:53319`) + broadcast (`255.255.255.255:53319`) beacon
 */
class LanDiscoveryManager(
    private val context: Context,
    private val deviceNameProvider: () -> String
) {
    private val running = AtomicBoolean(false)
    private var nsdManager: NsdManager? = null
    private var registrationListener: NsdManager.RegistrationListener? = null
    private var beaconThread: Thread? = null
    private var multicastLock: WifiManager.MulticastLock? = null

    fun start(httpPort: Int) {
        if (running.getAndSet(true)) return
        registerNsd(httpPort)
        startUdpBeacon(httpPort)
    }

    fun stop() {
        if (!running.getAndSet(false)) return
        runCatching {
            val mgr = nsdManager
            val listener = registrationListener
            if (mgr != null && listener != null) {
                mgr.unregisterService(listener)
            }
        }
        registrationListener = null
        nsdManager = null
        runCatching { beaconThread?.interrupt() }
        beaconThread = null
        runCatching {
            if (multicastLock?.isHeld == true) multicastLock?.release()
        }
        multicastLock = null
    }

    private fun registerNsd(httpPort: Int) {
        runCatching {
            val mgr = context.getSystemService(Context.NSD_SERVICE) as? NsdManager ?: return
            nsdManager = mgr
            val info = NsdServiceInfo().apply {
                serviceName = "${RemoteCameraProtocol.NSD_SERVICE_NAME_PREFIX}${deviceNameProvider().take(24)}"
                serviceType = RemoteCameraProtocol.NSD_SERVICE_TYPE
                port = httpPort
            }
            val listener = object : NsdManager.RegistrationListener {
                override fun onServiceRegistered(serviceInfo: NsdServiceInfo) = Unit
                override fun onRegistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) = Unit
                override fun onServiceUnregistered(serviceInfo: NsdServiceInfo) = Unit
                override fun onUnregistrationFailed(serviceInfo: NsdServiceInfo, errorCode: Int) = Unit
            }
            registrationListener = listener
            mgr.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener)
        }
    }

    private fun startUdpBeacon(httpPort: Int) {
        runCatching {
            val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
            multicastLock = wm?.createMulticastLock("kejipad_companion_beacon")?.apply {
                setReferenceCounted(false)
                acquire()
            }
        }
        beaconThread = Thread({
            DatagramSocket().use { sock ->
                sock.broadcast = true
                val multicastAddr = runCatching {
                    InetAddress.getByName(RemoteCameraProtocol.UDP_MULTICAST_GROUP)
                }.getOrNull()
                val broadcastAddr = runCatching {
                    InetAddress.getByName("255.255.255.255")
                }.getOrNull()

                while (running.get()) {
                    try {
                        val payload = RemoteCameraProtocol.buildBeaconPayload(
                            deviceName = deviceNameProvider(),
                            httpPort = httpPort
                        ).toByteArray(StandardCharsets.UTF_8)

                        multicastAddr?.let { addr ->
                            runCatching {
                                sock.send(DatagramPacket(payload, payload.size, addr, RemoteCameraProtocol.UDP_DISCOVERY_PORT))
                            }
                        }
                        broadcastAddr?.let { addr ->
                            runCatching {
                                sock.send(DatagramPacket(payload, payload.size, addr, RemoteCameraProtocol.UDP_DISCOVERY_PORT))
                            }
                        }
                        Thread.sleep(2500L)
                    } catch (_: InterruptedException) {
                        break
                    } catch (_: Throwable) {
                        runCatching { Thread.sleep(2500L) }
                    }
                }
            }
        }, "KeJiCam-UdpBeacon").apply {
            isDaemon = true
            start()
        }
    }

    companion object {
        fun listLocalIpv4Addresses(): List<String> {
            val ranked = mutableListOf<Pair<Int, String>>()
            runCatching {
                val ifaces = NetworkInterface.getNetworkInterfaces() ?: return@runCatching
                while (ifaces.hasMoreElements()) {
                    val iface = ifaces.nextElement()
                    if (!iface.isUp || iface.isLoopback) continue
                    val name = iface.name.lowercase()
                    val priority = when {
                        name.startsWith("ap") || name.startsWith("swlan") -> 0 // Hotspot AP first
                        name.startsWith("wlan") -> 1
                        name.startsWith("rndis") || name.startsWith("eth") -> 2
                        else -> 3
                    }
                    val addrs = iface.inetAddresses
                    while (addrs.hasMoreElements()) {
                        val addr = addrs.nextElement()
                        if (addr is Inet4Address && !addr.isLoopbackAddress) {
                            val ip = addr.hostAddress ?: continue
                            if (ip.startsWith("127.")) continue
                            ranked.add(priority to ip)
                        }
                    }
                }
            }
            return ranked.sortedBy { it.first }.map { it.second }.distinct()
        }
    }
}
