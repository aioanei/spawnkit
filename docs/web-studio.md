# noslopify web and Studio entry

The browser landing is the public entry point. **Start creating** opens the Compose creator. Visitors can browse
templates, play a fresh copy of a game, or edit its first level with the standard object, rule, drag, undo, and
playtest tools. The landing page loads without the Kotlin or Skiko runtime. The web app loads those files when a
visitor opens a Studio or playable example link.

[Desktop landing](media/web-landing-desktop.webp) · [Phone landing](media/web-landing-phone.webp) ·
[Guest Studio](media/web-landing-studio.webp) · [Android first launch](media/web-landing-android.webp)

Android and iOS enter the shared creator directly. On first use it offers a blank game, templates, AI and, where
the platform has a project picker, opening a file. Returning creators resume their latest readable draft. The
recovery dialog still handles damaged drafts and previous versions. Phone layouts put tools in a collapsible panel
below the canvas. The expanded layout has collapsible scene tools beside the canvas.

## Guest work and accounts

- Each browser origin has one local working draft. Playing an example uses an isolated runtime and never opens,
  saves or replaces that draft. Editing a new template uses the editor's confirmation if a draft has unsaved edits.
- Account save and open, browser publishing, and a live AI request explain why sign-in is needed when requested.
  Sign-in opens over the same session. After sign-in, **Save to my account** saves the current game, and **Open
  Release Manager** returns to publishing. The creator still confirms the publish itself.
- The browser holds its account session in memory. Reloading or leaving the Studio ends that browser-app session.
  Local draft recovery and account copies are independent of it.
- The public object library is the existing built-in Add palette. Marketplace transactions and managed native
  builds still depend on their planned services. The AI's included scripted examples remain labelled. Live AI
  requires an account on a server that offers it. Web ZIP export uses the Android or desktop builder.

## Run and host

```text
./kotlin run -m webApp
./kotlin build -m webApp -v release
```

Serve the complete webApp output directory over HTTP(S), including the original `.mjs` and `.wasm` files with
JavaScript and WebAssembly MIME types. Routes use query parameters so the app also works from subdirectories
without a history fallback.

To connect accounts and the public Arcade, set the built distribution's `spawnkit-server` meta tag in
`index.html` to the Arcade origin. For example, serve the creator distribution at `/studio/` on the Arcade host
and use `content="/"`. Keep the Arcade at `/` and pass the rest of its existing routes to Ktor. This shares an
origin with the API and avoids browser cross-origin requirements. With an empty value the page links to a bundled
Coin Dash demo, and account sign-in lets the creator enter an address. See the existing [Arcade host setup](arcade-hosting.md).


### Production on noslopify.com

Build the web app with the release command above. Put the complete output in a versioned directory under
`/srv/spawnkit-web/releases/`, and set the built `index.html` meta tag to
`<meta name="spawnkit-server" content="/arcade">`. The Arcade links use that path, and the builder uses the
same HTTPS origin for its API requests. Point `/srv/spawnkit-web/current` at the selected release.

Caddy serves the landing and Studio at the root and maps `/arcade` to the Ktor listing. It also keeps published
game URLs and the account and Arcade actions on the existing server. The response header rewrite sends visitors
back to the Arcade after signing in, signing out or liking a game.

```caddyfile
noslopify.com {
    encode gzip

    @server path /api /api/* /health /play /play/*
    handle @server {
        reverse_proxy 127.0.0.1:8080
    }

    @arcade path /arcade /arcade/
    handle @arcade {
        rewrite * /
        reverse_proxy 127.0.0.1:8080
    }

    @arcadeActions path /sign-in /sign-in/ /sign-out /sign-out/ /games /games/*
    handle @arcadeActions {
        reverse_proxy 127.0.0.1:8080 {
            header_down Location ^/$ /arcade
        }
    }

    handle {
        root * /srv/spawnkit-web/current
        header Cache-Control "no-cache"
        file_server
    }
}

www.noslopify.com {
    redir https://noslopify.com{uri} permanent
}
```

Validate the Caddyfile before reloading Caddy. Verify that the landing opens at `/`, the editor opens with
`?studio`, the Arcade lists games at `/arcade`, and `/health` and `/api/server` still respond. To roll back the
frontend, restore the previous release symlink, or restore the original Caddyfile if this was the first launch.

## Visual direction

The landing uses an instruction-sheet palette with a dark green studio frame and a yellow edit action. The
headline and one featured scene establish the first fold, and the template shelf is a short, quieter second
section. System sans-serif keeps navigation and copy legible across platforms. A monospace label identifies the
active scene. The shared studio uses the dark mat palette and drawn toolbar symbols so the same icons work across
platforms and in Wasm. The game examples and template thumbnails use engine renders. The Sky Hopper
[cloud forest](../presets/sky-hopper/cloud-forest.png) is a sprite in the editable preset. The built-in ImageGen
tool created it from a prompt for a 16-bit platformer backdrop with petrol-blue sky, mint cloudbanks, distant
floating cliffs and a forest silhouette, leaving a quiet area behind the HUD.

SuperDesign explored the instruction sheet and a dark arcade-cabinet layout, the guest workspace and compact
entry, and a reusable featured-template frame. The implementation uses the sheet layout and borrows the dark
game bezel from the arcade direction. AntiSlop's contrast checker measured 6.60:1 for the landing's secondary
text, 9.59:1 for the primary button, 9.62:1 for studio secondary text, and 9.63:1 for yellow action text.
[SuperDesign canvas](https://superdesign.dev/teams/c93df62f-579b-416f-a0d5-8221765f50dc/projects/4614ad94-26b0-44e8-b9f9-e61eba77d6b5)
