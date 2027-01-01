# ---- Inicio: volver de una ficha
time.sleep(8); k(DER, ABA, ABA, ABA); say('foco', foco()); k(DER, DER, DER, DER); a = foco(); foto('a1-antes', .5); say('elegida', a)
k(OK, t=3); foto('a2-ficha', .2); peli('a3-volver-ficha', lambda: k(ATRAS)); b = foco(); foto('a4-despues', .2); ok(f'vuelve a la misma tarjeta {a} {b}', a and b and a[0] == b[0])
# ---- TV en vivo
k(IZQ, IZQ, IZQ, IZQ, IZQ, IZQ); tocar('TV en vivo'); time.sleep(6); foto('b0-guia'); say('guia', foco())
k(DER, DER); k(OK, t=5); foto('b1-canal'); say(textos()[:300])
peli('b2-cambiar-canal', lambda: k(CHM)); foto('b3-canal2')
peli('b4-canales-rapido', lambda: k(CHM, CHM, CHM, t=.05), seg=5)
peli('b5-volver-guia', lambda: k(ATRAS)); foto('b6-guia'); say('guia', foco())
peli('b7-abrir-desde-guia', lambda: k(OK)); foto('b8-canal'); k(ATRAS, t=3); say('guia', foco())
peli('c0-atras-inicio', lambda: k(ATRAS)); foto('c1-inicio'); say('inicio', foco())
# ---- Del Inicio a un canal y de vuelta
k(ABA, ABA); say('foco', foco()); foto('c2', .1); a = foco(); k(OK, t=6); foto('c3-desde-inicio', .1); peli('c4-volver-inicio', lambda: k(ATRAS)); b = foco(); foto('c5', .1); ok(f'vuelve {a} {b}', a and b and a[0] == b[0])
# ---- Serie: volver de un episodio
tocar('Series'); time.sleep(5); k(DER, ABA); k(OK, t=4); foto('d0-serie', .1); k(*[ABA] * 7); a = foco(); foto('d1', .1); k(OK, t=6); foto('d2-episodio', .1); k(ATRAS, t=3); b = foco(); foto('d3', .1); ok(f'vuelve al episodio {a} {b}', a and b and a[0] == b[0])
k(ATRAS, t=2)
# ---- Celular
adb('shell', 'am', 'force-stop', P); adb('shell', 'wm', 'size', 'reset'); adb('shell', 'wm', 'density', 'reset'); time.sleep(4); abrir(); foto('e0-celular')
tocar('TV en vivo'); time.sleep(4); foto('e1-lista'); tocar('Cumbre'); time.sleep(6); foto('e2-canal'); peli('e3-volver', lambda: k(ATRAS), seg=5); foto('e4')
