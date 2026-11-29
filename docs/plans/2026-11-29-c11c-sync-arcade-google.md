# C11c Sync, the Arcade page, Google sign-in and deployment Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task.
> Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** The last part of C11 ([#76](https://github.com/aioanei/spawnkit/issues/76),
[design §6](../design/2026-11-22-title-screens-presets-accounts-ads.md#6-c11--accounts-sync-player-accounts-and-a-public-arcade),
[ADR-0010](../adr/0010-accounts-on-ktor.md)). C11a built the server and C11b the builder's sign-in. C11c adds:
- **Sync:** Save to my account and Open from my account, with revisions;
- **the Arcade page:** a server-rendered list of games at `/`, with likes and My played games;
- **Google sign-in**, hidden until the owner configures it;
- **deployment** steps for the owner's host.

**Order.** Each part is its own PR, stacked, in this order. Sync and the Arcade page need nothing from the owner.
Google sign-in needs the owner's Google OAuth client IDs to be seen working live, and deployment needs the owner's host.

**Decisions taken while the owner was away (2026-11-29)**, each easy to change:
- **Conflicts keep both copies.** Saving over a newer revision from another device does not overwrite it: the
  builder keeps this device's version as a separate game in the account (same name, newer date), which becomes the
  open game's copy, and says so.
- **Quotas.** 50 projects per account, each within the project file limit (10 M characters). The server refuses more
  with a plain message.
- **The request body is the project file itself.** The server reads the name from it; saving over a game names its
  base revision in `?base=`.
- **The server checks every project it stores** with `ProjectCodec`, so a synced project always opens.
- **Saving to the account counts as saved** for the "unsaved changes" question, like saving a file.
- **The Arcade page uses no new library.** The design named kotlinx.html; the page is small, so plain HTML with one
  escaping function is enough and adds no dependency. To be revisited if the page grows.

## Part 1: Sync (`feat/76-sync`)

**Status (2026-11-29).** Done: tasks 1–3, with Android evidence ([project files](../project-persistence.md#games-kept-in-the-account-c11c)).

### Task 1: Server routes (`server`)
- `GET /api/me/projects`: the account's projects, newest first: `id`, `name`, `revision`, `updatedAt`, `chars`.
- `POST /api/me/projects` (the project file): stores revision 1. 201 with the entry.
- `GET /api/me/projects/{id}`: the entry with its `document`.
- `PUT /api/me/projects/{id}?base=N` (the project file): stores revision `N + 1`; 409 with the current entry when
  the stored revision is not `N`.
- `DELETE /api/me/projects/{id}`: 204.
- Another account's project answers 404, as if it did not exist.
- Tests: create, list, open, save, conflict, quota, size limit, invalid document, another account, deleting the
  account removes its projects.

### Task 2: Client (`ai` `AccountService`, `app/shared`)
- `AccountService`: `projects`, `openProject`, `createProject`, `saveProject`, `deleteProject`; `ProjectConflict`
  (an `AccountException` with status 409).
- `ProjectSession`: `cloud` (the synced copy: id, name, revision), `saveToAccount`, and opening a synced project
  through the same unsaved-changes question as New and Open.
- `CloudProjects` state: the list, busy, notice; a conflict saves a copy and opens it.
- Project menu: **Save to my account** and **Open from my account…** (a dialog listing projects with Open and
  Delete). Signed out, both open the account screen.
- Tests: client wire tests against the real server routes (`AccountClientTest`); state tests for save, update,
  conflict, open with unsaved changes; phone and desktop UI tests.

### Task 3: Evidence, docs, PR
- Android emulator: save to the account, change, save again, open from the account on a fresh game.
- Docs: `docs/arcade-hosting.md` (routes), builder docs, PROGRESS, AGENTS.

## Part 2: The Arcade page

**Status (2026-11-29).** Done, with Android Chrome evidence ([hosting](../arcade-hosting.md#the-arcade-page-c11c)).
- `/`: the published games, newest first, with likes and Play. Signed in by email (a session cookie, HttpOnly,
  SameSite=Lax, Secure outside local mode): like and unlike, and **My played games**, recorded when a signed-in
  player opens `/play/{slug}/`.
- Plain HTML and CSS, working at phone width; forms post with a CSRF token tied to the session.
- Tests: the page lists games; likes need sign-in; plays are recorded only for signed-in players; escaping.

## Part 3: Google sign-in (dropped)

**Dropped by the owner (2026-11-29).** Email and password accounts are the login; dependencies stay Apache-2.0 or
MIT. The server part was built and closed unmerged (PR #114). See
[ADR-0010](../adr/0010-accounts-on-ktor.md#update-2026-11-29-email-only).
- Server: `POST /api/auth/google` with an ID token, verified against Google's keys (RS256, `aud`, `iss`, `exp`), using
  the JDK only. `SPAWNKIT_GOOGLE_CLIENT_IDS` lists accepted client IDs; without it, Google is hidden
  (`/api/server` says so). Tests with a fake key set and issuer.
- Android: Credential Manager. Desktop: the system browser with a loopback redirect and PKCE. Both need new
  dependencies, recorded in an ADR note when added.

## Part 4: Deployment

**Status (2026-11-29).** The server side is done: `SPAWNKIT_TRUSTED_PROXIES` and the steps in [hosting](../arcade-hosting.md#deploy-c11c) (service, Caddy, nightly copy, checks). The owner chose Azure: one Ubuntu VM, with [the Azure steps](../arcade-hosting.md#deploy-on-azure-c11c) and `tools/deploy-server.sh` for installs and updates. Running them is the owner's step.
- `docs/arcade-hosting.md`: the server JAR as a service, Caddy for TLS, the data volume and a nightly copy, forwarded
  headers trusted only from the proxy. The owner runs it on their host.
