# Security Policy

## Reporting a Vulnerability

Please report security issues privately using GitHub Security Advisories on this repository rather than opening a public issue.

## Security Model

- **Minimal permissions:**
  - **Kolay QR:** The `play` build requests only `CAMERA` and has no `INTERNET` permission. The `github` build adds `INTERNET` and `REQUEST_INSTALL_PACKAGES` solely for verified self-updates.
  - **Kolay Scan:** Both flavors request only `CAMERA` and `INTERNET` (used strictly for user-initiated OCR language downloads from pinned `tesseract-ocr/tessdata_fast` with SHA-256 verification and for local Wi-Fi eSCL scanners). No storage permissions are requested. The `github` flavor adds `REQUEST_INSTALL_PACKAGES` for verified self-updates.
- **No automatic link opening (Kolay QR):** Scanned QR codes are always shown to the user before any action is taken. Dangerous URI schemes (`file:`, `content:`, `javascript:`, `data:`) are blocked, and `intent://` URIs are sanitized (`component`, `selector`, and flags stripped; `BROWSABLE` enforced).
- **Local-only LAN scanner with TOFU pinning (Kolay Scan):** The eSCL network scanner client restricts connections strictly to private LAN / link-local addresses (`10/8`, `172.16/12`, `192.168/16`, `169.254/16`, `fc00::/7`, `fe80::/10`; loopback, CGNAT, multicast, and public addresses are rejected). HTTPS is always attempted first with per-device Trust-On-First-Use (TOFU) leaf certificate SHA-256 pinning. Plain HTTP fallback is permitted only for unpinned LAN scanners and never silently downgrades a previously pinned scanner. `Location` headers from scanners are restricted to path-only on the already-verified endpoint.
- **Verified OCR language downloads (Kolay Scan):** OCR traineddata files are downloaded over HTTPS from a fixed commit of `tesseract-ocr/tessdata_fast` and verified against hardcoded SHA-256 digests before activation.
- **Local-only data:** Scan history, scanned documents, OCR text, and TOFU certificate pins stay on device storage and are excluded from Android cloud backups.
- **Signed updates (`github` flavor):** Updates require HTTPS from GitHub hosts, SHA-256 digest match, ECDSA P-256 signature verification against the embedded public key, monotonically increasing `versionCode`, matching package name, and matching APK signing certificate.
