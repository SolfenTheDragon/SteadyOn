# SteadyOn

A private app to help you stop or cut down on smoking or vaping. It helps you get through cravings, shows what you have
already done, and never sets your totals back to zero after a slip.

- **Private.** No account, ads or tracking. Your history stays on your phone.
- **Works offline,** on the phone and on the watch.
- **Kind.** No guilt, no streaks to lose.
- **At your own pace.** Stop all at once, cut down step by step and then stop, or just cut down.

<p>
  <img src="docs/images/today.png" width="230" alt="The Today page: 20 smoke-free days out of 21 above a drawing of hills and a morning sun, a card for day 21, and a large Craving right now button">
  <img src="docs/images/craving.png" width="230" alt="The craving timer with a breathing guide, and the buttons It passed, Still here and I smoked">
  <img src="docs/images/watch-today.png" width="190" alt="The watch app: 20 smoke-free days, with the buttons Craving and Slipped">
</p>

*Android phone and Wear OS watch, with made-up example data.*

The phone app follows your phone's light or dark setting:

<p>
  <img src="docs/images/today-dark.png" width="230" alt="Today in dark mode: 20 smoke-free days out of 21, above hills at night with a moon and stars">
  <img src="docs/images/craving-dark.png" width="230" alt="The craving timer in dark mode, with the breathing circle and the button It passed">
</p>

SteadyOn offers support and tracking. It is not medical treatment.

> **If you need help urgently (US):** call 911 in an emergency, or 988 for crisis support. For free help with quitting,
> call 1-800-QUIT-NOW. Outside the US, use your local emergency number.

## Which devices it works on

| Device | Needs | State |
| --- | --- | --- |
| Android phone | Android 8 or later | Works. Tested on emulators, not yet on real phones |
| Wear OS watch | Wear OS 3 or later, with the phone app | Works. Tested on emulators, not yet on real watches |
| iPhone | iOS 18 or later | Not ready to use yet |
| Apple Watch | watchOS 11 or later, with the iPhone app | Not ready to use yet |

The watch is optional. The app is in English.

## Getting the app

