# Contest essay draft

The project section is 262 words. Replace the bracketed paragraph with 38 words about your own education and
development experience. Review the full 300-word essay in your own voice and commit the finished essay to the
repository you submit.
[Official contest rules](https://kotlinconf.com/contest-rules/).

---

[Write a short paragraph about your educational background, your development experience, and what led you to this project.]

I wanted to make a game editor I could use on a phone. A friend should be able to open a project, change a rule,
and try the result without learning how to build an app. I built SpawnKit, a visual editor on top of a 2D game
engine, around that workflow.

I used two small games to check the design. In Forest Quest, a character walks through a room, collects coins
and pushes a crate. In Tap Targets, the player taps moving objects before the timer runs out. I can edit both
games through the same inspector and rule editor. When I change the forest camera to an isometric view, the
movement and collisions keep working in the same world coordinates.

Kotlin Multiplatform let me share the runtime, rule interpreter, editing operations and graphics across Android,
iOS, desktop and web. Compose Multiplatform runs the editor and player interface. Koog connects an agent to
the builder’s editing and inspection operations, so its work becomes changes the editor can show and undo.
The app also includes a labelled recording of an earlier model session that people can run without an account.

Ktor serves the Arcade and the account APIs. For an offline release, the editor exports a ZIP containing the game
and the browser player, ready for a static host. Testing exposed bugs that were visible only once the game was
played, such as a score label hidden by a tree in the isometric view. Fixing those problems in the shared code
made the same improvement available to the builder and the player.
