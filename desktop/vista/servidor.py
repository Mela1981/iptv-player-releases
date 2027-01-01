# Proveedor inventado para ver la app de Windows con datos de ejemplo. No contiene canales ni títulos reales.
import base64, http.server, io, json, math, os, random, socketserver, sys, time
from urllib.parse import parse_qs, urlparse
from PIL import Image, ImageDraw, ImageFilter, ImageFont
B = 'http://127.0.0.1:8000'
CANALES = [('Sur TV', 1), ('Cumbre', 1), ('Valle TV', 1), ('Canal 7 Puerto', 1), ('Austral TV FHD', 1), ('Austral TV HD', 1), ('Cordillera Noticias', 1), ('Pacífico Deportes', 1), ('Norte Grande', 1), ('Lago Cultura', 1),
           ('Cine Lago', 2), ('Cine Faro', 2), ('Cine Volcán', 2), ('Estadio Uno', 3), ('Estadio Dos', 3), ('Ruta Motor', 3), ('Bosque Kids', 4), ('Nube Kids', 4)] + [(f'Señal {i}', 5) for i in range(1, 40)]
CATS = ['CHILE NACIONALES', 'CINE', 'DEPORTES', 'KIDS', 'VARIEDADES', 'MÚSICA', 'DOCUMENTALES', 'NOTICIAS DEL MUNDO']
PROGS = ['Noticias central', 'Mar adentro', 'La última estación', 'Cocina de temporada', 'Cumbres del sur', 'Tarde de fútbol', 'Rutas de altura', 'El tiempo hoy', 'Historias del puerto', 'Cine de medianoche']
PELIS = ['La última frontera', 'Marea alta', 'Noche en Valparaíso', 'El faro del fin', 'Cenizas', 'Ruta 5 Sur', 'Los hijos del viento', 'Invierno en Marte', 'La casa del lago', 'Contra el reloj', 'Volcán', 'Polvo de estrellas',
         'El mapa secreto', 'Lluvia de enero', 'Tierra de nadie', 'La gran carrera', 'Silencio blanco', 'Aurora', 'El último tren', 'Bajo la ciudad', 'Mil kilómetros', 'La isla quieta', 'Fuego lento', 'Norte']
SERIES = ['Desierto', 'Turno de noche', 'Los Andes', 'Puerto Oscuro', 'Código 41', 'Familia Rivas', 'La clínica', 'Satélite', 'Frontera sur', 'El archivo', 'Mareas', 'Zona cero', 'Bosque profundo', 'Capital', 'Los invisibles', 'Tormenta']
PAL = [((24, 20, 70), (240, 110, 80)), ((8, 40, 66), (70, 190, 190)), ((60, 14, 30), (250, 170, 80)), ((14, 18, 30), (120, 140, 190)), ((20, 50, 40), (220, 210, 120)), ((50, 20, 80), (250, 120, 170)), ((10, 24, 50), (240, 240, 250)), ((70, 26, 10), (255, 140, 40))]
FONT = '/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf'

def arte(nombre, w, h, titulo):
    r = random.Random(nombre); a, b = PAL[r.randrange(len(PAL))]
    im = Image.new('RGB', (w, h)); d = ImageDraw.Draw(im)
    for y in range(h):
        t = (y / h) ** 1.3; d.line((0, y, w, y), fill=tuple(int(a[i] + (b[i] - a[i]) * t) for i in range(3)))
    sx, sy, sr = int(w * r.uniform(.45, .8)), int(h * r.uniform(.25, .5)), int(min(w, h) * r.uniform(.12, .22))
    g = Image.new('L', (w, h)); ImageDraw.Draw(g).ellipse((sx - 2 * sr, sy - 2 * sr, sx + 2 * sr, sy + 2 * sr), fill=110); g = g.filter(ImageFilter.GaussianBlur(sr))
    im.paste((255, 235, 200), mask=g); d = ImageDraw.Draw(im); d.ellipse((sx - sr, sy - sr, sx + sr, sy + sr), fill=(255, 240, 215))
    for k in range(4):
        base = h * (.5 + .13 * k); f = [r.uniform(0, 6.28) for _ in range(4)]; c = tuple(int(a[i] * (.95 - .24 * k)) for i in range(3))
        pts = [(x, base - h * .09 * (math.sin(x / w * 5 + f[0]) + .5 * math.sin(x / w * 13 + f[1]) + .25 * math.sin(x / w * 31 + f[2]))) for x in range(0, w + 8, 8)]
        d.polygon(pts + [(w, h), (0, h)], fill=c)
    if titulo:
        z = int(w * .115); fo = ImageFont.truetype(FONT, z); lin = ['']
        for p in nombre.upper().split():
            if d.textlength((lin[-1] + ' ' + p).strip(), fo) > w * .86: lin.append(p)
            else: lin[-1] = (lin[-1] + ' ' + p).strip()
        y = h - z * 1.25 * len(lin) - h * .06
        for l in lin: d.text((w * .07, y), l, font=fo, fill='white'); y += z * 1.25
    o = io.BytesIO(); im.save(o, 'JPEG', quality=88); return o.getvalue()

CACHE = {}; VISTAS = set()
def b64(s): return base64.b64encode(s.encode()).decode()

