package com.pixgo.app.core.connection

import com.pixgo.app.core.connection.usb.UsbConnectionDiagnostics
import com.pixgo.app.core.logging.AppLogger
import com.pixgo.app.core.permission.PermissionManager
import com.pixgo.app.data.OtherBrandTroubleshootProfile
import com.pixgo.app.data.OtherBrandTroubleshootProfileDao
import com.pixgo.app.ui.localization.AppLanguage
import com.pixgo.app.ui.localization.AppStringKey
import com.pixgo.app.ui.localization.AppStrings
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Singleton
class ConnectionTroubleshooter @Inject constructor(
    private val permissionManager: PermissionManager,
    private val otherBrandTroubleshootProfileDao: OtherBrandTroubleshootProfileDao,
    private val appLogger: AppLogger
) {
    suspend fun diagnoseAndFix(failure: ConnectionFailure, language: AppLanguage): TroubleshootResult = withContext(Dispatchers.IO) {
        ensureProfiles()

        val detectedIssues = buildDetectedIssues(failure, language)
        val usbTransportDetails = formatUsbTransportDetails(failure.usbConnectionDiagnostics, language)
        val usbPermissionGranted = permissionManager.checkUsbPermission(failure.cameraAddress).isGranted()
        val recommendedMode = recommendedModeForSony(failure.connectionType, language)

        val steps = when (failure.connectionType) {
            ConnectionType.USB -> buildUsbTroubleshootSteps(
                usbPermissionGranted = usbPermissionGranted,
                recommendedMode = recommendedMode,
                diagnostics = failure.usbConnectionDiagnostics,
                language = language
            )
            ConnectionType.FTP -> buildFtpTroubleshootSteps(language)
        }

        val result = TroubleshootResult(
            summary = AppStrings.resolve(
                language,
                AppStringKey.TROUBLESHOOT_SUMMARY_GENERATED,
                failure.brandType.name,
                connectionTypeLabel(failure.connectionType)
            ),
            brandType = failure.brandType,
            steps = steps,
            issueResolved = false,
            autoFixAvailable = failure.connectionType != ConnectionType.FTP,
            connectionType = failure.connectionType,
            recommendedMode = recommendedMode,
            detectedIssues = detectedIssues,
            cameraName = failure.cameraName,
            cameraAddress = failure.cameraAddress,
            vendorId = failure.vendorId,
            failureReason = failure.reason,
            throwableMessage = failure.throwableMessage,
            usbTransportDetails = usbTransportDetails
        )

        appLogger.warning("ConnectionTroubleshooter", result.summary)
        result
    }

    suspend fun diagnoseOtherBrand(
        failure: ConnectionFailure,
        brand: BrandType,
        language: AppLanguage
    ): TroubleshootResult = withContext(Dispatchers.IO) {
        ensureProfiles()
        val profile = otherBrandTroubleshootProfileDao.findByBrand(brand.name)
        val detectedIssues = (profile?.commonIssues.orEmpty().map { translateOtherBrandString(it, language) } + buildDetectedIssues(failure, language)).distinct()
        val steps = buildList {
            if (profile != null) {
                add(
                    TroubleshootStep(
                        title = AppStrings.resolve(language, AppStringKey.TROUBLESHOOT_RECOMMENDED_MODE_TITLE),
                        description = AppStrings.resolve(
                            language,
                            AppStringKey.TROUBLESHOOT_RECOMMENDED_MODE_DESC,
                            profile.recommendedMode
                        ),
                        status = TroubleshootStepStatus.ACTION_REQUIRED
                    )
                )
                addAll(profile.fixSteps.map { step ->
                    TroubleshootStep(
                        title = AppStrings.resolve(language, AppStringKey.TROUBLESHOOT_BRAND_TROUBLESHOOT_TITLE, brand.name),
                        description = translateOtherBrandString(step, language),
                        status = TroubleshootStepStatus.ACTION_REQUIRED
                    )
                })
            } else {
                add(
                    TroubleshootStep(
                        title = AppStrings.resolve(language, AppStringKey.TROUBLESHOOT_SWITCH_TRANSFER_MODE_TITLE),
                        description = AppStrings.resolve(language, AppStringKey.TROUBLESHOOT_SWITCH_TRANSFER_MODE_DESC),
                        status = TroubleshootStepStatus.ACTION_REQUIRED
                    )
                )
            }
        }

        val result = TroubleshootResult(
            summary = buildOtherBrandSummary(failure, brand, language),
            brandType = brand,
            steps = steps,
            autoFixAvailable = false,
            connectionType = failure.connectionType,
            recommendedMode = profile?.recommendedMode ?: "MTP/PTP",
            detectedIssues = detectedIssues,
            cameraName = failure.cameraName,
            cameraAddress = failure.cameraAddress,
            vendorId = failure.vendorId,
            failureReason = failure.reason,
            throwableMessage = failure.throwableMessage,
            usbTransportDetails = formatUsbTransportDetails(failure.usbConnectionDiagnostics, language)
        )

        appLogger.warning("ConnectionTroubleshooter", result.summary)
        result
    }

    private suspend fun ensureProfiles() {
        val builtIns = builtInOtherBrandProfiles()
        val existingProfiles = otherBrandTroubleshootProfileDao.getAll()
        val profilesToRefresh = selectOtherBrandProfilesToRefresh(existingProfiles, builtIns)
        if (profilesToRefresh.isNotEmpty()) {
            otherBrandTroubleshootProfileDao.insertAll(profilesToRefresh)
        }
    }

    private fun com.pixgo.app.core.permission.PermissionStatus.isGranted(): Boolean {
        return this is com.pixgo.app.core.permission.PermissionStatus.Granted
    }

    private fun connectionTypeLabel(type: ConnectionType): String {
        return when (type) {
            ConnectionType.USB -> "USB"
            ConnectionType.FTP -> "FTP"
        }
    }
}

