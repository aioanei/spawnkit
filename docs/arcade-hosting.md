# Arcade hosting

How to run SpawnKit's Ktor server: the Arcade, accounts (C11a, [ADR-0010](adr/0010-accounts-on-ktor.md)) and the
hosted AI proxy ([ADR-0011](adr/0011-hosted-ai-model-proxy.md)). Publishing and playing are described in
[release](release.md).

## Run it

```sh
./kotlin build -m webPlayer -v release
./kotlin package -m server
SPAWNKIT_DATA_DIR=/srv/spawnkit java -Dio.ktor.development=false -jar build/tasks/_server_executableJarJvm/*.jar
```

Build the web player first on a clean checkout, and again after changing it: the server ships it. Keep
`-Dio.ktor.development=false`: Ktor's development mode has a reloading class loader that cannot read this project's
Java 25 classes. `python3 tools/server-distribution.py server.zip` turns the JAR into the `bin/` and `lib/` layout the
host installs (below).

For local development, copy `.env.example` to `.env` (ignored by git), fill in the keys and run
`powershell -File tools/run-server-local.ps1`. It loads `.env` into the server's environment only, prints just the
names it loaded, builds the player and the server and starts it.

## Environment variables

| Variable | Default | Meaning |
|---|---|---|
| `PORT`, `HOST` | `8080`, `0.0.0.0` | Where the server listens. |
| `SPAWNKIT_DATA_DIR` | `~/.spawnkit` | Holds the database `spawnkit.db` and, by default, the Arcade's game files. |
| `SPAWNKIT_ARCADE_DIR` | `$SPAWNKIT_DATA_DIR/arcade` | Published game files. |
| `SPAWNKIT_LOCAL` | unset | `1` turns on local mode: without SMTP, account codes are printed to the console. Never in production. |
| `SPAWNKIT_SMTP_HOST`, `SPAWNKIT_SMTP_PORT` | unset, `587` | The SMTP server for account emails (STARTTLS required; port 465 uses TLS from the start). Without it, and outside local mode, email sign-in is unavailable. |
| `SPAWNKIT_SMTP_USER`, `SPAWNKIT_SMTP_PASSWORD` | unset | SMTP sign-in. |
| `SPAWNKIT_SMTP_FROM` | `SpawnKit <no-reply@HOST>` | Sender of account emails. |
| `ANTHROPIC_API_KEY` | unset | The owner's model key. Without it, `/api/ai/reply` answers that SpawnKit AI is not set up. |
| `OPENAI_API_KEY` | unset | The owner's image model key for Character Forge (ADR-0013). Without it, `/api/ai/character` answers that Character Forge is not set up, and the builder hides "Character from photo…". |
| `SPAWNKIT_IMAGE_MODEL` | `gpt-image-1-mini` | The OpenAI image model Character Forge uses. |
| `SPAWNKIT_AI_MONTHLY_DOLLARS` | `20` | Everything the server may spend on AI in one calendar month (UTC). |
| `SPAWNKIT_TRUSTED_PROXIES` | unset | Comma-separated addresses of the reverse proxies in front of the server, for example `127.0.0.1`. Only requests from them have their `X-Forwarded-For` believed, so per-address limits count each player rather than the proxy. |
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
| `POST /api/games` | game package with a bearer token | 201 and the play link. Signed-out uploads receive 401. |
| `GET /api/me/projects` | (bearer token) | Games kept in this account (C11c), newest first: `id`, `name`, `revision`, `updatedAt`, `chars`. |
| `POST /api/me/projects` | the project file | 201 and the entry, revision 1. The name comes from the file. |
| `GET /api/me/projects/{id}` | (bearer token) | The entry and its `document`. |
| `PUT /api/me/projects/{id}?base=N` | the project file | The entry, revision N + 1. 409 with `project` (the newer entry) when the stored revision is not N; nothing is overwritten. |
| `DELETE /api/me/projects/{id}` | (bearer token) | 204. |

Signed-in requests send `Authorization: Bearer <token>`. Errors are `{"error": "plain message"}`: 400 for bad input,
401 for a wrong code, password or session, 429 when a limit is reached, 503 when email is not set up.

