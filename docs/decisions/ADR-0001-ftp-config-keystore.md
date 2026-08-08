# ADR-0001: Protect FTP Configuration Credentials

## Status
Implemented (2026-06-22)

## Context
FTP mode needs editable username, password, port, and save-path settings before the receiver starts. The previous credential path allowed a fixed weak default and a legacy plaintext `ftp_password` DataStore value, which conflicts with the project security rule that FTP credentials must not be hard-coded or persisted in plaintext.

## Decision
Use `FtpCredentialManager` as the single FTP credential boundary. It validates username, password, and port values; generates secure default passwords; migrates legacy plaintext `ftp_password`; and stores only encrypted password payload fields in DataStore. Password encryption is delegated to `FtpPasswordCrypto`, backed in production by Android Keystore through `KeyStoreFtpPasswordCrypto`.

FTP startup now validates the pending UI configuration, validates and resolves the save directory, saves the accepted credentials, and then starts `FtpServer` with explicit `FtpCredentials`. The FTP setup UI exposes editable configuration fields and a preview of the effective settings before startup.

## Consequences
- New installs no longer use a fixed weak FTP password.
- Existing plaintext FTP passwords are migrated on first credential load.
- DataStore stores username, port, and encrypted password parts, not plaintext password values.
- Resetting FTP credentials generates a new secure default password.
- Users must stop and restart a running FTP receiver before reset credentials apply to an active server.

## Alternatives
1. Keep plaintext DataStore password storage. Rejected because it violates the security rule and leaves credentials exposed locally.
2. Only randomize the default password but keep plaintext persistence. Rejected because restart persistence would still expose the password.
3. Add a third-party secret-storage library. Rejected because existing Android Keystore and DataStore cover the requirement without adding dependencies.
