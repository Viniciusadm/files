# Relay Screenshot

A fork of [GNOME Screenshot](https://gitlab.gnome.org/Archive/gnome-screenshot) 41.0 with a **Copiar link** button that uploads the picture to Relay and copies a public link that lasts 5 minutes. It has its own command (`relay-screenshot`), application id (`com.relay.Screenshot`) and settings (`com.relay.screenshot`).

The link is created by `relay share`, so it uses the CLI's server and token. The uploaded copy is **not encrypted**: anyone with the address can see it until it expires. The command is looked up in `RELAY_BIN`, then in the `PATH`, then in `~/.local/bin/relay`.

| Command | What it does |
| --- | --- |
| `relay-screenshot --interactive` | Opens the window to choose what to capture, then the preview with **Copiar link** |
| `relay-screenshot --area --link` | Selects an area and copies the link straight away |
| `relay-screenshot --window --link` / `relay-screenshot --link` | Same, for the current window or the whole screen |

Every option of `gnome-screenshot` still works. Outside GNOME Shell the capture needs an X11 session.

## Build

```bash
sudo apt install meson libgtk-3-dev libhandy-1-dev gettext
meson setup build screenshot --prefix ~/.local
meson install -C build
```

`cli/desktop/install.sh` does the same when these packages are present, and also puts the fork in the place of the original for the current user: `~/.local/bin/gnome-screenshot` points to it, so the desktop's Print shortcuts use it when `~/.local/bin` comes first in the `PATH`, and the original's menu entry (`org.gnome.Screenshot`) opens it, which keeps favorites and launcher history. The system package is not touched. To go back:

```bash
rm ~/.local/bin/gnome-screenshot ~/.local/share/applications/org.gnome.Screenshot.desktop
sed -i '/^NoDisplay=true$/d' ~/.local/share/applications/com.relay.Screenshot.desktop
```

## License

GPL-2.0-or-later, see `COPYING`. It runs `relay` as a separate program.

Changed from version 41.0 on 2026-12-23:

- `src/screenshot-share.c` and `src/screenshot-share.h` are new; `src/gnome-screenshot.c` became `src/main.c`.
- `src/screenshot-application.c`, `src/screenshot-config.*`, `src/screenshot-dialog.*` and `data/ui/screenshot-dialog.ui`: link button, `--link` option, and fixes for a dialog used after being closed and for a process left running when the capture fails.
- `src/screenshot-interactive-dialog.c`, `src/screenshot-utils.h`, `src/screenshot-backend-shell.c`, `data/` and the Meson files: new names and ids, and a build that works with current Meson versions.
- The app is started by its command and no longer through a D-Bus service file.
- Only the Brazilian Portuguese translation was kept; the AppStream, Flatpak and GitLab CI files were removed.
