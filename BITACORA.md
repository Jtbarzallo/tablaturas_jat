# Bitácora — Tablaturas JAT

> 📌 **Regla fija de Jorge (24 dic 2026), para todas las aplicaciones:** estar siempre a la vanguardia.
> En cada cambio: hacer lluvia de ideas, buscar mejoras en cualquier aspecto (no solo las que pide Jorge), avisarle y proponerle innovaciones. Lo propuesto se anota en la lista de mejoras y lo hecho, aquí.

Cada cambio, de lo más nuevo a lo más antiguo. Antes de cada cambio se revisa esta bitácora y MEJORAS.md.

---

## 1 ene 2027 — 🎵 MuseScore también en las carpetas
**Pedido de Jorge:** «Deja MuseScore. Ya estoy suscrito» (lo pidió para Piano y Fingerstyle; aquí se iguala). Va primero en la lista de cada canción y debajo siguen las páginas gratis.

## 1 ene 2027 — 🎵 Carpetas de canciones
**Pedido de Jorge (por voz):** la lista de canciones también en Tablaturas; carpetas para encontrarlas por artista o por nombre de canción, en orden alfabético; amigable en un teléfono pequeño.
**Cómo funciona** (`Catalogo.kt`): el botón del inicio abre dos formas, «Por artista» y «Por canción» (una carpeta por letra), con buscador que no necesita tildes. ✔ = ya la tiene (guardada en la app o archivo del celular) y se abre al tocarla; las demás muestran páginas gratis y sin suscripción donde buscarla (GProTab, BitMidi, MIDI World y Google sin las que cobran), igual que Piano JAT y Fingerstyle JAT. Atrás vuelve a las carpetas.
**La lista** es `assets/pedidas.txt`, copia de `canciones/pedidas.txt` del repositorio HTML-GitHub-: si allá se agrega una, hay que copiarla aquí. Son solo nombres: las canciones tienen dueño y no se incluyen.
**Pruebas:** `pruebas/catalogo/PruebaCatalogo.kt` y pasos nuevos en `probar_app.py` con pantalla de 320 puntos.

## 1 ene 2027 — 📁 Mis archivos XML
**Pedido de Jorge:** un botón para que quede guardada la carpeta donde están sus archivos XML; no sabía si lo que abre desde la descarga queda guardado en la app.
**Cómo funciona** (`Carpeta.kt`): el primer botón del inicio busca en todo el celular .mxl, .musicxml, .xml (solo si por dentro es partitura), .mid y .gp3/4/5; lo más nuevo primero, sin repetidas. Busca de nuevo cada vez que se entra, así que lo recién bajado aparece solo. Al volver de MuseScore lleva a esta lista.
**Por qué no se elige carpeta:** Android 11 o más nuevo no deja elegir «Descargas», que es donde Chrome guarda. Se usa el permiso «Acceso a todos los archivos» (se da una vez); la app solo lee.
**Lo que se abre desde la descarga sí queda guardado:** en «Importadas» o «Canciones con sus pistas», con copia en Descargas/ReproductorJAT/Tablaturas. En la lista nueva sale con ✔.
**Pruebas:** PruebaCarpeta (5000 archivos, facturas, vacíos, repetidas, ocultos): todo bien. Las pantallas, en el Android simulado (fotos 60 a 65).
**Pendiente:** que Jorge lo pruebe en su celular.

## 27 dic 2026 — 🎸 Guitarra de verdad al abrir MIDI y partituras
**Lo que dijo Jorge:** el sonido sigue siendo de sintetizador; no suena a guitarra.
**Causas encontradas:** 1) una sola grabación por nota, que se repetía calcada; 2) el apagado de cuerdas se hacía con ruido por computadora; 3) al abrir MIDI o MusicXML se perdía la fuerza de cada nota y todo sonaba parejo; 4) una guitarra escrita en varios canales MIDI se partía en dos pistas y solo se oía una.
**Arreglo:** grabaciones nuevas cuerda por cuerda con dos fuerzas (Meta Open Sound, CC0) y cuerdas apagadas de verdad (Shinyguitar, CC0); ninguna nota repite la misma toma; `Importar` trae la fuerza y las X, y junta los canales de guitarra.
**Pruebas en la computadora:** «Hotel California», «Un Amor» y «No te vayas nunca» en MIDI y MusicXML: una sola pista, 0 grabaciones faltantes, 0 distorsión. PruebaRasgueo: todo bien.
**Pendiente:** los .gp de Guitar Pro 7 y 8 todavía no se abren aquí. Que Jorge lo oiga en su celular.

## 26 dic 2026 (tarde 4) — 🎤 Cuándo entra la voz, la letra, y qué cuerda toca el pulgar
**Pedidos de Jorge:** que diga qué bajo se toca (sexta, quinta o cuarta) en cada acorde; y ver la letra para saber cuándo empieza el canto.
**El pulgar:** en el ritmo y en la tablatura, en vez de un círculo sale 6ª, 5ª o 4ª. En Ritmo hay una lista con los acordes de la canción. Corregido: en acordes como Si menor el bajo no era la nota del acorde, y en Do el segundo bajo caía en la 3ª cuerda.
**El canto** (`Letra.kt`): se mide la pista de la voz del Separador para saber dónde empieza y termina cada frase. Un recuadro cuenta «La voz entra en 3, 2, 1», y en la tablatura sale «Aquí empieza el canto». También en «Con la canción».
**La letra:** la pega Jorge una vez (tiene derechos de autor: la app no la trae). Cada línea va a la frase que le toca según lo larga que es; si trae sus tiempos (.lrc), se usan.
**Prueba dura:** 30 voces inventadas con ruido de la banda: 30 de 30 comienzos, 603 de 603 frases y 911 de 911 líneas en su lugar. Los 24 acordes: el primer bajo es la nota del acorde y los dos están en 6ª, 5ª o 4ª.
**Límites:** con voces reales (coros, notas muy largas) alguna línea puede quedar corrida. Una canción sin pista de voz no tiene aviso.
**Respaldo:** líneas «Canto» y «Letra» del .txt en Descargas.
**Checklist:** 1) MEJORAS ✔ 2) código ✔ 3) prueba ✔ 4) demo ✔ 5) GitHub ✔ 6) Android simulado 7) que Jorge lo pruebe

