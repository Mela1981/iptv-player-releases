# Recorre la app en un Android virtual con el proveedor inventado de desktop/vista/servidor.py y muestra fotos.
import base64, glob, html, os, re, subprocess as sp, sys, threading, time, urllib.parse, urllib.request
import xml.etree.ElementTree as ET
aqui = os.path.dirname(os.path.abspath(__file__)); os.chdir(aqui); sys.path.insert(0, '../../desktop/vista')
import servidor as sv
P = 'com.example.iptvplayer'; os.makedirs('fotos', exist_ok=True)
def sh(c): sp.run(c, shell=True, check=True)
for k, n in enumerate(['Marea alta', 'Volcán', 'Aurora']):
    open(f'e{k}.jpg', 'wb').write(sv.arte(n, 1280, 720, False))
    sh(f'ffmpeg -loglevel error -y -loop 1 -i e{k}.jpg -f lavfi -i sine=300 -t 300 -r 25 -vf "drawbox=x=mod(t*200\\,1280):y=660:w=40:h=40:color=white:t=fill" -c:v libx264 -preset ultrafast -g 25 -pix_fmt yuv420p -c:a aac v{k}.mp4')
    sh(f'ffmpeg -loglevel error -y -i v{k}.mp4 -c copy -f mpegts v{k}.ts')
sh('cp v0.mp4 video.mp4')
api0 = sv.api
def api(q):
    r = api0(q)
    if q.get('action') == 'get_live_streams':
        for i, c in enumerate(r): c['stream_icon'] = f'{sv.B}/s/{i % 16}.jpg'
    return r
sv.api = api
class H(sv.H):
    def do_GET(s):
        if '/live/' not in s.path: return super().do_GET()
        n = int(re.findall(r'(\d+)(?:\.\w+)?$', urllib.parse.urlparse(s.path).path)[0]); time.sleep(.9)
        d = open(f'v{n % 3}.ts', 'rb').read(); r = len(d) / 300; t0 = time.time(); e = 0
        try:
            s.send_response(200); s.send_header('Content-Type', 'video/mp2t'); s.end_headers()
            while e < len(d):
                m = min(len(d), int(r * (time.time() - t0 + 6))); s.wfile.write(d[e:m]); s.wfile.flush(); e = m; time.sleep(.05)
        except OSError: pass
threading.Thread(target=sv.S(('127.0.0.1', 8000), H).serve_forever, daemon=True).start()
def say(*a): print(time.strftime('%H:%M:%S'), *a, flush=True)
def adb(*a, t=90): return sp.run(['adb', *a], capture_output=True, text=True, timeout=t).stdout
def foto(n, t=1.0):
    time.sleep(t); open('f.png', 'wb').write(sp.run(['adb', 'exec-out', 'screencap', '-p'], capture_output=True).stdout)
    sh(f'ffmpeg -loglevel error -y -i f.png -vf "scale=960:960:force_original_aspect_ratio=decrease" -q:v 5 fotos/{n}.jpg')
def nodos():
    for _ in range(4):
        adb('shell', 'uiautomator', 'dump', '/sdcard/u.xml'); s = adb('shell', 'cat', '/sdcard/u.xml')
        try: return [(e.get('text') or e.get('content-desc') or '', e.get('focused') == 'true', list(map(int, re.findall(r'\d+', e.get('bounds'))))) for e in ET.fromstring(s[s.index('<'):]).iter('node')]
        except Exception: time.sleep(1)
    return []
