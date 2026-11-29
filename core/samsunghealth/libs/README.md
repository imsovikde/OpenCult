# Proprietary Samsung Health Data SDK Binaries (Excluded From Git)

Stage the official Samsung Health Data SDK archive (`samsung-health-data-api-1.1.0.aar` or matching `samsung-health-data-api*.aar`) in this directory to compile `:core:samsunghealth` with `src/sdkEnabled/kotlin`.

When no `.aar` is present (for public GitHub checkouts, CI pull requests, and open-source contributors), `core/samsunghealth/build.gradle.kts` compiles cleanly against `src/sdkStub/kotlin` and sets `BuildConfig.SAMSUNG_HEALTH_SDK_BUNDLED = false`.

- Binary `.aar` files here are ignored by `.gitignore` (`core/samsunghealth/libs/*.aar`) and MUST NEVER be committed (`INV-15`).
- Obtain the SDK legally from the Samsung Developer Portal (`developer.samsung.com/health/data/overview.html`).
