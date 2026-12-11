/*
 * DayPulse — Habit/Task Tracker & Private E2EE Messaging Suite
 * Primary Developer: Osman Sameer Mohammed (@osman-sameer)
 * Repository: https://github.com/osman-sameer/DayPulse
 */

package com.daypulse.app.messaging

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import com.daypulse.app.data.local.ChatMediaStorage
import com.daypulse.app.data.model.MeshEnvelope
import com.daypulse.app.data.model.MeshEnvelopeType
import com.daypulse.app.data.model.MeshProtocol
import com.daypulse.app.data.model.MeshTransportType
import com.daypulse.app.data.model.NearbyPeer
import com.daypulse.app.data.model.UserAccount
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.nio.charset.StandardCharsets
import java.util.ArrayDeque
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

class WifiLanMeshTransport(
    private val context: Context,
    private val scope: CoroutineScope,
    private val onPeerDiscovered: (NearbyPeer) -> Unit,
    private val onPeerLost: (peerId: String) -> Unit,
    private val onEnvelopeReceived: suspend (MeshEnvelope, remoteHost: String) -> MeshEnvelope?,
    private val onMediaReceived: suspend (MeshEnvelope, savedFile: File, remoteHost: String) -> MeshEnvelope? = { _, _, _ -> null },
    private val isCloudConnectedProvider: () -> Boolean = { false }
) {

    private val nsdManager: NsdManager? =
        context.applicationContext.getSystemService(Context.NSD_SERVICE) as? NsdManager
    private val wifiManager: WifiManager? =
        context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager

    private var serverSocket: ServerSocket? = null
    private var serverJob: Job? = null
    private var udpSocket: DatagramSocket? = null
    private var udpListenJob: Job? = null
    private var udpBeaconJob: Job? = null
    private var discoveryBurstJob: Job? = null
    private var multicastLock: WifiManager.MulticastLock? = null
    private var registrationListener: NsdManager.RegistrationListener? = null
    private var discoveryListener: NsdManager.DiscoveryListener? = null

    private var registeredServiceName: String? = null
    private var currentAccount: UserAccount? = null
    private val serviceNameToPeerId = ConcurrentHashMap<String, String>()

    // Serialized NSD resolve queue to avoid Android FAILURE_ALREADY_ACTIVE
    private val resolveLock = Any()
    private val resolveQueue = ArrayDeque<NsdServiceInfo>()
    private var isResolvingNsd = false

    @Volatile
    var listeningPort: Int = 0
        private set

    @Volatile
    var isRunning: Boolean = false
        private set

    fun start(account: UserAccount, forceRestart: Boolean = false) {
        if (!account.isSignedIn || account.userId.isBlank()) {
            stop()
            return
        }
        if (!forceRestart && isRunning && currentAccount?.userId == account.userId && serverSocket?.isClosed == false) {
            currentAccount = account
            if (udpSocket == null || udpSocket?.isClosed == true) {
                startUdpDiscovery(account)
            }
            return
        }

        stop()
        currentAccount = account

        runCatching {
            val socket = ServerSocket(0)
            serverSocket = socket
            listeningPort = socket.localPort
            isRunning = true

            startServerLoop(socket)
            registerNsdService(account, listeningPort)
            startUdpDiscovery(account)
            // Battery-smart 20s NSD + MulticastLock discovery burst, then release MulticastLock
            triggerNsdDiscoveryBurst(account.userId)
        }.onFailure {
            stop()
        }
    }

    private fun triggerNsdDiscoveryBurst(myUserId: String) {
        discoveryBurstJob?.cancel()
        acquireMulticastLock()
        stopNsdDiscovery()
        startNsdDiscovery(myUserId)
        discoveryBurstJob = scope.launch(Dispatchers.IO) {
            delay(NSD_BURST_DURATION_MS)
            if (isRunning) {
                stopNsdDiscovery()
                releaseMulticastLock()
            }
        }
    }

    fun stop() {
        isRunning = false
        listeningPort = 0

        discoveryBurstJob?.cancel()
        discoveryBurstJob = null
        stopNsdDiscovery()

        registrationListener?.let { listener ->
            runCatching { nsdManager?.unregisterService(listener) }
        }
        registrationListener = null
        registeredServiceName = null

        udpBeaconJob?.cancel()
        udpBeaconJob = null
        udpListenJob?.cancel()
        udpListenJob = null
        runCatching { udpSocket?.close() }
        udpSocket = null

        serverJob?.cancel()
        serverJob = null

        runCatching { serverSocket?.close() }
        serverSocket = null

        releaseMulticastLock()
        serviceNameToPeerId.clear()
        synchronized(resolveLock) {
            resolveQueue.clear()
            isResolvingNsd = false
        }
    }

    /**
     * Triggers immediate LAN UDP broadcast beacons + refreshes NSD discovery without closing
     * the listening TCP port.
     */
    suspend fun scanNow(account: UserAccount) = withContext(Dispatchers.IO) {
        if (!account.isSignedIn) return@withContext
        if (!isRunning || serverSocket?.isClosed == true) {
            start(account)
        } else {
            currentAccount = account
            // Trigger a fresh 20s NSD + MulticastLock discovery burst without restarting TCP server
            triggerNsdDiscoveryBurst(account.userId)
        }
        // Send two quick UDP broadcast bursts for near-instant LAN peer discovery
        sendUdpDiscoveryBroadcast(account)
        delay(450L)
        sendUdpDiscoveryBroadcast(account)
    }

    suspend fun sendEnvelope(host: String, port: Int, envelope: MeshEnvelope): MeshEnvelope? =
        withContext(Dispatchers.IO) {
            runCatching {
                Socket().use { socket ->
                    socket.connect(InetSocketAddress(host, port), CONNECT_TIMEOUT_MS)
                    socket.soTimeout = READ_TIMEOUT_MS
                    BleEnvelopeFraming.writeLineUtf8(socket.outputStream, MeshProtocol.encodeEnvelope(envelope))
                    val replyLine = BleEnvelopeFraming.readLineUtf8(socket.inputStream)
                    replyLine?.let { MeshProtocol.decodeEnvelope(it) }
                }
            }.getOrNull()
        }

    /**
     * Streams a binary media/file attachment directly from disk over TCP with zero Base64 bloat
     * and constant ~32 KB memory usage (supports 100+ MB videos cleanly!).
     */
    suspend fun sendMediaEnvelope(
        host: String,
        port: Int,
        envelope: MeshEnvelope,
        file: File,
        onProgress: (Float) -> Unit = {}
    ): MeshEnvelope? = withContext(Dispatchers.IO) {
        if (!file.exists() || file.length() <= 0L) return@withContext null
        runCatching {
            Socket().use { socket ->
                socket.tcpNoDelay = true
                socket.sendBufferSize = SOCKET_BUFFER_BYTES
                socket.receiveBufferSize = SOCKET_BUFFER_BYTES
                socket.connect(InetSocketAddress(host, port), CONNECT_TIMEOUT_MS)
                socket.soTimeout = MEDIA_READ_TIMEOUT_MS
                BleEnvelopeFraming.writeLineUtf8(socket.outputStream, MeshProtocol.encodeEnvelope(envelope))
                val streamed = BleEnvelopeFraming.streamFile(file, socket.outputStream, onProgress)
                if (!streamed) return@withContext null
                val replyLine = BleEnvelopeFraming.readLineUtf8(socket.inputStream)
                replyLine?.let { MeshProtocol.decodeEnvelope(it) }
            }
        }.getOrNull()
    }

    /**
     * Returns the local Wi-Fi / hotspot / Ethernet IPv4 address ONLY.
     * Strictly excludes cellular (rmnet/ccmni/pdp/lte) and VPN (tun/ppp) interfaces
     * so turning Wi-Fi off accurately triggers instant Bluetooth-only routing.
     */
    fun getLocalWifiIpAddress(): String? = runCatching {
        val candidates = mutableListOf<Pair<Int, String>>()
        val interfaces = NetworkInterface.getNetworkInterfaces() ?: return null
        while (interfaces.hasMoreElements()) {
            val nif = interfaces.nextElement()
            if (!nif.isUp || nif.isLoopback) continue
            val name = nif.name.lowercase()
            val isExcluded = name.startsWith("tun") ||
                name.startsWith("ppp") ||
                name.startsWith("dummy") ||
                name.contains("rmnet") ||
                name.contains("ccmni") ||
                name.contains("pdp") ||
                name.contains("lte") ||
                name.contains("wwan") ||
                name.contains("clat")
            if (isExcluded) continue

            val priority = when {
                name.startsWith("wlan") || name.startsWith("swlan") -> 0
                name.startsWith("ap") || name.startsWith("softap") -> 1
                name.startsWith("eth") -> 2
                else -> 5
            }
            val addrs = nif.inetAddresses
            while (addrs.hasMoreElements()) {
                val addr = addrs.nextElement()
                if (!addr.isLoopbackAddress && addr is Inet4Address) {
                    val hostAddr = addr.hostAddress
                    if (!hostAddr.isNullOrBlank() &&
                        !hostAddr.startsWith("169.254.") &&
                        (priority <= 2 || isPrivateLanIpv4(hostAddr))
                    ) {
                        candidates.add(priority to hostAddr)
                    }
                }
            }
        }
        candidates.minByOrNull { it.first }?.second
    }.getOrNull()

    fun isWifiConnected(): Boolean = !getLocalWifiIpAddress().isNullOrBlank()

    private fun isPrivateLanIpv4(ip: String): Boolean {
        return ip.startsWith("192.168.") ||
            ip.startsWith("10.") ||
            (ip.startsWith("172.") && (ip.split('.').getOrNull(1)?.toIntOrNull() in 16..31))
    }

    // --- UDP LAN Broadcast Discovery (works even on routers/hotspots that block mDNS!) ---

    private fun startUdpDiscovery(account: UserAccount) {
        udpListenJob?.cancel()
        udpBeaconJob?.cancel()
        runCatching { udpSocket?.close() }

        runCatching {
            val sock = DatagramSocket(null).apply {
                reuseAddress = true
                broadcast = true
                bind(InetSocketAddress(UDP_DISCOVERY_PORT))
            }
            udpSocket = sock

            udpListenJob = scope.launch(Dispatchers.IO) {
                val buf = ByteArray(2048)
                while (isActive && !sock.isClosed) {
                    val packet = DatagramPacket(buf, buf.size)
                    val received = runCatching {
                        sock.receive(packet)
                        true
                    }.getOrDefault(false)
                    if (!received) break

                    val payload = String(packet.data, packet.offset, packet.length, StandardCharsets.UTF_8).trim()
                    val env = MeshProtocol.decodeEnvelope(payload) ?: continue
                    val myAcc = currentAccount ?: continue
                    if (env.envelopeType != MeshEnvelopeType.HELLO) continue
                    if (env.senderId.isBlank() || env.senderId == myAcc.userId) continue
                    val remoteHost = packet.address?.hostAddress ?: continue
                    val remotePort = env.senderPort.takeIf { it > 0 } ?: continue

                    onPeerDiscovered(
                        NearbyPeer(
                            peerId = env.senderId,
                            handle = env.senderHandle.ifBlank { "@peer" },
                            displayName = env.senderName.ifBlank {
                                env.senderHandle.removePrefix("@").ifBlank { "DayPulse User" }
                            },
                            transport = MeshTransportType.WIFI,
                            host = remoteHost,
                            port = remotePort
                        )
                    )

                    // Reply directly by unicast UDP so the peer immediately sees us too
                    if (env.bodyText != UDP_REPLY_MARKER && listeningPort > 0) {
                        sendUdpReply(sock, packet.address, myAcc)
                    }
                }
            }

            udpBeaconJob = scope.launch(Dispatchers.IO) {
                // One initial LAN probe on startup so same-Wi-Fi friends appear quickly
                currentAccount?.let { sendUdpDiscoveryBroadcast(it) }
                while (isActive && isRunning) {
                    delay(UDP_IDLE_BEACON_INTERVAL_MS)
                    // Skip background LAN UDP broadcasts while Personal Cloud Server is already connected
                    if (!isCloudConnectedProvider()) {
                        currentAccount?.let { sendUdpDiscoveryBroadcast(it) }
                    }
                }
            }
        }
    }

    private fun sendUdpDiscoveryBroadcast(account: UserAccount) {
        val port = listeningPort
        if (port <= 0) return
        val env = MeshEnvelope(
            envelopeType = MeshEnvelopeType.HELLO,
            messageId = UUID.randomUUID().toString(),
            senderId = account.userId,
            senderHandle = account.handle,
            senderName = account.effectiveDisplayName,
            bodyText = UDP_PROBE_MARKER,
            senderPort = port
        )
        val bytes = MeshProtocol.encodeEnvelope(env).toByteArray(StandardCharsets.UTF_8)
        val targets = collectBroadcastAddresses()

        runCatching {
            val sock = udpSocket
            if (sock != null && !sock.isClosed) {
                targets.forEach { targetAddr ->
                    runCatching {
                        sock.send(DatagramPacket(bytes, bytes.size, targetAddr, UDP_DISCOVERY_PORT))
                    }
                }
            } else {
                DatagramSocket().use { tempSock ->
                    tempSock.broadcast = true
                    targets.forEach { targetAddr ->
                        runCatching {
                            tempSock.send(DatagramPacket(bytes, bytes.size, targetAddr, UDP_DISCOVERY_PORT))
                        }
                    }
                }
            }
        }
    }

    private fun sendUdpReply(sock: DatagramSocket, targetAddr: InetAddress, account: UserAccount) {
        val port = listeningPort
        if (port <= 0) return
        val reply = MeshEnvelope(
            envelopeType = MeshEnvelopeType.HELLO,
            messageId = UUID.randomUUID().toString(),
            senderId = account.userId,
            senderHandle = account.handle,
            senderName = account.effectiveDisplayName,
            bodyText = UDP_REPLY_MARKER,
            senderPort = port
        )
        val bytes = MeshProtocol.encodeEnvelope(reply).toByteArray(StandardCharsets.UTF_8)
        runCatching {
            sock.send(DatagramPacket(bytes, bytes.size, targetAddr, UDP_DISCOVERY_PORT))
        }
    }

    private fun collectBroadcastAddresses(): List<InetAddress> {
        val results = linkedSetOf<InetAddress>()
        runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces()
            while (interfaces != null && interfaces.hasMoreElements()) {
                val nif = interfaces.nextElement()
                if (!nif.isUp || nif.isLoopback) continue
                val name = nif.name.lowercase()
                if (name.startsWith("tun") || name.startsWith("rmnet") || name.startsWith("ccmni")) continue
                for (ifaceAddr in nif.interfaceAddresses) {
                    val bcast = ifaceAddr.broadcast
                    if (bcast is Inet4Address) {
                        results.add(bcast)
                    }
                }
            }
        }
        runCatching { results.add(InetAddress.getByName("255.255.255.255")) }
        return results.toList()
    }

    // --- TCP Server Loop ---

    private fun startServerLoop(socket: ServerSocket) {
        serverJob = scope.launch(Dispatchers.IO) {
            while (isActive && !socket.isClosed) {
                val client = runCatching { socket.accept() }.getOrNull() ?: break
                launch(Dispatchers.IO) {
                    handleClient(client)
                }
            }
        }
    }

    private suspend fun handleClient(client: Socket) {
        runCatching {
            client.use { sock ->
                sock.tcpNoDelay = true
                sock.sendBufferSize = SOCKET_BUFFER_BYTES
                sock.receiveBufferSize = SOCKET_BUFFER_BYTES
                sock.soTimeout = READ_TIMEOUT_MS
                val remoteHost = sock.inetAddress?.hostAddress.orEmpty()
                val line = BleEnvelopeFraming.readLineUtf8(sock.inputStream) ?: return
                val envelope = MeshProtocol.decodeEnvelope(line) ?: return

                val reply = if (envelope.envelopeType == MeshEnvelopeType.MEDIA_TRANSFER ||
                    envelope.envelopeType == MeshEnvelopeType.GROUP_MEDIA_TRANSFER
                ) {
                    val media = MeshProtocol.decodeSharedMedia(envelope.payloadJson)
                    if (media == null || media.fileSizeBytes <= 0L || media.fileSizeBytes > ChatMediaStorage.MAX_WIFI_FILE_BYTES + 2L * 1024L * 1024L) {
                        null
                    } else {
                        sock.soTimeout = MEDIA_READ_TIMEOUT_MS
                        val tempFile = ChatMediaStorage.createTempTransferFile(context, "rx_wifi_${envelope.messageId.take(8)}")
                        val receivedOk = runCatching {
                            BufferedOutputStream(FileOutputStream(tempFile), 256 * 1024).use { out ->
                                BleEnvelopeFraming.copyExactBytes(sock.inputStream, out, media.fileSizeBytes)
                            }
                        }.getOrDefault(false)
                        if (receivedOk) {
                            onMediaReceived(envelope, tempFile, remoteHost)
                        } else {
                            runCatching { tempFile.delete() }
                            null
                        }
                    }
                } else {
                    onEnvelopeReceived(envelope, remoteHost)
                }

                if (reply != null) {
                    BleEnvelopeFraming.writeLineUtf8(sock.outputStream, MeshProtocol.encodeEnvelope(reply))
                }
            }
        }
    }

    // --- NSD (mDNS) Registration & Serialized Discovery ---

    private fun registerNsdService(account: UserAccount, port: Int) {
        val manager = nsdManager ?: return
        val serviceInfo = NsdServiceInfo().apply {
            serviceName = "DayPulse-${account.userId.take(6)}"
            serviceType = SERVICE_TYPE
            setPort(port)
            setAttribute("uid", account.userId)
            setAttribute("handle", account.handle)
            setAttribute("name", account.effectiveDisplayName.take(28))
        }

        val listener = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(info: NsdServiceInfo) {
                registeredServiceName = info.serviceName
            }

            override fun onRegistrationFailed(info: NsdServiceInfo, errorCode: Int) = Unit
            override fun onServiceUnregistered(info: NsdServiceInfo) = Unit
            override fun onUnregistrationFailed(info: NsdServiceInfo, errorCode: Int) = Unit
        }
        registrationListener = listener
        runCatching {
            manager.registerService(serviceInfo, NsdManager.PROTOCOL_DNS_SD, listener)
        }
    }

    private fun startNsdDiscovery(myUserId: String) {
        val manager = nsdManager ?: return
        val listener = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(regType: String) = Unit

            override fun onServiceFound(service: NsdServiceInfo) {
                if (!service.serviceType.contains("_daypulse")) return
                if (service.serviceName == registeredServiceName) return
                enqueueResolvePeerService(service, myUserId)
            }

            override fun onServiceLost(service: NsdServiceInfo) {
                val lostPeerId = serviceNameToPeerId.remove(service.serviceName)
                if (lostPeerId != null) {
                    onPeerLost(lostPeerId)
                }
            }

            override fun onDiscoveryStopped(serviceType: String) = Unit
            override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
                discoveryListener = null
            }
            override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) = Unit
        }
        discoveryListener = listener
        runCatching {
            manager.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, listener)
        }.onFailure {
            discoveryListener = null
        }
    }

    private fun stopNsdDiscovery() {
        discoveryListener?.let { listener ->
            runCatching { nsdManager?.stopServiceDiscovery(listener) }
        }
        discoveryListener = null
    }

    private fun enqueueResolvePeerService(service: NsdServiceInfo, myUserId: String) {
        val next: NsdServiceInfo? = synchronized(resolveLock) {
            resolveQueue.addLast(service)
            if (isResolvingNsd) null
            else {
                isResolvingNsd = true
                resolveQueue.removeFirst()
            }
        }
        if (next != null) {
            resolveNextPeerService(next, myUserId)
        }
    }

    @Suppress("DEPRECATION")
    private fun resolveNextPeerService(service: NsdServiceInfo, myUserId: String) {
        val manager = nsdManager
        if (manager == null) {
            synchronized(resolveLock) { isResolvingNsd = false }
            return
        }

        fun drainNext() {
            val next = synchronized(resolveLock) {
                if (resolveQueue.isEmpty()) {
                    isResolvingNsd = false
                    null
                } else {
                    resolveQueue.removeFirst()
                }
            }
            if (next != null) {
                resolveNextPeerService(next, myUserId)
            }
        }

        val resolveListener = object : NsdManager.ResolveListener {
            override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                drainNext()
            }

            override fun onServiceResolved(resolved: NsdServiceInfo) {
                val host = resolved.host?.hostAddress
                val port = resolved.port
                if (!host.isNullOrBlank() && port > 0) {
                    val attrs = resolved.attributes
                    val uid = attrs["uid"]?.toString(StandardCharsets.UTF_8)?.trim().orEmpty()
                    val handle = attrs["handle"]?.toString(StandardCharsets.UTF_8)?.trim().orEmpty()
                    val name = attrs["name"]?.toString(StandardCharsets.UTF_8)?.trim().orEmpty()

                    if (uid.isNotBlank() && uid != myUserId) {
                        serviceNameToPeerId[resolved.serviceName] = uid
                        onPeerDiscovered(
                            NearbyPeer(
                                peerId = uid,
                                handle = handle.ifBlank { "@peer" },
                                displayName = name.ifBlank { handle.removePrefix("@").ifBlank { "DayPulse User" } },
                                transport = MeshTransportType.WIFI,
                                host = host,
                                port = port
                            )
                        )
                    }
                }
                drainNext()
            }
        }

        runCatching {
            manager.resolveService(service, resolveListener)
        }.onFailure {
            drainNext()
        }
    }

    private fun acquireMulticastLock() {
        runCatching {
            val lock = wifiManager?.createMulticastLock("DayPulseNsdLock")?.apply {
                setReferenceCounted(false)
                acquire()
            }
            multicastLock = lock
        }
    }

    private fun releaseMulticastLock() {
        runCatching {
            multicastLock?.let { if (it.isHeld) it.release() }
        }
        multicastLock = null
    }

    companion object {
        const val SERVICE_TYPE = "_daypulse._tcp."
        const val UDP_DISCOVERY_PORT = 45889
        private const val UDP_PROBE_MARKER = "PROBE"
        private const val UDP_REPLY_MARKER = "REPLY"
        private const val UDP_IDLE_BEACON_INTERVAL_MS = 45_000L
        private const val NSD_BURST_DURATION_MS = 20_000L
        private const val CONNECT_TIMEOUT_MS = 3_500
        private const val READ_TIMEOUT_MS = 5_000
        private const val MEDIA_READ_TIMEOUT_MS = 60_000
        private const val SOCKET_BUFFER_BYTES = 512 * 1024
    }
}
