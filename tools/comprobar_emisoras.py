#!/usr/bin/env python3
"""Comprueba que cada emisora de app/src/main/assets/emisoras.json emite audio de verdad y tiene su logo.

Uso (desde la raiz del repo):   python tools/comprobar_emisoras.py
Necesita curl en el PATH. Sale con codigo 1 si alguna emisora no tiene ninguna direccion que funcione.
"""
import concurrent.futures as cf
import json
import os
import re
import subprocess
import sys
import tempfile

RAIZ = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
CATALOGO = os.path.join(RAIZ, "app", "src", "main", "assets", "emisoras.json")
LOGOS = os.path.join(RAIZ, "app", "src", "main", "assets", "logos")
UA = "Mozilla/5.0 (Linux; Android 15) RadioSound/0.1"


def probar(url):
    tmp = tempfile.mkdtemp()
    cab, cuerpo = os.path.join(tmp, "h"), os.path.join(tmp, "b")
    try:
        subprocess.run(
            ["curl", "-sL", "-m", "8", "--max-filesize", "40000", "-A", UA, "-H", "Icy-MetaData: 1", "-D", cab, "-o", cuerpo, url],
            capture_output=True, timeout=20,
        )
        h = open(cab, "rb").read().decode("latin-1", "ignore")
    except Exception as e:
        return False, str(e)[:30]
    bloques = [b for b in re.split(r"\r?\n\r?\n", h.strip()) if b.strip()]
    ultimo = bloques[-1] if bloques else ""
    linea = ultimo.splitlines()[0] if ultimo else ""
    m = re.search(r"(?im)^content-type:\s*([^\r\n;]+)", ultimo)
    tipo = m.group(1).strip().lower() if m else ""
    tam = os.path.getsize(cuerpo) if os.path.exists(cuerpo) else 0
    cabeza = open(cuerpo, "rb").read(10) if tam else b""
    ok200 = " 200" in linea or linea.startswith("ICY 200")
    hls = cabeza.startswith(b"#EXTM3U")
    audio = tipo.startswith("audio/") or tipo == "application/ogg" or hls
    return ok200 and audio and (tam > 1500 or hls), f"{linea[:18]}|{tipo}|{tam}"


def main():
    cat = json.load(open(CATALOGO, encoding="utf-8"))["emisoras"]
    tareas = [(e["id"], i, u) for e in cat for i, u in enumerate(e["streams"])]
    res = {}
    with cf.ThreadPoolExecutor(12) as ex:
        for (sid, i, u), (ok, info) in zip(tareas, ex.map(lambda t: probar(t[2]), tareas)):
            res[(sid, i)] = (ok, info, u)
    malas = 0
    for e in cat:
        estados = [res[(e["id"], i)][0] for i in range(len(e["streams"]))]
        logo = os.path.exists(os.path.join(LOGOS, e["id"] + ".png"))
        marca = "OK " if any(estados) and logo else "MAL"
        if marca == "MAL":
            malas += 1
        print(marca, e["id"].ljust(22), "".join("+" if s else "-" for s in estados), "" if logo else " SIN LOGO")
        if not any(estados):
            for i in range(len(e["streams"])):
                print("      ", res[(e["id"], i)][1], res[(e["id"], i)][2][:80])
    print(f"{len(cat) - malas}/{len(cat)} emisoras bien")
    sys.exit(1 if malas else 0)


if __name__ == "__main__":
    main()
