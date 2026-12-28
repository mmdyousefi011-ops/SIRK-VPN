# SIRK VPN — Android starter project

**Developer:** MOHAMMAD YOUSEFI  
**Application ID:** `com.sirk.vpn`

## Build APK with GitHub Actions

1. Create a new GitHub repository (for example `sirk-vpn`).
2. Upload the contents of this folder to the repository root.
3. Push to the `main` branch, or open **Actions → Build SIRK VPN APK → Run workflow**.
4. Download the `SIRK-VPN-debug-APK` artifact from the completed workflow.

The workflow creates a debug-signed APK suitable for testing and direct installation. A production release should use a private signing key stored as GitHub Actions secrets.

## Included in this starter

- Jetpack Compose dark UI with Home, Public Servers, Configurations, Speed Test and Settings screens.
- Local storage for imported configuration text.
- Subscription URL fetch with basic URI-line extraction.
- Public server list fetch from a JSON endpoint.
- Initial download speed test against Cloudflare's public speed endpoint.
- GitHub Actions workflow for APK compilation.

## Public server API contract

Set the app's Public Server API URL to an HTTPS endpoint returning a JSON array:

```json
[
  {
    "name": "Stockholm 01",
    "country": "Sweden",
    "protocol": "WireGuard",
    "address": "vpn.example.net:51820",
    "ping": "35 ms"
  }
]
```

This endpoint is intended to expose public metadata only. Never put admin credentials, private keys, or user-specific secrets in the Android APK. Build a separate authenticated admin backend/dashboard to create, edit, enable/disable, and monitor server records; expose only safe public server metadata to the app.

## Important implementation status

This is a **starter source project**, not yet a production VPN client. It does not currently establish a VPN tunnel. A working connection requires integrating and testing a compatible VPN engine (for example, WireGuard userspace backend and/or a supported V2Ray/Xray core), implementing Android `VpnService`, and supplying valid server credentials/configurations.

The current speed test measures download only. Upload, latency, jitter, multi-region test selection, and a nearby dedicated test server are not implemented yet. Do not advertise a speed guarantee.

The subscription importer stores recognized URI formats as text. It does not yet validate or connect using those profiles. WireGuard configuration text is stored but not parsed into a live tunnel.

## Recommended next milestones

1. Implement admin backend + dashboard (server CRUD, health checks, public read-only endpoint).
2. Integrate VPN engines and Android VpnService lifecycle.
3. Implement safe config parsing, QR import/export, and subscription refresh.
4. Add download/upload/ping/jitter test using dedicated test nodes.
5. Add release signing through encrypted GitHub secrets and test on real Android devices.
