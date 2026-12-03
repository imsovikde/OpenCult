# Supported scales and BLE protocols

OpenCult communicates directly with Cult smart body composition scales over Android Bluetooth Low Energy (BLE) using `blessed-kotlin` on a dedicated `OpenCultBleThread`. On Android 12 and newer (`minSdk 31`), OpenCult declares `neverForLocation` on `BLUETOOTH_SCAN` so users can connect to hardware without granting GPS or coarse location permissions.

## Which Cult Smart Scales does OpenCult support?

OpenCult directly supports the 4-electrode Cult Smart Scale (`CS-BF01`) and the 8-electrode Cult Smart Scale Pro (`8E`). On the 4-electrode scale, OpenCult exposes 42 consumer-visible whole-body metrics (`44` non-Pro total) computed from `50 kHz` foot impedance. On the Pro model with the retractable handle raised, it resolves all 75 catalog metrics across 5 body segments; keeping the handle stowed falls back automatically to `50 kHz` feet-only math without guessing upper-body values.

| Scale Model | Electrodes | Primary Service / Characteristics | Weight & Impedance | Segmental Body Map | Heart Rate |
|---|---|---|---|---|---|
| Cult Smart Scale (`CS-BF01`) | 4 foot electrodes | `0xFFF0` (`0xFFF4` notify, `0xFFF1` write) | `0xCF` weight + BH11 24-bit `50 kHz` Z | Hidden (`STANDARD` mode) | Phase 2 capture (`0xC0`) |
| Cult Smart Scale Pro (`8E`) | 4 foot + 4 handle | `0xFFF0`, `0x181B`, `0x181D`, `0xFFB0` | `0xCF` + `0xBE` (10 channels, `20/100 kHz`) + `0xDF` | 5 segments (L/R Arm, Trunk, L/R Leg) | Captured during measurement |
| Pro Scale (Feet-Only Mode) | 4 foot contacts only | `0xFFF0` | Single-frequency `50 kHz` fallback | Marked unavailable (`null`) | Phase 2 capture if steady |

## What GATT services and handshake commands does OpenCult use?

OpenCult connects over GATT primary service `0000fff0-0000-1000-8000-00805f9b34fb`, writes control commands to `0000fff1-0000-1000-8000-00805f9b34fb`, subscribes to notifications on `0000fff4-0000-1000-8000-00805f9b34fb`, and reads battery level from `0000180f-0000-1000-8000-00805f9b34fb` (`0x2A19`). After enabling CCCD `0x2902` (`INV-57`), it sends commands sequentially through `writeCharacteristic` callbacks.

1. `FD 37`: Wake and sync initialization handshake.
2. `F1`: Scale clock and state synchronization.
3. `FE 01`: Multi-electrode command when applicable.
4. `F2 00`: History / stored record sync trigger (isolated from live weigh-ins).

## How does OpenCult decode `0xCF`, `0xBE`, and `0xDF` packets?

Every incoming BLE notification passes XOR checksum validation, history/stale replay filtering, and hardware-truth impedance gating before reaching the database. You can also test anonymized packet hex captures offline with the companion [OpenCult BLE Frame Decoder Gist](https://gist.github.com/imsovikde/430fb93030f7b9c9f95078f4e050046d).

### Live and history `0xCF` frames (11 bytes live; 18+ bytes history)

`bytes[3..4]` stores little-endian `uint16 / 100.0` weight in kilograms (`kg`), and `bytes[10]` carries the XOR checksum across `bytes[0..9]`. `bytes[5..7]` encodes the BH11 24-bit `50 kHz` whole-body impedance decoded by `decodeBh11Impedance24Bit` (verified against `libbh1BodyComposition.so` `Bh11DecodeImpedance` at `0xadc..0xb14`, alongside 14-bit deci-ohm impedance in `bytes[1..2]` during barefoot contact; `CS-BF01` carries one 2-leg circuit impedance with no per-corner pad bitmask). When `(bytes[2] & 0xC0) == 0x80`, Phase 2 heart rate measurement is active and `heartRateBpm` stays `null` until `(bytes[2] & 0xC0) == 0xC0` confirms a valid BPM reading (`bytes[9]` tracks status `0x01` settling, `0x00` stable, `0x05`/`0x08` multi-electrode BIA active).

### Dual-frequency `0xBE` and tail `0xDF` frames

On the Pro scale, two 13-byte `0xBE` notifications (`bytes[1] == 0x00` for Set A at `20 kHz` and `0x01` for Set B at `100 kHz`) deliver five `uint16_le` channels per frame across limbs and trunk, followed by four `0xDF` frames.

### Stale-frame and member safety guards (`INV-53`, `INV-58`, `INV-59`, `INV-63`)

Buffered history frames (`>= 18` bytes) and passive `0x00` / `0xA0` wake frames arriving prior to live `0x01` settling never auto-open a weigh-in overlay. Partial brushed contact keeps `PARTIAL_CONTACT` state without locking transient single-sample impedance if heart rate did not lock. Automatic weigh-ins differing by more than `1.0 kg` from a confirmed reading within the last 7 days pause in `pending_review` (`"Is this really <Name>'s weight?"`) before syncing with Health Connect or Samsung Health, while every raw hex notification stays preserved inside `raw_ble_packets` (`INV-01`).