## 26 dic 2026 (tarde 3) — 👍 Bajos con el pulgar
**Pedido de Jorge:** al tocar acordes, los que saben también tocan bajos con el pulgar y suena más profesional.
**Cómo funciona:** botón «Bajos con el pulgar» en Ritmo, sirve con todos los ritmos. El pulgar toca el bajo del acorde al empezar el compás y la otra cuerda gruesa en la mitad; los dedos rasguean solo las cuatro delgadas, para que el bajo siga sonando. Antes de cambiar de acorde, el bajo pasa por la nota vecina.
**Prueba dura:** los 12 ritmos con pulgar se guardan y se leen; los bajos quedan siempre en las cuerdas gruesas (la prueba encontró un bajo muy agudo en Fa, corregido).
**Límites:** apagado al inicio, para que Jorge lo prenda cuando quiera. Bolero, ranchera y balada de piano ya lo llevan.
**Respaldo:** va dentro del ritmo guardado en el .txt.
**Checklist:** 1) MEJORAS ✔ 2) código ✔ 3) prueba ✔ 4) demo ✔ 5) GitHub ✔ 6) Android simulado 7) que Jorge lo oiga

## 26 dic 2026 (tarde 2) — 🎸 El rasgueo como en la canción
**Pedido de Jorge:** el rasgueo no suena como en la pista original y la mayoría de sus canciones lo llevan; donde la guitarra calla queda un silencio, y un guitarrista no se queda callado; quiere ritmos flamencos y españoles, y una base de rasgueos según su música. La idea central, en sus palabras: que suene como la canción.
**Lluvia de ideas → elegido:** copiar el ritmo de la misma grabación en vez de inventarlo. **Descartado por ahora:** grabaciones de rasgueos completos (no sirven para cualquier acorde ni velocidad).
- **«⭐ El de esta canción»** (`Ritmo.deLaCancion`): busca qué golpes se repiten compás a compás. Dice a cuál ritmo de la lista se parece. Si no hay uno claro, no lo inventa.
- **Base de rasgueos:** el de cada canción que se abre queda en «De tus otras canciones», con respaldo en Descargas («Mis rasgueos»). Su música está solo en el celular, por eso la arma la app.
- **Silencios** (`Ritmo.rellenar`): rasguea suave el acorde que suena ahí, y para antes de la nota que sigue. Prendido en canciones grabadas; en partituras de internet se prende a mano (ahí el silencio suele ser a propósito).
- **Ritmos nuevos:** con acentos, bajo solo y rasgueado (se abren los dedos). La rumba va en 3+3+2.
- **Sonido:** error corregido: al subir la mano se apagaban las cuerdas gruesas y sonaba cortado. Ahora cada golpe usa otra toma, los suaves son más opacos, hay roce de uña y un eco de cuarto.
**Prueba dura:** 180 rasgueos inventados con mano humana y golpes perdidos: 180 bien; 40 sin ritmo: ninguno inventado. Relleno con los 12 ritmos: el punteo no se toca y el acorde es el correcto. Las pruebas anteriores de rasgueo: TODO BIEN.
**Corrección de Jorge al oír el demo:** rock y «como piano» eran un golpe parejo que no aportaba nada, y muchas de Keane son baladas. Rehechos: rock con golpe seco en 2 y 4 y subidas que empujan; «Balada de piano» con el bajo y la mano que va llenando.
**Límites:** si suena mejor lo decide el oído de Jorge. Con música real acertará menos. El ritmo se copia, la fuerza de cada golpe todavía no.
**Respaldo:** el ritmo y la opción de silencios van dentro del .txt en Descargas.
**Checklist:** 1) lluvia de ideas ✔ 2) motor ✔ 3) prueba ✔ 4) pantalla ✔ 5) respaldo ✔ 6) demo para oír ✔ 7) GitHub ✔ 8) Android simulado 9) que Jorge pruebe con «No te vayas nunca»

## 26 dic 2026 (tarde) — 🎸 Varios instrumentos en una sola tablatura
**Pedido de Jorge:** no lee partituras. En cada canción manda un instrumento distinto (en «Ingrato Amor», voz y guitarra; en otras, el teclado): quiere escoger cuáles y tener una sola pista en tablatura.
**Lluvia de ideas → elegido:** se elige en el Separador, con los mismos botones «Solo» con que se escucha. El Separador escribe una sola hoja con esos instrumentos y la manda aquí con «unir»: se abre la mesa y pregunta de una vez Completo / Medio / Fácil. **Descartado:** juntar las partituras sueltas que ya existen (si un instrumento toca un anticipo antes del primer compás, su hoja empieza un compás antes y quedarían corridas 4 tiempos; comprobado en la prueba); otra pantalla de selección (repetía los botones).
**Se manda solo (segundo pedido):** el Separador deja las notas de todos los instrumentos al final del archivo de la guitarra, que esta app ya lee. En cada canción sale «🎚 Escoger instrumentos», que abre la mesa de pistas.
**También:** el título dice qué instrumentos lleva («Voz + Guitarra (Fácil)»), para no confundir dos combinaciones de la misma canción.
**Prueba dura:** 30 canciones inventadas × 4 combinaciones × 3 niveles (`pruebas/mesa/PruebaJuntas.kt`): la voz queda completa y a tiempo, y la mano siempre alcanza.
**Límites:** las notas las escucha la app: es un borrador. Con música real habrá más errores que en la prueba.
**Respaldo:** la hoja queda en Descargas/SeparadorJAT/Partituras y la tablatura en Descargas/ReproductorJAT/Tablaturas.
**Checklist:** 1) MEJORAS ✔ 2) lluvia de ideas ✔ 3) código ✔ 4) prueba en computadora ✔ 5) GitHub ✔ 6) Android simulado 7) que Jorge lo pruebe

