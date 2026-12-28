# MedKit design system

## Color and hierarchy

Theme.kt defines both Material 3 color schemes, including inverse surfaces, container elevations and foreground pairs. The app follows system appearance unless the user chooses light or dark. Color roles are stable across devices. Use primary for actions, primaryContainer for the selected tab and date controls, tertiaryContainer for stock and expiry warnings, and errorContainer for critical conditions. Pair warnings with icons and readable labels. A profile color is personal decoration only.

Use PageTitle for page identity, Heading for named groups and Hint for secondary details. Keep form labels, content and body text start-aligned. Center empty states and statistics. Use scalable Material typography. Keep navigation titles short in Russian and review other languages at large text sizes.

## Layout

Use Gap.xs, sm, md, base, lg and xl for 4, 8, 12, 16, 24 and 32 dp. Pages use 16 dp outer gutters, 12 dp vertical spacing and a centered 760 dp content limit. Panels have 24 dp corners, thin outlineVariant borders and 16 dp insets. Keep system insets in the enclosing scaffold and consume them before applying IME padding. Screen content may scroll vertically. Quick filters scroll horizontally. Use stable IDs for lazy inventory, intake and shopping entries.

## Controls

* Action is the high-emphasis button. Link supports secondary actions. Use the error foreground for destructive controls.
* EmptyState accepts an icon, title, explanation and optional action. Distinguish an empty cabinet from a filter with no matches.
* Use field for editable text and pick for constrained choices. Label required fields, validate input before dispatch and preserve domain checks at the transaction boundary.
* Use Confirmation for short decisions, bottom sheets for compact edits and full-window editors for medication, package and course data. Editors keep confirmation outside the scrollable body. The top close action dismisses a full editor. Guard against duplicate submissions.
* Settings use grouped ListItem rows and independent destinations. Overflow actions keep destructive commands separate from normal editing. Password prompts appear only after choosing an archive operation.

## Verification

Run the ComposeFlowTest and LayoutTest suites with testDebugUnitTest. LayoutTest renders empty states into app/build/reports/screens using Robolectric native graphics. Use disposable data on hardware for keyboard, gesture navigation, TalkBack and real system file picker checks. Keep medical data out of screenshots and version control.

## Adaptive rules

The dashboard uses five equal metrics when at least 520 dp are available after accounting for font scale. The standard phone layout uses two rows of two and three metrics. Below 296 effective dp the layout switches to icon, label and count rows. This preserves longer labels without breaking words. Tab labels cap growth to fit five equal destinations, while page titles and body text follow the system scale.

Medication, package and course editors are Navigation Compose destinations in the activity scaffold. Consume scaffold padding before applying the remaining IME inset. Keep the title and submit row outside the weighted scroll region. Short forms use sheets. Use a calendar, month and year selectors or a time picker instead of entering storage formats. Required fields use an asterisk. Show errors after editing or attempted submission.

Present one stock balance with separate expiry warnings. The package selector records consumption and does not recommend a product. Unknown deadlines never imply safety. The dashboard groups warnings per medicine and limits the initial list to three. Newly created references are independent records selected in the open draft.

## 0.3.3 daily navigation

Home places the next dose ahead of inventory metrics. The empty state exposes the first applicable creation action. Medicine details pass the active medicine ID to existing editors. The selected date stays distinct from the return-to-today control. On tutorial permission pages the grant action is filled and deferral outlined. The skip action remains available. When no grant is needed the primary action advances.
