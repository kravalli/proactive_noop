# Proactive NOOP feature progress

Updated 2026-12-11. The [roadmap](ROADMAP.md) defines delivery order and dependencies. The specs
define acceptance. `Planned` means this log has no recorded implementation for the redesign feature.
Existing NOOP capabilities remain the baseline for each feature.

| Feature | Implementation | Validation | Blockers or dependencies | Next step |
|---|---|---|---|---|
| [001 Design foundation](../specs/001-design-foundation.md) | Accepted and integrated on `main` | Full JVM suite and both debug builds passed. Five Compose tests passed on API 34. Seeded appearance relaunch verified and Demo approved. | Legacy Today visual issues are tracked in 004. | Use the integrated foundation for 002. |
| [002 Navigation](../specs/002-navigation.md) | Accepted | Full JVM suite, both debug APKs, connected tests, emulator walkthrough and physical paired WHOOP checks passed. | Feature 008 gates Goals. | Use the four-tab shell for the dependent features. |
| [003 Metric explanations](../specs/003-metric-explanations.md) | Planned | Pending | 001 and [metric catalog](METRIC_CATALOG.md) | Inventory displayed metrics and verify provenance and calculation references. |
| [004 Today dashboard](../specs/004-today-dashboard.md) | Planned | Pending | 001–003 | Map existing dashboard data and states to the spec. |
| [005 Health overview](../specs/005-health-overview.md) | Planned | Pending | 001–003 | Map existing detail routes, states and data sources. |
| [006 Trends](../specs/006-trends.md) | Planned | Pending | 001, navigation from 002, 003 and supported metric series | Inventory existing series and define fixture scenarios for sparse data. |
| [007 Workout tracker](../specs/007-workout-tracker.md) | Slice 1 merged. Android import implemented and device-tested on `codex/007-workout-tracker`. | 102 focused JVM tests and four API 34 Demo navigation tests passed. Unbonded history and manual Add inspected. Wearer reported all paired-WHOOP slice 1 checks passed. Android import passed its physical-phone walkthrough. | Feature 003 integration gates shared explanations. German workout-history dialect verified. Import storage approved. Plans schema needs separate approval. | See the [verified import contract](WORKOUT_ALPHA_IMPORT.md). Strength plans remain pending. |
| [008 Goal tracking](../specs/008-goal-tracking.md) | Planned | Pending | 001–003, Health/Trends context and decisions on goal semantics, schema and backup | Resolve goal types, periods and persistence/backup requirements. |
| [009 Daily recommendations](../specs/009-daily-recommendations.md) | Planned | Pending | 001, 003, 004 and available metric data from 005/006 | Define the versioned rules, eligibility and rationale. |
| [010 Intelligent notifications](../specs/010-intelligent-notifications.md) | Planned | Pending | 001/002 surfaces, 008 and/or 009, and a notification policy decision | Audit current notifications and resolve categories, opt-in, quiet hours and deduplication. |

## 007 slice 1 on 2026-12-11

The working diff on `22cdbea7` keeps Workout history and the existing start,
recording, pause, end and discard handlers. Live presentation distinguishes
unavailable HR and external sensor readings, GPS off and insufficient fixes,
and unavailable effort versus a calculated zero. The active snapshot format
and score calculation are preserved. The GPS flag records whether capture
started and carries no permission-denial reason.

Independent reviewer `review007` checked the application working diff and
verified the correction for unavailable and restored zero effort. Source-hygiene
and diff checks passed. Both Android resource tasks passed with all nine catalogs.
The aggregate Windows localization audit passed its Android checks and reported
existing Apple extra-locale baseline path mismatches. Apple catalogs match the base.

- AC-01 and AC-02 passed for the retained tracker. All four `PrimaryNavigationTest` checks passed on
  NOOP_Validation_API_34. Inspected unbonded history with visible Start,
  Devices and Add, and opened and dismissed the manual Add dialog.
  Dark theme, default text scale, empty history. Capture
  `android/captures/007/api34-unbonded-history.png`. The wearer also confirmed bonded Start, existing history and manual Add.
- AC-03 and AC-04 passed for the retained tracker. The final Full workout-focused JVM run passed
  102 tests. The final Demo build compiled and launched. The incremental JVM
  run initially lacked the generated Room schema snapshot directory. The rerun
  supplied the checked-in Room fixture in the build output and skipped only the
  snapshot copy task. The run did not include schema-oracle verification.
  The wearer confirmed live availability states, end and discard confirmations,
  one saved Strength summary and no history entry for the discarded Walking session.
