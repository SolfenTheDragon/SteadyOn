# UX research

Looked up 2026-12-29. Each finding says what was read. Quotes marked ✓ were checked in the paper's own text.
Where only a search summary was available, it says so. The studies are small and mostly interviews: they show what
annoys or helps people, not what makes them quit.

## What the top apps look like

From Apple's App Store listings (US): ratings, plus the screenshots each maker chose. The apps were not installed, so
flows, paywalls and anything outside the screenshots were not checked. Google Play pages could not be read.

| App | Rating (count) | Home screen in the screenshots | Other things shown |
| --- | --- | --- | --- |
| [Smoke Free](https://apps.apple.com/us/app/id577767592) | 4.8 (57,300) | Running clock "28d 3h 14m", own reason, money saved, health rings | Missions, badges, advisor chat, community, five tabs |
| [QuitNow](https://apps.apple.com/us/app/id483994930) | 4.7 (13,676) | Running clock, then days, cigarettes avoided, money, time won back | 80+ achievements, community, craving tips |
| [Quit Smoking (Ebbinghaus)](https://apps.apple.com/us/app/id1185502772) | 4.7 (11,447) | Three large numbers on a dark, plain page | Awards, health bars, cravings by situation |
| [Kwit](https://apps.apple.com/us/app/id525441365) | 4.7 (2,850) | Mood check-in, then a running clock | Cartoon mascot. The craving screen asks strength and feeling before offering help |
| [quitSTART](https://apps.apple.com/us/app/id494552000) (US government) | 4.6 (2,427) | "What's Up?" with I'm Craving, I slipped, Feeling Down, Distract me | Slips labelled "oops!" and shown on red |
| [EasyQuit](https://apps.apple.com/us/app/id1508110799) | 4.7 (1,163) | Grid of eight colorful tiles, one of them "Beat an Urge" | 100+ badges, a matching game, quit-slowly mode |

**Pattern:** most lead with a clock counting from the last cigarette, then money. Only quitSTART's home screen puts
"I'm craving" first. Badges are nearly universal. High ratings show people like these apps, not that badges help them quit.

## What people said in studies

| Finding | Source | In SteadyOn |
| --- | --- | --- |
| A slip that resets progress drives people away: "you're starting at zero again … I'm leaving this app, it made me feel bad" ✓ | [38 people, focus groups, 2024](https://pmc.ncbi.nlm.nih.gov/articles/PMC11581403/) | Totals never reset. **Changed:** after a slip, Today hides the current run until it reaches a day |
| Red behind slips felt "like you've done something wrong" ✓ | same | No red for slips |
| The "lapse" feature made people feel guilty and stop using the app ✓; "makes you feel like you've failed" ✓ | [29 people, interviews, 2018](https://pmc.ncbi.nlm.nih.gov/articles/PMC5932330/) | Thanks them, shows the total, offers one next step |
| Some worried the word "slip" itself could feel negative, though most found the apps' tone positive ✓ | [17 people, 2021](https://pmc.ncbi.nlm.nih.gov/articles/PMC8295834/) | Kept "I slipped", as in the brief. **Ask real users** |
| An inaccurate savings figure reduced trust | [29 people, 2018](https://pmc.ncbi.nlm.nih.gov/articles/PMC5932330/) | **Added:** "How this is counted" under the numbers |
| A cartoon look felt childish ("a little bit Mickey Mouse"); a simple design looked professional | same | Plain, adult look |
| Menus inside menus, missing back buttons and no confirmation after input caused trouble | [10 people, usability test, 2026](https://pmc.ncbi.nlm.nih.gov/articles/PMC13049979/) | Main actions on Today, Back on every inner page, a message after logging |
| Logging can be a burden, and repeated messages get ignored | [20 people, interviews, 2025](https://pmc.ncbi.nlm.nih.gov/articles/PMC12290499) | One tap to log, questions optional and last, no alerts by default |
| Seeing a broken streak lowers the chance of carrying on (58% against 66% in one exercise-app experiment). Advice: don't highlight it | [Authors' summary of 7 experiments](https://knowledge.insead.edu/marketing/consumer-streaks-are-motivating-key-keeping-them-alive) | Same change as the first row |

Personalization is a repeated request, for example in an [analysis of 1,414 app reviews](https://www.naquitline.org/news/580116/What-do-People-Want-in-a-Smoking-Cessation-App-An-Analysis-of-User-Reviews-and-App-Quality.-.htm)
(search summary only). SteadyOn has own reasons and plans, but triggers come from a fixed list.

## Company design principles

| Company | What it says | In SteadyOn |
| --- | --- | --- |
| Google, [expressive design research](https://design.google/library/expressive-material-design-google-research) | Color, size, shape and containment made key elements up to 4 times faster to spot, and closed the gap for people over 45. Google's own studies. It also warns that removing labels hurt usability, and that some people prefer calmer designs | **Changed:** one solid main button per screen, and related things grouped in cards. Every button has a text label |
| Google, [Wear OS principles](https://developer.android.com/design/ui/wear/guides/get-started/design-for-wearables/principles) | One or two tasks, done within seconds, and working offline | Already the watch design |
| Google, [tile guidance](https://developer.android.com/design/ui/wear/guides/surfaces/tiles/bestpractices) | About 7 seconds of attention, black background, touch rows of at least 48dp | The watch tile has one number, one label and one button on black |
| Facebook, [principles](https://principles.design/examples/facebook-design-principles) (third-party copy, older) | Universal, human, clean, consistent, useful, fast, transparent | Fast: the timer starts before any question. Transparent: numbers and privacy are explained |
| Twitter, [2016 interview with its design VP](https://www.intercom.com/blog/podcasts/podcast-mike-davidson-product-design) and [design system post](https://prototypr.io/news/looking-to-horizon-why-we-built-a-design-system-twitter-design-research-medium) (excerpt) | "Twitter should grow with you"; everything "1 or 2 taps away"; reuse a component before adapting it, and adapt before creating | Craving help and Help are each one tap from Today. A small shared set of components |

No official list of Twitter or X principles was found, and several of its pages refused to open. These companies
design for frequent, long visits. SteadyOn wants short ones, so their engagement features (feeds, streaks, reward
notifications) are deliberately not copied.

## The redesign

| Screen | What changed | Why |
| --- | --- | --- |
| Today | Cards for days, cravings, money and plan. The last seven days in a row. One solid button. Help at the top | One slip is seen beside the other days. Main actions within one or two taps |
| Craving | One ring holds the time and the breathing guide. "Still here" moves to a different technique | Less to read in a hard moment. Repeating what didn't help is frustrating |
| After a slip | Totals first, then one question (what set it off) that leads to a plan for next time | People asked for encouragement and not to start from zero |
| Setup | Step count, a clear Skip, ready-made reasons | Less typing, and it is plain what is optional |
| Plan | "If" and "Then" set apart, with ready-made ideas | Typing is a burden |
| History | One card per day. The busiest time of day said in words | Easier to scan than one card per entry |
| Settings, Help | Rows in named groups | Everything visible without menus inside menus |
| Watch | Solid craving button, matching the phone | Consistency |

The layouts are our own judgment, guided by the findings. They have not been tried by real users.

## Not adopted

- **Badges, missions, mascots, games:** plain milestones were added later (PSYCHOLOGY_RESEARCH.md). The rest is ruled out by the brief, and some people found that style childish.
- **Community or advisor chat:** needs a server and accounts. Help links to a phone line and a chosen person instead.
- **Running clock as the main number:** it returns to zero after a slip.
- **Health recovery bars:** popular, but percentages like "Lung function 100%" are medical claims we can't support.
