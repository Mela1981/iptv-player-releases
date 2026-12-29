
u = ctypes.windll.user32
def rel(x, y, t=.4): clic(x, y + 23, t)
def ext(vk, sc): u.keybd_event(vk, sc, 1, 0); time.sleep(.05); u.keybd_event(vk, sc, 3, 0)
clic(1068, 585, 1)
pyperclip.copy('http://127.0.0.1:8000/get.php?username=ana&password=clave')
clic(1396, 447); g.hotkey('ctrl', 'v'); time.sleep(1); clic(1440, 743, 10)
rel(46, 183, 3); rel(900, 480, 9); foto('t1', 1)
g.press('down'); foto('t2-down', 5)
ext(0x28, 0x50); foto('t3-ext', 5)
g.press('l'); time.sleep(1); g.press('esc'); time.sleep(1); ext(0x28, 0x50); foto('t4-tras-lista', 5)
clic(900, 500); ext(0x28, 0x50); foto('t5-tras-clic-video', 5)
import tempfile; print(open(os.path.join(tempfile.gettempdir(), 'mmteclas.txt')).read())