- AC-05 passed on a physical paired WHOOP, as reported by the wearer on
  2026-12-11. The tested Full debug APK was `12.1.0-debug` (558),
  application ID `com.noop.whoop.debug`, built from the slice 1 working diff on
  `22cdbea7`. The wearer reported that all supplied checks passed, including
  pause/resume, navigation and background return, HR loss and reconnection,
  and GPS waiting and route readouts. Strap model, phone and Android version
  were not supplied.
- AC-06 through AC-09 pending their respective later slices.
- On 2026-12-12, verified a representative German workout-history export privately and added a synthetic test fixture. The same-minute collisions are covered by the proposed import identity changes in [the import contract](WORKOUT_ALPHA_IMPORT.md).

## 007 import schema on 2026-12-12

The wearer approved the Alpha Progression import schema. The working diff adds
Room 42→43 and GRDB v49 with source metadata and an import key for same-minute
sessions. Native session upsert, carry-forward and muscle counts retain their
existing scope. The shared schema oracle and generated Room 43 fixture cover
the new shape. Independent reviewer `review007` checked the working diff on
`6278e590`.

Matching SQL ran against SQLite for legacy rows, duplicate starts,
registry re-keying, metadata cascades and foreign-key integrity. All 23 focused
Android JVM tests passed, including upgrade, schema oracle and registry tests.
Swift XCTest execution remains pending on a host with Swift. The Android import
uses a stable source owner and reserves deterministic session IDs across the
database. Strength-plan storage remains pending its separate approval.

## 007 Android import on 2026-12-12

Workout now opens an offline Alpha Progression import preview and a separate
Strength history. Preview and cancel leave the database intact. Confirmation
rechecks import identities and saves the reviewed sessions, source metadata
and sets in one Room transaction. The new UI is Android-specific. Apple keeps
the matching schema and its native strength history behavior.

Fifteen focused JVM tests passed on Windows with JDK 17. Coverage includes
strict record boundaries, recorded set values, fixture timezone and identity,
same-minute workouts, a read-only preview, concurrent confirmations, rollback,
reopening history and database upgrade. KSP regenerated the Room schema before
the final run. All nine Android locale catalogs have matching format arguments.
The Full debug APK assembled. Reviewer `review007` checked the working diff on
`6278e590` and verified the parser recovery and history error handling fixes.

A local parser-only dry run of the representative export verified the German
dialect and warnings for blocks with no usable sets. It made no database
writes. Repository tests use the synthetic fixture.

The API 34 emulator initially timed out during launch. Physical-phone
verification on 2026-12-12 used the separate Demo debug package
`com.noop.whoop.demo.debug` on Samsung SM-S938B with Android 17, German
locale and Europe/Berlin selected. The tested application diff is the
uncommitted Feature 007 work on base `6278e590`.

- AC-06 passed on Android with the synthetic fixture. Confirmation saved
  two distinct workouts at the same recorded minute with five sets. The
  Alpha Progression source, start time, duration, custom exercise, reps,
  decimal kilograms and signed loads were visible. Both workouts survived
  stopping and relaunching Demo.
- AC-07 passed on Android. Cancel left the history empty before the first
  save. Reopening the same CSV after restart showed zero workouts to add
  and two already imported. Import was disabled and the history still held
  exactly two fixture workouts. A second synthetic CSV showed unsupported
  column, invalid set and empty workout warnings. Cancelling preserved the
  saved history. Transaction rollback and concurrent confirmation were
  covered by the focused JVM tests.
- The paired Full app was left alone. Capture
  `android/captures/007/phone-alpha-repeat-preview.png` shows the
  duplicate-only preview in the phone's dark theme.

## 001 validation

### Initial verification on API 37

The follow-up working diff resolves the mint foreground by comparing the accent fill luminance
against the crossover for black and white. Shared actions use a tokenized 48 dp minimum, readable
tertiary text, a visible focus border and wrapping labels. Existing partial-data notes use the new
state message. The connected-test lock entry pins the already used Kotlin standard-library version
for the Demo instrumentation runtime. No library was added.

An independent Codex reviewer (`review001`) inspected the working diff on base `e08bfedb` and
rechecked the fixes for light tertiary contrast, wrapped action labels and fixture preference
isolation. The remaining review finding was evidence for scaled layout and focus. The Compose
fixture now checks for visual overflow on a narrow layout. Device execution and focus validation
are required to close that criterion.

