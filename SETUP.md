# HaiWall Release Signing & CI/CD Setup

Package ID: `com.HaiWall` · Workflow: `.github/workflows/android.yml`

## 1. Create Your Upload Keystore

Run this once locally (requires JDK `keytool`). Keep `-alias upload` to match the existing Gradle `release` signing configuration:

```bash
keytool -genkeypair -v \
  -keystore my-upload-key.jks \
  -storetype PKCS12 \
  -alias upload \
  -keyalg RSA \
  -keysize 2048 \
  -validity 10000 \
  -dname "CN=HaiWall, OU=Android, O=Haldarai, L=YourCity, ST=YourState, C=US"
```

When prompted, enter a strong keystore password and key password (save both in a password manager).

> **Warning — Back up your keystore!**
> Store `my-upload-key.jks` and its passwords in at least two secure offline/password-manager backups, and **never commit it to Git**. If you lose this upload keystore (and have not enrolled or configured a reset key in Google Play App Signing), you will be unable to publish updates to `com.HaiWall` on Google Play.

## 2. Convert the Keystore to Base64

Copy the single-line base64 output produced for your OS:

**Windows (PowerShell):**
```powershell
[Convert]::ToBase64String([IO.File]::ReadAllBytes("my-upload-key.jks")) | Set-Clipboard
```
*(Copies directly to your clipboard. To print to a file instead, replace `| Set-Clipboard` with `| Out-File -Encoding ascii keystore.b64` and delete `keystore.b64` afterwards.)*

**macOS:**
```bash
base64 -i my-upload-key.jks | tr -d '\n' | pbcopy
```

**Linux:**
```bash
base64 -w 0 my-upload-key.jks
```

## 3. Add GitHub Repository Secrets

In your GitHub repository, open:
**Settings → Secrets and variables → Actions → New repository secret**

Add these four secrets:

| Secret Name | Value |
|---|---|
| `RELEASE_KEYSTORE_BASE64` | Single-line base64 string from Step 2 |
| `STORE_PASSWORD` | Keystore password chosen in Step 1 |
| `KEY_PASSWORD` | Key password chosen in Step 1 |
| `KEY_ALIAS` | `upload` *(matches `app/build.gradle.kts`)* |

*(If `RELEASE_KEYSTORE_BASE64` is not set yet, CI will still run using a temporary PKCS12 keystore and print a warning that the artifact must **not** be uploaded to Google Play.)*

## 4. Trigger a Release

- **Full production release (version tag):**
  ```bash
  git tag v1.0.0 && git push origin v1.0.0
  ```
  Sets `versionName` to `1.0.0` and publishes a full GitHub Release containing `HaiWall-v1.0.0.apk`, `HaiWall-v1.0.0.aab`, `HaiWall-v1.0.0-debug.apk`, and source `.zip`/`.tar.gz` archives.
- **Prerelease (branch push or manual run):**
  - Push to `main` / `master`, or
  - Open the **Actions** tab → **HaiWall Android CI & Release** → **Run workflow**.
  Publishes a prerelease tagged `v1.0.<run_number>`.
- **R8 `mapping.txt`:** Kept off public GitHub Releases and uploaded exclusively as the private `haiwall-mapping` Actions artifact (30-day retention) for Play Console crash deobfuscation.
