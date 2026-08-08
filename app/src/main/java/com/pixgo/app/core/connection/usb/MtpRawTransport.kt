package com.pixgo.app.core.connection.usb

import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbDeviceConnection
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import android.hardware.usb.UsbRequest
import com.pixgo.app.core.logging.AppLogger
import java.io.ByteArrayOutputStream
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

class MtpRawTransport(
    private val usbManager: UsbManager,
    private val device: UsbDevice,
    private val appLogger: AppLogger,
    private val onTransportBroken: (() -> Unit)? = null
) {

    private companion object {
        const val CONTAINER_TYPE_COMMAND = 0x0001
        const val CONTAINER_TYPE_DATA = 0x0002
        const val CONTAINER_TYPE_RESPONSE = 0x0003

        const val OC_OPEN_SESSION = 0x1002
        const val OC_CLOSE_SESSION = 0x1003
        const val OC_GET_STORAGE_IDS = 0x1004
        const val OC_GET_OBJECT_HANDLES = 0x1007
        const val OC_GET_OBJECT_INFO = 0x1008
        const val OC_GET_OBJECT = 0x1009
        const val OC_GET_THUMB = 0x100A
        const val OC_GET_PARTIAL_OBJECT = 0x101B
        const val OC_GET_DEVICE_INFO = 0x1001

        const val RC_OK = 0x2001
        const val RC_OPERATION_NOT_SUPPORTED = 0x2005
        const val RC_SESSION_ALREADY_OPEN = 0x2019

        const val USB_CLASS_STILL_IMAGE = 6
        const val BULK_TIMEOUT_MS = 5000
        const val DATA_TIMEOUT_MS = 10000
        const val HEADER_LENGTH = 12
        const val COMMAND_BUFFER_SIZE = 512
        const val DATA_READ_BUFFER_SIZE = 16384
        const val USB_REQUEST_CLEAR_FEATURE = 0x01
        const val USB_RECIPIENT_ENDPOINT = 0x02
        const val USB_FEATURE_ENDPOINT_HALT = 0
        const val BULK_OUT_MAX_ATTEMPTS = 2

        const val SESSION_ID = 1
        const val TAG = "MtpRawTransport"
    }

    enum class UsbSpeed(val timeoutMultiplier: Float, val readBufferSize: Int) {
        USB_2_0(1.0f, COMMAND_BUFFER_SIZE),
        USB_3_0(1.5f, DATA_READ_BUFFER_SIZE),
        USB_3_1(2.0f, DATA_READ_BUFFER_SIZE)
    }

    private var connection: UsbDeviceConnection? = null
    private var usbInterface: UsbInterface? = null
    private var bulkInEndpoint: UsbEndpoint? = null
    private var bulkOutEndpoint: UsbEndpoint? = null
    private var transactionId = 0
    private var sessionOpened = false
    private var sessionWarmed = false

    private var fullWarmCompleted = false
    private var cachedStorageId: Int = 0x00010001
    private var ownsConnection = false
    private var usbSpeed: UsbSpeed = UsbSpeed.USB_2_0
    var partialObjectSupported = true
        private set



    var transportBroken = false
        private set


    val isReusable: Boolean
        get() = !transportBroken && connection != null && ownsConnection

    val isSessionOpen: Boolean
        get() = sessionOpened && !transportBroken



    fun open(): Boolean {
        if (transportBroken) {
            appLogger.warning(TAG, "Transport is marked broken, not attempting open for ${device.deviceName}")
            return false
        }

        val mtpInterface = findMtpInterface()
        if (mtpInterface == null) {
            appLogger.error(TAG, "No MTP interface found on device ${device.deviceName}")
            logAvailableInterfaces()
            return false
        }

        usbSpeed = detectUsbSpeed(device)

        val conn = usbManager.openDevice(device)
        if (conn == null) {
            appLogger.error(TAG, "Failed to open USB device ${device.deviceName}")
            return false
        }

        if (!claimAndPrepareInterface(conn, mtpInterface, "self-managed")) {
            runCatching { conn.close() }
            return false
        }

        if (!setupEndpoints(mtpInterface)) {
            runCatching { conn.releaseInterface(mtpInterface) }
            runCatching { conn.close() }
            return false
        }

        connection = conn
        usbInterface = mtpInterface
        ownsConnection = true

        appLogger.info(TAG, "MTP raw transport opened (self-managed) for ${device.deviceName}, " +
            "interface=${mtpInterface.id} class=${mtpInterface.interfaceClass} " +
            "endpoints: out=${bulkOutEndpoint?.address?.toString(16)} in=${bulkInEndpoint?.address?.toString(16)}")
        return true
    }



    fun openWithConnection(conn: UsbDeviceConnection): Boolean {
        if (transportBroken) {
            appLogger.warning(TAG, "Transport is marked broken, not attempting openWithConnection for ${device.deviceName}")
            return false
        }

        val mtpInterface = findMtpInterface()
        if (mtpInterface == null) {
            appLogger.error(TAG, "No MTP interface found on device ${device.deviceName}")
            logAvailableInterfaces()
            return false
        }

        usbSpeed = detectUsbSpeed(device)

        if (!claimAndPrepareInterface(conn, mtpInterface, "external connection")) {
            return false
        }

        if (!setupEndpoints(mtpInterface)) {
            runCatching { conn.releaseInterface(mtpInterface) }
            return false
        }

        connection = conn
        usbInterface = mtpInterface
        ownsConnection = false

        appLogger.info(TAG, "MTP raw transport opened (external connection) for ${device.deviceName}, " +
            "interface=${mtpInterface.id} class=${mtpInterface.interfaceClass} " +
            "endpoints: out=${bulkOutEndpoint?.address?.toString(16)} in=${bulkInEndpoint?.address?.toString(16)}")
        return true
    }

    private fun claimAndPrepareInterface(
        conn: UsbDeviceConnection,
        mtpInterface: UsbInterface,
        mode: String
    ): Boolean {
        appLogger.info(TAG, "Preparing MTP interface for ${device.deviceName} ($mode): ${describeInterface(mtpInterface)}")
        val claimedWithoutForce = runCatching { conn.claimInterface(mtpInterface, false) }
            .onFailure { error ->
                appLogger.warning(TAG, "claimInterface(force=false) threw for ${device.deviceName}: ${error.message}")
            }
            .getOrDefault(false)
        val claimedWithForce = if (claimedWithoutForce) {
            false
        } else {
            runCatching { conn.claimInterface(mtpInterface, true) }
                .onFailure { error ->
                    appLogger.warning(TAG, "claimInterface(force=true) threw for ${device.deviceName}: ${error.message}")
                }
                .getOrDefault(false)
        }
        appLogger.info(
            TAG,
            "MTP interface claim result for ${device.deviceName}: force=false=$claimedWithoutForce force=true=$claimedWithForce"
        )
        if (!claimedWithoutForce && !claimedWithForce) {
            appLogger.error(TAG, "Failed to claim MTP interface ${mtpInterface.id} on ${device.deviceName} ($mode)")
            return false
        }

        val setInterfaceResult = runCatching { conn.setInterface(mtpInterface) }
            .onFailure { error ->
                appLogger.warning(TAG, "setInterface failed for ${device.deviceName}: ${error.message}")
            }
            .getOrDefault(false)
        appLogger.debug(
            TAG,
            "setInterface result for ${device.deviceName} interface=${mtpInterface.id}: $setInterfaceResult"
        )
        return true
    }

    private fun setupEndpoints(mtpInterface: UsbInterface): Boolean {
        var bulkIn: UsbEndpoint? = null
        var bulkOut: UsbEndpoint? = null
        for (i in 0 until mtpInterface.endpointCount) {
            val endpoint = mtpInterface.getEndpoint(i)
            appLogger.debug(TAG, "  Endpoint $i: address=0x${endpoint.address.toString(16)} " +
                "type=${endpoint.type} dir=${endpoint.direction} maxPacketSize=${endpoint.maxPacketSize}")
            if (endpoint.type == UsbConstants.USB_ENDPOINT_XFER_BULK) {
                when (endpoint.direction) {
                    UsbConstants.USB_DIR_IN -> bulkIn = endpoint
                    UsbConstants.USB_DIR_OUT -> bulkOut = endpoint
                }
            }
        }

        if (bulkIn == null || bulkOut == null) {
            appLogger.error(TAG, "MTP interface missing bulk endpoints on ${device.deviceName} " +
                "(in=${bulkIn != null} out=${bulkOut != null})")
            return false
        }

        bulkInEndpoint = bulkIn
        bulkOutEndpoint = bulkOut
        return true
    }



    private fun logAvailableInterfaces() {
        appLogger.warning(TAG, "Available interfaces on ${device.deviceName} (${device.interfaceCount} total):")
        for (i in 0 until device.interfaceCount) {
            val iface = device.getInterface(i)
            appLogger.warning(TAG, "  Interface $i: ${describeInterface(iface)}")
            for (j in 0 until iface.endpointCount) {
                val ep = iface.getEndpoint(j)
                appLogger.warning(TAG, "    Endpoint $j: address=0x${ep.address.toString(16)} " +
                    "type=${ep.type} dir=${ep.direction}")
            }
        }
    }

    private fun describeInterface(iface: UsbInterface): String {
        return "id=${iface.id} class=${iface.interfaceClass} subclass=${iface.interfaceSubclass} " +
            "protocol=${iface.interfaceProtocol} endpointCount=${iface.endpointCount} name=${iface.name}"
    }



    fun close() {
        if (sessionOpened) {
            runCatching { closeSession() }
            sessionOpened = false
        }
        sessionWarmed = false
        fullWarmCompleted = false
        usbInterface?.let { iface ->
            connection?.let { conn ->
                runCatching { conn.releaseInterface(iface) }
            }
        }
        if (ownsConnection) {
            connection?.let { conn ->
                runCatching { conn.close() }
            }
        }
        connection = null
        usbInterface = null
        bulkInEndpoint = null
        bulkOutEndpoint = null
        ownsConnection = false
        transactionId = 0
    }



    fun release() {
        if (sessionOpened) {
            runCatching { closeSession() }
            sessionOpened = false
        }
        sessionWarmed = false
        fullWarmCompleted = false
        usbInterface?.let { iface ->
            connection?.let { conn ->
                runCatching { conn.releaseInterface(iface) }
            }
        }
        connection = null
        usbInterface = null
        bulkInEndpoint = null
        bulkOutEndpoint = null
        ownsConnection = false
        transactionId = 0
    }



    fun recoverDirtySession(): Boolean = reopenSelfManaged()



    fun reopenSelfManaged(): Boolean {
        if (!ownsConnection && connection != null) {
            appLogger.warning(TAG, "reopenSelfManaged refused for external connection on ${device.deviceName}")
            return false
        }
        runCatching { close() }
        transportBroken = false
        partialObjectSupported = true



        fullWarmCompleted = false
        return open() && ensureOpenSession()
    }

    internal fun getStorageIds(): IntArray? {
        if (transportBroken) {
            appLogger.debug(TAG, "Transport broken, skipping getStorageIds for ${device.deviceName}")
            return null
        }
        if (!ensureOpenSession()) return null
        if (!sendCommand(OC_GET_STORAGE_IDS)) return null
        val payload = readDataPayload("GetStorageIDs") ?: return null
        return parseMtpUInt32ArrayPayload(payload)
    }

    internal fun getObjectHandles(
        storageId: Int,
        objectFormat: Int = 0,
        associationHandle: Int = 0,
        timeoutMs: Int = getDataTimeout()
    ): IntArray? {
        if (transportBroken) {
            appLogger.debug(TAG, "Transport broken, skipping getObjectHandles for ${device.deviceName}")
            return null
        }
        if (!ensureOpenSession()) return null
        if (!sendCommand(OC_GET_OBJECT_HANDLES, storageId, objectFormat, associationHandle)) return null
        val payload = readDataPayload(
            operationName = "GetObjectHandles(storage=$storageId format=$objectFormat parent=$associationHandle)",
            timeoutMs = timeoutMs
        ) ?: return null
        return parseMtpUInt32ArrayPayload(payload)
    }

    internal fun getObjectInfo(objectHandle: Int): MtpRawObjectInfo? {
        if (transportBroken) {
            appLogger.debug(TAG, "Transport broken, skipping getObjectInfo for handle $objectHandle")
            return null
        }
        if (!ensureOpenSession()) return null
        if (!sendCommand(OC_GET_OBJECT_INFO, objectHandle)) return null
        val payload = readDataPayload("GetObjectInfo(handle=$objectHandle)") ?: return null
        return parseMtpObjectInfoPayload(payload)
    }

    internal fun getThumb(objectHandle: Int): ByteArray? {
        if (transportBroken) {
            appLogger.debug(TAG, "Transport broken, skipping getThumb for handle $objectHandle")
            return null
        }
        if (!ensureOpenSession()) return null
        if (!sendCommand(OC_GET_THUMB, objectHandle)) return null
        return readDataPayload("GetThumb(handle=$objectHandle)")
    }

    fun getObjectToFile(
        objectHandle: Int,
        outputStream: FileOutputStream,
        maxPayloadBytes: Long = Long.MAX_VALUE,
        onBytesWritten: ((Long) -> Unit)? = null
    ): Long {
        if (transportBroken) {
            appLogger.debug(TAG, "Transport broken, skipping getObjectToFile for handle $objectHandle")
            return -1L
        }
        if (!ensureOpenSession()) return -1L
        if (!sendCommand(OC_GET_OBJECT, objectHandle)) return -1L
        return readDataPayloadToFile(
            operationName = "GetObject(handle=$objectHandle)",
            outputStream = outputStream,
            maxPayloadBytes = maxPayloadBytes,
            onBytesWritten = onBytesWritten
        )
    }

    fun getObjectPrefix(
        objectHandle: Int,
        maxPrefixBytes: Int
    ): ByteArray? {
        if (transportBroken) {
            appLogger.debug(TAG, "Transport broken, skipping getObjectPrefix for handle $objectHandle")
            return null
        }
        if (maxPrefixBytes <= 0) return null
        if (!ensureOpenSession()) return null



        repeat(2) { attemptIndex ->
            if (!sendCommand(OC_GET_OBJECT, objectHandle)) {
                clearBulkEndpointHalts()
                if (attemptIndex == 0 && reopenSelfManaged()) {
                    return@repeat
                }
                return null
            }
            val prefix = readDataPayloadPrefix(
                operationName = "GetObjectPrefix(handle=$objectHandle)",
                maxPrefixBytes = maxPrefixBytes
            )
            if (prefix != null) {
                return prefix
            }
            clearBulkEndpointHalts()
            if (attemptIndex == 0) {
                appLogger.debug(
                    TAG,
                    "GetObjectPrefix first attempt failed for handle $objectHandle; reopening and retrying"
                )
                if (!reopenSelfManaged()) {
                    return null
                }
            }
        }
        return null
    }



    val isSessionDirty: Boolean
        get() = connection != null && !sessionOpened && !transportBroken && ownsConnection

    fun getPartialObject(objectHandle: Int, offset: Long, maxBytes: Int): ByteArray? {
        if (!partialObjectSupported) return null
        if (transportBroken) {
            appLogger.debug(TAG, "Transport broken, skipping getPartialObject for handle $objectHandle")
            return null
        }

        if (connection == null && !open()) return null
        if (!sessionOpened && !openSession()) return null

        if (!sendCommand(OC_GET_PARTIAL_OBJECT, objectHandle, offset.toInt(), maxBytes)) return null

        val firstContainer = readNextContainer() ?: return null

        if (firstContainer.type == CONTAINER_TYPE_RESPONSE) {
            val responseCode = firstContainer.code
            if (responseCode == RC_OPERATION_NOT_SUPPORTED) {
                partialObjectSupported = false
                appLogger.warning(TAG, "GetPartialObject not supported by device ${device.deviceName}")
            } else {
                appLogger.warning(
                    TAG,
                    "GetPartialObject failed with response 0x${responseCode.toString(16)} for handle $objectHandle"
                )
            }
            return null
        }

        if (firstContainer.type != CONTAINER_TYPE_DATA) {
            appLogger.error(TAG, "Expected data or response container but got type 0x${firstContainer.type.toString(16)}")
            return null
        }

        val data = firstContainer.payload

        val responseContainer = readNextContainer()
        val responseCode = responseContainer?.code ?: -1
        if (responseCode == RC_OPERATION_NOT_SUPPORTED) {
            partialObjectSupported = false
            appLogger.warning(TAG, "GetPartialObject not supported by device ${device.deviceName}")
            return null
        }
        if (responseCode != RC_OK) {
            appLogger.warning(
                TAG,
                "GetPartialObject failed with response 0x${responseCode.toString(16)} for handle $objectHandle"
            )
            return null
        }

        return data
    }

    fun getPartialObjectToFile(
        objectHandle: Int,
        offset: Long,
        maxBytes: Int,
        outputStream: FileOutputStream,
        onBytesWritten: ((Int) -> Unit)? = null
    ): Int {
        if (!partialObjectSupported) return -1
        if (transportBroken) {
            appLogger.debug(TAG, "Transport broken, skipping getPartialObjectToFile for handle $objectHandle")
            return -1
        }

        if (connection == null && !open()) return -1
        if (!sessionOpened && !openSession()) return -1

        val conn = connection ?: return -1
        val endpoint = bulkInEndpoint ?: return -1

        if (!sendCommand(OC_GET_PARTIAL_OBJECT, objectHandle, offset.toInt(), maxBytes)) return -1

        val dataTimeout = getDataTimeoutForBytes(maxBytes)
        val bufferSize = usbSpeed.readBufferSize.coerceAtLeast(endpoint.maxPacketSize)
        val headerBuffer = ByteArray(bufferSize)
        val bytesRead = conn.bulkTransfer(endpoint, headerBuffer, headerBuffer.size, dataTimeout)
        if (bytesRead == -1 || bytesRead < HEADER_LENGTH) {
            appLogger.error(TAG, "getPartialObjectToFile: bulkTransfer IN header failed")
            return -1
        }

        val header = ByteBuffer.wrap(headerBuffer, 0, HEADER_LENGTH).order(ByteOrder.LITTLE_ENDIAN)
        val containerLength = header.int
        val containerType = header.short.toInt() and 0xFFFF
        val containerCode = header.short.toInt() and 0xFFFF

        if (containerType == CONTAINER_TYPE_RESPONSE) {
            if (containerCode == RC_OPERATION_NOT_SUPPORTED) {
                partialObjectSupported = false
            }
            return -1
        }

        if (containerType != CONTAINER_TYPE_DATA) {
            return -1
        }

        val payloadLength = containerLength - HEADER_LENGTH
        if (payloadLength <= 0) {
            readNextContainer()
            return 0
        }

        val alreadyRead = (bytesRead - HEADER_LENGTH).coerceAtMost(payloadLength)
        if (alreadyRead > 0) {
            outputStream.write(headerBuffer, HEADER_LENGTH, alreadyRead)
            onBytesWritten?.invoke(alreadyRead)
        }

        var totalRead = alreadyRead
        val useAsync = payloadLength > bufferSize * 4 && usbSpeed != UsbSpeed.USB_2_0

        if (useAsync) {
            totalRead = readDataAsync(conn, endpoint, outputStream, totalRead, payloadLength, onBytesWritten)
        } else {
            while (totalRead < payloadLength) {
                val remaining = payloadLength - totalRead
                val chunkSize = remaining.coerceAtMost(bufferSize)
                val chunk = ByteArray(chunkSize)
                val chunkRead = conn.bulkTransfer(endpoint, chunk, chunk.size, dataTimeout)
                if (chunkRead == -1) {
                    appLogger.error(TAG, "getPartialObjectToFile: bulkTransfer failed at offset $totalRead")
                    return -1
                }
                outputStream.write(chunk, 0, chunkRead)
                onBytesWritten?.invoke(chunkRead)
                totalRead += chunkRead
            }
        }

        val responseContainer = readNextContainer()
        val responseCode = responseContainer?.code ?: -1
        if (responseCode == RC_OPERATION_NOT_SUPPORTED) {
            partialObjectSupported = false
            return -1
        }
        if (responseCode != RC_OK) {
            return -1
        }

        outputStream.flush()
        return totalRead
    }

    private fun readDataAsync(
        conn: UsbDeviceConnection,
        endpoint: UsbEndpoint,
        outputStream: FileOutputStream,
        initialRead: Int,
        totalPayloadLength: Int,
        onBytesWritten: ((Int) -> Unit)?
    ): Int {
        val dataTimeout = getDataTimeout()
        val bufferSize = usbSpeed.readBufferSize.coerceAtLeast(endpoint.maxPacketSize)
        var totalRead = initialRead
        val queueDepth = 4
        val requests = Array(queueDepth) {
            UsbRequest().apply { initialize(conn, endpoint) }
        }
        val buffers = Array(queueDepth) {
            ByteBuffer.allocateDirect(bufferSize)
        }

        try {
            var pendingCount = 0
            var bufferIndex = 0
            while (totalRead < totalPayloadLength || pendingCount > 0) {
                while (pendingCount < queueDepth && totalRead + pendingCount * bufferSize < totalPayloadLength) {
                    val buf = buffers[bufferIndex % queueDepth]
                    buf.clear()
                    requests[bufferIndex % queueDepth].queue(buf)
                    pendingCount++
                    bufferIndex++
                }

                if (pendingCount == 0) break

                val request = conn.requestWait(dataTimeout.toLong())
                if (request == null) {
                    appLogger.error(TAG, "readDataAsync: requestWait timeout")
                    return totalRead
                }

                pendingCount--
                val bufIndex = indexOf(requests, request)
                if (bufIndex >= 0) {
                    val buf = buffers[bufIndex]
                    buf.flip()
                    val received = buf.remaining()
                    if (received > 0) {
                        val chunk = ByteArray(received)
                        buf.get(chunk)
                        outputStream.write(chunk)
                        onBytesWritten?.invoke(received)
                        totalRead += received
                    }
                }
            }
        } finally {
            requests.forEach { it.close() }
        }

        return totalRead
    }

    private fun indexOf(array: Array<UsbRequest>, target: UsbRequest): Int {
        for (i in array.indices) {
            if (array[i] === target) return i
        }
        return -1
    }

    private fun findMtpInterface(): UsbInterface? {
        var classMatch: UsbInterface? = null
        var nameMatch: UsbInterface? = null

        for (i in 0 until device.interfaceCount) {
            val iface = device.getInterface(i)
            if (iface.interfaceClass == USB_CLASS_STILL_IMAGE) {
                classMatch = iface
            }
            if (iface.name?.contains("MTP", ignoreCase = true) == true) {
                nameMatch = iface
            }
        }

        return classMatch ?: nameMatch
    }



    private fun openSession(): Boolean {
        if (transportBroken) return false


        if (!sendCommand(OC_OPEN_SESSION, SESSION_ID)) {
            markBroken("OpenSession sendCommand failed")
            return false
        }

        var container = readNextContainer()
        if (container != null && container.type == CONTAINER_TYPE_RESPONSE && container.code == RC_OK) {
            sessionOpened = true
            sessionWarmed = false
            appLogger.info(TAG, "MTP session opened successfully for ${device.deviceName}")
            warmSessionAfterOpen(fullWarm = !fullWarmCompleted)
            return true
        }


        if (container?.code == RC_SESSION_ALREADY_OPEN) {
            appLogger.warning(TAG, "Session already open on ${device.deviceName}, closing and retrying")

            if (sendCommand(OC_CLOSE_SESSION)) {
                readNextContainer()
            }

            if (!sendCommand(OC_OPEN_SESSION, SESSION_ID)) {
                markBroken("OpenSession retry sendCommand failed")
                return false
            }
            container = readNextContainer()
            if (container != null && container.type == CONTAINER_TYPE_RESPONSE && container.code == RC_OK) {
                sessionOpened = true
                sessionWarmed = false
                appLogger.info(TAG, "MTP session opened on retry for ${device.deviceName}")
                warmSessionAfterOpen(fullWarm = !fullWarmCompleted)
                return true
            }
        }

        val code = container?.code ?: -1
        val type = container?.type ?: -1
        markBroken("OpenSession failed: type=0x${type.toString(16)} code=0x${code.toString(16)}")
        return false
    }

    private fun ensureOpenSession(): Boolean {
        if (connection == null && !open()) return false
        return sessionOpened || openSession()
    }


    fun ensureOpenSessionPublic(): Boolean = ensureOpenSession()



    private fun warmSessionAfterOpen(fullWarm: Boolean = true) {
        if (!sessionOpened || sessionWarmed || transportBroken) return

        val deviceInfoOk = drainWarmCommand(OC_GET_DEVICE_INFO)
        var storageIdsOk = false
        var handlesOk = false
        var storageId = cachedStorageId

        if (fullWarm) {
            val storagePayload = readWarmDataPayload(OC_GET_STORAGE_IDS)
            storageIdsOk = storagePayload != null
            storageId = storagePayload
                ?.let { parseMtpUInt32ArrayPayload(it) }
                ?.firstOrNull()
                ?: cachedStorageId
            cachedStorageId = storageId


            handlesOk = drainWarmCommand(
                OC_GET_OBJECT_HANDLES,
                storageId,
                0x3801,
                -1
            )
        }

        if (deviceInfoOk || storageIdsOk || handlesOk) {
            sessionWarmed = true
            if (fullWarm && handlesOk) {
                fullWarmCompleted = true
            }
            appLogger.debug(
                TAG,
                "Session warm-up completed for ${device.deviceName} " +
                    "(full=$fullWarm deviceInfo=$deviceInfoOk storageIds=$storageIdsOk " +
                    "handles=$handlesOk storage=0x${storageId.toString(16)})"
            )
        } else {
            clearBulkEndpointHalts()
            appLogger.debug(TAG, "Session warm-up failed for ${device.deviceName} (full=$fullWarm)")
        }
    }


    private fun drainWarmCommand(opcode: Int, vararg params: Int): Boolean {
        return readWarmDataPayload(opcode, *params, keepPayload = false) != null
    }



    private fun readWarmDataPayload(
        opcode: Int,
        vararg params: Int,
        keepPayload: Boolean = true
    ): ByteArray? {
        if (transportBroken || !sessionOpened) return null
        if (!sendCommand(opcode, *params)) {
            clearBulkEndpointHalts()
            appLogger.debug(
                TAG,
                "Session warm-up cmd=0x${opcode.toString(16)} send failed for ${device.deviceName}"
            )
            return null
        }
        val firstContainer = readNextContainer(
            maxBytesToKeep = if (keepPayload) Int.MAX_VALUE else 0,
            maxPayloadBytes = Long.MAX_VALUE
        )
        if (firstContainer == null) {
            clearBulkEndpointHalts()
            appLogger.debug(
                TAG,
                "Session warm-up cmd=0x${opcode.toString(16)} missing response for ${device.deviceName}"
            )
            return null
        }
        return when {
            firstContainer.type == CONTAINER_TYPE_DATA -> {
                val response = readNextContainer()
                val ok = response == null ||
                    (response.type == CONTAINER_TYPE_RESPONSE && response.code == RC_OK) ||
                    response.type == CONTAINER_TYPE_RESPONSE
                if (!ok) {
                    clearBulkEndpointHalts()
                    return null
                }
                firstContainer.payload
            }
            firstContainer.type == CONTAINER_TYPE_RESPONSE && firstContainer.code == RC_OK -> {
                ByteArray(0)
            }
            else -> {
                clearBulkEndpointHalts()
                appLogger.debug(
                    TAG,
                    "Session warm-up cmd=0x${opcode.toString(16)} unexpected " +
                        "type=0x${firstContainer.type.toString(16)} " +
                        "code=0x${firstContainer.code.toString(16)} for ${device.deviceName}"
                )
                null
            }
        }
    }

    private fun closeSession(): Boolean {
        if (!sendCommand(OC_CLOSE_SESSION)) return false

        val container = readNextContainer()
        sessionOpened = false
        sessionWarmed = false
        return container?.type == CONTAINER_TYPE_RESPONSE && container.code == RC_OK
    }

    private fun clearBulkEndpointHalts() {
        val conn = connection ?: return
        bulkOutEndpoint?.let { clearEndpointHalt(conn, it) }
        bulkInEndpoint?.let { clearEndpointHalt(conn, it) }
    }

    private fun markBroken(reason: String) {
        transportBroken = true
        appLogger.error(TAG, "Transport marked as broken for ${device.deviceName}: $reason")
        onTransportBroken?.invoke()
    }

    @android.annotation.SuppressLint("NewApi")
    private fun detectUsbSpeed(device: UsbDevice): UsbSpeed {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
            try {
                val speedField = UsbDevice::class.java.getDeclaredField("speed")
                val speed = speedField.getInt(device)
                val usbSpeedHigh = UsbDevice::class.java.getDeclaredField("USB_SPEED_HIGH").getInt(null)
                val usbSpeedSuper = UsbDevice::class.java.getDeclaredField("USB_SPEED_SUPER").getInt(null)
                val usbSpeedSuperPlus = UsbDevice::class.java.getDeclaredField("USB_SPEED_SUPER_PLUS").getInt(null)
                return when (speed) {
                    usbSpeedSuperPlus -> UsbSpeed.USB_3_1
                    usbSpeedSuper -> UsbSpeed.USB_3_0
                    usbSpeedHigh -> UsbSpeed.USB_2_0
                    else -> UsbSpeed.USB_2_0
                }
            } catch (_: Exception) {
                return UsbSpeed.USB_2_0
            }
        }
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            try {
                val speedField = UsbDevice::class.java.getDeclaredField("speed")
                val speed = speedField.getInt(device)
                val usbSpeedHigh = UsbDevice::class.java.getDeclaredField("USB_SPEED_HIGH").getInt(null)
                val usbSpeedSuper = UsbDevice::class.java.getDeclaredField("USB_SPEED_SUPER").getInt(null)
                val usbSpeedSuperPlus = UsbDevice::class.java.getDeclaredField("USB_SPEED_SUPER_PLUS").getInt(null)
                return when (speed) {
                    usbSpeedSuperPlus -> UsbSpeed.USB_3_1
                    usbSpeedSuper -> UsbSpeed.USB_3_0
                    usbSpeedHigh -> UsbSpeed.USB_2_0
                    else -> UsbSpeed.USB_2_0
                }
            } catch (_: Exception) {
                return UsbSpeed.USB_2_0
            }
        }
        return UsbSpeed.USB_2_0
    }

    private fun getBulkTimeout(): Int = (BULK_TIMEOUT_MS * usbSpeed.timeoutMultiplier).toInt()
    private fun getDataTimeout(): Int = (DATA_TIMEOUT_MS * usbSpeed.timeoutMultiplier).toInt()
    private fun getDataTimeoutForBytes(bytes: Int): Int {
        val baseTimeout = getDataTimeout()
        if (bytes <= 0) return baseTimeout
        val estimatedMs = (bytes.toLong() * 1000L) / maxOf(estimatedBytesPerSecond(), 1L)
        return estimatedMs.coerceIn(baseTimeout.toLong(), 120_000L).toInt()
    }

    private fun estimatedBytesPerSecond(): Long {
        return when (usbSpeed) {
            UsbSpeed.USB_2_0 -> 20L * 1024 * 1024
            UsbSpeed.USB_3_0 -> 100L * 1024 * 1024
            UsbSpeed.USB_3_1 -> 200L * 1024 * 1024
        }
    }

    private fun sendCommand(code: Int, vararg params: Int): Boolean {
        val conn = connection ?: return false
        val endpoint = bulkOutEndpoint ?: return false
        val tid = if (usesZeroTransactionId(code)) 0 else nextTransactionId()

        val paramBytes = params.size * 4
        val buffer = ByteBuffer.allocate(HEADER_LENGTH + paramBytes).order(ByteOrder.LITTLE_ENDIAN)
        buffer.putInt(HEADER_LENGTH + paramBytes)
        buffer.putShort(CONTAINER_TYPE_COMMAND.toShort())
        buffer.putShort(code.toShort())
        buffer.putInt(tid)
        params.forEach { param -> buffer.putInt(param) }

        val bytes = buffer.array()
        val bulkTimeout = getBulkTimeout()
        repeat(BULK_OUT_MAX_ATTEMPTS) { attemptIndex ->
            val attemptNumber = attemptIndex + 1
            val result = conn.bulkTransfer(endpoint, bytes, bytes.size, bulkTimeout)
            if (result == bytes.size) {
                appLogger.debug(TAG, "bulkTransfer OUT OK: cmd=0x${code.toString(16)} tid=$tid written=$result")
                return true
            }
            if (result == -1) {
                appLogger.error(TAG, "bulkTransfer OUT failed: cmd=0x${code.toString(16)} tid=$tid " +
                    "endpoint=0x${endpoint.address.toString(16)} bytes=${bytes.size} timeout=$bulkTimeout " +
                    "attempt=$attemptNumber conn=${conn.fileDescriptor} for ${device.deviceName}")
            } else {
                appLogger.warning(TAG, "bulkTransfer OUT wrote partial command: cmd=0x${code.toString(16)} " +
                    "tid=$tid endpoint=0x${endpoint.address.toString(16)} written=$result expected=${bytes.size} " +
                    "attempt=$attemptNumber for ${device.deviceName}")
            }
            if (attemptIndex == 0) {
                clearEndpointHalt(conn, endpoint)
                bulkInEndpoint?.let { clearEndpointHalt(conn, it) }
                runCatching { Thread.sleep(50L) }
            }
        }
        return false
    }

    private fun usesZeroTransactionId(code: Int): Boolean {
        return code == OC_GET_DEVICE_INFO || code == OC_OPEN_SESSION
    }

    private fun clearEndpointHalt(conn: UsbDeviceConnection, endpoint: UsbEndpoint) {
        val requestType = UsbConstants.USB_DIR_OUT or USB_RECIPIENT_ENDPOINT
        val result = runCatching {
            conn.controlTransfer(
                requestType,
                USB_REQUEST_CLEAR_FEATURE,
                USB_FEATURE_ENDPOINT_HALT,
                endpoint.address,
                ByteArray(0),
                0,
                1000
            )
        }.onFailure { error ->
            appLogger.warning(
                TAG,
                "clear endpoint HALT failed for endpoint=0x${endpoint.address.toString(16)}: ${error.message}"
            )
        }.getOrDefault(-1)
        appLogger.debug(TAG, "clear endpoint HALT endpoint=0x${endpoint.address.toString(16)} result=$result")
    }

    private fun readDataPayload(
        operationName: String,
        maxBytesToKeep: Int = Int.MAX_VALUE,
        maxPayloadBytes: Long = Long.MAX_VALUE,
        timeoutMs: Int = getDataTimeout()
    ): ByteArray? {
        val firstContainer = readNextContainer(
            maxBytesToKeep = maxBytesToKeep,
            maxPayloadBytes = maxPayloadBytes,
            timeoutMs = timeoutMs
        )
        if (firstContainer == null) {
            appLogger.warning(TAG, "$operationName failed: missing first response container")


            clearBulkEndpointHalts()
            return null
        }

        if (firstContainer.type == CONTAINER_TYPE_RESPONSE) {
            appLogger.warning(
                TAG,
                "$operationName failed with response 0x${firstContainer.code.toString(16)}"
            )
            return null
        }

        if (firstContainer.type != CONTAINER_TYPE_DATA) {
            appLogger.warning(
                TAG,
                "$operationName expected data container but got type 0x${firstContainer.type.toString(16)}"
            )
            return null
        }

        val responseContainer = readNextContainer(timeoutMs = timeoutMs)
        val responseCode = responseContainer?.code ?: -1
        if (responseContainer?.type != CONTAINER_TYPE_RESPONSE || responseCode != RC_OK) {
            appLogger.warning(
                TAG,
                "$operationName failed with final response 0x${responseCode.toString(16)}"
            )
            return null
        }

        return firstContainer.payload
    }

    private fun readDataPayloadToFile(
        operationName: String,
        outputStream: FileOutputStream,
        maxPayloadBytes: Long,
        onBytesWritten: ((Long) -> Unit)?
    ): Long {
        val conn = connection ?: return -1L
        val endpoint = bulkInEndpoint ?: return -1L

        val bufferSize = usbSpeed.readBufferSize.coerceAtLeast(endpoint.maxPacketSize)
        val headerBuffer = ByteArray(bufferSize)
        val dataTimeout = getDataTimeout()
        val bytesRead = conn.bulkTransfer(endpoint, headerBuffer, headerBuffer.size, dataTimeout)
        if (bytesRead == -1 || bytesRead < HEADER_LENGTH) {
            appLogger.warning(TAG, "$operationName failed: missing first response container")
            return -1L
        }

        val header = ByteBuffer.wrap(headerBuffer, 0, HEADER_LENGTH).order(ByteOrder.LITTLE_ENDIAN)
        val containerLength = header.int.toLong() and 0xFFFFFFFFL
        val containerType = header.short.toInt() and 0xFFFF
        val containerCode = header.short.toInt() and 0xFFFF

        if (containerType == CONTAINER_TYPE_RESPONSE) {
            appLogger.warning(TAG, "$operationName failed with response 0x${containerCode.toString(16)}")
            return -1L
        }
        if (containerType != CONTAINER_TYPE_DATA || containerLength < HEADER_LENGTH) {
            appLogger.warning(
                TAG,
                "$operationName expected data container but got type 0x${containerType.toString(16)} length=$containerLength"
            )
            return -1L
        }

        val payloadLength = containerLength - HEADER_LENGTH
        if (payloadLength > maxPayloadBytes) {
            appLogger.warning(
                TAG,
                "$operationName payload too large: $payloadLength bytes > max $maxPayloadBytes"
            )
            return -1L
        }

        val alreadyRead = (bytesRead - HEADER_LENGTH).coerceAtLeast(0).toLong().coerceAtMost(payloadLength)
        if (alreadyRead > 0L) {
            outputStream.write(headerBuffer, HEADER_LENGTH, alreadyRead.toInt())
            onBytesWritten?.invoke(alreadyRead)
        }

        var totalRead = alreadyRead
        val payloadTimeout = getDataTimeoutForBytes(payloadLength.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
        while (totalRead < payloadLength) {
            val remaining = payloadLength - totalRead
            val chunkSize = remaining.coerceAtMost(bufferSize.toLong()).toInt()
            val chunk = ByteArray(chunkSize)
            val chunkRead = conn.bulkTransfer(endpoint, chunk, chunk.size, payloadTimeout)
            if (chunkRead == -1) {
                appLogger.error(TAG, "$operationName bulkTransfer failed at offset $totalRead")
                return -1L
            }
            if (chunkRead == 0) {
                appLogger.error(TAG, "$operationName bulkTransfer returned 0 at offset $totalRead")
                return -1L
            }
            outputStream.write(chunk, 0, chunkRead)
            totalRead += chunkRead.toLong()
            onBytesWritten?.invoke(totalRead)
        }

        val responseContainer = readNextContainer()
        val responseCode = responseContainer?.code ?: -1
        if (responseContainer?.type != CONTAINER_TYPE_RESPONSE || responseCode != RC_OK) {
            appLogger.warning(
                TAG,
                "$operationName failed with final response 0x${responseCode.toString(16)}"
            )
            return -1L
        }

        outputStream.flush()
        return totalRead
    }

    private fun readDataPayloadPrefix(
        operationName: String,
        maxPrefixBytes: Int
    ): ByteArray? {
        val conn = connection ?: return null
        val endpoint = bulkInEndpoint ?: return null

        val bufferSize = usbSpeed.readBufferSize.coerceAtLeast(endpoint.maxPacketSize)
        val headerBuffer = ByteArray(bufferSize)
        val dataTimeout = getDataTimeout()
        val bytesRead = conn.bulkTransfer(endpoint, headerBuffer, headerBuffer.size, dataTimeout)
        if (bytesRead == -1 || bytesRead < HEADER_LENGTH) {
            appLogger.warning(TAG, "$operationName failed: missing first response container")
            return null
        }

        val header = ByteBuffer.wrap(headerBuffer, 0, HEADER_LENGTH).order(ByteOrder.LITTLE_ENDIAN)
        val containerLength = header.int.toLong() and 0xFFFFFFFFL
        val containerType = header.short.toInt() and 0xFFFF
        val containerCode = header.short.toInt() and 0xFFFF

        if (containerType == CONTAINER_TYPE_RESPONSE) {
            appLogger.warning(TAG, "$operationName failed with response 0x${containerCode.toString(16)}")
            return null
        }
        if (containerType != CONTAINER_TYPE_DATA || containerLength < HEADER_LENGTH) {
            appLogger.warning(
                TAG,
                "$operationName expected data container but got type 0x${containerType.toString(16)} length=$containerLength"
            )
            return null
        }

        val payloadLength = containerLength - HEADER_LENGTH
        if (payloadLength <= 0L) {
            readNextContainer()
            return ByteArray(0)
        }

        val prefixLimit = maxPrefixBytes.coerceAtMost(payloadLength.coerceAtMost(Int.MAX_VALUE.toLong()).toInt())
        val output = ByteArrayOutputStream(prefixLimit)
        val alreadyRead = (bytesRead - HEADER_LENGTH).coerceAtLeast(0).toLong().coerceAtMost(payloadLength)
        val firstCopyLength = alreadyRead.coerceAtMost(prefixLimit.toLong()).toInt()
        if (firstCopyLength > 0) {
            output.write(headerBuffer, HEADER_LENGTH, firstCopyLength)
        }

        var totalRead = alreadyRead
        while (output.size() < prefixLimit && totalRead < payloadLength) {
            val remaining = payloadLength - totalRead
            val chunkSize = remaining.coerceAtMost(bufferSize.toLong()).toInt()
            val chunk = ByteArray(chunkSize)
            val chunkRead = conn.bulkTransfer(endpoint, chunk, chunk.size, dataTimeout)
            if (chunkRead == -1 || chunkRead == 0) {
                appLogger.warning(TAG, "$operationName stopped while reading prefix at offset $totalRead")
                return output.toByteArray().takeIf { it.isNotEmpty() }
            }
            val copyLength = chunkRead.coerceAtMost(prefixLimit - output.size())
            if (copyLength > 0) {
                output.write(chunk, 0, copyLength)
            }
            totalRead += chunkRead.toLong()
        }

        if (totalRead < payloadLength) {


            sessionOpened = false
            sessionWarmed = false
            clearBulkEndpointHalts()
            appLogger.debug(
                TAG,
                "$operationName read ${output.size()} prefix bytes from $payloadLength byte object; closing dirty session"
            )
            return output.toByteArray()
        }

        val responseContainer = readNextContainer()
        val responseCode = responseContainer?.code ?: -1
        if (responseContainer?.type != CONTAINER_TYPE_RESPONSE || responseCode != RC_OK) {
            appLogger.warning(
                TAG,
                "$operationName failed with final response 0x${responseCode.toString(16)}"
            )
            return null
        }

        return output.toByteArray()
    }

    private class MtpContainer(
        val type: Int,
        val code: Int,
        val payload: ByteArray
    )

    private fun readNextContainer(
        maxBytesToKeep: Int = Int.MAX_VALUE,
        maxPayloadBytes: Long = Long.MAX_VALUE,
        timeoutMs: Int = getDataTimeout()
    ): MtpContainer? {
        val conn = connection ?: return null
        val endpoint = bulkInEndpoint ?: return null

        val bufferSize = usbSpeed.readBufferSize.coerceAtLeast(endpoint.maxPacketSize)
        val headerBuffer = ByteArray(bufferSize)
        val dataTimeout = timeoutMs.coerceAtLeast(1)
        val bytesRead = conn.bulkTransfer(endpoint, headerBuffer, headerBuffer.size, dataTimeout)
        if (bytesRead == -1) {
            appLogger.error(TAG, "bulkTransfer IN failed: endpoint=0x${endpoint.address.toString(16)} " +
                "timeout=$dataTimeout for ${device.deviceName}")
            return null
        }
        if (bytesRead < HEADER_LENGTH) {
            appLogger.error(TAG, "Received incomplete MTP header: $bytesRead bytes")
            return null
        }

        val header = ByteBuffer.wrap(headerBuffer, 0, HEADER_LENGTH).order(ByteOrder.LITTLE_ENDIAN)
        val containerLength = header.int.toLong() and 0xFFFFFFFFL
        val containerType = header.short.toInt() and 0xFFFF
        val containerCode = header.short.toInt() and 0xFFFF

        if (containerLength < HEADER_LENGTH) {
            appLogger.error(TAG, "Invalid container length: $containerLength")
            return null
        }

        val payloadLength = containerLength - HEADER_LENGTH
        if (payloadLength == 0L) {
            return MtpContainer(type = containerType, code = containerCode, payload = ByteArray(0))
        }

        if (payloadLength > maxPayloadBytes) {
            appLogger.warning(
                TAG,
                "Refusing to read payload length=$payloadLength max=$maxPayloadBytes " +
                    "type=0x${containerType.toString(16)} code=0x${containerCode.toString(16)}"
            )
            return null
        }

        if (payloadLength > Int.MAX_VALUE && maxBytesToKeep == Int.MAX_VALUE) {
            appLogger.error(TAG, "Payload too large to keep in memory: $payloadLength bytes")
            return null
        }

        val keepLength = payloadLength
            .coerceAtMost(maxBytesToKeep.coerceAtLeast(0).toLong())
            .coerceAtMost(Int.MAX_VALUE.toLong())
            .toInt()
        val payload = ByteArray(keepLength)
        val alreadyRead = (bytesRead - HEADER_LENGTH).coerceAtLeast(0).toLong().coerceAtMost(payloadLength)
        val firstCopyLength = alreadyRead.coerceAtMost(keepLength.toLong()).toInt()
        if (firstCopyLength > 0) {
            System.arraycopy(headerBuffer, HEADER_LENGTH, payload, 0, firstCopyLength)
        }

        var totalRead = alreadyRead
        var totalKept = firstCopyLength
        while (totalRead < payloadLength) {
            val remaining = payloadLength - totalRead
            val chunkSize = remaining.coerceAtMost(bufferSize.toLong()).toInt()
            val chunk = ByteArray(chunkSize)
            val chunkRead = conn.bulkTransfer(endpoint, chunk, chunk.size, dataTimeout)
            if (chunkRead == -1) {
                appLogger.error(TAG, "bulkTransfer failed receiving container payload at offset $totalRead")
                return null
            }
            if (chunkRead == 0) {
                appLogger.error(TAG, "bulkTransfer returned 0 while receiving container payload at offset $totalRead")
                return null
            }
            val copyLength = chunkRead.coerceAtMost(keepLength - totalKept)
            if (copyLength > 0) {
                System.arraycopy(chunk, 0, payload, totalKept, copyLength)
                totalKept += copyLength
            }
            totalRead += chunkRead.toLong()
        }

        return MtpContainer(type = containerType, code = containerCode, payload = payload)
    }

    private fun nextTransactionId(): Int = ++transactionId
}

