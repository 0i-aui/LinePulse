<div align="center">

  <img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher_round.png" width="112" height="112" alt="LinePulse App Icon" />

  <h1>LinePulse</h1>

  <p>
    <strong>Local-LAN, read-only Android monitor &amp; diagnostics client for Vodafone Egypt ZTE ZXHN H188A</strong>
    <br />
    <sub>تطبيق Android محلي وآمن لمراقبة وتشخيص راوتر Vodafone Egypt ZTE ZXHN H188A</sub>
  </p>

  <p>
    <a href="https://github.com/0i-aui/LinePulse/actions/workflows/ci.yml"><img src="https://github.com/0i-aui/LinePulse/actions/workflows/ci.yml/badge.svg" alt="CI" /></a>
    <a href="https://github.com/0i-aui/LinePulse/releases/latest"><img src="https://img.shields.io/github/v/release/0i-aui/LinePulse?color=0F766E&label=release" alt="Latest Release" /></a>
    <img src="https://img.shields.io/badge/Android-8.0%2B%20(API%2026%E2%80%9335)-3DDC84?logo=android&logoColor=white" alt="Android 8.0+" />
    <img src="https://img.shields.io/badge/Kotlin-2.2.21-7F52FF?logo=kotlin&logoColor=white" alt="Kotlin 2.2.21" />
    <img src="https://img.shields.io/badge/Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white" alt="Jetpack Compose Material 3" />
    <img src="https://img.shields.io/badge/TLS-HTTPS%20%2B%20TOFU%20Pinning-0EA5E9" alt="HTTPS + TOFU Pinning" />
    <a href="LICENSE"><img src="https://img.shields.io/badge/license-MIT-lightgrey" alt="MIT License" /></a>
  </p>

  <p>
    <a href="#features">Features</a> &bull;
    <a href="#whats-new-in-v09x">What's New</a> &bull;
    <a href="#security--privacy">Security</a> &bull;
    <a href="#download--verify">Download</a> &bull;
    <a href="#architecture">Architecture</a> &bull;
    <a href="#build--test">Build &amp; Test</a> &bull;
    <a href="docs/COMPATIBILITY.md">Compatibility</a>
  </p>

</div>

---

> [!IMPORTANT]
> **Read-Only Mode (`v0.9.1` / `versionCode 13`)**
>
> LinePulse connects directly to your router over **HTTPS inside your local LAN** and does **not** modify router settings in this release. All router write actions (Wi-Fi edits, DNS changes, MAC blocking, reboot) remain intentionally disabled until their exact firmware requests are verified and proven on real hardware. See [`docs/COMPATIBILITY.md`](docs/COMPATIBILITY.md) for the evidence matrix.

## Overview

**LinePulse** is a native **Kotlin / Jetpack Compose** app built specifically for the **Vodafone Egypt ZTE ZXHN H188A** running firmware **`H188A V2.1.1P9N3_VDF`** (`HardwareVer` containing `V2.1.1`).

- **Zero backend, zero telemetry, zero mock data** — router traffic stays strictly on your private RFC 1918 LAN.
- **Arabic-first RTL UI** with Material 3 dynamic styling (Light, Dark, and AMOLED themes) and Cairo / JetBrains Mono typography.
- **Privacy by default** — optional masking of sensitive values (serial number, WAN IP, SSID, MAC addresses) and optional `FLAG_SECURE` screen protection.

*(باختصار: تطبيق مفتوح المصدر وخالٍ تمامًا من الخوادم الوسيطة أو التتبع، يتصل بالراوتر محليًا عبر HTTPS فقط لمراقبة خط DSL، شبكات الواي فاي، الأجهزة المتصلة، جدار الحماية، وأدوات فحص الشبكة المحلية.)*

## What's New in v0.9.x

