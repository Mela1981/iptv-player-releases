/*
 * This file is part of OpenTV.
 * Copyright (C) 2026 The OpenTV Contributors
 * Licensed under the GNU General Public License v3.0 or later.
 */
package app.opentv.pairing

/**
 * La página que ve el celular.
 *
 * Un solo documento, sin pedir nada a internet: el celular habla con el televisor por la red de la
 * casa. La persona pega lo que le mandó su proveedor y la TV reconoce los datos sola; el
 * formulario por partes queda plegado, para quien lo necesite.
 */
object PairingPage {

    /** [previo] son los datos ya escritos, para no hacerlos escribir de nuevo tras un error. */
    fun form(token: String, error: String?, previo: Map<String, String> = emptyMap()): String {
        fun v(k: String) = escape(previo[k].orEmpty())
        val porPartes = previo["url"].orEmpty().isNotBlank()
        val m3u = previo["kind"] == "m3u"
        return page(
            """
            <h1>Agrega tu lista</h1>
            <p class="sub">Escríbela aquí y aparecerá en tu TV.</p>
            ${if (error != null) "<div class=\"error\" role=\"alert\">${escape(error)}</div>" else ""}
            <form method="post" action="/submit" autocomplete="off">
              <input type="hidden" name="t" value="${escape(token)}">
              <label for="code">1. Número que muestra la TV</label>
              <input id="code" name="code" type="text" inputmode="numeric" pattern="[0-9 ]*" maxlength="7"
                     required class="code" placeholder="000000" autocomplete="one-time-code" value="${v("code")}">
              <label for="pega">2. Pega lo que te mandó tu proveedor</label>
              <textarea id="pega" name="pega" rows="5" autocapitalize="off" autocorrect="off" spellcheck="false"
                        placeholder="Mantén el dedo aquí y elige Pegar">
""" + v("pega") + """</textarea>
              <p class="hint">Puede ser el enlace o el mensaje completo con servidor, usuario y contraseña.</p>
              <details ${if (porPartes) "open" else ""}>
                <summary>Prefiero escribir los datos uno por uno</summary>
                <label for="kind">Tipo</label>
                <select id="kind" name="kind">
                  <option value="xtream">Usuario y contraseña</option>
                  <option value="m3u" ${if (m3u) "selected" else ""}>Enlace de lista M3U</option>
                </select>
                <label for="url">Servidor o enlace</label>
                <input id="url" name="url" type="text" inputmode="url" placeholder="http://ejemplo.com:8080"
                       autocapitalize="off" autocorrect="off" spellcheck="false" value="${v("url")}">
                <div id="creds">
                  <label for="username">Usuario</label>
                  <input id="username" name="username" type="text" autocapitalize="off" autocorrect="off"
                         spellcheck="false" value="${v("username")}">
                  <label for="password">Contraseña</label>
                  <input id="password" name="password" type="text" autocapitalize="off" autocorrect="off"
                         spellcheck="false" value="${v("password")}">
                </div>
                <label for="epg">Enlace de la guía <span class="opt">opcional</span></label>
                <input id="epg" name="epg" type="text" inputmode="url" autocapitalize="off" autocorrect="off"
                       spellcheck="false" value="${v("epg")}">
              </details>
              <label for="name">Nombre para la lista <span class="opt">opcional</span></label>
              <input id="name" name="name" type="text" maxlength="30" placeholder="Mi lista" value="${v("name")}">
              <button type="submit">Enviar a la TV</button>
            </form>
            <p class="privacy">Esta página la muestra tu televisor, por el wifi de tu casa. Lo que escribas va
            directo a la TV y queda guardado solo ahí.</p>
            <script>
              var k = document.getElementById('kind'), c = document.getElementById('creds');
              function ver() { c.style.display = k.value === 'm3u' ? 'none' : 'block'; }
              k.onchange = ver; ver();
            </script>
            """,
        )
    }

    fun message(title: String, body: String): String = page(
        """
        <h1>${escape(title)}</h1>
        <p class="sub">${escape(body)}</p>
        """,
    )

    private fun page(content: String): String = """<!DOCTYPE html>
<html lang="es">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1, viewport-fit=cover">
<meta name="robots" content="noindex, nofollow">
<link rel="icon" href="data:,">
<title>MM IPTV · Agrega tu lista</title>
<style>
  :root { color-scheme:dark; --bg:#0b0b0d; --surface:#17181d; --line:#35363d; --text:#f4f4f5;
          --muted:#b4b4bb; --accent:#e10600; }
  * { box-sizing:border-box; -webkit-tap-highlight-color:transparent; }
  body { margin:0; background:var(--bg); color:var(--text); padding:24px 20px 56px;
         font:17px/1.5 system-ui,-apple-system,"Segoe UI",Roboto,sans-serif; }
  .wrap { max-width:480px; margin:0 auto; }
  .marca { font-weight:800; font-size:20px; margin:0 0 22px; } .marca b { color:#ff3b30; }
  h1 { font-size:28px; line-height:1.2; margin:0 0 6px; }
  .sub { color:var(--muted); margin:0 0 20px; }
  label { display:block; font-weight:600; margin:20px 0 7px; }
  .opt { font-weight:400; color:var(--muted); }
  input[type=text], textarea, select { width:100%; padding:14px; font:inherit; background:var(--surface);
    color:var(--text); border:1px solid var(--line); border-radius:12px; }
  textarea { display:block; resize:vertical; min-height:132px; overflow-wrap:anywhere; }
  input:focus, textarea:focus, select:focus, summary:focus-visible { outline:2px solid #fff; outline-offset:1px; }
  .code { font-size:28px !important; letter-spacing:.3em; text-align:center; font-weight:700 !important; }
  .hint, .privacy { color:var(--muted); font-size:15px; margin:7px 0 0; }
  details { margin-top:18px; border:1px solid var(--line); border-radius:12px; padding:0 14px; }
  details[open] { padding-bottom:16px; }
  summary { padding:14px 0; cursor:pointer; }
  button { width:100%; margin-top:26px; padding:17px; font:inherit; font-weight:700; background:var(--accent);
    color:#fff; border:0; border-radius:12px; }
  button:active { opacity:.85; }
  .error { background:#3a1214; border:1px solid #ff6b6b; color:#ffd6d6; padding:12px 14px;
    border-radius:12px; }
  .privacy { margin-top:26px; }
</style>
</head>
<body><div class="wrap">
<p class="marca"><b>MM</b> IPTV</p>
$content
</div></body>
</html>"""

    /** Todo lo que se escribe en la página pasa por aquí. */
    private fun escape(value: String): String = value
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&#39;")
}
