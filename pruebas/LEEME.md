# Pruebas de la tablatura (en la computadora)

1. `crear_pista.py` arma una guitarra de prueba con notas conocidas (54 notas: escala, arpegios, rasgueos y un riff), con las muestras reales de guitarra de acero del Reproductor JAT.
2. `ref.py` (copia de la referencia del Reproductor) pasa la guitarra por Basic Pitch (`nmp.onnx`).
3. `filtro.py` prueba la extracción de notas para guitarra.
4. `Prueba.kt` compila `Tablatura.kt` (el mismo archivo de la app) y comprueba que da las mismas notas que Python y que la tablatura se guarda y se vuelve a leer igual.

Resultado (6 dic 2026): 40 de 54 notas bien, 16 sobrantes (antes del arreglo: 103 sobrantes). Kotlin = Python (56 notas iguales).
