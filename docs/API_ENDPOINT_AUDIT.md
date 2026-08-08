# API Endpoint Audit

Last reviewed: 2026-06-22

## Scope

This audit covers production source under `app/src/main/java`, Android manifest entry points, and user-facing API documentation in `README.md` and `docs/`.

## Active Endpoints And API Surfaces

| Surface | Location | Status | Notes |
| --- | --- | --- | --- |
| GitHub latest release API | `SettingsViewModel.pixgo_LATEST_RELEASE_API` | Active | Uses `https://api.github.com/repos/guliacer/PixGo/releases/latest` with GitHub v3 JSON accept header for update checks. |
| GitHub issue creation URL | `SettingsViewModel.buildGithubIssueUrl` | Active | Opens a browser Intent for user feedback, no app-hosted API implementation. |
| GitHub release/download links and mirrors | `SettingsViewModel.buildDownloadCandidates` | Active | Builds direct download candidates and probes with `HEAD` / range `GET`. |
| Embedded FTP receiver | `FtpServer.start(FtpCredentials)` | Active | Local FTP service for camera uploads, backed by encrypted credentials from `FtpCredentialManager`. |
| Android settings Intents | `AndroidManifest.xml`, `PermissionManager`, `BatteryOptimizationGuide` | Active | System settings entry points for storage and battery optimization flows. |
| USB bulk endpoints | `MtpRawTransport`, `UsbConnectionDiagnostics` | Active | Device transport endpoints, not app-hosted network APIs. |

## Removed Deprecated APIs

| Removed API | Replacement | Reason |
| --- | --- | --- |
| `EncryptionManager.initialize()` legacy memory-key overload | `EncryptionManager.initialize(keyAlias)` / `KeyStoreManager` | In-memory keys bypass Android Keystore and were already marked deprecated. |
| `EncryptionManager.initializeWithKey(ByteArray)` | `KeyStoreManager.getOrCreateKey(alias)` | External raw keys are not compatible with the current Keystore security boundary. |
| `EncryptionManager.encryptWithMemoryKey(...)` | `EncryptionManager.encrypt(...)` | Removes the legacy memory-key encryption path. |
| `EncryptionManager.decryptWithMemoryKey(...)` | `EncryptionManager.decrypt(...)` | Removes the legacy memory-key decryption path. |
| `EncryptionManager.encryptStream(...)` | Keystore-backed data encryption APIs | The stream API was explicitly marked unsupported with `KeyStoreManager`. |
| `EncryptionManager.isMemoryKeyInitialized()` | `EncryptionManager.isInitialized(keyAlias)` | Removes memory-key state checks. |
| `EncryptionManager.getKeyBytes()` | No replacement | Keystore keys must not be exported. |
| `DEFAULT_USB_CAMERA_NAME` | `defaultUsbCameraName(language)` | Replaces a hard-coded Chinese constant with localized text. |

## Deprecated Or Soon-Deprecated Endpoint Status

No app-hosted HTTP API endpoints, Retrofit/OkHttp service interfaces, or `/api/` routes were found in production code. No active external endpoint used by PixGo is confirmed deprecated in the current codebase. The confirmed deprecated internal APIs above were removed.

## Verification Checklist

- Search production source for `@Deprecated` / `deprecated`.
- Compile debug Kotlin.
- Run JVM unit tests.
- Run lint.
- Run targeted instrumented tests when endpoint/UI behavior changes and reinstall the app afterwards.