- **What the database keeps.** PBKDF2-HMAC-SHA256 password hashes (600,000 iterations), and SHA-256 hashes of codes and session tokens; never a raw
  token or code. Sessions last 30 days. Codes last 15 minutes and allow 5 tries.
- **Kept games.** Each must be a project the server can open (`ProjectCodec`), at most 10 M characters, and at most
  50 per account. Another account's game answers 404. Deleting an account deletes its kept games.
- **No enumeration.** Register, sign-in and reset answer the same whether an email has an account or not.
- **Limits.** Sign-in: 5 failures per email and 10 per network address in 15 minutes. Emails: 5 per address in 15
  minutes. Code requests: 10 per network address in 15 minutes. These counters live in memory; a restart forgets them.
- **Behind a reverse proxy**, set `SPAWNKIT_TRUSTED_PROXIES` to the proxy's address. The server then reads the
  client's address from `X-Forwarded-For`, from the right, past trusted proxies. Without it, every request seems to
  come from the proxy and the per-address limits are shared by everyone. The header is never believed from other
  addresses, since any client can send it.

## The Arcade page (C11c)

`/` is a server-rendered page for players: every published game, newest first, with its likes and **Play**. Plain
HTML and CSS, no scripts, made for phone width.

Since C19 the pages use the owner's light grayscale palette, the same as the landing page
([design](design/2026-12-01-c19-grayscale.md)). The noslopify mark is drawn inline, so the page still loads no
images and keeps `default-src 'none'`.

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

## Deploy (C11c)

One server, a reverse proxy for HTTPS, and a nightly copy of the data. The owner runs these steps on their host;
nothing here needs a SpawnKit change. Paths and the domain are examples.

1. **Build** on a machine with the repository, then unpack `server.zip` on the host as `/opt/spawnkit`:

   ```sh
   ./kotlin build -m webPlayer -v release
   ./kotlin package -m server
   python3 tools/server-distribution.py server.zip
   ```

2. **Settings** go in `/etc/spawnkit.env`, readable only by root (`chmod 600`). Never commit it.

   ```sh
   HOST=127.0.0.1
   PORT=8080
   SPAWNKIT_DATA_DIR=/srv/spawnkit
   SPAWNKIT_TRUSTED_PROXIES=127.0.0.1
   SPAWNKIT_SMTP_HOST=smtp.example.org
   SPAWNKIT_SMTP_USER=...
   SPAWNKIT_SMTP_PASSWORD=...
   SPAWNKIT_SMTP_FROM=SpawnKit <no-reply@arcade.example.org>
   ANTHROPIC_API_KEY=...
   OPENAI_API_KEY=...
   ```

   Leave `SPAWNKIT_LOCAL` unset: in production, codes go only by email.

3. **A service** that starts at boot, as its own user, with the data directory as its only writable place:

   ```ini
   # /etc/systemd/system/spawnkit.service
   [Unit]
   Description=SpawnKit server
   After=network-online.target

   [Service]
   User=spawnkit
   EnvironmentFile=/etc/spawnkit.env
   ExecStart=/usr/bin/java -Dio.ktor.development=false -cp "/opt/spawnkit/lib/*" dev.spawnkit.ApplicationKt
   Restart=on-failure
   ProtectSystem=strict
   ReadWritePaths=/srv/spawnkit
   NoNewPrivileges=true

   [Install]
   WantedBy=multi-user.target
   ```

   `useradd --system spawnkit`, `mkdir -p /srv/spawnkit && chown spawnkit /srv/spawnkit`, then
   `systemctl enable --now spawnkit`.

4. **HTTPS** with Caddy, which gets and renews the certificate and adds `X-Forwarded-For`:

   ```
   # /etc/caddy/Caddyfile
   arcade.example.org {
       reverse_proxy 127.0.0.1:8080
   }
   ```

   A host platform that terminates TLS itself works the same way: point it at port 8080 and put its address in
   `SPAWNKIT_TRUSTED_PROXIES`.

