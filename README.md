# Relay

Relay keeps files, notes and checklists in folders, end-to-end encrypted, and moves them between your phone and your computer. This repository holds five clients of Manage API, a private Laravel backend that is not published:

| Client | Folder | What it is for |
| --- | --- | --- |
| Android app | [`app/`](app) | The main app: folders, secure folders behind a PIN, chunked uploads up to 1 GB, gallery, video player, share target, offline sync |
| Web app | [`web/`](web) | Use your files from any computer's browser: drag and drop, paste with Ctrl+V, previews, notes, transfers panel |
| CLI | [`cli/`](cli) | `relay send`, `relay pull --watch` and friends, for scripts and automation |
| Desktop app | [`gui/`](gui) | A native window (Rust, egui) to send and fetch files and texts by drag and drop; it drives the CLI |
| Screenshot tool | [`screenshot/`](screenshot) | GNOME Screenshot with a button that copies a 5-minute link to the capture; it drives the CLI |

The web app and the CLI share the API code in [`core/`](core). The cryptography and the pure helpers (envelopes, streaming GCM, pairing, PIN key derivation, file kinds, `formatBytes`) are written in Rust in [`core/rust`](core/rust) and compiled to WebAssembly, so both run the same code.

Other clients of the same backend: [`calendar`](https://github.com/Viniciusadm/calendar), [`exercises`](https://github.com/Viniciusadm/exercises), [`oklo`](https://github.com/Viniciusadm/oklo) and [`finances`](https://github.com/Viniciusadm/finances).

## How the encryption works

Folder names, notes, checklist items, file names and file contents are encrypted on the device with AES-256-GCM before they are sent. The server only stores ciphertext.

- The 256-bit key is created on the phone and never goes to the server in the clear.
- Files are stored as `IV (12 bytes) + ciphertext + tag (16 bytes)`. The web app and the CLI encrypt and decrypt this format in streaming (AES-CTR plus an incremental GHASH, in the Rust core compiled to WebAssembly), so large files never sit whole in memory before being sent.
- Secure folders use a second key, wrapped with PBKDF2-SHA256 (200,000 iterations) over `globalKey:PIN`. The web app unlocks them with the same PIN; the CLI reads it from `RELAY_PIN`.

### Bringing the key to a computer

The computer shows a code like `D4JAA-TWZHC`. On the phone, open **Configurações → Conectar computador** and type it.

Under the hood, the computer creates an ephemeral P-256 key pair and posts the public key. The code is the first 50 bits of its SHA-256, so the phone can check it is talking to the computer you are looking at and not a key swapped in by the server. The phone derives a shared secret with ECDH, encrypts the key with it and posts it back. The pairing lives for 10 minutes in the server cache and is read once.

Pasting the key by hand still works: **Configurações → Chave de criptografia → Copiar chave** on the phone.

## Android app

Requirements: JDK 11+, Android SDK with `compileSdk` 36, Android 7.1+ (`minSdk` 25). AGP 9.2.1 and Kotlin 2.2.10, from [`gradle/libs.versions.toml`](gradle/libs.versions.toml).

The backend address comes from `API_BASE_URL` in `local.properties`, which is not versioned. Without it the app points to `https://example.invalid/`:

```properties
API_BASE_URL=http://10.0.2.2:8000/api/
```

```bash
./gradlew installDebug
./gradlew testDebugUnitTest
```

The release build is signed only when `local.properties` has `RELEASE_STORE_FILE`, `RELEASE_STORE_PASSWORD`, `RELEASE_KEY_ALIAS` and `RELEASE_KEY_PASSWORD`.

**Configurações → Gravador de Voz** creates a token that can only post to `POST hooks/voice`, the webhook of the Gravador de Voz app. Recordings and their transcripts wait in a server inbox in the clear until the app syncs: it downloads them, encrypts them into the **Gravações** folder and deletes the server copy.

Press and hold a folder and tap **Ocultar** to keep it, its subfolders and their files out of the folder list, gallery, search and notifications. Hidden folders stay one tap away, in **Ocultas** at the end of the folder list. This is not a lock: there is no PIN and the encryption is the same. The mark is the `isHidden` field of `channels` and `folders`, so it survives a reinstall; the web app and the CLI ignore it.

The app syncs when it opens, every 30 seconds while it is on screen and every 15 minutes in the background, so whatever you send from the computer shows up when you open it.

## Web app and CLI

Requires Node.js 20+. From the repository root:

```bash
npm install
npm test          # core (crypto interop with Node's AES-GCM) and the rest
npm run build     # web/dist and cli/dist
```

The WebAssembly build of the Rust core is committed in `core/src/wasm`, so the commands above do not need Rust. After changing `core/rust`, regenerate it with Rust, the `wasm32-unknown-unknown` target and `wasm-bindgen-cli` at the same version as the `wasm-bindgen` crate:

```bash
rustup target add wasm32-unknown-unknown
cargo install wasm-bindgen-cli --version 0.2.130
cargo test -p relay-core
npm run wasm --workspace core   # writes core/src/wasm/{relay_core.js,relay_core.d.ts,bytes.ts}
```

### Web app

```bash
cp web/.env.example web/.env   # VITE_API_URL=https://your-server/api
npm run dev --workspace web
```

`npm run build --workspace web` produces a static site in `web/dist` that works from any path. Serve it from any static host, or copy it into the Laravel `public/` folder (for example `public/relay`) to keep it on the same domain as the API. Without `VITE_API_URL`, the login screen asks for the server.

Sign in with the same e-mail and password as the app. The key stays in this browser only (`localStorage`); **Ajustes → Sair** removes it.

### CLI

```bash
npm run build --workspace cli
npm install -g ./cli          # installs the `relay` command

relay login --server https://your-server   # asks for e-mail and password once
relay pair                                 # type the code on the phone
```

`relay login` creates an API token that can only reach the files module and does not keep your password. You can also create one in the web app (**Ajustes → Linha de comando**) and run `relay login --server … --token manage_…`.

| Command | What it does |
| --- | --- |
| `relay send -k <folder…> [-t parent]` | Uploads a folder and recreates it and its subfolders. Running it again only sends what is missing |
| `relay send <files…> [-t folder] [-m text] [-r]` | Uploads files. Without `-t`, they go to the **Transferências** folder, created on first use |
| `relay note "text"` / `echo text \| relay note -` | Sends a note (a link to open on the phone, for example) |
| `relay pull [folder] [-o dir] [--delete] [--watch [s]]` | Downloads what arrived since the last pull; `--delete` moves instead of copying; `--watch` keeps going; `--notify` shows a desktop notification |
| `relay copy [folder] [--notify]` | Puts the last received item in the clipboard: text, picture or file (needs `xclip`, and ImageMagick for non-PNG pictures) |
| `relay text [folder] [--file <name or #id>] [--copy]` | Prints the text sent with the last received item (or with a given file), such as a recording's transcription |
| `relay link [folder] [--notify]` | Uploads an **unencrypted** copy of the last received file and copies a public link that lasts 5 minutes |
| `relay share <files…> [--name <name>] [--notify]` | Uploads an **unencrypted** copy of files on this computer and copies public links that last 5 minutes |
| `relay get <name or #id…>` / `relay get --latest 3` | Downloads specific files |
| `relay ls [folder] [--all]`, `relay folders` | Lists files and folders |
| `relay messages [folder] [--all] [-n N]` | Lists notes and files together, newest first (`historico`) |
| `relay rm <name or #id…>` / `relay rm --message <id…>` | Deletes files, or whole messages (text and files) |
| `relay mkdir`, `relay status`, `relay key show`, `relay key set -` (key from stdin) | Housekeeping |
| `relay config --default-folder <name>` | Changes the folder used when none is given |

On a Linux desktop with Nemo, `cli/desktop/install.sh` installs the `relay` command in `~/.local/bin` and an "Enviar para o celular" entry in the right-click menu: files go to the default folder, folders are recreated with their subfolders (`send -k`), and the output goes to `~/.cache/relay/nemo.log`. The script installs the npm dependencies when they are missing. It also installs a Chrome/Chromium extension (load `~/.local/share/relay/chrome` with "Load unpacked" in `chrome://extensions`) and its native messaging host: right-click an image, video, audio, link, selected text or the page to send it to the phone. Media is fetched with the browser's cookies and sent as a file, links and text go as notes, and the log is `~/.cache/relay/chrome.log`. Nothing runs in the background: it prints the `pull`, `copy` and `link` commands to bind to keyboard shortcuts, reading from the **Para o PC** folder so the computer does not download what it has just sent. After `relay login` and `relay pair`, run `relay mkdir "Para o PC"`. `RELAY_INBOX` and `RELAY_OUTPUT` change the two folders used in those commands.

Every command takes `--json`. With `--json` (or `RELAY_PROGRESS=json`) progress and errors go to stderr as one JSON object per line: `{"event":"progress","name","done","total"}`, `{"event":"done","name","path"}` and `{"event":"error","message"}`. `relay pair --json` prints `{"code","expiresAt"}` as soon as the code exists and `{"fingerprint"}` when the key arrives; SIGTERM cancels it. `relay login --password-stdin` reads the password from stdin, and `copy` and `link` take `--id <message>` to act on a given message instead of the latest one. For scripts and CI, the environment variables `RELAY_SERVER`, `RELAY_TOKEN`, `RELAY_KEY`, `RELAY_PIN`, `RELAY_FOLDER` and `RELAY_CONFIG_DIR` override the saved config (`~/.config/relay/config.json`, mode 600).

Folders are matched by name (accents and case ignored), by path (`Work/Invoices`) or by `#id`.

## Desktop app

`gui/` is a native app in Rust ([egui](https://github.com/emilk/egui)) that runs the `relay` command for every action and reads its `--json` output, so it uses the same config, key and token as the CLI. It looks for `RELAY_BIN`, then the CLI bundled in the Sideload package (`relay.mjs` and `node/` next to its `bin/` folder), then `relay` in the `PATH`, then `~/.local/bin/relay` (a `.mjs` path runs with `node`).

- Signs in (e-mail and password, or an API token) and pairs with the phone by showing the code, or by pasting the key.
- Drop files or folders anywhere on the window, or pick them, add an optional text and send with **Enviar** or Ctrl+Enter. Folders keep their subfolders (`send -k`); text alone becomes a note.
- Lists the selected folder's notes and files with search; each item can be downloaded, opened, copied (text or file), turned into a 5-minute public link or deleted. **Receber novos** runs `pull` into the downloads folder.
- Transfers panel with progress and speed, folder tree, new folders, secure folders unlocked with the PIN (kept in memory only), light or dark theme, refresh every 20 seconds.

```bash
cargo run --release -p relay-desktop
```

`cli/desktop/install.sh` also builds it, installs `~/.local/bin/relay-desktop` and adds **Relay** to the applications menu when `cargo` is available. Its own settings (downloads folder, theme) live in `~/.config/relay/desktop.json`.

### Sideload package

`gui/sideload.toml` describes the package for the Linux version of Sideload, which needs neither Node nor the CLI installed: it carries the app, the bundled CLI and an official Node with its license. `gui/sideload.sh` prepares those files in `target/`: it downloads the pinned Node version, checks its SHA-256, strips its symbols and builds the CLI and the app. The package is signed with the Android key set in `local.properties`, and `version_code` in `gui/sideload.toml` must grow on every release.

```bash
gui/sideload.sh
sideload-pack gui --out target/sideload
```

The `relay` command, the Nemo action, the Chrome extension and the screenshot app are not part of the package: they still come from `cli/desktop/install.sh`.

## Screenshots

`screenshot/` is a fork of GNOME Screenshot (GTK 3, GPL-2.0-or-later) with a **Copiar link** button that sends the capture through `relay share`. `relay-screenshot --area --link` selects an area and copies the link without opening the preview. `cli/desktop/install.sh` builds it when `meson`, `libgtk-3-dev` and `libhandy-1-dev` are installed. See [screenshot/README.md](screenshot/README.md).

## API contract

Every request sends `Accept: application/json`, and every response comes in an envelope with the payload in `body`. The app and the web app authenticate with `POST auth/login` and `Authorization: Bearer <token>`. The CLI uses `X-API-Token: <token>`, which the backend accepts on every files route below except setting or resetting the secure-folder PIN. On 429 or 503 the clients wait for `Retry-After` (or back off) and retry.

Endpoints used, relative to `API_BASE_URL`:

| Area | Endpoints |
| --- | --- |
| Session | `POST auth/login`, `POST logout`, `GET user` |
| API tokens (Bearer only) | `GET user/api-tokens`, `POST user/api-tokens`, `DELETE user/api-tokens/{id}` |
| Secure folders | `GET user/secure-folders/meta`, `POST user/secure-folders/verify`; Bearer only: `POST user/secure-folders/pin`, `POST user/secure-folders/reset` |
| Pairing | `POST files/pairings`, `GET files/pairings/pending`, `GET files/pairings/{id}`, `POST files/pairings/{id}/approve`, `DELETE files/pairings/{id}` |
| Folders | `GET channels`, `POST folders`, `PATCH folders/{id}`, `DELETE folders/{id}` |
| Messages | `GET folders/{folderId}/messages`, `GET messages/sync?since=&cursor=&limit=`, `POST messages` (JSON, multipart with files, or `uploadIds[]`), `POST messages/checklists`, `PATCH messages/{id}/move`, `PATCH messages/{id}/favorite`, `DELETE messages/{id}` |
| Checklist items | `POST messages/{messageId}/list-items`, `PATCH messages/{messageId}/list-items/{itemId}`, `PATCH messages/{messageId}/list-items/{itemId}/toggle`, `PATCH messages/{messageId}/list-items/reorder`, `DELETE messages/{messageId}/list-items/{itemId}` |
| Attachments | `GET attachments/{id}/download`, `PATCH attachments/{id}/rename`, `PATCH attachments/{id}/move`, `PATCH attachments/{id}/favorite`, `DELETE attachments/{id}`, `POST attachments/bulk-move`, `POST attachments/bulk-delete` |
| Uploads | `POST uploads`, `GET uploads/{uploadId}`, `POST uploads/{uploadId}/chunks`, `POST uploads/{uploadId}/complete`, `DELETE uploads/{uploadId}` |
| Voice recorder inbox | `GET files/inbox`, `GET files/inbox/{id}/download`, `DELETE files/inbox/{id}`; Bearer only: `POST user/api-tokens` with `scopes: ["voice"]` |

Uploads are sent in 2 MB chunks, in order; the size declared in `POST uploads` is the encrypted size (plain size + 28). `messages/sync` takes the `syncedAt` of the previous call as `since` and also returns deleted messages (with `deletedAt`) so clients can drop them.

The request and response shapes are in [`app/src/main/java/com/archieapps/relay/data/remote`](app/src/main/java/com/archieapps/relay/data/remote) and [`core/src`](core/src).
