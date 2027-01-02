def centro(): adb('shell', 'input', 'tap', '960', '500'); time.sleep(1.2)
tocar('TV en vivo'); time.sleep(6); k(DER, ABA, ABA); k(OK, t=11); k(OK, t=1); k(*[DER] * 8, t=.25); foto('a0-barra', .1); k(OK, t=5); foto('a1-dos'); say(textos())
k(DER, t=1); k(OK, t=2); foto('a2-elegir', .2); k(ABA, ABA, ABA); k(OK, t=6); foto('a3-dos-canales'); say(textos())
k(OK, t=1.5); foto('a4-opciones', .1); k(ABA, ABA, ABA, ABA); k(OK, t=3); foto('a5-cuatro', .1)
k(ABA, t=1); k(OK, t=1.5); k(*[ABA] * 5); k(OK, t=5); k(DER, t=1); foto('a5b-vacio', .1); k(OK, t=1.5); k(*[ABA] * 7); k(OK, t=8); foto('a6-cuatro-canales'); say(textos())
k(ARR, t=2); foto('a7-sonido', .1)
adb('shell', 'input', 'keyevent', '3'); time.sleep(4); adb('shell', 'monkey', '-p', P, '-c', 'android.intent.category.LAUNCHER', '1'); time.sleep(8); foto('a8-volver-a-la-app')
k(OK, t=1.5); k(OK, t=6); foto('a9-grande', .1); say(textos()); k(ATRAS, t=3); foto('b0-atras', .1)
# Ajuste de la TV
k(ATRAS, t=2); tocar('Ajustes'); time.sleep(2); say(textos()); foto('c0', .1); tocar('Pantalla'); time.sleep(2)
for _ in range(40):
    if 'velocidad del video' in textos(): break
    k(ABA, ABA, t=.25)
foto('c1-ajuste', .2); tocar('velocidad del video'); foto('c2-ajuste-activo', .5); k(ATRAS, t=2); k(ATRAS, t=3)
tocar('TV en vivo'); time.sleep(5); k(DER, ABA, ABA); k(OK, t=9); foto('c3', .1)
k(ATRAS, t=3)
adb('shell', 'wm', 'size', 'reset'); adb('shell', 'wm', 'density', 'reset'); time.sleep(6); foto('d0', .1)
adb('shell', 'am', 'force-stop', P); abrir(); tocar('TV en vivo'); time.sleep(4); tocar('Cumbre'); time.sleep(11); k(OK, t=1); k(*[DER] * 8, t=.25); k(OK, t=6); foto('d1-celular-varios', .1); k(ATRAS, t=3); foto('d2', .1)
print(adb('logcat', '-d', '-s', 'MMPantalla:I')); ok('midió 25 cuadros', 'Video a 25.0' in adb('logcat', '-d', '-s', 'MMPantalla:I'))
