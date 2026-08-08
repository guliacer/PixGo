package com.pixgo.app.core.connection

import androidx.compose.runtime.Immutable
import com.pixgo.app.core.connection.usb.UsbConnectionDiagnostics

enum class BrandType {
    SONY,
    CANON,
    NIKON,
    FUJIFILM,
    DJI,
    PANASONIC,
    OLYMPUS,
    OTHER
}

enum class FirmwareCompatibility {
    FULL,
    LIMITED,
    BASIC_FALLBACK
}

enum class TroubleshootStepStatus {
    INFO,
    ACTION_REQUIRED,
    COMPLETED
}

@Immutable
data class CameraCapability(
    val model: String,
    val firmwareVersion: String?,
    val supportedProtocols: List<String>,
    val supportedParameters: List<String>,
    val fallbackMode: ConnectionType,
    val fallbackStrategy: String? = null,
    val firmwareCompatibility: FirmwareCompatibility,
    val brandType: BrandType,
    val profileSource: String? = null,
    val knownIssues: String? = null
)

data class ConnectionFailure(
    val connectionType: ConnectionType,
    val cameraName: String,
    val cameraAddress: String,
    val brandType: BrandType,
    val vendorId: Int? = null,
    val reason: String,
    val throwableMessage: String? = null,
    val usbConnectionDiagnostics: UsbConnectionDiagnostics? = null
)

@Immutable
data class TroubleshootStep(
    val title: String,
    val description: String,
    val actionLabel: String? = null,
    val status: TroubleshootStepStatus = TroubleshootStepStatus.INFO
)

@Immutable
data class TroubleshootResult(
    val summary: String,
    val brandType: BrandType,
    val steps: List<TroubleshootStep>,
    val issueResolved: Boolean = false,
    val autoFixAvailable: Boolean = false,
    val connectionType: ConnectionType? = null,
    val recommendedMode: String? = null,
    val detectedIssues: List<String> = emptyList(),
    val cameraName: String? = null,
    val cameraAddress: String? = null,
    val vendorId: Int? = null,
    val failureReason: String? = null,
    val throwableMessage: String? = null,
    val usbTransportDetails: List<String> = emptyList()
)
