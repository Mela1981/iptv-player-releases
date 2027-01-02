u = ctypes.windll.user32
def rel(x, y, t=.4): clic(x, y + 23, t)
def cerrar(): subprocess.run('taskkill /im "MM IPTV.exe" /f', shell=True, capture_output=True); time.sleep(2)
def error(): return bool(u.FindWindowW(None, 'Error'))
def abrir(t=9): global p; p = subprocess.Popen([exe]); time.sleep(t)
clic(1068, 585, 1)
pyperclip.copy('Servidor: http://127.0.0.1:8000\nUsuario: ana\nContraseña: clave')
clic(1396, 447); g.hotkey('ctrl', 'v'); time.sleep(1); clic(1440, 743); foto('w01-inicio', 12)
ls = glob.glob(os.environ['APPDATA'] + r'\MM IPTV\cache\listas\*'); print([(os.path.basename(x).split('-')[1], os.path.getsize(x)) for x in ls]); ok('guardó las 6 listas', len(ls) == 6)
# Abrir muchas veces: no puede fallar ninguna
malas = 0
for i in range(12): cerrar(); E.caido = i % 2 == 0; abrir(6); malas += error() or not u.FindWindowW(None, 'MM IPTV')
E.caido = False; ok(f'abre 12 de 12 veces (fallas: {malas})', malas == 0)
# Proveedor caído: se cierra y se abre de nuevo
cerrar(); E.caido = True; abrir(10); foto('w02-abre-caido', .1); rel(46, 183, 3); foto('w03-canales-caido', .1); time.sleep(3)
E.caido = False; cerrar(); abrir(9); rel(46, 183, 3); rel(900, 480, 9); foto('w04-canal', .1)
# Cortes
E.cortar = True; time.sleep(5); foto('w05-cortado', .1); time.sleep(25); foto('w06-sigue-intentando', .1); E.cortar = False; time.sleep(20); foto('w07-vuelve', 8)
E.pegado = True; time.sleep(22); foto('w08-pegado', .1); E.pegado = False; time.sleep(18); foto('w09-vuelve', .1)
g.press('down'); foto('w10-siguiente', 7); g.press('esc'); time.sleep(1)
# Película
rel(46, 268-23); time.sleep(4); rel(500, 250); time.sleep(3); rel(478, 426, 9); foto('w11-pelicula', 12)
E.cortar = True; time.sleep(13); foto('w11b-cortada', .1); E.cortar = False; time.sleep(16); foto('w11c-sigue', .1)
g.press('f'); time.sleep(1); g.press('esc'); g.press('esc'); time.sleep(1); g.press('esc'); time.sleep(1)
# Actualizar con un clic a la versión publicada
rel(46, 121); foto('w12-aviso', 2); antes = version(); 
import ctypes.wintypes
x, y = 1920 - 20 - 65, 1080 - 48 - 18
for yy in (1014, 1004, 1020): clic(x, yy, 2)
foto('w13-bajando', 1)
for i in range(60):
    time.sleep(5)
    if version() != antes and version(): break
    if i in (3, 8, 14): foto(f'w14-instalando-{i}', .1)
time.sleep(20); foto('w15-nueva', 1); print(antes, version()); ok('se actualizó sola a la publicada', version() and version()[0] not in antes)
t = subprocess.run('tasklist /fi "imagename eq MM IPTV.exe"', shell=True, capture_output=True, text=True).stdout; ok('la nueva quedó abierta', 'MM IPTV.exe' in t)
