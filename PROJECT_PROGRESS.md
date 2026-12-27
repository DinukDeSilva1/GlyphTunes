# GlyphTunes: project progress

## Overview
Redesign of Metrolist (GPL-3.0) in the Glyph Day / Nothing phone style. UI changes only, unless agreed.

## Status
- Update 1 (colours, fonts, shapes, name): built and installed.
- Update 6 (includes 2 to 5): **not yet compiled or tested**.
  - Glyph progress bar, Doto player times, plate-shaped player buttons.
  - Mini-player plate with segmented ring; lit strip under selected tab.
  - Song rows: hairlines, lit groove on the current song.
  - Dot-matrix launcher icon and in-app logo.
  - "Metrolist" app text renamed; credits and licences kept.
  - Circular transport buttons, time-of-day Home greeting, all launcher icons replaced.
  - Visible "Metrolist" labels in code renamed; TV banner replaced. Changed Kotlin files pass a syntax check (not a compile).
  - Upstream in-app updater disabled (`UPDATER_ENABLED=false`).

## Still to do
- Added in Update 6: Home resume card, Library heading.
- Remaining: full Library layout, playlist screens, player bottom row.
- Dotted loading indicator, history heat dots, circuit traces.
- Icon picker names, playlist screens and some internal names still say or look like Metrolist.
- "Better connectivity": meaning to be confirmed by owner.

## Notes
- Build: GitHub Actions, "Build GlyphTunes", fork DinukDeSilva1/GlyphTunes.
- Design reference: DESIGN_SYSTEM.md.

## Kept on purpose
- GPL-3.0 licence, credits and copyright notices (required to share the app).
- Internal package names and application ID (`com.metrolist.*`); not shown in the app's screens. Changing them risks breaking the build and sign-in.

## Next step
Upload Update 6, build, fix `e:` errors, then device test before more changes.