private fun buildUsbTroubleshootSteps(
    usbPermissionGranted: Boolean,
    recommendedMode: String,
    diagnostics: UsbConnectionDiagnostics?,
    language: AppLanguage
): List<TroubleshootStep> {
    return buildList {
        add(
            TroubleshootStep(
                title = AppStrings.resolve(language, AppStringKey.TROUBLESHOOT_USB_ALLOW_ACCESS_TITLE),
                description = if (usbPermissionGranted) {
                    AppStrings.resolve(language, AppStringKey.TROUBLESHOOT_USB_ACCESS_GRANTED_DESC)
                } else {
                    AppStrings.resolve(language, AppStringKey.TROUBLESHOOT_USB_ACCESS_NOT_GRANTED_DESC)
                },
                actionLabel = if (usbPermissionGranted) {
                    AppStrings.resolve(language, AppStringKey.TROUBLESHOOT_USB_ACCESS_GRANTED_ACTION)
                } else {
                    AppStrings.resolve(language, AppStringKey.TROUBLESHOOT_USB_ACCESS_WAIT_ACTION)
                },
                status = if (usbPermissionGranted) TroubleshootStepStatus.COMPLETED else TroubleshootStepStatus.ACTION_REQUIRED
            )
        )
        add(
            TroubleshootStep(
                title = AppStrings.resolve(language, AppStringKey.TROUBLESHOOT_USB_SWITCH_MODE_TITLE),
                description = AppStrings.resolve(
                    language,
                    AppStringKey.TROUBLESHOOT_USB_SWITCH_MODE_DESC,
                    recommendedMode
                ),
                actionLabel = AppStrings.resolve(language, AppStringKey.TROUBLESHOOT_USB_SWITCH_MODE_ACTION, recommendedMode),
                status = TroubleshootStepStatus.ACTION_REQUIRED
            )
        )
        diagnostics?.let {
            add(
                TroubleshootStep(
                    title = AppStrings.resolve(language, AppStringKey.TROUBLESHOOT_USB_CHECK_ENDPOINTS_TITLE),
                    description = buildUsbTransportStepDescription(it, language),
                    actionLabel = usbTransportActionLabel(it, language),
                    status = if (
                        it.permissionGranted &&
                        it.bulkInEndpointCount > 0 &&
                        it.bulkOutEndpointCount > 0 &&
                        it.supportsStillImageClass
                    ) {
                        TroubleshootStepStatus.COMPLETED
                    } else {
                        TroubleshootStepStatus.ACTION_REQUIRED
                    }
                )
            )
        }
        add(
            TroubleshootStep(
                title = AppStrings.resolve(language, AppStringKey.TROUBLESHOOT_USB_CHECK_CABLE_TITLE),
                description = AppStrings.resolve(language, AppStringKey.TROUBLESHOOT_USB_CHECK_CABLE_DESC),
                status = TroubleshootStepStatus.INFO
            )
        )
    }
}