internal data class MtpRawObjectInfo(
    val storageId: Int,
    val format: Int,
    val compressedSize: Long,
    val thumbFormat: Int,
    val thumbCompressedSize: Long,
    val imagePixWidth: Int,
    val imagePixHeight: Int,
    val parentObject: Int,
    val associationType: Int,
    val name: String,
    val captureDate: String,
    val modificationDate: String
)

internal fun parseMtpUInt32ArrayPayload(payload: ByteArray): IntArray {
    if (payload.size < 4) return intArrayOf()
    val buffer = ByteBuffer.wrap(payload).order(ByteOrder.LITTLE_ENDIAN)
    val declaredCount = buffer.int.coerceAtLeast(0)
    val availableCount = buffer.remaining() / 4
    val count = declaredCount.coerceAtMost(availableCount)
    return IntArray(count) { buffer.int }
}

internal fun parseMtpObjectInfoPayload(payload: ByteArray): MtpRawObjectInfo? {
    if (payload.size < MTP_OBJECT_INFO_FIXED_BYTES) return null
    val buffer = ByteBuffer.wrap(payload).order(ByteOrder.LITTLE_ENDIAN)
    val storageId = buffer.int
    val format = buffer.getUInt16()
    buffer.getUInt16()
    val compressedSize = buffer.getUInt32Long()
    val thumbFormat = buffer.getUInt16()
    val thumbCompressedSize = buffer.getUInt32Long()
    buffer.int
    buffer.int
    val imagePixWidth = buffer.int.coerceAtLeast(0)
    val imagePixHeight = buffer.int.coerceAtLeast(0)
    buffer.int
    val parentObject = buffer.int
    val associationType = buffer.getUInt16()
    buffer.int
    buffer.int

    return MtpRawObjectInfo(
        storageId = storageId,
        format = format,
        compressedSize = compressedSize,
        thumbFormat = thumbFormat,
        thumbCompressedSize = thumbCompressedSize,
        imagePixWidth = imagePixWidth,
        imagePixHeight = imagePixHeight,
        parentObject = parentObject,
        associationType = associationType,
        name = buffer.getMtpString(),
        captureDate = buffer.getMtpString(),
        modificationDate = buffer.getMtpString()
    )
}

private const val MTP_OBJECT_INFO_FIXED_BYTES = 52

private fun ByteBuffer.getUInt16(): Int = short.toInt() and 0xFFFF

private fun ByteBuffer.getUInt32Long(): Long = int.toLong() and 0xFFFFFFFFL

private fun ByteBuffer.getMtpString(): String {
    if (!hasRemaining()) return ""
    val declaredLength = get().toInt() and 0xFF
    if (declaredLength <= 0) return ""

    val availableCodeUnits = remaining() / 2
    val codeUnitsToRead = declaredLength.coerceAtMost(availableCodeUnits)
    if (codeUnitsToRead <= 0) return ""

    val charsToKeep = (codeUnitsToRead - 1).coerceAtLeast(0)
    val chars = CharArray(charsToKeep)
    repeat(charsToKeep) { index ->
        chars[index] = short.toInt().toChar()
    }

    val codeUnitsToSkip = codeUnitsToRead - charsToKeep
    if (codeUnitsToSkip > 0) {
        position(position() + codeUnitsToSkip * 2)
    }
    return String(chars).trimEnd('\u0000')
}
