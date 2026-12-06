# Bitácora — Tablaturas JAT

Cada cambio, de lo más nuevo a lo más antiguo. Antes de cada cambio se revisa esta bitácora y MEJORAS.md.

---

## 6 dic 2026 — v1
**Pedido de Jorge:** una app aparte (repo tablaturas_jat) que cree tablaturas a partir de la pista de guitarra.

**Cómo funciona:** guitarra de Descargas/ReproductorJAT/Guitarras → mono 22 050 Hz → Basic Pitch (nmp.onnx, 2 hilos, prioridad baja) → notas → golpes (notas que empiezan a menos de ~90 ms) → posiciones por programación dinámica (mano que se mueve poco, acordes en 5 trastes, preferir trastes bajos y cuerdas seguidas) → texto.

**Prueba:** guitarra de 54 notas conocidas armada con las muestras FreePats. Basic Pitch tal cual daba 103 notas de más (vuelve a "atacar" las notas que siguen sonando). Arreglos: sin el truco de melodía, unir re-ataques flojos (< 0,8), quitar armónicos. Resultado: 40 de 54 bien, 16 sobrantes. Kotlin y Python dan las mismas 56 notas. La tablatura se guarda y se vuelve a leer igual.

**Checklist:** 1) MEJORAS.md ✔ 2) prueba en Python ✔ 3) Tablatura.kt probado en la computadora ✔ 4) pantalla, lectura de audio y modelo ✔ 5) subir a GitHub ✔ 6) compilar (la 1ª vez falló al bajar una librería de Maven; se relanzó) 7) que Jorge pruebe con una guitarra real

**Respaldo:** cada tablatura en Descargas/ReproductorJAT/Tablaturas (.txt), se abre con «📂 Abrir guardada».
