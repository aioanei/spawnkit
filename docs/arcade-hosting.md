# Arcade hosting

How to run SpawnKit's Ktor server: the Arcade, accounts (C11a, [ADR-0010](adr/0010-accounts-on-ktor.md)) and the
hosted AI proxy ([ADR-0011](adr/0011-hosted-ai-model-proxy.md)). Publishing and playing are described in
[release](release.md).

## Run it

```sh
./gradlew :server:installDist
SPAWNKIT_DATA_DIR=/srv/spawnkit server/build/install/server/bin/server
```

The Toolchain builds the same server as a JAR: `./kotlin package -m server`. Build the web player first on a clean
checkout (`./kotlin build -m webPlayer -v release`); the Gradle tasks do that themselves.

`./gradlew :server:run` turns on Ktor's development mode, whose reloading class loader cannot read this project's
Java 25 classes. Use the installed server, or set `-Dio.ktor.development=false`.

For local development, copy `.env.example` to `.env` (ignored by git), fill in the keys and run
`powershell -File tools/run-server-local.ps1`. It loads `.env` into the server's environment only, prints just the
names it loaded, builds the installed server and starts it.

## Environment variables

| Variable | Default | Meaning |
|---|---|---|
| `PORT`, `HOST` | `8080`, `0.0.0.0` | Where the server listens. |
| `SPAWNKIT_DATA_DIR` | `~/.spawnkit` | Holds the database `spawnkit.db` and, by default, the Arcade's game files. |
| `SPAWNKIT_ARCADE_DIR` | `$SPAWNKIT_DATA_DIR/arcade` | Published game files. |
| `SPAWNKIT_LOCAL` | unset | `1` turns on local mode: without SMTP, account codes are printed to the console. Never in production. |
| `SPAWNKIT_SMTP_HOST`, `SPAWNKIT_SMTP_PORT` | unset, `587` | The SMTP server for account emails (STARTTLS required). Without it, and outside local mode, email sign-in is unavailable. |
| `SPAWNKIT_SMTP_USER`, `SPAWNKIT_SMTP_PASSWORD` | unset | SMTP sign-in. |
| `SPAWNKIT_SMTP_FROM` | `SpawnKit <no-reply@HOST>` | Sender of account emails. |
| `ANTHROPIC_API_KEY` | unset | The owner's model key. Without it, `/api/ai/reply` answers that SpawnKit AI is not set up. |
| `OPENAI_API_KEY` | unset | The owner's image model key for Character Forge (ADR-0013). Without it, `/api/ai/character` answers that Character Forge is not set up, and the builder hides "Character from photo…". |
| `SPAWNKIT_IMAGE_MODEL` | `gpt-image-1-mini` | The OpenAI image model Character Forge uses. |
| `SPAWNKIT_AI_MONTHLY_DOLLARS` | `20` | Everything the server may spend on AI in one calendar month (UTC). |
| `SPAWNKIT_AI_ACCOUNT_DAILY_DOLLARS` | `3` | What one account may spend on AI in one UTC day: about two whole games from one prompt. |

Secrets come only from the environment. The startup log prints the configuration without them.
`GET /api/server` tells clients whether email sign-in and AI are available.

## Accounts

| Request | Body | Answer |
|---|---|---|
| `POST /api/auth/register` | `email`, `password` (10–128 characters), `displayName` | 202 and a message. A 6-digit code is emailed. |
| `POST /api/auth/verify` | `email`, `code` | `token` and `account` |
| `POST /api/auth/sign-in` | `email`, `password` | `token` and `account` |
| `POST /api/auth/sign-out` | (bearer token) | 204 |
| `POST /api/auth/reset` | `email` | 202 and a message. A code is emailed if the account exists. |
| `POST /api/auth/reset/confirm` | `email`, `code`, `password` | `token` and `account`. Other sessions end. |
| `GET /api/me`, `DELETE /api/me` | (bearer token) | The account; deleting removes it, its sessions and projects. Its games stay published, unowned. |
| `GET /api/me/games` | (bearer token) | Games this account published. |
| `GET /api/me/projects` | (bearer token) | Games kept in this account (C11c), newest first: `id`, `name`, `revision`, `updatedAt`, `chars`. |
| `POST /api/me/projects` | the project file | 201 and the entry, revision 1. The name comes from the file. |
| `GET /api/me/projects/{id}` | (bearer token) | The entry and its `document`. |
| `PUT /api/me/projects/{id}?base=N` | the project file | The entry, revision N + 1. 409 with `project` (the newer entry) when the stored revision is not N; nothing is overwritten. |
| `DELETE /api/me/projects/{id}` | (bearer token) | 204. |

Signed-in requests send `Authorization: Bearer <token>`. Errors are `{"error": "plain message"}`: 400 for bad input,
401 for a wrong code, password or session, 429 when a limit is reached, 503 when email is not set up.

