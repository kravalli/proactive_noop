# Strength workouts in the live tracker

Proposed follow-up to [007](007-workout-tracker.md) for Android. The [screen sketches](../docs/strength-workout-sketches.html) use fictional data. The goal is to start once, work through the exercises, and finish with one workout in history.

## What exists today

[StartWorkoutSheet](../android/app/src/main/java/com/noop/ui/WorkoutStart.kt) starts the live tracker from Workout or Live. [LiveWorkoutScreen](../android/app/src/main/java/com/noop/ui/LiveWorkoutScreen.kt) already has elapsed time, live HR and the user's zone calculation. [StrengthPlans](../android/app/src/main/java/com/noop/ui/StrengthPlans.kt) opens a separate dialog. [LiftPlanStore](../android/app/src/main/java/com/noop/data/LiftPlanStore.kt) snapshots an ordered template, appends actual sets to a local draft and saves them transactionally. The [import contract](../docs/WORKOUT_ALPHA_IMPORT.md) keeps imported sessions in Strength history.

The two paths have different save rules. The live tracker can discard a short or unsampled session, while Lift Log can save actual sets without a strap. A combined workout must preserve those sets even when live metrics are unavailable. Keep recorded history and imported history accessible from Workout.

## Proposed interaction

**SW-01 · Start.** Select Strength in the existing picker. Offer **No plan** and **Choose plan**, then select one workout such as Upper A. Show the exercise count and a single Start action. No plan opens an empty workout with Add exercise. Starting from a template opens the same screen. Resume an existing session before offering a new one. Use the existing sport identity for Strength. Leave other activities on their current paths.

**SW-02 · Move between exercises.** Swipe horizontally through one full-width exercise at a time or tap a name in the horizontal exercise strip. Highlight the selected name and keep it visible as the page changes. Mark an exercise with a mint check when every set, including warm-ups, is complete. Empty exercises stay pending. Clear the check when a row becomes pending. Tap the position counter to manage the exercise list. Scroll sets vertically inside each page. Preserve edits, scroll position and the running rest timer across page changes. Add, remove or reorder exercises in the session. Use stable IDs so repeated exercises retain their own sets.

**SW-03 · Log sets.** Expand the template's set count into editable rows. Show warm-ups first, then numbered working sets. Each row has load, actual reps and a completion control. New plans use set counts without rep targets. Preserve existing stored targets for unchanged exercises. Add, remove, reorder, edit or undo a set during the workout. Allow manually defined warm-up rows in the template and in the current session. A pending row is a draft. Only explicitly completed rows become performance history. Confirm removal of completed work. Changes during training apply to the current session. After saving completed work once, offer a separate template update for structural changes only. Keep plan is the default and dismissal keeps the plan. Update plan applies the displayed changes to the originating workout template.

**SW-03c · Compare.** Use the ordered page identities and original targets saved in the existing active draft. Compare additions, removals, relative order and counts of working sets and warm-ups, including pending rows. Show positions and changed counts. Preserve existing rep, load, rest, catalog and alternative targets. New entries use set counts without logged weights or rep targets. Group temporary substitutions with their original exercise, including split pages. Freehand sessions, ordinary logging, notes, rest edits and substitutions alone produce no offer. Skip legacy drafts without a baseline and structures that cannot form a valid template.

**SW-03d · Save and recover.** Restore the baseline during an active workout after restart. Offer structural changes after a successful save, including a tracked workout with HR and no completed sets. A post-save offer is transient and expires on process death. Verify the plan membership, template name and ordered targets before offering and again inside the update transaction. A missing or changed template suppresses the offer or rejects the update. A failed update leaves the saved workout intact and reports the failure. No database or backup changes are required.

The three-dot menu beside the exercise name contains Add exercise, Rest settings, Pause or Resume, Finish and Discard. The empty workout offers Add exercise directly.

Center the set label vertically in its touch target. Right-align the weight and unit against the multiplication sign, left-align the rep count, and use equal spacing on both sides of ×. Align the separator across sets and verify short and decimal loads at larger font sizes.

