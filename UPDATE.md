# GlyphTunes update

Copy these files over your repo, then delete:
`shared/src/commonMain/kotlin/com/metrolist/shared/ui/screens/SupportPrompt.kt`

**Not compiled or tested.** Build with Android Studio or `./gradlew :androidApp:assembleDebug`.

## Changes
- Support popup removed. Upstream contributors, Discord/Telegram and project links removed or pointed at your repo. Visible "Metrolist" names are now GlyphTunes, including translations.
- Swiping: the next cover is drawn as a record from the start, so it no longer shows as a square first.
- "Colors from song artwork" and "Palette style" replaced by **Signal color** and **Record artwork**.
- Dark mode: neutral charcoal surfaces; pure black keeps card edges visible.
- Launcher icon and placeholder logo now use the in-app note, smaller.
- Widgets: app palette, Doto dot font, double-line frame, grooved default art.
- **Camera Glyph (Beta)** (Android 10+, Appearance settings): ring around the camera, dot below, drop-down mini player. Needs "Display over other apps". It runs while the playback service is alive, in portrait only.
- Slightly softer entry and press animations.
- Share links for Listen Together are now `glyphtunes://listen-together/CODE`. Old metrolist.cc links no longer open the app.

## Left as is, on purpose
- Package names, app ID and data folders (renaming would break updates and lose user data).
- Licence, copyright headers and one credit line in About (GPL-3.0 expects attribution).
- MetrolistGroup libraries and the remote player config (playback depends on them).
- Desktop installer name and some internal desktop labels.
- The Discord application ID: create your own in the Discord developer portal, or Discord may still show the old app name.
- Your in-app updater now reads GitHub releases from DinukDeSilva1/GlyphTunes.
