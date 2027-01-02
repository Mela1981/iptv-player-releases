tocar('TV en vivo'); time.sleep(5); k(DER, ABA, ABA); k(OK, t=35); foto('a1-canal', .1); k(ATRAS, t=3); k(ATRAS, t=2)
def buscar(x):
    for _ in range(45):
        if x in textos(): tocar(x); return True
        k(ABA, ABA, t=.25)
    say('NO ENCONTRADO', x, textos()[:500]); return False
tocar('Ajustes'); time.sleep(2); say(textos()); foto('a2-ajustes', .1)
for g in ('Canales', 'Listas', 'Proveedores', 'Sistema', 'Avanzado', 'Ayuda'):
    pass
if buscar('Gestionar desde el tel'):
    time.sleep(4); t = textos(); say(t); foto('a3-administrador', .1)
    m = re.search(r'http://[\d.]+:(\d+)/\?t=([\w-]+)', t); adb('forward', 'tcp:9100', 'tcp:' + m.group(1))
    def pide(p, d=None):
        r = urllib.request.Request(f'http://127.0.0.1:9100{p}?t={m.group(2)}', json.dumps(d).encode() if d is not None else None, {'Content-Type': 'application/json'})
        return urllib.request.urlopen(r, timeout=60).read().decode()
    import json
    h = pide('/'); open('admin.html', 'w').write(h); ok('página en español', 'administrar canales' in h and 'OpenTV' not in h)
    ok('página carga categorías', len(json.loads(pide('/meta'))['categories']) > 3)
    say('prueba', pide('/source/test', {'kind': 'm3u', 'name': '', 'url': 'http://127.0.0.1:8000/nada.m3u', 'username': '', 'password': '', 'mac': ''}), pide('/source/test', {'kind': 'xtream', 'url': ''}))
    import subprocess; subprocess.run('google-chrome --headless --no-sandbox --hide-scrollbars --window-size=430,1500 --virtual-time-budget=6000 --screenshot=w.png "http://127.0.0.1:9100/?t=' + m.group(2) + '" ; ffmpeg -loglevel error -y -i w.png -q:v 4 fotos/a4-pagina.jpg', shell=True)
    k(ATRAS, t=2)
if buscar('Diagnóstico de reproducción'):
    time.sleep(3); say(textos()); foto('b1-diagnostico', .1); k(OK, t=45); say(textos()); foto('b2-diagnostico', .1); k(ABA, ABA, ABA, t=1); foto('b3-diagnostico', .1); say(textos())