## 26 dic 2026 — 📂 El .mxl de MuseScore no se podía abrir
**Problema de Jorge:** «Passacaglia» (Halvorsen, piano, .mxl) no abría.
**Causa (reproducida en Android simulado):** «📂 Abrir guardada» solo aceptaba texto: el .mxl salía gris y no se podía tocar. Además, si el celular llama «zip» al .mxl (es un zip por dentro), la app no salía en «Abrir con» ni en «Compartir». El lector no fallaba: «📥 Importar» sí lo abría.
**Arreglo:** «Abrir guardada» usa la misma entrada que «Importar» (se quitó el código repetido); tipos zip y por nombre (.mxl, .musicxml, .gp3-5, .mid) en el manifiesto; los errores salen en una ventana fija con el detalle, no en un mensaje que se va.
**Prueba dura:** archivo real de Jorge con el lector de la app en la computadora: 1030 notas, arreglo Completo / Medio / Fácil sin fallas. En Android simulado, antes y después, con una partitura de piano de notas al azar (`pruebas/probar_importar.py`): se queda en la prueba de cada compilación.
**Falta probar:** en el celular de Jorge.
**Checklist:** 1) MEJORAS ✔ 2) reproducir ✔ 3) arreglo ✔ 4) prueba ✔ 5) bitácora ✔ 6) GitHub ✔ 7) compilar 8) que Jorge actualice y pruebe

## 25 dic 2026 (noche 3) — 🎤 La banda sin la guitarra
**Pedido de Jorge:** pidió que se le explicara mejor la idea y la aprobó («Hazlo»): que suene toda la canción menos la guitarra, como un karaoke para guitarrista.
**Lluvia de ideas → elegido:** mezclar voz, bajo, batería, teclado y otros en un .wav temporal y tocarlo con el mismo reproductor de la guitarra (así sirven lento, medio y normal sin cambiar el tono). **Descartado:** tocar las pistas por separado (se pueden desfasar).
- En «Con la canción», tres botones: 🎤 La banda, 🎧 Guitarra, 🎸 Rasgueo, y debajo para qué sirve cada uno. Recuerda el último elegido. Se puede cambiar mientras suena.
- «La banda» solo aparece si la canción está separada en el Separador de Pistas.
**Error encontrado en la prueba y corregido:** en lento o medio, el acorde podía parpadear justo al cambiar (el reloj del reproductor retrocede una pizca), y el aviso llegaba hasta 0,2 s tarde porque ese reloj avanza a saltos. Ahora la app lleva un reloj propio y parejo.
**Límites:** si la separación no es perfecta, queda un poco de la guitarra original. La primera vez tarda unos segundos en preparar.
**Respaldo:** el .wav no se respalda: es temporal (últimas 3 canciones) y vuelve a salir de las pistas, que sí están en Descargas.
**Checklist:** 1) mezcla ✔ 2) botones con explicación ✔ 3) GitHub ✔ 4) Android simulado ✔ (nivel del sonido igual al de la mezcla sin guitarra) 5) que Jorge lo pruebe

---

## 25 dic 2026 (noche 2) — 👂 Acordes desde el piano y el bajo
**Pedido de Jorge:** aprobó («Hazlo») sacar los acordes también del piano y el bajo, para que «Solo acordes» sirva aunque la guitarra solo puntee.
**Lluvia de ideas → elegido:**
- Tablaturas lee el archivo de 6 pistas que ya deja el Separador en Descargas (mismo título y duración). No se tocó el Separador.
- `Oido.kt` (sin Android): pulso con la batería, suma lo que suena en cada tiempo, y elige compás (4 o 3) y acordes juntos: los cambios suelen caer en el primer tiempo y ahí el bajo manda.
- Una sola pasada del modelo con bajo + teclado + guitarra + otros: acierta igual que dos (97 y 96 %) y tarda la mitad.
**Descartado:** usar la voz (adorna y confunde); decidir por golpes sueltos (80 %); pasar el bajo aparte.
**Prueba dura:** 16 canciones inventadas y separadas de verdad. Las 11 primeras con solo guitarra: 51 %; con todo: 97 %. Las 5 de examen (vals, sin batería, velocidad que varía, séptimas, cambios rápidos), que no se usaron para afinar: 95 %. En la app, las 16: 96 %.
**Límites:** son canciones inventadas; con música real será menos. Solo acordes mayores y menores. Una canción sin separar sigue usando solo la guitarra.
**Respaldo:** línea «Acordes de la canción:» del .txt en Descargas. Al rehacer una tablatura se conservan los acordes y lo aprendido.
**Checklist:** 1) medir ✔ 2) oído ✔ 3) pantalla con avance y salida ✔ 4) respaldo ✔ 5) GitHub ✔ 6) Android simulado ✔ (canción donde la guitarra puntea: 99 % del tiempo bien) 7) que Jorge lo pruebe

---

