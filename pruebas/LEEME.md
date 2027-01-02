# Pruebas de la tablatura (en la computadora)

1. `crear_pista.py` arma una guitarra de prueba con notas conocidas (54 notas: escala, arpegios, rasgueos y un riff), con las muestras reales de guitarra de acero del Reproductor JAT.
2. `ref.py` (copia de la referencia del Reproductor) pasa la guitarra por Basic Pitch (`nmp.onnx`).
3. `filtro.py` prueba la extracción de notas para guitarra.
4. `Prueba.kt` compila `Tablatura.kt` (el mismo archivo de la app) y comprueba que da las mismas notas que Python y que la tablatura se guarda y se vuelve a leer igual.

Resultado (6 dic 2026): 40 de 54 notas bien, 16 sobrantes (antes del arreglo: 103 sobrantes). Kotlin = Python (56 notas iguales).

## Importar y acordes (20 dic 2026) — carpeta `importar/`
1. `ref_gp.py` lee con PyGuitarPro los 39 archivos de prueba de su repositorio (`tests/*.gp3|gp4|gp5`) → `ref_gp.json`.
2. `PruebaGP.kt` los lee con `Importar.kt` (el mismo de la app) → `kt_gp.json`; `comparar.py` compara nota por nota: **38 de 38 pistas iguales**.
3. `gen.py` arma un MIDI (con cambio de tempo) y un MusicXML con tablatura; `PruebaOtros.kt` los lee: **200/200** y **200/200**.
4. `PruebaTxt.kt`: tablatura en texto, 15 acordes (**15/15**), arpegios y guardar/volver a leer una importada.
Compilar: `kotlinc Tablatura.kt Acordes.kt Importar.kt -d lib.jar` y luego cada prueba con `-cp lib.jar`.

## Arreglo para guitarra (21 dic 2026) — `arreglo/PruebaArreglo.kt`
`kotlinc Tablatura.kt Acordes.kt Importar.kt Arreglo.kt PruebaArreglo.kt -include-runtime -d p.jar` y `java -cp p.jar PruebaArregloKt partitura.xml`. Comprueba repeticiones, que la melodía quede completa, que la mano alcance y que se guarde y lea igual. Debe terminar en **TODO BIEN**.

## Mesa de pistas (22 dic 2026) — `mesa/PruebaMesa.kt`
`kotlinc Tablatura.kt Acordes.kt Importar.kt Arreglo.kt Mesa.kt PruebaMesa.kt -include-runtime -d p.jar` y `java -cp p.jar PruebaMesaKt android/app/src/main/assets`. Debe terminar en **TODO BIEN**.

## Punteo y rasgueo (25 dic 2026) — `toque/PruebaToque.kt`
`kotlinc Tablatura.kt Toque.kt Ritmo.kt PruebaToque.kt PruebaRitmo.kt -include-runtime -d p.jar` y `java -cp p.jar PruebaToqueKt android/app/src/main/assets [carpeta]` (con carpeta, guarda ejemplos .wav). Debe terminar en **TODO BIEN**. La prueba de la mesa ahora también necesita `Toque.kt` y `Ritmo.kt`.

## Práctica y oído (2 ene 2027) — `practica/`
`kotlinc Practicar.kt Tablatura.kt Acordes.kt Leccion.kt Acompanar.kt Letra.kt Arreglo.kt PruebaPracticar.kt -include-runtime -d q.jar` y `java -cp q.jar PruebaPracticarKt`. `kotlinc Oreja.kt PruebaOreja.kt -include-runtime -d o.jar` y `java -cp o.jar PruebaOrejaKt android/app/src/main/assets`. Los dos terminan en **TODO BIEN**. La rama `ensayo` compila y prueba en Android simulado sin publicar.
