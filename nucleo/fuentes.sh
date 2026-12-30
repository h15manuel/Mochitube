#!/usr/bin/env bash
# Baja el motor de SmartTube (MediaServiceCore + SharedModules, licencia MIT, de yuliskov) en los commits fijados.
# La revisión nocturna (.github/workflows/motor.yml) los pone en los de la última versión ESTABLE de SmartTube cuando sale
# una nueva. Para usar el último motor sin esperar: lanzar esa revisión a mano con «ultimo», o cambiar los commits.
set -euo pipefail
cd "$(dirname "$0")"
MSC=c251d39ae7085ab44cccd6ebf5754f54fed8e9fc   # MediaServiceCore, 30/12/2026 (SmartTube 33.07s)
SHM=b53e303ef8dedac5be221e86925d790d3d1f3f8a   # SharedModules, 30/12/2026 (SmartTube 33.07s)
ESTABLE="33.07s"   # Última versión estable de SmartTube que vio la revisión nocturna (30/12/2026)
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
