# FTP Protocol Upgrade Evaluation

## Problem

FTP receive speed can still be constrained by camera client behavior, Wi-Fi quality, Android storage I/O, and Apache FtpServer's fixed internal data-copy buffer. Plain FTP also has no transport encryption, so future high-reliability transfer work may need to evaluate FTPS or SFTP.

## Impact

- FTPS/SFTP would change camera setup steps, credentials, server implementation, and compatibility with camera brands.
- SFTP requires a new SSH server dependency or a maintained in-house server implementation.
- FTPS may be closer to the current FTP model but requires certificate handling and client compatibility checks.
- Any protocol upgrade touches security, dependencies, documentation, UI setup guidance, and test coverage.

## Options

1. Keep optimized FTP as the default path.
   - No new dependency.
   - Best compatibility with existing camera FTP clients.
   - Limited by Apache FtpServer data-copy internals and unencrypted transport.

2. Add FTPS as an optional secure mode.
   - Reuses FTP mental model and passive data connections.
   - Requires certificate provisioning, Android Keystore integration, UI setup guidance, and camera compatibility validation.

3. Add SFTP as a separate receive mode.
   - Single encrypted SSH channel is operationally cleaner.
   - Requires a new SSH/SFTP server dependency and a dependency review.
   - Camera support is likely weaker than FTP/FTPS.

## Proposed Next Step

Keep the current optimized FTP implementation for v1.2.x. Before implementing FTPS or SFTP, run a compatibility spike against target camera brands and complete dependency/security review.

## Completion Criteria

- Dependency review documented in `.Codex/plans/`.
- FTPS/SFTP compatibility matrix for supported camera brands.
- Keystore-backed credential/certificate handling design.
- UI setup guidance for the selected protocol.
- Unit tests for configuration and credential handling.
- Instrumented test for receiver lifecycle and background transfer continuity.
- Real-device transfer test with at least one large RAW/video batch over Wi-Fi.