private fun buildFtpTroubleshootSteps(language: AppLanguage): List<TroubleshootStep> {
    return listOf(
        TroubleshootStep(
            title = AppStrings.resolve(language, AppStringKey.TROUBLESHOOT_FTP_KEEP_RECEIVE_TITLE),
            description = AppStrings.resolve(language, AppStringKey.TROUBLESHOOT_FTP_KEEP_RECEIVE_DESC),
            actionLabel = AppStrings.resolve(language, AppStringKey.TROUBLESHOOT_FTP_KEEP_RECEIVE_ACTION),
            status = TroubleshootStepStatus.ACTION_REQUIRED
        ),
        TroubleshootStep(
            title = AppStrings.resolve(language, AppStringKey.TROUBLESHOOT_FTP_CHECK_NETWORK_TITLE),
            description = AppStrings.resolve(language, AppStringKey.TROUBLESHOOT_FTP_CHECK_NETWORK_DESC),
            status = TroubleshootStepStatus.ACTION_REQUIRED
        )
    )
}

internal fun buildOtherBrandSummary(
    failure: ConnectionFailure,
    brand: BrandType,
    language: AppLanguage
): String {
    if (brand != BrandType.OTHER) {
        return AppStrings.resolve(
            language,
            AppStringKey.TROUBLESHOOT_OTHER_BRAND_DETECTED,
            brand.name
        )
    }

    return when {
        failure.connectionType == ConnectionType.USB &&
            failure.reason.contains("No USB device was detected", ignoreCase = true) ->
            AppStrings.resolve(language, AppStringKey.TROUBLESHOOT_OTHER_BRAND_NO_USB_CAMERA)
        failure.vendorId != null ->
            AppStrings.resolve(language, AppStringKey.TROUBLESHOOT_OTHER_BRAND_USB_DETECTED)
        else ->
            AppStrings.resolve(language, AppStringKey.TROUBLESHOOT_OTHER_BRAND_GENERIC)
    }
}

internal fun buildDetectedIssues(failure: ConnectionFailure, language: AppLanguage): List<String> {
    val raw = buildString {
        append(failure.reason)
        append(' ')
        append(failure.throwableMessage.orEmpty())
    }.lowercase()
    val diagnostics = failure.usbConnectionDiagnostics

    val issues = mutableListOf<String>()
    if (("permission" in raw || "denied" in raw) && diagnostics?.permissionGranted != false) {
        issues += AppStrings.resolve(language, AppStringKey.TROUBLESHOOT_ISSUE_PERMISSION_PENDING)
    }
    if ("firmware" in raw || "unsupported" in raw || "capability" in raw || "fallback" in raw) {
        issues += AppStrings.resolve(language, AppStringKey.TROUBLESHOOT_ISSUE_FIRMWARE_COMPAT)
    }
    if ("otg" in raw || "usb" in raw || "mtp" in raw || "ptp" in raw) {
        issues += AppStrings.resolve(language, AppStringKey.TROUBLESHOOT_ISSUE_USB_NOT_READY)
    }
    if ("network" in raw || "ip" in raw || "ftp" in raw) {
        issues += AppStrings.resolve(language, AppStringKey.TROUBLESHOOT_ISSUE_NETWORK_PROBLEM)
    }
    if ("battery" in raw || "power" in raw) {
        issues += AppStrings.resolve(language, AppStringKey.TROUBLESHOOT_ISSUE_BATTERY_BACKGROUND)
    }
    diagnostics?.let { issues += buildUsbTransportIssues(it, language) }

    if (issues.isEmpty()) {
        issues += when (failure.connectionType) {
            ConnectionType.USB -> AppStrings.resolve(language, AppStringKey.TROUBLESHOOT_ISSUE_USB_NEEDS_DIAGNOSIS)
            ConnectionType.FTP -> AppStrings.resolve(language, AppStringKey.TROUBLESHOOT_ISSUE_FTP_NEEDS_VERIFICATION)
        }
    }

    return issues.distinct()
}

