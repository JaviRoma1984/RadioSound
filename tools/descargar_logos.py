#!/usr/bin/env python3
"""Descarga el logo de cada emisora y lo guarda en app/src/main/assets/logos/<id>.png (256x256).

Uso (desde la raiz del repo):   python tools/descargar_logos.py [id ...]
Sin argumentos baja los que faltan; con ids, los vuelve a bajar. Necesita Pillow (pip install pillow).
Las fuentes de cada logo estan en FUENTES: se prueba cada direccion por orden hasta que una da una imagen valida.

Los logos son marcas de sus emisoras y se usan solo para identificarlas en la lista.
Normalizado: si el dibujo ya llena el cuadrado (fondo propio) se deja asi; si tiene fondo transparente se
pone sobre blanco con margen, para que se vea igual de bien con cualquier combinacion de colores de la app.
"""
import io
import json
import os
import sys
import time
import urllib.parse
import urllib.request

from PIL import Image

RAIZ = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
SALIDA = os.path.join(RAIZ, "app", "src", "main", "assets", "logos")
UA = "RadioSound/0.1 (aplicacion personal de radio para Android; descarga de logos)"
LADO = 256


def commons(nombre, ancho=512):
    """Una imagen de Wikimedia Commons (los SVG los convierte el servidor a PNG)."""
    return "https://commons.wikimedia.org/wiki/Special:FilePath/" + urllib.parse.quote(nombre.replace(" ", "_")) + f"?width={ancho}"


LOS40 = "https://los40es00.epimg.net/estaticos/recursosgraficos/v1/img/app/los40_192.png"
ATRES = "https://statics.atresmedia.com/{}/assets/web/icons/favicon/apple-touch-icon.png"
CANAL_SUR = "https://static.canalsur.es/canalsur/public/file/2026/0506/13/apple-touch-icon-web-editorial.png"

FUENTES = {
    "cadena-ser": ["https://cadenaser00.epimg.net/estaticos/recursosgraficos/img/app/ser_192.png"],
    "cope": ["https://www.cope.es/favicon/cope/apple-touch-icon-192x192.png"],
    "onda-cero": [commons("Onda Cero logo.svg"), commons("Onda-cero-logo.png")],
    "rne-radio-1": [commons("Radio Nacional RNE 2026.png")],
    "esradio": ["https://s.libertaddigital.com/logos/esradio/256.png"],
    "rne-radio-5": [commons("RNE Radio 5 2026.svg")],
    "rne-exterior": ["https://assets.radioplayer.org/724/724505/600/600/kywx5mfr.png", commons("Radio Exterior 2026.svg")],
    "radio-marca": ["https://www.marca.com/apple-touch-icon-precomposed.png"],
    "los40": [LOS40],
    "los40-classic": [LOS40],
    "los40-dance": [LOS40],
    "los40-urban": [LOS40],
    "cadena-dial": ["https://www.cadenadial.com/wp-content/uploads/2024/03/cropped-512x512_favicon_dial-180x180.png"],
    "dial-latino": ["https://www.cadenadial.com/wp-content/uploads/2024/03/cropped-512x512_favicon_dial-180x180.png"],
    "cadena-100": ["https://www.cadena100.es/estaticos/apple-touch-icon-192x192.png"],
    "europa-fm": [ATRES.format("europafm")],
    "kiss-fm": ["https://www.kissfm.es/wp-content/uploads/2024/10/Logo-KISS-FM_Negativo-Color.png", commons("Logo KISS FM 2023.jpg")],
    "hit-fm": ["https://www.hitfm.es/wp-content/uploads/2019/06/cropped-favicon-192x192.png",
               "https://www.hitfm.es/wp-content/uploads/2019/06/cropped-favicon-180x180.png"],
    "rock-fm": ["https://www.rockfm.fm/estaticos/apple-touch-icon-192x192.png"],
    "m80": [commons("M80 Radio.svg"), commons("M80Logo2015.png")],
    "melodia-fm": [commons("MelodiaFM.png"), commons("MelodiaFM logo.svg")],
    "megastar-fm": ["https://www.megastar.fm/estaticos/apple-touch-icon-192x192.png"],
    "radiole": [commons("Radiole.png")],
    "rne-radio-3": [commons("RNE Radio 3 2026.svg")],
    "rne-clasica": [commons("Radio Clásica 2026.svg")],
    "rac1": ["https://www.rac1.cat/apple-touch-icon-120x120.png"],
    "rac105": ["https://www.rac105.cat/apple-touch-icon.png"],
    "catalunya-radio": [commons("Catalunya Ràdio 2023 Logo.svg"), commons("Catràdio (Catalunya Ràdio) logo 2023.png")],
    "catalunya-informacio": [commons("Catalunya Ràdio 2023 Logo.svg")],
    "catalunya-musica": [commons("Catalunya Ràdio 2023 Logo.svg")],
    "flaixfm": ["https://www.google.com/s2/favicons?domain=www.flaixfm.cat&sz=256"],
    "flaixbac": ["https://flaixbac.cat/icons/icon-512x512.png"],
    "canal-sur-radio": [CANAL_SUR],
    "radio-andalucia-info": [CANAL_SUR],
    "canal-fiesta": [CANAL_SUR],
    "radio-euskadi": ["https://static.mytuner.mobi/media/radios-150px/101/eitb-radio-euskadi.319d7d06.png"],
    "gaztea": ["https://cdnstorage.primeran.eus/directus/eitb/ea1e9af8-09cb-4f96-b799-8134045a6b3b.png"],
    "radio-galega": [commons("Logo Radio Galega.png")],
    "radio-galega-musica": [commons("Radio Galega Música (CRTVG).png")],
    "ib3-radio": ["https://d3u5tmyuxvrrla.cloudfront.net/apple-touch-icon-192x192.png"],
    "chocolate-fm": ["https://www.chocolatefm.com/apple-touch-icon.png"],
    "ibiza-global-radio": ["https://www.ibizaglobalradio.com/dist/img/favicon/apple-touch-icon.png"],
    "cafe-del-mar": ["https://images.radio.co/station_logos/se1a320b47.20210412021711.png"],
}


