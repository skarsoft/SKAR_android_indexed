# SKAR project spec

Copy this file into the root of any SKAR Android project. Then tell Claude, or
any other developer: **"Prepare this project according to SKAR_PROJECT_SPEC.md."**
Every SKAR app should come out with the same author, license, icon style, build
setup and GitHub release layout.

The spec matches the first three published apps:
[flashlight](https://github.com/skarsoft/SKAR_android_flashlight),
[photo_categories](https://github.com/skarsoft/SKAR_android_photo_categories) and
[screen_alive](https://github.com/skarsoft/SKAR_android_screen_alive).
If anything here is unclear, copy what those repos do.

Placeholders used below:

| Placeholder | Meaning | Example |
|---|---|---|
| `<PROJECT>` | Project folder name, which is also the repo name and APK name | `SKAR_android_flashlight` |
| `<name>` | Short lowercase app id, letters only | `flashlight` |
| `<App Name>` | Name shown under the launcher icon | `Flashlight` |

---

## 1. Naming

- **Folder and repo name:** `SKAR_android_<something>`, for example
  `SKAR_android_screen_alive`. The repo name must match the folder name
  exactly.
- **Package and namespace:** `com.skar.<name>`. Never put personal names,
  handles or email fragments in a package ID.
- **Release APK file name:** `<PROJECT>.apk`.
- **Git tags and GitHub release titles:** `v<versionName>`, for example `v1.0`
  or `v1.1`.

## 2. Git rules

Set the identity per repo, so it doesn't depend on the machine's global config:

```bash
git config user.name  "skarsoft"
git config user.email "166335870+skarsoft@users.noreply.github.com"
```

- **Author:** use only the identity above. This GitHub private address links
  commits to the `skarsoft` account without showing a real email. A personal
  email must never appear in any commit.
- **No AI trailers:** commit messages must not contain `Co-Authored-By: Claude …`,
  `Claude-Session: …` or any other AI attribution lines. GitHub contributors
  must show only `skarsoft`.
- **Branch:** use `main`.
- **AI notes stay private:** don't commit AI planning or design notes, such as
  `docs/superpowers/` or agent scratch files. If they are already in history,
  remove them from history before the first push.
- **Commit messages:** use a short imperative subject (for example
  "Add Quick Settings tile"), with an optional body explaining why.
- **Before the first push**, check that the history is clean:

  ```bash
  git log --all --format='%an <%ae>' | sort -u   # only the skarsoft identity
  git log --all --format=%B | grep -ci claude    # must print 0
  ```

## 3. Files every repo has

```
.gitignore        (exact content below)
LICENSE           (GPL-3.0 full text)
README.md         (structure below)
gradlew, gradlew.bat, gradle/wrapper/*   (committed, including gradle-wrapper.jar)
```

### 3.1 `.gitignore` (use exactly this)

```gitignore
# Gradle
.gradle/
build/
.kotlin/

# Local machine config (SDK path)
/local.properties

# Android Studio / IntelliJ
.idea/
*.iml
/captures
.externalNativeBuild/
.cxx/

# Build outputs
*.apk
*.aab
*.ap_
*.dex
output-metadata.json

# Signing keys - never commit these
*.jks
*.keystore
keystore.properties

# OS
.DS_Store
Thumbs.db
```

### 3.2 `LICENSE`

GNU GPL v3.0, full unmodified text. On Ubuntu/Debian:
`cp /usr/share/common-licenses/GPL-3 LICENSE`. Otherwise, download it from
https://www.gnu.org/licenses/gpl-3.0.txt.

### 3.3 `README.md`

Use these sections, in this order. Write in plain language, and describe only
what the app really does.

~~~~markdown
# <PROJECT>

<One or two sentences: what the app does.>

## Features

- <bullet per user-visible feature>

<Optional line: tech used (e.g. Jetpack Compose, CameraX) and minimum Android version.>

## Download

Get `<PROJECT>.apk` from the [Releases](../../releases) page and open it on your
phone. You may need to allow installing apps from your browser or file
manager.

## Requirements to build

- Android Studio (Koala or newer), **or** command-line: JDK 17 and the
  Android SDK (compileSdk 34) with `ANDROID_HOME` set / `local.properties`
  pointing at it.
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

To build the release APK (`app/build/outputs/apk/release/<PROJECT>.apk`):

```bash
./gradlew assembleRelease
```

The release APK is signed with the Android debug key, so it installs without
any extra setup. A copy built on a different computer is signed with that
computer's debug key and won't install as an update over this one.

## Run unit tests            <- only if the project has tests

```bash
./gradlew testDebugUnitTest
```

<What the tests cover.>

## Using the app

1. <numbered steps a first-time user follows>

## License

Licensed under the [GNU General Public License v3.0](LICENSE).
~~~~

## 4. Build setup

These are the versions the existing apps use. Keep them unless the project has
a reason to change.

| Setting | Value |
|---|---|
| Android Gradle Plugin | `8.5.2` |
| Kotlin | `1.9.24` |
| compileSdk / targetSdk | `34` |
| minSdk | `24` (or higher if the app needs it; note why in a comment) |
| Java / JVM target | `17` |
| Compose compiler ext. (if Compose) | `1.5.14` |

`gradle.properties`:

```properties
org.gradle.jvmargs=-Xmx2048m -Dfile.encoding=UTF-8
android.useAndroidX=true
kotlin.code.style=official
android.nonTransitiveRClass=true
```

### 4.1 Release build: signing and APK name

In `app/build.gradle.kts`, inside `android { … }`:

```kotlin
    buildTypes {
        release {
            isMinifyEnabled = false
            // Signed with the debug key so the APK can be installed directly from GitHub releases.
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    // Name the release APK after the project, e.g. <PROJECT>.apk
    applicationVariants.all {
        if (buildType.name == "release") {
            outputs.all {
                (this as com.android.build.gradle.internal.api.BaseVariantOutputImpl)
                    .outputFileName = "<PROJECT>.apk"
            }
        }
    }
```

- **Signing:** SKAR APKs are signed with the debug key at
  `~/.android/debug.keystore` on the build machine. Always build releases on
  the same machine, or copy that keystore to the new one. A different key
  means users can't update in place. Keep a backup of the keystore.
- **Versioning:** the first release is `versionCode = 1` and
  `versionName = "1.0"`. Every new release adds 1 to `versionCode` and raises
  `versionName` (1.1, 1.2, … 2.0).

## 5. Launcher icon (SKAR branding)

Every app icon has the same three parts:

- **Background:** white.
- **Logo:** the SKAR logo (from `favicon.svg`), a magenta blob, centred.
- **Glyph:** one white Material icon in the middle that represents the app.

The background and logo are identical in every app. **Only the glyph changes.**

| Element | Value |
|---|---|
| Background | `#FFFFFF` |
| Logo color | `#FF00FF` |
| Glyph color | `#FFFFFF` (black `#FF000000` in the monochrome layer) |
| Logo transform (108dp layer) | scale `0.45`, translate `23.31, 23.22` |
| Glyph transform (24-unit glyph) | scale `1.1`, translate `40.8, 40.8` |

The source logo, `favicon.svg`, is only for reference. The paths below
already contain it.

```svg
<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 125 125"><g fill="#ff00ff"><ellipse cx="44.2" cy="36" rx="40.9" ry="33.2" transform="rotate(-9.7 44.2 36)"/><circle cx="68.2" cy="68.4" r="52.6"/></g></svg>
```

### 5.1 Choosing the glyph

- Use a **filled Material Icons** glyph (Apache 2.0, which is compatible with
  GPL-3.0). Take the 24×24 `pathData` from https://fonts.google.com/icons or
  from Android Studio → New → Vector Asset → Clip Art.
- Pick one simple, recognisable symbol for what the app does.
- If the app has a Quick Settings tile, use the same glyph as the tile.

Glyphs already in use:

| App | Material icon |
|---|---|
| flashlight | `flashlight_on` |
| photo_categories | `photo_camera` |
| screen_alive | `visibility` |

Below, `GLYPH_PATHS` means one or more `<path>` elements, each with the glyph's
`pathData`. Some glyphs, such as `photo_camera`, have two paths.

### 5.2 Files (exact content)

**`res/drawable/ic_launcher_background.xml`** (same in every app):

```xml
<?xml version="1.0" encoding="utf-8"?>
<!-- Launcher icon background: favicon blob on white. Generated from favicon.svg. -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="108dp" android:height="108dp"
    android:viewportWidth="108" android:viewportHeight="108">
    <path android:fillColor="#FFFFFF" android:pathData="M0,0h108v108h-108z" />
    <group android:scaleX="0.45" android:scaleY="0.45" android:translateX="23.31" android:translateY="23.22">
        <path android:fillColor="#FF00FF" android:pathData="M3.885,42.891A40.9,33.2 -9.7 1,1 84.515,29.109A40.9,33.2 -9.7 1,1 3.885,42.891Z" />
        <path android:fillColor="#FF00FF" android:pathData="M15.6,68.4A52.6,52.6 0 1,1 120.8,68.4A52.6,52.6 0 1,1 15.6,68.4Z" />
    </group>
</vector>
```

**`res/drawable/ic_launcher_foreground.xml`**:

```xml
<?xml version="1.0" encoding="utf-8"?>
<!-- Launcher icon foreground: app glyph. Generated from favicon.svg. -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="108dp" android:height="108dp"
    android:viewportWidth="108" android:viewportHeight="108">
    <group android:scaleX="1.1" android:scaleY="1.1" android:translateX="40.8" android:translateY="40.8">
        <path android:fillColor="#FFFFFF" android:pathData="GLYPH_PATH_DATA" />
    </group>
</vector>
```

**`res/drawable/ic_launcher_monochrome.xml`**: identical to the foreground,
except every glyph path uses `android:fillColor="#FF000000"` and the comment
reads `Themed (monochrome) launcher icon: app glyph only.`

**`res/mipmap-anydpi-v26/ic_launcher.xml`** (same in every app):

```xml
<?xml version="1.0" encoding="utf-8"?>
<adaptive-icon xmlns:android="http://schemas.android.com/apk/res/android">
    <background android:drawable="@drawable/ic_launcher_background" />
    <foreground android:drawable="@drawable/ic_launcher_foreground" />
    <monochrome android:drawable="@drawable/ic_launcher_monochrome" />
</adaptive-icon>
```

**`res/mipmap/ic_launcher.xml`**: only needed if `minSdk < 26`. It's a legacy
round icon for Android 7.x:

```xml
<?xml version="1.0" encoding="utf-8"?>
<!-- Legacy launcher icon (Android 7.x). Generated from favicon.svg. -->
<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="108dp" android:height="108dp"
    android:viewportWidth="108" android:viewportHeight="108">
    <path android:fillColor="#FFFFFF" android:pathData="M54,2A52,52 0 1,1 54,106A52,52 0 1,1 54,2Z" />
    <group android:scaleX="0.45" android:scaleY="0.45" android:translateX="23.31" android:translateY="23.22">
        <path android:fillColor="#FF00FF" android:pathData="M3.885,42.891A40.9,33.2 -9.7 1,1 84.515,29.109A40.9,33.2 -9.7 1,1 3.885,42.891Z" />
        <path android:fillColor="#FF00FF" android:pathData="M15.6,68.4A52.6,52.6 0 1,1 120.8,68.4A52.6,52.6 0 1,1 15.6,68.4Z" />
    </group>
    <group android:scaleX="1.1" android:scaleY="1.1" android:translateX="40.8" android:translateY="40.8">
        <path android:fillColor="#FFFFFF" android:pathData="GLYPH_PATH_DATA" />
    </group>
</vector>
```

**`AndroidManifest.xml`**, on `<application>`:

```xml
android:icon="@mipmap/ic_launcher"
android:roundIcon="@mipmap/ic_launcher"
```

Delete any older launcher icon files that these replace, such as
`drawable/ic_launcher.xml` or PNG mipmaps. Quick Settings tile icons and
in-app icons are separate and don't change.

## 6. No animation effects

SKAR apps should feel instant. Screens and content change at once, with no
fades, slides, cross-fades or other transition effects. A fade makes an app
look slower even when it isn't.

- **Screen changes:** switching between screens or activities has no
  transition animation.
- **Content changes:** showing, hiding or replacing content happens at once.
  Don't use `AnimatedVisibility`, `AnimatedContent`, `Crossfade`,
  `animate*AsState` for layout or visibility, or list item animations
  (`animateItem` / `animateItemPlacement`). In View-based apps, don't use
  `android:animateLayoutChanges` or `TransitionManager`.
- **Startup:** no animated splash screen or intro.
- **Allowed:** the standard feedback that comes with platform and Material
  components and that apps don't normally control. That covers touch ripples,
  switch/checkbox/radio state changes, progress indicators, and the system's
  own keyboard and dialog window animations.

Library defaults to switch off:

- **Navigation Compose** cross-fades every screen change over 700 ms by
  default. Turn it off on the `NavHost`:

  ```kotlin
  NavHost(
      navController = nav,
      startDestination = ...,
      enterTransition = { EnterTransition.None },
      exitTransition = { ExitTransition.None },
      popEnterTransition = { EnterTransition.None },
      popExitTransition = { ExitTransition.None },
  ) { ... }
  ```

- **Activities** (View-based apps, or more than one activity): remove the
  window transition in the app theme:

  ```xml
  <item name="android:windowAnimationStyle">@null</item>
  ```

- **Fragments:** don't set `setCustomAnimations` or `setTransition` on
  fragment transactions.

The effect may not show on a phone with animations turned off (accessibility
"Remove animations" or the Developer options animation scales). Check on a
phone with the normal animation settings.

## 7. Publishing to GitHub

You need the `gh` CLI, logged in as `skarsoft` (`gh auth login`).

```bash
# one-time: create the public repo and push
gh repo create skarsoft/<PROJECT> --public --description "<one-line description>"
git remote add origin git@github.com:skarsoft/<PROJECT>.git
git push -u origin main

# every release: build, then publish
./gradlew assembleRelease testDebugUnitTest
gh release create v<versionName> app/build/outputs/apk/release/<PROJECT>.apk \
  -R skarsoft/<PROJECT> --target main --title "v<versionName>" --notes "<notes>"
```

- **Repo description:** one plain sentence, for example "Android Quick
  Settings tile that keeps the screen from timing out".
- **Release notes:** say what changed, then add this text:

  > Download `<PROJECT>.apk` below and open it on your Android phone. It
  > installs as an update over v<previous>. The APK is signed with a debug key.

  For the first release, the second sentence is left out.
- Also copy the APK into the shared `releases/` folder next to the projects
  (`/home/mak/Documents/ANDROID/releases/`), if it exists.

## 8. Checklist before pushing

- [ ] Folder, repo and APK names are all `<PROJECT>`; the package is `com.skar.<name>`.
- [ ] `git config user.name/user.email` is the skarsoft noreply identity.
- [ ] History has no other authors, no Claude/AI trailers, and no AI planning docs.
- [ ] `.gitignore`, `LICENSE` and `README.md` follow section 3.
- [ ] `local.properties`, `build/` and `.gradle/` are not tracked
      (check with `git ls-files`).
- [ ] The launcher icon follows section 5, and the old icon files are gone.
- [ ] No screen or content transition effects (section 6), checked on a phone
      with normal animation settings.
- [ ] `./gradlew assembleRelease testDebugUnitTest` passes in a **fresh clone**
      (plus a `local.properties`).
- [ ] The APK shows the right package, version and signer:
      ```bash
      $ANDROID_HOME/build-tools/34.0.0/aapt2 dump badging <PROJECT>.apk | head -1
      $ANDROID_HOME/build-tools/34.0.0/apksigner verify --print-certs <PROJECT>.apk
      ```
      Debug key SHA-256 used so far:
      `6856fd1087530778e178683e50441c99ede5d7a928fd81867e36562b9b4a6057`.
- [ ] `versionCode`/`versionName` went up for every new release.
