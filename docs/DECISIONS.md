# Decisions

Defaults that can still be changed unless marked as chosen by the user.

| ID | Decision | Why |
| --- | --- | --- |
| D1 | Kotlin 2.4.21, not 2.5.0 | Matches Compose Multiplatform 1.13.0 and Xcode 26.4, with AGP and Gradle in the published range |
| D2 | **Differs from the brief:** use the `com.android.kotlin.multiplatform.library` plugin and its `android {}` target instead of `androidTarget` | [`androidTarget` is deprecated](https://kotlinlang.org/docs/multiplatform/multiplatform-compatibility-guide.html) in favor of it |
| D3 | Room 3.0.3 rather than 2.8.5 | Room 3 is stable and focused on multiplatform. Starting there avoids a package migration later |
| D4 | libsodium for export: Argon2id key derivation and XChaCha20-Poly1305 | One audited native library on both platforms. The `cryptography-kotlin` readme lists no Argon2 |
| D5 | XcodeGen; the generated project is not committed | Can be maintained without a Mac |
| D6 | App Group code sits behind one interface | Apple lists App Groups for free accounts on [iOS](https://developer.apple.com/help/account/reference/supported-capabilities-ios/) and [watchOS](https://developer.apple.com/help/account/reference/supported-capabilities-watchos/). If it is missing, the complication shows a plain launch icon |
| D7 | A craving event is written when the timer **starts**. Its outcome is added by a `correction` event | A craving still counts if the app dies or the person walks away |
| D8 | "I smoked" writes the craving outcome and a `use` event together | Totals and craving history stay consistent |
| D9 | See "Wiped phones" below | Chosen by the user, 2026-12-29 |
| D10 | An event belongs to the local day in the time zone stored with it. "Today" uses the phone's current zone | Travel does not move past events to another day |
| D11 | The quit date's own day counts once it is over | Follows "completed local calendar days since the quit date" |
| D12 | The phone records when it received each event, separately from the event's own time. Events dated in the future are kept and flagged in History | Handles a wrong watch clock without silently changing data |
| D13 | Snapshot revisions are paired with a random dataset ID | Revisions restart after a phone reinstall; the watch must not reject the new, lower number |
| D14 | One acknowledgment list for all watches | Event IDs are globally unique, so per-watch lists add nothing |
| D15 | Android backup rules exclude cloud backup and allow device transfer where the OS version can separate them; otherwise both are off | Privacy wins when they can't be separated |
| D17 | The non-UI shared modules also have a `jvm` target, used only for tests | Runs the real SQLite driver and randomized sync tests in seconds, without an emulator |
| D18 | The snapshot carries the quit date and used days, not a finished day count | The count stays right after midnight while the phone is away. See PROTOCOL.md |
| D19 | "Current run" starts at the later of the quit date and the last use | Avoids crediting unlogged time before the quit date |
| D20 | Apple builds wait. The workflow file exists but no repository is created or pushed | Chosen by the user, 2026-12-29 |
| D21 | Import keeps this phone's habit settings and adds the file's history to them | Merging must never overwrite what is already here |
| D22 | Export passphrases need at least 10 characters | The file may be stored anywhere, so its passphrase is its only protection |
| D23 | Screens follow the drawing in the research document, with two differences: "Used medication" (not "Used gum"), and a smoke-free day count on the watch (not "Day 12") | The brief's wording covers every medication, and "Day 12" would be wrong after a slip |
| D24 | With discreet mode off, alerts say the chosen time "is often a tough time". Discreet mode stays on by default | Wording from the research document |
| D25 | After a slip, Today hides the current run until it reaches a day | People leave when a counter returns to zero. See UX_RESEARCH.md |
| D26 | Main buttons are a solid fill, not the light tint in the drawing | Google's studies found strong color, size and shape make a key action faster to spot. See UX_RESEARCH.md |
| D27 | Every screen was redesigned after the UX research, at the user's request. It replaces the layout in the drawing but keeps its wording and tabs | See "The redesign" in UX_RESEARCH.md |
| D28 | People choose cigarettes or vapes, their price and one of 40 currencies. US dollar prices start at the US average | Asked for by the user, 2026-12-29 |
| D29 | For vapes, the price is divided by the days one lasts, and a day with any vaping saves nothing | Puffs can't be counted reliably, and this never overstates savings |
| D30 | Changing currency clears the price instead of converting it | Converting needs exchange rates from the internet, and prices differ by country anyway |
| D31 | Milestones are worked out from totals in the log, never from days in a row, and shown once as a plain card | A slip can't take one away. See PSYCHOLOGY_RESEARCH.md. The brief rules out confetti and streak warnings |
| D32 | "What helped?" is saved as the craving's note. Only the ready-made answers are shown again later | Notes already export, edit and delete. Free notes may be about something private |
| D33 | The thing being saved for and its price stay on this phone and are not in exports | Settings are never exported. It takes seconds to enter again |
| D34 | With a cut-down goal, logging a cigarette no longer shows the after-a-slip message | Smoking less is the goal there, so one cigarette isn't a slip |
| D35 | Setup offers "I have a saved copy" | Restoring after setup kept the new start date instead of the saved one, because this phone's settings win (D21) |
| D36 | Restoring a copy that has alerts asks for notification permission | Otherwise they stay silent on a new phone with nothing to say why |
| D37 | Starting a craving keeps a timer that is still running, or that ended less than ten minutes ago without an answer | A double tap or a second tap on the tile must not count twice, and an old unanswered timer must not block a new craving |
| D38 | The complication shows a bare number, never what it counts. The tile, which must be swiped to, says it | Other people can see a watch face |
| D39 | The watch timer keeps the screen on instead of using a background service | Android blocks vibration from an app whose screen is off. A service would need a lasting notification and more permissions. On Apple Watch, a mindfulness session is meant to keep the taps going |
| D40 | The watch's result screen also offers "Stop timer" | For a timer opened by accident. The craving stays logged without an answer, as on the phone |
| D41 | The database waits for the disk after every save (journal mode TRUNCATE instead of Room's default) | With the default, cutting the power lost the newest entry both times it was tried. For a watch entry that is permanent, because the watch deletes its copy once the phone confirms. With the change, all three tries kept it |
| D42 | When text is very large for the screen, only "Craving right now" stays fixed on Today. "I slipped" and "Used medication" move into the page | Otherwise fixed buttons cover the whole page and the days can't be read |
| D43 | Nothing is copied off the watch by backup or transfer | The phone sends a new watch everything it shows |
| D44 | The watch app and iPhone database wait for the drive itself (`F_FULLFSYNC`, `PRAGMA fullfsync`) | On Apple systems the usual wait ends while data is still in the drive's memory. Completes D41 |
| D45 | All bundle IDs and the App Group are built from `APP_ID` in `Signing.xcconfig` | An ID belongs to the first Apple team that registers it. A free account could otherwise block it for a later paid one |
| D46 | The snapshot sent to an Apple Watch carries a changing `round` value | The system is reported to skip a repeated identical context, which would leave a reinstalled watch app empty |
| D47 | A typed plan that only says what not to do, such as "not smoke", gets a suggestion to name an action. It can still be saved | Such plans strengthened strong habits in experiments. See GENERALIZING_RESEARCH.md. The check is a guess and knows only English, so it must never block |
| D48 | The Plan page suggests starting with one plan. Adding more stays possible, with a quieter wording | One plan changed snacking and several at once did not. Not shown for smoking, so nothing is limited |
| D49 | Each time the Wear OS app resends an entry, the copy carries a new `sentAt` time | Android ignores an identical item, so an entry it had lost on the way stayed on the watch for good. Found on the emulators, probably after a power cut |
| D50 | **Approved by the user:** the brief's "three screens at most" on the watch now allows pages inside the timer and one question after a craving or slip | The watch was too thin once a craving began. The first screen stays as short as before. See WATCH_RESEARCH.md |
| D51 | Timer pages move up and down, not sideways | Swiping sideways closes a Wear OS app, and the crown can turn vertical pages on both watches |
| D52 | "Still here" opens the next page by itself | Nobody knows whether people will swipe during a craving, and what they tried didn't help enough |
| D53 | A plan too long for one watch page shows only what to do, without the "If …" part | It didn't fit on the smallest watch with the largest text. In a craving, what to do matters most |
| D54 | An undo button appears below the button just tapped, never in its place, for 15 seconds | A double tap would undo at once |
| D55 | On Wear OS a running timer shows a small icon on the watch face after leaving the app. It only says "Timer". Newer watches need permission, offered once at the bottom of the first screen, never during a craving | Google requires this for timers, and without it the timer was hard to find again. Others can see a watch face. Everything else works without it |
| D56 | With daily numbers, the watch shows "7", "of 12 today" and when the next one fits. Never what is "left", no alert, and nothing on the watch face or tile. After logging it says only what was logged | "Left" sounds like something to use up. Follows CUTTING_DOWN_RESEARCH.md |
| D57 | The phone sends all later steps of the schedule, not only today's number | The watch must change step at midnight, and stop counting on the stop day, also when the phone is away |
| D16 | English (US) text only in version 1, all in resource files | Can be translated later |
| D60 | A schedule is dated daily numbers. "Cut down, then stop" is the goal stop with a later stop day, not a third goal | The watch, old copies and all day counts keep working, and past days keep the number they were lived by |
| D61 | Four weeks is suggested, and 2 or 6 weeks, a date and every number can be changed. It starts the next day | The user chose this. Part of today may not be logged |
| D62 | Today shows when the next one fits, and it can be turned off. There is never an alert, and the app says "7 of 12", never "5 left" | The user does not want to remind anyone to smoke |
| D63 | A day measured against a number counts only if something was logged or the person confirms smoking nothing. This now also applies to "days under usual" | A forgotten day must not look like an achievement |
| D64 | With a schedule, "I smoked" logs at once with Undo instead of opening the slip page. Messages appear above the buttons | It is tapped many times a day. The message used to cover the button |
| D65 | Vapes have no daily numbers | Puffs can't be counted reliably |
| D66 | Smoke-free times are chosen by the person and none is set at first. Each can end 30 minutes later every week, for 12 weeks. This is the way to cut down vaping | Few people manage strict times, so they stay optional. Vapes have no daily number |
| D67 | The next time never falls inside a smoke-free time. With such times set, the watch shows only the count | The watch doesn't know them and could contradict the phone |
| D68 | A saved copy includes the waking hours and smoke-free times | They take effort to set up. Other settings still stay on the phone |
| D73 | Free times can follow waking up or bedtime, and move when those hours change. Before bed they grow by starting earlier. Minutes a week and number of weeks can be chosen (replaces the fixed 30 and 12 in D66) | The user's choice, 2026-12-30. More time after bedtime would change nothing |
| D74 | People who vape can set a wait after each time they vape. Today shows when it ends, and nothing sounds or vibrates. "I vaped" then logs at once with Undo. Off at first | An alarm would be a prompt to vape, which the user ruled out (D62). No trial of timed puffs was found |
| D70 | History starts with the cravings the person got through, then when cravings come and one plan to make. The chart is behind "See the details" | A tally of hard moments can only grow and offers no next step. Follows STATS_RESEARCH.md. The order is our own judgment |
| D71 | A time of day or trigger is named only with at least 5 cravings and at least 1.5 times the next one | A lead of one craving may be chance. The numbers are our own choice |
| D75 | When stopping at once, a stop day one week away is suggested. "Today" comes first and "Not sure yet" last. Cutting down without numbers starts today. After "Not sure yet", Today asks once after a week | Someone who tapped through setup had no day at all, and a practice period without an end. Reasons: EFFECTIVENESS_RESEARCH.md |
| D76 | The last setup question offers one check-in a day at 8 PM, with "Yes" and "No thanks". Permission is asked only after "Yes". After five weeks the app asks whether to go on daily, weekly or not at all | The brief allows no alerts unless the person wants them. An evening message was opened most in a trial |
| D77 | Tapping a check-in opens the app, not the timer. "Start timer" still starts one | Starting the timer logs a craving, which would be wrong on most evenings |
| D78 | Cards come daily from 7 days before the stop day to 14 after, then further apart until day 56. Today shows only the newest one, and never together with a question | Programs that help every day around the stop day did best. A pile of missed cards would feel like homework |
| D79 | Getting ready never says what is missing, and disappears on the stop day | No guilt |
| D80 | The medicine reminder is an ordinary alert with the fixed ID "medicine" | No database change, and copies and older versions keep working. "Not today" on a check-in doesn't silence it |
| D81 | Gum and lozenges are mentioned during a craving only to people who said they use them. Never a dose or a number | Fast-acting forms can help with a craving, but the app gives no dose advice |
| D82 | The day after a slip, Today offers the plan for that moment once. Slips on several days in a row show it only once, and going over a daily number never does | Support that ends with the slip page ends too early, but a daily reminder of it would hurt |
| D83 | For vapes, "Cut down, then stop" means free times or a wait that grow until a stop day. Choosing to stop at once removes them. Changes D65 only in that vapes now have this choice | They had no stop day to work toward. There is little research on it, and the app says so |
| D84 | Triggers in the person's own words are at most 40 characters and contain no comma. On the watch, "Cigarettes nearby" and "A vape nearby" are both "One nearby" | The watch leaves out longer ones, and a comma separates stored triggers. One short text fits the smallest watch |
| D85 | Two colors, one typeface (Figtree, packed into the app) and one drawn landscape on the phone. The landscape is decoration: it never grows or changes with progress. Every text color keeps at least 4.5 to 1 on every background, checked by a test | See "A prettier look" in UX_RESEARCH.md. A picture that grows would fade or stall after a slip. A packed font needs no internet |
| D86 | Lesser buttons are a light tint without a border. Icons always stand beside words, and go away when large text needs the room | The solid main button stays the first thing seen (D26). Google found that leaving out labels hurt usability |
| D72 | The chart is one color, 24 bars in a row, with its counts in text below. No red or green, no comparison with other weeks | Color that grades days made people harder on themselves, and straight bars are read best |

## Wiped phones (D9)

Each phone database gets a random dataset ID, which every watch event carries.

- **After "Delete all my data":** queued events from the erased dataset must not bring data back. The phone keeps
  only the erased random ID, which says nothing about the person, so it can refuse them and tell a watch that was
  offline to erase its copy.
- **After a reinstall or new phone:** the ID is unknown. The phone shows the number of unsent logs and asks once
  whether to add or discard them. Importing an export marks its ID as accepted, so matching logs are then added without asking.

## How Apple code is checked without a Mac

| Part | Check on Windows |
| --- | --- |
| Shared Kotlin, including the iPhone's WatchConnectivity link and database setup | Compiled for iPhone and the iOS simulator, but not linked or run |
| `iosApp/WatchCore` (watch protocol, queue, day count) | Compiled and tested with Swift 6.2 on Linux: `docker run --rm -v "<repo>/iosApp/WatchCore:/src:ro" -v "<repo>/protocol-fixtures:/fixtures:ro" -e FIXTURES=/fixtures swift:6.2-noble bash -c 'cp -r /src /work && cd /work && swift test'` |
| Swift screens, watch link and complication | Type-checked with Swift 6.3 in strict mode against hand-written stand-ins for Apple's modules. This finds typing mistakes, wrong names in our own code and unsafe threading. It can't find a stand-in that differs from Apple's real one. **Not compiled with Apple's SDK** |
| Xcode project | Read against XcodeGen 2.49.1's source and Apple's list of build settings. **Never generated or built** |

For this reason the iPhone's watch link is written in Kotlin, and logic in the uncompiled Swift files is kept minimal.