**Logging layout · Option B.** Stack open rows vertically with a narrow set label, inline weight and reps, and a trailing completion control. Use **W** for warm-ups and numbers for working sets. Show values together, for example **60 kg × 8 reps**, with smaller unit labels. Keep weight and reps independently editable. Use an underlined entry prompt for missing values. Use the screen background throughout, with spacing between rows and no column headings or individual cell fills. Only the small, thin mint check at the end of a completed row changes color. Use a neutral open circle for pending sets. Both states have a 48 dp touch target and accessible labels for the set, action and completion state. Announce W as “Warm-up.” Allow wrapping at larger text sizes.

**SW-04 · Prefill weight.** For a working set, use the corresponding completed working set from the most recent prior workout for that exercise. If the ordinal is missing, use the last valid working load from that workout. Include eligible imported history. Show the previous date and source, and keep the planned target visible separately. With no prior load, use the explicit template target or leave the field blank. Warm-ups use their own targets. Preserve explicit edits, distinguish zero from missing, and honor the selected unit using the existing conversion path. Match by verified exercise identity, with explicit aliases for renamed or imported movements. Never transfer a load between alternatives by similarity.

**SW-05 · Rest.** Completing a set starts one countdown. Resolve duration in this order.

1. The individual exercise override, including an explicit Off.
2. The user's Light, Medium or Heavy category duration.
3. The user's general rest duration for an unclassified exercise.

Categories are user-assigned. An existing template rest value is the initial override for that exercise in that template. Show the selected exercise’s assigned category and effective duration or Off, identifying an individual override. Tap this summary to open Rest settings. Never infer a category from load or name. Center the countdown in a tinted box at the bottom of the workout. Tap the timer for −15 s and +15 s. Each adjustment shifts only the current deadline. On a foreground crossing of zero, flash the screen border with a subtle glow in the countdown green once for 450 ms. Suppress the flash for reduced motion, restoration and resume. Shortening through zero triggers the flash and extending into positive time rearms it. At zero switch to a gray box and count overtime as −0:01, −0:02 and so on. A new completion replaces the previous countdown. Unchecking any set preserves the adjusted deadline, owner and overtime. Rechecking starts a new rest. Removing the owning row or exercise clears rest. An edit or restored screen does not start another timer. Rest and overtime freeze with the workout pause control. Restore the frozen value or running deadline after backgrounding or restart. Keep the timer visible while changing exercises. Background alerts require a separate delivery decision.

**SW-06 · Alternatives.** Keep one workout position for the original exercise
and its ordered alternatives. Use the exercise chooser (SW-17a)
to switch in either direction. Resolve history, load and rest by exercise identity.
Keep completed sets under the exercise performed and in performed order.

**SW-07 · Notes.** Provide one Note action per exercise for this session. Show saved text inline and allow editing by tapping it. Retain existing workout notes in history. The logger has no reusable cue controls. Show the previous session note beside the previous performance. Preserve historical notes. Reuse existing session, set and imported exercise note fields where their meaning matches.

**SW-08 · History.** From an exercise, open its dated sessions with source, completed sets, weights, reps, warm-ups and notes. From Workout, open the complete session in performed order, including substitutions and notes. Support imported and native sessions, with a direct route between exercise history and the full workout. Return to the same draft and exercise after inspection. Use existing metric explanations for displayed statistics.

**SW-09 · Heart rate.** Place a compact HR readout in the upper-right header beside elapsed time. Show bpm, a numbered zone and its existing zone color, or “Zone 0” for a fresh reading below the first threshold. Use the current live source and profile zone model. When the signal is stale or unavailable, show its state and clear the current zone. Keep logging usable without a strap. At larger text sizes let the header wrap. Use Palette, Metrics, existing typography and 48 dp targets. Keep the timer and the active set accessible above the keyboard.

**SW-09a · Paused strength session.** Show Paused and Resume in the bottom timer area. Keep the set editor available and freeze both clocks. The HR badge uses the last live packet and expires after ten seconds without a reading. Paused time and paused samples remain excluded from the recorded workout. A valid completion of a pending set resumes the same workout once, including the final set. Editing, invalid input, undo and restoration leave the pause intact.

