# How alerts behave

The phone schedules every alert. The watch only mirrors the phone's notification, so nothing is shown twice.

| Tap | Android phone | Wear OS (mirrored) | iPhone | Apple Watch (mirrored) |
| --- | --- | --- | --- | --- |
| Notification or "Start timer" | Opens the timer | Opens the timer on the **phone** | Opens the timer | Meant to open the timer on the **iPhone** |
| "All good" | Logs a check-in | Logs a check-in | Logs a check-in | Logs a check-in |
| "Not today" | No more alerts until tomorrow | Same | No more alerts until tomorrow | Same |

**Status:** the Android phone column was run on an emulator on 2026-12-29. The watch columns and iPhone have not been run.

Why the timer opens on the phone: a mirrored notification belongs to the phone app, so its button can't reliably open
the watch app. The watch's complication or tile is the direct way to the watch timer.

## Differences on iPhone

iOS shows scheduled notifications without running the app. So:

- Each date is scheduled separately, so "Not today" can leave out one day. iOS keeps 64 waiting at most, so the app sets the
  next 60: about a month with two alerts a day. They are renewed whenever the app runs. **If it isn't opened for that long, alerts stop.**
- Ignored alerts are counted when the app opens, from those still in Notification Center.

## Timing

Android alerts are inexact to avoid the exact-alarm permission. They arrive within about ten minutes of the
chosen time, or up to an hour late if the phone is in deep sleep. An alert that
came due but was not shown yet, for example while the phone was off, is still shown for up to an hour. They are rescheduled after a restart, app update, and time or time zone change.
