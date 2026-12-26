# Security Policy

## Supported Versions

| Version | Supported | Notes |
| :--- | :--- | :--- |
| `1.0.x` | Yes | Current signed production release series |
| `< 1.0.0` | No | Pre-release development builds |

## Reporting a Vulnerability

Please do **not** open a public GitHub issue for security, data-loss, or signing-key concerns.

1. Use GitHub's private **Security Advisories** (*Security → Advisories → Report a vulnerability*) on [notdropkun/Kairo](https://github.com/notdropkun/Kairo/security).
2. Include the Kairo version, Android OS level, steps to reproduce, and any relevant redacted logs.
3. Initial acknowledgment target is **72 hours**, with a fix or mitigation plan communicated within **14 days**.

## Privacy & Release Verification Guarantees

- Kairo uses zero accounts, zero cloud SDKs, and zero telemetry. `android.permission.INTERNET` and `android.permission.REQUEST_INSTALL_PACKAGES` are declared strictly for the user-initiated in-app GitHub Releases updater (`AppUpdater`).
- Complete-state `.kairos` archives never include `eleven_labs_api_key` or system credentials.
- Every GitHub Release publishes signed APKs alongside `SHA256SUMS.txt` and matching `CN=Kairos Study App` certificate fingerprint:

```text
Certificate SHA-256: 9cf141b491b0f52d27333aa6c70be7bfa06af0772ef17c28b46e0810cc7861ff
```

Verify an APK locally before installing:

```powershell
apksigner verify --print-certs Kairo-v1.0.0.apk
certutil -hashfile Kairo-v1.0.0.apk SHA256
```
