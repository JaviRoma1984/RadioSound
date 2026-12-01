# RadioSound

Radio para Android (Kotlin + Jetpack Compose + Media3/ExoPlayer) con las **emisoras españolas más habituales**: cada una con su
**logo y su nombre**. Sigue la misma línea de diseño que **ReproMusic** (mismas 8 combinaciones de colores de IntCom, transparencia,
mini reproductor, widget, ecualizador, botón Minimizar). Funciona con la pantalla apagada, desde la notificación, desde un widget del
escritorio, con los botones de los auriculares y del coche, y es compatible con **Android Auto**.

- Local: `C:\Users\j-f-r\Documents\DEV\Repositorios\RadioSound`
- GitHub: https://github.com/JaviRoma1984/RadioSound

> **Sobre el «FM».** Los móviles no dejan a una app normal usar el chip de radio FM (y muchos, como el CPH2483, ni lo tienen
> activo). RadioSound emite **las mismas emisoras por internet** (las direcciones de emisión que ponen ellas mismas), así que
> necesita **Wi-Fi o datos** (una emisora a 64–128 kbps gasta unos 30–55 MB por hora).

## Cómo se usa

### Emisoras
La pestaña **Emisoras** lista 43 emisoras con su **logo** y su **nombre** (y, debajo, de dónde son y de qué tipo). Se toca una y suena.
- **Buscar**: el cuadro de arriba filtra por nombre o ámbito, sin importar mayúsculas ni tildes («melodia» encuentra «Melodía FM»).
- **Filtros** (rayita de botones): *Todas · Favoritas · Noticias · Música · Deportes · Autonómicas*.
- **Favoritas ♡**: cada emisora tiene un **corazón hueco**; al pulsarlo pasa a favorita (corazón relleno) y sube a la **cabeza de la
  lista**, ordenadas alfabéticamente entre ellas; el resto sigue en el orden del catálogo (las más conocidas primero).
- Tocar la emisora que ya suena abre la pantalla «Sonando».
- **La lista se desplaza sola**: cuando pasa a sonar otra emisora (la tocas, siguiente / anterior, el widget, los auriculares, el coche…) la
  lista la pone en pantalla, en el centro; también al abrir la app con la última emisora. Si ya se ve entera, no se mueve.

### Siguiente / anterior
La lista que estabas viendo (con su filtro: Todas, Favoritas, Música…; la búsqueda no cuenta, es solo una forma de encontrar la emisora)
es la «lista de reproducción»: **siguiente / anterior pasan de emisora en emisora**, y al llegar al final se da la vuelta. Vale igual en la app, el widget, la notificación, los auriculares y el coche.

### Si una emisora se corta
Se reintenta sola (misma dirección y luego las otras que tenga la emisora, con pausas crecientes). Si no hay manera, se pone en pausa y
la app avisa («No se puede sintonizar ahora»); pulsar play vuelve a probar.

### Pantalla «Sonando» y mini reproductor
Barra de abajo con logo, nombre, lo que suena y anterior · play/pausa · siguiente (sin stop: es una radio en directo). Al tocarla se abre
la pantalla completa: logo grande, nombre, **EN DIRECTO**, la canción que anuncia la emisora (si la emite), favorita ♡ y un botón para abrir
su web. Arriba a la derecha, **Minimizar** (en el color de la combinación elegida): la app desaparece y te quedas en el escritorio con el
widget; la radio sigue sonando.

**La canción.** Algunas emisoras anuncian lo que suena (ICY: «artista - título»): Rock FM, Cadena 100, Megastar FM, Flaix FM, Flaixbac,
Chocolate FM, Café del Mar, Cadena Dial… Se ve en el mini reproductor, en «Sonando», en el widget, en la notificación y en el coche. Las demás
(noticias, HLS) no la emiten y solo ponen «En directo».