## 25 dic 2026 (noche) — 🎵 Solo acordes: acompañar antes de saberse cada nota
**Pedido de Jorge:** aprobó («Sí, hazlo») la lección de solo acordes, porque no entiende partituras y busca aprender paso a paso.
**Lluvia de ideas → elegido:**
- `Acompanar.kt` (sin Android): decide el acorde de cada golpe (notas del acorde suman, ajenas restan, cambiar cuesta); 24 formas fáciles con su dedo; busca el traste del capo que las vuelve más fáciles; lista de cambios del más usado al menos usado.
- `AcordesPaso.kt`: 1) cada acorde (dibujo, dedos, ✕ en lo que no se toca, cuerda por cuerda, dictado) 2) los cambios, con el dedo que no hay que levantar 3) con la canción: «ahora Am, sigue F en 3», lento/medio/normal, con la guitarra grabada (sin cambiar el tono) o con rasgueo.
- Si la guitarra solo puntea, lo dice y no inventa acordes.
- `Hoja.kt`: lo común de las lecciones en un solo lugar (Paso.kt quedó más corto).
**Descartado:** acordes con 7ª y bajos raros (confunden al empezar); decidir por ventanas de tiempo (fallaba si los cambios eran rápidos: 78 %).
**Prueba dura:** `pruebas/acompanar/`, 600 canciones inventadas en todos los tonos. Rasgueo 99 % del tiempo bien (97 % con fallos del detector); arpegio 89 % (67 % con fallos); melodías: se calla en 99–100 de cada 100. Con audio de respuesta conocida: 95, 98 y 96 %.
**Límites:** en arpegios con muchas notas perdidas se equivoca 1 de cada 3 veces. No escucha tu guitarra: «Ya me sale» lo decides tú.
**Respaldo:** línea «Acordes aprendidos:» del .txt en Descargas.
**Checklist:** 1) buscador ✔ 2) prueba dura ✔ 3) pantallas ✔ 4) respaldo ✔ 5) GitHub ✔ 6) Android simulado ✔ (también con la guitarra grabada a 0,75 y 0,5) 7) que Jorge lo pruebe

---

## 25 dic 2026 (tarde 2) — ↓↑ Ritmo del rasgueo
**Pedido de Jorge:** el rasgueo solo iba hacia abajo; quiere que suba y baje según la canción y que la app enseñe cuándo baja, cuándo sube y cuándo es mute.
**Causa:** solo alternaba si los rasgueos iban a menos de 0,36 s; en «Shape of my heart» van cada 0,7 s.
**Lluvia de ideas → elegido:**
- `Ritmo.kt` (sin Android): la mano es un péndulo, baja en los tiempos y sube en los «y». `auto` deduce ↓ ↑ del momento de cada rasgueo; `aplicar` toca los acordes de la canción con un ritmo elegido, sin mover los cambios de acorde ni tocar el punteo.
- Flechas ↓ ↑ ✕ sobre la tablatura y en «Ahora / Sigue». En el mute se ve «x» en las cuerdas y suena seco.
- Pantalla «↓↑ Ritmo del rasgueo»: casillas grandes con la cuenta (1 y 2 y…), 5 ritmos, practicar lento o normal con un acorde de la canción, armar uno propio tocando las casillas y usarlo en la canción.
- También: nombres de acordes ya no se cortan (la letra se angosta) y título limpio (sin _ ni número largo).
**Límites:** el mute no se detecta de la grabación; sale del ritmo que se elige. ↓ ↑ se deducen, no se oyen. Se supone que el primer rasgueo cae en el tiempo 1.
**Respaldo:** el ritmo va en la línea «Rasgueo:» del .txt en Descargas.
**Prueba dura:** `pruebas/toque/` (6000 canciones al azar) y pantalla en Android simulado.
**Checklist:** 1) motor ✔ 2) sonido del mute ✔ 3) flechas ✔ 4) pantalla ✔ 5) respaldo ✔ 6) pruebas en PC ✔ 7) GitHub ✔ 8) Android simulado 9) que Jorge lo pruebe

---

## 25 dic 2026 (tarde) — 🎸 El punteo suena a punteo y el rasgueo a rasgueo
**Pedido de Jorge:** en «Solo las notas» todo sonaba como un jalón de cuerdas al mismo tiempo.
**Causa:** todas las cuerdas de un golpe arrancaban en el mismo instante y con la misma fuerza.
**Lluvia de ideas → elegido:** `Toque.kt` (la «mano derecha», sin Android). Decide según las cuerdas de cada golpe:
- Punteo: 1 nota, exacta en su tiempo. Pellizco: 2–3 cuerdas con los dedos, 12 ms entre cuerdas, bajo primero y melodía más clara.
- Rasgueo: 4 o más cuerdas (o 3 vecinas); barre cuerda por cuerda (17 ms abajo, 13 ms arriba), alterna abajo/arriba si van seguidos (< 0,36 s).
- El acorde anterior se apaga al rasguear el nuevo; una nota pisada se apaga cuando la mano se va a más de 5 trastes.
- Grabaciones recortadas: algunas traían hasta 14 ms de silencio al inicio.
- Muchas cuerdas a la vez: el volumen se redondea, sin distorsión.
Vale para «Solo las notas», la lección, la mesa de pistas y al tocar un número o un acorde.
**Límite:** la dirección (abajo/arriba) se deduce del ritmo; no se lee de la grabación. Las tablaturas ya hechas sirven: no hay que rehacerlas.
**Prueba dura:** `pruebas/toque/PruebaToque.kt` y la de la mesa: TODO BIEN.
**Respaldo:** no cambia ningún dato guardado.
**Checklist:** 1) causa ✔ 2) motor ✔ 3) pruebas ✔ 4) bitácora/MEJORAS ✔ 5) GitHub ✔ 6) compilar 7) que Jorge lo oiga

---

## 25 dic 2026 — 🎓 Aprender paso a paso y mejor oído
**Pedido de Jorge:** no entiende las partituras; quiere tablaturas o una forma de aprender paso a paso.

**Lluvia de ideas → elegido:** explicar la tablatura desde cero (4 pantallas y una práctica donde toca el brazo de la guitarra); partir la canción en pedazos de 4 golpes; primero nota por nota con el dibujo del brazo y el número de dedo, después junto y lento; 🗣 que la voz dicte (manos ocupadas, letra difícil de ver); lo que se repite en la canción no se vuelve a estudiar.

