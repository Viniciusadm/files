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

echo "Menu do Nemo: \"Enviar para o celular\" (log em $log)"
echo "Instalado. Pasta de recebimento: $output"
echo "Depois de relay login e relay pair: $command mkdir \"$folder\""
echo "Comandos para atalhos de teclado:"
echo "  $command pull \"$folder\" --out \"$output\" --notify"
echo "  $command copy \"$folder\" --notify"
echo "  $command link \"$folder\" --notify"
