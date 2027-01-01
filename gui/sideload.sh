#!/usr/bin/env bash
set -euo pipefail

version="v24.24.0"
checksum="e18f625c59096773a08eabc889e41a9b44a265478ca3ad36441b66f8216dde17"

root="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
name="node-$version-linux-x64"
cache="$root/target/sideload"
archive="$cache/$name.tar.xz"

verify() {
  echo "$checksum  $1" | sha256sum --check --status
}

mkdir -p "$cache"
work="$(mktemp -d "$cache/work.XXXXXX")"
trap 'rm -rf "$work"' EXIT

if ! { [ -f "$archive" ] && verify "$archive"; }; then
  curl --fail --location --proto '=https' --output "$work/node.tar.xz" "https://nodejs.org/dist/$version/$name.tar.xz"
  verify "$work/node.tar.xz" || { echo "O SHA-256 do Node $version não confere." >&2; exit 1; }
  mv "$work/node.tar.xz" "$archive"
fi

mkdir "$work/node"
tar -xJf "$archive" -C "$work/node" --strip-components=1 --no-same-owner "$name/bin/node" "$name/LICENSE"
strip "$work/node/bin/node"
[ "$("$work/node/bin/node" --version)" = "$version" ] || { echo "O Node preparado não funciona." >&2; exit 1; }
rm -rf "$cache/node"
mv "$work/node" "$cache/node"

[ -d "$root/node_modules/esbuild" ] || npm ci --prefix "$root"
npm run build --prefix "$root/cli"
cargo build --release --locked -j "${JOBS:-4}" -p relay-desktop --manifest-path "$root/Cargo.toml"

echo "Arquivos do pacote prontos. Gere com: sideload-pack $root/gui --out $cache"
