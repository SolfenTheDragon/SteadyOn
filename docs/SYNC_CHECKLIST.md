# Manual sync checklist

For a paired phone and watch with both apps installed. Counts must match on both devices after each step, and each
tap must add exactly one. Write "not run" for anything you skip.

| # | Do this | Expect |
| --- | --- | --- |
| 1 | On the phone, tap "Use sample settings" | The watch stops asking for setup and shows 5 days |
| 2 | Tap "Log passed craving" on the watch once | Watch count rises at once; the phone follows within seconds; "Waiting to sync" goes away |
| 3 | Tap "Log a passed craving" on the phone once | The watch count rises by one |
| 4 | Turn off Bluetooth **and Wi-Fi** on the phone. Tap three times on the watch | Watch count rises by three and shows "Waiting to sync" |
| 5 | Turn them back on without opening either app | Phone count rises by exactly three |
| 6 | Repeat step 4, then restart the watch before reconnecting | The three taps are still there and arrive once |
| 7 | Repeat step 4, then restart the phone, unlock it and reconnect | They arrive once, without opening the phone app |
| 8 | Tap once on the watch, then close the watch app at once by swiping | It still arrives once |
| 9 | Swipe the phone app away from recents, then tap on the watch | It still arrives once |
| 10 | Tap five times quickly on the watch | Both counts rise by exactly five |

Bluetooth off alone isn't enough for step 4: Android may carry the data over Wi-Fi or the internet, end-to-end
encrypted. Also, **Force stop** in Android settings blocks an app from receiving anything until it is opened again.
This is an Android rule; the watch keeps its events until then.
