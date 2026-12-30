---
id: ops/release-guide
axis: ops
modules: [app, data, engine, domain]
applies_to:
  - "app/build.gradle.kts"
  - "app/proguard-rules.pro"
  - "keystore.properties.example"
  - ".github/workflows/**"
  - "docs/ops/RELEASE_GUIDE.md"
depends_on:
  - ops/workflow
max_lines: 120
---
# Release & Keystore Signing Guide — Gekka `v1.0.0`

> **Security Rule**: NEVER commit `*.jks`, `*.keystore`, `*.p12`, or `keystore.properties` to Git (all are enforced in `.gitignore`). Back up your upload keystore securely in an encrypted password manager / offline drive.

## 1. Generate Your Release Keystore (`.jks`)
Run this single-line command from the repository root (replace passwords & identity values):

```bash
mkdir -p release && keytool -genkeypair -v -keystore release/gekka-release.jks -storetype PKCS12 -keyalg RSA -keysize 4096 -validity 10000 -alias gekka-release -dname "CN=AEX, OU=Gekka, O=AEX, L=Jakarta, S=DKI, C=ID"
```

## 2. Configure Local Signing (`keystore.properties`)
Copy the committed template and fill in your passwords:

```bash
cp keystore.properties.example keystore.properties
```

Edit `keystore.properties` at the repository root:
```properties
storeFile=release/gekka-release.jks
storePassword=YOUR_STORE_PASSWORD
keyAlias=gekka-release
keyPassword=YOUR_KEY_PASSWORD
```

`app/build.gradle.kts` automatically detects `keystore.properties` (or `GEKKA_KEYSTORE_*` environment variables) and enables V2 + V3 + V4 APK/AAB signing. When absent, release builds compile cleanly as unsigned artifacts for local/PR verification.

## 3. Build Signed Release APK & Play Store AAB
Run tests, `0`-warning Lint, docs validation, and signed R8 release outputs in one command:

```bash
./gradlew :domain:test :data:testDebugUnitTest :engine:testDebugUnitTest :app:testDebugUnitTest :data:lintDebug :engine:lintDebug :app:lintDebug :app:assembleRelease :app:bundleRelease && bash .agents/skills/token-efficient-dev/scripts/check_docs.sh
```

**Artifacts produced:**
- **Signed APK (sideload / GitHub Release)**: `app/build/outputs/apk/release/app-release.apk`
- **Signed AAB (Google Play Console)**: `app/build/outputs/bundle/release/app-release.aab`
- **R8 Deobfuscation Mapping (upload to Play Console)**: `app/build/outputs/mapping/release/mapping.txt`

Verify APK signature & certificate SHA-256:
```bash
apksigner verify --print-certs app/build/outputs/apk/release/app-release.apk
```

## 4. Configure GitHub Actions CI/CD Secrets
To let `.github/workflows/release.yml` automatically build & sign releases on every `v*` tag (`v1.0.0`, `v1.0.1`, ...):

1. Encode your `.jks` file to base64:
   ```bash
   base64 -w 0 release/gekka-release.jks
   ```
2. Add these 4 repository secrets under **GitHub Repo → Settings → Secrets and variables → Actions**:
   | Secret Name | Value |
   | :--- | :--- |
   | `GEKKA_KEYSTORE_BASE64` | Base64 output from step 1 |
   | `GEKKA_KEYSTORE_PASSWORD` | Keystore password |
   | `GEKKA_KEY_ALIAS` | Key alias (e.g. `gekka-release`) |
   | `GEKKA_KEY_PASSWORD` | Key password |
3. Push a release tag to trigger automated verification, signed APK/AAB build, and GitHub Release publishing:
   ```bash
   git tag -a v1.0.0 -m "Release Gekka v1.0.0" && git push origin v1.0.0
   ```

## 5. Play Store Pre-Submission Checklist
- **Version**: Bump `versionCode` (+1) and `versionName` in `app/build.gradle.kts` for every subsequent upload.
- **Permissions Declaration**: Only `CAMERA`, optional `RECORD_AUDIO`, and `VIBRATE` — zero `INTERNET`, zero `READ_MEDIA_IMAGES` / `READ_MEDIA_VIDEO`, zero GPS/location permissions.
- **Data Safety Form**: 100% offline, zero data collected, zero data shared with third parties.
- **Mapping File**: Upload `app/build/outputs/mapping/release/mapping.txt` alongside `app-release.aab`.
