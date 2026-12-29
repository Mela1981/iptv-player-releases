python3 -c "import json,time,datetime as d;print(json.dumps({'licencia':json.dumps({'codigo':'PRUEBAPRUEBA','estado':'activa','tipo':'12 meses','vence':str(d.date.today()+d.timedelta(90)),'gracia':3,'revisada':int(time.time()*1000)})}))" > "$C/config.json"
export GITHUB_RUN_NUMBER=900
abrir; clic 779 430; sleep 1
printf 'http://127.0.0.1:8000/get.php?username=ana&password=clave&type=m3u_plus' | xclip -selection clipboard
clic 1010 291; sleep .5; xdotool key ctrl+v; foto 01-pegado 1
clic 1025 583; sleep 8
clic 46 183; sleep 2; clic $((WIDTH-70)) 236; foto 02-guia 4
ir 700 420; foto 03-guia-mouse 1
clic 640 330; foto 04-reproductor 9
ir 1262 716; foto 05-volumen 1
clic 1055 716; foto 06-aspecto 2
xdotool key Escape; sleep 1
clic 787 716; foto 07-canales 2
xdotool key Escape; sleep 1; xdotool key f; sleep 3; xdotool key Escape; foto 08-vuelta-ventana 3
xdotool key Escape; sleep 1
clic 46 245; sleep 3; clic 480 250; foto 09-ficha 3
clic 640 445; foto 10-pelicula 9
xdotool key Escape; sleep 2; xdotool key Escape; sleep 1
clic 46 $((HEIGHT-46)); foto 11-ajustes 2
clic 400 170; foto 12-proveedores 2
clic 46 $((HEIGHT-170)); sleep 1; xdotool type --delay 80 "la"; foto 13-buscar 3
clic 46 $((HEIGHT-108)); foto 14-mas 1
xdotool key Escape; sleep 1; clic 46 121; foto 15-inicio 4
clic 300 40; foto 16-inicio-peliculas 3
