# Signing the Apple apps

**Status:** not run. No Mac was available, so none of these steps has been tried with this project.

You need a Mac with an Apple processor and:

- Xcode 26.4. It is the newest version Kotlin 2.4.21 is tested with; a newer one usually works but may show a warning.
- `brew install xcodegen`
- Android Studio, opened once so it installs its Android SDK. The shared code's build needs its Java and that SDK, even
  for the iPhone. Without Android Studio, install JDK 21 and set `ANDROID_HOME`.

Run `xcodegen` again after every change to `project.yml` or to the list of files. It replaces the Xcode project, so
settings changed inside Xcode are lost. Change `project.yml` or `Signing.xcconfig` instead.

All signing values live in `iosApp/Config/Signing.xcconfig`. Nothing else names a team.

**With a free account, first change `APP_ID` there**, for example to `dev.steadyon.app.free`. An ID belongs to the first Apple
team that uses it, so using the real one now could block it for a paid account later. A different ID is a different app,
so export before switching.

## Your own device, free account

1. In Xcode, open Settings > Accounts and add your Apple account. It appears as a "Personal Team".
2. Put its team ID after `DEVELOPMENT_TEAM =` in `Signing.xcconfig`. Don't commit that change.
3. In `iosApp/`, run `xcodegen`, then open `SteadyOn.xcodeproj`.
4. Connect the iPhone, turn on Developer Mode when asked, choose it as the destination and press Run.
5. On the iPhone, trust your developer certificate under Settings > General > VPN & Device Management.
6. For the watch, choose the `SteadyOnWatch` scheme and your watch, turn on Developer Mode there and press Run.

**Installs from a free account expire after 7 days.** Run the app from Xcode again to renew it. Reinstalling over the
top keeps the data; deleting the app erases the history, so export first.

### The number on the watch face

The complication reads the day count through an App Group, named `group.` plus `APP_ID`. Apple's tables list App Groups
as available to free accounts on [iOS](https://developer.apple.com/help/account/reference/supported-capabilities-ios/)
and [watchOS](https://developer.apple.com/help/account/reference/supported-capabilities-watchos/), but this hasn't been
tried. To turn it on, remove the two slashes before `WATCH_ENTITLEMENTS` in `Signing.xcconfig` and run `xcodegen`.
Without it everything else works, and the complication shows a plain icon that still opens the timer.

## Other people's devices, paid account

1. Join the Apple Developer Program and put the paid team ID in `Signing.xcconfig`.
2. Collect the device ID (UDID) of **every iPhone and every Apple Watch**. The watch has its own; registering only the
   phone leaves the watch app uninstallable. With the device connected, see Xcode > Window > Devices and Simulators.
3. Register them under Certificates, Identifiers & Profiles > Devices.
4. In Xcode, choose Product > Archive, then Distribute App > Ad Hoc. Automatic signing creates the profiles.
5. Send the exported `.ipa` privately. It can be installed from a Mac with Finder or Apple Configurator.

When someone gets a new phone or watch, register it, then archive and send the app again. Ad hoc installs stop opening
when their provisioning profile expires, so note the expiry date Xcode shows and send a new build before then.
