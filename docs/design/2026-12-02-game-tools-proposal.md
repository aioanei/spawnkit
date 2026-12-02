# New game-making tools, then two ways to create

**Status: approved by the owner (2026-12-02).** Build all three bundles in order (A, then B, then C), then the two
experiences. See [Owner decisions](#owner-decisions-2026-12-02).

The owner's plan (2026-12-01): first build "cool new tools for gaming", then offer two experiences:

- **AI-assisted.** Templates; the creator picks the game type, the style and the rest.
- **Plain ("dry").** The creator builds by hand.

This note lists what the builder lacks today, proposes tools in three bundles with rough sizes, and sketches the two
experiences so the tools are chosen with them in mind.

## What creators can already do

- **Rules.**
  - When: touching, tapped, key held or pressed, every N seconds, game starts, number is, count is, on the ground,
    left the play area.
  - Do: move, jump, set speed, numbers, text, go to scene, spawn a copy, remove, test purchase.
- **Movement.** Controls, Mover (patrol, chase, flee, wander), Animate, Body with gravity, Solid, Climbable, wall
  jumps, pushable crates, moving platforms.
- **Views.** Side, top-down and isometric, with camera follow and parallax.
- **Content.**
  - The Pixel Kit: 34 sheets and 35 pieces.
  - Images, plus Character Forge (characters from a photo).
  - Nine preset games in New game, three of them complete games with title, shop and endings (C17).
  - Title screens.
- **Business.** Test ads and test purchases with real counts.
- **AI.** The AI-first builder: chat, changes with Before and After, Revert, and the Game Architect for a whole game.

## What is missing

| Gap | Why it matters |
|---|---|
| **No sound at all** | The single biggest "feels like a real game" gap. Every template is silent. |
| No screen effects | No camera shake, flash or particle burst, so hits, coins and deaths have no punch. |
| No health or damage | Lives are a plain number and most hazards restart the scene. No hearts, knockback or "hurt for a moment". |
| No timers | "Every N seconds" exists, but not "after 3 seconds" or a countdown clock. |
| No dialogue or items | No message box for an NPC, no key that opens a door, no inventory. |
| No checkpoints | Dying restarts the whole scene. |
| Builder speed | No tile brush, so a level is placed one piece at a time. No copy and paste, and no "play from here". |
| Debugging | Creators cannot see collision boxes while playing. |

## Proposed tools

Sizes are rough, for one agent with tests and phone and desktop UI tests, as in earlier milestones: S is under a
day, M is one to two days, L is three or more.

### Bundle A — game feel (recommended first)

1. **Sound effects maker (L).**
   - **What the creator sees.** A "Sound" piece with presets: coin, jump, hit, power-up, explosion, laser, click.
     Sliders for pitch, length and "crunch". A Play button, and a dice that rolls a new variation.
   - **Rules.** A **Play sound** block. The sound itself is a small number of settings in the project, not an audio
     file.
   - **Licence.** The synthesizer is our own code, so it is Apache-2.0 by construction: no sample packs to licence,
     and nothing for the contest rule to reject.
   - **Playback.** Synthesized into PCM once, then played through each platform's audio: Web Audio, Android
     `AudioTrack`, `javax.sound` on desktop and `AVAudioEngine` on iOS.
   - **Determinism.** Sound is output only, so game state stays deterministic.
   - **AI.** The assistant gets `add_sound` / `play_sound`, so "make the coin go *bling*" works.
   - **Later.** Background music, as a tiny step sequencer, would be a second step.
2. **Effects blocks (M).**
   - **Blocks.** Shake the camera, flash the screen, burst particles at this object (colour, count, spread), and
     blink this object.
   - **Where they live.** Purely visual and driven by the tick clock, so replays stay identical.
3. **Health and damage (M).**
   - **Health.** A component with hearts (maximum and current).
   - **Blocks.** Take damage, with optional knockback and a moment of invulnerability with blinking, and Heal.
   - **Condition.** When health is 0.
   - **Hearts HUD piece.** It reads the object's health, like the Score label reads a number.
   - **Kit.** Kit spikes and enemies offer "hurt" as well as "restart".

### Bundle B — building faster

4. **Tile brush (M).** Pick a kit tile and paint it along the grid with a drag, then erase with a drag. It is one undo
   step per stroke, and painted tiles merge into one Repeat object per row where possible, so levels stay small.
5. **Copy, paste and duplicate (S).** It covers objects with their children and rules, and works across scenes,
   with keyboard shortcuts on desktop and a menu on phones.
6. **Play from here and hitboxes (S).** Start Play with the hero at the tapped spot, and turn on "Show boxes" during
   Play to see collision boxes and the play area.

### Bundle C — story and progress

7. **Timers (S).**
   - **Blocks.** "After N seconds" and a countdown Number that ticks down.
   - **Condition.** When the timer reaches 0.
8. **Dialogue box (M).** A Say block shows a text box with the speaker's name, closed with a tap or Jump. A queue
   handles multi-line conversations.
9. **Keys, doors and checkpoints (M).**
   - **Collecting.** A Collect block adds an item to a kept inventory list.
   - **Using.** A "has item" condition, a door piece, and a checkpoint piece that sets where the next restart
     begins.

## The two experiences

They build on the tools, as the owner said.

### AI-assisted ("Make a game with AI")

1. **Pick the game type.** Platformer, top-down adventure, shooter, puzzle, endless runner or idle tycoon. Each
   card shows a short looping preview made from the kit.
2. **Pick the style.** Pixel kit colours, a photo character from Character Forge, or the creator's own images. Then
   pick the mood (calm, spooky, sunny or space), which chooses the background, the palette swap and the sound
   preset set.
3. **Answer three quick choices.** Lives or hearts, a timer or not, and how many levels.
4. **Build.** The Game Architect builds it from the matching template and the kit, showing its plan and the change
   cards. The creator can then keep chatting.

This reuses C13a (Game Architect), C17 (templates), C20 (kit) and Character Forge. The new parts are:

- the wizard;
- the mood presets;
- a "game type" field that templates and the Architect share.

### Plain ("Build it myself")

- The same builder with the AI tab hidden and no AI calls. It opens on the Add tab, with the tile brush ready.
- A short, skippable guided first level: place ground, place the hero, add a coin, press Play.
- It works fully offline and without an account.
- AI can be turned on later in Settings.

A first-run choice ("Make a game with AI" / "Build it myself") replaces today's welcome. The choice is remembered and
can be changed.

## Recommendation and order

1. **Bundle A first, starting with the sound effects maker.** It changes how every existing template feels, and it
   is the most visible gap. If time is short, Effects plus Health and damage are the quickest visible win: two M-sized
   pieces.
2. **Then items 4–6** (tile brush, copy and paste, play from here). The plain experience depends on them.
3. **Then the two experiences.** The wizard reuses what exists; the plain mode is mostly a setting plus the guided
   first level.
4. **Bundle C** after that, or interleaved when a template needs it. Dialogue and keys fit an adventure template.

Each tool follows the existing pattern:

- a component or block in the catalog, so the inspector, the rule dialog and the AI tools all get it;
- operation parity tests;
- phone and desktop UI tests;
- emulator evidence for anything touch-related.

## Questions for the owner

- Which bundle first? The recommendation is A, with sound first.
- Should sound effects include background music in the first step, or come later?
- For the AI-assisted experience: are the six game types above the right list, and should it be the default for new
  creators?
- Does the plain experience hide AI completely, or keep a small "Ask AI" button?

## Owner decisions (2026-12-02)

- **Bundles.** All three, in order: A (sound, effects, health), then B (tile brush, copy and paste, play from here
  and hitboxes), then C (timers, dialogue, keys, doors and checkpoints). Then the two experiences.
- **Music.** Later. The first sound step is sound effects only; a step sequencer for music comes afterwards.
- **Plain experience.** The AI tab is hidden, but a small **Ask AI** button stays in the top bar.
- **AI-assisted experience.** The six game types above. A new creator's first run asks "Make a game with AI" or
  "Build it myself", with neither preselected; the choice is remembered and can be changed.
