package com.pixgo.app.core.connection.usb

import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice

data class UsbInterfaceDiagnostics(
    val index: Int,
    val interfaceClass: Int,
    val interfaceSubclass: Int,
    val interfaceProtocol: Int,
    val bulkInEndpointCount: Int,
    val bulkOutEndpointCount: Int
)

data class UsbConnectionDiagnostics(
    val vendorId: Int,
    val productId: Int,
    val deviceClass: Int,
    val deviceSubclass: Int,
    val interfaceCount: Int,
    val permissionGranted: Boolean,
    val interfaceClasses: List<Int>,
    val bulkInEndpointCount: Int,
    val bulkOutEndpointCount: Int,
    val supportsStillImageClass: Boolean,
    val supportsMassStorageClass: Boolean,
    val probableSonyUsbRemoteTransport: Boolean,
    val interfaces: List<UsbInterfaceDiagnostics>
)

internal fun UsbConnectionDiagnostics.supportsUsbFileTransferTransport(): Boolean {
    val hasBulkTransport = bulkInEndpointCount > 0 && bulkOutEndpointCount > 0
    return hasBulkTransport && (supportsStillImageClass || supportsMassStorageClass)
}

object UsbConnectionInspector {
    fun isCameraDevice(device: UsbDevice): Boolean {
        val diagnostics = inspect(device, permissionGranted = false)
        val hasBulkTransport = diagnostics.bulkInEndpointCount > 0 &&
            diagnostics.bulkOutEndpointCount > 0
        return diagnostics.supportsUsbFileTransferTransport() ||
            (hasBulkTransport && (device.vendorId == SONY_VENDOR_ID || device.vendorId == DJI_VENDOR_ID))
    }

    fun inspect(device: UsbDevice, permissionGranted: Boolean): UsbConnectionDiagnostics {
        val interfaces = (0 until device.interfaceCount).map { index ->
            val usbInterface = device.getInterface(index)
            var bulkInCount = 0
            var bulkOutCount = 0

            for (endpointIndex in 0 until usbInterface.endpointCount) {
                val endpoint = usbInterface.getEndpoint(endpointIndex)
                if (endpoint.type == UsbConstants.USB_ENDPOINT_XFER_BULK) {
                    if (endpoint.direction == UsbConstants.USB_DIR_IN) {
                        bulkInCount++
                    } else if (endpoint.direction == UsbConstants.USB_DIR_OUT) {
                        bulkOutCount++
                    }
                }
            }

            UsbInterfaceDiagnostics(
                index = index,
                interfaceClass = usbInterface.interfaceClass,
                interfaceSubclass = usbInterface.interfaceSubclass,
                interfaceProtocol = usbInterface.interfaceProtocol,
                bulkInEndpointCount = bulkInCount,
                bulkOutEndpointCount = bulkOutCount
            )
        }

        val interfaceClasses = interfaces.map(UsbInterfaceDiagnostics::interfaceClass)
        val bulkInCount = interfaces.sumOf(UsbInterfaceDiagnostics::bulkInEndpointCount)
        val bulkOutCount = interfaces.sumOf(UsbInterfaceDiagnostics::bulkOutEndpointCount)
        val supportsStillImageClass = device.deviceClass == USB_CLASS_STILL_IMAGE ||
            interfaceClasses.contains(USB_CLASS_STILL_IMAGE)
        val supportsMassStorageClass = device.deviceClass == USB_CLASS_MASS_STORAGE ||
            interfaceClasses.contains(USB_CLASS_MASS_STORAGE)

        return UsbConnectionDiagnostics(
            vendorId = device.vendorId,
            productId = device.productId,
            deviceClass = device.deviceClass,
            deviceSubclass = device.deviceSubclass,
            interfaceCount = device.interfaceCount,
            permissionGranted = permissionGranted,
            interfaceClasses = interfaceClasses,
            bulkInEndpointCount = bulkInCount,
            bulkOutEndpointCount = bulkOutCount,
            supportsStillImageClass = supportsStillImageClass,
            supportsMassStorageClass = supportsMassStorageClass,
            probableSonyUsbRemoteTransport = permissionGranted &&
                device.vendorId == SONY_VENDOR_ID &&
                bulkInCount > 0 &&
                bulkOutCount > 0 &&
                supportsStillImageClass,
            interfaces = interfaces
        )
    }

    private const val SONY_VENDOR_ID = 0x054C
    private const val DJI_VENDOR_ID = 0x2CA3
    private const val USB_CLASS_STILL_IMAGE = 6
    private const val USB_CLASS_MASS_STORAGE = 8

}
