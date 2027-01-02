# Recorre la app ya empaquetada en un Windows real, con el proveedor inventado de servidor.py.
import base64, ctypes, glob, io, json, os, subprocess, sys, time, shutil
import pyautogui as g, pyperclip
from PIL import ImageGrab
ctypes.windll.user32.SetProcessDPIAware(); g.FAILSAFE = False
aqui = os.path.dirname(os.path.abspath(__file__)); os.chdir(aqui)
sys.path.insert(0, aqui); import servidor
servidor.FONT = r'C:\Windows\Fonts\arialbd.ttf'
open('escena.jpg', 'wb').write(servidor.arte('Marea alta', 1280, 720, False))
subprocess.run('ffmpeg -loglevel error -y -loop 1 -i escena.jpg -f lavfi -i sine=300 -t 120 -r 25 -c:v libx264 -preset ultrafast -pix_fmt yuv420p -c:a aac video.mp4', shell=True, check=True)
subprocess.run('ffmpeg -loglevel error -y -i video.mp4 -c copy -f mpegts video.ts', shell=True, check=True)
# Proveedor que se puede caer, cortar o quedar pegado a pedido, y que manda los canales a velocidad real
import re
class E: caido = False; cortar = False; pegado = False
class Lento:
    # Entrega la película a velocidad real, para poder cortarla a la mitad
    def __init__(s, w): s.w = w; s.r = os.path.getsize('video.mp4') / 120; s.t0 = time.time(); s.e = 0
    def write(s, b):
        for i in range(0, len(b), 4096):
            while s.e > s.r * (time.time() - s.t0 + 6): time.sleep(.05)
            if E.cortar: raise OSError('cortada')
            s.w.write(b[i:i + 4096]); s.w.flush(); s.e += 4096
        return len(b)
    def __getattr__(s, n): return getattr(s.w, n)
class H(servidor.H):
    def do_GET(s):
        if E.caido: s.send_error(503); return
        if '/movie/' in s.path:
            if E.cortar: s.send_error(503); return
            s.wfile = Lento(s.wfile)
            try: super().do_GET()
            except OSError: s.close_connection = True
            return
        if '/live/' not in s.path: return super().do_GET()
        d = open('video.ts', 'rb').read(); r = len(d) / 120; t0 = time.time(); e = 0
        try:
            s.send_response(200); s.send_header('Content-Type', 'video/mp2t'); s.end_headers()
            while e < len(d):
                if E.cortar or E.caido: s.close_connection = True; s.connection.close(); return
                if not E.pegado: m = min(len(d), int(r * (time.time() - t0 + 4))); s.wfile.write(d[e:m]); s.wfile.flush(); e = m
                time.sleep(.1)
        except OSError: pass
import threading; threading.Thread(target=servidor.S(('127.0.0.1', 8000), H).serve_forever, daemon=True).start()
os.makedirs('fotos', exist_ok=True); W, H = g.size(); print('pantalla', W, H)
subprocess.run(['msiexec', '/i', os.path.abspath(glob.glob('../build/compose/binaries/main/msi/*.msi')[0]), '/passive', '/norestart'])
carpeta = os.path.join(os.environ['LOCALAPPDATA'], 'MM IPTV'); exe = os.path.join(carpeta, 'MM IPTV.exe'); print('instalada:', os.path.exists(exe))
def version(): return re.findall(r'mm\.version=([\d.]+)', ''.join(open(f, encoding='utf-8', errors='replace').read() for f in glob.glob(carpeta + '/app/*.cfg')))
def ok(n, c): print('OK   ' if c else 'FALLA', n)
print(version()); print('VLC del equipo:', glob.glob(r'C:\Program Files*\VideoLAN\VLC\libvlc.dll')); p = subprocess.Popen([exe])
def foto(n, t=1.5):
    time.sleep(t); im = ImageGrab.grab().convert('RGB'); im.thumbnail((1100, 1100)); im.save(f'fotos/{n}.jpg', quality=62)
def clic(x, y, t=.4): g.moveTo(x, y); time.sleep(.3); g.click(); time.sleep(t)
def viva(): print('viva', p.poll() is None)
time.sleep(14); foto('w00')
exec(open('pasos.py', encoding='utf-8').read())
subprocess.run('taskkill /im "MM IPTV.exe" /f', shell=True)
for f in sorted(glob.glob('fotos/*.jpg')):
    b = base64.b64encode(open(f, 'rb').read()).decode(); print('FOTO', os.path.basename(f)[:-4], '@')
    for i in range(0, len(b), 3000): print('@' + b[i:i + 3000])
    print('--')
