# Security Policy

## Reporting a Vulnerability

Please report security issues privately using GitHub Security Advisories on this repository rather than opening a public issue.

## Security Model

- **Minimal permissions:** The `play` build requests only `CAMERA` (for scanning) and has no `INTERNET` permission. The `github` build adds `INTERNET` and `REQUEST_INSTALL_PACKAGES` solely for verified self-updates.
- **No automatic link opening:** Scanned QR codes are always shown to the user before any action is taken. Dangerous URI schemes (`file:`, `content:`, `javascript:`, `data:`) are blocked, and `intent://` URIs are sanitized (`component`, `selector`, and flags stripped; `BROWSABLE` enforced).
- **Local-only data:** Scan history stays on device storage and is excluded from Android cloud backups.
- **Signed updates (`github` flavor):** Updates require HTTPS from GitHub hosts, SHA-256 digest match, ECDSA P-256 signature verification against the embedded public key, monotonically increasing `versionCode`, matching package name, and matching APK signing certificate.
