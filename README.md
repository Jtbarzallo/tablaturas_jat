# **Tablaturas JAT**

App Android que arma la **tablatura** (cuerda y traste) a partir de la **guitarra separada**.

1. «Separador de Pistas JAT» separa la guitarra → `Descargas/ReproductorJAT/Guitarras`.
2. Esta app la escucha con **Basic Pitch** (Spotify, Apache 2.0; el mismo modelo `nmp.onnx` del Reproductor JAT, 230 KB, viene dentro de la app, sin internet).
3. Reparte cada nota en una cuerda y un traste buscando que la mano se mueva lo menos posible y que los acordes se puedan tocar.
4. Muestra la tablatura en letra grande, con **▶ Escuchar la guitarra**: el renglón que suena se marca en amarillo y la pantalla lo sigue.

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
