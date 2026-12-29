# SteadyOn plan

Status: in progress.
Inspected and versions checked on 2026-12-29.

## This machine

| Item | Found |
| --- | --- |
| OS | Windows 11 Pro. No Xcode, so no Apple code can be compiled here |
| CPU / RAM / free disk | i7-9700T, 8 cores / 32 GB / about 39 GiB |
| JDK | OpenJDK 21.0.6 bundled with Android Studio; not on PATH, `JAVA_HOME` unset |
| Android Studio | 2025.1.2 |
| Android SDK | Platforms 34-36, build-tools 34-36, platform-tools 36.0.0, emulator 36.1.9 |
| Emulators | One phone (API 36, with Play Store). No Wear OS image at the start; one was added later |
| Acceleration | WHPX installed and usable |
| Git / GitHub CLI | Installed; `gh` is signed in. This folder is not yet a repository |

Command-line builds will use Android Studio's JDK. This Studio release predates AGP 9.3, so opening the
project in the IDE will probably need a Studio update. Command-line builds don't.

## Versions

Deliberately one step behind the newest: Kotlin 2.5.0 is a fresh major-feature release, while Compose
Multiplatform 1.13.0 was built with Kotlin 2.4.20. The set below is inside JetBrains' published ranges.
Versions exist and their published requirements agree; **no build has been run yet**.

