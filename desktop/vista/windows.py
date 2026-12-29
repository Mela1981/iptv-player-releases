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
import threading; threading.Thread(target=servidor.S(('127.0.0.1', 8000), servidor.H).serve_forever, daemon=True).start()
os.makedirs('fotos', exist_ok=True); W, H = g.size(); print('pantalla', W, H)
exe = glob.glob('../build/compose/binaries/main/app/*/MM IPTV.exe')[0]; print('VLC del equipo:', glob.glob(r'C:\Program Files*\VideoLAN\VLC\libvlc.dll')); p = subprocess.Popen([exe])
def foto(n, t=1.5):
    time.sleep(t); im = ImageGrab.grab().convert('RGB'); im.thumbnail((1100, 1100)); im.save(f'fotos/{n}.jpg', quality=62)
def clic(x, y, t=.4): g.moveTo(x, y); time.sleep(.3); g.click(); time.sleep(t)
def viva(): print('viva', p.poll() is None)
time.sleep(14); foto('w00')
exec(open('pasos.py', encoding='utf-8').read())
viva(); subprocess.run('taskkill /im "MM IPTV.exe" /f', shell=True)
for f in sorted(glob.glob('fotos/*.jpg')):
    b = base64.b64encode(open(f, 'rb').read()).decode(); print('FOTO', os.path.basename(f)[:-4], '@')
    for i in range(0, len(b), 3000): print('@' + b[i:i + 3000])
    print('--')