def textos(): return ' | '.join(t for t, _, _ in nodos() if t)
def tocar(txt):
    for _ in range(6):
        for t, _, b in nodos():
            if txt.lower() in t.lower() and b[3] > b[1]: adb('shell', 'input', 'tap', str((b[0] + b[2]) // 2), str((b[1] + b[3]) // 2)); time.sleep(2); return True
        time.sleep(1)
    say('NO ENCONTRADO', txt, 'EN', textos()[:400]); return False
def foco():
    l = nodos(); f = [b for _, x, b in l if x]
    if not f: return None
    b = f[-1]; t = [t for t, _, c in l if t and c[0] >= b[0] - 2 and c[1] >= b[1] - 2 and c[2] <= b[2] + 2 and c[3] <= b[3] + 2]
    return (t[0] if t else '?', b)
def k(*c, t=.45):
    for x in c: adb('shell', 'input', 'keyevent', str(x)); time.sleep(t)
ARR, ABA, IZQ, DER, OK, ATRAS, CHM, CHm = 19, 20, 21, 22, 23, 4, 166, 167
def ok(n, c): say('OK   ' if c else 'FALLA', n); return c
def peli(n, hacer, seg=4, ini=.0, fps=12):
    """Graba la pantalla mientras [hacer] y deja una lámina con los cuadros."""
    p = sp.Popen(['adb', 'shell', 'screenrecord', '--bit-rate', '12000000', '--time-limit', str(seg + 2), '/sdcard/r.mp4']); time.sleep(1.2)
    hacer(); p.wait(); time.sleep(.5); adb('pull', '/sdcard/r.mp4', 'r.mp4')
    sh(f'ffmpeg -loglevel error -y -i r.mp4 -vf "mpdecimate=hi=64*4:lo=64*2:frac=0.005,scale=380:-2,tile=4x5" -frames:v 1 -fps_mode vfr -q:v 5 fotos/{n}.jpg')
def quitar():
    for x in ('Ahora no', 'Más tarde', 'Entendido'):
        if x in textos(): tocar(x)
def abrir(): adb('shell', 'monkey', '-p', P, '-c', 'android.intent.category.LAUNCHER', '1'); time.sleep(14); quitar()
for s in ('window_animation_scale', 'transition_animation_scale', 'animator_duration_scale'): adb('shell', 'settings', 'put', 'global', s, '1')
adb('shell', 'settings', 'put', 'system', 'screen_off_timeout', '3600000'); adb('root'); time.sleep(3); adb('wait-for-device')
adb('shell', 'setprop', 'qemu.hw.mainkeys', '1'); adb('shell', 'setprop', 'persist.sys.locale', 'es-CL'); adb('shell', 'stop'); time.sleep(3); adb('shell', 'start'); time.sleep(40)
say(adb('install', '-g', 'app.apk').strip()); adb('reverse', 'tcp:8000', 'tcp:8000')
adb('shell', 'settings', 'put', 'global', 'policy_control', 'immersive.full=*'); adb('shell', 'wm', 'size', '1920x1080'); adb('shell', 'wm', 'density', '320'); time.sleep(4)
abrir(); tocar('control remoto'); time.sleep(3); t = textos()
m = re.search(r'http://[\d.]+:(\d+)', t); c = re.search(r'\| (\d{3} \d{3}) \|', t); adb('forward', 'tcp:9000', 'tcp:' + m.group(1))
urllib.request.urlopen('http://127.0.0.1:9000/submit', urllib.parse.urlencode({'t': '', 'code': c.group(1), 'pega': 'http://127.0.0.1:8000/get.php?username=ana&password=clave&type=m3u_plus'}).encode(), timeout=20).read()
time.sleep(25); quitar(); foto('a0-inicio')
try: exec(open(os.environ.get('PASOS', 'pasos.py'), encoding='utf-8').read())
except Exception as e: say('ERROR', repr(e)); foto('error')
ok('sigue viva', bool(adb('shell', 'pidof', P).strip())); c = adb('logcat', '-d', '-s', 'AndroidRuntime:E'); ok('sin cierres', 'FATAL' not in c); print(c[:3000])
for f in sorted(glob.glob('fotos/*.jpg')):
    b = base64.b64encode(open(f, 'rb').read()).decode(); print('FOTO', os.path.basename(f)[:-4], '@')
    for i in range(0, len(b), 3000): print('@' + b[i:i + 3000])
    print('--')