Local working tree on base `e08bfedb`. Coverage below reflects the checked-in spec and available
working-tree evidence. Independent review is pending.

| Criterion | Result | Evidence or next check |
|---|---|---|
| AC-01 Token use | Pass | Reviewed the shared button and state message against Palette, Metrics and NoopType. The focused token tests passed. |
| AC-02 Saved appearance and customization | Pending | Verified Dark, Light and System selections and Classic and Default chart selections through Demo Settings and read back the saved values. Complete the card and background rendering and relaunch checks. |
| AC-03 Shared components in both themes | Pending | Inspected seeded Demo Today in both themes. The shared state fixture still needs connected results. |
| AC-04 Accessibility | Blocked | Focused contrast tests passed. Connected semantics, 48 dp targets and wrapping assertions could not run because Espresso failed in setup. Existing Today tiles truncate some labels at 180%. Focus and live-update validation remain pending. |

On 2026-12-10, Windows/JDK 17, `Tools/android/Test.ps1 -Tests com.noop.ui.DesignFoundationTokensTest`
ran five tests. Four passed, including the appearance preference round-trip. The semantic foreground
contrast test measured 1.53:1 for `#F4F6F8` on `#69DDB8` against a 4.5:1 threshold.

`Tools/android/Build.ps1 -Flavor Both` assembled Full and Demo debug APKs successfully on JDK 17.
Gradle reported five tasks from cache and 50 up to date.

`Tools/android/Test.ps1 -Flavor Demo -Connected -TestClass com.noop.ui.DesignStateMessageTest`
selected the Pixel 10 Pro XL AVD (API 37). Gradle stopped before running tests because
`demoDebugAndroidTestRuntimeClasspath` resolved `kotlin-stdlib-common:1.9.24` outside its dependency
lock state.

The install and screenshot scripts passed a smoke check using an existing Demo debug APK on a
read-only Pixel 10 Pro XL AVD (API 37). The inspected Today screenshot is at
`android/captures/workflow-check/demo-smoke.png`. The current feature still needs both-theme,
preference and accessibility validation.

The final application diff passed six focused JVM tests on JDK 17 and Gradle 8.7. The KSP
schema export had to be regenerated explicitly before rerunning the focused test script.
The current Demo APK built and installed on the read-only Pixel 10 Pro XL AVD, API 37.
Inspected seeded Today captures in [dark](../android/captures/001/today-dark.png),
[light](../android/captures/001/today-light.png), and
[light at 180% font scale](../android/captures/001/today-light-180.png). The large-text capture
shows ellipsized labels in the existing Today metric tiles. These tiles were outside the
shared-component changes and the result does not establish a pass for the full accessibility audit.

The Demo instrumentation APK compiled and installed after adding the existing Kotlin standard
library to the Demo runtime lock and using DEX-compatible test method names. On API 37 all three
tests failed during Espresso initialization with `NoSuchMethodException: InputManager.getInstance`,
before their assertions. At the time only API 37 images were available.

### Follow-up verification on API 34

On 2026-12-10, the original revision `4a36d557` was verified on `origin/main`
at `6ccca050` after PR #2. The current working diff adds a pressed outline that
keeps enabled foreground and fill opaque, and a polite live region for discrete
state messages. Independent reviewer `review001` audited `e08bfedb..4a36d557`
and rechecked the three Android follow-up files. The review found destructive
action label contrast below 4.5:1 on press. The updated feedback resolved that
finding and retains a distinct pressed state when keyboard-focused with Reduce
Motion. The final source recheck reported no blocking findings.

| Criterion | Result | Evidence |
|---|---|---|
| AC-01 Token use | Pass | Reviewed shared actions and state messages against Palette, Metrics and NoopType. Token tests passed in the full JVM suite. |
| AC-02 Saved appearance and customization | Pass | Exercised Dark, Light, System and Classic/Default through Demo Settings across the two emulator runs. On API 34, saved Dark, Classic, 70% card opacity and day-cycle background off survived a force-stop and relaunch and rendered on seeded Today. System followed Android night mode in both directions. |
| AC-03 Shared components in both themes | Pass | Connected tests exercised the same state and action in both themes and every state type. Inspected seeded Dark and Light surfaces. |
| AC-04 Accessibility | Pass for Feature 001 shared components | API 34 tests verified labels, minimum 48 dp targets, 180% wrapping, keyboard Tab order, retained focus on state update, polite live-region semantics and opaque pressed fill. The test did not verify spoken TalkBack output. The large-text walkthrough reproduced clipped labels in the existing Today tiles. The light transparent-card scenario also exposed low-contrast legacy header text. Track those Today surfaces in 004. |

