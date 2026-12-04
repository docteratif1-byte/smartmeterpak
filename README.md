# Smart Meter Pak — Bijli bill checker and calculator (KodaWick)

Android app (Kotlin, Jetpack Compose, Material 3, Room) that turns meter readings into an estimated
electricity bill for Pakistani homes and shops and warns before usage crosses into a costlier slab.
Offline, no login, no internet permission. English and Urdu (right-to-left).

- `core/` — pure Kotlin bill engine and the bundled NEPRA rate file `core/src/main/resources/tariff/pk-tariff.json`
  (every rate names its source and date). Tests include a real LESCO April 2026 bill reproduced to the rupee.
- `app/` — the Android app.
- `.github/workflows/ci.yml` — builds, tests, emulator screenshots; outputs go to the `smartmeterpak-builds` and `smartmeterpak-qa` branches.
- `docs/` — tariff notes, release and Play listing.

Package `com.kodawick.smartmeterpak` · contact kodawick4+smartmeterpak@gmail.com · Not affiliated with any electricity company.
