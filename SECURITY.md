# Security Policy | سياسة الأمان

## Supported Versions

| Version | Supported |
| --- | --- |
| `0.9.x` (latest) | :white_check_mark: |
| `< 0.9.0` (older pre-releases) | :x: |

## Security Model

LinePulse is a **local-LAN, read-only** Android client for the Vodafone Egypt **ZTE ZXHN H188A** (`H188A V2.1.1P9N3_VDF`). Its security posture is built around the following guarantees:

- **HTTPS only:** `cleartextTrafficPermitted="false"` is enforced in [`network_security_config.xml`](app/src/main/res/xml/network_security_config.xml) and `https://` is validated in `ZteRouterSession`.
- **TOFU certificate pinning:** The router's self-signed TLS certificate SHA-256 fingerprint is pinned on first use, scoped to the configured `gatewayIp`, and committed only after the firmware gate confirms the target device. There is no trust-all fallback.
- **No backups / data extraction:** `android:allowBackup="false"` with full exclusions in [`data_extraction_rules.xml`](app/src/main/res/xml/data_extraction_rules.xml) and [`full_backup_content.xml`](app/src/main/res/xml/full_backup_content.xml).
- **Encrypted credentials:** Saved router passwords are encrypted with `AES-256-GCM` using a key stored in `AndroidKeyStore`. Plaintext byte arrays are zeroed after encryption.
- **Optional biometric/PIN gate & screen protection:** Sensitive actions (saving settings, testing with saved password, clearing credentials, resetting certificate pin) can require device authentication, and `FLAG_SECURE` can be enabled in Settings.
- **Private-LAN scope:** Router connections and LAN/port scans strictly require RFC 1918 private IPv4 addresses. Optional TCP latency probes only connect to `443/tcp` on `1.1.1.1`, `8.8.8.8`, and `9.9.9.9` when explicitly triggered by the user.
- **Signed releases only:** Official APKs are built and verified in GitHub Actions using repository secrets (`KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`). No keystore or signing secret is ever stored in the repository.

## Reporting a Vulnerability | الإبلاغ عن ثغرة أمنية

Please **do not** open a public GitHub issue for security vulnerabilities.

Instead, report vulnerabilities privately through **[GitHub Security Advisories](https://github.com/0i-aui/LinePulse/security/advisories/new)** (or contact the maintainer privately on GitHub).

When submitting an issue or security report, **never** include:

- Router admin passwords or Wi-Fi passphrases
- Raw `.har` / `.pcap` captures
- Session tokens (`sess_token`, `login_token`, `_sessionTOKEN`) or cookies
- Real MAC addresses, serial numbers, WAN IPs, or personal SSIDs

The built-in **«نسخ التشخيص»** button exports a names-only structural report specifically sanitized to exclude all secrets and device identifiers.

## Verifying Release APKs

Each GitHub release includes `app-release.apk` and a `SHA256SUMS.txt` checksum file. You can verify the downloaded APK before installing:

```bash
sha256sum -c SHA256SUMS.txt
apksigner verify --verbose --print-certs app-release.apk
```
