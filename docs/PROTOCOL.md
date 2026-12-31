# Phone-watch protocol, version 1

UTF-8 JSON. Kotlin and Swift implement it separately and both test against `protocol-fixtures/`.

## Rules for every message

- `v` is the protocol version (integer) and `type` names the message.
- Unknown fields are ignored. Absent optional fields and `null` mean the same thing.
- A receiver that sees a higher `v`, an unknown `type`, or an unknown event `kind` or `outcome` ignores the message
  and **does not acknowledge it**. The watch keeps the event, so an updated phone app can still accept it.
- Times are UTC epoch milliseconds. Dates are `YYYY-MM-DD`. IDs are lowercase UUIDs.
- Messages never contain notes, reasons, history or the habit's name.

## Identities

| ID | Meaning |
| --- | --- |
| `watchId` | Random, created when the watch app is first opened. A reinstalled watch app is a new watch |
| `datasetId` | Random, created with each phone database, and replaced by "Delete all my data" |
| `event.id` | Random, created with the event. The only key used for duplicate detection |

## `event` (watch to phone)

```json
{"v":1,"type":"event","watchId":"…","datasetId":"…","event":{
  "id":"…","habitId":"…","kind":"craving","occurredAtMs":1767225600000,"zone":"America/New_York",
  "source":"watch:…","schema":1}}
```

| Event field | Use |
| --- | --- |
| `kind` | `craving`, `use`, `medication`, `check_in`, `correction`, `deletion` |
| `targetId` | Required for `correction` and `deletion`; not allowed for other kinds |
| `quantity`, `strength` (1-5), `trigger`, `outcome` | Optional |
| `outcome` | `passed`, `still_here`, `used` |
| `newOccurredAtMs`, `newZone` | Only on a correction: moves the target to another time |

Events come from one habit and one dataset. The phone never sends events to the watch.

## `snapshot` (phone to watch)

```json
{"v":1,"type":"snapshot","datasetId":"…","revision":42,"configured":true,"habitId":"…","goal":"stop",
 "quitDate":"2026-01-01","useDaysBefore":1,"recentFrom":"2026-01-06","recentUseDates":["2026-01-10"],
 "cravingsPassed":9,"planPrompt":"After coffee, take a short walk.","ackedEventIds":["…"],"erasedDatasetIds":[]}
```

- `revision` increases with every change to the phone database, in the same transaction. A repeated event also
  increases it, because Android does not redeliver an unchanged data item.
- `ackedEventIds` holds the 200 most recently received IDs. If an ID drops off before the watch sees it, the watch
  resends that event and the ID returns.