**SW-10 · Finish and recover.** Open the finish confirmation from the three-dot menu or automatically on checking the last pending set across all exercises. A successful check clears focus and dismisses the keyboard. Invalid input stays editable. Cancel keeps all checked sets and the running workout. Restoring a completed draft does not reopen the prompt. Preview completed sets and pending rows before finishing. Save completed work once. If no sets were completed, offer the existing live-only finish path when eligible, or discard. Keep the draft recoverable on failure. Confirm discard and clear the associated timer. Resume after navigation, rotation or process death with the same exercise, pending edits, completed sets and rest state.

**SW-11 · Offline exercise library.** Bundle a pinned, text-only snapshot of [Free Exercise DB](https://github.com/yuhonas/free-exercise-db) as a read-only Android asset. Use the [combined JSON](https://github.com/yuhonas/free-exercise-db/blob/main/dist/exercises.json) under the [Unlicense](https://github.com/yuhonas/free-exercise-db/blob/main/README.md). Record the upstream revision, source, license and integrity checksum. Include exercise IDs, names, written instructions, primary and secondary muscles, and equipment. Exclude images, image paths, videos and remote requests. Validate the snapshot before packaging. The catalog itself requires no database migration.

Reuse one picker for plan editing, adding exercises during a workout and choosing alternatives. Search by name and filter by muscle or equipment. Show existing local, imported and custom exercises alongside catalog results and retain custom entry. Open written instructions from the picker and active exercise, then return to the same selection or draft. Keep catalog names and instructions in their supplied language, with localized app controls. Preserve stable catalog identity and use explicit user-confirmed links for imported or renamed exercises. Never merge histories by similar names. If the asset cannot load, keep local search, custom entry and logging usable.

## Implementation sequence

1. **Resolve session ownership.** Trace the active tracker, Lift Log draft, history projection, backup and weekly goal counting. Propose a single stable session identity and an idempotent finish operation. Reuse the existing tracker for live metrics and Lift Log for sets. If both records exist, link explicitly and show one workout. Never infer identity from timestamps. Decide whether a qualifying strength-only session counts toward weekly goals before changing that contract.
2. **Build the shared start and logging flow.** Reuse the existing start sheet and template snapshot. Introduce the exercise pager, set rows and compact HR header. Route both launch points through the same active session. Keep a versioned recovery path for existing drafts.
3. **Add the offline picker, history and defaults.** Validate the catalog and reuse the picker across all three entry points. Resolve prior sets once per exercise from the scoped history. Test imported units, exercise aliases and partial sessions. Add notes, alternatives and warm-ups. Reuse existing fields first. Review any persistent additions for Room/GRDB parity, additive migration, backup and restoration before implementation.
4. **Add rest and validate.** Use a single clock and one active timer. Test category and exercise precedence, recreation, expiry, repeated completion and undo. Validate the combined session on a physical strap and the offline flow in seeded Demo.

### Android logger polish

The logger uses the existing Android draft and unit preferences. The following
checks refine SW-02, SW-03, SW-07 and SW-08 for the live screen.

| ID | Acceptance and verification |
| --- | --- |
| SW-02a | With nine exercises, open the list from the centered 7/9 between elapsed time and HR. Check the full title and trailing menu with a long German name. After merging pause, place Paused and Resume in a wrapping row below the header. Check both states with a long timer, unavailable HR, 200% font and the keyboard open. |
| SW-03a | Focus weight and reps in turn in light and dark themes. Only the active field has a tinted fill and visible cursor. Verify 48 dp targets, right alignment, spacing around ×, the minimal check and keyboard dismissal. Scroll through 15 sets. |
| SW-03b | Check blank, partial and precise inputs with both decimal separators, including edits in the middle. Verify identical kg and lb conversion in JVM tests. Compare prefilled, restored, plan and history weights against the US decimal point convention. Preserve existing precision and conversion rules. |
| SW-07a | Check one Note action per exercise. Tap the inline note, edit or clear it, and verify that the other exercises and existing workout notes are preserved. Reopen the draft and verify the single Note action. |

## Acceptance checks

| ID | Evidence required |
|---|---|
| SW-01, SW-02 | From both launch points, start with and without a plan. Swipe in both directions, use accessible controls and restore the active page after rotation. Verify existing non-strength starts. |
| SW-03c | Compare duplicate exercises, reordering, additions, removals, count changes, logging and substitutions in PlanChangeTest. Verify the numbered summary and both choices on seeded Demo. |
| SW-03d | Recover the draft, finish twice, then simulate a concurrent change, deletion and failed Room insert. Verify one saved session and unchanged targets on failure. Cancel finish and dismiss the offer independently. |
| SW-03, SW-04 | Start a three-set template with one warm-up. Verify W, inline units, independent edits and the trailing check as the only completion color. Check 48 dp controls and TalkBack state before and after undo. Verify prior per-set weights from a native and a German Alpha Progression import, including missing loads and explicit edits. Check the original template after finish. |
| SW-05a | Android 007 live logger ([FR-004](../docs/REQUIREMENTS.md)). Test undo, recheck, unrelated rows, Off, removal and draft round-trip with a controlled clock. Check navigation and workout pause in Demo. |
| SW-05b | Verify General, Light, Medium, Heavy, override and Off labels against the duration resolver. Open Rest settings from the summary in Demo. |
| SW-05c | Test expiry, both adjustments, reduced motion and resume with controlled ticks. Check the green border and gray overtime in Demo. |
| SW-06, SW-07 | Substitute before and after a completed set. Verify separate histories, independent loads, and session-only notes after restart. |
| SW-08, SW-10 | Check the last pending set out of order across two exercises. Verify keyboard dismissal, a single prompt, cancellation, and manual Finish. Verify history after plan deletion, interrupted save, repeated finish and discard. Confirm exactly one visible workout and the approved goal-counting behavior. Exercise the no-HR and short-session paths. |
| SW-09 | Check zone transitions and signal loss on a paired WHOOP. Inspect both themes, large text, TalkBack, keyboard and focus in Demo. |
| SW-11 | In airplane mode, search and filter the bundled catalog, open instructions and select an exercise from each entry point. Check custom entries, imported history, distinct same-name exercises, and recovery from an unreadable catalog. Verify the pinned source and license, absence of media and remote requests, and record the actual APK size delta for both debug flavors. |

Use the [development workflow](../docs/DEVELOPMENT.md) for focused checks, independent review, full Android regression, both debug builds and recorded evidence. Any shared data changes require migration, backup and parity verification.

## Exercise library and future work

Alpha Progression's [usage terms](https://alphaprogression.com/en/terms-of-service) grant private use of protected content. The [Alpha Progression guide](https://alphaprogression.com/en/blog/alpha-progression-guide) informs interaction patterns only. The current library uses Free Exercise DB text under SW-11. Demonstrations are future work subject to verified redistribution rights and license compatibility.

**SW-09b · Workout HR chart.** Extends [007 FR-02](007-workout-tracker.md) and SW-09 on Android. Tap HR, including when unavailable, to open a compact sheet. Use the header's profile zones and the active draft's recorded samples over wall time from start to now. Live readings during pause remain separate. Show an empty state before recording. Break the line across missing seconds and shade known pauses. Older snapshots lack completed pause positions. Exercise alignment and recommendations remain outside scope.

- SW-09b.1 · JVM checks cover session bounds, isolated readings, gaps, reconnect, long sessions and pause restoration. Check stale and fresh readings with the pause change integrated. Record only new live packet arrivals for strength sessions. Verify repeated equal readings, unrelated state changes during a dropout, reconnect and pre-resume packet rejection.
- SW-09b.2 · Verify in seeded Demo that opening and closing preserves the exercise, draft, rest countdown and recording. Check empty, dropout and paused states with TalkBack and large text.
- SW-09b.3 · On a paired strap, verify continued recording, live HR during pause, expiry and reconnection. Confirm the graph excludes paused readings and unrelated daily data.

## Implementation evidence

The Android feature checkout uses Room 45 and 46 with matching GRDB migrations 51 and 52. Completed lift records carry the optional workout key and strength details. The existing installation-local draft stores pending edits. The weekly goal reads the saved workout history.

| Criterion | Evidence and remaining work |
| --- | --- |
| SW-01 | Strength start offers a plan, freehand entry and draft resume. Both launch points need device verification. |
| SW-02 | The horizontal pager uses stable exercise IDs. Page and set edits need rotation and accessibility checks. |
| SW-03 | Option B rows support warm-ups, edits, completion and removal. Verify touch targets, wrapping and TalkBack. |
| SW-04 | Previous-load lookup uses exact names and catalog IDs. Explicit links passed the store test. Imported unit conversion and changes of display units need verification. |
| SW-05 | The draft stores a rest deadline and originating row. The revised timer retains the deadline through expiry. Verify gray overtime, the adjustment menu and settings across restart. |
| SW-06 | Substitution retains completed work and moves pending rows. Verify identity and independent defaults. |
| SW-07 | Workout and exercise notes are saved. Explicit history links passed the store test. |
| SW-08 | Exercise history opens full sessions. Verify linked history navigation and imported notes. |
| SW-09 | The live header uses the current BPM and profile zone. Verify signal freshness and layout on a paired device. |
| SW-10 | The JVM tests reopen the database and draft preferences, recover a warm-up, pending load and rest deadline, and finish twice. One linked workout counts once. The lift-only test saves sets without a workout row. Verify app process death and backup restoration. |
| SW-11 | The offline asset is packaged in both debug flavors. Verify picker behavior in airplane mode, explicit aliases, localization and accessibility. |

### Exercise catalog

The [pinned Free Exercise DB revision](https://github.com/yuhonas/free-exercise-db/tree/a304abf2afcf2d2e89db658431f2a1ae52b5ebf1) supplies [dist/exercises.json](https://github.com/yuhonas/free-exercise-db/blob/a304abf2afcf2d2e89db658431f2a1ae52b5ebf1/dist/exercises.json) under the [Unlicense](../docs/free-exercise-db-license.txt). The asset retains only ID, name, instructions, primary and secondary muscles and equipment. Validation found 897 unique IDs and no media references. Iron Cross and Side Jackknife have empty instruction lists upstream.

The 751,696-byte asset has SHA-256 AD9FE4F0CABFF6F17C1858B1AD0228E75D5B52B557DE8D578E70F84930BE36A8. The final paired debug builds measured a 67-byte increase in each signed APK. Full measured 37,598,035 bytes without the asset and 37,598,102 with it. Demo measured 37,592,783 bytes without it and 37,592,850 with it. The compressed payload grew by 206,706 bytes in each APK. An earlier build measured a 206,824-byte increase. The signed file size depends on packaging overhead, so the compressed entry is the more stable measure.

The Full debug JVM suite ran 6,810 tests with 6,804 passed, six skipped and zero failures on Microsoft JDK 17.0.21. Both debug flavors built. The shared schema oracle copies matched byte for byte. The emulator stopped at the first-run personal acknowledgments. A physical phone and paired strap were unavailable. Independent review, Swift execution and a backup round trip remain open.

### Android session exercise management

FR-004, SW-02, SW-03 and SW-06 depend on the live logger and its saved draft.

- SW-02-EX1. Drag a name after a long press or use Move up/down. Verify taps, pager swipes, rail scrolling and drag cancellation in Demo.
- SW-02-EX2. Move duplicate names repeatedly. Verify selection, checks, notes, substitutions, set IDs, targets and timer through draft and history reopen in LiftPlanStoreTest.
- SW-03-EX1. Remove from Workout options or Exercises. Verify cancellation, completed-work warning, timer ownership and last-page recovery in Demo and JVM tests. Select the next page or the preceding page at the end. Leave the template intact.

## Android strength workout follow-up

These checks refine [FR-004a](../docs/REQUIREMENTS.md) and supersede the
earlier independent rest clock. Use the existing NOOP design and preserve
the current workout, its history and the explicit plan-update choice.

- **SW-12 · Drag feedback.** After a long press, the exercise chip follows the
  finger and adjacent chips slide into the available space. Commit the order
  once on release. Cancellation restores the starting order. Preserve the active
  exercise, completed sets, timer ownership, edge scrolling, ordinary swipes and
  accessible move controls. Respect reduced motion.
- **SW-13 · Replace a prefilled weight.** On first tap into a prefilled load,
  select the entire value. Typing replaces it in one step. A second tap allows
  caret placement. Check 16.25 kg, comma input, pounds, empty input and recomposition.
- **SW-14 · Completion feedback.** Confine the visual press highlight to the
  completion circle, including the checked state. Keep the existing minimum
  48 dp touch target and accessible completion state.
- **SW-15 · Dismiss focus.** Tapping outside the active field clears focus and
  dismisses the keyboard. Keep the entered value and allow the same tap to
  activate its intended control. Check a blank area, another field, a checkmark,
  the timer and the HR sheet.
- **SW-16 · Pause both clocks.** Freeze remaining rest or overtime when the
  workout pauses. Replace the numeric rest display with Paused and a resume
  action in the bottom timer box. Keep the elapsed clock visible and frozen.
  When no rest is active, provide the same bottom resume control. Resume from
  the frozen value without a false expiry. Verify manual and set-triggered
  resume, repeated pauses, adjustments, backgrounding and draft restoration.
- **SW-17 · Define alternatives.** Expose Add or edit alternatives for every
  exercise, including an empty list. Reuse the picker and template editor.
  Support adding and removing alternatives during training, with explicit
  scope for session edits and future plan changes. Preserve completed sets,
  substitutions, local and catalog identities and existing history.
**SW-17a · Exercise chooser**

- **SW-17a.1 · Open.** Use a single mint swap icon beside the three-dot menu.
  The localized Alternatives action opens a scrollable bottom sheet even
  when the list is empty, so the first alternative can be added. Label the original
  A and the alternatives B, C and onward in plan order. Mark the active choice
  with text and a check. Keep the original available from every choice.
  Put a trash icon at the right of each card. Disable it for the original,
  active choice and choices with completed sets. Removing an alternative
  must leave the active exercise and its sets intact.
- **SW-17a.2 · Compare.** Show each name, set count, completed count and
  weight × reps by set. Distinguish planned targets, previous results and
  current entries. Leave unknown values blank. Use each exercise's own history
  and the current units. Dismissal leaves the selection and entries intact.
- **SW-17a.3 · Switch.** Tap a choice to return to the logger. Retain each
  exercise's pending edits, notes and completed sets. Only the remaining
  work transfers. Keep the current rest timer and its owner. Count each
  completed set once toward the shared workout position.
- **SW-17a.4 · Verify.** Switch A → B → C → A before logging and after a
  completed set on B. Reopen the draft and verify the active choice, each
  exercise's entries, order and timer. Confirm that substitution alone
  leaves the plan intact. Check duplicate names, long names and screen
  readers. Review draft persistence and backup implications before coding.

- **SW-18 · Rest expiry glow.** Use a soft green glow through all four rectangular corner tips with a rounded inward fade during the existing
  single 450 ms expiry flash. Keep the gray overtime state. Suppress the glow
  for reduced motion, paused time, restoration and background expiry. Check
  light and dark themes and both 15-second adjustments.
- **SW-19 · Long exercise names.** Prioritize the name in the picker. Allow
  natural wrapping and place the source label below the name. A mint book
  button beside each catalog result opens instructions without selecting the
  exercise. Use a localized accessibility label and a 48 dp touch target.
  Check the full name “Kneeling Cable Crunch With
  Alternating Oblique Twists” and long custom names in the picker, strip and
  live header. Verify narrow screens, large text and accessible full names.