- **What the database keeps.** Argon2id password hashes, and SHA-256 hashes of codes and session tokens; never a raw
  token or code. Sessions last 30 days. Codes last 15 minutes and allow 5 tries.
- **Kept games.** Each must be a project the server can open (`ProjectCodec`), at most 10 M characters, and at most
  50 per account. Another account's game answers 404. Deleting an account deletes its kept games.
- **No enumeration.** Register, sign-in and reset answer the same whether an email has an account or not.
- **Limits.** Sign-in: 5 failures per email and 10 per network address in 15 minutes. Emails: 5 per address in 15
  minutes. Code requests: 10 per network address in 15 minutes. These counters live in memory; a restart forgets them.
- **Behind a reverse proxy**, every request comes from the proxy's address, so the per-address limits are shared by
  everyone. Reading the client address from `X-Forwarded-For` comes with public deployment (C11c).

## The Arcade page (C11c)

`/` is a server-rendered page for players: every published game, newest first, with its likes and **Play**. Plain
HTML and CSS, no scripts, made for phone width.

| Request | What it does |
|---|---|
| `GET /` | The games list. Signed in: Like or Liked on each game, and **My played games** (the last 20 opened). |
| `GET /sign-in`, `POST /sign-in` | Email sign-in with a SpawnKit account (accounts are created in the builder). The same per-email and per-address limits as the API apply. |
| `POST /sign-out` | Ends the session. |
| `POST /games/{slug}/like`, `POST /games/{slug}/unlike` | Likes or unlikes a game. |

- **The session** is a cookie, `spawnkit_session`: HttpOnly, SameSite=Lax, Secure outside local mode, for 30 days.
  Its value is a session token, like the builder's bearer token, stored on the server only as a hash.
- **Form tokens.** Sign-in uses a browser cookie that expires after 15 minutes and a matching token in the form.
  If the form expires, open the sign-in page again. Like, unlike and sign-out use tokens derived from the session.
- **Plays.** Opening `/play/{slug}/` while signed in to the page records the game in My played games; anonymous plays
  record nothing.
- **Headers.** `Content-Security-Policy: default-src 'none'; style-src 'unsafe-inline'; form-action 'self';
  frame-ancestors 'none'`, and `Cache-Control: no-store`.

## Hosted AI

`POST /api/ai/reply` takes one model request from a signed-in builder (`HostedModel` in `ai`) and returns the model's
reply. The agent and its tools stay on the device; the server only talks to the model.

- **Only the SpawnKit assistant.** The server replaces the instructions with its own, sends its own copies of the
  toolbox tools, refuses unknown tool names, accepts at most 512 KB per request and caps replies at 4,096 tokens.
- **Spending.** Before each call, the server sets aside the most it can cost: every request byte counted as an input
  token at $3 per million, plus a full reply at $15 per million. It checks the monthly cap and the account's daily
  limit in the same step, so concurrent calls cannot pass the cap. Afterwards the reservation is replaced by the
  reported usage, or by nothing when the call fails. An account may also make 120 calls an hour.
- **Refusals** are plain: the monthly cap names the day it starts again; the daily limit renews at midnight UTC.
- Spending rows keep only an account number, a day and an amount. They stay when an account is deleted, so deleting
  an account never lowers the month's total.

## Backups

The database is one SQLite file. Back it up while the server runs with the SQLite shell:

```sh
sqlite3 /srv/spawnkit/spawnkit.db ".backup /backups/spawnkit-$(date +%F).db"
```

Copy `SPAWNKIT_ARCADE_DIR` alongside it. To restore, stop the server and put both back. A database written by a newer
server is refused at startup rather than changed.

## Local evidence (2026-11-23)

With `SPAWNKIT_LOCAL=1` and no model key, curl registered an account (the code appeared on the console), verified it,
signed in, published Coin Dash while signed in, listed it in My games, republished it as its owner, was refused
republishing while signed out, played it, and got the AI route's "not set up" answer:
[transcript](evidence/c11a/local-server-curl.txt).

## Local evidence (2026-11-29)

The Arcade page on the Android API 36 emulator's Chrome, through an adb tunnel to a local server in local mode, with
real taps. Three preset games were published through the API and an account was made with the console code. Then:
the signed-out list; sign-in with email and password; Like on Maze Run ("1 like", "♥ Liked"); Play on Coin Dash,
which opened in the web player; back on the page, Coin Dash under My played games; Sign out.
Screenshots: [signed out](media/arcade-page-signed-out.png), [sign-in](media/arcade-page-sign-in.png),
[signed in, liked and played](media/arcade-page-signed-in.png), [Coin Dash playing](media/arcade-page-play.png).
