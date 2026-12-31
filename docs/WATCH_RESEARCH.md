# Watch research and proposal

Looked up 2026-12-30. **Step 1 and today's count are built**, together with the numbers from the cutting-down schedule. The
rest of step 2 and step 3 are not. The text below is the proposal as it was written. It covers what a quitting app should do on a watch, what Wear OS and
Apple Watch allow, and what to add to SteadyOn.

**How far each source was read:** "page" and "full text" mean the source itself, "abstract" only that, and "summary"
only a search summary, so treat it as a lead.

## The short version

1. **The first screen is right to be short. What comes after it is too thin.** Half of watch sessions last about five
   seconds, so more buttons at the top would hurt. The timer, the moment after a craving, and the watch face can do much more.
2. **Four gaps stand out in our own app:**
   - The phone already sends the person's if-then plan to the watch, but neither watch app shows it.
   - After "It passed" the watch only buzzes. The phone gives credit, shows the total and asks what set it off.
   - For someone cutting down, the watch never shows how many they have had today.
   - Only a slip can be undone. A craving or medication logged by accident needs the phone.
3. **Build in three steps:** better help during a craving, then more at a glance, then optional extras.
4. **Nobody has shown that a watch app helps people quit.** These changes should make the app more useful. We can't claim more.

![Drawings of six proposed watch screens: status with the last seven days, status scrolled to facts, the timer with a breathing circle, the timer with the person's plan, credit and one question after a craving, and today's count when cutting down](images/watch-proposal.png)

*Drawings with made-up data, not screenshots. Apple Watch would get the same content on its rounded square.*

## What the evidence says

### How people use watches