Windows, JDK 17 and Gradle 8.7. `Tools/android/Test.ps1` passed on the working
diff after regenerating the existing Room export with
`:app:kspFullDebugKotlin --rerun --no-build-cache`. The suite reported 6,757 cases,
including six existing fixture-dependent skips and zero failures or errors.
`Tools/android/Build.ps1 -Flavor Both` assembled both debug APKs.

Built `:app:assembleDemoDebugAndroidTest` and ran `DesignStateMessageTest` via
`adb -s emulator-5556 shell am instrument`. A separate AVD was already running,
so ADB targeted the disposable Pixel 6 API 34 validation AVD explicitly.
The three baseline tests and all five tests on the follow-up passed. No
dependency was added. Inspected seeded, offline Demo captures under
`android/captures/001/`, including `api34-dark-classic-card70-after.png` at 100%
and `api34-dark-card70-font180.png` at 180%. The System mode captures are
`api34-system-light.png` and `api34-system-dark.png` at 100%. No strap was used.

The shared foundation passed local verification. The reviewed follow-up was committed and pushed on
`codex/001-design-accessibility` at `f924b525`. PR #3 integrated the follow-up, and the user confirmed the Demo. The working
baseline for 002 is `d5ce778a` with `f924b525` in its ancestry. Feature 002 commits
and pushes require separate approval.

## 002 planning audit

On 2026-12-10, the working tree was clean before documentation edits.
`feature/001-design-foundation` and its local origin-tracking ref pointed at `4a36d557`.
At the initial audit, both local integration refs pointed at `e08bfedb`. A follow-up
fetch confirmed that `origin/main` advanced to `6ccca050` via PR #2 and contains
`4a36d557`. Local `main` was left in place. The follow-up accessibility changes were validated and integrated before 002 began.

