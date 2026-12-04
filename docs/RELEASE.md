# Smart Meter Pak — build, signing and release

## Build outputs (branch `smartmeterpak-builds`, made by `.github/workflows/ci.yml` on every push to `main`)
| File | What it is |
|---|---|
| `SmartMeterPak-test.apk` | Release-optimised build signed on CI with a throwaway debug key, then re-signed with the private test key (kept outside this repo) before it is shared; package `com.kodawick.smartmeterpak.test`; installs beside the Play app for phone testing |
| `SmartMeterPak-release-unsigned.aab` | Bundle to sign with the upload key |
| `reports/permissions.txt` | Permissions of the release build (internet for the official bill page, notifications, restart) |

Emulator test results and English/Urdu screenshots go to branch `smartmeterpak-qa`.

## Signing (done off GitHub so the key never leaves your hands)
Upload key: `smartmeterpak-upload.jks`, alias `smartmeterpak`, CN=KodaWick, O=KodaWick, C=PK (RSA 4096).
SHA-256: `AE:3F:4F:93:66:E3:2B:A2:E8:59:1D:D7:8A:60:26:E0:8E:E2:D5:D5:7A:A7:EB:E4:59:74:10:06:36:D0:63:D4`

The old WattOgram key is no longer used (that app was never published).

```bash
jarsigner -keystore smartmeterpak-upload.jks -sigalg SHA256withRSA -digestalg SHA-256 \
  -signedjar SmartMeterPak-1.0.0-release.aab SmartMeterPak-release-unsigned.aab smartmeterpak
jarsigner -verify SmartMeterPak-1.0.0-release.aab
```
Keep the .jks and its password safe: every future update must be signed with the same key. Enrol in Play App Signing when creating the app (default).

## Updating rates
1. Edit `core/src/main/resources/tariff/pk-tariff.json` (rate, `source`, and the source's `date`); bump `tariffVersion` and `checkedOn`.
2. Bump `versionCode`/`versionName` in `app/build.gradle.kts`.
3. Push; CI re-runs the engine tests (including the real LESCO bill) before building.

## Online bill check
- `PitcBill.kt` (core) parses the official PITC bill page; `OnlineBillScreens.kt` drives the page in a WebView and collects its labelled parts with a small script.
- If PITC changes its page layout, the text fallback still finds most fields; the review dialog lets the user fix anything before saving.
- PITC may refuse visitors from outside Pakistan, so the live site is tested on a phone in Pakistan; CI tests the reader on a copy of the page layout.
