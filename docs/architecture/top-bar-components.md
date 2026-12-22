# Top bar components

## CrystalShellActivity

The Shell uses `activity_crystal_shell.xml`, which includes
`view_crystal_top_bar_glass.xml`. This is the Shell-specific source of truth
for the 64dp top bar, capsule, focus states and branding.

Its navigation IDs are:

- `navHome`
- `navTv`
- `navMovies`
- `navSeries`
- `btnSearch`
- `tvClock`

`CrystalShellActivity` binds the four navigation tabs and search control by
these IDs. D-pad links are assigned in code to the Shell tabs, Hero actions and
catalog tray. The glass XML intentionally has no static `nextFocus*` chain:
the runtime destinations depend on the active Shell tab and Hero visibility.

## Other screens

`CrystalTopBarView` remains a separate reusable wrapper that inflates
`view_crystal_top_bar.xml`. It is retained for screens outside the new Shell
and keeps its established IDs, including `navInicio`, `navFilmes`,
`btnBarSearch`, `btnBarProfile` and `tvBarClock`.

The two components coexist because they serve different layout generations
and focus contracts. They are not interchangeable: changing IDs globally or
merging the layouts would break existing bindings and could leave D-pad targets
pointing to views that are not present in the active hierarchy.

## Legacy overlay

`view_crystal_top_bar_overlay.xml` is a separate legacy layout with its own
local focus chain (`navSearch`, `navInicio`, `navTv`, `navFilmes`,
`navSeries`, `btnBarProfile`). It is not included by
`activity_crystal_shell.xml`; do not copy its `nextFocus*` references into
the glass Shell. Keep it isolated until its remaining consumers are explicitly
audited.

## Maintenance rules

- Keep the glass layout as the only top-bar include in
  `activity_crystal_shell.xml`.
- Keep `CrystalTopBarView` and `view_crystal_top_bar.xml` for their existing
  non-Shell consumers.
- Audit each layout's actual inflated hierarchy before changing or renaming
  navigation IDs.
- Keep Shell D-pad destinations in `CrystalShellActivity`, where visibility
  and active-tab state are known.