def api(q):
    a = q.get('action', ''); now = int(time.time())
    if q.get('username') != 'ana' or q.get('password') != 'clave': return {'user_info': {'auth': 0}}
    cat = lambda l: [{'category_id': str(i + 1), 'category_name': n} for i, n in enumerate(l)]
    if a == 'get_live_categories': return cat(CATS)
    if a == 'get_live_streams': return [{'num': i + 1, 'name': ('CL: ' if c == 1 else '') + n, 'stream_id': i + 1, 'stream_icon': '', 'category_id': str(c)} for i, (n, c) in enumerate(CANALES)]
    if a == 'get_short_epg':
        i = int(q['stream_id']); r = random.Random(i); t = now - r.randrange(5, 50) * 60; out = []
        if i % 7 == 0: return {'epg_listings': []}
        for _ in range(4):
            e = t + r.choice([30, 60, 60, 90, 120]) * 60; out.append({'title': b64(r.choice(PROGS)), 'start_timestamp': t, 'stop_timestamp': e}); t = e
        return {'epg_listings': out}
    if a == 'get_vod_categories': return cat(['ESTRENOS', 'ACCIÓN', 'DRAMA', 'INFANTIL'])
    if a == 'get_vod_streams': return [{'stream_id': i + 1, 'name': n, 'stream_icon': f'{B}/p/{i}.jpg', 'category_id': str(i % 4 + 1), 'added': str(now - i * 9000), 'rating': str(round(8.6 - i * .13, 1)), 'container_extension': 'mp4'} for i, n in enumerate(PELIS)]
    if a == 'get_vod_info':
        i = int(q['vod_id']) - 1
        return {'info': {'backdrop_path': [f'{B}/b/{i}.jpg'] if i % 5 != 3 else [], 'plot': 'Una mujer vuelve a su pueblo después de veinte años y descubre que nadie recuerda la noche en que todo cambió. Para saber la verdad tendrá que cruzar la cordillera antes de la primera nevada.', 'releasedate': '2026-03-01', 'genre': 'Drama, Suspenso', 'duration': '01:54:00', 'cast': 'Ana Rivas, Pedro Lillo, Marta Sol, Juan Vera', 'director': 'Clara Montt'}}
    if a == 'get_series_categories': return cat(['NOVEDADES', 'POLICIAL', 'NIÑOS'])
    if a == 'get_series': return [{'series_id': i + 1, 'name': n, 'cover': f'{B}/s/{i}.jpg', 'category_id': str(i % 3 + 1), 'last_modified': str(now - i * 8000), 'plot': 'En una ciudad donde nunca oscurece, un equipo investiga casos que nadie quiere resolver.', 'rating': str(round(8.9 - i * .2, 1)), 'backdrop_path': [f'{B}/t/{i}.jpg'], 'genre': 'Policial', 'releaseDate': '2025-08-10'} for i, n in enumerate(SERIES)]
    if a == 'get_series_info':
        ep = lambda t, e: {'id': f'{q["series_id"]}{t}{e:02}', 'season': t, 'episode_num': e, 'title': ['El comienzo', 'Sin salida', 'La llamada', 'Doble fondo', 'Regreso'][e - 1], 'container_extension': 'mp4', 'info': {'plot': 'El equipo recibe una pista que cambia todo lo que creían saber del caso.', 'movie_image': f'{B}/e/{t}{e}.jpg'}}
        return {'info': {'cast': 'Laura Paz, Diego Mora', 'director': 'Tomás Reyes'}, 'episodes': {str(t): [ep(t, e) for e in range(1, 6)] for t in (1, 2)}}
    return {'user_info': {'auth': 1, 'exp_date': str(now + 90 * 86400), 'max_connections': '1'}}

class H(http.server.BaseHTTPRequestHandler):
    def log_message(s, *a): pass
    def do_GET(s):
        u = urlparse(s.path); p = u.path
        try:
            if p == '/player_api.php': cuerpo, tipo = json.dumps(api({k: v[0] for k, v in parse_qs(u.query).items()})).encode(), 'application/json'
            elif p.endswith('.jpg'):
                if p not in VISTAS and hash(p) % 6 == 0: VISTAS.add(p); s.close_connection = True; s.connection.close(); return
                k, i = p[1], int(p.split('/')[2][:-4]); tipo = 'image/jpeg'
                if p not in CACHE:
                    n = PELIS[i % len(PELIS)] if k in 'pb' else SERIES[i % len(SERIES)]
                    CACHE[p] = arte(n, 400, 600, True) if k in 'ps' else arte(n + (str(i) if k == 'e' else ''), 1280, 720, False)
                cuerpo = CACHE[p]
            elif p.split('/')[1] in ('live', 'movie', 'series'):
                f = open('video.ts' if '/live/' in p else 'video.mp4', 'rb'); tam = os.fstat(f.fileno()).st_size
                ini = int(s.headers.get('Range', 'bytes=0-').split('=')[1].split('-')[0] or 0) if '/live/' not in p else 0
                s.send_response(206 if s.headers.get('Range') and ini >= 0 and '/live/' not in p else 200)
                s.send_header('Content-Type', 'video/mp2t' if '/live/' in p else 'video/mp4'); s.send_header('Content-Length', str(tam - ini)); s.send_header('Accept-Ranges', 'bytes')
                s.send_header('Content-Range', f'bytes {ini}-{tam - 1}/{tam}'); s.end_headers(); f.seek(ini)
                while (x := f.read(65536)): s.wfile.write(x)
                return
            else: s.send_error(404); return
            s.send_response(200); s.send_header('Content-Type', tipo); s.send_header('Content-Length', str(len(cuerpo))); s.end_headers(); s.wfile.write(cuerpo)
        except (BrokenPipeError, ConnectionResetError, ConnectionAbortedError): pass

class S(socketserver.ThreadingMixIn, http.server.HTTPServer): daemon_threads = True
if __name__ == '__main__': S(('127.0.0.1', 8000), H).serve_forever()
