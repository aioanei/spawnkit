# Kotlin Toolchain 0.14.1: Wasm browser test setup installs Playwright into a Node project above the repository

**Where to file:** [YouTrack KTC](https://youtrack.jetbrains.com/newIssue?project=KTC) · **Found:** 2026-11-20 (see
[known issue 1](../kotlin-toolchain.md#known-issues))

## Environment

- Kotlin Toolchain (CLI) 0.14.1, Windows 11, pnpm on the `PATH`.
- A KMP project with a `wasmJs` target and tests. Some ancestor directory of the project (for example the user's home
  directory) contains its own `package.json`.

## Steps to reproduce

1. In a disposable directory, create `package.json` containing `{"name":"unrelated-node-project","private":true}`.
   Create a child directory named `repro` and place the Toolchain 0.14.1 wrappers in it.
2. Create `repro/project.yaml`:

   ```yaml
   modules: [probe]
   ```

3. Create `repro/probe/module.yaml`:

   ```yaml
   product:
     type: kmp/lib
     platforms: [wasmJs]
   ```

4. Create `repro/probe/test/ProbeTest.kt`:

   ```kotlin
   import kotlin.test.Test
   import kotlin.test.assertEquals

   class ProbeTest {
       @Test
       fun runsInBrowser() {
           assertEquals("Wasm", "Was" + "m")
       }
   }
   ```

5. From `repro`, run `kotlin.bat test -p wasmJs` on Windows or `./kotlin test -p wasmJs` on Unix.
   Compare the parent `package.json` and the files next to it before and after the command.

The original observation used SpawnKit. The fixture above reduces the setup to one module and one test.

## Expected

The browser test setup installs Playwright into a location the Toolchain owns, such as its build directory or a
project-local `package.json` that it creates, and nothing outside the project changes.

## Actual

The Toolchain runs `pnpm add playwright@<version>` without a project-local `package.json`. pnpm walks up to the nearest
ancestor `package.json` and changes that unrelated project:
- it adds a `playwright` dependency;
- it creates `pnpm-lock.yaml` and `pnpm-workspace.yaml`;
- it replaces `node_modules` with a pnpm-managed one.

## Impact

Running tests silently modifies a different project on the developer's machine. CI runners are unaffected because
they have no ancestor `package.json`.

## Workaround in SpawnKit

`AGENTS.md` forbids `kotlin test -p wasmJs` where any ancestor holds a `package.json`; CI covers Wasm. The affected
project was restored from its npm lockfile. Building `wasm-js/app` (`npmInstall`) is not affected; it uses its own
directory.

## Suggested fix

Create a `package.json` in the Toolchain's own working directory before `pnpm add` (or pass `--dir`/`--ignore-workspace`
so pnpm never resolves upward).
