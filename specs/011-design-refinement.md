# 011 — Android design system refinement

## Objective and scope

Apply the approved grey and teal treatment to shared Compose components under
[FR-002 and FR-003](../docs/REQUIREMENTS.md) and [PD-13](../docs/DECISIONS.md).
Build on 001–003 and the integrated five-tab UI. Users should recognize the same
actions, selections and measurements across destinations. Use the existing
[design system](../docs/DESIGN_SYSTEM.md), PaletteTokens, Palette, Metrics,
NoopType, Components and shared chart/navigation presentation. Preserve routes,
data, eligibility, accessibility and preferences. Screen restructuring, logger
tables, guidance copy, new assets, BLE, analytics and persistence are out of scope.

## Acceptance and verification

- AC-01 — Check shared palette roles and compare Today and Trends HRV in Demo.
  Use teal for HRV and brand actions, violet for Rest, blue for Effort and amber
  for Stress. Retain recovery bands and distinguish destructive actions.
- AC-02 — Check shared shape tokens and inspect cards, buttons, filters and
  navigation. Use 12 dp cards, 10 dp actions, 1 dp borders, 16 dp gutters,
  8–12 dp gaps and flat selected fills. Retain 48 dp targets and tabular values.
- AC-03 — Compare dark captures with the approved preview. Use a static teal
  halo on teal elements. Initial implementation target is 4 dp at 10% opacity,
  with 2 dp at 6% for text. These are tuning assumptions. Check sharp labels,
  no accumulated glow, no new blue accents and flat light-mode treatments.
- AC-04 — Exercise saved appearance, chart, card and navigation options after
  relaunch. Check both themes, enlarged text, focus, reduced motion and disabled
  states. Verify contrast and clear selection independently of color.
- AC-05 — Run focused token and component tests, full JVM regression, both debug
  builds and applicable Demo instrumentation. Inspect seeded screenshots across
  all five tabs and Settings. Record independent diff review, results per criterion
  and evidence in PROGRESS.md before acceptance.
