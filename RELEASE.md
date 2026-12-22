# Install and update ChilliBook

**First install or upgrade from 1.0 or 1.1.** Download the signed APK from the [latest GitHub release](https://github.com/mikeritch/ChilliBook/releases/latest), open it on an Android 8.0 or newer phone and tap **Install** or **Update**. Android may ask you to allow the app that opened the APK to install apps. Keep ChilliBook installed when updating so Android retains its private data.

**From version 1.2 onward.** Open **Settings → App updates → Check for updates**. If your installed version is 1.2 through 1.10, choose **Download update → Install update**. Starting in 1.11, **Download and install update** opens the Android installer automatically after verification. The first time, Android may ask you to allow ChilliBook to install apps from this source. Return to ChilliBook and confirm **Update** in the system installer. Database migrations run automatically the next time the diary opens. Backups are optional.

**Over USB.** Enable USB debugging and authorise the computer on the phone. Place the signed APK beside [Install ChilliBook.command](<release/Install ChilliBook.command>) and double-click the command on macOS. With Android SDK Platform-Tools on your path, you can also run the following from the project root.

```sh
adb -d install -r release/ChilliBook-1.21.apk
```

## Back up or move the diary

Choose **Settings → Back up diary** and select a private destination. The JSON file contains readable health data, including any imported wearable readings. A cloud provider may sync it. To restore, choose **Settings → Restore diary**, select the file and review the dates and counts before choosing **Replace diary**.

Starting with updates launched from 1.17, ChilliBook verifies a private backup before opening Android’s installer. Each successful backup replaces the previous copy. Find it in **Settings → Your diary backup**. If the diary can’t open after an update, the error screen offers an export.

## Publish a signed update

1. Set a higher default version code and version name in `app/build.gradle.kts`. Use a numeric version such as `1.3` or `1.3.1`. Make any Room migration part of the same release. Follow the upgrade rehearsal in [PROJECT_PLAN.md](PROJECT_PLAN.md).
2. Build locally with the original signing key. Set `CHILLIBOOK_SIGNING_PROPERTIES` to a private properties file containing `storeFile`, `keyAlias` and `storePassword`. The build resolves the keystore path relative to this file. On the release Mac, Gradle uses the existing signing configuration by default. Keep a recoverable copy of the key and properties outside the repository.
3. From the checked-out release commit, run the commands below with your Android SDK build tools and GitHub CLI on the path. Confirm that the package is `uk.chillibook.diary`, the version name matches the tag, the version code increased, and the signer SHA-256 is `6a55daeee50f7ae62b1c7eb7fac0476d1e68bdc402d6f03574a9063bf969eae4`.
4. Push the release commit and its tag. Publish a stable GitHub Release for that tag, attaching the signed APK with the exact filename shown. The updater uses GitHub's asset SHA-256 and verifies the downloaded APK's package, version and signer.

```sh
./gradlew :app:assembleRelease
apk=app/build/outputs/apk/release/app-release.apk
apksigner verify --print-certs "$apk"
aapt dump badging "$apk" | head -1
version=1.21  # set to the version you just built
cp "$apk" "release/ChilliBook-$version.apk"
git tag "v$version"
git push origin HEAD "v$version"
gh release create "v$version" "release/ChilliBook-$version.apk" --verify-tag --generate-notes --latest
```

## Release 1.21

Patterns opens on the last 28 days. Choose 7, 28 or 90 days for a reflection on your diary. Pick your own dates to explore a different period. Under **Connections**, tap a comparison to see the entries behind it. **Open in History** takes you to the dates in a reflection. Back keeps your selected period.

ChilliBook calculates observations on your phone. The [Patterns guide](verification/patterns-preview/README.md) explains how it handles missing entries and compares the next two mornings.

This release also includes the custom activity controls from local build 1.20. Updates from 1.19.1 migrate to Room schema 13. Older JSON backups remain readable.

## Local build 1.20

Open **Evening → Other activities → Manage** to remove or restore custom shortcuts. Your existing entries, pins and built-in activities stay saved. On dates where you logged a removed shortcut, you can still edit it under **Recorded activities**.

## Release 1.19.1

Open Today to celebrate your longest streak that ended in the last 30 days, even if you’ve already started a new one. The flower shows the dates of that streak once. Your current streak continues as usual.

## Release 1.19

Open **Evening → Context → Personal comment** to add a note. A smiling speech bubble marks the date in History. Comments are included in diary backups and excluded from Share to AI App.

Reminders rotate through new colours and messages. Expand a scheduled reminder to use **Snooze 1 hour**. Tap the flower for a kind word. A full-screen bloom celebrates weekly milestones, day 1,000 and your completed streak after a break.

The signed update from 1.18 preserved every record and preference in the synthetic diary. Room schema 12 adds an optional comment. Backup format 12 reads formats 1–11.

## Release 1.18

In Patterns, choose 7, 28 or 90 days and tap **Share to AI App**. Review the prompt and expand the daily entries to see what is included. Then choose **Copy for AI** or open Android’s share sheet. The selected range supplies the diary data, including gaps. Sharing starts only when you choose a destination.

## Release 1.17

Connect Steps and Sleep through **Settings → Steps and sleep**. Today includes matching buttons beneath one illustrated heading that changes with the diary date. Steps expands to a breakdown from 6 am onward. Sleep expands to timing and stages for separate periods, including split sleep. History and Patterns show the daily totals.

The seven-day charts label each day. Tap a point for its readings and the matching diary date. Weekly chart points open their daily readings. **Explore sleep stages and timing** compares recorded nights. Sleep stages and hourly steps appear when Health Connect provides them.

Check-in reminders offer **Snooze 1 hour**. Updates started from 1.17 onwards create one private recovery copy before opening Android’s installer.

The signed 1.14 → 1.17 update preserved every record and preference in the synthetic diary. Emulator checks also covered hourly steps, separate sleep periods and the chart controls at 200% text.

[Today](verification/1.17/today-wearables.png) · [Hourly steps](verification/1.17/steps-details.png) · [Sleep periods](verification/1.17/sleep-periods.png) · [Chart details](verification/1.16/energy-point.png)

## Release 1.14

Evening check-ins add a five-level stress question below wellbeing and independent caffeine and alcohol selections below Symptoms. Each drink offers optional time-of-day selections. Back pain is available in both check-ins, and Coffee/Pub is available under Socialising. New symptom severity choices are Mild, Moderate and Strong. Existing None ratings remain readable.

Five focused emulator tests passed. The signed 1.13.3 → 1.14 update preserved every record and preference in the synthetic diary. [Evening stress](verification/1.14/evening-stress.png) · [Caffeine and alcohol](verification/1.14/evening-drinks.png)

## Release 1.13.3

Everyday sounds are softer and about 10 dB quieter in the bundled audio. The two versions of each pluck stay close in pitch and tone. Clearing an answer plays a slightly quieter pluck.

The signed in-place update preserved the synthetic diary. Both revised variants played from the Settings preview on the emulator.

## Release 1.13.2

Everyday sounds vary in tone and pitch, and completing the day plays a four-note melody. On Android 13 and later, everyday and celebration haptics use **Media vibration**. Older Android versions use **Touch feedback**. Each effect has its own switch and preview in Settings.

The emulator played both haptic previews with Touch feedback off and suppressed them with Media vibration off. The signed update preserved the synthetic diary. [Feedback settings at 200% text](verification/1.13.2/media-haptics-large.png)

## Release 1.13.1

Haptic previews and diary actions use Android’s standard touch and confirmation effects. If Android rejects a preview, ChilliBook points to **Touch feedback** and offers a shortcut to Android sound and vibration settings.

The **A little kindness** section in Settings opens the developer’s Ko-fi and the Action for M.E. donation page on PayPal.

## Release 1.13

**Settings → Feedback** has separate switches and previews for everyday sounds, everyday haptics, celebration sounds and celebration haptics. All four start off. The bloom grows at 3, 7 and 14 days, with a second sparkle wave from 14 days onward.

Check-in reminders use Android’s standard notification sound by default and respect existing Android channel customizations. Settings shows the scheduled time and offers **Send test notification**, which opens the configured check-in when tapped.

Emulator checks covered the settings and previews, scheduled delivery through Android’s alerting channel and the test notification link. The signed 1.12 → 1.13 update preserved the synthetic diary. [Feedback at 200% text](verification/1.13/celebration-large.png) · [Reminder settings](verification/1.13/reminders.png)

## Release 1.12

Today shows **Saved** or **No entry** under Morning and Evening independently. History shows **Recorded** when a slot has an answer and its energy rating is blank. The History filters, Settings groups, medication editor and Patterns comparisons have more space around related controls.

Emulator checks verified both slots after reopening without an energy rating, History search and clear, and layout at 200% text. The signed 1.11 → 1.12 upgrade preserved every record and preference in the synthetic diary. [History at 200% text](verification/1.12/history-large.png)

## Release 1.11

Today gives the date picker and morning/evening switch more room. In the evening, Context has its own section below Medications. Tap any context option to select it and tap again to remove it.

A completed morning and evening earn one day toward the streak beside the check-in flower. Yesterday’s streak stays visible while you fill in today. Backfilling or correcting a date updates the count from the saved diary.

New medication regimens offer tablets by default, common units in a list, and an **Other** field for a custom unit. Existing entries keep their original units. Use **Download and install update** for future updates. Android asks for confirmation after ChilliBook checks the download, package and signer.

The signed 1.10 → 1.11 emulator upgrade preserved all records, IDs, dates, values and preferences in the synthetic diary. An isolated test of the updater downloaded the official 1.10 APK and opened Android’s confirmation screen after the one-time source permission. [Check-in and streak](verification/1.11/today.png) · [Evening Context](verification/1.11/context.png) · [Context at 200% text](verification/1.11/large.png)

## Release 1.10

Patterns opens with your morning and evening energy and a range dropdown. Choose 7, 28, 90 days or All time. Longer ranges show weekly medians, and **View daily readings** opens the individual dates. Tap the date range to look further back.

Tap an activity tile to see energy that evening, the next morning or two mornings later. Tap a symptom bar to see the morning or evening ratings behind it. In Medications, choose a change or as-needed medicine and a diary measure to see them together. Open the dates below the graph for the full entry and follow-up mornings.

The signed in-place update preserved the synthetic diary’s 26 days, 49 check-ins, 14 activities, two medication courses, two regimens, three doses and preferences. [Emulator screenshots](verification/1.10/patterns-overview.png) · [Activity comparisons at 200% text](verification/1.10/activities-large.png)

## Release 1.9

Open **Patterns → Medication patterns** to see how morning energy, evening energy or a symptom differed around a medication change. **Switch** opens other changes and as-needed medicines. Tap a date to see the dose, activities, symptoms and energy on the next two calendar mornings. As-needed medicines open a list of the days you took them, including repeated doses and recorded reasons. The comparison uses the diary on your device. Room and backup formats remain at version 7.

The signed 1.8.1 → 1.9 update preserved the entire synthetic diary, including a skipped dose and two as-needed doses on one date. On-device checks covered switching measures, opening a date, returning to the same comparison and opening an as-needed dose day at normal and 200% text size. [Comparison](verification/1.9/patterns.png) · [Dated follow-ups](verification/1.9/follow-up.png) · [Large text](verification/1.9/patterns-large.png)

## Version 1.8.1

Medications appears below Symptoms. Scheduled doses start with **Taken** selected and show **Assumed taken**. Tap **Skipped** to record an exception, or **Taken** to confirm a dose. Tapping an explicit answer again restores the schedule default. History and Patterns distinguish assumed and recorded doses. As-needed doses are logged individually. Standalone actions including **Manage medications** now have visible button shapes. Existing diaries and backups use the same schema as 1.8.

The signed 1.8 → 1.8.1 emulator update preserved all synthetic records and preferences. The medication flow passed at [normal text](verification/1.8.1/medications.png) and [200% text](verification/1.8.1/medications-large.png).

## Release 1.8

Open **History → Medication history** to add a current or past medicine. A name is enough. Add a dated schedule to show dose choices in Today. Tap **Taken** or **Skipped** to record a scheduled dose, or tap the selected answer again to clear it. Each **Add as-needed dose** tap creates a separate record with optional time, amount and reason.

Use **Record change** when a dose or schedule changes, **Record stop date** for the final day of a course, and **Restart medication** to begin a new course. **View in Patterns** opens the diary around a dated change, including energy the next two mornings. Room schema 7 adds the medication tables on update. Backup format 7 includes medication history and reads previous exports.

The signed 1.7 → 1.8 update preserved 26 days, 49 check-ins, 14 activities and preferences field for field on an isolated Android emulator. The new medication tables started empty. Checks covered skipped-version migration, rollback and retry, backup round-tripping, and recording, correcting and clearing a medication-only check-in. The schedule change, stop and restart flows were exercised on-device. [Running screens](verification/1.8/running-screens.png) · [200% text](verification/1.8/medication-today-large.png)

## Release 1.7

Tap the date beneath Morning or Evening to open the calendar and backfill a check-in.

In Patterns, tap an activity count to see the dates, evening wellbeing and energy on the next two mornings. Completing both check-ins opens a silent flower celebration. The flower stays in the check-in header for the rest of the local day.

Evening → Rest & naps saves a separate episode each time you tap Add rest or Add nap. Time of day, duration and energy afterwards are optional. Earlier Quiet rest activities appear in the same section with their original details and edit controls. History shows the episodes individually. Patterns counts the dates on which they occurred.

The signed 1.6 → 1.7 emulator update preserved all 355 days, 673 check-ins, 157 activities and preferences in the sample diary, including an existing Quiet rest. The migration test also covered two Quiet rest records on one date, a mixed-tag entry and a saved Quiet rest setup. Room applies the update automatically. Older JSON backups remain readable.

## Release 1.6

Work now has one optional setup per day for activities, day length, effort and demands. Use the pin inside Work to save the complete setup, then apply it to another date. Household, social and Other activities each have their own pin for duration, effort, demands and worthwhile. Custom activities keep their names. The Yesterday shortcut opens the same check-in slot. History can search the whole diary for a symptom or activity.

The light theme has lavender surfaces, pastel answer scales and a smiling outline bolt. Earlier work entries keep their original fields and remain individually editable. Room migrates them on first open. Backups now include grouped Work entries and every saved activity setup.

A signed in-place update from 1.5 preserved all 354 day records, 673 check-ins, 154 activities and preferences in the synthetic diary. On the emulator, a test saved independent Work and Cooking pins, applied both to yesterday and removed the Cooking pin while retaining the Work pin and both diary entries.

## Release 1.5

The check-in uses centred, tick-free controls. Tapping a selected energy, sleep or wellbeing answer again clears it. History includes dated sections for the two previous days and the next two mornings. Patterns adds a 90-day timeline, monthly all-time charts and one-tap activity breakdowns by weekday.

The app removes symptom pinning, the separate check-in answer editor and the changes-to-plans question. The automatic migration keeps recorded symptoms, activities, historical changes to plans, appearance and reminders. Older ChilliBook backup files remain readable.

A signed 1.4 → 1.5 in-place upgrade preserved every retained field across 354 day records, 673 check-ins and 154 activities on the synthetic emulator. The release signer matched the previous APK. Check-in controls were inspected at normal and 200% font size.

## Release 1.4

Select a symptom directly in the morning or evening check-in, then optionally choose its severity. Tap its minus to remove it. A selected symptom can be saved without a rating. History and Patterns distinguish that from an explicit None and an unanswered symptom.

Check-in choices respond to a tap with a brief press effect and a persistent selected state. Illustrated headings, softer groups and graded answer colours replace repeated rules and routine save messages. Save errors still offer Retry.

**Installing 1.4 permanently removes existing crash episodes and reasons for no work.** The Work Yes/No answer, other diary records and preferences migrate automatically. Importing an older backup into 1.4 skips those two retired fields. Previously exported files remain in their original locations.

A signed 1.3 → 1.4 emulator upgrade retained all 354 day records, 673 check-ins, 154 activities and preferences in the synthetic fixture. An export comparison checked every retained field. Migration tests also exercised the version 1 database and rollback after a failed migration. The symptom flow was checked at normal and 200% text sizes.

## Release 1.3

Choose **Evening → Household tasks → Yes**, then **+ Cooking**. The selection saves and reveals its optional details. Tap the red minus to remove the activity or Undo to bring it back. Work and Socialising follow the same pattern. Other activities also accepts a name of your own. Previous diary and backup formats stay readable.

**Settings → Reset all diary data** requires two confirmations. The final confirmation permanently clears the diary and resets local preferences, including reminders. Previously exported backup files remain available at their saved locations.

The signed 1.2 → 1.3 rehearsal preserved every exported field in 354 day records, 673 check-ins, 154 multi-tag activities, three crash episodes and preferences. Focused emulator checks covered selecting and removing Cooking, restoring its duration with Undo, a custom Other activity, backup compatibility, cancelling both reset warnings and committing a reset in a separate synthetic diary.

## Release 1.2

Evening groups work, socialising and household answers with the day's activity entries. Add one activity, choose its tags and optionally add duration, effort, demands or personal value. Edit an entry directly from the same screen. The data format is compatible with 1.1.

On an isolated Android 17 emulator, a same-key rehearsal build fetched the public 1.2 release, verified the APK, opened the Android installer and updated in place. The installed app then reported it was current. Comparing the complete export to the original 1.1 fixture matched all 354 days, 673 check-ins, 154 activities, three crash episodes and preferences. A separate activity test added two entries, edited one and confirmed both retained their IDs. The inline editor was inspected at ordinary and 200% text sizes.

## Version 1.1 update

The 1.0 → 1.1 signed upgrade retained 354 day records, 673 check-ins, 154 activities, three crash episodes and existing preferences on an isolated Android 17 emulator. All fields matched after the update. Both reminder times start off. Choose morning and evening times independently in Settings. Delivery follows Android’s inexact alarm scheduling.

The check-in sheets now have fixed scroll boundaries, inset ticks and visual press feedback. Patterns includes distinct activity days and symptom severity counts by slot. Both have links to the dates behind the counts.

## Version 1.0 release verification

All four milestones were exercised with synthetic data on Android 17 / API 37 emulators on this Mac.

| Milestone | Observed result |
| --- | --- |
| Persistent check-ins | Morning took two answer taps and evening took four. A single energy answer survived a restart with sleep unanswered. A regression test also closed the screen immediately after accepting a tap and read the committed answer from the reopened diary. |
| Editable history and recovery | An empty historical date opened for editing. Correcting its energy left one check-in. A crash starting on that date stayed open on the next day. Recording recovery, undoing it and recording it again produced the expected two boundaries. The file picker restored partial entries, explicit No answers, symptoms, activities, settings and crash episodes. |
| Personal charts | The 28-day fixture showed low or very low next-morning energy on 4 of 14 usable work days and 4 of 8 usable no-work days. The work details showed 4 Low, 8 Medium and 2 Fairly high, with three additional missing follow-ups. The tests covered multi-day calendar lags, gaps, sparse groups, activity lookup and month drilldown. TalkBack focused and read a comparison count once. |
| Private installation | The release signature verified. The signed app updated in place and reopened after an emulator cold boot. Comparing exports before and after the updates, an invalid restore and a cancelled replacement confirmed identical keyed records and preferences. The year contained 354 day records, 673 check-ins, 154 activities and 3 crash episodes. The earliest signed build’s two-check-in backup also restored on the delivered APK. |

The final code passed five JVM tests and nine distinct Android instrumentation tests across the standard and 360 dp / 200% font configurations. The accessibility pass exercised every primary check-in choice, correction and scrolling in both themes. Android lint reported zero errors and nine version advisories. The release manifest has no internet permission.

[Large-text check-in](verification/screens/large-morning.png) · [TalkBack count](verification/screens/talkback-comparison.png) · [Comparison dates](verification/screens/all-levels.png) · [One-answer day after reopen](verification/screens/one-tap-reopened.png) · [Restore preview](verification/screens/restore-preview.png)

The owner's physical phone, everyday check-in times and off-Mac key recovery remain owner checks. The JSON reader and writer currently support up to 8,388,608 characters and 250,000 JSON values per backup.

[Evening activities](verification/1.2/evening.png) · [Inline editor](verification/1.2/activity-editor.png) · [Large-text editor](verification/1.2/activity-large.png) · [Update settings](verification/1.2/updates.png)
