# Patterns design review

**Recommendation** — keep the energy chart on the first screen. Put one useful observation directly above it and make the next tap answer “Which days was that true for?” Let people choose how far they want to go, from a quick read to the original diary entry.

This is a local debug preview on `codex/patterns-preview`. It uses the diary open in the debug app. The [large text view](range-large.png) uses 150% text. The emulator screenshots below use fictional data from [the 120-day generator](../../scripts/patterns-preview.py). The original layout is available at the bottom of the overview.

| Overview | Same morning energy | Follow an activity |
| --- | --- | --- |
| ![Overview](left-open.png) | ![Workdays matched on low morning energy](matched.png) | ![Shopping and the next two mornings](shopping-picked.png) |

## Try these paths

1. **Compare workdays and days off → All mornings → Low morning energy**. In this sample the difference is still visible after narrowing the comparison. Tap a bar and open one of the dates. This is a way to check one alternative explanation. Workload, sleep and other activities could still differ.
2. **Activities → Work → Shopping → See when energy dipped later**. On 12 December the evening entry was Medium. The following mornings were Low and Very low. Open the day and go back to pick up the same comparison. Look at [the dates](shopping-evidence.png) alongside [the original grid](before2.png).
3. **Tap the date → 90 days → Apply**. [Compare the two halves](trend-details.png). Tap a week to inspect its daily readings. Pick From and To for any other span. The side arrows move through the diary. Try [52 days](custom52.png) and the [preceding 52 days](previous52.png).
4. Scroll to **View original layout** to compare the old and new designs with the same entries. The original starts at its usual seven days.

## Screen-by-screen decisions

| Area | What gets in the way today | What to keep or change |
| --- | --- | --- |
| [Overview](patterns-before.png) | An end date inside Energy changes every chart. There are multiple screens of graphs before the last topic. | One [date control](range.png) shared by the main topic pages. The preview opens at 28 days to give comparisons more diary entries. Retain 7, 28, 90 and All time. Put optional sharing after the topics. |
| Energy and daily readings | The chart describes the evening drop but leaves the user to figure out when it happens. | Keep the interactive points and gaps. Offer a workday comparison and a way to match morning energy. For longer ranges compare earlier and later evenings. |
| Activities and frequency | The old cells can compare different sets of dates. A single low reading can look more important than a recurring pattern. | Use the same complete dates for each of the three bars. Keep partial records in the list. Preserve the frequency grid as a separate route for “when did I do this?” Next, take the selected activity into the grid and distinguish historical custom names from built-ins. |
| [Symptoms](symptom.png) | A zero denominator looks like mild symptoms. Brain fog opens first even when it was never logged. | Lead with the most frequently recorded symptom, compare mornings and evenings on the same days and label unrated entries. Next, offer a symptom overlay on activity follow-ups, with unrated days separate. |
| [Sleep](sleep-lens.png) and stages | The [old pair of graphs](before0.png) leaves the connection to energy implicit. | Compare sleep duration with energy on the wake date. Keep the stage timelines and multiple sessions. Next, separate overnight sleep and naps where the source supports that distinction. |
| [Steps](step-lens.png) | A high point has little context, especially when the next morning is missing. | Pair steps with the following morning. Retain actual zeroes. Show the dividing value and supporting days. Next, add the second morning and display each step total beside the date. |
| [Medication changes](medicine-lens.png) and dose days | The selected range filters events, but the chart silently extends to the surrounding weeks. | Explain this window and put the existing before-and-after finding above the chart. Keep individual dose review. Next, label incomplete weeks directly and show other changes on the same timeline. |
| [Share to AI App](ai-share.png) | Sharing competes with the main question and disappears for some ranges. | Preview any selected period and keep comments private. Copy and share remain explicit actions. Oversized summaries prompt a shorter export. |

## How the observations work

The sentences are rule-based and calculated locally. They describe the saved entries. They cannot establish a cause or predict a future crash. The cutoffs below are provisional design choices for this preview.

- Energy uses known work status and paired morning and evening readings. It highlights a difference of at least 25 percentage points with at least four days in each group. Choosing a morning rating recalculates both groups.
- From six weeks onwards the preview first checks for a difference of at least 20 percentage points in low evening readings between the two halves. Each half needs evening readings for at least half its days. This comparison says nothing about a steady week-by-week trend.
- The main activity comparison requires the evening and both mornings to be inside the selected range. A delayed dip is highlighted when at least three complete dates went from medium or higher to low or very low two mornings later, representing at least two thirds of the eligible higher-energy evenings. The first morning tells us whether the dip was already visible. A user can see all activity dates, including incomplete ones.
- The wearable comparisons split paired records at the lower median. Symptoms use only rated pairs for the morning versus evening sentence. Missing data never becomes an explicit No.

## Before release

Keep the preview separate until the owner reviews it. The older frequency, severity, sleep-stage and medication detail screens still use their existing navigation. Unify those back labels, keep the chosen filters through every drill-down, and show an explicit comparison against a second user-selected range. Check sparse and irregular real-world logging, long histories, dark mode and TalkBack before promoting the design. No release, database migration or model installation is part of this preview.