- `configured: false` means onboarding is not finished. The habit fields are then absent.
- `planPrompt` is the person's own text, limited to 120 characters.
- `planTrigger` is the trigger of the same plan, so the watch can show "If …, then …".
- `vaping` is `true` for vapes and left out for cigarettes. It only changes the watch's wording.
- `triggers` holds the person's own triggers, most used first, at most 12. The watch adds the standard ones after them.
- `recentAmounts` (`date`, `amount`, `lastMs` of that day's last one) covers the last seven days. `usualPerDay` is the
  usual amount. Only for cigarettes, when cutting down or before a stop day with a schedule.
- `limits` (`from`, `perDay`) holds the schedule step that applies now and all later ones, so the watch changes step by
  itself. A step without `perDay` ends the schedule. `hours` (`wake`, `bed`, in minutes after midnight) is left out when
  the person doesn't want to see the next time.

All fields from `planTrigger` on are optional and came later. Older apps ignore them, so the version stays 1.

### Today's count and the next time

Used today is today's `recentAmounts` plus unacknowledged uses of today. From the stop day on, there is no count. The next
time is the last one plus an even share of the waking day. It is hidden once it has come, when the number is reached, after
bedtime and on the next day, so the watch never prompts anyone to smoke. Both sides are tested with
`protocol-fixtures/next_fits_cases.json`.

### Why dates instead of a finished day count

A plain number would be wrong after midnight when the phone is away. The watch calculates:

```
completed = whole days from quitDate to today, never below 0
usedDays  = useDaysBefore + count of distinct dates D, from recentUseDates and unacknowledged `use` events,
            where quitDate <= D < today
days      = max(0, completed - usedDays)
```

`useDaysBefore` counts used days from `quitDate` up to but not including `recentFrom`. `recentFrom` is seven days
before the snapshot. With no quit date, or one in the future, the watch shows the practice state instead of a number.

Cravings passed is the snapshot value plus unacknowledged cravings whose latest outcome is `passed`. Events from
another dataset are never included.

## `hello` (watch to phone)

```json
{"v":1,"type":"hello","watchId":"…"}
```

Asks for the current snapshot and says queued events may be waiting. Sent on launch. It carries no user data and
may be lost safely.

## Watch rules

1. Save the event in the outbox. Only then confirm, vibrate or send.
2. Send every outbox event on launch, after each new event, on reconnection, and after a snapshot that leaves
   events unacknowledged. After a snapshot, skip events sent in the last 30 seconds.
3. On a snapshot, in order:
   1. Remember `erasedDatasetIds`, then drop the outbox events, saved snapshot and running timer of those datasets.
   2. Ignore the rest if the snapshot's own `datasetId` was erased.
   3. Remove `ackedEventIds` from the outbox, even if the snapshot is old.
   4. Save the snapshot if the dataset differs or the revision is not lower than the saved one.
   5. Save all of this as one atomic write.
4. Starting a craving keeps the current timer if it is running or ended less than ten minutes ago. An older one lapses: its
   craving stays logged without an outcome.
5. A dataset change does not drop queued events. They are still sent with their original `datasetId`.

## Phone rules

For each event, in one database transaction:

| `datasetId` | Action | Acknowledge |
| --- | --- | --- |
| Current, or accepted through an import | Insert, ignoring a known `id` | Yes |
| Erased by "Delete all my data", or discarded by the person | Discard; the snapshot tells the watch to erase | No |
| Unknown | Store apart from history, ask the person once: add or discard. The answer also applies to later events from that dataset | Yes, since the phone now holds it |

Publish a snapshot only after the transaction commits.

## Event rules (shared by every calculation)

- The result depends only on the **set** of events, never on arrival order.
- A correction changes only the fields it contains. For each field the latest correction wins, ordered by
  `occurredAtMs`, then `id`. An empty `trigger` or `note` clears that field.
- A deletion always beats corrections. Deleting a correction undoes just that correction.
- Corrections of corrections, and deletions of deletions, have no effect.
- A correction or deletion whose target has not arrived waits harmlessly and applies when it does.
- The target must belong to the same habit.

## Transport

| | Android | Apple |
| --- | --- | --- |
| Event | Data item `/steadyon/v1/event/{watchId}/{eventId}`, deleted by the phone after saving | `transferUserInfo` |
| Snapshot | Data item `/steadyon/v1/snapshot` | `updateApplicationContext` |
| Hello and faster nudge | `MessageClient` `/steadyon/v1/hello` | `sendMessage` when reachable |

Payloads are the JSON bytes: key `json` in a data map or dictionary. The iPhone adds a `round` key that the watch ignores (D46). The Wear OS app adds `sentAt`, which the phone ignores (D49). On Android, data items may pass through
Google's servers, end-to-end encrypted, when Bluetooth is unavailable.

## Failure cases

| Case | What happens |
| --- | --- |
| Watch app reinstalled | New `watchId`; `hello` fetches the snapshot. Unsent events inside the old install are lost |
| Phone app reinstalled | New dataset. Queued events are held until the person chooses |
| Two watches | Separate outboxes, one shared acknowledgment list. IDs never collide |
| Wrong clock | Kept as recorded. The phone stores its own receipt time and flags future events |
| Duplicate or reordered delivery | No effect, by the event rules |
| Restart mid-sync | Each side resumes from its last atomic write; the watch resends |
| Wiped phone, old watch | Erased dataset: discarded and the watch erased. Unknown dataset: held |
