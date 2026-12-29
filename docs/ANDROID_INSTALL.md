# Installing the Android and Wear OS apps

**Status:** draft. Unsigned release builds work. The key script, signed builds and these install steps have not been
run yet; that is part of Milestone 4.

> **Two rules that protect people's history**
> - A build signed with a **different key can't update** the installed app.
> - **Uninstalling deletes the history.** Export from Settings first.

`adb` is in `%LOCALAPPDATA%\Android\Sdk\platform-tools`. Run commands from the project folder in PowerShell.

## 1. Create the key, once

```powershell
powershell -ExecutionPolicy Bypass -File scripts\create-keystore.ps1
```

Choose the password yourself and never paste it into a chat. Then back up **both** of these in two places, such as a
password manager and an offline drive:

- `%USERPROFILE%\SteadyOn-keys\steadyon-release.jks`
- the password, also saved in `keystore.properties` (ignored by Git)

## 2. Build both apps

```powershell
$env:JAVA_HOME = "$env:ProgramFiles\Android\Android Studio\jbr"
.\gradlew.bat :androidApp:assembleRelease :wearApp:assembleRelease
```

- Phone: `androidApp\build\outputs\apk\release\androidApp-release.apk`
- Watch: `wearApp\build\outputs\apk\release\wearApp-release.apk`

If a name ends in `-unsigned.apk`, the key was not found. Before sending an update, raise `versionCode` in both
`build.gradle.kts` files.

## 3. Phone

1. Settings > About phone: tap **Build number** seven times.
2. Settings > System > Developer options: turn on **USB debugging**. Connect the cable and accept the prompt.
3. Install or update, keeping the data:

```powershell
adb devices
adb -s PHONE_ID install -r androidApp\build\outputs\apk\release\androidApp-release.apk
```

## 4. Watch, over Wi-Fi

Pair the watch with the phone normally first. Put the computer and watch on the same Wi-Fi network.

1. On the watch, Settings > About > Versions: tap **Build number** seven times.
2. Settings > Developer options: turn on **ADB debugging** and **Wireless debugging**.
3. Under Wireless debugging, choose **Pair new device**. Use the address and code shown:

```powershell
adb pair WATCH_IP:PAIRING_PORT
```

4. Go back one screen. The connection port there is different from the pairing port:

```powershell
adb connect WATCH_IP:PORT
adb -s WATCH_IP:PORT install -r wearApp\build\outputs\apk\release\wearApp-release.apk
```

5. Turn Wireless debugging off again; it drains the battery. Menu names vary slightly by brand.

## 5. Check

To see check-in alerts on the watch, the watch's own phone app (such as Pixel Watch) needs notification access. If alerts
show only on the phone, turn it on in the phone's Settings under Notifications > Device & app notifications.

Follow [SYNC_CHECKLIST.md](SYNC_CHECKLIST.md). If the devices don't connect, the two apps were probably signed with
different keys, for example one debug and one release build.
