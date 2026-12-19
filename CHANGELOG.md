# Changelog

All notable changes to Hashlark are listed here. The format follows [Keep a Changelog](https://keepachangelog.com/), and versions follow [Semantic Versioning](https://semver.org/).

## [Unreleased]

## [0.5.0] - 2026-12-19

### Added

- Find search sites by name, category or website address on Android and desktop. Enable and test several sites together.
- Review signed site packs, select which sites to enable, and share a setup by QR code or link. API keys stay on the original device.
- Share a page with Hashlark from an Android browser or drag a link from a desktop browser. Connect a Jackett or Prowlarr feed without typing a name.
- Choose Hashlark, an installed client, a paired device or **Ask each time** under **Settings → Download with**.

### Fixed

- Android asks which app to use when the preferred magnet handler is missing or unset.
- Site pack installation checks that the publisher matches the one shown during review.

## [0.4.0] - 2026-11-12

### Added

- **Edit trackers** for a torrent, in its Trackers tab on desktop, in the web UI and on Android. Add trackers (paste many, one per line), change a URL or remove one, then click **Save**. Up to 100 trackers. An empty list is allowed. See [Trackers](docs/user-guide.md#trackers).
- **Reannounce** asks the trackers and DHT for peers now. It works on one torrent or a selection of downloading or seeding torrents. Peers drop for a moment.
- **Force recheck** re-verifies all downloaded data, for one torrent or a selection. It asks for confirmation first and can take minutes for a big torrent. See [Pause, Stop and other actions](docs/user-guide.md#pause-stop-and-other-actions).

## [0.3.0] - 2026-11-11

### Added

- **Search links on desktop.** Another app or a web page can start a search by opening `hashlark://search?q=<text>&cat=<categories>&imdb=<IMDb id>`. The link starts Hashlark, or goes to the running app, brings the window to the front and runs the search. The installers register the `hashlark:` link scheme. See [Starting a search from another app](docs/user-guide.md#starting-a-search-from-another-app).

## [0.2.1] - 2026-11-10

### Fixed

- The desktop app no longer closes right after it starts. Two TLS crypto backends were built in, so rustls could not choose one and stopped the app at its first secure connection. The app now picks one at startup. The server, command line and Android app were not affected.

## [0.2.0] - 2026-11-10

### Added

- **Built-in torrent client** ([ADR 0017](docs/adr/0017-built-in-torrent-client.md)). Hashlark now downloads and seeds torrents itself, on desktop, on the headless server and on Android, so no other client is needed. It's on by default; turn it off in Settings to send results to your own client as before.
  - Downloads page: Pause, Stop and Force start; filters and a queue you can reorder; seeding limits; connection limits; a weekly speed schedule with a turtle toggle; keep awake, "When all done" and on-battery rules; a one-time notice before the first download.
  - Adding: Download on a result (Shift+click opens the Add dialog), pasting a magnet link, `.torrent` files, Hashlark as the magnet handler, a watched folder, and creating torrents on desktop and server.
  - Torrent traffic connects directly and never uses Tor or the search proxy. An optional SOCKS5 proxy covers TCP peers and trackers only.
  - Android: a foreground service with a progress notification, Wi-Fi only by default (with a setting for mobile data), and files in `Download/Hashlark`.
  - Server: `[torrents]` in `hashlark.toml`, the `/api/v1/torrents` routes, and port 6881 over TCP and UDP.
- **Send results to another device on the same network** ([ADR 0016](docs/adr/0016-lan-device-handoff.md)). The phone sends a magnet to the computer, which opens it in its torrent client, and the computer can send to the phone too.
  - Devices find each other with mDNS, or by a typed address. They pair once with a 6-digit PIN using SPAKE2, and links are encrypted with ChaCha20-Poly1305, with replay protection. No account or cloud is involved.
  - Desktop: **Settings â†’ Devices on this network** (off by default) and **Send to device** in the result details.
  - Android: **Send to computer** on results, plus **Settings â†’ Devices on this network** with the phone's address and **Show pairing PIN**. It runs only while the app is open.
  - New crate `hashlark-lan`, with `lan-send` and `lan-receive` examples for testing.
- **Public Domain Torrents** (built in): about 1,000 classic films in the public domain, with the `.torrent` for each format on the film's page.
- Definitions: `search.body` sends a templated request body (JSON by default) for APIs that don't take query parameters or forms.

### Fixed

- XML and RSS results are read even when a proxy appends a script after the closing tag (Cloudflare does this), instead of failing with "not XML".
- `hashlark-cli defs test --live` resolves names over encrypted DNS like the app, so definitions for sites blocked at the DNS level can be tested; `--system-dns` turns this off.

### Removed

- Releases no longer publish a Docker image to `ghcr.io`, and `docs/deploy/docker-compose.yml` is gone. The `Dockerfile` stays, so you can build the image yourself (see [Running the server](docs/deploy/README.md#docker)).

## [0.1.2] - 2026-09-29

### Changed

- **Android search screen refactor.** Search controls sit above the results, which use the full width until one is opened. Details then open beside them only when two comfortable panes fit (about 840 dp and wider, after navigation, insets and text scale), and otherwise full-screen with the navigation hidden, so the Galaxy Z Fold7 inner display (about 750 Ã— 832 dp) uses list â†’ full-screen details.
  - Rows show a two-line filename with labelled size, seeds (unknown is not zero) and sources, and one save action; the details have the primary "Open in client" action, copy, share, `.torrent`, source links and expandable technical information.
  - A visible sort control, clearer provider status (partial failure, stopped search, no provider enabled), a filter sheet or dialog that applies only on Apply, a green warm-neutral theme (dark mode and dynamic colour kept), and a sidebar from 1200 dp.
  - Not yet verified on a physical Fold7: hinge behaviour, the soft keyboard and TalkBack.

## [0.1.1] - 2026-09-29

### Added

- **Android app** (Kotlin, Jetpack Compose, Material 3; Android 8.0 and newer), standalone: the Rust core runs inside the app through UniFFI.
  - Every desktop feature except API keys and the click-to-pick definition editor: streaming search with provider status, filters and paging, result details, magnet handoff to a torrent client (with copy and share as fallback), `.torrent` saving to Downloads (a "Save as" picker on Android 9 and older), providers with health, logins, tests and per-provider network route, Torznab and definition import, signed definition repositories (with a trust-on-first-use key prompt), favourites, history, browser checks in a `WebView`, encrypted DNS, proxy, built-in Tor or Orbot, and update notices.
  - **Adaptive layouts** chosen by window size and fold posture, never by device: bottom bar, rail or drawer; one, two or three panes; a results table on wide windows; tabletop and book postures for foldables; and no state lost when folding, rotating or resizing.
  - Android extras: search from the share sheet or the text-selection menu, IMDb links become exact searches, `hashlark://` links and `.yml` files, launcher shortcuts (including the last searches), background repository sync with WorkManager, Material You colours, drag and drop of a magnet into another app, keyboard and mouse support.
  - Signed APKs per ABI plus a universal APK on GitHub Releases, with `SHA256SUMS` and the signing-certificate fingerprint.
- Core: `Engine::fetch_torrent`, `Engine::preview_repo` (shows a repository's signing key before it is trusted), and bundled root certificates for TLS on Android.
- **Search engine**
  - Searches all enabled providers in parallel, with per-provider timeouts.
  - Results stream in as each provider answers; duplicates are merged by infohash and ranked.
- **Providers**
  - Internet Archive (built in).
  - Definitions for Linuxtracker, Academic Torrents and FOSS Torrents.
  - Torznab endpoints (Jackett, Prowlarr, Bitmagnet).
  - Import your own YAML definitions.
- **Definition engine**
  - HTML (CSS selectors), JSON (JSONPath) and XML/RSS.
  - Filters, templates and form or cookie login.
  - Static feeds, mirror fallback, and details-page resolution.
  - Tooling: `defs new`, `defs lint`, `defs test` (with `--record`), `defs schema`, and hot reload.
- **Definition repositories**: signed with Ed25519, with the signing key pinned on first use; synced daily.
- **Network**
  - DNS-over-HTTPS on by default (Cloudflare, Quad9, Google or a custom resolver).
  - Global and per-provider proxy, and Tor through a SOCKS address.
  - A per-site rate limit.
  - Detection of blocking and of browser checks, with a desktop flow to pass a browser check.
- **Provider health**: success rate and latency are tracked; failing providers are paused and retried with backoff.
- **Desktop app** for Windows, macOS and Linux (Tauri + Svelte):
  - search, details, favourites, history, providers, repositories and settings;
  - light and dark themes;
  - hands magnets to the OS; saves `.torrent` files;
  - signed auto-updates.
- **Headless server**
  - Web UI and REST/SSE API (OpenAPI).
  - Torznab endpoint for Sonarr and Radarr.
  - API keys and TLS.
  - Docker image and systemd unit.
- **Privacy**: no telemetry. Credentials are kept in the OS keychain, or in an owner-only file on servers.
