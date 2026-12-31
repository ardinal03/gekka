# Security & Privacy Policy

## Privacy & Security Model

**Gekka** is engineered from the ground up as a **100% offline, zero-telemetry Android photography studio**:

- **Zero Network Access:** The app manifest declares **no `INTERNET`** and **no `ACCESS_NETWORK_STATE`** permissions. Photos, videos, custom presets, and `.cube` LUTs can never leave your device.
- **Minimal Permissions:** Only `CAMERA`, optional `RECORD_AUDIO` (for video audio; clean silent recording fallback if denied), and `VIBRATE`. Zero broad storage permissions (`READ_MEDIA_IMAGES` / `READ_MEDIA_VIDEO` / `MANAGE_EXTERNAL_STORAGE`) — external media access uses Android's System Photo Picker (`PickVisualMedia`) and scoped `MediaStore` writes to `DCIM/Gekka/`.
- **Guaranteed GPS EXIF Stripping:** `MediaStoreSaver` explicitly strips all GPS location tags (`TAG_GPS_*`) from every captured and exported JPEG while preserving safe photography metadata (`EXIF Software = Gekka`).
- **Hardened External Share Ingestion:** `ShareEntryActivity` strictly accepts `content://` URIs only (rejecting `file://` path traversal against app-private files), propagates scoped `ClipData` read grants, and validates imported `.cube` LUT streams (`2..65` grid size, `<= 12 MB` cap) on background I/O threads.
- **Safe Media Trimming:** `VideoTrimmer` skips untrusted/vendor metadata tracks, enforces a `32 MB` per-sample memory cap, and automatically discards incomplete `IS_PENDING` MediaStore entries on failure.

## Supported Versions

| Version | Supported |
| :--- | :---: |
| `1.0.x` | Yes |
| `< 1.0.0` | No — please upgrade to the latest GitHub Release |

## Reporting a Vulnerability

Please **do not** open a public GitHub Issue for security or privacy vulnerabilities.

Instead, report vulnerabilities privately via **GitHub Security Advisories** (*Report a vulnerability* in the repository's **Security** tab).

Please include:
- A clear description of the issue and potential impact.
- Reproduction steps or proof-of-concept.
- Gekka version (`Settings` / App Info), Android version, and device model.

We aim to acknowledge reports within 72 hours and coordinate a fix before public disclosure.
