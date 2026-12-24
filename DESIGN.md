# Giantless design direction

Drafted on 2026-12-08 from the shipped code and the antislop audit (`anti-slop/audit-001-2026-12-08.md`). Lines marked **(assumed)** are my reading of the intent. They are not confirmed yet. Correct them.

Dial: ENERGY 2 / RHYTHM 1 / MOTION 1

- **ENERGY 2:** a game layer (streaks, hearts, coins) on top of a calm utility. It should feel encouraging, not loud.
- **RHYTHM 1:** a phone utility checked many times a day. Predictable card stacks are deliberate, so people find things in the same place every time.
- **MOTION 1:** the app exists to pull attention away from the phone. Motion is limited to state changes: the progress ring fills, screens cross-fade in 160ms. Compose follows the system "remove animations" setting.

## Identity

- **Feeling:** a calm coach, not an alarm. Copy is short, second person and never shaming ("Bored is fine. It might pass faster without the feed.").
- **Motif:** the four game colours, each tied to one meaning and never reused for anything else:
  - flame (orange): streak
  - heart (pink): lives
  - coin (amber): coins and the current tier
  - xp (violet): XP, levels and Shorts
  
  This is the one thing that makes a screen look like Giantless.

## Colour

| Token | Light | Dark | Why |
|---|---|---|---|
| primary (teal) | `#0E7A6D` | `#6FD9C8` | Calm, and far from the red badges of feed apps. **(assumed)** |
| tertiary (amber) | `#8A4F00` | `#FFB960` | Warnings and banners that need attention without alarm. |
| good / warn / bad | `#15803D` / `#E08600` / `#DC2626` | `#4ADE80` / `#FFB347` / `#F87171` | Goal status. Light-mode `good` is green-700 because green-600 failed 4.5:1 as text. |

Rules:

- Pill text is the pill colour mixed 60% toward `onSurface`, on a 14% tint of the pill colour. This keeps every tone at 4.5:1 or better in both themes.
- Text on a status fill picks black or white, whichever contrasts more (`readableOn`).
- Status is never shown by colour alone. Missed days are rings, met days are filled and saved days carry a heart. Screen readers get the status as text.
- App icons that fail to load fall back to the app's initial on a tint of `primary`. No extra hues.

## Type

The system font (Roboto) with the Material 3 type scale, headings in SemiBold or Bold. It's native, legible at small sizes, and costs no download. Big numbers (`NumberStyle`, 40sp Bold, -1sp tracking) are the only display style, used for the time left and countdowns.

Monospace is used only for Shorts rule patterns and view IDs, where the exact characters matter.

## Shape and surfaces

- Radii: 8 / 12 / 18 / 24 / 32dp. Cards use 24dp. Small tiles inside a row match the cards they sit next to.
- Cards are white on a near-white mint background in light mode, with no shadows. Elevation comes from the tonal difference only.
- The pause screen follows the block screen, with **Close** as the primary button and **Open** outlined. Its breathing circle (4 seconds in, 6 out) is the one looping animation in the app: it sets the pace of the breath, so the motion is the content. It holds still when the system's animations are off.
- The block screen is a flat background. It's set apart by its layout (large app icon, centred message, one primary action), not by a gradient. (A gradient there broke text contrast.)

## Icons

Material Icons, round style, picked for meaning. `Bolt` means XP and nothing else.

## Layout

- 16dp screen margins and 12dp between cards.
- Touch targets are at least 44dp. On a 360dp phone, the stats bars use the full card width to reach that.
- Rows that can run out of width (tier pills, emoji picks, chips) use `FlowRow`.

## Home screen widget

The Today card on its own: the same ring, colours and icons, so it's recognisable without a logo.

- **Time left comes first.** It's the one thing worth a glance. It sits in the ring, except in the wide layout, which works like the Today card: the ring shows the time used, and the time left is the headline beside it.
- **Over the goal, only the ring turns red.** The words stay neutral. People see their home screen dozens of times a day, and a calm coach doesn't shout every time.
- **Details go where there's room:** under the ring in a tall widget, beside it in a wide one, left out of a small one. Home screen apps shape their cells differently, so the same 2×2 can be square or twice as tall as it is wide.
- **Text shrinks to fit** instead of being cut off, also at the largest font size.
- **Corners** use the system's widget radius from Android 12, to match the widgets around it. Before that they use the 24dp of the app's cards.
- The home screen app draws the widget and can't read the Compose theme, so `res/values/colors.xml` repeats the colours from `Theme.kt`. Change both together.
