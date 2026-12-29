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


## Desktop parity and Windows installer update

### Changes in this update
- Moved the fixed GlyphTunes light/dark color schemes into shared code so Android and desktop use the same palette values.
- Updated desktop theme composition to use the same palette, Material 3 shapes and standard motion scheme as Android. Desktop now bundles the same Instrument Sans body font and Doto display font used by Android; user-selected desktop fonts still take precedence.
- Fixed the native desktop packaging workflow so its package path is exported to later smoke-test and upload steps.
- Switched the GlyphTunes Windows setup workflow to build from the existing Windows x64 Native Image package instead of shipping a full bundled JVM runtime in the installer. The portable native package remains separate; only the installer staging copy renames `Metrolist.exe` to `GlyphTunes.exe`.
- Increased Inno Setup compression to `lzma2/ultra64`. The workflow records the resulting installer size and reports whether the 40 MB target was met; it does not remove codecs or application features to force a number.

### Verification status
- Not built or run in this environment. The Windows Native Image build, Inno Setup packaging, installer installation/upgrade test and first-launch timing still require the Windows CI runner.
- The 40 MB target is not guaranteed until the generated installer is measured. Native Image should reduce cold-start overhead compared with the bundled JVM, but first-launch backend initialization still needs a Windows smoke test and timing trace.
- Desktop screens and playback controls remain platform-specific implementations. Shared Home content and the common design tokens are reused; this update aligns the theme and default typography but does not claim complete screen-by-screen feature parity.

### Applying this update
Extract the supplied update ZIP into the repository root and allow it to overwrite the listed files. The archive contains only files changed by this update; it does not contain a replacement copy of the full repository.
