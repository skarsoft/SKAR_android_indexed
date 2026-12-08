# SKAR_android_indexed

Index cards for school, on the phone. Write what you need to learn on cards, keep them by
subject and chapter, then test yourself: see a card's title, try to remember it, and tap Show
if you can't.

## Features

- **Library by subject and chapter.** Subjects (each with its own color) hold chapters, and
  chapters hold cards. Add, rename, delete and drag to reorder all of them; move a card to
  another chapter or duplicate it.
- **Cards are a free canvas,** like a real index card. Place text, pictures, drawings and shapes
  anywhere; the card grows downward as you add more. Pinch with two fingers to zoom.
- **Rich text boxes:** font (default, serif, monospace, cursive), text size, bold, italic,
  underline, strikethrough, text color, highlight color, headings (H1–H3), bullet and numbered
  lists, alignment and a background color for the box.
- **Drawing:** pen and highlighter with any color and thickness, an eraser that removes whole
  strokes and shapes, and lines, arrows, rectangles and ellipses with optional fill.
- **Pictures** from the gallery or the camera. Move, resize and rotate them.
- **Select tool:** move, resize, duplicate, delete, bring to front or send to back any object,
  and change the color or thickness of drawings.
- **Undo and redo** while a card is open. Cards save automatically; there is no Save button.
- **Test mode** for a chapter, a whole subject or a few ticked chapters. Each card shows only its
  title: tap **Show** to see the whole card, **Next** to move on, or **Still learning** to mark
  it and move on. Shuffle is on by default. Test only the cards marked "still learning" to drill
  the ones you missed. Marks are cleared only by hand (long-press a card, or "Clear all marks").
- **Search** across all cards, by title and by the text on them.
- **Backup and sharing:** save everything to one zip file, share a subject or chapter with a
  classmate, and import files. Importing always adds cards and never replaces anything.
- Light, dark or system theme, and optional wallpaper colors (Android 12+).
- English and Lithuanian. The app follows the phone's language; on Android 13+ you can also
  pick the language for this app alone in the system settings (Apps → Indexed → Language).
- No internet access; everything stays on the phone.

Built with Jetpack Compose (Material 3), Room, DataStore and Compose Rich Editor. Requires
Android 8.0 (API 26) or newer.

## Download

Get `SKAR_android_indexed.apk` from the [Releases](../../releases) page and open it on your
phone. You may need to allow installing apps from your browser or file manager.

## Requirements to build

- Android Studio (Otter or newer), **or** command-line: JDK 17 and the
  Android SDK (compileSdk 37.2, build-tools 36 or newer) with `ANDROID_HOME` set /
  `local.properties` pointing at it.
- This app needs a newer toolchain than the other SKAR apps (Kotlin 2.4, AGP 9.5, Gradle 9.9),
  because its text editor library requires it.
- This repository does not include `local.properties` (it's machine-specific
  and gitignored). Opening the project in Android Studio generates it
  automatically. For command-line builds, create it yourself:

  ```bash
  echo "sdk.dir=/path/to/Android/Sdk" > local.properties
  ```

## Build & install

```bash
./gradlew assembleDebug
./gradlew installDebug   # with a device/emulator connected
```

To build the release APK (`app/build/outputs/apk/release/SKAR_android_indexed.apk`):

```bash
./gradlew assembleRelease
```

The release APK is signed with the Android debug key, so it installs without
any extra setup. A copy built on a different computer is signed with that
computer's debug key and won't install as an update over this one.

## Using the app

1. Tap **+** on the home screen and add a subject, for example "Biology".
2. Open the subject and tap **+** to add a chapter.
3. Open the chapter and tap **+** to write a card. Type its title at the top, and write on the
   card. Use the tools along the bottom: Select, Text, Pen, Eraser, Shape and Picture. Tap the
   back arrow when you're done; the card is already saved.
4. To learn, tap **Test** in a chapter, or in a subject (tick chapters to test only those).
   Choose all cards or only "still learning" ones, then go through the cards with Show,
   Still learning and Next.
5. To keep your cards safe, use **⋮ → Back up everything** on the home screen now and then.
   To restore or open a file from a classmate, use **⋮ → Import**.

## License

Licensed under the [GNU General Public License v3.0](LICENSE).
