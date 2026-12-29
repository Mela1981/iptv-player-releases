import ctypes.wintypes as wt
def ventana():
    h = ctypes.windll.user32.FindWindowW(None, 'MM IPTV'); r = wt.RECT(); ctypes.windll.user32.GetClientRect(h, ctypes.byref(r)); q = wt.POINT(0, 0); ctypes.windll.user32.ClientToScreen(h, ctypes.byref(q)); return q.x, q.y, r.right, r.bottom
print('ventana', ventana())