internal fun buildUsbTransportIssues(diagnostics: UsbConnectionDiagnostics, language: AppLanguage): List<String> {
    val issues = mutableListOf<String>()
    if (!diagnostics.permissionGranted) {
        issues += AppStrings.resolve(language, AppStringKey.TROUBLESHOOT_USB_ISSUE_PERMISSION_NOT_GRANTED)
    }
    if (!diagnostics.supportsStillImageClass) {
        issues += AppStrings.resolve(language, AppStringKey.TROUBLESHOOT_USB_ISSUE_NO_PTP_INTERFACE)
    }
    if (diagnostics.bulkInEndpointCount == 0 || diagnostics.bulkOutEndpointCount == 0) {
        issues += AppStrings.resolve(language, AppStringKey.TROUBLESHOOT_USB_ISSUE_BULK_INCOMPLETE)
    }
    return issues
}

internal fun formatUsbTransportDetails(diagnostics: UsbConnectionDiagnostics?, language: AppLanguage): List<String> {
    if (diagnostics == null) return emptyList()
    return buildList {
        add(
            if (diagnostics.permissionGranted) {
                AppStrings.resolve(language, AppStringKey.TROUBLESHOOT_DETAIL_USB_PERMISSION_GRANTED)
            } else {
                AppStrings.resolve(language, AppStringKey.TROUBLESHOOT_DETAIL_USB_PERMISSION_MISSING)
            }
        )
        add(
            AppStrings.resolve(
                language,
                AppStringKey.TROUBLESHOOT_DETAIL_VENDOR_PRODUCT,
                "0x${diagnostics.vendorId.toString(16).uppercase().padStart(4, '0')} / 0x${diagnostics.productId.toString(16).uppercase().padStart(4, '0')}"
            )
        )
        add(
            AppStrings.resolve(
                language,
                AppStringKey.TROUBLESHOOT_DETAIL_BULK_ENDPOINTS,
                diagnostics.bulkInEndpointCount,
                diagnostics.bulkOutEndpointCount
            )
        )
        add(
            AppStrings.resolve(
                language,
                AppStringKey.TROUBLESHOOT_DETAIL_INTERFACE_CLASSES,
                diagnostics.interfaceClasses.joinToString(", ")
            )
        )
        add(
            if (diagnostics.supportsStillImageClass) {
                AppStrings.resolve(language, AppStringKey.TROUBLESHOOT_DETAIL_PTP_DETECTED)
            } else {
                AppStrings.resolve(language, AppStringKey.TROUBLESHOOT_DETAIL_PTP_NOT_DETECTED)
            }
        )
    }
}

private fun describeUsbTransportState(diagnostics: UsbConnectionDiagnostics, language: AppLanguage): String {
    return when {
        !diagnostics.permissionGranted -> AppStrings.resolve(language, AppStringKey.TROUBLESHOOT_STATE_USB_PERMISSION_MISSING)
        !diagnostics.supportsStillImageClass -> AppStrings.resolve(language, AppStringKey.TROUBLESHOOT_STATE_NO_PTP_CLASS)
        diagnostics.bulkInEndpointCount == 0 || diagnostics.bulkOutEndpointCount == 0 ->
            AppStrings.resolve(language, AppStringKey.TROUBLESHOOT_STATE_BULK_INCOMPLETE)
        else -> AppStrings.resolve(language, AppStringKey.TROUBLESHOOT_STATE_USB_READY)
    }
}

private fun buildUsbTransportStepDescription(diagnostics: UsbConnectionDiagnostics, language: AppLanguage): String {
    return when {
        !diagnostics.permissionGranted ->
            AppStrings.resolve(language, AppStringKey.TROUBLESHOOT_STEP_DESC_ALLOW_USB_PERMISSION)
        !diagnostics.supportsStillImageClass ->
            AppStrings.resolve(language, AppStringKey.TROUBLESHOOT_STEP_DESC_NO_PTP_INTERFACE)
        diagnostics.bulkInEndpointCount == 0 || diagnostics.bulkOutEndpointCount == 0 ->
            AppStrings.resolve(language, AppStringKey.TROUBLESHOOT_STEP_DESC_BULK_INCOMPLETE)
        else ->
            AppStrings.resolve(language, AppStringKey.TROUBLESHOOT_STEP_DESC_USB_LOOKS_OK)
    } + AppStrings.resolve(
        language,
        AppStringKey.TROUBLESHOOT_STEP_DESC_CURRENT_STATE,
        describeUsbTransportState(diagnostics, language)
    )
}

