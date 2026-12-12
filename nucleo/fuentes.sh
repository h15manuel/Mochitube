#!/usr/bin/env bash
# Baja el motor de SmartTube (MediaServiceCore + SharedModules, licencia MIT, de yuliskov) en los commits fijados.
# Para actualizar el motor (cuando YouTube cambia algo y SmartTube lo arregla): cambiar los commits y compilar.
set -euo pipefail
cd "$(dirname "$0")"
MSC=e762af8bb30b2312261446a07745900c1bcf10f5   # MediaServiceCore, 12/12/2026 (revisión nocturna)
SHM=3ba376dd50714984705314680d9a28a24c06a96d   # SharedModules, 24/11/2026
bajar() { # carpeta repo commit
  local dir="fuente/$1"
  if [ -f "$dir/.commit" ] && [ "$(cat "$dir/.commit")" = "$3" ]; then return; fi
  rm -rf "$dir"; mkdir -p "$dir"
  git -C "$dir" init -q
  git -C "$dir" fetch -q --depth 1 "https://github.com/yuliskov/$2.git" "$3"
  git -C "$dir" checkout -q FETCH_HEAD
  rm -rf "$dir/.git" "$dir/SharedModules/j2v8"
  echo "$3" > "$dir/.commit"
}
bajar MediaServiceCore MediaServiceCore "$MSC"
bajar SharedModules SharedModules "$SHM"
# La copia de V8 de SharedModules pesa 115 MB: se usa la publicada en Maven (la misma que la versión F-Droid de SmartTube).
rm -rf fuente/SharedModules/j2v8
echo "Motor listo en nucleo/fuente"