**Checklist**
- [x] `Leccion.kt` (pedazos, dedos, frases, avance): sin Android, probado en la PC. Dedos de La menor, Do, Re, La, Sol y Fa con cejilla iguales a los de los métodos
- [x] `Paso.kt`: pantallas y `Diapason` (el brazo va igual que la tablatura: arriba la cuerda delgada)
- [x] Entradas: botón en la tablatura, en la lista y desde el Separador (extra «clave»)
- [x] Mejor oído en `Tablatura.notas/unir`: ataque 0,55 · sonido 0,4; un rasgueo que se repite ya no se borra como re-ataque falso
- [x] Prueba en Android simulado en cada compilación (rama `pruebas`)
- [ ] Falta: probarla con la guitarra real de Jorge

**Medido con guitarras inventadas ya separadas (bien / total, de más):** arpegio 122/128 +14 → 123/128 +18; rasgueo 202/600 +30 → 452/600 +16; punteo 97/97 +6 → 97/97 +0; arpegio con piano 145/160 +67 → 148/160 +87 (las de más son del piano).

**Respaldo:** el avance va en la línea «Pedazos aprendidos» dentro del .txt de la tablatura en Descargas.

**Ojo:** las tablaturas ya hechas no cambian solas; para usar el oído nuevo hay que tocar «↻ Hacerla de nuevo» (borra el avance de esa canción).

---

## 20 dic 2026 — Fase 1: línea de tiempo arreglada, acordes, práctica e importar de internet
**Pedido de Jorge:** la línea de tiempo no funciona en «solo las notas» (quiere aprender ritmo y velocidad); que la app reconozca si toca bien (fase 2); ponerle el nombre del acorde a la tablatura; importar tablaturas de internet y buscarlas desde la app. Aprobó todas las mejoras propuestas (bucle, metrónomo, afinador, letra grande, puntaje…).

**Causa del error (confirmada en el código):** al tocar «Solo las notas», el sonido se arma en otro hilo y durante ese rato todavía no "suena". El seguimiento de la línea de tiempo veía que nada sonaba y se apagaba en el primer paso. Ahora `Sonido` tiene un estado «preparando» que cuenta como sonando, y un número de turno para que una mezcla vieja nunca suene encima de la nueva.

**Cambios:**
- `Acordes.kt` (nuevo): nombra rasgueos (16 tipos: mayor, menor, 7, m7, maj7, 5, sus2/4, dim, aug, 6, m6, add9, 7sus4, m7b5, dim7, con bajo) y arpegios (tramos de hasta 1,6 s, notas de paso pesan menos). Solo se escribe cuando cambia.
- `TabView`: fila de acordes tocable, tamaño de letra, colores por cuerda, borde verde en el pedazo que se repite.
- Pantalla: ▶ por renglón (empieza ahí con guitarra o notas, lo último usado), 🔁 repetir uno o varios renglones (también con la guitarra grabada), subir 5 % por vuelta, 🥁 cuenta 1-2-3-4 (con el ritmo del archivo si lo trae), A−/A+ (14–30), 🎨, «Ahora» con acorde + «Sigue».
- `Importar.kt` (nuevo): Guitar Pro 3/4/5, MusicXML (+.mxl), MIDI y texto. Reconoce el formato por el contenido. Si la afinación no es estándar, recalcula las cuerdas. Pistas a elegir. .gpx/.gp (GP6–8) avisan que todavía no.
- Lista: «📥 Importar tablatura» y sección «📥 Importadas». Manifiesto: «Compartir» y «Abrir con».
- Ícono sello de cera (púa con cuerdas y 5-7-0 en relieve), dibujado con cairo.

**Pruebas duras (en la computadora, mismo código de la app):**
- Guitar Pro: los 39 archivos de prueba de PyGuitarPro (gp3, gp4, gp5 5.00 y 5.10: acordes, efectos, armónicos, ligaduras, voces, RSE, repeticiones…). Comparado nota por nota con PyGuitarPro: 38 de 38 pistas iguales (en «Voices» dos voces pisan la misma cuerda al mismo tiempo: queda una, no se puede tocar doble). Error encontrado y arreglado: el último salto de línea de los gp5 puede faltar al final del archivo.
- MIDI con cambio de tempo (100 → 140): 200 de 200 notas en su segundo.
- MusicXML con tablatura: 200 de 200 notas con su cuerda y traste.
- Texto: riff de 19 golpes leído igual que el original (incluye acorde y números de 2 cifras).
- Acordes: 15 de 15 (Am, C, G, E7, Dm, F, A5, D, Bm, Am7, Cmaj7, Asus4, G/B, Em, B7); arpegios Am → C → G reconocidos.
- Guardar y volver a leer una importada: mismos golpes, tiempos y ritmo.
- Toda la app compila contra Android 13 en la computadora.

**Checklist:** 1) MEJORAS.md ✔ 2) causa del error ✔ 3) acordes + pruebas ✔ 4) práctica ✔ 5) importar + 39 archivos reales ✔ 6) ícono ✔ 7) compilar en la computadora ✔ 8) subir y compilar en GitHub 9) Jorge prueba: «Solo las notas» con la raya, ▶/🔁, importar un .gp5

**Respaldo:** las importadas se guardan como .txt en Descargas/ReproductorJAT/Tablaturas (con tiempos y ritmo) y se pueden volver a abrir con «📥 Importar» o «📂 Abrir guardada». Ajustes (letra, colores, cuenta) son solo preferencias.

---

## 6 dic 2026 (tarde 2) — Notas corridas en el tiempo + guitarra de acero o nylon
**Reporte de Jorge:** la línea de tiempo termina pero la música sigue: faltan notas, se saltan. Y el sonido de las notas debe ser de guitarra de acero o de nylon.

**Causa (confirmada):** el modelo escucha en ventanas de ~2 s; cada una devuelve 142 cuadros pero avanza solo 141,27. Se ponían seguidos, así que las notas quedaban cada vez más adelantadas (≈0,3 s al minuto, ≈1 s a los 4 min) y el final de la canción se cortaba. La referencia de Python lo corregía con `tiempos()`; la app no.

