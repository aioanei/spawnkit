# SpawnKit screencast

Target length is 4 minutes 20 seconds. Record the builder and the browser player from the same checkout.
Use Android for the movement demo and desktop for the export. A desktop window at phone width can substitute
for the Android shot if the narration identifies it as the compact desktop layout.

## Preparation

- Open **Forest Quest** and **Tap Targets** once from the picker. On a first launch, the app asks "How do you want to
  make games?": choose **Or open → A template**, which leaves that choice for later. Leave the signed-out AI replay
  for a separate, disposable project.
- Build the browser player before starting the desktop creator, then export a rehearsal copy to an empty folder.
  Extract the ZIP and open its folder URL through a local HTTP server. This lets you switch directly to the
  already loaded player in the export segment. [Launch commands](../../README.md#run-from-a-checkout) ·
  [Release guide](../release.md#from-the-builder).
- Start at the Forest Quest title screen. Hide local paths and sign-in details in any recording that will be shared.

## 0:00–0:25 · Introduce the app

Show the title screen, then the scene and object tools in the builder. Say “SpawnKit is an app for making 2D
games on a phone or a computer. I can put together a scene, set up its rules, and play it in the same editor.”

## 0:25–1:25 · Forest Quest

Tap **Play** on the title screen and hold Right to collect the coins and push the crate. Pause at the flag or
show the Win scene. Stop, select **Forest** in **Scene**, select **Camera**, and set **View** to **Isometric 2.5D**
in **Object** or **Properties**. Press the editor’s **Play** again to show the same forest in the new view.

Say “The hero uses the Controls component and collides with the room. A rule on each coin updates the score. Changing
the camera changes the drawing while the room keeps the same collision geometry.”
[Android depth view](../media/android-forest-depth.png) · [Android isometric view](../media/android-forest-isometric.png).

## 1:25–2:15 · Tap Targets

Open **Tap Targets** from **Project → New game…**. Select the **Play** scene and the **Timer** object, then open
**Rules**. Show the **Every … seconds** rule that subtracts from the timer and the **Number is** rule that ends
the round. Play and tap two targets to show the score changing.

Say “Here the input is a tap. Each target has a rule for scoring and a rule for moving. The timer decides
when the round is over. These games use the same editor and runtime.”

## 2:15–3:15 · The recorded AI session

Open **Project → New game… → Watch the AI build a game** while signed out. Keep the replay label visible as
Jungle Banana Run appears. Let the changes apply, open the change list, then try **Play** or **Revert**.

Say “This is a recording of an earlier model session. The builder is replaying its tool calls locally. The
agent changes the game through the same operations available in the editor.”
[AI-first builder and replay](../ai-studio.md#ai-first-builder-c13b).

## 3:15–4:20 · Export and play

On desktop, choose **Project → Release game…** and show **Save web ZIP**. Switch to the browser with the
rehearsal export and play it. Close by naming the shared Kotlin runtime and Compose editor, Koog for agent
tools, and Ktor for the Arcade, accounts and hosted AI.

Say “The ZIP carries the game and its browser player. Someone can play it from a static web host.”

## Optional cuts

Use these if a segment runs short or you record a longer cut. Each fits in about 20 seconds.

- **Build it myself.** On a fresh install, choose **Build it myself**. Follow the guide at the top of **Add**: from
  the Kit, add Grass ground, the Side-view hero and a Coin, then press **Play** and walk to the coin. The guide
  ticks off each step.
- **Music.** In the Kit, open **Items**, add **Music**, select it and change a few steps in its grid in **Object**
  or **Properties**, then press **Listen**.
- **The AI wizard.** Choose **Project → Make a game with AI…** and show the six game types with their example
  pictures, the style and mood step, and the last step's choices. Building needs SpawnKit AI, so sign in first.

## Submission

The deadline is **7 December 2026 at 23:59 CET**. The entrant finishes and commits the 300-word essay, tags the
reviewed release commit as `v0.1.0-contest`, and submits the link to the repository containing the code and essay.
If including a video, the entrant reviews the recording and adds its link to the README.
[Official contest rules](https://kotlinconf.com/contest-rules/) · [Essay draft](essay-draft.md) ·
[Submission form](https://forms.gle/B4QsY1ZgiotK9ZqX8).
