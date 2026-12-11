/*
 * DayPulse — Habit/Task Tracker & Private E2EE Messaging Suite
 * Primary Developer: Osman Sameer Mohammed (@osman-sameer)
 * Repository: https://github.com/osman-sameer/DayPulse
 */

package com.daypulse.app.messaging

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothGattServer
import android.bluetooth.BluetoothGattServerCallback
import android.bluetooth.BluetoothGattService
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.BluetoothServerSocket
import android.bluetooth.BluetoothSocket
import android.bluetooth.le.AdvertiseCallback
import android.bluetooth.le.AdvertiseData
import android.bluetooth.le.AdvertiseSettings
import android.bluetooth.le.BluetoothLeAdvertiser
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.ParcelUuid
import android.util.Base64
import androidx.core.content.ContextCompat
import com.daypulse.app.data.local.ChatMediaStorage
import com.daypulse.app.data.model.ChatMessageType
import com.daypulse.app.data.model.MeshEnvelope
import com.daypulse.app.data.model.MeshEnvelopeType
import com.daypulse.app.data.model.MeshProtocol
import com.daypulse.app.data.model.MeshTransportType
import com.daypulse.app.data.model.NearbyPeer
import com.daypulse.app.data.model.UserAccount
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean

class BluetoothMeshTransport(
    private val context: Context,
    private val scope: CoroutineScope,
    private val onPeerDiscovered: (NearbyPeer) -> Unit,
    private val onEnvelopeReceived: suspend (MeshEnvelope, btAddress: String) -> MeshEnvelope?,
    private val onMediaReceived: suspend (MeshEnvelope, savedFile: File, btAddress: String) -> MeshEnvelope? = { _, _, _ -> null },
    private val onBleTagSpotted: (peerTag: String, freshBtAddress: String) -> Unit = { _, _ -> },
    private val onStatusChanged: () -> Unit = {}
) {

    private val bluetoothManager: BluetoothManager? =
        context.applicationContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private val adapter: BluetoothAdapter?
        get() = bluetoothManager?.adapter

    // Classic RFCOMM server
    private var rfcommServerSocket: BluetoothServerSocket? = null
    private var rfcommServerJob: Job? = null

    // BLE GATT server, advertiser & scanner
    private var gattServer: BluetoothGattServer? = null
    private var envelopeCharacteristic: BluetoothGattCharacteristic? = null
    private var advertiser: BluetoothLeAdvertiser? = null
    private var advertiseCallback: AdvertiseCallback? = null
    private var scanner: BluetoothLeScanner? = null
    private var scanCallback: ScanCallback? = null
    private var scanBoostJob: Job? = null

    // Per-device BLE GATT server buffers & notification pacing
    private val serverAssemblers = ConcurrentHashMap<String, BleEnvelopeFraming.LineAssembler>()
    private val serverDeviceMtus = ConcurrentHashMap<String, Int>()
    private val serverNotifyMutex = ConcurrentHashMap<String, Mutex>()
    private val serverNotifyAck = ConcurrentHashMap<String, CompletableDeferred<Boolean>>()

    // BLE discovery tracking, RPA-rotation-proof peer-tag map & client serialization
    private val bleSeenAddresses = ConcurrentHashMap.newKeySet<String>()
    private val bleDevicesByAddress = ConcurrentHashMap<String, BluetoothDevice>()
    private val bleDeviceByPeerTag = ConcurrentHashMap<String, BluetoothDevice>()
    private val bleAddressByPeerTag = ConcurrentHashMap<String, String>()
    private val classicAddressByPeerId = ConcurrentHashMap<String, String>()
    private val lastTagNotifiedEpochMs = ConcurrentHashMap<String, Long>()
    private val pendingTagWaiters = ConcurrentHashMap<String, CompletableDeferred<BluetoothDevice>>()
    private val lastBleProbeEpochMs = ConcurrentHashMap<String, Long>()
    private val activeBleProbes = ConcurrentHashMap.newKeySet<String>()
    private val gattClientMutex = Mutex()

    @Volatile
    private var currentAccount: UserAccount? = null

    @Volatile
    private var currentWifiPortProvider: () -> Int = { 0 }

    @Volatile
    private var currentWifiIpProvider: () -> String? = { null }

    @Volatile
    var isRunning: Boolean = false
        private set

    @Volatile
    var isAdvertising: Boolean = false
        private set

    @Volatile
    var isScanning: Boolean = false
        private set

    fun hasBluetoothPermissions(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
                PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) ==
                PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_ADVERTISE) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
        }
    }

    fun hasScanAndConnectPermissions(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) ==
                PackageManager.PERMISSION_GRANTED &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_SCAN) ==
                PackageManager.PERMISSION_GRANTED
        } else {
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
                PackageManager.PERMISSION_GRANTED
        }
    }

    fun isBluetoothEnabled(): Boolean = runCatching {
        adapter?.isEnabled == true
    }.getOrDefault(false)

    @SuppressLint("MissingPermission")
    fun start(
        account: UserAccount,
        wifiPortProvider: () -> Int,
        wifiIpProvider: () -> String?
    ) {
        currentAccount = account
        currentWifiPortProvider = wifiPortProvider
        currentWifiIpProvider = wifiIpProvider

        if (!account.isSignedIn || !hasScanAndConnectPermissions()) {
            stop()
            return
        }
        val btAdapter = adapter
        if (btAdapter == null || !btAdapter.isEnabled) {
            stop()
            return
        }

        // Start any subsystem that isn't already running (avoid tearing down active sockets!)
        if (rfcommServerSocket == null) {
            startRfcommServer(btAdapter)
        }
        if (gattServer == null) {
            startBleGattServer()
        }
        if (!isAdvertising && hasBluetoothPermissions()) {
            startBleAdvertising(btAdapter, account, lowLatency = false)
        }
        // Battery-smart discovery: run a brief 15s low-power BLE scan burst on start, then stop active scanning!
        // Passive GATT + RFCOMM servers stay ready 24/7 at ~0% battery; manual Scan or outbound BT calls scan on-demand.
        if (!isScanning && scanBoostJob?.isActive != true) {
            startBleScanning(btAdapter, lowLatency = false)
            scanBoostJob = scope.launch(Dispatchers.IO) {
                delay(15_000L)
                if (isRunning) {
                    stopBleScanning()
                }
            }
        }

        isRunning = rfcommServerSocket != null || gattServer != null || isAdvertising || isScanning
    }

    @SuppressLint("MissingPermission")
    fun stop() {
        isRunning = false
        scanBoostJob?.cancel()
        scanBoostJob = null

        stopBleScanning()
        stopBleAdvertising()
        stopBleGattServer()

        rfcommServerJob?.cancel()
        rfcommServerJob = null
        runCatching { rfcommServerSocket?.close() }
        rfcommServerSocket = null

        serverAssemblers.clear()
        serverDeviceMtus.clear()
        serverNotifyAck.values.forEach { it.complete(false) }
        serverNotifyAck.clear()
        serverNotifyMutex.clear()
        lastBleProbeEpochMs.clear()
        activeBleProbes.clear()
        bleDeviceByPeerTag.clear()
        bleAddressByPeerTag.clear()
        classicAddressByPeerId.clear()
        lastTagNotifiedEpochMs.clear()
        pendingTagWaiters.values.forEach { it.cancel() }
        pendingTagWaiters.clear()
    }

    /**
     * Triggers an immediate high-speed BLE scan boost + parallel bonded phone probe
     * without closing the running GATT/RFCOMM servers.
     */
    @SuppressLint("MissingPermission")
    suspend fun scanNow(account: UserAccount, localWifiPort: Int, localWifiIp: String?) = withContext(Dispatchers.IO) {
        currentAccount = account
        if (!account.isSignedIn || !hasScanAndConnectPermissions()) return@withContext
        val btAdapter = adapter ?: return@withContext
        if (!btAdapter.isEnabled) return@withContext

        if (!isRunning) {
            start(account, { localWifiPort }, { localWifiIp })
        }

        // Clear BLE probe throttle so all nearby DayPulse phones are re-verified right away
        lastBleProbeEpochMs.clear()

        // Restart BLE scanner in LOW_LATENCY mode for a 12s burst, then stop active scanning to save battery
        stopBleScanning()
        startBleScanning(btAdapter, lowLatency = true)
        if (hasBluetoothPermissions()) {
            startBleAdvertising(btAdapter, account, lowLatency = true)
        }
        scanBoostJob?.cancel()
        scanBoostJob = scope.launch(Dispatchers.IO) {
            delay(12_000L)
            if (isRunning) {
                stopBleScanning()
                // Drop BLE advertising back down to low-power 1 Hz steady-state
                if (isBluetoothEnabled() && hasBluetoothPermissions()) {
                    adapter?.let { ad -> currentAccount?.let { acc -> startBleAdvertising(ad, acc, lowLatency = false) } }
                }
            }
        }

        // Probe already-paired phone/tablet devices concurrently in the background
        probeBondedDevices(account, localWifiPort, localWifiIp)
    }

    @SuppressLint("MissingPermission")
    suspend fun probeBondedDevices(
        account: UserAccount,
        localWifiPort: Int,
        localWifiIp: String? = null
    ) = withContext(Dispatchers.IO) {
        if (!account.isSignedIn || !hasScanAndConnectPermissions()) return@withContext
        val btAdapter = adapter ?: return@withContext
        if (!btAdapter.isEnabled) return@withContext

        val bonded = runCatching { btAdapter.bondedDevices.orEmpty() }.getOrDefault(emptySet())
        val phoneCandidates = bonded.filter { device ->
            val major = runCatching { device.bluetoothClass?.majorDeviceClass }.getOrNull()
            // Skip audio headsets, speakers, keyboards, wearables, printers, health monitors
            major == null ||
                major == BluetoothClass.Device.Major.PHONE ||
                major == BluetoothClass.Device.Major.COMPUTER ||
                major == BluetoothClass.Device.Major.UNCATEGORIZED ||
                major == BluetoothClass.Device.Major.MISC
        }
        if (phoneCandidates.isEmpty()) return@withContext

        val hello = buildHelloEnvelope(account, localWifiPort, localWifiIp)
        coroutineScope {
            phoneCandidates.map { device ->
                async(Dispatchers.IO) {
                    val address = device.address ?: return@async
                    val reply = withTimeoutOrNull(4_500L) {
                        sendEnvelopeViaRfcomm(address, hello)
                    }
                    if (reply != null && reply.senderId.isNotBlank() && reply.senderId != account.userId) {
                        classicAddressByPeerId[reply.senderId] = address
                        val hintedIp = parseValidIpv4(reply.bodyText)
                        val hintedPort = reply.senderPort.takeIf { it > 0 }
                        onPeerDiscovered(
                            NearbyPeer(
                                peerId = reply.senderId,
                                handle = reply.senderHandle.ifBlank { "@peer" },
                                displayName = reply.senderName.ifBlank { device.name ?: "Bluetooth Friend" },
                                transport = MeshTransportType.BLUETOOTH,
                                host = hintedIp,
                                port = hintedPort,
                                bluetoothAddress = address,
                                bluetoothIsBle = false
                            )
                        )
                    }
                }
            }.awaitAll()
        }
    }

    /**
     * Resolves the freshest Bluetooth path for [peerId] (immune to Android 15-min BLE RPA MAC rotation):
     * 1. If [fallbackBtAddress] is Classic-paired (bonded), tries high-bandwidth Classic RFCOMM first.
     * 2. Uses the live BLE [BluetoothDevice] tracked by DayPulse's 10-char `peerTag` advertisement.
     * 3. If the cached BLE address failed or was missing (e.g., RPA rotated), triggers a quick 3s
     *    LOW_LATENCY BLE lookup for that peer tag and immediately sends via chunked BLE GATT.
     */
    @SuppressLint("MissingPermission")
    suspend fun sendEnvelopeToPeer(
        peerId: String?,
        fallbackBtAddress: String?,
        envelope: MeshEnvelope
    ): MeshEnvelope? = withContext(Dispatchers.IO) {
        if (!hasScanAndConnectPermissions()) return@withContext null
        val btAdapter = adapter ?: return@withContext null
        if (!btAdapter.isEnabled) return@withContext null

        val peerTag = peerId?.takeIf { it.isNotBlank() }?.take(10)

        // 1. Paired Classic Bluetooth fast path (permanent MAC + higher bandwidth)
        if (!fallbackBtAddress.isNullOrBlank() && isAddressBonded(btAdapter, fallbackBtAddress)) {
            val rfcommReply = withTimeoutOrNull(4_500L) {
                sendEnvelopeViaRfcomm(fallbackBtAddress, envelope)
            }
            if (rfcommReply != null) return@withContext rfcommReply
        }

        // 2. Live BLE device keyed by peerTag (survives BLE MAC rotation!)
        val liveTagDevice = peerTag?.let { bleDeviceByPeerTag[it] }
        if (liveTagDevice != null) {
            val bleReply = sendEnvelopeViaBleGattWithRetry(liveTagDevice, envelope)
            if (bleReply != null) return@withContext bleReply
        }

        // 3. Fallback to last known Bluetooth address (BLE GATT if BLE-seen, else RFCOMM -> BLE)
        if (!fallbackBtAddress.isNullOrBlank() && fallbackBtAddress != liveTagDevice?.address) {
            val cachedDevice = bleDevicesByAddress[fallbackBtAddress]
                ?: runCatching { btAdapter.getRemoteDevice(fallbackBtAddress) }.getOrNull()
            if (cachedDevice != null) {
                val reply = if (bleSeenAddresses.contains(fallbackBtAddress)) {
                    sendEnvelopeViaBleGattWithRetry(cachedDevice, envelope)
                } else {
                    sendEnvelopeViaRfcomm(fallbackBtAddress, envelope)
                        ?: sendEnvelopeViaBleGattWithRetry(cachedDevice, envelope)
                }
                if (reply != null) return@withContext reply
            }
        }

        // 4. On-demand 3-second LOW_LATENCY BLE lookup for peerTag (catches freshly rotated RPA!)
        if (peerTag != null) {
            val refreshedDevice = awaitBleDeviceForPeerTag(btAdapter, peerTag, BLE_LOOKUP_TIMEOUT_MS)
            if (refreshedDevice != null && refreshedDevice.address != liveTagDevice?.address) {
                val retryReply = sendEnvelopeViaBleGattWithRetry(refreshedDevice, envelope)
                if (retryReply != null) return@withContext retryReply
            }
        }

        null
    }

    @SuppressLint("MissingPermission")
    suspend fun sendEnvelope(bluetoothAddress: String, envelope: MeshEnvelope): MeshEnvelope? =
        sendEnvelopeToPeer(
            peerId = envelope.targetPeerId.takeIf { it.isNotBlank() },
            fallbackBtAddress = bluetoothAddress,
            envelope = envelope
        )

    /**
     * Streams a binary media/file attachment over Bluetooth (already E2EE-encrypted when [e2eeSharedKey] != null):
     * 1. Paired Classic RFCOMM (raw binary streaming, no Base64 bloat, up to 150 MB).
     * 2. Unpaired BLE GATT (auto-compresses large photos to <= ~250 KB JPEG before E2EE-encrypting;
     *    supports files up to 2.5 MB with live chunk progress!).
     */
    @SuppressLint("MissingPermission")
    suspend fun sendMediaToPeer(
        peerId: String?,
        fallbackBtAddress: String?,
        envelope: MeshEnvelope,
        plainReadableFile: File,
        e2eeWireFile: File,
        realMediaPayloadJson: String,
        e2eeSharedKey: ByteArray?,
        onProgress: (Float) -> Unit = {}
    ): MeshEnvelope? = withContext(Dispatchers.IO) {
        if (!plainReadableFile.exists() || !e2eeWireFile.exists()) return@withContext null
        if (!hasScanAndConnectPermissions()) return@withContext null
        val btAdapter = adapter ?: return@withContext null
        if (!btAdapter.isEnabled) return@withContext null

        // 1. Paired Classic Bluetooth RFCOMM (fast raw binary streaming!)
        if (!fallbackBtAddress.isNullOrBlank() && isAddressBonded(btAdapter, fallbackBtAddress)) {
            val rfcommReply = sendMediaViaRfcomm(fallbackBtAddress, envelope, e2eeWireFile, onProgress)
            if (rfcommReply != null) return@withContext rfcommReply
        }

        // 2. Unpaired BLE GATT path: optimize large photos if needed, then E2EE-encrypt for BLE
        var tempOptimizedPlain: File? = null
        var tempOptimizedWire: File? = null
        try {
            val realMeta = MeshProtocol.decodeSharedMedia(realMediaPayloadJson)
            var fileToEncode = e2eeWireFile
            var effectiveEnvelope = envelope

            if (envelope.chatType == ChatMessageType.SHARED_IMAGE && realMeta != null) {
                val optimized = ChatMediaStorage.createBleOptimizedImageCopy(context, plainReadableFile, realMeta.mimeType)
                if (optimized != null) {
                    tempOptimizedPlain = optimized
                    val updatedRealMeta = realMeta.copy(
                        fileSizeBytes = optimized.length(),
                        mimeType = "image/jpeg"
                    )
                    val updatedRealJson = MeshProtocol.encodeSharedMedia(updatedRealMeta)
                    if (e2eeSharedKey != null) {
                        val encTemp = ChatMediaStorage.createTempTransferFile(context, "ble_e2ee")
                        val encOk = java.io.FileInputStream(optimized).use { input ->
                            FileOutputStream(encTemp).use { out ->
                                MeshCryptoEngine.encryptStream(input, out, e2eeSharedKey)
                            }
                        }
                        if (encOk) {
                            tempOptimizedWire = encTemp
                            fileToEncode = encTemp
                            val aad = "${envelope.messageId}|${envelope.senderId}"
                            val encMetaStr = MeshCryptoEngine.encryptText(updatedRealJson, e2eeSharedKey, aad)
                            val outerMeta = com.daypulse.app.data.model.SharedMediaPayload(
                                fileName = "encrypted.dpe",
                                mimeType = "application/octet-stream",
                                fileSizeBytes = encTemp.length(),
                                caption = encMetaStr
                            )
                            effectiveEnvelope = envelope.copy(
                                isEncrypted = true,
                                payloadJson = MeshProtocol.encodeSharedMedia(outerMeta)
                            )
                        }
                    } else {
                        fileToEncode = optimized
                        effectiveEnvelope = envelope.copy(payloadJson = updatedRealJson)
                    }
                }
            }

            if (fileToEncode.length() > ChatMediaStorage.MAX_BLE_FILE_BYTES + 128L * 1024L) {
                return@withContext null
            }

            val peerTag = peerId?.takeIf { it.isNotBlank() }?.take(10)
            val targetDevice = peerTag?.let { bleDeviceByPeerTag[it] }
                ?: fallbackBtAddress?.let {
                    bleDevicesByAddress[it] ?: runCatching { btAdapter.getRemoteDevice(it) }.getOrNull()
                }
                ?: peerTag?.let { awaitBleDeviceForPeerTag(btAdapter, it, BLE_LOOKUP_TIMEOUT_MS) }
                ?: return@withContext null

            val b64 = Base64.encodeToString(fileToEncode.readBytes(), Base64.NO_WRAP)
            val bleEnvelope = effectiveEnvelope.copy(bodyText = b64)

            val first = sendEnvelopeViaBleGatt(
                device = targetDevice,
                envelope = bleEnvelope,
                timeoutMs = BLE_MEDIA_GATT_TIMEOUT_MS,
                onProgress = onProgress
            )
            if (first != null) return@withContext first

            // If target RPA rotated, rescan once for peerTag and retry
            if (peerTag != null) {
                val refreshed = awaitBleDeviceForPeerTag(btAdapter, peerTag, BLE_LOOKUP_TIMEOUT_MS)
                if (refreshed != null) {
                    return@withContext sendEnvelopeViaBleGatt(
                        device = refreshed,
                        envelope = bleEnvelope,
                        timeoutMs = BLE_MEDIA_GATT_TIMEOUT_MS,
                        onProgress = onProgress
                    )
                }
            }
            null
        } finally {
            runCatching { tempOptimizedPlain?.delete() }
            runCatching { tempOptimizedWire?.delete() }
        }
    }

    @SuppressLint("MissingPermission")
    fun ensureAdvertisingActive() {
        val btAdapter = adapter ?: return
        val account = currentAccount ?: return
        if (!account.isSignedIn || !btAdapter.isEnabled || !hasBluetoothPermissions()) return
        if (!isAdvertising) {
            startBleAdvertising(btAdapter, account)
        }
    }

    /**
     * Resolves the peer's live **advertising** BLE [BluetoothDevice] for unpaired BLE L2CAP CoC
     * voice calling (immune to 15-min Android RPA rotation).
     */
    @SuppressLint("MissingPermission")
    suspend fun resolveLiveBleDeviceForPeer(
        peerId: String,
        fallbackBtAddress: String?,
        forceFreshScan: Boolean = false
    ): BluetoothDevice? = withContext(Dispatchers.IO) {
        if (!hasScanAndConnectPermissions()) return@withContext null
        val btAdapter = adapter ?: return@withContext null
        if (!btAdapter.isEnabled) return@withContext null

        val peerTag = peerId.takeIf { it.isNotBlank() }?.take(10)
        if (!forceFreshScan) {
            peerTag?.let { bleDeviceByPeerTag[it] }?.let { return@withContext it }
            if (!fallbackBtAddress.isNullOrBlank() && bleSeenAddresses.contains(fallbackBtAddress)) {
                bleDevicesByAddress[fallbackBtAddress]?.let { return@withContext it }
            }
        }
        if (peerTag != null) {
            awaitBleDeviceForPeerTag(btAdapter, peerTag, BLE_LOOKUP_TIMEOUT_MS)?.let {
                return@withContext it
            }
        }
        if (!fallbackBtAddress.isNullOrBlank()) {
            return@withContext bleDevicesByAddress[fallbackBtAddress]
                ?: runCatching { btAdapter.getRemoteDevice(fallbackBtAddress) }.getOrNull()
        }
        null
    }

    /**
     * Resolves a Classic Bluetooth BR/EDR bonded address for [peerId], unaffected by BLE RPA updates.
     */
    @SuppressLint("MissingPermission")
    fun resolveClassicAddressForPeer(peerId: String, fallbackBtAddress: String?): String? {
        val btAdapter = adapter ?: return null
        if (!btAdapter.isEnabled || !hasScanAndConnectPermissions()) return null
        classicAddressByPeerId[peerId]?.let { cached ->
            if (isAddressBonded(btAdapter, cached)) return cached
        }
        if (!fallbackBtAddress.isNullOrBlank() && isAddressBonded(btAdapter, fallbackBtAddress)) {
            return fallbackBtAddress
        }
        return null
    }

    @SuppressLint("MissingPermission")
    private fun isAddressBonded(btAdapter: BluetoothAdapter, address: String): Boolean = runCatching {
        btAdapter.bondedDevices.orEmpty().any { it.address.equals(address, ignoreCase = true) }
    }.getOrDefault(false)

    @SuppressLint("MissingPermission")
    private suspend fun awaitBleDeviceForPeerTag(
        btAdapter: BluetoothAdapter,
        peerTag: String,
        timeoutMs: Long
    ): BluetoothDevice? {
        val waiter = CompletableDeferred<BluetoothDevice>()
        pendingTagWaiters[peerTag] = waiter
        // Boost scan to LOW_LATENCY so the target's advertisement arrives within ~200-800ms
        stopBleScanning()
        startBleScanning(btAdapter, lowLatency = true)
        return try {
            withTimeoutOrNull(timeoutMs) { waiter.await() }
        } finally {
            pendingTagWaiters.remove(peerTag, waiter)
            if (isRunning && isBluetoothEnabled() && hasScanAndConnectPermissions()) {
                scanBoostJob?.cancel()
                scanBoostJob = scope.launch(Dispatchers.IO) {
                    delay(8_000L)
                    if (isRunning && isBluetoothEnabled() && hasScanAndConnectPermissions()) {
                        stopBleScanning()
                        adapter?.let { startBleScanning(it, lowLatency = false) }
                    }
                }
            }
        }
    }

    // --- BLE GATT Server (accepts connections from unpaired nearby DayPulse devices!) ---

    @SuppressLint("MissingPermission")
    private fun startBleGattServer() {
        val manager = bluetoothManager ?: return
        runCatching {
            val callback = object : BluetoothGattServerCallback() {
                override fun onConnectionStateChange(device: BluetoothDevice, status: Int, newState: Int) {
                    val addr = device.address ?: return
                    if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                        serverAssemblers.remove(addr)
                        serverDeviceMtus.remove(addr)
                        serverNotifyAck.remove(addr)?.complete(false)
                    } else if (newState == BluetoothProfile.STATE_CONNECTED) {
                        bleSeenAddresses.add(addr)
                        bleDevicesByAddress[addr] = device
                    }
                }

                override fun onMtuChanged(device: BluetoothDevice, mtu: Int) {
                    device.address?.let { serverDeviceMtus[it] = mtu }
                }

                override fun onDescriptorWriteRequest(
                    device: BluetoothDevice,
                    requestId: Int,
                    descriptor: BluetoothGattDescriptor,
                    preparedWrite: Boolean,
                    responseNeeded: Boolean,
                    offset: Int,
                    value: ByteArray?
                ) {
                    if (responseNeeded) {
                        runCatching {
                            gattServer?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, offset, null)
                        }
                    }
                }

                override fun onDescriptorReadRequest(
                    device: BluetoothDevice,
                    requestId: Int,
                    offset: Int,
                    descriptor: BluetoothGattDescriptor
                ) {
                    runCatching {
                        gattServer?.sendResponse(
                            device,
                            requestId,
                            BluetoothGatt.GATT_SUCCESS,
                            offset,
                            BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                        )
                    }
                }

                override fun onCharacteristicWriteRequest(
                    device: BluetoothDevice,
                    requestId: Int,
                    characteristic: BluetoothGattCharacteristic,
                    preparedWrite: Boolean,
                    responseNeeded: Boolean,
                    offset: Int,
                    value: ByteArray?
                ) {
                    if (responseNeeded) {
                        runCatching {
                            gattServer?.sendResponse(device, requestId, BluetoothGatt.GATT_SUCCESS, offset, null)
                        }
                    }
                    if (characteristic.uuid != CHAR_ENVELOPE_UUID || value == null || value.isEmpty()) return
                    val addr = device.address ?: return
                    bleSeenAddresses.add(addr)
                    bleDevicesByAddress[addr] = device

                    val assembler = serverAssemblers.computeIfAbsent(addr) { BleEnvelopeFraming.LineAssembler() }
                    val lines = assembler.append(value)
                    for (line in lines) {
                        scope.launch(Dispatchers.IO) {
                            val envelope = MeshProtocol.decodeEnvelope(line) ?: return@launch
                            val reply = if ((envelope.envelopeType == MeshEnvelopeType.MEDIA_TRANSFER ||
                                    envelope.envelopeType == MeshEnvelopeType.GROUP_MEDIA_TRANSFER) &&
                                envelope.bodyText.isNotBlank()
                            ) {
                                val media = MeshProtocol.decodeSharedMedia(envelope.payloadJson)
                                if (media == null) {
                                    null
                                } else {
                                    val tempFile = ChatMediaStorage.createTempTransferFile(context, "rx_ble_${envelope.messageId.take(8)}")
                                    val decodedOk = runCatching {
                                        val rawBytes = Base64.decode(envelope.bodyText, Base64.DEFAULT)
                                        FileOutputStream(tempFile).use { it.write(rawBytes) }
                                        rawBytes.isNotEmpty()
                                    }.getOrDefault(false)
                                    if (decodedOk) {
                                        onMediaReceived(envelope.copy(bodyText = ""), tempFile, addr)
                                    } else {
                                        runCatching { tempFile.delete() }
                                        null
                                    }
                                }
                            } else {
                                onEnvelopeReceived(envelope, addr)
                            }
                            if (reply != null) {
                                sendServerNotificationReply(device, reply)
                            }
                        }
                    }
                }

                override fun onNotificationSent(device: BluetoothDevice, status: Int) {
                    val addr = device.address ?: return
                    serverNotifyAck.remove(addr)?.complete(status == BluetoothGatt.GATT_SUCCESS)
                }
            }

            val server = manager.openGattServer(context, callback) ?: return
            val service = BluetoothGattService(
                DAYPULSE_BLE_SERVICE_UUID,
                BluetoothGattService.SERVICE_TYPE_PRIMARY
            )
            val envChar = BluetoothGattCharacteristic(
                CHAR_ENVELOPE_UUID,
                BluetoothGattCharacteristic.PROPERTY_WRITE or
                    BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE or
                    BluetoothGattCharacteristic.PROPERTY_NOTIFY,
                BluetoothGattCharacteristic.PERMISSION_WRITE
            )
            val cccd = BluetoothGattDescriptor(
                CCCD_UUID,
                BluetoothGattDescriptor.PERMISSION_READ or BluetoothGattDescriptor.PERMISSION_WRITE
            )
            envChar.addDescriptor(cccd)
            service.addCharacteristic(envChar)
            server.addService(service)

            gattServer = server
            envelopeCharacteristic = envChar
        }
    }

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    private suspend fun sendServerNotificationReply(device: BluetoothDevice, reply: MeshEnvelope) {
        val server = gattServer ?: return
        val char = envelopeCharacteristic ?: return
        val addr = device.address ?: return
        val mutex = serverNotifyMutex.computeIfAbsent(addr) { Mutex() }

        mutex.withLock {
            val mtu = serverDeviceMtus[addr] ?: 23
            val maxChunk = (mtu - 3).coerceIn(20, 509)
            val chunks = BleEnvelopeFraming.frameToChunks(MeshProtocol.encodeEnvelope(reply), maxChunk)
            for (chunk in chunks) {
                val ack = CompletableDeferred<Boolean>()
                serverNotifyAck[addr] = ack
                val dispatched = runCatching {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        server.notifyCharacteristicChanged(device, char, false, chunk) ==
                            BluetoothGatt.GATT_SUCCESS
                    } else {
                        char.value = chunk
                        server.notifyCharacteristicChanged(device, char, false)
                    }
                }.getOrDefault(false)
                if (!dispatched) {
                    serverNotifyAck.remove(addr)
                    break
                }
                val ok = withTimeoutOrNull(2_000L) { ack.await() } ?: false
                if (!ok) break
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun stopBleGattServer() {
        runCatching { gattServer?.close() }
        gattServer = null
        envelopeCharacteristic = null
    }

    // --- BLE Advertising (makes this DayPulse phone searchable to all nearby DayPulse devices!) ---

    @SuppressLint("MissingPermission")
    private fun startBleAdvertising(btAdapter: BluetoothAdapter, account: UserAccount, lowLatency: Boolean = false) {
        val leAdvertiser = runCatching { btAdapter.bluetoothLeAdvertiser }.getOrNull() ?: return
        stopBleAdvertising()

        val settings = AdvertiseSettings.Builder()
            .setAdvertiseMode(
                if (lowLatency) AdvertiseSettings.ADVERTISE_MODE_LOW_LATENCY
                else AdvertiseSettings.ADVERTISE_MODE_LOW_POWER
            )
            .setTxPowerLevel(
                if (lowLatency) AdvertiseSettings.ADVERTISE_TX_POWER_HIGH
                else AdvertiseSettings.ADVERTISE_TX_POWER_MEDIUM
            )
            .setConnectable(true)
            .setTimeout(0)
            .build()

        // Primary adv packet: 128-bit DayPulse Service UUID (21 bytes total, always fits 31B BLE limit)
        val advertiseData = AdvertiseData.Builder()
            .setIncludeDeviceName(false)
            .setIncludeTxPowerLevel(false)
            .addServiceUuid(ParcelUuid(DAYPULSE_BLE_SERVICE_UUID))
            .build()

        // Scan response: short peer tag so nearby scanners identify our DayPulse instance cleanly
        val shortTag = account.userId.take(10).toByteArray(StandardCharsets.UTF_8)
        val scanResponse = AdvertiseData.Builder()
            .setIncludeDeviceName(false)
            .addManufacturerData(DAYPULSE_MANUFACTURER_ID, shortTag)
            .build()

        val callback = object : AdvertiseCallback() {
            override fun onStartSuccess(settingsInEffect: AdvertiseSettings?) {
                isAdvertising = true
                isRunning = true
                onStatusChanged()
            }

            override fun onStartFailure(errorCode: Int) {
                isAdvertising = false
                onStatusChanged()
            }
        }

        advertiser = leAdvertiser
        advertiseCallback = callback
        runCatching {
            leAdvertiser.startAdvertising(settings, advertiseData, scanResponse, callback)
        }.onFailure {
            isAdvertising = false
        }
    }

    @SuppressLint("MissingPermission")
    private fun stopBleAdvertising() {
        advertiseCallback?.let { cb ->
            runCatching { advertiser?.stopAdvertising(cb) }
        }
        advertiseCallback = null
        advertiser = null
        isAdvertising = false
    }

    // --- BLE Scanning (discovers every nearby phone running DayPulse!) ---

    @SuppressLint("MissingPermission")
    private fun startBleScanning(btAdapter: BluetoothAdapter, lowLatency: Boolean) {
        val leScanner = runCatching { btAdapter.bluetoothLeScanner }.getOrNull() ?: return
        stopBleScanning()

        val filter = ScanFilter.Builder()
            .setServiceUuid(ParcelUuid(DAYPULSE_BLE_SERVICE_UUID))
            .build()

        val settings = ScanSettings.Builder()
            .setScanMode(
                if (lowLatency) ScanSettings.SCAN_MODE_LOW_LATENCY
                else ScanSettings.SCAN_MODE_LOW_POWER
            )
            .setReportDelay(0L)
            .build()

        val callback = object : ScanCallback() {
            override fun onScanResult(callbackType: Int, result: ScanResult) {
                handleBleScanResult(result)
            }

            override fun onBatchScanResults(results: MutableList<ScanResult>) {
                results.forEach { handleBleScanResult(it) }
            }

            override fun onScanFailed(errorCode: Int) {
                isScanning = false
            }
        }

        scanner = leScanner
        scanCallback = callback
        runCatching {
            leScanner.startScan(listOf(filter), settings, callback)
            isScanning = true
        }.onFailure {
            isScanning = false
        }
    }

    @SuppressLint("MissingPermission")
    private fun stopBleScanning() {
        scanCallback?.let { cb ->
            runCatching { scanner?.stopScan(cb) }
        }
        scanCallback = null
        scanner = null
        isScanning = false
    }

    @SuppressLint("MissingPermission")
    private fun handleBleScanResult(result: ScanResult) {
        val account = currentAccount ?: return
        if (!account.isSignedIn) return

        val device = result.device ?: return
        val address = device.address ?: return

        // Skip our own advertisement if echoed back
        val mfgBytes = result.scanRecord?.getManufacturerSpecificData(DAYPULSE_MANUFACTURER_ID)
        val remoteTag = mfgBytes?.toString(StandardCharsets.UTF_8).orEmpty()
        if (remoteTag.isNotEmpty() && remoteTag == account.userId.take(10)) return

        bleSeenAddresses.add(address)
        bleDevicesByAddress[address] = device

        // Track live BLE device by peerTag (survives Android 15-minute BLE RPA rotation!)
        val now = System.currentTimeMillis()
        if (remoteTag.isNotEmpty()) {
            val prevAddr = bleAddressByPeerTag.put(remoteTag, address)
            bleDeviceByPeerTag[remoteTag] = device
            pendingTagWaiters.remove(remoteTag)?.complete(device)

            val lastNotified = lastTagNotifiedEpochMs[remoteTag] ?: 0L
            if (prevAddr != address || now - lastNotified >= BLE_TAG_REFRESH_COOLDOWN_MS) {
                lastTagNotifiedEpochMs[remoteTag] = now
                onBleTagSpotted(remoteTag, address)
            }
        }

        val lastProbe = lastBleProbeEpochMs[address] ?: 0L
        if (now - lastProbe < BLE_PROBE_COOLDOWN_MS) return
        if (!activeBleProbes.add(address)) return

        scope.launch(Dispatchers.IO) {
            try {
                lastBleProbeEpochMs[address] = System.currentTimeMillis()
                val hello = buildHelloEnvelope(
                    account = account,
                    localWifiPort = currentWifiPortProvider(),
                    localWifiIp = currentWifiIpProvider()
                )
                val reply = sendEnvelopeViaBleGattWithRetry(device, hello)
                if (reply != null && reply.senderId.isNotBlank() && reply.senderId != account.userId) {
                    val replyTag = reply.senderId.take(10)
                    bleDeviceByPeerTag[replyTag] = device
                    bleAddressByPeerTag[replyTag] = address
                    val hintedIp = parseValidIpv4(reply.bodyText)
                    val hintedPort = reply.senderPort.takeIf { it > 0 }
                    onPeerDiscovered(
                        NearbyPeer(
                            peerId = reply.senderId,
                            handle = reply.senderHandle.ifBlank { "@peer" },
                            displayName = reply.senderName.ifBlank {
                                runCatching { device.name }.getOrNull() ?: "DayPulse User"
                            },
                            transport = MeshTransportType.BLUETOOTH,
                            host = hintedIp,
                            port = hintedPort,
                            bluetoothAddress = address,
                            bluetoothIsBle = true
                        )
                    )
                } else {
                    // Failed probe -> allow retry sooner
                    lastBleProbeEpochMs[address] = System.currentTimeMillis() - (BLE_PROBE_COOLDOWN_MS - 4_000L)
                }
            } finally {
                activeBleProbes.remove(address)
            }
        }
    }

    // --- BLE GATT Client (reliable chunked request-reply over BLE with transient-error retry!) ---

    @SuppressLint("MissingPermission")
    private suspend fun sendEnvelopeViaBleGattWithRetry(
        device: BluetoothDevice,
        envelope: MeshEnvelope
    ): MeshEnvelope? {
        val first = sendEnvelopeViaBleGatt(device, envelope)
        if (first != null) return first
        // Retry once after brief settle to recover from transient Android GATT_ERROR (133)
        delay(350L)
        return sendEnvelopeViaBleGatt(device, envelope)
    }

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    private suspend fun sendEnvelopeViaBleGatt(
        device: BluetoothDevice,
        envelope: MeshEnvelope,
        timeoutMs: Long = BLE_GATT_TIMEOUT_MS,
        onProgress: (Float) -> Unit = {}
    ): MeshEnvelope? = gattClientMutex.withLock {
        withContext(Dispatchers.IO) {
            val btAdapter = adapter ?: return@withContext null
            if (!btAdapter.isEnabled || !hasScanAndConnectPermissions()) return@withContext null

            val resultDeferred = CompletableDeferred<MeshEnvelope?>()
            val closed = AtomicBoolean(false)
            val replyAssembler = BleEnvelopeFraming.LineAssembler()
            var gattRef: BluetoothGatt? = null
            var targetChar: BluetoothGattCharacteristic? = null
            var chunksToWrite: List<ByteArray> = emptyList()
            var nextChunkIndex = 0
            var negotiatedMtu = 23

            fun finish(reply: MeshEnvelope?) {
                if (closed.compareAndSet(false, true)) {
                    runCatching { gattRef?.disconnect() }
                    runCatching { gattRef?.close() }
                    gattRef = null
                    resultDeferred.complete(reply)
                }
            }

            fun writeNextChunk(gatt: BluetoothGatt) {
                val char = targetChar ?: return finish(null)
                if (nextChunkIndex >= chunksToWrite.size) return
                val payload = chunksToWrite[nextChunkIndex++]
                val ok = runCatching {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        gatt.writeCharacteristic(
                            char,
                            payload,
                            BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
                        ) == BluetoothGatt.GATT_SUCCESS
                    } else {
                        char.writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
                        char.value = payload
                        gatt.writeCharacteristic(char)
                    }
                }.getOrDefault(false)
                if (!ok) finish(null)
            }

            fun handleIncomingNotification(value: ByteArray) {
                val lines = replyAssembler.append(value)
                val firstLine = lines.firstOrNull() ?: return
                val decoded = MeshProtocol.decodeEnvelope(firstLine)
                finish(decoded)
            }

            val callback = object : BluetoothGattCallback() {
                override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
                    if (status != BluetoothGatt.GATT_SUCCESS) {
                        finish(null)
                        return
                    }
                    if (newState == BluetoothProfile.STATE_CONNECTED) {
                        runCatching { gatt.requestConnectionPriority(BluetoothGatt.CONNECTION_PRIORITY_HIGH) }
                        scope.launch(Dispatchers.IO) {
                            delay(50L)
                            if (closed.get()) return@launch
                            val requestedMtu = runCatching { gatt.requestMtu(517) }.getOrDefault(false)
                            if (!requestedMtu) {
                                runCatching { gatt.discoverServices() }.onFailure { finish(null) }
                            }
                        }
                    } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                        finish(null)
                    }
                }

                override fun onMtuChanged(gatt: BluetoothGatt, mtu: Int, status: Int) {
                    if (status == BluetoothGatt.GATT_SUCCESS) {
                        negotiatedMtu = mtu
                    }
                    runCatching { gatt.discoverServices() }.onFailure { finish(null) }
                }

                override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
                    if (status != BluetoothGatt.GATT_SUCCESS) {
                        finish(null)
                        return
                    }
                    val service = gatt.getService(DAYPULSE_BLE_SERVICE_UUID)
                    val char = service?.getCharacteristic(CHAR_ENVELOPE_UUID)
                    if (char == null) {
                        finish(null)
                        return
                    }
                    targetChar = char
                    val maxChunk = (negotiatedMtu - 3).coerceIn(20, 509)
                    chunksToWrite = BleEnvelopeFraming.frameToChunks(MeshProtocol.encodeEnvelope(envelope), maxChunk)
                    nextChunkIndex = 0

                    gatt.setCharacteristicNotification(char, true)
                    val cccd = char.getDescriptor(CCCD_UUID)
                    if (cccd != null) {
                        val started = runCatching {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                gatt.writeDescriptor(cccd, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE) ==
                                    BluetoothGatt.GATT_SUCCESS
                            } else {
                                cccd.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                                gatt.writeDescriptor(cccd)
                            }
                        }.getOrDefault(false)
                        if (!started) {
                            writeNextChunk(gatt)
                        }
                    } else {
                        writeNextChunk(gatt)
                    }
                }

                override fun onDescriptorWrite(
                    gatt: BluetoothGatt,
                    descriptor: BluetoothGattDescriptor,
                    status: Int
                ) {
                    if (status != BluetoothGatt.GATT_SUCCESS) {
                        finish(null)
                        return
                    }
                    writeNextChunk(gatt)
                }

                override fun onCharacteristicWrite(
                    gatt: BluetoothGatt,
                    characteristic: BluetoothGattCharacteristic,
                    status: Int
                ) {
                    if (status != BluetoothGatt.GATT_SUCCESS) {
                        finish(null)
                        return
                    }
                    if (nextChunkIndex < chunksToWrite.size) {
                        if (chunksToWrite.size > 1) {
                            onProgress((nextChunkIndex.toFloat() / chunksToWrite.size.toFloat()).coerceIn(0f, 0.99f))
                        }
                        writeNextChunk(gatt)
                    } else {
                        onProgress(1f)
                    }
                }

                override fun onCharacteristicChanged(
                    gatt: BluetoothGatt,
                    characteristic: BluetoothGattCharacteristic,
                    value: ByteArray
                ) {
                    if (characteristic.uuid == CHAR_ENVELOPE_UUID) {
                        handleIncomingNotification(value)
                    }
                }

                @Deprecated("Deprecated in API 33")
                override fun onCharacteristicChanged(
                    gatt: BluetoothGatt,
                    characteristic: BluetoothGattCharacteristic
                ) {
                    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU &&
                        characteristic.uuid == CHAR_ENVELOPE_UUID
                    ) {
                        characteristic.value?.let { handleIncomingNotification(it) }
                    }
                }
            }

            gattRef = runCatching {
                device.connectGatt(context, false, callback, BluetoothDevice.TRANSPORT_LE)
            }.getOrNull()

            if (gattRef == null) {
                finish(null)
                return@withContext null
            }

            val reply = withTimeoutOrNull(timeoutMs) { resultDeferred.await() }
            finish(reply)
            reply
        }
    }

    // --- Classic Bluetooth RFCOMM (fast raw binary streaming for paired devices) ---

    @SuppressLint("MissingPermission")
    private fun startRfcommServer(btAdapter: BluetoothAdapter) {
        runCatching {
            val srv = btAdapter.listenUsingInsecureRfcommWithServiceRecord(SERVICE_NAME, DAYPULSE_BT_UUID)
            rfcommServerSocket = srv
            rfcommServerJob = scope.launch(Dispatchers.IO) {
                while (isActive) {
                    val client = runCatching { srv.accept() }.getOrNull() ?: break
                    launch(Dispatchers.IO) {
                        handleIncomingRfcommSocket(client)
                    }
                }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun sendEnvelopeViaRfcomm(
        bluetoothAddress: String,
        envelope: MeshEnvelope
    ): MeshEnvelope? = withContext(Dispatchers.IO) {
        if (!hasScanAndConnectPermissions()) return@withContext null
        val btAdapter = adapter ?: return@withContext null
        if (!btAdapter.isEnabled) return@withContext null

        runCatching {
            val device = btAdapter.getRemoteDevice(bluetoothAddress)
            val socket = device.createInsecureRfcommSocketToServiceRecord(DAYPULSE_BT_UUID)
            socket.use { sock ->
                sock.connect()
                BleEnvelopeFraming.writeLineUtf8(sock.outputStream, MeshProtocol.encodeEnvelope(envelope))
                val replyLine = BleEnvelopeFraming.readLineUtf8(sock.inputStream)
                replyLine?.let { MeshProtocol.decodeEnvelope(it) }
            }
        }.getOrNull()
    }

    @SuppressLint("MissingPermission")
    private suspend fun sendMediaViaRfcomm(
        bluetoothAddress: String,
        envelope: MeshEnvelope,
        file: File,
        onProgress: (Float) -> Unit
    ): MeshEnvelope? = withContext(Dispatchers.IO) {
        if (!hasScanAndConnectPermissions()) return@withContext null
        val btAdapter = adapter ?: return@withContext null
        if (!btAdapter.isEnabled) return@withContext null

        runCatching {
            val device = btAdapter.getRemoteDevice(bluetoothAddress)
            val socket = device.createInsecureRfcommSocketToServiceRecord(DAYPULSE_BT_UUID)
            socket.use { sock ->
                sock.connect()
                BleEnvelopeFraming.writeLineUtf8(sock.outputStream, MeshProtocol.encodeEnvelope(envelope))
                val streamed = BleEnvelopeFraming.streamFile(file, sock.outputStream, onProgress)
                if (!streamed) return@withContext null
                val replyLine = BleEnvelopeFraming.readLineUtf8(sock.inputStream)
                replyLine?.let { MeshProtocol.decodeEnvelope(it) }
            }
        }.getOrNull()
    }

    private suspend fun handleIncomingRfcommSocket(socket: BluetoothSocket) {
        runCatching {
            socket.use { sock ->
                val remoteAddr = sock.remoteDevice?.address.orEmpty()
                val line = BleEnvelopeFraming.readLineUtf8(sock.inputStream) ?: return
                val envelope = MeshProtocol.decodeEnvelope(line) ?: return
                if (remoteAddr.isNotBlank() && envelope.senderId.isNotBlank()) {
                    classicAddressByPeerId[envelope.senderId] = remoteAddr
                }
                val reply = if (envelope.envelopeType == MeshEnvelopeType.MEDIA_TRANSFER ||
                    envelope.envelopeType == MeshEnvelopeType.GROUP_MEDIA_TRANSFER
                ) {
                    val media = MeshProtocol.decodeSharedMedia(envelope.payloadJson)
                    if (media == null || media.fileSizeBytes <= 0L || media.fileSizeBytes > ChatMediaStorage.MAX_WIFI_FILE_BYTES + 2L * 1024L * 1024L) {
                        null
                    } else {
                        val tempFile = ChatMediaStorage.createTempTransferFile(context, "rx_bt_${envelope.messageId.take(8)}")
                        val ok = runCatching {
                            FileOutputStream(tempFile).use { out ->
                                BleEnvelopeFraming.copyExactBytes(sock.inputStream, out, media.fileSizeBytes)
                            }
                        }.getOrDefault(false)
                        if (ok) {
                            onMediaReceived(envelope, tempFile, remoteAddr)
                        } else {
                            runCatching { tempFile.delete() }
                            null
                        }
                    }
                } else {
                    onEnvelopeReceived(envelope, remoteAddr)
                }
                if (reply != null) {
                    BleEnvelopeFraming.writeLineUtf8(sock.outputStream, MeshProtocol.encodeEnvelope(reply))
                }
            }
        }
    }

    private fun buildHelloEnvelope(
        account: UserAccount,
        localWifiPort: Int,
        localWifiIp: String?
    ): MeshEnvelope = MeshEnvelope(
        envelopeType = MeshEnvelopeType.HELLO,
        messageId = UUID.randomUUID().toString(),
        senderId = account.userId,
        senderHandle = account.handle,
        senderName = account.effectiveDisplayName,
        bodyText = localWifiIp.orEmpty(),
        senderPort = localWifiPort
    )

    private fun parseValidIpv4(candidate: String): String? {
        val trimmed = candidate.trim()
        if (trimmed.isBlank()) return null
        val parts = trimmed.split('.')
        if (parts.size != 4) return null
        return if (parts.all { it.toIntOrNull() in 0..255 }) trimmed else null
    }

    companion object {
        private const val SERVICE_NAME = "DayPulseLocalMesh"
        private const val DAYPULSE_MANUFACTURER_ID = 0x4450 // 'D','P'
        private const val BLE_PROBE_COOLDOWN_MS = 18_000L
        private const val BLE_TAG_REFRESH_COOLDOWN_MS = 8_000L
        private const val BLE_LOOKUP_TIMEOUT_MS = 3_200L
        private const val BLE_GATT_TIMEOUT_MS = 8_500L
        private const val BLE_MEDIA_GATT_TIMEOUT_MS = 90_000L

        val DAYPULSE_BT_UUID: UUID = UUID.fromString("8b4f0c92-5d3e-4a7b-9e61-2f1c8d7a4e30")
        val DAYPULSE_BLE_SERVICE_UUID: UUID = UUID.fromString("8b4f0c92-5d3e-4a7b-9e61-2f1c8d7a4e31")
        val CHAR_ENVELOPE_UUID: UUID = UUID.fromString("8b4f0c92-5d3e-4a7b-9e61-2f1c8d7a4e33")
        val CCCD_UUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
    }
}