5. **A nightly copy** of the database and the games, kept for 14 days (see Backups below):

   ```sh
   # /etc/cron.daily/spawnkit-backup
   #!/bin/sh
   set -e
   day=$(date +%F)
   mkdir -p /backups/spawnkit
   sqlite3 /srv/spawnkit/spawnkit.db ".backup /backups/spawnkit/spawnkit-$day.db"
   tar -C /srv/spawnkit -czf /backups/spawnkit/arcade-$day.tar.gz arcade
   find /backups/spawnkit -type f -mtime +14 -delete
   ```

   Copy `/backups` off the host too: a copy on the same disk does not survive the disk.

6. **Check it.**
   - `curl https://arcade.example.org/health` answers `ok`.
   - `/api/server` says whether email sign-in and AI are available.
   - `/` shows the Arcade page.
   - In the builder, Project → Account → Server address is `https://arcade.example.org`. The address is the
     creator's choice, so a builder works with any SpawnKit server.

## Deploy on Azure (C11c)

The owner's choice (2026-11-29): one Azure virtual machine running the steps above. A VM keeps the SQLite file on
a normal disk; Azure App Service and Container Apps would put it on a network share, where SQLite's locking is not
reliable. `arcade.example.org` stands for the owner's domain.

1. **Create the VM** in the Azure portal (Virtual machines → Create):
   - Image **Ubuntu Server 24.04 LTS**. Size **B2ats v2** or **B1s** (1 GiB; both are in Azure's free tier for 12
     months, and Azure for Students credit covers them). Authentication: **SSH public key**, user `azureuser`.
   - Inbound ports: **SSH (22)**, **HTTP (80)** and **HTTPS (443)**. Then, in the VM's Networking page, limit the SSH
     rule's source to your own IP address.
   - In the public IP's configuration, set the assignment to **Static**, so the address survives restarts.
2. **Point the domain at it.** At the domain's DNS provider, add an `A` record for `@` (and one for `www` if wanted)
   with the VM's public IP. Wait until `nslookup arcade.example.org` answers with that IP: Caddy needs it to get the
   certificate.
3. **Prepare the VM** over SSH (`ssh azureuser@arcade.example.org`):

   ```sh
   sudo apt update && sudo apt install -y openjdk-21-jre-headless sqlite3 caddy python3
   sudo fallocate -l 1G /swapfile && sudo chmod 600 /swapfile && sudo mkswap /swapfile && sudo swapon /swapfile
   echo '/swapfile none swap sw 0 0' | sudo tee -a /etc/fstab
   sudo useradd --system spawnkit && sudo mkdir -p /srv/spawnkit /opt/spawnkit && sudo chown spawnkit /srv/spawnkit
   ```

   The swap file gives a 1 GiB VM room for Java.