def bajar(url, intentos=3):
    for n in range(intentos):
        try:
            req = urllib.request.Request(url, headers={"User-Agent": UA, "Accept": "image/*,*/*"})
            return urllib.request.urlopen(req, timeout=30).read(8_000_000)
        except urllib.error.HTTPError as e:
            if e.code == 429 and n < intentos - 1:
                time.sleep(25)  # Wikimedia pide ir despacio
                continue
            raise
    raise RuntimeError("sin respuesta")


def normalizar(im):
    im = im.convert("RGBA")
    w, h = im.size
    esquinas = [im.getpixel(p)[3] for p in ((0, 0), (w - 1, 0), (0, h - 1), (w - 1, h - 1))]
    lleno = min(esquinas) > 235  # el dibujo ya trae fondo en las esquinas
    if lleno:
        lado = min(w, h)
        im = im.crop(((w - lado) // 2, (h - lado) // 2, (w - lado) // 2 + lado, (h - lado) // 2 + lado))
        return im.resize((LADO, LADO), Image.LANCZOS).convert("RGB")
    caja = im.getbbox()
    if caja:
        im = im.crop(caja)
    margen = int(LADO * 0.10)
    im.thumbnail((LADO - 2 * margen, LADO - 2 * margen), Image.LANCZOS)
    fondo = Image.new("RGBA", (LADO, LADO), (255, 255, 255, 255))
    fondo.paste(im, ((LADO - im.size[0]) // 2, (LADO - im.size[1]) // 2), im)
    return fondo.convert("RGB")


def main():
    os.makedirs(SALIDA, exist_ok=True)
    pedidos = sys.argv[1:]
    ids = pedidos or list(FUENTES)
    fallos = []
    for sid in ids:
        destino = os.path.join(SALIDA, sid + ".png")
        if not pedidos and os.path.exists(destino):
            continue
        ok = False
        for url in FUENTES[sid]:
            try:
                im = Image.open(io.BytesIO(bajar(url)))
                im.load()
                if min(im.size) < 90:
                    raise ValueError(f"muy pequeno {im.size}")
                normalizar(im).save(destino, optimize=True)
                print("OK ", sid.ljust(22), im.size, url[:80])
                ok = True
                break
            except Exception as e:
                print("..  ", sid.ljust(22), "fallo:", str(e)[:60], url[:70])
            if "wikimedia" in url:
                time.sleep(3)
        if not ok:
            fallos.append(sid)
        if any("wikimedia" in u for u in FUENTES[sid]):
            time.sleep(3)
    if fallos:
        print("SIN LOGO:", ", ".join(fallos))
        sys.exit(1)


if __name__ == "__main__":
    main()
