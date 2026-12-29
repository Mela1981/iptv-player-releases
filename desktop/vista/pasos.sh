printf '{}' > "$C/config.json"
abrir; foto 00-ingreso 1
# Pegar el mensaje completo en Servidor
printf 'Servidor: http://127.0.0.1:8000\nUsuario: ana\nContraseña: clave' | xclip -selection clipboard
clic $((WIDTH*3/4)) $((HEIGHT/2-70)); sleep .5; xdotool key ctrl+v; foto 01-pegado 1
xdotool key Tab Tab Return; sleep 1; xdotool key Return
foto 02-inicio 12
ir 700 250; foto 03-inicio-mouse 1
xdotool mousemove $((X+700)) $((Y+600)); xdotool click --repeat 6 --delay 80 5; foto 04-inicio-filas 2
clic 46 183; foto 05-vivo 4
xdotool mousemove $((X+800)) $((Y+520)); foto 06-vivo-mouse 1
clic $((WIDTH-70)) 236; foto 07-guia 2
clic 46 245; foto 08-peliculas 3
clic 480 250; foto 09-ficha 3
xdotool key Escape; sleep 1; clic 46 307; sleep 2; clic 480 250; foto 10-serie 4
xdotool key Escape; sleep 1; clic 46 183; sleep 2; clic 700 330; foto 11-lista 1
clic 46 183; sleep 1; clic $((WIDTH-120)) 236; sleep 1; clic 800 340; foto 12-reproductor 9
xdotool key l; foto 13-canales 2
xdotool key Escape; sleep 1; xdotool key f; foto 14-completa 6
xdotool key Escape; sleep 1; xdotool key Escape; sleep 1
clic 46 $((HEIGHT-46)); foto 15-ajustes 2
clic 46 $((HEIGHT-170)); sleep 1; xdotool type --delay 60 "la"; foto 16-buscar 2