### Widget del escritorio (3 de ancho × 1 de alto)
Izquierda: el **logo** de la emisora (si aún no hay ninguna, la radio del icono). A su derecha: **nombre**, lo que suena (o de dónde es) y
la fila de mandos **anterior · play ⇄ pausa · siguiente · corazón ♡**. Pulsar el logo (o los textos) abre la lista. Se puede estrechar a 2
casillas. Se añade desde el menú ⋮ → «Añadir widget al escritorio» o desde Widgets del escritorio.

### Ecualizador
Pestaña **Ecualizador**: un toque en un estilo (Rock, Pop, Jazz, Clásica, Electrónica, Hip-Hop, Metal, Acústica, Voz/podcast, Graves, Agudos)
aplica su ajuste; las 5 bandas se pueden retocar a mano. Usa el ecualizador de Android enganchado a la sesión de audio del reproductor.

### Colores y transparencia
Pestaña **Colores**: las 8 combinaciones de IntCom (Claro, Oscuro, Rosa, Blanco y manzana, Blanco y naranja, Blanco y morado, Rojo y negro,
Lima y negro), para la app y el widget, y dos barras con bolita (0 % = opaco): transparencia de la app y del widget.

## Emisoras incluidas (43)

Nacionales: Cadena SER, COPE, Onda Cero, Radio Nacional (RNE), esRadio, LOS40, Cadena Dial, Cadena 100, Europa FM, Kiss FM, Hit FM, Rock FM, M80 Radio,
Melodía FM, Radio Marca, LOS40 Classic, LOS40 Dance, LOS40 Urban, Dial Latino, Megastar FM, Radiolé, Radio 3, Radio Clásica, Radio 5 Todo
Noticias, Radio Exterior de España. Autonómicas: RAC1, RAC105, Catalunya Ràdio, Catalunya Informació, Catalunya Música, Flaix FM, Flaixbac
(Cataluña); Canal Sur Radio, Radio Andalucía Información, Canal Fiesta Radio, Chocolate FM (Andalucía); Radio Euskadi, Gaztea (País Vasco);
Radio Galega, Radio Galega Música (Galicia); IB3 Ràdio, Ibiza Global Radio, Café del Mar Radio (Baleares).

### Añadir o cambiar una emisora
1. Editar `app/src/main/assets/emisoras.json` (id, nombre, tipo `noticias|musica|deportes`, ámbito, web y una o varias direcciones `streams`).
2. Poner su logo en `tools/descargar_logos.py` (diccionario `FUENTES`) y ejecutar `python tools/descargar_logos.py` → lo baja a
   `app/src/main/assets/logos/<id>.png` (256×256).
3. `python tools/comprobar_emisoras.py` comprueba que cada dirección emite audio de verdad y que cada emisora tiene logo.

Los logos son marcas de sus emisoras y se usan solo para identificarlas. Van dentro de la app (no se descargan al abrirla), así nunca se
rompen ni dependen de la red. Las direcciones salen de las propias emisoras y de la base de datos abierta radio-browser.info; si una emisora
cambia su dirección, `comprobar_emisoras.py` la marca.

## Android Auto y coche

La app es un servicio multimedia estándar (`MediaLibraryService` de Media3) y declara `com.google.android.gms.car.application` → `media`.
El árbol del coche tiene **cuatro pestañas** (Android Auto no admite más en la raíz): la primera es *Favoritas* si hay alguna (si no, *Todas las
emisoras*), y luego *Noticias y deportes*, *Música* y *Autonómicas*; así cada emisora se alcanza. Al elegir una emisora suena y su categoría
queda como lista (siguiente / anterior pasan de emisora). Sirve también para el **Bluetooth del coche** (nombre, logo, canción y botones) y
Google Assistant ya indexa el árbol.

**Probado el 01-12-2026 con el simulador de Google (DHU 2.0) y el móvil real:** RadioSound sale en la barra de apps del coche con su icono; la
pantalla de exploración muestra las 4 pestañas con la lista (logo + nombre); al elegir COPE suena y el coche enseña logo, nombre, pausa,
anterior y siguiente; desde el coche, siguiente / anterior cambian de emisora (Cadena Dial → Cadena 100 → Cadena Dial → LOS40) y cada una enseña su
canción. Falta probarlo en un coche real.

