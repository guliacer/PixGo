# ADR-0003: Remove Deprecated API Surfaces

## Status

Implemented (2026-06-22)

## Context

PixGo previously retained compatibility APIs for in-memory encryption keys and a hard-coded USB camera name constant. These APIs were marked deprecated after the project moved credential and encryption boundaries to Android Keystore and localized camera naming.

## Decision

Remove the deprecated compatibility APIs from production source:

- `EncryptionManager` memory-key initialization, encryption, decryption, stream encryption, memory-key status, and key export APIs.
- `DEFAULT_USB_CAMERA_NAME`.

Keep the active Keystore-backed APIs and localized `defaultUsbCameraName(language)` path.

## Consequences

- Production code no longer exposes deprecated memory-key encryption paths.
- Keystore remains the single active encryption boundary for app-managed secrets.
- USB fallback camera names continue to resolve through language-aware helpers.

## Alternatives

1. Keep deprecated APIs for compatibility - rejected because the app is not a public SDK and the APIs preserve weaker legacy paths.
2. Remove `EncryptionManager` entirely - rejected for now because `TransferManager` still depends on its `isInitialized` facade.
