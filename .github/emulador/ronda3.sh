#!/bin/bash
# Ronda 3 del 2/1/2027 en la tele: «Suscribirme» y lupa en la página del canal, «Seguir» y «Mezclar» en las listas.
APK=$1; O=$2; mkdir -p "$O"; P=com.mochi.tube; D=.github/emulador; R=$O/resultado.txt; n=0
s(){ timeout 60 adb shell "$@" </dev/null | tr -d '\r'; }
cap(){ n=$((n+1)); adb exec-out screencap -p > "$O/$(printf %02d $n)-$1.png"; t ver > "$O/$(printf %02d $n)-$1.txt"; }
di(){ echo "[$(date +%T)] $*" | tee -a "$R"; }
k(){ for x in "$@"; do s input keyevent "$x"; sleep 0.7; done; }
t(){ timeout 60 python3 $D/toca.py "$@"; }
inicio(){ s am force-stop $P; s am start -n $P/.MainActivity >/dev/null; sleep 9; }
foco(){ t enfocado; }
orden(){ timeout 60 python3 $D/tubo.py orden "$1" 2>&1 | tail -1; }
adb install -r "$APK" 2>&1 | tail -1; s pm path $P | grep -q package || { di "NO SE INSTALÓ: nada de lo que sigue vale"; exit 1; }; s settings put secure immersive_mode_confirmations confirmed; s logcat -c
adb emu redir add tcp:47821:47821; inicio; t toca Ajustes; sleep 2.5; t ultimo 'Conectar un celular'; sleep 2.5; t ultimo 'Conectar un celular'; sleep 3
(python3 $D/tubo.py vincular > "$O/vincular.txt" 2>&1 &); sleep 5; t toca 'Sí, es el mismo'; sleep 3; di "vincular: $(tail -1 "$O/vincular.txt")"
# un canal
inicio; orden '{"c":"buscar","texto":"Google for Developers canal"}'; sleep 7; cap buscar-canal
k 20 20 20 20; sleep 1; cap abajo; di "canal: $(t toca 'Google for Developers')"; sleep 9; cap canal
if ! t hay 'Buscar en este canal' >/dev/null; then t toca 'Ir al canal'; sleep 8; cap canal-2; fi
di "botón: $(t hay 'Suscribirme')" ; di "$(t toca 'Suscribirme')"; sleep 3; cap suscrito; di "queda suscrito: $(t hay Suscrito >/dev/null && echo sí || echo NO) | foco: $(foco)"
di "$(t toca 'Buscar en este canal')"; sleep 2; cap lupa; di "$(t toca 'Buscar en Google')"; sleep 2; s input text android; sleep 1; k 66; sleep 8; cap resultados; di "foco en resultados: $(foco)"
k 4; sleep 2; cap lupa-cerrada; di "Atrás cierra la lupa y sigue en el canal: $(t hay 'Suscrito' >/dev/null && echo sí || echo NO) | foco: $(foco)"
di "$(t toca 'Buscar en este canal')"; sleep 2; t toca 'Buscar en Google'; sleep 2; s input text qzxwvkjh12345; sleep 1; k 66; sleep 7; cap sin-resultados; di "sin resultados: $(t hay 'No encontré nada' >/dev/null && echo sí || echo NO)"
inicio; t toca Buscar; sleep 3; cap recientes; di "lo del canal no quedó en recientes: $(t hay qzxwvkjh >/dev/null && echo 'MAL, quedó' || echo bien)"
# una lista
inicio; orden '{"c":"buscar","texto":"android basics playlist"}'; sleep 7; for i in 1 2 3 4 5 6; do k 20; done; cap buscar-lista; di "lista: $(t toca 'videos')"; sleep 8; cap lista
di "botones: $(t hay 'Desde el principio'; t hay Seguir; t hay Mezclar) | foco: $(foco)"; di "$(t toca 'Mezclar')"; sleep 9; cap mezclada; k 4; sleep 3; cap vuelta; di "foco al volver: $(foco)"
# lo mismo, pero solo con el control
inicio; orden '{"c":"buscar","texto":"android basics playlist"}'; sleep 7; k 20 20 20 20 20 20 19; for i in 1 2 3 4 5 6 7 8; do x=$(foco); di "voy en: $x"; echo "$x" | grep -qE '[0-9]+ (videos|lessons)' && break; k 22; done
k 23; sleep 9; cap lista-control; di "al entrar, el foco va a: $(foco)"; k 22; di "a la derecha: $(foco)"; k 23; sleep 8; k 4; sleep 4; cap vuelta-control; di "al volver de un video: $(foco)"
s logcat -d | grep -vE 'sig=|token' | grep -E "MochiTube|AndroidRuntime|ANR in|$P" | tail -400 > "$O/log.txt"; di "caídas: $(grep -c 'FATAL EXCEPTION' "$O/log.txt")"
