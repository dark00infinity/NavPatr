# NavPatr (Android)

NavPatr is a local, civic social app for India that works over a Bluetooth mesh, with no internet needed to share posts between nearby phones. This repository holds the Android code only.

**Status: early development, not ready to release.** There are no accounts, no server, no location and no working SOS yet.

## What works today

| Feature | What it does |
|---|---|
| Drops | Short posts that fade; Keep extends their life |
| Patr Drop | Five people add a stamp and a line, the poster unlocks and can be shared as an image |
| Plan | A meet-up with limited spots; the host's phone confirms who is in |
| This or that | A two-choice vote |
| Reactions | One of four on any drop |
| Report and block | Hides an item or a person on your phone; reports stay on the phone |

## Build flavors

| Flavor | Purpose | Application ID |
|---|---|---|
| `dev` | Invented sample data, sends nothing | `com.navpatr.app.dev` |
| `peer` | Shares posts between nearby phones over Bluetooth, for invited adult testers | `com.navpatr.app.peer` |
| `prod` | No sample data, cannot post until sign-in exists | `com.navpatr.app` |

The `peer` build has no age check and no verified identity. Posts are readable by any nearby radio. **Never publish it.**

Build types: `release` uses R8 and resource shrinking and is unsigned. `benchmark` is the same, signed with the debug key for local installs.

## Build and run

Needs JDK 21 and the Android SDK (platform 37). Put the SDK path in `local.properties`:

```properties
sdk.dir=C\:\\path\\to\\Android\\Sdk
```

Install the sample build on a phone or emulator:

```powershell
.\gradlew.bat :app:installDevDebug
```

Build the tester app:

```powershell
.\gradlew.bat :app:assemblePeerBenchmark
```

Run all checks (tests, lint, formatting, licence gate, static analysis):

```powershell
.\gradlew.bat build :app:bundleProdRelease spotlessCheck licensee detekt
```

Fix formatting:

```powershell
.\gradlew.bat spotlessApply
```

On-device key tests need a phone or emulator, `ANDROID_HOME` set and a POSIX shell:

```powershell
.\gradlew.bat :core:crypto:assembleAndroidDeviceTest
```

```powershell
sh tools/check-keys-survive.sh
```

## Layout

| Path | Holds |
|---|---|
| `app` | Screens and navigation. `src/dev` has sample data, `src/peer` the real mesh, `src/prod` none |
| `core/designsystem` | Theme and the life-ring avatar |
| `core/common` | Byte reading and writing, area packing |
| `core/codec` | Envelope, advert, certificate, payload and chunk formats, with golden test vectors |
| `core/model` | Drop rules, moderation and the repository port; shared Kotlin with tests |
| `core/crypto` | Envelope signing, Android Keystore keys, AES-GCM, HKDF, report encryption |
| `core/protocol` | What is accepted, kept and passed on; the inventory set |
| `core/data` | The mesh node: signing, counting rules, saved state |
| `mesh/ble` | Bluetooth advert, scan and exchange |
| `build-logic` | Gradle convention plugins |
| `tools` | 16 KB page-size check, key test script and the licence gate fixture |

## Stack

Kotlin, Jetpack Compose, Navigation 3, kotlinx-serialization (CBOR), Tink. Minimum Android 8 (API 26), target API 37. Android 15+ 16 KB page size is checked by `tools/check-16kb.sh`.

## Dependencies

Versions are pinned in `gradle/libs.versions.toml`, locked in `*.lockfile` and verified against `gradle/verification-metadata.xml`. After changing a version:

```powershell
.\gradlew.bat build :app:bundleProdRelease spotlessCheck licensee detekt --write-locks --write-verification-metadata sha256
```

Only licences on the allow list in the build are accepted; a GPL, AGPL or LGPL dependency fails the `licensee` check.

## Not done yet

Accounts and server, age and SIM checks, database and ledger, background sharing, SOS, private messages, location, moderation back end.
