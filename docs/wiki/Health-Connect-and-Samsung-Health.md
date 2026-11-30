# Health Connect & Samsung Health Sync

OpenCult is built for shared household scales (up to **10 profiles** on one phone) while protecting personal cloud health ecosystems from accidental cross-contamination.

---

## Strict Primary Member Isolation Rule

Health Connect and Samsung Health only represent **one signed-in person per Android device**. OpenCult enforces `PrimaryOwnershipPolicy` inside every database transaction:

- Only **one** household profile can hold `isPrimaryHcUser = true` at any moment.
- Selecting a new Primary Member atomically clears prior primary flags and triggers `ExternalHealthIsolationAuditor` to purge synced Health Connect / Samsung Health ledger records belonging to any secondary member (`SHAME-016`, `INV-05`).
- Secondary members enjoy full on-device analytics, charts, weight-window auto-matching (`+/-2.5 kg` configurable), and encrypted `.opencult` backups while staying 100% isolated from external health stores.

---

## Google Health Connect (`:core:healthconnect`)

- **Writes (Primary Member only, provenance-gated):**
  - `WeightRecord`
  - `HeightRecord`
  - `BodyFatRecord`, `LeanBodyMassRecord`, `BoneMassRecord`, `BodyWaterMassRecord`, `BasalMetabolicRateRecord` (written ONLY when `hasMeasuredBia == true`, `INV-54`)
  - `HeartRateRecord` (written ONLY when hardware pulse rate was measured)
- **Deterministic Idempotency:** Every record uses a deterministic `clientRecordId` and increments `clientRecordVersion` on profile reassignment or soft-deletion, preventing duplicates across retries or restores.
- **Two-Way Reads & Daily Readiness:** Optionally reads Steps, Sleep Sessions/Stages, Exercise Sessions, Resting Heart Rate, and Heart Rate Variability (`RecoveryScoreEngine`) using explicit Health Connect permissions with partial-grant recovery directly in Onboarding and Settings (`SHAME-046`).

---

## Dual-Flavor Samsung Health Integration (`:core:samsunghealth`)

Because the Samsung Health Data SDK (`com.samsung.android.sdk.health.data`) requires a restricted partner `.aar` binary not redistributable under GPL-3.0, OpenCult isolates Samsung Health behind two Gradle product flavors (`INV-47`):

1. **`sdkStub` (Default Public Open-Source Build):**
   - Compiles everywhere with zero proprietary binaries.
   - Displays `"Direct SDK Not Included (Health Connect Sync Active)"` honestly in Onboarding and Settings so users sync seamlessly to Samsung Health through Android Health Connect without stub failures.
2. **`sdkEnabled` (Partner / CI Secret Build):**
   - Activated automatically if you place `samsung-health-data-api-1.1.0.aar` in the gitignored `core/samsunghealth/libs/` folder (or pass `SAMSUNG_HEALTH_SDK_AAR_BASE64` in private CI).
   - Separates `BODY_COMPOSITION` and `HEART_RATE` writes using compact 30-character IDs (`<= 36` char XML limit), handles all 21 SDK error codes (`1000..9007`), and deduplicates 48-hour workout intervals across Health Connect and Samsung Health (`RecoverySignalMerger`).
