# How to show statistics

Looked up 2026-12-30. The question: how can we show people their numbers so that it is appealing and never threatening?
It started from the opinion that the bar charts in History are not the best way. **The card is built** (2026-12-30, D70 to D72).

**How far each source was read:** "full text" means the paper was opened and the relevant parts read or searched.
"Abstract" and "summary" (only a search summary) are weaker. No study tested charts of cravings in a quitting app, so most of
this is carried over from step counts, screen time, moods and health results.

## The answer

**The bars are not what threatens people. What we count, how we frame it and what we lead with matter more.** Swapping the
bars for rings, a clock or a garden would not fix the card, and rings and clocks would be harder to read.

The card still needs changing. The opinion that it doesn't work is supported, but for other reasons than the bar shape:

1. **It is a tally of difficulties.** The biggest thing on it is the hardest part of the day. It never says the person got through them.
2. **It can't get better.** Counts only grow, and the longest bar always fills the full width, however well things go.
3. **It gives eight numbers and no next step.**

So: lead with what the person got through, say the pattern in one sentence, offer a plan, and keep one plain chart for those
who want to look closer.

## What decides it

| Finding | Evidence | What it means here |
| --- | --- | --- |
| Six versions of the same **bar chart** of people's own data. Marking bad days in red raised brooding and lowered self-compassion, compared with marking good days in green and with plain gray. Marking good days raised reflection. One person on the red version: it "made me not want to look at it" | [Loerakker and others, 2023](https://research.chalmers.se/publication/539521/file/539521_Fulltext.pdf), 18 people aged 19 to 26, screen time, full text | Framing changed the feeling while the shape stayed the same. Show successes or stay neutral |
| Unmet goals shown as bars or rings, in one color or several, or as text. **Bars** gave a better chance to reflect, and **several colors** caused more brooding | [Niess and others, 2020](https://doi.org/10.1145/3379503.3405662), 165 people and 20 interviews, abstract | Keep one color. No rings |
| For patterns across a day, a plain 24-hour bar chart was the most accurate, the fastest and the best liked. A clock shape did not help | [Waldner and others, 2020](https://arxiv.org/pdf/1907.13534), 92 people, full text | If we chart the time of day, use a straight line of hours |
| On phones, straight layouts were read faster than circular ones, with similar errors | [Brehmer and others, 2018](https://doi.org/10.1109/tvcg.2018.2865234), 87 people, abstract | Same |
| Showing what was achieved instead of what remains can raise people's belief that they can do it | [Choe and others, 2013](https://pmc.ncbi.nlm.nih.gov/articles/PMC3900219/), online experiment, abstract | "Got through 14", never "6 to go" or "2 missed" |
| Common reasons for avoiding one's own progress: it would demand a change, it is probably poor, or the goal feels bad | [Chang and others, 2017](https://pmc.ncbi.nlm.nih.gov/articles/PMC5297323/), 2 studies, full text searched | People may stop opening a page that greets them with their worst time of day |

## Words or pictures?

| Finding | Evidence | What it means here |
| --- | --- | --- |
| Descriptions in words held attention and felt more rewarding than a chart. Overall engagement did not differ | [Strömel and others, 2024](https://doi.org/10.1145/3613904.3642032), 273 people, step counts, full text searched | Lead with a sentence |
| In that study's first interviews, praise like "Great job, well done!" sounded "a bit patronising" | same, 10 people | State the fact and stop |
| Tables and graphs with a one-sentence caption helped people find patterns better than a daily log. A caption pointing out a missed chance was heard as "look punk, you should have been walking there" | [Epstein's thesis, chapter 4](https://digital.lib.washington.edu/researchworks/bitstreams/c791fe4c-ebc3-4708-b5c6-ae111d5a0dde/download), 14 people for a month, full text searched | Keep the detail available. A sentence can threaten too |
| Patients understood an everyday picture such as a gas gauge best (83%), then a number line (70%), text (63%) and a line graph (60%) | [Turchioe and others, 2020](https://pmc.ncbi.nlm.nih.gov/articles/PMC7309237/), 40 patients, abstract | Don't rely on a chart alone. A gauge shows one level, so it doesn't suit counts |
| Half or more would not use calendars, stacked bars or pie charts that summed up their moods. "It's labeling my whole month as something" | [Schueller and others, 2021](https://pmc.ncbi.nlm.nih.gov/articles/PMC8387890/), 22 people, full text searched | Don't grade a week or a month |
| The same people wanted help with what to do about their data | same | End with one offered step |
| Splitting a bar into small countable pieces helped reading and memory, but only for small numbers, up to 4 or 5 | [Haroz and others, 2015](https://tableau.com/sites/default/files/2023-01/Haroz_CHI_2015.pdf), full text searched | Dots suit the seven days on Today. They don't suit 27 cravings |
| 66% preferred a bar graph to rows of little people. Both were understood equally well | [Scalia and others, 2021](https://pmc.ncbi.nlm.nih.gov/articles/PMC8301663/), 407 people, full text searched | Icons are not automatically friendlier |

## In quitting apps

- Some people like graphs: 7 of 26 women named [progress graphs](https://pmc.ncbi.nlm.nih.gov/articles/PMC12463336/) as helpful. So keep one.
- Among users of [one quitting app](https://pubmed.ncbi.nlm.nih.gov/25397860/) (76 people, abstract), only two of the ten most-used features went with
  quitting: looking at the quit plan, and logging practice at letting urges pass. The authors call it exploratory, and it doesn't show cause. It
  still favors a card about urges passed that leads to a plan.
- Asking people about cravings and mood six times a day instead of once [did not raise craving](https://pmc.ncbi.nlm.nih.gov/articles/PMC4565778/). It was lower
  (110 people, randomized), and quitting was unaffected. So logging looks safe. It didn't test charts.

## Proposed design

What someone would see first in History, with the numbers from the current screenshot:

```
You got through 27 cravings.

Most came in the morning, often with coffee.
[ Plan for coffee ]

See the details  >
```

Under "See the details", in this order:

```
What you got through
Coffee                14
After a meal           5
Being with others      4
Stress                 4

When cravings came
[ one row of 24 thin bars, one color, labeled 12 AM, 6 AM, noon, 6 PM ]
```

**Rules for every number in the app**

1. Lead with what the person did. Counts of cravings and of slips never get the largest text.
2. One main message per card, in a full sentence. No praise words.
3. One color. No red or green, no "good" and "bad" days, no average line, no comparison with other people or with last week.
4. Say when cravings come, not that a time is bad. "Most came in the morning", not "Your worst time".
5. Offer one step next to a pattern, and let people ignore it.
6. Every chart has its numbers in text, also for screen readers.

**Details that need care**

- "Got through" may only count cravings answered with "It passed". Others stay in the list of days, without a "12 of 14".
- With none passed, say "You logged 10 cravings", never "0".
- If there is already a plan for that trigger, show the plan instead of the button.
- Several triggers can be close. Then name none.

**Leave as they are:** the large day count, the row of seven days, money saved and the "What you have done" page. They already
show achievements, use one color and count totals that a slip can't erase. The trigger list would appear on both that page and in History, so keep it in
one shared piece of code.

**What was built differently:** the pattern is two short sentences, "They came most often in the morning." and "Most common trigger: Coffee",
because "Most came in the morning, often with coffee" would claim more than half, and that the two go together. The button says "Make a plan for this", because
"Plan for After a meal" reads badly. The counts for four parts of the day stand under the chart, so its numbers are also in text.

## Considered and left out

- **Rings, clocks and pies:** harder to read, or disliked, in the studies above.
- **A garden or another growing picture:** charming, but the [known trial](https://research.google/pubs/activity-sensing-in-the-wild-a-field-trial-of-ubifit-garden/) was small and didn't compare it with a bar chart
  (summary). A plant that stops growing after a slip is a new way to lose something, and the brief wants a plain, adult look.
- **A calendar in colors:** it grades days. The list of days already serves as the record.
- **"Fewer cravings than last week":** fewer entries may only mean less logging, and a rising line would discourage.
- **Removing the chart:** some people value graphs, and a chart shows a daily pattern better than a list of times.

## Found in the old card, now fixed

"Most often" appeared as soon as one part of the day leads by a single craving, for example 4 against 3, 2 and 1. That may be chance,
and the brief says not to claim patterns lightly. The trigger list also appeared when only one craving had a trigger.
The rule now, our own choice: name a time or trigger only if it has at least 5 cravings and at least 1.5 times as many as the next one.

## How sure is this?

- **Fairly sure:** no red, one color, successes before failures, straight charts instead of circular ones.
- **Reasonable but untested here:** the sentence first, and the chart one tap away. That arrangement is our own judgment.
- **Unknown:** whether any of this helps someone quit. Ask the first users: "How did this page make you feel?" and "What would you do next?"
