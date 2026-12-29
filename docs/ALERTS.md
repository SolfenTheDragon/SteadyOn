# How alerts behave

The phone schedules every alert. The watch only mirrors the phone's notification, so nothing is shown twice.

| Tap | Android phone | Wear OS (mirrored) | iPhone | Apple Watch (mirrored) |
| --- | --- | --- | --- | --- |
| Notification or "Start timer" | Opens the timer | Opens the timer on the **phone** | Opens the timer | Meant to open the timer on the **iPhone** |
| "All good" | Logs a check-in | Logs a check-in | Logs a check-in | Logs a check-in |
| "Not today" | No more alerts until tomorrow | Same | Only hides alerts while the app is open | Same as iPhone |

**Status:** expected behavior from the code. Not yet run on any device.

Why the timer opens on the phone: a mirrored notification belongs to the phone app, so its button can't reliably open
the watch app. The watch's complication or tile is the direct way to the watch timer.

## Differences on iPhone

iOS shows scheduled notifications without running the app. So:

- "Not today" can't cancel only today's remaining repeats. **Known gap, to be fixed** by scheduling single dates.
- Ignored alerts are counted when the app opens, from those still in Notification Center.

## Timing

Android alerts are inexact to avoid the exact-alarm permission. They arrive within about ten minutes of the
chosen time, or up to an hour late if the phone is in deep sleep. They are rescheduled after a restart, app update, and time or time zone change.
