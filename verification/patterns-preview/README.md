# Patterns design review

**Recommendation** — keep the energy chart on the first screen. Put one useful observation directly above it and make the next tap answer “Which days was that true for?” Let people choose how far they want to go, from a quick read to the original diary entry.

This is a local debug preview on `codex/patterns-preview`. It uses the diary open in the debug app. The [large text view](range-large.png) uses 150% text. The emulator screenshots below use fictional data from [the 120-day generator](../../scripts/patterns-preview.py). Screenshots from earlier previews show some older labels. The release build still uses the original layout.

| Overview | Same morning energy | Follow an activity |
| --- | --- | --- |
| ![Overview](left-open.png) | ![Workdays matched on low morning energy](matched.png) | ![Shopping and the next two mornings](shopping-picked.png) |

## Try these paths

1. Open the energy comparison, then choose **All mornings → Low morning energy** under workdays. In this sample the difference is still visible after narrowing the comparison. Tap a bar and open one of the dates. This is a way to check one alternative explanation. Workload, sleep and other activities could still differ.
2. **Activities → Work → Shopping → See when energy dipped later**. On 12 December the evening entry was Medium. The following mornings were Low and Very low. Open the day and go back to pick up the same comparison. Look at [the dates](shopping-evidence.png) alongside [the original grid](before2.png).
3. **Tap the date → 90 days → Apply**. Tap **Compare earlier and later weeks** to see the three 30-day periods. Tap a week to inspect its daily readings. Pick From and To for any other span. The side arrows move through the diary. Try [52 days](custom52.png) and the [preceding 52 days](previous52.png).
4. Tap **Patterns** in the bottom bar to return to the overview with the same dates. In Activities, Symptoms and Sleep, open the calendar, timeline or sleep stages without leaving the page.

## Screen-by-screen decisions

| Area | What gets in the way today | What to keep or change |
| --- | --- | --- |
| [Overview](patterns-before.png) | An end date inside Energy changes every chart. There are multiple screens of graphs before the last topic. | One [date control](range.png) shared by the main topic pages. The preview opens at 28 days to give comparisons more diary entries. Retain 7, 28, 90 and All time. Put optional sharing after the topics. |
| Energy and daily readings | The chart describes the evening drop but leaves the user to figure out when it happens. | Keep the interactive points and gaps. Offer a workday comparison and a way to match morning energy. For longer ranges compare earlier and later evenings. |
| Activities and frequency | The old cells can compare different sets of dates. A single low reading can look more important than a recurring pattern. | Use the same complete dates for each of the three bars. Keep partial records in the list. Expand the activity calendar on the same page to see when you did each activity. Next, take the selected activity into the grid and distinguish historical custom names from built-ins. |
| [Symptoms](symptom.png) | A zero denominator looks like mild symptoms. Brain fog opens first even when it was never logged. | Lead with the most frequently recorded symptom, compare mornings and evenings on the same days and label unrated entries. Next, offer a symptom overlay on activity follow-ups, with unrated days separate. |
| [Sleep](sleep-lens.png) and stages | The [old pair of graphs](before0.png) leaves the connection to energy implicit. | Compare sleep duration with energy on the wake date. Keep the stage timelines and multiple sessions. Next, separate overnight sleep and naps where the source supports that distinction. |
| [Steps](step-lens.png) | A high point has little context, especially when the next morning is missing. | Pair steps with the following morning. Retain actual zeroes. Show the dividing value and supporting days. Next, add the second morning and display each step total beside the date. |
| [Medication changes](medicine-lens.png) and dose days | The selected range filters events, but the chart silently extends to the surrounding weeks. | Explain this window and put the existing before-and-after finding above the chart. Keep individual dose review. Next, label incomplete weeks directly and show other changes on the same timeline. |
| [Share to AI App](ai-share.png) | Sharing competes with the main question and disappears for some ranges. | Preview any selected period and keep comments private. Copy and share remain explicit actions. Oversized summaries prompt a shorter export. |

## How the observations work

The sentences are rule-based and calculated locally. They describe the saved entries. They cannot establish a cause or predict a future crash. The cutoffs below are provisional design choices for this preview.