| Finding | Source | What it means here |
| --- | --- | --- |
| Among 307 people, the median session was 5 seconds. About 518,000 of 798,000 sessions were a short look | [Visuri and others, 2017](https://zhannina.github.io/papers/chi17.pdf), full text searched. Watches from 2016 | One fact and one action at the top |
| Questions answered with one tap got more answers than sets of six questions on the same watch. Sets of questions did no better on a watch than on a phone | [Ponnada and others, 2017](https://pubmed.ncbi.nlm.nih.gov/30198012/), pilot, abstract | One question after a craving, never a form |
| One-tap answers took 5.4 seconds on average | [Ponnada and others, 2021](https://pubmed.ncbi.nlm.nih.gov/33688843/), 17 people, abstract | The same |

### Watches and quitting

| Finding | Source | What it means here |
| --- | --- | --- |
| 12 of 18 people found a quitting app that ran on a watch acceptable. 16 of 18 ran out of battery at some point, and 5 of 18 found the vibration too strong | [Stone and others, 2024](https://pmc.ncbi.nlm.nih.gov/articles/PMC11621715/), full text searched | No constant sensors. Let people soften the vibration |
| In the same study, encouraging messages were named most often as helpful. Repeated ones lost their effect | same | Show the person's own words and totals, not stock messages |
| A quitting app with a smoking-detecting watch: no difference in quitting | [Schnall and others, 2022](https://pubmed.ncbi.nlm.nih.gov/35980739/), 40 people, abstract. Too small to settle it | No claims |
| Another watch program did not significantly improve quitting | [Joyce and others, 2021](https://pubmed.ncbi.nlm.nih.gov/34591023/), three pilots of 27, 8 and 4 people, abstract | No claims |

### What helps during a craving

| Finding | Source | What it means here |
| --- | --- | --- |
| Short bouts of activity reduced cravings right away, in every study pooled | [Haasova and others, 2013](https://pubmed.ncbi.nlm.nih.gov/22861822/), 17 trials, abstract | Offer moving as well as breathing |
| Cravings stayed lower for up to 50 minutes after exercise | [Taylor and others, 2007](https://pubmed.ncbi.nlm.nih.gov/17286639/), 14 studies, abstract | The same |
| "Physical activity, even in short bursts, can help boost your energy and beat a craving" | [Smokefree.gov](https://smokefree.gov/challenges-when-quitting/cravings-triggers/how-manage-cravings), page | A source we may quote in the app |
| Ten minutes of breathing practice cut cravings in the lab. A day later there was no difference, and few had kept it up | [Shahab and others, 2013](https://pubmed.ncbi.nlm.nih.gov/22993051/), 96 people, abstract | Keep breathing, but don't let it be the only tool |
| A moving up/down guide relaxed people most. A number countdown was stressful | [Lai and others, 2025](https://pubmed.ncbi.nlm.nih.gov/40053714/), 33 people, abstract. About sleep, not cravings | A moving shape in the middle, with the time smaller. Weak evidence, but cheap to follow |
| Watch vibration brought breathing to the target pace during a driving test | [Zhou and others, 2024](https://pubmed.ncbi.nlm.nih.gov/37783049/), 60 people, abstract | Our breathing pulses are a sound idea |

### Other quitting apps

I read the App Store listings of 81 quitting and sobriety apps. 23 mention a watch app. These are the makers' own words;
no app was installed.

- **Common:** day count, money saved, a number on the watch face.
- **Less common:** breathing with vibration, and logging from the wrist.
- **Not mentioned in any watch text I read:** the person's own plan, undo, or a question about the trigger.
- Among 1,614 US reviews of eight such apps, **none mentioned a smartwatch**. Those are only the reviews Apple serves as "most
  helpful", so it doesn't prove nobody cares. It does mean this proposal rests on design guidance and your request, not on known demand.
- I found no Wear OS quitting app to compare with. The search was limited, since Google Play pages could not be read.

## What the platforms ask for

| Topic | Wear OS | Apple Watch | SteadyOn today |
| --- | --- | --- | --- |
| Time and depth | [Tasks done within seconds](https://developer.android.com/design/ui/wear/guides/get-started/design-for-wearables/principles), [two levels at most](https://developer.android.com/design/ui/wear/guides/surfaces/apps) | [Single screens, shallow, a gesture or two](https://developer.apple.com/design/human-interface-guidelines/designing-for-watchos) | Good |
| Outside the app | Watch face and tiles are the main surfaces | People use these "more than they use the app itself" | One number on the watch face, one tile |
| Watch face variety | Several types | [Support every family, and open a different place from each](https://developer.apple.com/design/human-interface-guidelines/complications) | Two types on Wear OS. No rectangular one on Apple, which is the shape the Smart Stack uses |
| Leaving a running timer | [An "ongoing activity" is **required** for timers](https://developer.android.com/training/wearables/notifications/ongoing-activity) under Google's app quality rules | A session keeps the app in front when the wrist drops. Already used | **Missing on Wear OS.** Leave the timer, and the watch face shows no sign of it |
| Crown | Scrolls | [The main way to move between pages](https://developer.apple.com/design/human-interface-guidelines/digital-crown) | Scrolls. There are no pages yet |
| Privacy | No specific rule found | [Hide health and money details when the wrist is down](https://developer.apple.com/design/human-interface-guidelines/always-on) | The watch face shows a bare number |

**New in 2026, and worth waiting for:** Google is replacing tiles with [Wear Widgets](https://android-developers.googleblog.com/2026/05/whats-new-wear-os-7.html),
but the library is still [alpha](https://developer.android.com/jetpack/androidx/releases/glance-wear), and the project avoids alpha libraries.
Google says tiles stay supported "for some time". Keep the tile.

## The proposal

"Sync" says what the phone and watch must exchange. All new fields are optional, so older versions ignore them and the
protocol stays at version 1.

### Step 1: better help during and after a craving (built 2026-12-30)

| Feature | What the person gets | Sync |
| --- | --- | --- |
| Timer pages | Breathe, Your plan, Move. Swipe or turn the crown. "Still here" opens the next page, as on the phone | Nothing new: the plan already arrives |
| Breathing circle | A shape that grows and shrinks, with the time smaller. Still if reduced motion is on | Nothing |
| Credit after a craving | "You got through it. 28 cravings passed" | Nothing |
| One question | "What set it off?" after a craving or slip: the three most used triggers, More, or Skip. It feeds History and patterns on the phone | Watch to phone: nothing new, an answer can already carry a trigger. Phone to watch: the order of the triggers |
| Undo everywhere | Undo for medication and for a craving opened by accident, as for slips | Nothing new: deletions already work |
| Find the running timer again (Wear OS) | A small icon on the watch face returns to the timer | Nothing. Needs notification permission on newer watches. Ask once, and work without it |

### Step 2: more at a glance

| Feature | What the person gets | Sync |
| --- | --- | --- |
| Today's count when cutting down (**built**, without the days under usual) | "4 today, usually 12" and days under the usual amount | New: used today, usual amount, days under usual |
| Last seven days | Seven dots. A used day is a dashed ring, never red | Nothing new: the dates already arrive |
| Money saved | The same figure as the phone | New: amount, currency, and the numbers needed to keep it right while the phone is away |
| Medication today | The time it was last logged, to avoid logging it twice. Never when to take the next one | New: that time |
| Next milestone | "Next: 21 days" | Nothing: worked out on the watch |
| More watch face and Smart Stack options | A wide version on both, and a ring toward the next milestone. Still never says what it counts | Nothing more |

### Step 3: optional extras, each needing your say

| Feature | Why it waits |
| --- | --- |
| Own reasons on the timer | Likely valuable, but the protocol promises that reasons never leave the phone. It would need a switch on the phone, off by default |
| Talk to someone | A button that opens the call screen for 1-800-QUIT-NOW. US only, and many watches can't call alone, so it may have to open on the phone |
| Softer or no vibration | A phone setting that the watch follows. Move it to step 1 if real use shows the pulses are too strong |
| Start the timer from Control Center or the Action button (Apple) | Needs watchOS 26. Our minimum is 11, so only some people would get it |
| Hands-free pinch | [Google](https://developer.android.com/design/ui/wear/guides/patterns/gestures) advises against it on screens reached by touch, which ours mostly are. [Apple's version](https://developer.apple.com/documentation/swiftui/view/handgestureshortcut(_:isenabled:)) could start a craving |
| Logging straight from the tile | Easy to do by accident. It needs its own undo |

### Left out on purpose

- **Detecting smoking from arm movement.** The study above missed about one in five and drained batteries. It would also
  mean constant tracking, and a false alarm is close to an accusation.
- **Heart rate, stress or location.** More private data, with no proof that it helps here.
- **Typing or dictating notes.** Slow on a watch, and dictation may send speech to Google or Apple.
- **Running counters, streaks, badges, and reminders that nag.** Same reasons as on the phone.
- **Charts, full history and settings.** Use the phone.

## Rules this would change

| Rule in BRIEF.md or PROTOCOL.md | Change needed |
| --- | --- |
| "Three screens at most" | Keep three places (status, timer, result). Allow pages inside the timer and one question after the result |
| "No typing, charts, settings or history" | Keep. Seven dots would be the only picture of past days |
| Snapshots include only day count, cravings passed and plan | Add the step 2 facts |
| Messages never contain reasons | Unchanged, unless you choose reasons in step 3 |

## How it would be checked

- The existing random-trip tests, extended so watch and phone must agree on today's count, days under usual and money.
- An old watch app with a new phone app, and the reverse, using the shared message examples.
- Undo, the trigger question and the plan with the phone away, then exactly one copy after reconnecting.
- Smallest round screen, largest text, screen reader labels, reduced motion.
- Apple Watch: logic tests here, screens **not compiled** until an Apple build is run.
- A real watch: can you follow the breathing without looking, and are the pulses too strong?

## Still unknown

- Whether people want this on the watch. Best tested by wearing it for a week and noting what you reach for.
- Whether someone in a craving will swipe to another page. That is why "Still here" moves on by itself.
- Battery use of a three-minute timer with the screen on. Never measured on a real watch.
