# Search for Android

A small, fast, quiet Android browser inspired by [driceroland/Search](https://github.com/driceroland/Search) and [Search-iOS](https://github.com/driceroland/Search-iOS) — rebuilt for a thumb using Kotlin, Jetpack Compose, and Android's native System WebView.

## Philosophy
Nothing in the way: an edge-to-edge web page and **one floating pill at the bottom**. No toolbars, no news feeds, no accounts, no cloud sync, no telemetry, and no bundled 200 MB Chromium binary.

## Gestures on the Bottom Pill
- **Tap the pill:** Open the unified address/search bar with local-only history autocomplete (zero keystrokes leave your phone until you press Go).
- **Drag the pill left / right:** Walk smoothly across open tabs.
- **Swipe the pill up:** Open the Tabs Sheet — pinned sites shrink to single-letter chips at the top; swipe any regular tab sideways to close it.
- **Hold (long-press) the pill:** Open the quiet Action Sheet (Back, Forward, Reload, Share, Reading Mode, Hide Element, Per-site Ad Blocker toggle, Find on Page, Pin, Bookmark, Desktop Site, Library & Settings).

## Features Included
- **Network-Level Ad & Tracker Blocker:** Stops third-party ad networks and analytics inside `shouldInterceptRequest` before they load. On by default, toggleable per site.
- **Hide Anything, For Good (Element Zapper):** Tap any cookie banner, newsletter modal, or sidebar to hide it permanently on that domain via saved CSS rules.
- **Reading Mode:** Strips cluttered pages down to clean typography matching system light/dark mode.
- **Private Tabs:** Isolated browsing with no disk history persistence.
- **Default Browser Ready:** Registered for `http` and `https` `ACTION_VIEW` intents so you can set Search as your default Android browser.
- **100% Local Storage:** Tabs, bookmarks, history, zapper rules, and settings live in a small JSON file in app-private storage (`filesDir`).

## How to Build the APK

### Option 1: Android Studio (Local)
1. Unzip `Search-Android-App.zip`.
2. Open the `SearchAndroid` folder in **Android Studio (Ladybug / 2024.2 or newer)**.
3. Let Gradle sync automatically (JDK 17, Android SDK 35).
4. Click **Run** to install on your phone, or **Build > Build Bundle(s) / APK(s) > Build APK(s)** to export `app-debug.apk`.

### Option 2: GitHub Actions (No Android Studio Needed)
1. Push the unzipped `SearchAndroid` folder to a new GitHub repository.
2. Open the **Actions** tab and run **Build Android Debug APK** (included in `.github/workflows/build-apk.yml`).
3. Download `Search-Android-debug-apk` from the workflow artifacts and install it on your Android device.