- **v0.9.1 — Security & Toolchain Hardening:** Rebuilt on **Gradle `8.14.9`** (patched against Gradle 8.x advisories), **AGP `8.11.2`**, **Kotlin `2.2.21`**, and **`androidx.core-ktx:1.16.0`**; upgraded all CI/release GitHub Actions to SHA-pinned **Node 24** releases; added [`SECURITY.md`](SECURITY.md), [`CONTRIBUTING.md`](CONTRIBUTING.md), Dependabot, and privacy-first issue templates; purged historical HAR/AI Studio artifacts from git history.
- **Firewall & Wi-Fi ACL (read-only):** Reads firewall protection level / `AntiAttack` status and Wi-Fi MAC filter policies & rules per SSID.
- **LAN Subnet & Port Scanner:** Pure local `/24` RFC 1918 discovery and common TCP port inspection with risky-port highlights (e.g., Telnet, FTP, SMB, RDP, TR-069).
- **Offline MAC Vendor Lookup:** Built-in IEEE OUI database to identify common manufacturers and flag locally-administered (randomized privacy) MAC addresses.
- **Continuous TCP Latency Diagnostics:** Multi-round ping probes with **Min / Avg / Max / Jitter / Packet Loss %** across the router (`443`) and optional public DNS endpoints (`1.1.1.1`, `8.8.8.8`, `9.9.9.9`).
- **Post-Login Gate & Route Resilience:** Safely classifies post-login wizard / change-password gates (never submits a new password), handles 404 menu views without triggering relogin loops, and supports alternate firmware `.lua` routes.
- **Sanitized Diagnostics Report (`نسخ التشخيص`):** Exports a names-only LTR structural report containing zero passwords, tokens, cookies, MACs, SSIDs, or IPs.

## Features

| Area | Capabilities |
| --- | --- |
| **Firmware Compatibility Gate** | Checks `SoftwareVer` and `HardwareVer` *before* sending credentials; unsupported routers are rejected immediately. |
| **Overview & DSL Line** | Firmware, uptime, masked serial & WAN IP, current/max down/up speeds, modulation (`XdslMode`), attenuation, SNR margin (raw values `1..24` flagged without guessing `dB`), CRC errors, and firewall summary. |
| **Wi-Fi (2.4 & 5 GHz) & ACL** | SSID (maskable), channel, radio & `Enable` state, encryption mode without guessing, plus read-only MAC ACL policies and rules. |
| **Devices & DNS** | DHCP client list with search, filters, local aliases, offline OUI vendor lookup, randomized-MAC badge, and current LAN DNS readout. |
| **Local Network Tools** | Private-LAN `/24` scanner, single-host TCP port scanner, and single/continuous TCP latency probe (`443/tcp`) with jitter and packet-loss metrics. |
| **Security & UX** | `AES-256-GCM` Keystore credential storage, optional biometric/PIN gate for sensitive actions, `FLAG_SECURE`, and Light / Dark / AMOLED Material 3 themes. |

## Security & Privacy

LinePulse follows a strict local-first, fail-closed security model. Full policy and disclosure details live in [`SECURITY.md`](SECURITY.md).

| Control | Implementation |
| --- | --- |
| **HTTPS Only** | `cleartextTrafficPermitted="false"` in [`network_security_config.xml`](app/src/main/res/xml/network_security_config.xml) with strict `https://` enforcement in `ZteRouterSession`. |
| **TOFU Certificate Pinning** | SHA-256 fingerprint pinned on first use per `gatewayIp` and committed only after the firmware gate passes. No trust-all fallback. |
| **Encrypted Credentials** | Passwords are encrypted with `AES-256-GCM` via `AndroidKeyStore`; plaintext byte arrays are zeroed after encryption. |
| **No Backups or Extraction** | `android:allowBackup="false"` with full exclusions in [`data_extraction_rules.xml`](app/src/main/res/xml/data_extraction_rules.xml) and [`full_backup_content.xml`](app/src/main/res/xml/full_backup_content.xml). |
| **Sensitive Action Gate** | Optional biometric/device-credential prompt before saving settings, testing saved credentials, clearing password, or resetting the certificate pin. |
| **Hardened Session Handling** | Single `Mutex`-serialized request queue, same-origin redirect validation, bounded response reads, cookie sanitization, single login attempt protection, and logout on backgrounding. |
| **Private-LAN Boundary** | Router requests and LAN/port scans enforce RFC 1918 private IPv4 addresses only. External connections occur only on user-triggered TCP `443` DNS latency checks. |
| **Clean Supply Chain** | GitHub Actions pinned to full commit SHAs, Gradle wrapper SHA-256 verified, CodeQL & Dependabot active, and zero secrets or keystores committed. |

## Download & Verify

