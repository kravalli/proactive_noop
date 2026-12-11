# Proactive NOOP feature progress

Updated 2026-12-11. The [roadmap](ROADMAP.md) defines delivery order and dependencies. The specs
define acceptance. `Planned` means this log has no recorded implementation for the redesign feature.
Existing NOOP capabilities remain the baseline for each feature.

| Feature | Implementation | Validation | Blockers or dependencies | Next step |
|---|---|---|---|---|
| [001 Design foundation](../specs/001-design-foundation.md) | Accepted and integrated on `main` | Full JVM suite and both debug builds passed. Five Compose tests passed on API 34. Seeded appearance relaunch verified and Demo approved. | Legacy Today visual issues are tracked in 004. | Use the integrated foundation for 002. |
| [002 Navigation](../specs/002-navigation.md) | Accepted | Full JVM suite, both debug APKs, connected tests, emulator walkthrough and physical paired WHOOP checks passed. | Feature 008 gates Goals. | Use the four-tab shell for the dependent features. |
| [003 Metric explanations](../specs/003-metric-explanations.md) | Slice 1 registry and shared sheet implemented on `codex/003-metric-explanations` | Slice 1 verification below. AC-01–AC-04 pending feature-wide verification. | 001 and 002 integrated. | Bind Today and Health to the registry and sheet in slice 2. |
| [004 Today dashboard](../specs/004-today-dashboard.md) | Planned | Pending | 001–003 | Map existing dashboard data and states to the spec. |
| [005 Health overview](../specs/005-health-overview.md) | Passive Android landing slice implemented on `codex/005-health-overview` | Full JVM suite and both debug builds passed. Four navigation tests and the seeded live-route walkthrough passed on API 34. Vital Signs date reset documented below. Full feature acceptance pending. | 001/002 integrated. Numeric summaries depend on Feature 003. | Bind approved labeled explanation actions and source-backed summaries after 003 integrates. |
| [006 Trends](../specs/006-trends.md) | Planned | Pending | 001, navigation from 002, 003 and supported metric series | Inventory existing series and define fixture scenarios for sparse data. |
| [007 Workout tracker](../specs/007-workout-tracker.md) | Planned | Pending | 001–003 and Swift/Android parity audit | Reconcile [WORKOUT_PARITY.md](WORKOUT_PARITY.md) with the current source and confirm tracker scope. |
| [008 Goal tracking](../specs/008-goal-tracking.md) | Planned | Pending | 001–003, Health/Trends context and decisions on goal semantics, schema and backup | Resolve goal types, periods and persistence/backup requirements. |
| [009 Daily recommendations](../specs/009-daily-recommendations.md) | Planned | Pending | 001, 003, 004 and available metric data from 005/006 | Define the versioned rules, eligibility and rationale. |
| [010 Intelligent notifications](../specs/010-intelligent-notifications.md) | Planned | Pending | 001/002 surfaces, 008 and/or 009, and a notification policy decision | Audit current notifications and resolve categories, opt-in, quiet hours and deduplication. |

## 003 planning on 2026-12-11

Audited Windows checkout `main` at `22cdbea7`, matching the local
`origin/main` reference. PR #5 integrated the four-tab navigation from `e02bea52`.
The pre-existing Feature 002 progress edits were preserved. The
[Android metric audit](METRIC_EXPLANATIONS_AUDIT.md) identifies current entry
points, value owners and unsupported attribution. The [spec](../specs/003-metric-explanations.md)
records implementation slices and verification for each criterion.
AC-01 through AC-04 and independent implementation review are pending.
No application changes, builds, emulator checks, commits or pushes in this phase.

### 003 slice 1 on 2026-12-11

The Android UI registry defines stable IDs with Android resource-backed explanation
copy and supports method evidence, source, period, units, baseline and availability
independently. The shared modal provides a scrollable explanation, a 48 dp information
action and input-focus restoration to the opening instance. English is the fallback
resource set for this slice. Production screen bindings follow in slices 2 and 3.

