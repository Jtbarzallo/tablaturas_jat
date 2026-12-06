# Bitácora — Tablaturas JAT

Cada cambio, de lo más nuevo a lo más antiguo. Antes de cada cambio se revisa esta bitácora y MEJORAS.md.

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
