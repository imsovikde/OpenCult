# Getting started with OpenCult

OpenCult is an offline Android companion app for Cult Smart Scale (`CS-BF01`) and Cult Smart Scale Pro (`8E`) body composition scales. It runs on Android 12 through Android 16 (`minSdk 31`, `targetSdk 36`) without user accounts, cloud servers, or GPS location permissions.

## How do I install OpenCult from a signed APK?

Download the latest signed APK and `SHA256SUMS.txt` file from [GitHub Releases](https://github.com/imsovikde/OpenCult/releases/latest), verify the checksum, and install the app on Android 12 or newer. The 3-step onboarding flow lets you restore an existing backup or configure Bluetooth permissions and your scale profile in under a minute.

1. Download `opencult-v0.7.0-release.apk` and `SHA256SUMS.txt` from [GitHub Releases](https://github.com/imsovikde/OpenCult/releases/latest).
2. Verify the download digest before installing:

```bash
sha256sum -c SHA256SUMS.txt
```

3. Install the APK on your Android 12+ phone and open OpenCult.
4. On Onboarding Step 1 (Welcome), start a fresh profile or tap **Restore from Backup** to import a `.opencult` or verified JSON archive via Android's file picker.
5. On Step 2 (Bluetooth and Health Connect), grant `BLUETOOTH_SCAN` and `BLUETOOTH_CONNECT`, then choose optional Health Connect permissions for the Primary Member.
6. On Step 3 (Scale and Profile), select `Cult Smart Scale` or `Cult Smart Scale Pro` and enter your height, biological sex, birth year, and optional target weight.
7. Step barefoot onto your scale with Bluetooth enabled to record weight, bioelectrical impedance, and standing heart rate directly to your phone.

## How do I build and test OpenCult from source?

Developers need JDK 17, Android SDK 36, and Python 3.12+ to build and test OpenCult offline. Because official builds set `BuildConfig.CLOUD_SYNC_ENABLED` to `false` and use `SupabaseConfig.Dormant`, debug APKs and unit tests run without `.env.local` files, API keys, or cloud credentials. The `:core:samsunghealth` module builds with no external SDK files using `sdkStub`; placing `samsung-health-data-api-1.1.0.aar` inside the gitignored `core/samsunghealth/libs/` directory enables `sdkEnabled`.

```bash
git clone https://github.com/imsovikde/OpenCult.git
cd OpenCult

# Pure-Kotlin BIA/BLE tests + 16-module Robolectric/Compose suites
./gradlew :core:bia:test :core:ble:test testDebugUnitTest --no-daemon --max-workers=2 --console=plain

# Debug APK + debug lint (release tasks check signing keystore secrets)
./gradlew :app:assembleDebug :app:lintDebug --no-daemon --max-workers=2 --console=plain

# Repository sanitization and prose checks (INV-62)
python scripts/audit_repo_hygiene.py
```