1. Download the signed **`app-release.apk`** and **`SHA256SUMS.txt`** from **[Releases → Latest](https://github.com/0i-aui/LinePulse/releases/latest)**.
2. Verify integrity and signature before installing:

```bash
sha256sum -c SHA256SUMS.txt
apksigner verify --verbose --print-certs app-release.apk
```

3. Ensure your phone is connected to the router's local Wi-Fi network.

## Intentionally Disabled / Out of Scope

- **Disabled in read-only mode:** Wi-Fi edits, DNS / NextDNS writes, MAC blocking writes, and router reboot (`writesEnabled = false`).
- **Out of scope:** Other router models/firmwares, WAN reconnect, manual channel/TX power tuning, hidden SSID controls, bandwidth limiting, firmware flashing, or hidden/TR-069 accounts.

## Architecture

```text
app/src/main/java/com/ahmedsameh/routerh188a/
├── MainActivity.kt                  # App entry point, BiometricPrompt, FLAG_SECURE
├── data/
│   ├── RouterModels.kt              # Data models & RFC 1918 / MAC / SSID validators
│   ├── RouterClient.kt              # UI ↔ router client interface
│   ├── ZteH188aClient.kt            # H188A client (firmware gate + sequential reads)
│   ├── ZteRouterSession.kt          # HTTPS session, TOFU pinning, RSA Check, diagnostics
│   ├── ZteH188aParser.kt            # XML/JSON parser for DSL, Wi-Fi, ACL, firewall, DHCP
│   ├── LanScanner.kt                # Private-LAN /24 discovery & TCP port scanner
│   ├── MacVendorLookup.kt           # Offline IEEE OUI lookup & randomized MAC detector
│   ├── NetworkDiagnostics.kt        # Local connectivity observer & TCP jitter/loss ping
│   └── SecureCredentialsStore.kt    # Android Keystore AES-256-GCM credentials & cert pin
└── ui/
    ├── DashboardScreen.kt           # Main shell, navigation, sensitive-action auth gate
    ├── OnboardingScreen.kt          # First-run onboarding flow
    ├── RouterDialogs.kt             # Confirmation, alias, and diagnostic dialogs
    ├── RouterViewModel.kt           # State management, refresh, LAN tool jobs, logout
    ├── SectionStateLabels.kt        # Per-section state/error labels
    ├── Theme.kt                     # Material 3 (Light / Dark / AMOLED)
    ├── components/
    │   └── RouterComponents.kt      # Reusable UI components & sensitive-copy helpers
    └── tabs/
        ├── OverviewTab.kt           # Device status, WAN, DSL line & firewall summary
        ├── WifiTab.kt               # 2.4 / 5 GHz status, QR & read-only ACL rules
        ├── DevicesDnsTab.kt         # DHCP clients, OUI badges, DNS & latency ping
        ├── LanToolsSection.kt       # LAN subnet scanner & port-scan UI
        └── SettingsTab.kt           # Connection, security, theme & diagnostics export
```

## Build & Test

**Requirements:** JDK 17+ and Android SDK Platform 35.

```bash
git clone https://github.com/0i-aui/LinePulse.git
cd LinePulse
chmod +x gradlew

# Run unit tests (parser, fake router server, state reducers, LAN tools)
./gradlew :app:testDebugUnitTest

# Run Android Lint and assemble debug APK
./gradlew lintDebug assembleDebug
```

### Signed Releases (CI)

Releases are built, signed, verified (`apksigner verify` + `aapt2` version match), checksummed (`SHA256SUMS.txt`), and published automatically by [`.github/workflows/release.yml`](.github/workflows/release.yml) when a `v*` tag is pushed.

Required repository secrets: `KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, `KEY_PASSWORD`.

Tags without `beta`, `alpha`, or `rc` are published as the **Latest** stable release.

## Compatibility & Contributing

- Contribution guide: [`CONTRIBUTING.md`](CONTRIBUTING.md)
- Hardware/firmware evidence matrix: [`docs/COMPATIBILITY.md`](docs/COMPATIBILITY.md)
- Vulnerability reporting & APK verification: [`SECURITY.md`](SECURITY.md)
- When filing issues, use the app's **«نسخ التشخيص»** button and **never** attach raw `.har` files, passwords, tokens, cookies, MAC addresses, serial numbers, or personal SSIDs.

## License

Released under the **MIT License** — see [`LICENSE`](LICENSE).
