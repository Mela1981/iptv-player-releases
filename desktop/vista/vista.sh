#!/bin/bash
# Abre la app de Windows en una pantalla virtual con datos inventados y saca fotos de cada sección.
cd "$(dirname "$0")"; mkdir -p fotos; export DISPLAY=:9
python3 -c "import servidor;open('escena.jpg','wb').write(servidor.arte('Marea alta',1280,720,False))"
ffmpeg -loglevel error -y -loop 1 -i escena.jpg -f lavfi -i sine=300 -t 90 -r 25 -vf "zoompan=z='1+0.0006*on':d=1:s=1280x720:fps=25" -c:v libx264 -preset ultrafast -pix_fmt yuv420p -c:a aac video.mp4
ffmpeg -loglevel error -y -i video.mp4 -c copy -f mpegts video.ts
python3 servidor.py & sleep 1
Xvfb :9 -screen 0 1366x768x24 >/dev/null 2>&1 & sleep 1; openbox >/dev/null 2>&1 & sleep 1
C="$HOME/.config/MM IPTV"; mkdir -p "$C"
foto() { sleep "${2:-1.5}"; import -window root "fotos/$1.png"; }
abrir() { (cd .. && gradle run --no-daemon -q > vista/app.log 2>&1) & for i in $(seq 60); do W=$(xdotool search --name '^MM IPTV$' | tail -1); [ -n "$W" ] && break; sleep 2; done; sleep 6; W=$(xdotool search --name '^MM IPTV$' | tail -1); eval "$(xdotool getwindowgeometry --shell "$W")"; X=0; Y=19; echo "ventana $X $Y $WIDTH $HEIGHT"; }
ir() { xdotool mousemove $((X+$1)) $((Y+$2)); sleep .4; }
clic() { ir "$1" "$2"; xdotool click 1; }
abajo() { clic_y=$((HEIGHT-$1)); }
. ./pasos.sh
echo "--- registro"; tail -40 app.log
for f in fotos/*.png; do convert "$f" -resize 1100x -quality 62 "${f%.png}.jpg"; echo "FOTO $(basename "$f" .png) $(base64 -w0 "${f%.png}.jpg" | fold -w 3000 | sed 's/^/@/' | tr '\n' ' ' | tr -d ' ')" | fold -w 3500; done
