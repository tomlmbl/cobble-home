<h1 align="center">
<picture>
  <source media="(prefers-color-scheme: dark)" srcset=".github/assets/header-dark.webp">
  <img src=".github/assets/header-light.webp" width="100%" alt="Cobble Home">
</picture>
</h1>

<p align="center"><b>A decluttered, context-aware home screen that respects your time and privacy.</b></p>

<p align="center">An Android launcher with a fixed list of favorites and a three-app dock that follows your context.<br>
No tracking, free and open source.</p>

> **Download:** [Cobble Home 1.2.0 (beta)](https://github.com/tomlmbl/cobble-home/releases/tag/v1.2.0) — APK for Android 15+.

<p align="center">
<picture>
  <source media="(prefers-color-scheme: dark)" srcset=".github/assets/screenshots-dark.webp">
  <img src=".github/assets/screenshots-light.webp" width="640" alt="Screenshots: home screen, all apps, weather and agenda, choice of a dock app, settings">
</picture>
</p>

## Features

- **Home screen:** clock, weather, next calendar event, up to six favorite apps in the order you set, and a search line.
  Nothing on it is reordered automatically.
- **All apps:** text search, or an alphabet slider usable with one thumb.
- **Profiles:** none, or three picked from a list (for example Work, Home, Out). Each profile has a dock of three apps
  you choose. Only the dock changes with the profile.
- **Profile switching:** manual, or automatic from saved Wi-Fi networks (below). Automatic switching can be turned off.
- **App shortcuts:** a long press on a favorite, or on an app in the list, shows up to four of the app's own actions.
- **Languages:** English, French, German, Spanish, Italian and Brazilian Portuguese; the language can be set for the app
  alone in the system's settings.
- **Accessibility:** usable with TalkBack and with a 200% font size (see [known limits](#known-limits)).
- **Frosted glass** on Android 17 QPR2 and later: the wallpaper blurs behind the favorites, the dock and menus. Plain
  translucent surfaces elsewhere.
- **App lock** (Android 17 QPR2 and later): *Lock app* in an app's menu opens the system's app lock, where the system
  offers it.
- **Not included:** widgets, icon packs, configurable gestures, usage-based suggestions.

All apps remain reachable without network and without any optional permission.

## How profiles work

<p align="center">
<picture>
  <source media="(prefers-color-scheme: dark)" srcset=".github/assets/profiles-dark.webp">
  <img src=".github/assets/profiles-light.webp" width="640" alt="Animated illustration of the lower part of the home screen, with three Wi-Fi networks below it. Office Wi-Fi gives the Work dock, Home Wi-Fi the Home dock, no saved Wi-Fi the Out dock. A faint wave leaves the connected network and the three dock apps change one by one, while the favorites never move.">
</picture>
</p>

Your favorites never move. Only the three dock apps change with the profile.

- **By hand:** tap the profile name under the dock, or swipe it, at any time.
- **Joining a saved Wi-Fi network:** switches to its profile after 5 seconds connected.
- **Leaving it:** switches to Out after 5 seconds without a saved network, if Out is one of your profiles.
- **Turning Wi-Fi off:** changes nothing.
- **Never** by time of day, and never while you are using the screen: the change waits until the home screen is idle.

A manual choice holds until the next saved network. Automatic switching can be turned off.

## Within thumb reach

<p align="center">
<picture>
  <source media="(prefers-color-scheme: dark)" srcset=".github/assets/search-dark.webp">
  <img src=".github/assets/search-light.webp" width="250" alt="Screen recording: tapping Search apps on the home screen opens the keyboard; typing b shows six apps stacked above the search field, adding r leaves Browser and Library, and the search key opens Browser.">
</picture>
&nbsp;
<picture>
  <source media="(prefers-color-scheme: dark)" srcset=".github/assets/slider-dark.webp">
  <img src=".github/assets/slider-light.webp" width="250" alt="Screen recording of the app list: a thumb slides down the alphabet on the right edge; a large letter follows the thumb and the list jumps to each letter.">
</picture>
</p>

- **Six favorites at most,** so they stay within reach of your thumb.
- **Search** sits at the bottom of the list; results stack from the bottom, the best match next to the search field.
- **The alphabet slider** runs along the edge of the app list: slide your thumb to jump to a letter.

## Privacy

No account, analytics, advertising ID, crash reporting or telemetry. Data stays in the app's private storage.

**Asked only when you use the feature**

- **Location (precise):** Android only gives the name of the connected Wi-Fi to apps with this permission. Used to
  recognize saved networks; names never leave the phone. Asked when you turn on automatic switching.
- **Location (approximate):** *Use my location* for the weather picks the nearest city from a built-in list. Your
  position is not stored or sent. Asked when you tap it.
- **Calendar (read only):** shows your upcoming events. They are read when shown, never written, stored or logged.
  Asked when you tap the calendar button in the panel.

**Granted at install**

- **Internet:** weather from [Open-Meteo](https://open-meteo.com/), off until you pick a city.
- **Network and Wi-Fi state, expand status bar, request uninstall:** Wi-Fi connection changes, notification shade,
  *Uninstall* in an app's menu.
- **Lock apps** (granted with the Home role, Android 17 QPR2 and later): *Lock app* in an app's menu, which opens the
  system's app lock.

Refusing a permission only disables the feature that needs it. Details and data sent to Open-Meteo:
[PRIVACY.md](PRIVACY.md).

## Requirements

Android 15 or later. Google Play services are not needed.

## Known limits

- **Beta,** used daily on a Pixel 9 Pro XL (Android 17 QPR2) and tested on emulators for Android 16 and 17.
- **Accessibility** was reviewed on emulators, not by people who rely on it every day.
- **German, Spanish, Italian and Portuguese** have not been reviewed by native speakers.
- **Latin alphabet:** apps whose name starts with a digit, a symbol or another script are grouped under `#` in the list.
  Search finds them.
- **Portrait only** on phones; the settings rotate.
- **No backup** of favorites, docks and profiles: they are not carried over to a new phone.

Corrections and bug reports are welcome as [issues](https://github.com/tomlmbl/cobble-home/issues).

## License

Free software under the [GNU General Public License v3.0 or later](LICENSE).

<details>
<summary><b>For developers</b>: build from source, reproducible builds, contributing</summary>

### Build from source

Requires JDK 21 and the Android SDK.

```sh
./gradlew :app:assembleDebug
```

Release builds are reproducible: verification steps are in [REPRODUCIBLE_BUILDS.md](REPRODUCIBLE_BUILDS.md).

### Contributing

Bug reports and suggestions are welcome as [issues](https://github.com/tomlmbl/cobble-home/issues).
Please open an issue before starting work on a pull request.

### License details

`SPDX-License-Identifier: GPL-3.0-or-later`. Copyright (C) 2026 Tom Le Masson Banning Lover.

Third-party components and their licenses are listed in the app: *Settings › About › Open source licenses*.

</details>
