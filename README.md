<img src="docs/icon.svg" width="96" alt="">

# Giantless

A personal, free screen-time app for Android. It blocks distracting apps, backs you out of Shorts and Reels inside apps, and turns staying under your daily goal into a game with streaks, XP, coins and weekly tiers.

**Your apps are giants, built to hold you. You're built to walk away.** Giantless puts you on the ledge across from them: the more of your day an app takes, the closer its giant gets. Stand your ground, and take back your time.

![The first screen, the Today screen under and over the goal, a blocked app, and a finished focus session](docs/screens.png)

No account, no ads, no tracking. The app has no internet permission, so your data cannot leave the phone.

> **Status:** v0.1.4. It builds and its logic is covered by unit tests. Setup, the Today screen and the widget have been tried on an Android 16 emulator, and updating, blocking and pausing on an Android 14 one, all before the current design. It has **not been run on a real phone**. Expect rough edges on first install. See [Not yet verified](#not-yet-verified).

**Pick one download:**

| | [⬇ Giantless](https://github.com/shwwwna/giantless/releases/latest/download/Giantless.apk) | [⬇ Giantless bank-friendly](https://github.com/shwwwna/giantless/releases/latest/download/Giantless-bank-friendly.apk) |
|---|---|---|
| Sessions, schedules, limits, pauses, streaks, widget | Yes | Yes |
| Shorts and Reels blocking | Yes | No |
| Closes its own settings pages in strict mode | Yes | No |
| Contains an accessibility service | Yes | No |
| Best if | You don't use banking apps on this phone | You do |

It's the same app: install either one over the other and your streak, coins and settings stay. See [Banking apps](#banking-apps). [All releases](https://github.com/shwwwna/giantless/releases)

## Features

**Screen time and goal**
- Daily screen-time goal, measured from Android's usage statistics (the same source Digital Wellbeing uses).
- Heads-up notification when you get close to the goal, and optional "block at goal" for distracting apps.
- Apps can be left out of the goal (maps, music, work apps).
- [Home screen widget](#home-screen-widget) with the time left today, your streak and your lives.

**Blocking**
- Focus sessions (25, 45, 60 or 90 minutes). Strict sessions can't be ended early.
- Schedules (bedtime, work hours, any days and times), strict or regular.
- Per-app limits: daily time budget, opens per day with a set number of minutes per open, or blocked completely.
- Before opening a limited app, you're asked why. It opens only after you pick or type a reason.
- **Pause before opening:** a short breath (5 to 30 seconds) before an app you choose, then you decide. It never blocks the app. Coming back within 5 minutes doesn't pause you again. Settings can show a Bible verse (KJV) instead of the breathing prompt. Set it per app in Focus > App limits.
- Breaks cost coins (5 min for 10 coins, 15 min for 25). Strict blocks can't be broken.
- Strict mode protection: while a strict session or schedule runs, Giantless closes Android's settings pages for Giantless (app info, accessibility, uninstall), so it can't be switched off in a weak moment. Its own settings that would weaken blocking, including Shorts and Reels rules, are locked too.
- Optional uninstall protection (device admin with no policies).

**Shorts and Reels**
- Blocks YouTube Shorts, Instagram Reels, Facebook Reels and Snapchat Spotlight by pressing Back the moment they open. The rest of each app keeps working.
- TikTok can be blocked as a whole app.
- Detection rules are editable. If an app update breaks a rule, use the **capture tool**: start a capture, open the screen that slipped through, tap the floating Capture button, then pick what identifies that screen.

**Game**
- Streaks with lives: you start with 2 lives and earn one every 7 goal days (up to 3). A missed day uses a life instead of breaking the streak.
- XP and levels, coins, streak milestones (3, 7, 14, 30, 60, 100, 365 days).
- Weekly tiers (Bronze to Diamond), measured only against your own previous weeks.
- Reward shop: rewards you define, bought with coins.

**Honor jar (optional)**
- Put money on your goal. Each missed day adds your stake to a jar, and ending a regular session early can add a fee. Giantless never moves money: it reminds you to pay whoever you chose, and you mark it paid.

## Install

1. On your phone, open one of the download links above and open the downloaded file. Allow installing from that source when Android asks.
2. Open Giantless and follow the setup. It asks for:
   - **Usage access**: measures screen time.
   - **Accessibility service**: detects which app is open, blocks apps, and leaves Shorts and Reels screens. Not in the bank-friendly version.
   - **Display over other apps**: lets the bank-friendly version bring up the block screen. In the normal version, use it instead of the accessibility service.
   - **Notifications**: session timer, goal heads-up, daily results.
   - **Unrestricted battery**: stops Android from putting the blocker to sleep.
   - **Uninstall protection**: optional.
3. **Android 13 and newer:** sideloaded apps can't turn on an accessibility service (and on newer versions, some other permissions) until you allow it. If the switch is greyed out or you see "Restricted setting":
   open **Settings > Apps > Giantless**, tap **⋮** (top right), choose **Allow restricted settings**, then turn on the service again.
   If the switch still won't turn on, see [Accessibility won't turn on](#accessibility-wont-turn-on).
4. On Xiaomi, Samsung, Oppo, Vivo and similar phones, also allow **Autostart** and turn off battery optimisation for Giantless. Otherwise the phone may stop the blocker in the background.

Your first day is a warm-up and isn't scored. Scoring starts at the next midnight.

## Banking apps

Many banking apps refuse to open while an accessibility service from outside the Play Store is on, because malware uses the same access. Google Play Protect can also block installing an app that contains one, in some countries. Giantless doesn't try to hide from either check. Use the bank-friendly version, which has no accessibility service.

**If a bank still complains:**
1. In Android's **Settings > Accessibility**, check that no other downloaded app is on.
2. Turn off **Developer options**, including USB debugging. Some banks refuse to open with them on.
3. In Giantless's Settings, turn off **Uninstall protection**.
4. If the bank objects to any app from outside the Play Store, no setting in Giantless can change that.

**Already using the normal version?** Install the bank-friendly one over it. Or keep it, turn off its accessibility service, and turn on **Display over other apps** in Giantless's Settings. Open Giantless once afterwards so blocking starts again.

The bank-friendly version notices an app up to half a second after it opens, and shows a small "Blocking is on" notification while it runs. On Xiaomi, Oppo and Vivo phones, also allow **Display pop-up windows while running in the background** in App info.

## Home screen widget

Press and hold an empty spot on the home screen, choose **Widgets**, then **Giantless**, and add **Time left today**. It starts at 2×2. Press and hold it to stretch it wider.

- The giant gets closer as you use up today's goal, and the sky changes at 80% and when you go over.
- Your streak and lives appear when there's room. On phones with tall home screen cells, such as Pixels, that's already the case at 2×2.
- Tap it to open Giantless on the Today screen.

It updates every time you return to the home screen while blocking is on. Otherwise, it updates when you leave Giantless, and in the background whenever Android allows it: every 15 minutes at best.

## Accessibility won't turn on

1. Tap the Giantless switch once (a "Restricted setting" dialog appears), then go to **Settings > Apps > Giantless > ⋮ > Allow restricted settings**. The option only appears after that first attempt.
2. Close Settings completely (swipe it out of recents), reopen it, and go to **Accessibility > Installed apps (or Downloaded apps) > Giantless**.
3. If the Allow button in the confirmation dialog does nothing, a screen-overlay app is interfering. Turn off overlays (Messenger bubbles, screen filters, floating tools) and retry.
4. If it turns on and straight back off, or says "Not working": reboot once, then retry. Also exclude Giantless from battery optimisation and allow Autostart.
5. Android 16 Advanced Protection blocks accessibility services that aren't accessibility tools. Turn it off for the setup.
6. Last resort, from a computer with USB debugging on (this adds Giantless to the enabled list; check the current value first so you don't overwrite other services):

```bash
adb shell appops set app.unscroll ACCESS_RESTRICTED_SETTINGS allow
adb shell settings get secure enabled_accessibility_services
adb shell settings put secure enabled_accessibility_services "<existing>:app.unscroll/app.unscroll.android.GuardService"
adb shell settings put secure accessibility_enabled 1
```

## How scoring works

- Each day is scored after it ends.
- Under your goal: +50 XP and +10 coins, plus 1 XP per minute under (up to 100) and 1 coin per 10 minutes under (up to 10).
- Over your goal: a life saves the streak. With no lives left, the streak resets.
- Finished focus sessions pay XP and coins. Strict sessions pay 50% more XP and 1 extra coin.
- Closing a blocked app instead of taking a break earns 1 coin, up to 5 a day.
- Tiers: move up by meeting your goal on 5 or more days of a week, or by cutting your daily average by 10% versus the week before. Drop a tier if you meet it on 2 or fewer days and your average got worse (or there is no earlier week to compare with). A week needs at least 4 days of data to count.
- Honor jar: a missed day adds the stake even when a life saves the streak.

All numbers are in `shared/src/commonMain/kotlin/app/unscroll/domain/game/Game.kt` (`GameRules`).

## Shorts and Reels rules

Built-in rules (Focus > Shorts & Reels > Detection rules):

| App | Match | Pattern |
|---|---|---|
| YouTube | View ID | `reel_player_page_container`, `reel_recycler` |
| Instagram | View ID | `clips_viewer_view_pager` |
| Snapchat | View ID | `spotlight_container` |
| Facebook | Description contains | `FbShortsComposerAttachmentComponentSpec` |
| Facebook | Description starts with (selected tab only) | `Reels,` |

These were taken from open-source blockers updated in late 2026. Apps rename their screens in updates, so a rule can stop working without warning. When one does, capture the screen and add a rule; **Reset** restores the built-in set. The Facebook rules rely on on-screen labels and work best with Facebook set to English.

If a rule keeps matching after Back (for example a Shorts tab that is the app's first screen), Giantless escalates to the home screen after three tries.

## If you lock yourself out

Strict mode is meant to be hard to escape, but there is always a way out:
- Strict sessions end on their own (90 minutes at most).
- Strict schedules always have an end time. All-day schedules can't be strict.
- Last resort: reboot into **safe mode** (on most phones, press and hold **Power off** on the power menu). Third-party accessibility services don't run in safe mode, so you can turn off uninstall protection or uninstall Giantless from Settings.

## Privacy

- No `INTERNET` permission. Nothing is uploaded, and there is no analytics.
- The bank-friendly version has no accessibility service. It only reads Android's usage history: which app was opened, and when.
- In the normal version, the accessibility service reads screen structure only to identify the app in front, look for the Shorts and Reels patterns above, and (in strict mode) check whether a Settings page mentions Giantless. Nothing is stored except the result of a capture you start yourself.
- All data lives in a local database. **Settings > Export my data** produces a JSON file you can share or keep.
- The export isn't encrypted. It contains which apps you use and for how long, so be careful where you share it.
- Android cloud backup is off.

## Moving to a new phone

Android doesn't back up Giantless, so take your data with you:

1. On the old phone, use **Settings > Export my data** and send the file to the new one.
2. On the new phone, install Giantless and finish the setup.
3. Open **Settings > Restore an export** and choose the file.

It replaces everything in Giantless on the new phone. Exports from v0.1.3 and earlier don't contain schedules or Shorts rules, so those stay as they are.

## Build from source

Requirements: JDK 17 or newer, Android SDK with platform 36 (`ANDROID_HOME` or `local.properties` with `sdk.dir`).

```bash
./gradlew :shared:testDebugUnitTest       # unit tests for the engines
./gradlew :androidApp:assembleRelease     # both APKs, in androidApp/build/outputs/apk/{full,bank}/release/
./gradlew :androidApp:testFullDebugUnitTest :androidApp:testBankDebugUnitTest   # blocking, migration, and every screen and the widget rendered to androidApp/build/screenshots/ (Robolectric)
```

### Signing and updates

Android installs an update only if it's signed with the same key as the installed app. Release builds read their key from `keystore.properties` in the project root:

```properties
storeFile=unscroll-release.jks
storePassword=...
keyAlias=unscroll
keyPassword=...
```

Both files are git-ignored. Keep them somewhere safe: without them, a new build can't be installed over the current one, and you'd have to uninstall first, which deletes your streak and history ([export your data](#moving-to-a-new-phone) before you do, and restore it afterwards). Without `keystore.properties`, release builds fall back to the debug key.

## Project layout

Kotlin Multiplatform with an Android target. The shared module has no Android-only code outside `androidMain`, so a desktop or Windows target can be added later.

```
shared/src/commonMain/kotlin/app/unscroll/
  domain/      Pure logic with unit tests: usage calculation, block decisions, schedules, game rules, Shorts matching
  data/        Room database (entities, DAOs, repository)
  service/     Day scoring, sessions, the live blocking snapshot, restoring exports
  platform/    Interfaces the OS layer implements (permissions, usage, notifications)
  ui/          Compose Multiplatform screens and navigation (ui/scene draws the hero and the giants; see DESIGN.md)
shared/src/androidMain/   Database factory
androidApp/src/main/kotlin/app/unscroll/android/
  AppGate.kt                What happens when an app opens: allow, block or pause
  GuardService.kt           Accessibility service: feeds AppGate, plus Shorts, strict guard, capture button
  AppWatchService.kt        Feeds AppGate from usage events when the accessibility service is off or left out
  BlockActivity.kt          Block, pause and "why are you opening this?" screens
  GoalWidget.kt             Home screen widget (layouts are in res/layout/widget_*.xml)
  AndroidUsageProvider.kt   Screen time from UsageStatsManager events
  AndroidPlatformBridge.kt  Permissions, app list and icons, settings intents, file sharing
  AndroidNotifier.kt        Notifications
  MaintenanceWorker.kt      Every 15 min: finish sessions, score days, update the widget, reminders
```

Stack: Kotlin 2.2, Compose Multiplatform 1.9, Material 3, Room 2.8 (KMP, bundled SQLite), kotlinx-datetime, WorkManager. minSdk 26 (Android 8), targetSdk 36.

The `full` and `bank` flavors differ only in the manifest: `androidApp/src/bank` removes the accessibility service.

## Not yet verified

Everything here builds and passes its unit tests, but these parts need a real phone to confirm:
- The current design: every screen, the icon and the widget were checked as rendered images, not on a phone. That includes how the giant, the cloak and the breathing sun move.
- Foreground-app detection and the block screen on your Android version and phone brand.
- Whether your bank accepts the bank-friendly version. Banks don't publish what they check.
- The pause screen: that it appears before the app can be used, and that **Open** returns you to the exact message or post you tapped, not just to the app.
- The Shorts and Reels rules against the current versions of YouTube, Instagram, Facebook and Snapchat.
- The strict-mode guard on your phone's Settings app, which differs by manufacturer. Giantless asks the phone which apps show its settings pages, but this was only tested in code.
- Choosing a file in **Restore an export**. Reading and restoring the data is tested; Android's file picker is not.
- Background reliability (session completion, daily scoring, reminders) under aggressive battery savers.
- The widget on your phone's own home screen app. It was tried on Android 16's standard one, and others size widgets differently.
- Dialogs (such as the reward picker), which the screenshot test cannot render: Compose dialogs never settle under Robolectric. Every other screen is rendered by `:androidApp:testFullDebugUnitTest`.

If something misbehaves, the most likely fixes are: allow restricted settings (Android 13+), turn off battery optimisation, or update a Shorts rule with the capture tool.

## Credits

Icons: Material Icons, round style (Apache License 2.0). Fonts: [Big Shoulders](docs/fonts/OFL-bigshoulders.txt) and [Figtree](docs/fonts/OFL-figtree.txt) (SIL Open Font License 1.1). Inspired by the general idea of gamified screen-time apps; all code, names and design here are original.

### Publishing a release

Every push runs all tests on GitHub Actions. A release runs them again first, and publishes nothing if one fails.

Pushing a version tag builds a signed APK on GitHub Actions and publishes it as a release; the download links above then point at it.

```bash
git tag v0.1.4 && git push origin v0.1.4
```

Or create the tag on GitHub's **Releases > Draft a new release** page. The APKs appear on the release a few minutes later.

Bump `versionCode` and `versionName` in `androidApp/build.gradle.kts` first. CI signs with the `ANDROID_KEYSTORE_BASE64` and `ANDROID_KEYSTORE_PASSWORD` repository secrets (the keystore, base64-encoded, and its password; key alias `unscroll`).
