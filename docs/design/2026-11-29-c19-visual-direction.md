# C19 visual direction: a model kit on a cutting mat

**Status: proposed, waiting for the owner's approval.** Nothing in the app changes until the owner approves a
direction ([#98](https://github.com/aioanei/spawnkit/issues/98)). The mockups below are HTML drawings of the real
screens, rendered with Chrome (`docs/design/c19-mockups/`); they are not app screenshots.

## Why a direction

Today the builder and player use Material 3 defaults: a dark scheme, rounded cards, text glyphs for icons (☰ ↶ ↷ ⋯) and
emoji in some places. It works, but it reads as a generic generated screen. #98 asks for a deliberate product look with
every capability, test tag and accessibility requirement kept.

## The idea

SpawnKit is a *kit*: creators assemble games from parts. The direction takes its look from building a model kit.

- **The canvas is a cutting mat.** The game sits on a dark green mat with a grid (a light line every square, a stronger
  one every five), the way a model sits on a mat while it is built. The grid is useful too: it is where objects snap.
- **Panels are the instruction sheet.** A cool light grey "sheet" with ink text. Not cream: warm paper is the commonest
  generated look today.
- **Parts are die-cut.** Palette pieces, applied AI steps and player controls have one cut corner (a chamfer with an ink
  edge). Everything else keeps plain shapes, so the cut corner means "a part you can use".
- **The Add palette is a sprue**, the plastic frame kit parts come on: parts in a grey frame, joined by runners, with
  the group's name on the frame. This is the one bold element. The rest stays quiet.

## Tokens

These would become one Compose theme (`SpawnKitTheme`: colors, type, shapes, spacing) used by every screen, replacing
hard-coded colors and sizes.

| Token | Light | Dark | Use |
|---|---|---|---|
| `mat` | `#1E4D40` | `#1E4D40` | Canvas surround, player background |
| `grid` / `gridMajor` | `#2C6654` / `#3B7D69` | same | Mat lines |
| `sheet` | `#EEF2F4` | `#18211E` | Panels, bars |
| `sheet2` | `#DFE6EA` | `#222D29` | Sunken areas: status line, sprue frame |
| `ink` | `#17201D` | `#E6ECEF` | Text, part edges |
| `ink2` | `#4C5A55` | `#A9B6B1` | Secondary text |
| `runner` | `#7D8984` | `#5E6B66` | Sprue runners, dividers |
| `part` / `partInk` | `#F6C343` / `#2A2206` | same | The primary action (Play, Send), the active tab, Jump |
| `decal` | `#C8412F` | same | Stop, delete |

Contrast (WCAG): ink on sheet 14.8:1; ink2 on sheet 6.4:1 and on sheet2 5.7:1; dark ink on dark sheet 13.8:1 and dark
ink2 7.9:1; part ink on part yellow 9.6:1; white on decal 4.9:1; runner on sheet 3.2:1 (non-text, at least 3:1).
Game content keeps its own colors; only the chrome around it changes.

**Type.**
- **Bricolage Grotesque** (600–700) for names, tabs, part labels and headings. It is a grotesque with a slightly
  hand-cut feel, like printed kit labels.
- **Atkinson Hyperlegible Next** (400, 600) for everything people read: chat, forms, the inspector, messages. It was
  designed for low-vision readers, and many creators are young or new to games.
- Both are SIL Open Font License. They would be bundled as font resources (no library), with the license in `NOTICE`.
- Scale (sp): 12, 14, 16 (body), 18, 22, 28. Text keeps scaling with the system setting.

**Shapes.**
- Controls: 10 dp corners. Sheets and lists: 6 dp.
- Parts: one 9 dp chamfer (12 dp on player controls), drawn by a small custom `Shape` with its edge stroked.

**Spacing.** A 4 dp grid with 8, 12, 14, 18 and 24 dp steps. Touch targets are at least 48 dp; player controls are
72 dp.

**Icons.**
- Drawn 2 dp line icons (menu, undo, redo, more, play, stop, the arrows) replace text glyphs and emoji.
- They are vectors in the app, so they look the same on every platform. Chrome on Android drew ◀ ▶ as emoji
  (fixed for the player in #111).

**Motion.**
- One moment: when an AI step or a palette part lands in the game, it settles with a short scale from 96% (120 ms),
  like a part pressed into place.
- Nothing else moves on its own. Reduced motion turns it off.

## Mockups

| Phone: AI tab | Phone: Add palette as a sprue |
|---|---|
| ![](../media/c19-phone-builder.png) | ![](../media/c19-phone-add.png) |

| Phone: player | Desktop: builder |
|---|---|
| ![](../media/c19-phone-player.png) | ![](../media/c19-desktop-builder.png) |

What they show:
- **Top bar.** Drawn icons. Play is the one yellow part. Desktop adds the game's name and Release game.
- **Canvas.** The game framed on the mat. The status line sits on the sheet below it, in full sentences.
- **Tabs.** The active tab has a yellow strip.
- **Chat.**
  - Requests are ink bubbles on the right. Answers are plain text.
  - An applied step is a white die-cut part with "Show N changes" and Revert.
- **Add.** Parts on a sprue, grouped by the palette's existing groups.
- **Player.** Die-cut controls with drawn arrows; Jump is yellow. The test ad stays labelled as a test.

## What does not change

- Every operation, control, catalog-generated form and test tag. Agentic parity (ADR-0009). The compact and expanded
  layouts and where things are.
- Accessibility requirements: 48 dp targets, scalable text, keyboard access, contrast in light and dark.
- Generated content defaults (palette piece colors, title-screen layouts, preset title screens) are a later step of
  #98, after the chrome. They would move toward the same palette without changing what games can do.

## Plan once approved

1. `SpawnKitTheme` with the tokens, fonts, `ChamferShape` and the icon set; a test that screens use theme tokens (no
   `Color(0x…)` in screen code outside the theme and game content).
2. The builder chrome: bars, tabs, chat, the sprue palette, the inspector, the rules panel, dialogs, the Release
   Manager, the account screen and the New game picker.
3. Player chrome and the Arcade page (same tokens as CSS).
4. Before and after screenshots of each main screen in both layouts, and Android emulator screenshots. All existing
   UI, parity and play tests pass unchanged.

## If the owner prefers another direction

The tokens and plan stay the same; only the values change. Two alternatives that also come from the subject:
- **Arcade cabinet.** Deep blue-black bezels, a marquee-style title and button colors from arcade controls.
- **Graph-paper notebook.** Squared paper, pencil-grey ink and highlighter accents.

Either would get its own mockups before any code.