SteadyOn isn't in any app store. For Android and Wear OS, get the files from the
[Releases page](https://github.com/SolfenTheDragon/SteadyOn/releases) and follow the [steps to install them](docs/ANDROID_INSTALL.md). The watch app
needs a computer. For iPhone and Apple Watch there is no download, only [steps to build it yourself](docs/APPLE_SIGNING.md).

**Don't uninstall the app to update it.** Uninstalling deletes your history. A new version installs over the old one.

## Setting it up

Setup asks a few short questions. You can skip all but the first, and change anything later in Settings.

1. **What you use** (cigarettes or vapes), and how you want to go about it: stop all at once, cut down and then stop, or just cut
   down.
2. **How much you usually use and what it costs,** to work out the money you save. You can choose your currency.
3. **When cravings usually come,** such as with coffee or after a meal. You can also decide right there what you will do instead.
4. **One reason** you want this. You will see it during a craving.
5. **Your stop day or schedule.** To stop all at once, one week from today is suggested. Today, another day or "Not sure yet" work
   too. To cut down, SteadyOn suggests a schedule (see below).
6. **Whether you want one check-in a day,** at 8 PM. Say "No thanks" and there are no alerts at all.

Until your stop day or start date you are in a **practice period**. You just log what happens, which shows you what sets cravings off.

Moving from another phone? Tap **I have a saved copy** on the first screen.

## Using it

### When a craving comes

Tap **Craving right now**. A 3-minute timer starts at once, with no questions first. While it runs you can:

- **Breathe** along with the circle
- **Notice it:** one of four short exercises, such as picturing the craving as a wave
- Look at your own **Reasons** and **Plan**, once you have added them

Then tap **It passed**, **Still here** for another round with something different to try, or **I smoked**. You can note what
set it off and what helped, or skip that. Next time the timer opens on what helped you most. It keeps going if you leave the app.

### Around your stop day

- **Day by day:** from a week before your stop day, Today shows one short card a day, such as what withdrawal feels like or what to do when
  someone offers you one. After two weeks they come less often, and after eight weeks they end. Earlier cards are under **Plan > Day by day**.
- **Getting ready:** a short list for the two weeks before, such as throwing things away and telling someone. All of it is optional.

<p>
  <img src="docs/images/day-by-day.png" width="230" alt="Today five days before the stop day, with a card that suggests asking about medicine">
  <img src="docs/images/getting-ready.png" width="230" alt="Getting ready: a list to tick, such as throwing away cigarettes, letting someone know and asking about medicine">
</p>

### If you are cutting down

SteadyOn suggests a smaller number for each week. Four weeks is suggested, and you can choose 2 or 6 weeks or any date. If you
don't know how much you smoke, log for three full days and the app suggests a schedule from that.

Today shows how many you smoked, such as "7 of 12", and when the next one fits. You can turn that time off. **SteadyOn never sends
an alert to smoke or vape.** Going over your number resets nothing.

<p>
  <img src="docs/images/schedule.png" width="230" alt="Setting up a schedule: stop in 4 weeks, with 16, 12, 8 and then 5 a day, and a stop day">
  <img src="docs/images/cutting-down.png" width="230" alt="Today while cutting down: 7 of 12 smoked, next one fits after 3:25 PM, and the stop day">
</p>

Under **Plan > How I am doing this** you can:

- Change any number, stay at one for another week, or move your stop day
- Keep parts of the day **smoke-free**: after you wake up, before bed, or any time you choose
- Change to another way

A smoke-free time can get longer each week. You choose by how much and for how many weeks.

### If you vape

Puffs are hard to count, so there are no daily numbers. **Cut down, then stop** instead uses vape-free times and waits that grow each week
until your stop day. You can change these under **Plan > How I am doing this**:

- **Vape-free times,** such as the first hour after you wake up or the last hour before bed.
- **A wait between vapes.** It starts when you tap **I vaped**, and Today shows when it ends. There is no sound or alert. After three
  days of logging, SteadyOn suggests a wait a little longer than your usual one.

Both can get longer each week, by as much as you choose. There is little research on cutting down vaping, so go by what works for you.

<p>
  <img src="docs/images/vape-times.png" width="230" alt="Vape-free times after waking up and before bed, and a 45-minute wait between vapes, each a little longer every week">
  <img src="docs/images/vape-wait.png" width="230" alt="Today for someone who vapes: 2 days without vaping, 3 times today, waiting until 2:55 PM">
</p>

### If you slip

Tap **I slipped**. A slip takes away that one day and nothing else: your other days, cravings passed and milestones stay.
The app then offers one next step, such as a plan for next time, and once more the day after. Tapped it by mistake? Tap **Undo**.

<p>
  <img src="docs/images/slip.png" width="230" alt="After a slip: Thanks for logging it, 20 of 21 days smoke-free, and the question What set it off">
</p>

### Make a plan

On the **Plan** page, choose a hard moment and what you will do instead: "If coffee, then take a short walk." Start with one
plan. Naming something to do works better than "I will not smoke".

### If you use medicine

Under **Plan > Medicine to help** you can say whether you use medicine to quit. If you do, you can set a daily reminder. If you use gum or
lozenges, the craving timer also reminds you that you have them. SteadyOn gives no advice about doses.

<p>
  <img src="docs/images/medicine.png" width="230" alt="Medicine to help: whether you use it, a switch for gum or lozenges, and a daily medicine reminder">
</p>

### See how far you have come

- **Today** shows your days, cravings passed, money saved and the last seven days. "How this is counted" explains each number.
- **What you have done** lists your milestones with their dates. You can also pick something to save up for.
- **History** shows every entry, and you can edit or delete any of them. After 10 cravings it also
  shows how many you got through, when they tend to come, and a plan for that moment.

<p>
  <img src="docs/images/plan.png" width="230" alt="The Plan page: if coffee, then take a short walk, with two personal reasons below">
  <img src="docs/images/done.png" width="230" alt="What you have done: milestones with dates, and $149 of $150 saved for concert tickets">
  <img src="docs/images/history.png" width="230" alt="The History page: You got through 27 cravings, most often in the morning, with coffee as the most common trigger and your plan">
</p>

### Check-in alerts

There are none unless you say yes in setup or add them in **Settings**. Tapping one opens the app, and **Start timer** starts a timer.
After five weeks of daily check-ins, SteadyOn asks whether you still want them. An alert can come some minutes late, or up to an hour late if the phone
has been asleep. With **Discreet alerts**, which is on at first, alerts never mention smoking.

### On the watch

Set up the phone app first. Then the watch can:

- **Start the craving timer.** Swipe up or turn the crown to move between breathing with gentle taps, your own plan and moving a
  little. "Still here" opens the next one.
- **Ask what set it off** after a craving or slip. One tap answers, or you skip it.
- **Log a slip or medication,** and undo what you logged by mistake for 15 seconds.
- **Show today's number** if you are cutting down, and when the next one fits. It never alerts you.
  Smoke-free times, vape-free times and the wait between vapes show only on the phone.

You can add SteadyOn to your watch face, and on Wear OS also as a tile. If you leave a running timer on Wear OS, a small icon on the
watch face takes you back. Newer watches ask for permission first: the button is at the bottom of the watch app's first
screen. Without the phone nearby, the watch keeps what you log and sends it later.

<p>
  <img src="docs/images/watch-timer.png" width="190" alt="The craving timer on the watch, with a circle that grows as you breathe in">
  <img src="docs/images/watch-answer.png" width="190" alt="The watch asks how it went: It passed, Still here or I smoked">
  <img src="docs/images/watch-question.png" width="190" alt="After a craving: You got through it, 4 cravings passed. What set it off? Coffee, After a meal">
  <img src="docs/images/watch-cutting-down.png" width="190" alt="Cutting down on the watch: 1 of 9 today, next one fits after 3:06 PM">
</p>

## Your privacy

- The app has no server. Nobody can see your data unless you send it to them, including the person who gave you the app.
- The phone and watch share only what the watch needs. On Android this can pass through Google's servers when Bluetooth
  is unavailable. It is end-to-end encrypted, so Google can't read it.
- Calls and messages open in your phone's own apps. Nothing is dialed or sent until you do it.
- Settings has a full **Privacy** page, and **Delete all my data** erases everything for good.

## Keep a copy

Your history is **not** in your phone's cloud backup. If you lose the phone, only a copy you saved can bring it back.

1. In **Settings**, tap **Save a copy** and choose a passphrase of at least 10 characters.
2. Keep the file somewhere other than this phone.
3. To bring it back, use **Restore a copy** in Settings, or **I have a saved copy** during setup.

**Nobody can recover a forgotten passphrase,** so write it down somewhere safe. The copy includes your schedule, but
leaves out some settings, such as what you are saving for.

## Common questions

| Question | Answer |
| --- | --- |
| Why isn't today counted yet? | A day joins your total once it is over |
| Why does it say "Not started yet" for money? | You are in the practice period. Choose a start date in Settings |
| The money saved looks wrong | Check your amounts and price in Settings, under "My usual amount and costs" |
| The watch says "Open SteadyOn on your phone" | Finish setup on the phone, and keep the two close together for a moment |
| The watch says "Waiting to sync" | Your entry is safe on the watch. It is sent when the phone is in reach |
| Why is there no alert when the next one fits, or a wait ends? | It would remind you to smoke or vape. Open the app to see the time |
| No alerts appear | Allow notifications for SteadyOn in your phone's settings |
| Can I use it for alcohol or other drugs? | No. Stopping alcohol or some medicines suddenly can be dangerous. Talk to a doctor first |

## For developers

- **Where things stand and how to build and test:** [docs/PROGRESS.md](docs/PROGRESS.md)
- Making a new version: [docs/RELEASING.md](docs/RELEASING.md)
- The original brief: [docs/BRIEF.md](docs/BRIEF.md), and the [decisions](docs/DECISIONS.md) made since
- Research behind the design: [interface](docs/UX_RESEARCH.md), [psychology](docs/PSYCHOLOGY_RESEARCH.md),
  [cutting down](docs/CUTTING_DOWN_RESEARCH.md), [statistics](docs/STATS_RESEARCH.md), [watch](docs/WATCH_RESEARCH.md),
  [other habits](docs/GENERALIZING_RESEARCH.md)
- Sources for the app's health statements: [docs/CONTENT_SOURCES.md](docs/CONTENT_SOURCES.md)
