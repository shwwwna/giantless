# Giantless design direction

**The apps are the giants. You are the one who stands up to them.** You stand on a ledge in an orange cloak, seen from behind, with a sling and a stone. Across the valley is a giant of rock, and its head is the icon of the app that takes the most of your time.

Relaxing yet powerful: wide quiet landscapes and low sun, with one large, plain message over them. Someone who opens any screen should know what the app is telling them within a second.

- **The message comes first.** Every main screen opens with a short sentence in huge letters. It says what you are doing or could do, never what you did wrong. The numbers and the reasons follow, small.
- **You are never the one who is small.** Over the goal the giant is close and large, and the message is "Get back up." On a blocked app the scene turns around: you fill the screen and the app is tiny.
- **A phone utility first.** It's checked many times a day, so people find things in the same place every time: the scene on top, what you can do under it, in the same order on every visit.
- **Little motion.** The app exists to pull attention away from the phone. The giant walks to its place when a page opens, the sky fades from one state to the next, the cloak moves in the wind on full-screen scenes. Compose follows the system's "remove animations" setting.

## What it says

| Where | Message |
|---|---|
| First open | Stand up to your giants. |
| Today, under 80% of the goal | Your time is yours. |
| Today, from 80% | Stand your ground. |
| Today, over the goal | Get back up. |
| A blocked app | You're bigger than Instagram. |
| Shorts and Reels | You're bigger than the feed. |
| The pause before an app | Breathe. You choose. |
| A session you finished | You took back 25 minutes. |
| Stats, a better week | 2h 55m taken back. |

Rules for a new one:

- Two or three lines of one to three words. The line breaks are part of the text (`Headline`), and the longest line fills the width.
- Strength, not shame. "Get back up", never "You failed".
- Buttons say what you get: "Take back 25 minutes", "Walk away". Closing an app is always the main button and opening it anyway the outlined one.
- Plain words in settings and permissions. Nobody should have to decode a metaphor to find a switch.

## The scene

| State | When | Sky | The giant |
|---|---|---|---|
| Ahead | under 80% of the goal | clear morning blue | far away and small |
| Close | from 80% | amber | crossing the valley |
| Over | over the goal | deep violet dusk | right in front of you |

- **The giant walks as the day goes.** Its size is the share of the goal used. It stops a little past the goal, and never covers the words.
- **Stones are the streak.** The pile next to you has one for having a streak and one more at each milestone (3, 7, 14, 30, 60, 100 and 365 days).
- **No giant when screen time can't be read.** Never show it far away on a guess.
- **A finished session breaks it.** The win page shows what's left of the giant.
- The rules are in `domain/game/Footing.kt`, the figures in `ui/scene/Figures.kt`, and the scenes made of them in `ui/scene/Scenes.kt`. Don't draw a second hero or giant: use those.
- The scene is decoration to a screen reader. The words next to it always say the same thing.

## Icon

You in front of a big low sun. No giant: it's the state the app is for.

- `ic_launcher_background.xml` (sky and sun), `ic_launcher_foreground.xml` (hero and ledge) and `docs/icon.svg` hold the shapes of `drawAppIcon` in `Scenes.kt`. `IconTest` compares the two.
- `ic_launcher_monochrome.xml` is for themed icons (Android 13+), with the inside of the cloak fainter.
- `ic_stat_unscroll.xml` is the notification icon: no sling, and a gap between the head and the cloak, so it survives at 24dp.

## Colour

**Orange is you.** The cloak, the one next move on a screen (`ActionButton`), how far along you are, and the tab you're on. Apart from the small flame of your streak, nothing else is orange, least of all a giant.

| Token | Light | Dark | For |
|---|---|---|---|
| cloak | `#FF6A2B` | `#FF6A2B` | You and your next move |
| ground | `#12294A` | `#0C1A30` | Under every scene, in light mode too |
| card on the ground | `#1D3860` | `#162A47` | |
| paper | `#F2F6FA` | `#0C1A30` | Settings, editors, pickers and setup |
| card on paper | `#FFFFFF` | `#162A47` | |
| primary | `#1B5689` | `#9CCDF2` | Links, switches and today's bar. On the ground, always the dark one |
| sky, ahead | `#8FC6EA` | `#0B1D3A` | |
| sky, close | `#F5A94F` | `#2B1838` | |
| sky, over | `#1B2452` | `#110F2C` | |

The game colours each keep one meaning: flame is the streak, heart (pink) lives, coin (amber) coins and the tier, xp (violet) XP, levels and Shorts. Coral red is a day over the goal.

Rules:

- 4.5:1 for text and 3:1 for icons and bars, in both themes. `ThemeTest` checks every pair in use.
- Status is never shown by colour alone. In the chart, a dotted line marks the goal. In the calendar, missed days are outlined, met days filled, and saved days carry a heart. Screen readers get the status as text.
- In the sky wrap content in `OnSky`, on the ground in `OnGround`. Material components inside then take colours that suit it. Read `LocalGameColors` inside too, not before.
- Text on a status fill picks black or white, whichever contrasts more (`readableOn`).

## Type

- **Big Shoulders** (Black and ExtraBold) for messages, titles and the numbers a screen is about. It's tall and narrow, so a short sentence can be very large on a phone.
- **Figtree** for everything you read.

Both are in the app (`composeResources/font`), with their licences in `docs/fonts`. `Headline` sizes a message to the width of the screen and `BigNumber` keeps a number on one line. The widget uses the system's condensed font: a launcher can't load ours.

Monospace is used only for Shorts rule patterns and view IDs, where the exact characters matter.

## Shape and layout

- **The four tabs are one place** (`GroundPage`): scene on top, then the ground, down to the tab bar. Pages opened from them are plain paper.
- Things to do stand on the ground itself. Cards are for lists and details. No shadows.
- 20dp screen margins. Touch targets are at least 44dp. On a 360dp phone, the stats bars use the full width to reach that.
- Heights are minimums and rows wrap (`FlowRow`), so nothing is cut off with the font at 200%. A message doesn't grow with the font size: it's already several times larger than any text.
- **Full-screen moments are one layout** (`ScenePage`): the message in the sky, what to do about it on the ground. When it needs more than the screen, the sky scrolls and the buttons stay in view.
- On the pause page the sun breathes, 4 seconds in and 6 out. It sets the pace of the breath, so the motion is the content. It holds still when the system's animations are off.
- The chart is a row of rocks: each day's giant, as tall as its screen time.

## Icons

Material Icons, round style, picked for meaning. `Bolt` means XP and nothing else.

## Home screen widget

The top of the Today screen on its own: message, time left and the valley.

- **Time left comes first.** It's the one thing worth a glance. A small widget shows only that.
- **Details go where there's room:** the message, streak and lives are in tall and wide widgets. In a wide one the hero stands to the right of the words. Home screen apps shape their cells differently, so the same 2×2 can be square or twice as tall as it is wide.
- **Words never run into the hero.** Each shape of widget has a picture of its own (`Form` in `GoalWidget.kt`), low enough to stay below them.
- **Text shrinks to fit** instead of being cut off, also at the largest font size.
- **Corners** use the system's widget radius from Android 12, to match the widgets around it, and 24dp before that.
- The launcher draws the widget and can't read the Compose theme, so `res/values/colors.xml` repeats the skies from `Theme.kt`. `GoalWidgetTest` checks that they match. The valley is sent as a picture made with the app's own drawing code, small enough for Android's limit on one update.