private fun usbTransportActionLabel(diagnostics: UsbConnectionDiagnostics, language: AppLanguage): String {
    return when {
        !diagnostics.permissionGranted -> AppStrings.resolve(
            language,
            AppStringKey.TROUBLESHOOT_ACTION_GRANT_USB
        )
        !diagnostics.supportsStillImageClass -> AppStrings.resolve(
            language,
            AppStringKey.TROUBLESHOOT_ACTION_SWITCH_USB_MODE
        )
        diagnostics.bulkInEndpointCount == 0 || diagnostics.bulkOutEndpointCount == 0 -> AppStrings.resolve(
            language,
            AppStringKey.TROUBLESHOOT_ACTION_CHANGE_CABLE
        )
        else -> AppStrings.resolve(
            language,
            AppStringKey.TROUBLESHOOT_ACTION_USB_READY
        )
    }
}

private fun translateOtherBrandString(englishKey: String, language: AppLanguage): String {
    val stringKey = OTHER_BRAND_STRING_KEYS[englishKey]
        ?: return englishKey
    return AppStrings.resolve(language, stringKey)
}

private val OTHER_BRAND_STRING_KEYS: Map<String, AppStringKey> = mapOf(
    "Camera is not in MTP/PTP mode" to AppStringKey.TROUBLESHOOT_OTHER_CANON_NOT_MTP,
    "Android storage or USB permission is missing" to AppStringKey.TROUBLESHOOT_OTHER_PERMISSION_MISSING,
    "Switch the Canon camera to MTP or PTP mode, then reconnect it." to AppStringKey.TROUBLESHOOT_OTHER_CANON_SWITCH_MODE,
    "Replug the data cable and allow PixGo when prompted." to AppStringKey.TROUBLESHOOT_OTHER_REPLUG_GRANT_USB,
    "USB transfer mode is not set correctly" to AppStringKey.TROUBLESHOOT_OTHER_NIKON_USB_MODE_WRONG,
    "Camera connection is detected but unstable" to AppStringKey.TROUBLESHOOT_OTHER_CONNECTION_UNSTABLE,
    "Switch the Nikon camera USB mode to PTP and retry." to AppStringKey.TROUBLESHOOT_OTHER_NIKON_SWITCH_PTP,
    "Ensure not charge-only mode, then reconnect." to AppStringKey.TROUBLESHOOT_OTHER_NOT_CHARGE_ONLY,
    "RAW preview compatibility is limited" to AppStringKey.TROUBLESHOOT_OTHER_FUJI_RAW_LIMITED,
    "Connection mode may not match file transfer" to AppStringKey.TROUBLESHOOT_OTHER_MODE_MISMATCH_TRANSFER,
    "Use USB MTP mode for Fujifilm file browsing." to AppStringKey.TROUBLESHOOT_OTHER_FUJI_USE_MTP,
    "If unstable, disable camera network control and reconnect USB." to AppStringKey.TROUBLESHOOT_OTHER_DISABLE_NETWORK_USB,
    "USB mode does not match file browsing" to AppStringKey.TROUBLESHOOT_OTHER_PANA_MODE_MISMATCH_BROWSE,
    "Network control mode may conflict with USB transfer" to AppStringKey.TROUBLESHOOT_OTHER_NETWORK_CONFLICT_USB,
    "Select USB file transfer or MTP mode on the Panasonic camera." to AppStringKey.TROUBLESHOOT_OTHER_PANA_SELECT_MTP,
    "Disable network remote control before USB reconnect." to AppStringKey.TROUBLESHOOT_OTHER_DISABLE_REMOTE_RECONNECT,
    "Device detection is unstable" to AppStringKey.TROUBLESHOOT_OTHER_OLYMPUS_DETECT_UNSTABLE,
    "Camera is not in a compatible file-transfer mode" to AppStringKey.TROUBLESHOOT_OTHER_NOT_TRANSFER_MODE,
    "Enable MTP mode on the Olympus camera, then reconnect it." to AppStringKey.TROUBLESHOOT_OTHER_OLYMPUS_ENABLE_MTP,
    "Grant USB again and keep the camera on file-transfer mode." to AppStringKey.TROUBLESHOOT_OTHER_GRANT_USB_KEEP_MODE,
    "Try USB MTP or PTP mode first." to AppStringKey.TROUBLESHOOT_OTHER_TRY_MTP_PTP,
    "Reconnect, allow USB access, and use a data cable." to AppStringKey.TROUBLESHOOT_OTHER_RECONNECT_GRANT_DATA_CABLE
)