| Part | Version | Confirmed at |
| --- | --- | --- |
| Kotlin | 2.4.21 | [KMP compatibility guide](https://kotlinlang.org/docs/multiplatform/multiplatform-compatibility-guide.html): Gradle 7.6.3-9.7.0, AGP 8.5.2-9.3.1, Xcode 26.4 |
| Gradle | 9.7.0 | Same guide; AGP 9.3 needs at least 9.5.0 |
| Android Gradle plugin | 9.3.1 | [AGP 9.3 notes](https://developer.android.com/build/releases/agp-9-3-0-release-notes): up to API 37 |
| compileSdk / targetSdk | 37.1 / 36 | Compose Multiplatform 1.13.0 refuses to build against 37.0 |
| Compose Multiplatform | 1.13.0 | [Compatibility](https://kotlinlang.org/docs/multiplatform/compose-compatibility-and-versioning.html), [release](https://github.com/JetBrains/compose-multiplatform/releases/tag/v1.13.0): needs Kotlin 2.4.0+ on iOS |
| Material 3 / Navigation / Lifecycle (multiplatform) | 1.13.0 / 2.10.0 / 2.11.0 | Same release notes |
| KSP | 2.3.16 | [KSP readme](https://github.com/google/ksp), versioned separately from Kotlin |
| Room | 3.0.3 | [Room 3 releases](https://developer.android.com/jetpack/androidx/releases/room3) |
| SQLite bundled driver | 2.7.1 | [Google Maven](https://maven.google.com/web/index.html#androidx.sqlite:sqlite-bundled) |
| Wear Compose (Material 3, foundation) | 1.7.2 | [Google Maven](https://maven.google.com/web/index.html#androidx.wear.compose:compose-material3) |
| Tiles / ProtoLayout Material 3 | 1.6.2 / 1.4.2 | [Google Maven](https://maven.google.com/web/index.html#androidx.wear.tiles:tiles) |
| Complications data source | 1.3.0 | [Google Maven](https://maven.google.com/web/index.html#androidx.wear.watchface:watchface-complications-data-source-ktx) |
| play-services-wearable | 20.0.1 | [Google Maven](https://maven.google.com/web/index.html#com.google.android.gms:play-services-wearable) |
| activity-compose / core-ktx | 1.13.1 / 1.20.0 | [Google Maven](https://maven.google.com/web/index.html#androidx.core:core-ktx) |
| coroutines / serialization / datetime | 1.11.0 / 1.13.0 / 0.9.1 | [Maven Central](https://repo1.maven.org/maven2/org/jetbrains/kotlinx/) |
| libsodium bindings | 0.9.6 | [Releases](https://github.com/ionspin/kotlin-multiplatform-libsodium/releases) |
| Kotest property / Turbine / Robolectric | 6.3.0 / 1.2.1 / 4.18.1 | [Maven Central](https://repo1.maven.org/maven2/io/kotest/kotest-property/) |
| XcodeGen | 2.49.1 | [Releases](https://github.com/yonaskolb/XcodeGen/releases) |
| CI image / Xcode | `macos-26` / 26.4.1 | [Image contents](https://github.com/actions/runner-images/blob/main/images/macos/macos-26-arm64-Readme.md) |

### Minimum OS versions

| App | Minimum | Check |
| --- | --- | --- |
| Android phone | API 26 | Highest minimum among the phone libraries inspected is API 24 |
| Wear OS | API 30 | Highest minimum among the watch libraries inspected is API 26 |
| iPhone / Apple Watch | iOS 18 / watchOS 11 | Two majors behind 27 (18, 26, 27). Compose needs iOS 14 |

## Architecture

```
androidApp ─┐                         ┌─ shared/ui ── shared/data ─┐
            ├─ uses ──────────────────┤                            ├─ shared/domain
iosApp ─────┘  (iPhone: one framework)└─ shared/protocol ──────────┘
wearApp ─────── shared/domain + shared/protocol (no Room)
Apple Watch ─── Swift, tied to Kotlin only by docs/PROTOCOL.md and protocol-fixtures/
```

- `shared/domain` takes a clock and time zone as inputs, so every date rule is testable.
- Totals are a pure function of the event set. This is what makes reordering and duplicates harmless.
- One `WatchLink` interface has Data Layer, WatchConnectivity and fake implementations.
- The watch outbox is a small file-backed store, written before the haptic. No database on the watch.

## Milestones and how each is verified

| Milestone | Verified here | Needs you or CI |
| --- | --- | --- |
| 0 Foundation | Phone and Wear builds launched on emulators | Apple builds: CI |
| 1 Engine and sync | Domain, database, fixture and randomized sync tests; one tap across the emulator pair | Bluetooth, restart and closed-app checklist; Swift fixture tests: CI |
| 2 Phone app | UI tests, timed first run, update over the Milestone 1 build | Real phone; iPhone UI: CI |
| 3 Watch apps | Wear flows offline, then syncing | Haptics on a real watch; Apple Watch: CI |
| 4 Hardening | Migrations, 200% text, small screens, release APKs | You create the keystore and follow the install guides |

## Main risks

1. **Emulator pairing.** It needs the Wear OS companion app on the phone emulator, which may require you to
   sign in to a Google account by hand. If pairing fails, a real phone and watch are needed to finish Milestone 1.
2. **Apple code is written blind** until CI runs. Expect several rounds of fixes on the first runs.
3. **WatchConnectivity in simulators** is not a substitute for real devices; real delivery stays "not run".
4. **Notification actions tapped on a watch** differ by platform. Tested early in Milestone 2.
5. **Aggressive battery management** on some phones can delay inexact alerts. It will be documented.

## CI cost

Standard macOS runners cost [$0.062 a minute](https://docs.github.com/en/billing/reference/actions-runner-pricing)
in private repositories. GitHub Free [includes $12 a month](https://docs.github.com/en/billing/concepts/product-billing/github-actions),
about 193 macOS minutes; Pro includes $18, about 290. That allowance is shared with your other private repositories.
Public repositories are free. The workflow will be started by hand only (`workflow_dispatch`).

## Answers (2026-12-29)

1. Install SDK parts, accept licenses and create emulators: yes. Build-tools 37 turned out not to be needed.
2. Apple builds: not yet. Check the logic as far as possible without compiling.
3. Devices: not given. The proposed minimum versions stand.
4. Unsent watch logs: as recommended in DECISIONS D9.
