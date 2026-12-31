# Installing the Android and Wear OS apps

**Status:** steps 1 and 2, and the install commands, were run on 2026-12-29 with a throwaway key on emulators,
including an update that kept the history. The menu steps on a real phone and watch, and Wi-Fi pairing, have not been run.

> **Two rules that protect people's history**
> - A build signed with a **different key can't update** the installed app.
> - **Uninstalling deletes the history.** Export from Settings first.

**Most people need only the files from the [Releases page](https://github.com/SolfenTheDragon/SteadyOn/releases).** On the phone, download
`SteadyOn-phone.apk`, open it, and allow your browser to install apps when Android asks. This was **not tried on a real phone** yet. The watch needs
a computer: do step 4 with the `SteadyOn-watch.apk` you downloaded. Steps 1 and 2 are only for building the apps yourself.

For the steps below you need Android Studio, and about 5 GB free on the disk to build. Open PowerShell in the project folder and run this
first in each new window, so the commands are found:

```powershell
$env:JAVA_HOME = "$env:ProgramFiles\Android\Android Studio\jbr"
$env:Path += ";$env:LOCALAPPDATA\Android\Sdk\platform-tools"
```

## 1. Create the key, once

```powershell
powershell -ExecutionPolicy Bypass -File scripts\create-keystore.ps1
```

It asks for a new password twice: at least 12 letters, digits, dots, underscores or hyphens. If a key already exists,
it stops and changes nothing. Choose the password yourself and never paste it into a chat. Then back up **both** of these in two places, such as a
password manager and an offline drive:

- `%USERPROFILE%\SteadyOn-keys\steadyon-release.jks`
- the password, also saved in `keystore.properties` (ignored by Git)

## 2. Build both apps

```powershell
.\gradlew.bat :androidApp:assembleRelease :wearApp:assembleRelease "-Psteadyon.versionName=0.1.2" "-Psteadyon.versionCode=100299"
```

- Phone: `androidApp\build\outputs\apk\release\androidApp-release.apk`
- Watch: `wearApp\build\outputs\apk\release\wearApp-release.apk`

If a name ends in `-unsigned.apk`, the key was not found.

The code must be higher than that of the installed app. `python scripts/release.py plan` prints the next version and its code.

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

## 5. If installing fails

| Message contains | Meaning |
| --- | --- |
| `UPDATE_INCOMPATIBLE` | The installed app has a different key, often a debug build. Nothing was changed. Save a copy in the app before uninstalling it |
| `VERSION_DOWNGRADE` | The installed app is newer. Build again with a higher version code. Nothing was changed |
| `more than one device` | Add `-s` and the ID from `adb devices` |

## 6. Check

To see check-in alerts on the watch, the watch's own phone app (such as Pixel Watch) needs notification access. If alerts
show only on the phone, turn it on in the phone's Settings under Notifications > Device & app notifications.

Follow [SYNC_CHECKLIST.md](SYNC_CHECKLIST.md). If the devices don't connect, the two apps were probably signed with
different keys, for example one debug and one release build.