The [002 plan](../specs/002-navigation.md#2026-12-10-android-implementation-plan) maps the
current graph, conditional entries and non-route surfaces to retained paths, and defines
Back, restoration and AC-01–AC-05 verification. The audit and test design can proceed
before 001 acceptance. The production shell and entry controls will use 001's accepted
tokens and shared actions. Review the accepted integration diff before implementing so
002 starts with the accepted foundation. The route audit changed only documentation.
The implementation and verification are recorded below.

## 002 implementation

On 2026-12-11, confirmed `f924b525` is an ancestor of `origin/main` at
`d5ce778a` and started `codex/002-navigation` in a separate checkout. The four
primary tabs share the existing NavHost. The Health landing opens the existing
monitor on demand. Today actions preserve Coach, Insights and More. Workout opens
the existing history and Start section. Existing recording and connection
owners remain activity-scoped.

### 002 verification on the working diff

| Criterion | Result | Evidence or remaining check |
|---|---|---|
| AC-01 Today is the default | Pass | Seeded Demo started on Today with Today selected. Terms and onboarding gates use the existing entry. |
| AC-02 Workout history and Start | Pass | Seeded Workout opened history. An empty Full fixture showed unavailable Start and manual Add. On the paired phone, Start opened the sport picker and the wearer completed and saved one session. |
| AC-03 Retained routes | Pass for navigation | Source audit matched all 39 enum entries to unique registrations. Walked all 26 grouped More destinations, Today contextual links, Settings calibration, Advanced export and Test Centre collector. Verified opt-in and consent entry points on API 34. |
| AC-04 Goals gated | Pass | The shared bar model and seeded Demo have exactly Today, Health, Workout and Trends. |
| AC-05 Back and restoration | Pass | Connected tests saved and restored independent branches and parameterized routes. In seeded Demo, switching Health → Trends → Health resumed Sleep. Back returned to Health and then to Today’s saved Insights route. Workout → Devices retained its tab through rotation and saved-task process death. Workout’s 30-day range survived a tab round trip. Back dismissed Add Workout. Workout search and Trends week survived restoration. A disabled restored Hydration route fell back to Health. The wearer confirmed the timer and WHOOP connection held through the physical navigation and lifecycle checks, and finishing produced one history entry. |

Windows and JDK 17. `Tools/android/Build.ps1 -Flavor Demo -AfterBranchSwitch`
completed. Demo and instrumentation APKs assembled, and all four
`PrimaryNavigationTest` cases passed on the disposable Pixel 6 API 34 AVD.
The focused Demo JVM run passed all 24 cases across the bottom bar, Coach
preference, More routes and preferences, Steps links and active-workout
persistence. A first cold launch during simultaneous builds and locale scans hit an Android
bind timeout. A clean relaunch opened the app and allowed the manual checks.

Inspected dark, 100% font-scale captures in the implementation checkout under
`android/captures/002/`: `api34-today.png`, `api34-health.png` and
`api34-workout-offline.png`. Verified the new string resources in all nine
Android language catalogs. The aggregate Windows localization audit also
reported existing Apple locale-baseline path mismatches. Apple resources are
identical to the integration base.

Independent reviewer `review001` inspected the working diff against
`d5ce778a`. Fixed the findings on Workout range initialization, the Trends
week clamp before history loads and selected tab contrast. Recheck found no
blocking source issues and identified the device verification still needed.

### Remaining 002 checks on 2026-12-11

- Full JVM regression passed on JDK 17. Gradle reported 6,752 cases, zero
  failures or errors, and the same six fixture-dependent skips recorded for 001.
  Both Full and Demo debug APKs assembled successfully.
- The Android-only localization comparison against `d5ce778a` found no new
  hardcoded copy, focus-locale gaps, or formatting errors.
- On the disposable API 34 emulator, all 26 grouped More destinations opened
  and returned with Back. Rhythm presented its existing consent gate.
  Settings → Steps estimate opened calibration. Settings → Advanced opened
  Self-hosted push with export off. Test Centre opened the 5/MG Raw Data
  Collector and Back returned to Test Centre. No capture or export ran.
- Back dismissed the Add Workout modal. Workout retained its 30-day range
  and a sport search across tab switches. The Today Start Workout shortcut
  opened history with a Devices child previously saved on the Workout branch.
  Today’s other quick actions opened the journal and Updates. Coach opened
  with its provider setup gate. An offline dummy key also allowed the
  nested Coach settings and Back path to be checked. The dummy key was removed.
  Seeded Steps and HRV opened their metric trends, and the opt-in Coupled
  card opened its contextual destination. The user confirmed the four-tab
  Demo on the Pixel.
- In a separate empty Full fixture on API 34, with Nearby Devices and
  notification permissions denied, Today still opened first. A blank Steps
  tile with a WHOOP 4.0 selected opened calibration. Workout showed empty
  history, unavailable Start, and manual Add. Back from Workout root returned
  to Today and Back from Today root returned to Android.
- On API 34, the reserved bar retained four readable labels, one selected
  state and 48 dp targets in Light at 180% font scale. Tab moved through
  Today, Health, Workout and Trends in order. Enter selected Trends. Coach
  was hidden when disabled. After saved-task process death, disabling the
  restored Hydration route returned to Health and Trends retained its prior
  week. Spoken TalkBack output was outside the headless check. Today’s legacy
  light-header contrast remains tracked in 004.
- Additional offline captures under `android/captures/002/` include
  `api34-light-reserved-font180.png`, `api34-self-hosted-push.png`,
  `api34-raw-data-collector.png`, `api34-updates.png`,
  `api34-coach-settings.png` and `api34-full-empty-workout.png` on API 34.

### Paired WHOOP acceptance on 2026-12-11

Installed the checked Full debug APK (`12.1.0-debug`, application ID
`com.noop.whoop.debug`) on a physical Samsung SM-S938B alongside the existing
NOOP Staging installation. The wearer confirmed these results:

- A bonded WHOOP enabled Start Workout. The existing sport picker opened,
  and Back dismissed it with the connection intact and no workout started.
- In one subsequent workout, the timer kept running and the WHOOP stayed
  connected while switching tabs, using Back, rotating, backgrounding and
  reopening the active workout from the navigation entry points.
- Finishing produced exactly one history entry.

This was a wearer-observed hardware walkthrough. No Bluetooth packet trace was
collected. The acceptance decision uses this hardware result together with the
JVM, build, connected and emulator evidence above.

## Updating this log

Update the feature row as work advances. Use `Planned`, `In progress`, `In review`, `Blocked` or
`Accepted` for implementation status. Add a validation section when implementation starts. For each
criterion, record Pass, Fail, Pending, Blocked or N/A, with a reason or link to evidence. Include
the date, branch and tested revision or working diff, commands and results, relevant emulator/API
or hardware, and independent review result. Record unresolved blockers and the next concrete
action in the feature row.