Como la app se instala por cable (no desde Google Play), Android Auto la oculta por defecto. Para verla, **en el móvil**: Ajustes → Android
Auto → toca 10 veces «Versión» → menú ⋮ → «Ajustes para desarrolladores» → activa **«Orígenes desconocidos»** (es un ajuste del móvil: lo cambia
el usuario). Para probarlo sin coche: *Desktop Head Unit* de Google (SDK Manager).

## Compilar e instalar

```powershell
$env:JAVA_HOME = "C:\Program Files\Java\jdk-23"
.\gradlew assembleDebug testDebugUnitTest
adb install -r app\build\outputs\apk\debug\app-debug.apk
```

Copia de pruebas con otro nombre y datos propios: `.\gradlew assembleDebug -PidSuffix=.pruebas` (se instala aparte; desinstalarla al acabar).

## Código

```
app/src/main/java/com/radiosound/app/
  MainActivity.kt        pantalla, permiso de avisos, pestañas, abrir la lista desde el widget
  data/Stations.kt       catálogo (emisoras.json), filtros, búsqueda y orden con favoritas
  data/Stores.kt         favoritas y última lista
  playback/              PlaybackService (ExoPlayer + sesión + reintentos), PlayerConnection (mando de la app), Items (árbol del coche)
  widget/Widget.kt       widget 3×1 (RemoteViews) y su actualización
  art/Logos.kt           logos desde assets y LogoProvider (notificación / coche)
  eq/EqualizerController.kt   estilos y bandas
  ui/                    Compose: emisoras, reproductor, ecualizador, colores (IntCom)
app/src/main/assets/     emisoras.json y logos/<id>.png
tools/                   descargar_logos.py, comprobar_emisoras.py
```

## Norma de trabajo (fases)

✅ = lo ha comprobado el usuario · 🟡 = hecho, sin su visto bueno · ⬜ = pendiente

| Fase | Qué es | Estado |
| --- | --- | --- |
| F1 | Proyecto base (Kotlin + Compose + Media3), compila; pruebas unitarias (catálogo, logos, filtros, favoritas, búsqueda) | 🟡 |
| F2 | Catálogo de 43 emisoras con logo y nombre; todas las direcciones comprobadas con audio real | 🟡 |
| F3 | Lista: buscar, filtros (Todas, Favoritas, Noticias, Música, Deportes, Autonómicas) | 🟡 |
| F3b | Corazón hueco → favorita; sube a la cabeza de la lista (alfabético) | 🟡 |
| F3c | La lista se desplaza sola y pone en pantalla la emisora que suena (centrada) | 🟡 |
| F4 | Sintonizar y escuchar por internet; si se corta, reintenta y prueba otras direcciones | 🟡 |
| F4b | Siguiente / anterior pasan de emisora (app, widget, notificación, auriculares) | 🟡 |
| F5 | Mini reproductor, pantalla «Sonando», notificación, seguir con la pantalla apagada, retomar la última lista | 🟡 |
| F5b | Canción que anuncia la emisora (ICY) en mini reproductor, «Sonando», widget, notificación y coche | 🟡 |
| F6 | Widget 3×1: logo, nombre, lo que suena, anterior · play/pausa · siguiente · corazón (probado en el escritorio el 01-12-2026: play/pausa, siguiente, anterior, corazón y logo responden) | 🟡 |
| F6b | Botón Minimizar, en el color de la combinación elegida (la app se va y queda el escritorio con el widget) | 🟡 |
| F7 | Ecualizador por estilos de música | 🟡 |
| F8 | Colores de IntCom (8 combinaciones) + transparencia de la app y del widget | 🟡 |
| F9 | Icono de la app (una radio amarilla sobre azul noche) | 🟡 |
| F10 | Android Auto: probado con el simulador de Google y el móvil real (aparece, 4 pestañas, emisoras con logo, elegir, siguiente / anterior, canción) | 🟡 |
| F10b | Bluetooth del coche y botones de los auriculares (play con la app cerrada) | ⬜ |
| F11 | Probado en el móvil (visto bueno global del usuario) | ⬜ |
