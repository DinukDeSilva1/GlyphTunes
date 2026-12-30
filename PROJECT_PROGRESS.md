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

## Reskin pass, 27 Dec 2026 (not compiled or tested)
- White Glyph Day theme by default.
- Dot-matrix headings; new dot logo with red signal dot; holiday hat, snow and fireworks removed.
- Dot-ring loader replaces simple loading spinners; flower and scalloped shapes are now circles.
- Dot-style notification icon.

### Not done yet
- Layout redesign of Home, player (disc artwork), Library, playlists, navigation bar.
- Spinners with custom options, home-screen widgets, onboarding layout.

### Next
Build, fix `e:` errors, then redesign the player and Home layouts from the Glyph Day web app.

## Shapes and search pass (not compiled or tested)
- Artist pictures and current-song artwork no longer use wavy shapes.
- Large headings on all screens use the dot-matrix font.
- Search top-result card: blurred artwork removed, flat plate with hairline border.

## Player and navigation pass (not compiled or tested)
- Player artwork sits in a grooved round disc.
- Bottom navigation is a rounded plate with a hairline border.

### Still the old layouts
Home, Library, playlists, player controls arrangement, widgets, onboarding.

## Rows and covers pass (not compiled or tested)
- Song rows are separate bordered plates; covers have hairline frames.
- Home, Library and playlist screen structure is unchanged.

## Circled fixes pass, 27 Dec 2026 (not compiled or tested)
- New player dock replaces the bottom button row (phone).
- Search prompt says GlyphTunes.
- Licence line removed from account menu; credit stays in About.

## Motion and Home pass (not compiled or tested)
- Screen changes slide and fade; speed dial tiles shrink on touch; Home title fades in.
- Speed dial tiles have rounded plates and white caption labels; mini player is a flat plate.
### Still the old layouts
Library, playlists, widgets, onboarding, rest of Home.

## Home, cards, widgets and onboarding pass (not compiled or tested)
- Home: two-line greeting with day name; centred disc now-playing card; bordered chips.
- Grid cards (Library, playlists, shelves) are bordered plates. Widgets have hairline borders. Onboarding shows the dot mark.
- Not restructured: Library list and header, playlist header, widget and onboarding layouts.

## Nothing (3a) pass (not compiled or tested)
- Backdrop, new bottom bar, outlined mini player, round floating buttons, light splash, shorter startup wait.
- CI build is no longer debuggable (smoother). Sleep timer countdown restored in dock.

## Library, playlist, onboarding and widget pass (not compiled or tested)
- Library header plate and bordered list rows; playlist header plate with ringed round cover.
- Onboarding centred with step dots and dot-matrix titles. Widgets: monospace titles, rounder cards (arrangement unchanged).

## Glyph lights and playback fixes, 27 Dec 2026 (not compiled or tested)
- Home: floating shuffle/recognition dock replaced by two buttons under the now-playing card.
- Home now-playing card: record inside a ring of dots that shows song progress.
- Queue bottom bar restyled (bordered pill, round buttons, filled when active).
- About: creator is shown as a name only; profile link removed.
- Outline Glyph (Beta) rebuilt: 72 segments around the player, beat-driven, dark on light themes, white on dark.
- New setting Glyph Up (Beta): glowing outlines on discs, cards, bars and buttons.
- Fix (untested): stream cut short no longer skips to the next song; it reloads once from the same point.
- Fix (untested): progress bar stops at most 1.5 s after playback stops reporting progress.

### To test
- Weak network / switch Wi-Fi to mobile data mid-song: no unexpected skip, bar stops with the audio.
- Both beta switches in Settings > Appearance, in light and dark themes.
- If the beat lights stay still, turn off audio offload (the audio is not analysed while offloaded).

## Border, camera glyph and friends pass (not compiled or tested)
- Outline Glyph frame is solid to the screen edges; the opening player takes its shape; the playlist covers it.
- Camera mini player follows the theme; dot hides over the full player and follows the signal color.
- Overlay permission is asked when the Camera Glyph switch is turned on.
- Friends: send albums, copy code, empty states.
- Debug APK is now minified with R8. If the build fails at a `minify` task, remove `isMinifyEnabled` and `proguardFiles` under `debug`.

## UI redesign pass (2026-12-29)
- Home resume card: dot-matrix progress dial
- Playlist/album info: centered liner sheet with stat tiles
- Up Next: squared control deck with red lamps, dotted tracklist
- Home ring now matches the camera Glyph; dot-grid card; Glyph volume bar, menu keys and account menu restyled
- GlyphMix (beta) switch in the song menu: beat, tempo and key matched transitions on any queue, with eased artwork and title

## App updates
- Checks on every fresh start and every 15 minutes while running, and prompts when a newer release exists.
- A release only exists after a successful "Build GlyphTunes" run on main.
- Installs that predate the updater, or use another signing key, need one manual reinstall of GlyphTunes.apk.
- Keep the workflow signing key: ticking new_key forces everyone to reinstall.

## 29 Dec: friends inbox, message popup, Glyph Ring setup, queue keys (not compiled)
- Popup only while the music service is running.

## 30 Dec: phone chat wire, desktop startup and motion (not compiled)
- Chat: centre wire on every width; cards scale with the screen.
- Desktop: a second launch ends a stuck earlier process (30 s or older) that shows no window.
- Desktop: smoother song bar; Glyph Bar window is no longer reshaped every frame.
- Desktop Outline Glyph: fits window corners and shows song progress around the edge.
