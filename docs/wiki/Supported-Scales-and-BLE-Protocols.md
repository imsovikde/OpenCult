# Supported Scales & BLE Protocols

OpenCult communicates directly with Cult smart body fat scales over Android Bluetooth Low Energy (BLE) using `blessed-kotlin`, declaring `neverForLocation` on `BLUETOOTH_SCAN` (`minSdk 31`) so users never see unnecessary GPS prompts.

---

## Hardware Support Matrix

| Scale Model | Electrodes | Primary Service / Characteristics | Weight & Impedance | Segmental Body Map | Heart Rate |
|---|---|---|---|---|---|
| **Cult Smart Scale (`CS-BF01`)** | 4 foot electrodes | `0xFFF0` (`0xFFF4` notify, `0xFFF1` write) | `0xCF` weight + BH11 24-bit `50 kHz` impedance | Hidden (`STANDARD` mode) | Phase 2 capture (`0xC0`) |
| **Cult Smart Scale Pro (`8E`)** | 4 foot + 4 handle | `0xFFF0`, `0x181B`, `0x181D`, `0xFFB0` | `0xCF` + `0xBE` (10 channels, `20/100 kHz`) + `0xDF` | 5 segments (L/R Arm, Trunk, L/R Leg) | Captured during measurement |
| **Pro Scale (Feet-Only Mode)** | 4 foot contacts only | `0xFFF0` | Single-frequency `50 kHz` fallback | Marked unavailable (`null`) | Phase 2 capture if steady |

---

## Wire-Level Protocol Summary

### Primary GATT Profile

- **Service UUID:** `0000fff0-0000-1000-8000-00805f9b34fb`
- **Write Characteristic:** `0000fff1-0000-1000-8000-00805f9b34fb` (`WRITE` / `WRITE_NO_RESPONSE`)
- **Notify Characteristic:** `0000fff4-0000-1000-8000-00805f9b34fb` (CCCD `0x2902` awaited before commands)
- **Battery Service:** `0000180f-0000-1000-8000-00805f9b34fb` / `0x2A19`

### Serialized GATT Initialization Sequence

When connecting (`INV-57`), OpenCult waits for descriptor activation and dispatches commands sequentially through `writeCharacteristic` callbacks:

1. `FD 37`: Wake / sync initialization handshake
2. `F1`: Scale clock / state synchronization
3. `FE 01`: Multi-electrode command when applicable
4. `F2 00`: History / stored record sync trigger (filtered out of live weigh-ins)

### Frame Decoders

- **`0xCF` Frames (11 bytes live; 18+ bytes history):**
  - `bytes[3..4]`: Little-endian `uint16 / 100.0` weight in kilograms (`kg`).
  - `bytes[5..7]`: BH11 24-bit encrypted single-frequency `50 kHz` whole-body impedance (`decodeBh11Impedance24Bit`, verified against `libbh1BodyComposition.so` `Bh11DecodeImpedance` at `0xadc..0xb14`) alongside 14-bit deci-ohm impedance in `bytes[1..2]` during barefoot contact. On 4-electrode `CS-BF01`, this frame carries one 2-leg circuit impedance with zero per-corner (`FL`/`FR`/`RL`/`RR`) pad bitmask or socks-vs-2-pad distinction.
  - `(bytes[2] & 0xC0) == 0x80`: Indicates Phase 2 heart-rate measurement is active (`heartRateBpm = null` so impedance low bytes are never misread as pulse rate).
  - `bytes[9]`: Status/phase byte (`0x01` settling, `0x00` stable, `0x05` / `0x08` multi-electrode BIA active).
  - `bytes[10]`: XOR checksum across `bytes[0..9]`.
- **`0xBE` Frames (13 bytes x 2 packets):**
  - `bytes[1] == 0x00` (Set A) and `0x01` (Set B), carrying 5 x `uint16_le` values per packet for 10 dual-frequency whole-body and segmental impedance channels.
- **Anti-Noise & Member-Safety Protections (`INV-53`, `INV-58`, `INV-59`, `INV-63`):**
  - Buffered history packets (`>= 18` bytes) and passive static `0x00`/`0xA0` replay frames prior to live `0x01` settling are isolated from live session auto-launches.
  - Two-pad or brushed foot contact keeps partial-contact state without locking single transient brushes as valid body composition when heart rate did not lock.
  - Weigh-ins shifting by `> 1.0 kg` from a member's confirmed weight within the last `7 days` pause in `pending_review` (`"Is this really <Name>'s weight?"`) before Health Connect or Samsung Health sync.
  - Every raw hex notification is preserved in Room `raw_ble_packets` (`INV-01`) so future calibration improvements can deterministically recalculate historical sessions.
