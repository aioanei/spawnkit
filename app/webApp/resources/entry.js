"use strict";

const parameters = new URLSearchParams(location.search);
const preview = parameters.get("play");
const server = configuredServer();

if (server) {
    document.getElementById("studio-mount").dataset.server = server.origin;
    for (const link of document.querySelectorAll("[data-arcade]")) link.href = server.href;
    document.getElementById("arcade-public").hidden = false;
    document.getElementById("arcade-local").hidden = true;
}

if (preview !== null || parameters.has("studio")) {
    document.getElementById("landing").hidden = true;
    document.getElementById("studio-view").hidden = false;
    document.title = preview === null ? "Studio — noslopify" : "Play an example — noslopify";
    if (preview !== null) {
        document.getElementById("studio-mode").textContent = "Play";
        const edit = document.getElementById("example-edit");
        edit.href = "?" + new URLSearchParams({ studio: "", template: preview });
        edit.hidden = false;
        document.getElementById("example-back").hidden = false;
    }
    void loadStudio();
}

function configuredServer() {
    const value = document.querySelector('meta[name="spawnkit-server"]').content.trim();
    if (!value) return null;
    try {
        const url = new URL(value, location.href);
        return url.protocol === "https:" || url.protocol === "http:" ? url : null;
    } catch {
        return null;
    }
}

async function loadStudio() {
    const loading = document.getElementById("studio-loading");
    const showLoadingMessage = (message) => {
        if (loading.hidden) return;
        document.getElementById("studio-message").textContent = message;
        document.getElementById("studio-retry").hidden = false;
    };
    const timeout = setTimeout(() => {
        showLoadingMessage("Studio is still loading. The first download can take longer on a slow connection.");
    }, 45000);
    try {
        const scripts = document.getElementById("studio-scripts").content.querySelectorAll("script");
        if (!scripts.length) throw new Error("Studio bundle is missing");
        for (const source of scripts) {
            await new Promise((resolve, reject) => {
                const script = document.createElement("script");
                for (const { name, value } of source.attributes) script.setAttribute(name, value);
                script.textContent = source.textContent;
                script.onload = resolve;
                script.onerror = reject;
                document.head.append(script);
                if (!script.src && script.type !== "module") resolve();
            });
        }
    } catch {
        clearTimeout(timeout);
        showLoadingMessage("Studio couldn’t open. Check your connection or try a browser with WebAssembly support.");
    }
}
