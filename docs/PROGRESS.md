# Proactive NOOP feature progress

Updated 2026-12-10. The [roadmap](ROADMAP.md) defines delivery order and dependencies. The specs
define acceptance. `Planned` means this log has no recorded implementation for the redesign feature.
Existing NOOP capabilities remain the baseline for each feature.

| Feature | Implementation | Validation | Blockers or dependencies | Next step |
|---|---|---|---|---|
| [001 Design foundation](../specs/001-design-foundation.md) | In review. Original revision merged | Full JVM suite and both debug builds passed. Five Compose tests passed on API 34. Seeded appearance relaunch verified. | Follow-up `f924b525` is on `origin/codex/001-design-accessibility` and awaits integration. | Integrate the reviewed follow-up before starting 002. |
| [002 Navigation](../specs/002-navigation.md) | Planned, route audit and implementation plan complete | Source inventory checked on `4a36d557`. AC-01–AC-05 pending implementation. | 001 follow-up integration. API 34 is available for connected assertions. 008 gates Goals. | After the validated 001 follow-up is integrated, start `codex/002-navigation` from the integration base and verify the four-tab save/restore behavior. |
| [003 Metric explanations](../specs/003-metric-explanations.md) | Planned | Pending | 001 and [metric catalog](METRIC_CATALOG.md) | Inventory displayed metrics and verify provenance and calculation references. |
| [004 Today dashboard](../specs/004-today-dashboard.md) | Planned | Pending | 001–003 | Map existing dashboard data and states to the spec. |
| [005 Health overview](../specs/005-health-overview.md) | Planned | Pending | 001–003 | Map existing detail routes, states and data sources. |
| [006 Trends](../specs/006-trends.md) | Planned | Pending | 001, navigation from 002, 003 and supported metric series | Inventory existing series and define fixture scenarios for sparse data. |
| [007 Workout tracker](../specs/007-workout-tracker.md) | Planned | Pending | 001–003 and Swift/Android parity audit | Reconcile [WORKOUT_PARITY.md](WORKOUT_PARITY.md) with the current source and confirm tracker scope. |
| [008 Goal tracking](../specs/008-goal-tracking.md) | Planned | Pending | 001–003, Health/Trends context and decisions on goal semantics, schema and backup | Resolve goal types, periods and persistence/backup requirements. |
| [009 Daily recommendations](../specs/009-daily-recommendations.md) | Planned | Pending | 001, 003, 004 and available metric data from 005/006 | Define the versioned rules, eligibility and rationale. |
| [010 Intelligent notifications](../specs/010-intelligent-notifications.md) | Planned | Pending | 001/002 surfaces, 008 and/or 009, and a notification policy decision | Audit current notifications and resolve categories, opt-in, quiet hours and deduplication. |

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
`codex/001-design-accessibility` at `f924b525`. It awaits integration before
Feature 002 implementation. Feature 002 commits and pushes require separate approval.

## 002 planning audit

On 2026-12-10, the working tree was clean before documentation edits.
`feature/001-design-foundation` and its local origin-tracking ref pointed at `4a36d557`.
At the initial audit, both local integration refs pointed at `e08bfedb`. A follow-up
fetch confirmed that `origin/main` advanced to `6ccca050` via PR #2 and contains
`4a36d557`. Local `main` was left in place. The follow-up accessibility changes
require validation and integration before 002 begins.

The [002 plan](../specs/002-navigation.md#2026-12-10-android-implementation-plan) maps the
current graph, conditional entries and non-route surfaces to retained paths, and defines
Back, restoration and AC-01–AC-05 verification. The audit and test design can proceed
before 001 acceptance. The production shell and entry controls will use 001's accepted
tokens and shared actions. Review the accepted integration diff before implementing so
002 starts with the accepted foundation. The route audit changed only documentation.
No 002 application work or acceptance tests have started.

## Updating this log

Update the feature row as work advances. Use `Planned`, `In progress`, `In review`, `Blocked` or
`Accepted` for implementation status. Add a validation section when implementation starts. For each
criterion, record Pass, Fail, Pending, Blocked or N/A, with a reason or link to evidence. Include
the date, branch and tested revision or working diff, commands and results, relevant emulator/API
or hardware, and independent review result. Record unresolved blockers and the next concrete
action in the feature row.