internal fun selectOtherBrandProfilesToRefresh(
    existingProfiles: List<OtherBrandTroubleshootProfile>,
    builtInProfiles: List<OtherBrandTroubleshootProfile>
): List<OtherBrandTroubleshootProfile> {
    val existingByBrand = existingProfiles.associateBy(OtherBrandTroubleshootProfile::brand)
    return builtInProfiles.filter { builtInProfile ->
        existingByBrand[builtInProfile.brand] != builtInProfile
    }
}

private fun builtInOtherBrandProfiles(): List<OtherBrandTroubleshootProfile> {
    return listOf(
        OtherBrandTroubleshootProfile(
            brand = BrandType.CANON.name,
            vendorId = 0x04A9,
            recommendedMode = "MTP",
            commonIssues = listOf("Camera is not in MTP/PTP mode", "Android storage or USB permission is missing"),
            fixSteps = listOf(
                "Switch the Canon camera to MTP or PTP mode, then reconnect it.",
                "Replug the data cable and allow PixGo when prompted."
            )
        ),
        OtherBrandTroubleshootProfile(
            brand = BrandType.NIKON.name,
            vendorId = 0x04B0,
            recommendedMode = "PTP",
            commonIssues = listOf("USB transfer mode is not set correctly", "Camera connection is detected but unstable"),
            fixSteps = listOf(
                "Switch the Nikon camera USB mode to PTP and retry.",
                "Ensure not charge-only mode, then reconnect."
            )
        ),
        OtherBrandTroubleshootProfile(
            brand = BrandType.FUJIFILM.name,
            vendorId = 0x04CB,
            recommendedMode = "MTP",
            commonIssues = listOf("RAW preview compatibility is limited", "Connection mode may not match file transfer"),
            fixSteps = listOf(
                "Use USB MTP mode for Fujifilm file browsing.",
                "If unstable, disable camera network control and reconnect USB."
            )
        ),
        OtherBrandTroubleshootProfile(
            brand = BrandType.PANASONIC.name,
            vendorId = null,
            recommendedMode = "MTP",
            commonIssues = listOf("USB mode does not match file browsing", "Network control mode may conflict with USB transfer"),
            fixSteps = listOf(
                "Select USB file transfer or MTP mode on the Panasonic camera.",
                "Disable network remote control before USB reconnect."
            )
        ),
        OtherBrandTroubleshootProfile(
            brand = BrandType.OLYMPUS.name,
            vendorId = null,
            recommendedMode = "MTP",
            commonIssues = listOf("Device detection is unstable", "Camera is not in a compatible file-transfer mode"),
            fixSteps = listOf(
                "Enable MTP mode on the Olympus camera, then reconnect it.",
                "Grant USB again and keep the camera on file-transfer mode."
            )
        ),
        OtherBrandTroubleshootProfile(
            brand = BrandType.OTHER.name,
            vendorId = null,
            recommendedMode = "MTP/PTP",
            commonIssues = emptyList(),
            fixSteps = listOf(
                "Try USB MTP or PTP mode first.",
                "Reconnect, allow USB access, and use a data cable."
            )
        )
    )
}

private fun recommendedModeForSony(connectionType: ConnectionType, language: AppLanguage): String {
    return when (connectionType) {
        ConnectionType.USB -> "PC Remote / MTP / PTP"
        ConnectionType.FTP -> AppStrings.resolve(language, AppStringKey.TROUBLESHOOT_SONY_FTP_RECEIVER)
    }
}
