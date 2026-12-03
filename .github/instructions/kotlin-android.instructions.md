---
applyTo: "**/*.kt,**/*.kts"
---

# Kotlin & Jetpack Compose Conventions

- Target JVM 17 (`compileSdk = 36`, `minSdk = 31`).
- Keep `:core:bia` pure Kotlin with zero Android framework imports so unit tests run on the JVM without Robolectric.
- In `:core:ble`, dispatch all `BluetoothCentralManager` / `BluetoothPeripheral` work onto `OpenCultBleThread`, wait for `onNotificationStateUpdate` before GATT initialization writes (`FD 37`, `F1`, `FE 01`, `F2 00`), and guard static `0x00`/`0xA0` passive frames until live `0x01` settling arrives (`INV-53`, `INV-63`).
- In `:core:designsystem` and `:feature:*`, resolve all colors, typography (`tnum` on numeric telemetry), shapes, spacing, and motion specs through `OpenCultTheme` and `OpenCultMotion`. Keep touch targets `>= 48.dp` and verify `360dp @ 1.5x` font scale without text clipping.
- In `:core:database` and `:core:healthconnect` / `:core:samsunghealth`, enforce `PrimaryOwnershipPolicy` inside transactions so secondary household members never trigger external health writes or reads.
- Avoid unused local variables, boxed `Double?`/`Int?` comparisons, and redundant null checks flagged by CodeQL `java-kotlin` (`INV-36`, `INV-65`).
- Whenever fixing a behavioral or UI bug, add a regression unit/Compose test and append matching entries to `HALL_OF_SHAME.md` and `INVARIANTS.md` (`INV-23`).