4. **Settings and service:** steps 2–4 of [Deploy](#deploy-c11c), with your domain in the Caddyfile and in
   `SPAWNKIT_SMTP_FROM`. Add `JAVA_TOOL_OPTIONS=-Xmx512m` to `/etc/spawnkit.env` on a 1 GiB VM. To send `www` to the
   bare domain, add a second site to the Caddyfile:

   ```
   www.arcade.example.org {
       redir https://arcade.example.org{uri} permanent
   }
   ```
   - **Email.** Azure blocks outbound port 25, so use an email service on port 587 (for example Brevo, Mailjet or
     Resend, which have free plans): `SPAWNKIT_SMTP_HOST`, `SPAWNKIT_SMTP_PORT=587`, user, password and a `From`
     address on your domain. The service asks for DNS records (SPF, DKIM) on the domain so mail is not marked as spam.
5. **The install command.** Builds reach `/opt/spawnkit` only through one root-owned script on the VM,
   `/usr/local/bin/spawnkit-install-v2`. It reads a server distribution ZIP (`tools/server-distribution.py`) from standard input, validates the
   files in a private staging directory and switches the service to the new build. It restores the previous build
   if the new one fails its health check. `spawnkit-install-v2 --rollback` restores the previous build on demand.
   Copy it with `scp tools/host/spawnkit-install azureuser@arcade.example.org:spawnkit-install-v2`. On the VM, run
   `sudo install -o root -g root -m 755 ~/spawnkit-install-v2 /usr/local/bin/spawnkit-install-v2`.
6. **Install the server** from the repository on your computer:

   ```sh
   sh tools/deploy-server.sh deploy@arcade.example.org            # build here, upload, install
   sh tools/deploy-server.sh deploy@arcade.example.org --rollback # back to the previous build
   ```

   Run it again for each update; the data in `/srv/spawnkit` and the settings stay. Or deploy from GitHub (below).
7. **Backups:** step 5 of [Deploy](#deploy-c11c), plus a copy off the VM: enable **Azure Backup** for the VM (daily,
   in the VM's Backup page), or copy `/backups/spawnkit` to your computer with `scp` now and then.
8. **Check it:** step 6 of [Deploy](#deploy-c11c). `sudo journalctl -u spawnkit -f` shows the server's log; the
   startup line lists the settings it found (never the keys).

### Passwords when upgrading an existing server

The PBKDF2 server keeps existing accounts and sessions. People whose passwords were hashed with Argon2id must use
**Reset password** in Project → Account before signing in again. On a host with existing accounts, verify that the
configured SMTP provider delivers a reset code before upgrading. The email reset keeps the account and its games.
A build rollback restores the older password verifier, so passwords reset or created under PBKDF2 need a reset again
if the host rolls back to Argon2id.

### Deploy from GitHub

The **deploy** workflow (`.github/workflows/deploy.yml`) deploys only when you run it: GitHub → Actions → deploy →
**Run workflow** on `main`. Select a branch, tag or commit whose revision is already in the history of `main`,
or tick **rollback**. Only the repository owner can run the deploy. A runner without production credentials tests
and packages the selected revision. A separate production runner streams that package to `spawnkit-install-v2` and
checks `https://<host>/health`. The workflow runs only when dispatched.

The `deploy` user runs `spawnkit-install-v2` through sudo. The installer accepts only the expected distribution files
and the service runs them as the unprivileged `spawnkit` user. One-time setup:

1. On the VM: `sudo useradd --create-home --shell /bin/bash deploy && sudo passwd -l deploy`, then the sudo rule
   `deploy ALL=(root) NOPASSWD: /usr/local/bin/spawnkit-install-v2` in `/etc/sudoers.d/spawnkit-deploy`
   (`chmod 440`, check it with `sudo visudo -cf /etc/sudoers.d/spawnkit-deploy`).
2. On your computer, make a key only for GitHub: `ssh-keygen -t ed25519 -N "" -f deploy_key`. Put `deploy_key.pub`
   in `/home/deploy/.ssh/authorized_keys` on the VM (folder 700, file 600, owned by `deploy`).
3. Pin the VM's host key: `ssh-keyscan -t ed25519 <IP>`, written as `<domain>,<IP> ssh-ed25519 AAAA…`. Compare its
   fingerprint (`ssh-keygen -lf`) with the one your own SSH client trusts.
4. In GitHub → Settings → Environments, create **production** with secrets `DEPLOY_SSH_KEY` (the content of
   `deploy_key`) and `DEPLOY_KNOWN_HOSTS` (the pinned line), and variables `DEPLOY_HOST` (the domain) and
   `DEPLOY_USER` (`deploy`). Under **Deployment branches and tags**, select specific branches and tags and add
   **Branch** `main` as the sole rule. Then delete the local `deploy_key`.

When upgrading an existing host, replace the legacy sudo rule with the v2 rule using `visudo`.

The server's keys and SMTP password stay in `/etc/spawnkit.env` on the VM and are never in GitHub.

### Live on Azure (2026-11-29)

The owner's VM (Ubuntu 24.04, 2 vCPUs, 836 MB RAM with 1 GiB swap) runs these steps, set up over SSH from the
repository with `tools/deploy-server.sh`. From outside: `/health` answers `ok` over HTTPS with a Let's Encrypt
certificate, `http://` redirects to `https://` (308), `www` redirects to the bare domain (301), the Arcade page
answers 200, and `/api/server` reports AI available and email sign-in off until SMTP is set.
The `deploy` user's key (now only in GitHub's production environment) installed a build and rolled it back through
`spawnkit-install`; the same key was refused `systemctl` and reading `/etc/spawnkit.env`.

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