**Arreglo:** cada cuadro se escribe en su segundo real (`g = (inicio de la ventana + f·256) / 256`). Prueba con 4 min y 702 notas conocidas (pruebas/largo.py): antes, 1er minuto 38/172 y último 5/169 en su lugar; ahora 125/172 y 124/169. Las tablaturas hechas antes no traen la marca «Cálculo v2» y la lista muestra «⚠ Rehacer: tiene notas corridas».

**Sonido:** ya eran grabaciones reales de guitarra de acero (el botón tenía 🎹 y parecía piano). Ahora se elige Guitarra de acero / Guitarra de nylon (FreePats; nylon CC0; 6 notas que faltaban en nylon se sacan de la vecina subida un semitono). Al elegir suena un acorde de muestra. Se recuerda la elección.

**Checklist:** 1) MEJORAS.md ✔ 2) causa encontrada y probada en Python ✔ 3) arreglo en Analizador.kt ✔ 4) Tablatura.kt probado ✔ 5) acero/nylon ✔ 6) subir y compilar 7) Jorge rehace sus tablaturas y prueba

**Respaldo:** sin cambios (el .txt en Descargas; la elección de guitarra es solo un ajuste).

---

## 6 dic 2026 (tarde) — Línea de tiempo y sonido de cada nota
**Pedido de Jorge:** una línea de tiempo para saber qué nota tocar y poder oír cómo suena cada nota. Aprobó la maqueta (incluida la velocidad para practicar, que propuse yo).

**Cambios:**
- Cada golpe guarda su segundo exacto (línea `@` debajo de cada renglón del .txt). Los archivos viejos sin `@` se leen igual y el tiempo se estima por los guiones.
- `TabView`: dibuja el renglón con la raya roja que avanza entre golpes, la nota actual en amarillo y las ya tocadas en verde claro. Tocar un número hace sonar esa nota (o el golpe entero si se toca fuera de los números).
- `Sonido`: 45 grabaciones reales de guitarra de acero (FreePats, GPL 3 con excepción para sonidos; licencia en assets/notas). «Solo las notas» arma la tablatura con esas grabaciones; cuando una cuerda vuelve a sonar se apaga la nota anterior de esa cuerda.
- Velocidad 50–100 %: la guitarra con PlaybackParams (no cambia el tono); las notas se separan más.

**Pruebas en la computadora:** guardar y volver a leer da las mismas columnas, trastes y tiempos (38 golpes). La mezcla de «Solo las notas», pasada otra vez por Basic Pitch, se oye en su tiempo: 42 de 56 a velocidad normal y 43 de 56 a la mitad (el límite es el detector, no la mezcla).

**Checklist:** 1) MEJORAS.md ✔ 2) maqueta aprobada ✔ 3) Tablatura.kt probado ✔ 4) mezcla probada ✔ 5) pantalla ✔ 6) subir y compilar 7) que Jorge pruebe

**Respaldo:** el .txt de Descargas ahora también guarda los tiempos.

---

## 6 dic 2026 — v1
**Pedido de Jorge:** una app aparte (repo tablaturas_jat) que cree tablaturas a partir de la pista de guitarra.

**Cómo funciona:** guitarra de Descargas/ReproductorJAT/Guitarras → mono 22 050 Hz → Basic Pitch (nmp.onnx, 2 hilos, prioridad baja) → notas → golpes (notas que empiezan a menos de ~90 ms) → posiciones por programación dinámica (mano que se mueve poco, acordes en 5 trastes, preferir trastes bajos y cuerdas seguidas) → texto.

**Prueba:** guitarra de 54 notas conocidas armada con las muestras FreePats. Basic Pitch tal cual daba 103 notas de más (vuelve a "atacar" las notas que siguen sonando). Arreglos: sin el truco de melodía, unir re-ataques flojos (< 0,8), quitar armónicos. Resultado: 40 de 54 bien, 16 sobrantes. Kotlin y Python dan las mismas 56 notas. La tablatura se guarda y se vuelve a leer igual.

**Checklist:** 1) MEJORAS.md ✔ 2) prueba en Python ✔ 3) Tablatura.kt probado en la computadora ✔ 4) pantalla, lectura de audio y modelo ✔ 5) subir a GitHub ✔ 6) compilar (la 1ª vez falló al bajar una librería de Maven; se relanzó) 7) que Jorge pruebe con una guitarra real

**Respaldo:** cada tablatura en Descargas/ReproductorJAT/Tablaturas (.txt), se abre con «📂 Abrir guardada».

## 20 dic 2026 — 🔴 Ícono nuevo: sello de cera
- Ícono cambiado al sello de cera de JAT (dibujado por código, liviano): cera gruesa con relieve, brillo y burbujas; símbolo de la app en metal cromado. Colores por tipo: rojo = música, verde oscuro = estudio, azul = trabajo, negro = herramientas.
- Archivos: res/drawable/jat_sello_bg.xml, jat_sello_fg.xml, mipmap-anydpi-v26/jat_sello.xml y PNG por densidad (si es Android); .ico / favicon / sello.png según el programa. Los íconos viejos quedan sin usar.

## 21 dic 2026 — Arreglo: la tablatura guardada (.txt) no se abría
**Problema de Jorge:** «Tablatura_3ac9bbd0_-_Aranjuez.txt» (importada de MusicXML) no abría en Tablaturas JAT.
**Causa:** el archivo estaba bien (probado con Tablatura.kt en la computadora: 38 renglones, cada uno con sus tiempos @, sin errores). Faltaba `text/plain` en el filtro «Abrir con» (VIEW) del AndroidManifest: al tocar el .txt en Descargas, Android no se lo daba a la app.
**Arreglo:** VIEW acepta text/plain, text/xml y application/xml. Además el nombre con guiones bajos (como queda al pasarlo por WhatsApp o una descarga) se reconoce igual para enlazarlo con su guitarra.
**Checklist:** 1) probar el archivo con el código de la app ✔ 2) arreglar el manifiesto ✔ 3) nombre con _ ✔ 4) MEJORAS.md y bitácora ✔ 5) subir a GitHub ✔ 6) compilar en GitHub 7) que Jorge pruebe «Abrir con → Tablaturas JAT»

