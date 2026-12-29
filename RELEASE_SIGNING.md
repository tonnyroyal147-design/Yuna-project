# Yuna Release Signing Guide

Every Yuna APK update must be signed with the **same release keystore** so Android allows in-place upgrades and keeps all app settings, memories, encrypted API keys, and imported models intact.

## 1. Create the release keystore (once)

Run this on your own computer (requires JDK `keytool`):

```bash
keytool -genkeypair -v \
  -keystore yuna-release.jks \
  -alias upload \
  -keyalg RSA \
  -keysize 4096 \
  -validity 10000
```

- Keep `-alias upload` — it matches the existing release signing config in `app/build.gradle.kts`.
- Choose strong, unique passwords for both the keystore and the key, and save them in your password manager right away.
- **Never commit `yuna-release.jks`, passwords, or API keys to Git.**

## 2. Back up the keystore safely

If you lose this keystore or its passwords, Android will **not** allow future APKs to update existing installations without uninstalling (which erases app data).

1. Store `yuna-release.jks` in **at least two separate safe places** (for example, your password manager as a secure file attachment **and** an encrypted USB drive or offline backup).
2. Store the keystore password, key password, and alias (`upload`) in your password manager.
3. Also record the certificate SHA-256 fingerprint for future verification:
   ```bash
   keytool -list -v -keystore yuna-release.jks -alias upload | grep SHA256
   ```

## 3. Encode and store in GitHub Secrets

Encode the keystore as base64 (do not commit the output file):

- **macOS:** `base64 -i yuna-release.jks | pbcopy`
- **Linux:** `base64 -w 0 yuna-release.jks`
- **Windows (PowerShell):** `[Convert]::ToBase64String([IO.File]::ReadAllBytes("yuna-release.jks")) | Set-Clipboard`

In your GitHub repository, go to **Settings → Secrets and variables → Actions → New repository secret** and add:

| Secret Name | Value |
| --- | --- |
| `ANDROID_KEYSTORE_BASE64` | Base64 string of `yuna-release.jks` |
| `ANDROID_STORE_PASSWORD` | Your keystore password |
| `ANDROID_KEY_PASSWORD` | Your key password |

Delete any temporary base64 text file from disk afterward.

## 4. Publish & install a release (Private or Public repo)

Push a semantic version tag (or run the workflow manually from **Actions → Run workflow**):

```bash
git tag -a v1.1.0 -m "Short release summary"
git push origin v1.1.0
```

GitHub Actions (`.github/workflows/release.yml`) automatically:
1. Increases `versionCode` from the tag (`v1.1.0` → `10100`).
2. Embeds your `owner/repo` into `BuildConfig.UPDATE_GITHUB_REPO` (no GitHub token is ever added to the app).
3. Builds and signs the release APK with your GitHub Secrets keystore.
4. Computes its SHA-256 checksum.
5. Uploads the APK + `.sha256` as a workflow artifact and publishes the GitHub Release (works for both **private** and **public** repositories).

### Updating from a **private** repository (recommended for personal builds)
Because the app never stores a GitHub token, download the signed `.apk` directly on your phone from your private GitHub Release or workflow artifact while signed into GitHub in your browser, then open **Settings → About → Install update from file** in Yuna. Yuna verifies the same package name, same signing certificate, and a higher `versionCode` before opening Android's installer, keeping all settings, memories, encrypted keys, and imported models intact.

### Updating from a **public** repository
If your repository is public, Yuna also checks GitHub Releases once a day and from **Settings → About → Check for updates** without any token.
