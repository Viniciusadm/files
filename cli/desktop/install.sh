#!/usr/bin/env bash
set -euo pipefail

cli="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
node="$(readlink -f "$(command -v node)")"
folder="${RELAY_INBOX:-Para o PC}"
downloads="$(xdg-user-dir DOWNLOAD 2>/dev/null || echo "$HOME/Downloads")"
output="${RELAY_OUTPUT:-$downloads/Relay}"
library="$HOME/.local/share/relay"
command="$HOME/.local/bin/relay"
actions="$HOME/.local/share/nemo/actions"
sender="$library/nemo-send"
log="${XDG_CACHE_HOME:-$HOME/.cache}/relay/nemo.log"
host="$library/chrome-host"
extension="$library/chrome"
extension_id="fapmbpdngejedcofanfdedcmgfpndiog"

[ -d "$cli/../node_modules/esbuild" ] || npm ci --prefix "$cli/.."
npm run build --prefix "$cli"
mkdir -p "$library" "$(dirname "$command")" "$actions" "$output"
install -m 755 "$cli/dist/relay.mjs" "$library/relay.mjs"

cat > "$command" <<EOF
#!/bin/sh
exec "$node" "$library/relay.mjs" "\$@"
EOF
chmod 755 "$command"

cat > "$sender" <<EOF
#!/bin/sh
mkdir -p "$(dirname "$log")"
exec >>"$log" 2>&1
echo "\$(date '+%F %T') \$*"
status=0
for item in "\$@"; do
  [ -d "\$item" ] && { "$command" send --keep-folders --notify "\$item" || status=1; }
done
for item in "\$@"; do
  [ -d "\$item" ] || set -- "\$@" "\$item"
  shift
done
[ \$# -eq 0 ] || "$command" send --notify "\$@" || status=1
exit \$status
EOF
chmod 755 "$sender"

cat > "$actions/relay-send.nemo_action" <<EOF
[Nemo Action]
Name=Enviar para o celular
Comment=Envia a seleção para o celular pelo Relay
Exec=$sender %F
Icon-Name=phone
Selection=notnone
Extensions=any;
Quote=double
Terminal=false
EOF

install -m 644 "$cli/desktop/chrome-host.mjs" "$library/chrome-host.mjs"
cat > "$host" <<EOF
#!/bin/sh
RELAY_BIN="$command" RELAY_LOG="$(dirname "$log")/chrome.log" exec "$node" "$library/chrome-host.mjs"
EOF
chmod 755 "$host"

rm -rf "$extension"
cp -r "$cli/desktop/chrome" "$extension"

for browser in google-chrome google-chrome-beta google-chrome-unstable chromium BraveSoftware/Brave-Browser; do
  [ -d "$HOME/.config/$browser" ] || continue
  mkdir -p "$HOME/.config/$browser/NativeMessagingHosts"
  cat > "$HOME/.config/$browser/NativeMessagingHosts/com.relay.send.json" <<EOF
{
  "name": "com.relay.send",
  "description": "Relay",
  "path": "$host",
  "type": "stdio",
  "allowed_origins": ["chrome-extension://$extension_id/"]
}
EOF
done

if command -v cargo >/dev/null 2>&1; then
  root="$(cd "$cli/.." && pwd)"
  cargo build --release -p relay-desktop --manifest-path "$root/Cargo.toml"
  install -m 755 "$root/target/release/relay-desktop" "$HOME/.local/bin/relay-desktop"
  mkdir -p "$HOME/.local/share/icons/hicolor/256x256/apps" "$HOME/.local/share/applications"
  install -m 644 "$root/gui/assets/icon.png" "$HOME/.local/share/icons/hicolor/256x256/apps/relay-desktop.png"
  cat > "$HOME/.local/share/applications/relay-desktop.desktop" <<EOF2
[Desktop Entry]
Type=Application
Name=Relay
Comment=Envia e recebe arquivos e textos do celular
Exec=env RELAY_BIN=$command $HOME/.local/bin/relay-desktop
Icon=relay-desktop
Terminal=false
Categories=Network;FileTransfer;Utility;
StartupWMClass=relay-desktop
EOF2
  echo "App Relay instalado no menu (relay-desktop)."
else
  echo "Instale o Rust (cargo) para compilar também o app gráfico relay-desktop."
fi

if command -v meson >/dev/null 2>&1 && command -v msgfmt >/dev/null 2>&1 && pkg-config --exists gtk+-3.0 libhandy-1 x11 xext 2>/dev/null; then
  root="$(cd "$cli/.." && pwd)"
  build="$(mktemp -d)"
  trap 'rm -rf "$build"' EXIT
  meson setup "$build" "$root/screenshot" --prefix "$HOME/.local" --buildtype release
  meson install -C "$build"
  ln -sfn relay-screenshot "$HOME/.local/bin/gnome-screenshot"
  applications="$HOME/.local/share/applications"
  sed -e "s#^Exec=.*/relay-screenshot#Exec=$HOME/.local/bin/gnome-screenshot#" -e '1a StartupWMClass=gnome-screenshot' \
    "$applications/com.relay.Screenshot.desktop" > "$applications/org.gnome.Screenshot.desktop"
  sed -i '1a NoDisplay=true' "$applications/com.relay.Screenshot.desktop"
  screenshot=1
  echo "App Captura de tela do Relay instalado no lugar do gnome-screenshot (relay-screenshot)."
else
  screenshot=
  echo "Para instalar também a captura de tela: sudo apt install meson libgtk-3-dev libhandy-1-dev gettext"
fi

echo "Menu do Nemo: \"Enviar para o celular\" (log em $log)"
echo "Chrome: em chrome://extensions ative o modo do desenvolvedor e use \"Carregar sem compactação\" em $extension"
echo "Instalado. Pasta de recebimento: $output"
echo "Depois de relay login e relay pair: $command mkdir \"$folder\""
echo "Comandos para atalhos de teclado:"
echo "  $command pull \"$folder\" --out \"$output\" --notify"
echo "  $command copy \"$folder\" --notify"
echo "  $command link \"$folder\" --notify"
if [ -n "$screenshot" ]; then
  echo "  $HOME/.local/bin/relay-screenshot --area --link"
  echo "  $HOME/.local/bin/relay-screenshot --interactive"
fi
