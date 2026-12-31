# Contributing to LinePulse

Thank you for helping improve **LinePulse**!

## Ground Rules

1. **Read-only by default:** Do not enable router write actions (`writesEnabled = true`) unless the exact firmware endpoint, payload, and readback verification are proven and documented in [`docs/COMPATIBILITY.md`](docs/COMPATIBILITY.md).
2. **Never commit sensitive data:** No passwords, keystores, signing keys, `.har`/`.pcap` captures, session tokens, cookies, real MAC addresses, serial numbers, WAN IPs, or personal SSIDs.
3. **Preserve TLS & LAN safety:** Never add trust-all `X509TrustManager` fallbacks, never enable cleartext HTTP, and keep router/LAN scanning restricted to RFC 1918 private IPv4 addresses.
4. **Report security bugs privately:** Follow [`SECURITY.md`](SECURITY.md) — never open a public issue for vulnerabilities.

## Local Development

**Requirements:** JDK 17+ and Android SDK Platform 35.

```bash
./gradlew :app:testDebugUnitTest
./gradlew lintDebug assembleDebug
```

## Pull Requests

- Keep changes focused and small.
- Add or update unit tests in `app/src/test/` for parser, session, reducer, or LAN tool changes.
- Ensure CI (`testDebugUnitTest`, `lintDebug`, `assembleDebug`) and CodeQL pass before merging.
- Update [`docs/COMPATIBILITY.md`](docs/COMPATIBILITY.md) whenever router routes, fields, or compatibility assumptions change.