## 21 dic 2026 — Varias guitarras: «Ver juntas» (🔊/🔇) y «Unir en una» (arreglos)
**Pedido de Jorge:** el MusicXML de Aranjuez trae 2 guitarras; quiere verlas juntas, silenciar una para tocarla él, y unirlas en una sola con arreglos donde la mano no alcanza.
**Cómo funciona:**
- Al importar un archivo con varias pistas, arriba salen «🎸🎸 Ver juntas» y «🔗 Unir en una».
- Juntas: cada golpe sabe de qué guitarra es (`voz`). `bloquesJuntas`: renglón de la guitarra 1 y debajo lo que toca la 2 en ese mismo rato. Botón 🔊/🔇 por guitarra (la silenciada se ve gris y no suena en «Solo las notas"). La línea de tiempo marca un renglón por guitarra.
- Unir (`Tablatura.unir`): octava si no alcanza → quitar repetidas → quitar notas del medio (melodía y bajo se cuidan) → subir el bajo → quitar el bajo (último recurso). Luego el cálculo de posiciones de siempre. Notas arregladas en naranja; al tocarlas dice qué se hizo. Aviso con el % tocable; si < 70 % aconseja «Ver juntas».
- Archivo: «## n Nombre» antes de cada renglón (juntas) y «! golpe=arreglo» después de los tiempos (unida). Los archivos viejos se leen igual.
**Prueba dura (computadora, Tablatura.kt real):** Aranjuez + 2ª guitarra inventada con bajos, acordes de 5 notas y saltos imposibles: 443 golpes, 0 imposibles, melodía intacta 443/443, 90 % tal cual, 65 ms. Guardar y volver a leer: igual (unida y juntas).
**Respaldo:** las dos versiones se guardan también en Descargas/ReproductorJAT/Tablaturas.
**Checklist:** 1) MEJORAS ✔ 2) motor + prueba ✔ 3) pantalla ✔ 4) bitácora ✔ 5) GitHub ✔ 6) compilar 7) que Jorge pruebe con su Aranjuez
**Pendiente:** regla de adornos rápidos (no implementada).

## 21 dic 2026 — Arreglo: MusicXML sonaba rápido (no como la partitura)
**Problema de Jorge:** score.xml de Aranjuez (partes «Voice» y «Piano») sonaba rápido.
**Causa:** el ritmo (♩ = 68) venía solo en la 1ª parte; la 2ª no lo repetía y la app le ponía 120 por defecto (1,76 veces más rápido).
**Arreglo:** se leen todas las partes primero y la que no trae ritmo usa el de la partitura.
**Prueba dura:** lector independiente en Python vs app (Importar.kt real): Voice 313 golpes y Piano 356, mismos segundos nota por nota (♩ = 0,88 s).
**Checklist:** 1) causa ✔ 2) arreglo ✔ 3) prueba ✔ 4) bitácora ✔ 5) GitHub ✔ 6) compilar 7) Jorge vuelve a importar (las ya guardadas tienen los tiempos viejos)

## 21 dic 2026 — Botón ⬇ Actualizar
**Pedido de Jorge:** no tenía el botón de actualización.
**Cómo funciona:** en la pantalla principal, «⬇ Actualizar la app (tienes la 1.0.x)». Pregunta a GitHub la última versión; si es más nueva, la baja con el descargador de Android y abre el instalador. Si falta el permiso, abre «Permitir de esta fuente». Sin receptores: revisa la descarga cada segundo (liviano). Misma firma (jat.keystore), así que se instala encima sin borrar tablaturas.
**Checklist:** 1) permisos INTERNET + instalar ✔ 2) botón ✔ 3) bitácora/MEJORAS ✔ 4) GitHub ✔ 5) compilar 6) Jorge instala esta versión a mano por última vez; desde ahí, con el botón

## 21 dic 2026 — Arreglo automático: música de piano ➜ una guitarra clásica
**Pedido de Jorge:** «Corazón de Niño» (piano, MusicXML) pedía trastes imposibles; quiere que el programa acomode solo esta y las próximas obras. Oyó la muestra y la aprobó.
**Por qué no bastaba bajar tonos:** el original llega al traste 34; bajando 3 tonos todavía llega al 28. Hay que bajar octavas por secciones.
**Cómo funciona (`Arreglo.kt`, sin Android):**
- Papeles: melodía (nunca se quita), bajo, segunda voz, acompañamiento. Usa los dos pentagramas; en MIDI, las dos pistas o el Do central.
- La melodía cambia de octava por secciones, lo menos posible, con techo en el traste 13.
- Prueba los 12 tonos y la 6ª en Mi o en Re; se queda en el tono original salvo que otro sea claramente más cómodo.
- Digitación con la mano: máximo 5 trastes, 4 dedos, cejilla y melodía sostenida. Lo que no cabe se quita (acompañamiento → segunda voz → bajo) y se marca en naranja.
- Al importar una partitura así pregunta: Completo / Medio / Fácil / Dejar como está. En archivos con varias pistas, arriba de la lista.
**Afinación 6ª en Re:** el archivo dice «6ª cuerda en Re», el renglón se llama D y la pantalla avisa; suena bien en acero y nylon.
**También:** MusicXML sigue repeticiones, casillas, D.S./D.C. y Coda. La mezcla de «Solo las notas» ya no busca en toda la lista por cada nota (más liviana).
**Respaldo:** cada arreglo se guarda en Descargas/ReproductorJAT/Tablaturas.
**Prueba dura (código real de la app, en la computadora):** Corazón de Niño 1873 notas (con repeticiones) en 0,2 s, traste máximo 13, queda el 83 %; 60 pianos inventados, casos raros y una obra de 10 min (0,13 s): melodía completa y 0 posiciones imposibles, en los 3 niveles. Importar tablatura y MIDI: igual que antes.
**Falta probar:** la digitación en una guitarra real, y las pantallas en el celular.
**Checklist:** 1) MEJORAS ✔ 2) motor ✔ 3) pruebas ✔ 4) pantalla ✔ 5) bitácora ✔ 6) GitHub ✔ 7) compilar 8) que Jorge vuelva a importar score.xml