Independent reviewer `review003` examined the working diff on base `22cdbea7`.
The 30-day steps ID now matches the audit, and the formatted reading and the unit or
scale render independently. Production coverage, real-record integration and TalkBack
focus remain feature-wide verification items.

Source hygiene and whitespace checks passed. All 196 explanation resource IDs
are unique and referenced. The Android i18n checks passed. The unmodified full
i18n command on Windows reported Apple locale baseline mismatches because its
catalog path keys used Windows separators. The complete audit passed with the
catalog path keys normalized to POSIX separators in memory. This slice changes
no Apple catalogs or audit code.

On Windows with JDK 17, the three targeted JVM tests passed. The full Full debug
JVM suite passed with 6,755 cases, including six existing skips and zero failures
or errors. Full and Demo debug APKs and the Demo instrumentation APK assembled. The targeted
`MetricExplanationSheetTest` passed on the API 34 validation emulator. It verified
the 48 dp information target, imported/stale and missing wording, and keyboard
focus restoration to each distinct opener after Close and system Back. The final
focus implementation waits for Android window focus without a frame-clock call.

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

## 005 passive Android landing on 2026-12-11

Implemented the initial navigation slice on `codex/005-health-overview` from
`main` at `22cdbea7`. The Health landing uses the existing scrollable scaffold
and opens Vital Signs through its existing destination. Health Monitor,
Sleep, Stress and the Hydration opt-in were retained.

On Windows with JDK 17, the Demo debug APK and its instrumentation APK built.
All four `PrimaryNavigationTest` cases passed on the API 34 validation
emulator, including callbacks for both vital destinations and the existing
Hydration preference behavior. App and test APK installation targeted only
that emulator. This covers the passive slice's launcher checks for AC-01 and
AC-02. Full fixture and accessibility checks, AC-03
and AC-04 remain open for feature acceptance. The approved treatment is a
labeled text explanation action after Feature 003 integrates.

### Seeded Demo real-route walkthrough

On 2026-12-11, walked the installed Demo debug app on
`NOOP_Validation_API_34` (1080 × 2400 pixels, English). The seed had
historical sleep, stress and vital records and no current-day vital snapshot.

- **AC-01, passive launcher paths:** Sleep and Stress opened their existing
  screens. With Hydration off, Health linked to Settings. Turning on
  Hydration tracking there and pressing system Back exposed the Hydration
  launcher. It opened the existing empty daily log and Back returned to Health.
- **AC-02, retained routes and Back:** Sleep, Stress, Vital Signs and Health
  Monitor each returned to Health with system Back. Back from Health returned
  to Today. Vital Signs initially reported missing data for Today. Yesterday
  exposed the seeded readings. HRV opened its history, including a 76 ms
  reading dated 10 December with Whoop attribution. Back returned to Vital
  Signs and reset its date selection to Today. The existing screen stores the
  selected day in composition-local state. The Feature 005 diff leaves that
  detail behavior intact.
- **Appearance:** Visually inspected the Health landing in dark and light at
  100% and 180% Android font scale. With Hydration enabled, all five launchers
  and the bottom navigation labels remained readable and free of clipping or
  overlap on this display. At 180%, verified opening Health Monitor in light
  and Vital Signs in dark, and Back to Health in both. The dark 100% capture
  also records the Hydration-disabled Settings affordance.
- Captures under `android/captures/005/` include `health-dark-100.png`,
  `health-dark-100-hydration-enabled.png`, `health-light-100.png`,
  `health-light-180.png` and `health-dark-180.png`. Restored the emulator's
  original dark mode and 100% font scale. Hydration remains enabled in Demo.

Summary values, their labeled text explanations, AC-03 and the full AC-04
fixture matrix remain pending Feature 003 integration. This walkthrough made
no application changes.

### Passive slice regression gate

On 2026-12-11, `Tools/android/Test.ps1 -Flavor Full` passed on Windows
with JDK 17. Gradle reported 6,752 JVM cases, with six skipped and zero
failures or errors. `Tools/android/Build.ps1 -Flavor Both` assembled
Full and Demo debug APKs successfully.
