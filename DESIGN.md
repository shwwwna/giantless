# Giantless design direction

**Your screen time is a sleeping giant.** Stay under your goal and it sleeps, and trees grow on it. Get close and it stirs. Go over and it wakes and stands in front of the sun.

That one picture carries the app: the icon, the Today screen, the block and pause screens, the stats chart, setup and the home screen widget all show the same giant. If a new screen needs an illustration, it's the giant. If it doesn't, it stays a plain list.

- **Feeling:** a calm coach, not an alarm. Copy is short, second person and never shaming ("Bored is fine. It might pass faster without the feed."). An awake giant looks unimpressed, not angry.
- **A phone utility first.** It's checked many times a day, so people find things in the same place every time. The scene is at the top. What you can do is under it, in the same order on every visit.
- **Little motion.** The app exists to pull attention away from the phone. The giant rises to its place when a page opens, the sky fades from one mood to the next, screens cross-fade in 160ms. Compose follows the system's "remove animations" setting.

## The giant

| Mood | When | Sky | Eyes |
|---|---|---|---|
| Asleep | under 80% of the goal | mint | closed |
| Stirring | from 80% | amber | one half open |
| Awake | over the goal | coral | both open under heavy lids |

- **It rises with the day.** Its height on the Today screen is the share of the goal used. It stops a little past the goal, so a bad day never covers the numbers.
- **Trees are the streak:** one for having a streak, one more at each milestone (3, 7, 14, 30, 60, 100 and 365 days). They stay when it wakes, because a life can still save the streak. They go when the streak does.
- **It hides when screen time can't be read.** Never show it asleep on a guess.
- The rules are in `domain/game/Giant.kt`, the drawing in `ui/giant/GiantDrawing.kt`, in units of its own (200 wide, 0 at the top of the head). Don't draw a second giant: change that one, then regenerate what's copied from it (the icon files below).
- The giant is decoration to a screen reader. The words next to it always say the same thing.

## Icon

The giant asleep under a mint sky with the sun still up: the state the app is for.

- `ic_launcher_background.xml` (sky and sun), `ic_launcher_foreground.xml` (giant) and `docs/icon.svg` hold the shapes of `drawAppIcon` in `GiantScene.kt`. `IconTest` compares the two.
- `ic_launcher_monochrome.xml` is for themed icons (Android 13+): the face is cut out, and the sun stands clear of the head so it doesn't read as an ear.
- `ic_stat_unscroll.xml` is the notification icon: bigger eyes, no nose, so it survives at 24dp.

## Colour

A landscape: pine for the giant, mint for a calm sky, one yellow for the sun.

| Token | Light | Dark | For |
|---|---|---|---|
| background | `#F1F7F0` | `#0A1816` | The ground |
| card | `#FFFFFF` | `#132623` | |
| primary | `#0F5A4C` | `#7FDCC0` | Buttons, links, switches on the page |
| panel | `#0F4A40` | `#17473E` | The one card to act on, and nothing else |
| sun | `#FFD768` | `#FFD768` | The main button on a panel or on the giant, and the current tab |
| giant | `#0F4A40` | `#247C6B` | |
| skies | `#8EDCC3` `#FFC672` `#FF8F73` | `#0A2731` `#2F1F3D` `#421918` | Asleep, stirring, awake |

The four game colours each keep one meaning and are never reused: flame (orange) is the streak, heart (pink) lives, coin (amber) coins and the tier, xp (violet) XP, levels and Shorts.

Rules:

- 4.5:1 for text and 3:1 for icons and bars, in both themes. `ThemeTest` checks every pair in use.
- Status is never shown by colour alone. In the chart, days over the goal have open eyes. In the calendar, missed days are outlined, met days filled, and saved days carry a heart. Screen readers get the status as text.
- On a sky or on the giant, wrap content in `OnSky` or `OnPanel`. Material components inside then take colours that suit it.
- Text on a status fill picks black or white, whichever contrasts more (`readableOn`).

## Type

- **Unbounded** (ExtraBold, tight) for the few big words and numbers on a screen: titles, section names, the time left. It's wide and heavy, like the giant.
- **Figtree** for everything you read.

Both are in the app (`composeResources/font`), with their licences in `docs/fonts`. A number that a screen is about uses `BigNumber`, which shrinks to stay on one line. The widget uses the system's heaviest font: a launcher can't load ours.

Monospace is used only for Shorts rule patterns and view IDs, where the exact characters matter.

## Shape and layout

- **Everything is a head:** wide and round on top, nearly square where it meets the ground (`domeShape`). Panels are 40/18dp, cards 32/16dp, minute and day buttons 24/12dp. Even the days in the calendar are small ones.
- Cards have no shadows. A row of numbers (`Fact`) stands on the page without a card.
- 20dp screen margins and 12dp between cards. Touch targets are at least 44dp. On a 360dp phone, the stats bars use the full width to reach that.
- Heights are minimums and rows wrap (`FlowRow`), so nothing is cut off with the font at 200%.
- **Block, pause and intention screens are one page:** what's going on in the sky, what to do about it on the giant. **Close** is always the sun. Opening the app anyway is outlined.
- On the pause screen the giant breathes, 4 seconds in and 6 out. It's the one looping animation in the app: it sets the pace of the breath, so the motion is the content. It holds still when the system's animations are off.

## Icons

Material Icons, round style, picked for meaning. `Bolt` means XP and nothing else.

## Home screen widget

The top of the Today screen on its own: sky, giant and time left.

- **Time left comes first.** It's the one thing worth a glance.
- **Over the goal, the sky changes and the giant is awake.** The words stay neutral. People see their home screen dozens of times a day, and a calm coach doesn't shout every time.
- **Details go where there's room:** streak and lives are under the time in a tall widget and beside the giant in a wide one, and left out of a small one. Home screen apps shape their cells differently, so the same 2×2 can be square or twice as tall as it is wide.
- **Text shrinks to fit** instead of being cut off, also at the largest font size.
- **Corners** use the system's widget radius from Android 12, to match the widgets around it, and 24dp before that.
- The launcher draws the widget and can't read the Compose theme, so `res/values/colors.xml` repeats the skies from `Theme.kt`. `GoalWidgetTest` checks that they match. The giant is sent as a picture made with the app's own drawing code.