## 22 dic 2026 — 🎚 Mesa de pistas y «Mi pista final»
**Pedido de Jorge:** al importar una canción con muchas pistas había que abrirlas una por una (y volver a importar). Quiere verlas todas en una pantalla, escucharlas, silenciar u ocultar las que no sirven para guitarra y unir las que queden en una sola pista para aprender la melodía.
**Cómo funciona:**
- Al importar un archivo con varias pistas se abre la mesa (reemplaza la lista «¿Qué pista quieres ver?»). Por pista: 🔊/🔇, 🎧 Sola, ⭐ Melodía, ✕ Ocultar, dibujo de dónde toca (al tocarlo suena desde ahí) y si cabe en la guitarra. Tocar el nombre abre solo esa tablatura.
- Las repetidas empiezan ocultas. La melodía se propone sola (voz → solo → la más aguda).
- «Hacer mi pista final» (`Mesa.juntar` + `Arreglo`): manda la melodía; donde calla más de 1,5 s la reemplaza un solo o la pista más aguda que toque seguido. Mismo tono y afinación que la canción, para tocar encima.
- `Mezclador`: mezcla mientras suena; silenciar es al instante y no arma toda la canción en memoria.
- Se quitó `Tablatura.unir` y el botón «Unir en una» (los reemplaza la pista final).
**Arreglo:** en «Ver juntas» una guitarra cortaba las notas de la otra cuando usaban la misma cuerda.
**Respaldo:** el archivo original se copia en Descargas/ReproductorJAT/Tablaturas («Pistas …») y cada pista final también se guarda ahí. Lo oculto y silenciado se recuerda dentro de la app.
**Prueba dura (computadora, código real):** canción inventada de 12 pistas y 200 s: melodía completa y 0 posiciones imposibles en 4 combinaciones × 3 niveles; el solo entra donde calla la voz; guardar y leer igual; mezcla sin distorsión, silenciar y volver a sonar al instante. Prueba del arreglo anterior: TODO BIEN.
**Falta probar:** la pantalla en el celular y la canción real de Jorge.
**Checklist:** 1) MEJORAS ✔ 2) motor ✔ 3) pruebas ✔ 4) pantalla ✔ 5) bitácora ✔ 6) GitHub ✔ 7) compilar 8) que Jorge pruebe

## 22 dic 2026 — 🔎 Buscar música en MuseScore
**Pedido de Jorge:** llegar desde la app a una página de MuseScore y bajar el MusicXML; en Chrome funciona, en la app de MuseScore no.
**Cómo funciona:** botón en la pantalla principal (nombre o enlace), o «Compartir → Tablaturas JAT» desde MuseScore. Se fuerza Chrome. Al volver, «¿Ya bajaste la música?» abre Descargas para elegir el archivo.
**Por qué no baja sola:** la descarga la autoriza MuseScore con la cuenta de Jorge (y PRO en muchas partituras); Android no deja que la app lea sola los archivos que bajó Chrome.
**Checklist:** 1) MEJORAS ✔ 2) código ✔ 3) bitácora ✔ 4) GitHub ✔ 5) compilar 6) que Jorge pruebe en su celular

## 2 ene 2027 — 🪜 Escalera de práctica, afinador e inicio nuevo (fase 1)
**Problema de Jorge:** la canción avanza y no alcanza a acomodar los dedos; los nombres de acordes no le dicen nada; no hay pausa en cada renglón.
**Cómo funciona:**
- `Practicar.kt`: saca las posturas de las notas que de verdad se tocan (no del nombre del acorde), parte la canción en estrofas de hasta 36 golpes y calcula la escala, el nivel, el dedo ancla y el avance.
- `Oreja.kt`: espera un toque nuevo y compara lo que suena después con lo que sonaba antes, así una cuerda que sigue vibrando no confunde. También afina.
- `Practica.kt`: los cuatro peldaños, al ritmo, lo difícil, ida y vuelta, intercalado y afinador. `Camino.kt`: ruta y progreso. `Relieve.kt`: botones y fondo.
- Inicio con cuatro botones; en la canción quedan abajo ⏮, tocar/pausar y practicar; lo demás en ☰.
**Respaldo (Descargas/ReproductorJAT/Tablaturas):** el avance va dentro del .txt de cada canción; «Mi práctica» guarda los días; «Mi grabación», la última de cada estrofa.
**Supervisor (un segundo agente):** encontró 21 fallos. Corregidos 20: la práctica y el afinador quedaban sordos al volver de una llamada; «al ritmo» calificaba mal a quien tocaba bien; abrir otra vez una partitura borraba el avance; los días se perdían al reinstalar; nombres de notas equivocados en algunas escalas, y otros. Queda: en Android 8 y 9 no hay copia en Descargas (Jorge usa uno más nuevo).
**Segunda revisión del supervisor:** 7 fallos más, todos corregidos (el que impedía entregar: «Al ritmo» quedaba sordo al volver a la app).
**Pruebas duras (computadora, grabaciones reales de guitarra):** 160 de 160 notas sueltas; 0 equivocadas aceptadas de 1.076; al ritmo 10 de 10, también 0,1 s tarde; afinador 98 de 98; 48 escalas; 300 canciones al azar.
**Falta probar:** el micrófono del celular con la guitarra de Jorge. Con una voz fuerte cerca puede marcar rojos falsos.
**Checklist:** 1) MEJORAS ✔ 2) motor ✔ 3) pantallas ✔ 4) supervisor ✔ 5) pruebas ✔ 6) bitácora ✔ 7) GitHub ✔ 8) que Jorge pruebe
