# **Tablaturas JAT**

App Android que arma la **tablatura** (cuerda y traste) a partir de la **guitarra separada**.

1. «Separador de Pistas JAT» separa la guitarra → `Descargas/ReproductorJAT/Guitarras`.
2. Esta app la escucha con **Basic Pitch** (Spotify, Apache 2.0; el mismo modelo `nmp.onnx` del Reproductor JAT, 230 KB, viene dentro de la app, sin internet).
3. Reparte cada nota en una cuerda y un traste buscando que la mano se mueva lo menos posible y que los acordes se puedan tocar.
4. Muestra la tablatura en letra grande, con **▶ Escuchar la guitarra**: el renglón que suena se marca en amarillo y la pantalla lo sigue.

## 🎵 Solo acordes
Para acompañar la canción sin saberse cada nota: la forma de cada acorde, los cambios y tocar con la canción. Si un capo la vuelve más fácil, lo dice.
Si la canción está separada en el Separador de Pistas, busca los acordes en el piano, el bajo y la guitarra.
En «Con la canción» puede sonar la banda sin la guitarra, para que la toques tú.

## 🎓 Aprender paso a paso
No hace falta saber leer nada: explica la tablatura desde cero y enseña la canción en pedazos de cuatro golpes, con el dibujo del brazo, el dedo de cada nota y una voz que dicta. El avance queda guardado en el .txt de la tablatura.

## Practicar
- **▶** en cada renglón: empieza ahí. **🔁**: repite ese pedazo (toca 🔁 en otro renglón para alargarlo); puede subir 5 % la velocidad en cada vuelta.
- **🥁 1-2-3-4**: cuenta de entrada. **A− / A+**: tamaño de letra. **🎨**: un color por cuerda.
- Encima de la tablatura va el **nombre del acorde** (Am, C, G7…); al tocarlo suena y dice «La menor».

## Importar de internet
**📥 Importar tablatura** (o «Compartir → Tablaturas JAT»): Guitar Pro **.gp3 .gp4 .gp5**, **MusicXML** (.musicxml .xml .mxl, p. ej. de MuseScore), **MIDI** y tablatura **copiada en texto**.
Guitar Pro y MusicXML traen el ritmo exacto; el texto, aproximado. Todavía no: .gpx y .gp (Guitar Pro 6–8).

## Respaldo
Cada tablatura se guarda como texto en `Descargas/ReproductorJAT/Tablaturas/Tablatura <clave> - <canción>.txt`.
Queda aunque se desinstale la app; con **📂 Abrir guardada** se vuelve a ver.

## Qué tan exacta es
Es **aproximada**. En una guitarra de prueba con 54 notas conocidas acertó 40 y agregó 16 de más.
Con guitarras separadas de canciones reales puede fallar más (restos de piano o voz, efectos, rasgueos rápidos).
Revísala con el oído.

## Compilar
Cada cambio en `android/` compila solo en **Actions** y publica `TablaturasJAT.apk` en **Releases**.
Si falla, el error queda en la rama `registro-compilacion`.

---
JanOceans · JAT – Jorge Andrés Toledo · Cuenca, Ecuador · diciembre 2026
