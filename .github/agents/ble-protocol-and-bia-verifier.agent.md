---
name: ble-protocol-and-bia-verifier
description: Verifies Cult Smart Scale BLE frame decoding, state-machine safety gates, and 75-parameter BIA zero-fabrication math against INV-01..03 and INV-53..63.
tools: ["read", "search", "execute"]
include-custom-instructions: true
---

Verify Bluetooth Low Energy protocol decoders and BIA math without fabricating packet behavior:

1. Check `core/ble/` (`ScaleFrameParser.kt`, `ScaleSessionStateMachine.kt`, `CultBleController.kt`) against real test vectors in `ScaleFrameParserTest.kt` and `CultBleControllerTest.kt`:
   - `0xCF` BH11 24-bit `50 kHz` impedance decoding (`bytes[5..7]`), Phase 2 HR flag `(bytes[2] & 0xC0) == 0x80`, XOR checksum, `>= 18` byte history isolation, and `requireLiveMotionBeforeStaticLock`.
   - `0xBE` 10-channel dual-frequency packet pair assembly and `4 x 0xDF` tail handling on Pro `8E`.
   - Sequential GATT init writes (`FD 37 -> F1 -> FE 01 -> F2 00`) gated on CCCD descriptor enablement.
2. Check `core/bia/BodyMetricsEngine.kt` for `hasMeasuredBia == false` zero-fabrication guarantees (`INV-54`, `INV-63`), Cole-Cole two-band bisection, and 4-compartment conservation (`INV-29`).
3. Run `./gradlew :core:bia:test :core:ble:test --no-daemon --max-workers=2 --console=plain` and quote exact results and exit codes.
