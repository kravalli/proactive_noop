# Android workout feedback implementation prompts

See [FR-004a](REQUIREMENTS.md) and [SW-12 through SW-19](../specs/007-strength-workout-concept.md) for the Android strength workout requirements. The following tasks summarize the feedback and validation scope.

Task 1 — SW-16 and SW-18. Fix the workout pause and rest countdown together. The screenshot shows 24:06 paused with 0:55 rest still counting down. Freeze both clocks, move Paused and Resume to the bottom timer in place of the changing value, and preserve fresh live HR and the existing valid-set auto-resume. Make the expiry glow follow the existing one-shot flash and quiet-motion rules. Test background/restore, overtime, manual adjustments and pause at the deadline. Reuse existing timing state and request approval before any new persistence contract.

Task 2 — SW-13, SW-14 and SW-15. Select all on first tap of a prefilled weight, keep subsequent caret editing, confine the press visual to the completion circle while keeping the full hit area, and clear focus when tapping elsewhere without swallowing the action. Validate 16.25 kg, comma input, the keyboard and checkmark.

Task 3 — SW-12 and SW-19. Animate the dragged chip under the finger and let neighbors slide to make room. Preserve release/cancel, edge scroll, normal swipes, stable selection and reduced motion. Wrap long picker names and place a book icon beside each catalog result. Check the exact long catalog name in SW-19, German, small screens and enlarged text.

Task 4 — SW-17. Use a single swap icon beside the exercise menu to open the chooser, including when empty. Compare alternatives, switch back and remove unused choices via the trash icon. Keep Note as the sole exercise note control. Reuse existing identity, picker and substitution rules. Keep session edits local unless the user explicitly accepts a plan update. Verify duplicate names, completed sets and restoration. Ask before changing schema or backup contracts.

Use existing design tokens and localized resources. Run targeted tests per task, then the full Android JVM suite, both debug builds, the localization audit against origin/main and seeded Demo device checks. Obtain independent review of the actual diff and record evidence by ID in docs/PROGRESS.md. Report any remaining physical or accessibility checks. Ask before installing on the phone, committing or pushing.