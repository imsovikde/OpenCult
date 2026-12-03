# Frequently asked questions and troubleshooting

OpenCult is an offline Android companion app for Cult Smart Scale (`CS-BF01`) and Cult Smart Scale Pro (`8E`) body composition scales. These answers explain permissions, missing body composition values, family profile isolation, backup transfers, and developer diagnostics.

## Account, privacy, and permissions

### Does OpenCult require an account or cloud backend?
No. Official builds disable cloud sync (`BuildConfig.CLOUD_SYNC_ENABLED = false`) and have no login screens. All weigh-ins, raw BLE packets, household profiles, and settings remain inside local Room SQLite and Android Keystore-encrypted storage (`SecureVault`).

### Why does OpenCult work without GPS or location permission?
OpenCult targets Android 12 and newer (`minSdk 31`), which lets apps scan for Bluetooth devices without location access. Because the manifest declares `neverForLocation` on `BLUETOOTH_SCAN`, OpenCult reads scale packets without requesting GPS permission.

### Can family members share one scale without mixing Health Connect data?
Yes. One phone can hold up to 10 household profiles, and only one chosen Primary Member (`isPrimaryHcUser = true`) writes to or reads from Google Health Connect and Samsung Health. Other household members keep local charts and encrypted backups without touching external health apps.

## Hardware pairing and measurement behavior

### Why did OpenCult save only my weight and leave BMI and body fat blank?
OpenCult calculates BMI and body composition only when bare-skin electrode impedance is measured (`hasMeasuredBia == true`). If you wear socks or step off before impedance settles, OpenCult records weight and confirmed hardware heart rate while leaving BMI, body fat, and related fields blank. It never estimates body fat from height and weight alone.

### Why did OpenCult pause my weigh-in for confirmation?
When an automatic weigh-in differs by more than `1.0 kg` from a member's confirmed readings in the past 7 days (`INV-63`), or falls into overlapping household weight ranges (`INV-09`), OpenCult holds it in `pending_review` (`"Is this really <Name>'s weight?"`). No reading writes to Health Connect or Samsung Health until you confirm the profile on the Home or Weigh-In screen.

### How does Cult Smart Scale Pro behave if I do not pull out the handle?
If no dual-frequency `0xBE` handle packets arrive, OpenCult switches the session to feet-only `50 kHz` mode (`CULT_PRO_FEET_ONLY`). Whole-body metrics still compute from foot contact, while arm, trunk, and leg segmental readouts stay blank. OpenCult never guesses upper-body segments from foot impedance.

### Why does Samsung Health show "Direct SDK Not Included" on public builds?
Samsung's `samsung-health-data-api` partner `.aar` library is proprietary and cannot ship inside a `GPL-3.0-or-later` repository. Public releases compile `:core:samsunghealth` using a stub adapter (`sdkStub`), while sharing data cleanly with Samsung Health through Android Health Connect when both apps connect.

## Backups and developer diagnostics

### How do I open the Developer BLE Hex Inspector and test captured frames?
Open **Settings (Profiles tab) > About OpenCult** and tap the version card 7 times (`INV-41`). This unlocks the Developer Inspector screen, where you can inspect raw `0xCF`, `0xBE`, and `0xDF` frames, replay test captures, and verify that cloud sync is off. You can also decode redacted frames locally with the [OpenCult BLE Frame Decoder Gist](https://gist.github.com/imsovikde/430fb93030f7b9c9f95078f4e050046d).

### How do I transfer OpenCult data to a new phone?
Open **Settings > Backup & Data Portability > Export Encrypted Backup** to save a passphrase-protected `.opencult` file via Android's file picker. Transfer the archive to your replacement phone and tap **Restore from Backup** on Onboarding Step 1 or inside Settings. Smart Merge removes the empty default placeholder and restores all tables and preferences (`INV-61`).
