# Two ways to create

Issue #139. The owner's plan and decisions are in the [tools proposal](2026-12-02-game-tools-proposal.md) (PR #131).

## What was built

Approved with the tools plan (#131) and built after bundles A, B and C.

- **The first-run choice.** It replaces the old welcome on phones and the web. "How do you want to make games?"
  offers **Make a game with AI** and **Build it myself**, with neither preselected.
  - **Opening directly.** A blank game, a template or a project file can still be opened from the same screen;
    those leave the choice for next time.
  - **Remembered.** The choice is kept in the secret store (on the web, in the page's storage, like the sign-in
    details) and read back on the next start, so the choice is not shown again.
  - **Changing it.** The **Project** menu switches between the two at any time.
- **Make a game with AI.** The wizard (`GameWizard`) has three steps:
  - the game type, one of six, each pointing at a complete example to study: Platformer (Sky Hopper), Top-down
    adventure (Forest Quest), Shooter (Star Defender), Puzzle (Maze Run), Endless runner (NPC Dodge) and Idle tycoon
    (Toaster Tycoon). Each card shows a still from the example's play scene;
  - the style (the pixel kit, a character from a photo, or the creator's own images) and the mood (calm, spooky, sunny
    or space);
  - hearts, lives or neither; a 30-second timer or none; and 1 to 3 levels.

  `WizardChoices.prompt` turns the choices into a description, naming the example, the kit pieces (hearts, timer) and
  the game-feel blocks. **Build my game** hands it to the Game Architect in a new game, as the New game picker's
  description does. Without SpawnKit AI or a key, the last step offers **Sign in** instead of building with the
  scripted demo. In this mode, the Project menu also has **Make a game with AI…**.
- **Build it myself.**
  - **No AI tab.** The builder opens on the Add panel (phones) or Properties (desktop). A small **Ask AI** button in
    the top bar brings the assistant forward when the creator wants it, as do the inspector's and rules' Ask AI
    links.
  - **First-level guide.** A short, skippable guide at the top of the Add panel shows the next step and "n of 4":
    add ground, add the hero, add a coin, press Play. The Play step counts once the creator plays the scene with all
    three pieces in place.

Evidence:

- `ExperiencesUiTest` (6):
  - the wizard's description;
  - the first-run choice, remembered across a fresh start;
  - Build it myself on phone and desktop: no AI tab, the guide ticks off as kit pieces are added and Play is
    pressed, Skip closes it, and Ask AI brings the assistant;
  - the wizard on phone and desktop: three steps, Back keeping the choices, sign-in without a model, and Cancel.
- Screenshots: `first-run-choice-phone`, `plain-phone`, `wizard-phone` and `wizard-desktop`.
- Game-type picker screenshots for [compact](../media/wizard-types-phone.png) and [desktop](../media/wizard-types-desktop.png).