- Energy uses known work status and paired morning and evening readings. It highlights a difference of at least 25 percentage points with at least four days in each group. Choosing a morning rating recalculates both groups.
- [Your week](weekly-reflection.png) is a reflection on the seven selected dates. It needs at least four days with an energy entry. To describe how workdays ended, it needs morning and evening readings and a known work answer on at least five days, including two workdays and two days off. It only contrasts them if energy fell on a majority of one group and a minority of the other.
- The reflection can link the best evenings to recorded rests. It compares at least two rest dates with at least two other evenings. It only describes a lift after each break if the person recorded higher energy after every rest and nap. It can also pick out a day the person described as rough, with several activities and at least two moderate or strong evening symptoms.
- The [28-day reflection](month-reflection.png) looks at how workdays began and ended, compares the final week with earlier weeks and checks the mornings after socialising. It can also pick out two recent rests when the person felt better afterwards and the earlier entries usually showed the opposite.
- The [90-day reflection](three-month-reflection.png) compares the first and last 30 days. It only compares the number of workdays if every work answer in both periods is known.
- To illustrate a delayed difference, ChilliBook first checks the next two mornings after the same activity. It compares days with milder and stronger evening symptoms. Both morning entries must fall within the selected dates. A story needs similar first mornings and a difference of at least 35 percentage points on the second morning, in the same direction in both halves of the entries. Each group needs at least five dates.
- **Open in History** links to the actual entries behind an example. For a delayed difference, the two dates must fall on the same weekday and have matching evening and next-morning energy. Only one second morning can be low, and the difference must agree with the broader comparison. Back returns to the selected range.
- For a week, Connections shows up to two different sequences of events in date order. They must have an evening entry and both following mornings. The examples never share dates.
- For three, four or five whole weeks, the overview compares the last week with each earlier week. It mentions a change if the share of low readings differs by at least 25 percentage points in the same direction each time.
- For six weeks or longer, the overview divides the calendar into thirds. It compares the first and last thirds for a difference of at least 20 percentage points. It also checks whether the middle stands out by at least 25 points from both ends. The dates on the bars show the periods compared.
- Each week or third needs readings on at least half its days. The app checks evenings first, then mornings. The workday comparison across time needs at least four workdays and four days off in each third. It appears when low evenings change by at least 25 points in one group and less than 15 in the other.
- The main activity comparison requires the evening and both mornings to be inside the selected range. A delayed dip is highlighted when at least three complete dates went from medium or higher to low or very low two mornings later, representing at least two thirds of the eligible higher-energy evenings. The first morning tells us whether the dip was already visible. A user can see all activity dates, including incomplete ones.
- The wearable comparisons split paired records at the lower median. Symptoms use only rated pairs for the morning versus evening sentence. Missing data never becomes an explicit No.

## Before release

Keep the preview separate until the owner reviews it. Medication changes still have their own detail page. Check that filters survive the return from a diary entry and consider letting people compare two date ranges. Check sparse and irregular real-world logging, long histories, dark mode and TalkBack before promoting the design. No release, database migration or model installation is part of this preview.

## Connections preview

| Shopping days | The same finding with its chart open |
| --- | --- |
| ![Evening brain fog and the next two mornings](plain-cards.png) | ![Low energy two mornings later by evening brain fog severity](plain-evidence.png) |

Open Patterns → Connections and choose a date range. Use Days to look at the whole diary, an activity or a recorded context. Tap a finding to see the comparisons behind it. When two charts support the story, they open together on the same page. Use Choose what to compare to ask a different question. From Activities, tap See patterns on these days to keep the selected activity.

Try **90 days → Shopping → Brain fog and the second morning**. The 120-day demonstration diary deliberately includes similar first mornings but very different second mornings. A stronger symptom means moderate or strong, compared with mild or explicitly absent. Missing severity is unknown. Tap a bar for the underlying dates, including exceptions, and open any of them in History. The panel comparing both mornings uses a common subset so the groups stay the same as time passes. The optional starting-energy filter picks the rating with the best coverage in both groups before looking at the outcome.

ChilliBook groups related observations when the entries support a second point. In the [90-day example](work-and-mornings.png), low energy was more common on work evenings. By the following morning the difference was small.

- For work and housework or socialising, the app compares days with and without the activity on workdays. It checks those differences again on days off. Only known work answers count.
- Sleep comparisons use evenings when both sleep duration and how refreshed you felt on waking are available.
- An overnight comparison follows the same dates from evening to morning. A story about both mornings also needs both check-ins. At least three quarters of the original dates must remain, and the main finding must still hold for those dates.
- Connections combines matching observations about activities that share the same dates, such as work and meetings. When a second comparison covers only some of those days, the card can show both charts. You can still select either activity yourself.

The preview checks different combinations of activities, prior-day answers, stress, demands, effort, rest timing and repetition, drink timing, sleep, steps, symptoms, morning energy and other diary answers. It can describe the same evening, the following three mornings, delayed dips, recovery, waking refreshed, wellbeing and symptom severity. Manually comparing recorded medication doses excludes assumed doses. An unlogged activity is identified as unlogged. A day without recorded activities is excluded from comparisons of individual activity tags.

These are local descriptions of diary entries. Automatic cards require a gap of at least 25 percentage points, at least four dates per group and the same direction in both chronological halves of matched entries with at least two dates per group in each half. Activity-specific suggestions on All days use stricter cutoffs. The thresholds are exploratory design choices. Checking many combinations can produce chance findings. The app does not establish causes, estimate treatment effects or generate advice. On short ranges it shows individual examples separately.

To reproduce the synthetic dataset, run the following once with a fresh output path. Restore it only into the isolated test diary. The original fixture is still available by omitting `--combined`.

```sh
python3 scripts/patterns-preview.py /private/tmp/connections-preview.json --combined --end 2026-12-22
```
