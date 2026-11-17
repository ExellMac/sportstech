# Arquitectura y protocolo de validación para el proyecto final de grado

## Flujo de datos

```
CameraX (cámara frontal/trasera)
        |
        v
ImageAnalysis RGBA_8888 -> bitmap rotado según sensor
        |
        v
MediaPipe Pose Landmarker Lite (VIDEO / CPU) -> hasta 33 landmarks
        |
        v
Evaluación visibilidad 0.55 + lado Auto/Izquierdo/Derecho
        |
        v
Ángulo 2D cadera-rodilla-tobillo
        |
        v
Máquina de estados (ARRIBA, ABAJO, ARRIBA)
        |
        v
Conteo / ROM / mínimo de rodilla / duración / consistencia
        |
        v
Reglas orientativas con historial de último participante
        |
        v
SQLite privado en teléfono -> historial -> CSV
```

## Correspondencia con MVP Windows

| Requisito | En PC | En Android |
|---|---|---|
| Cámara | OpenCV webcam | CameraX cámara frontal/trasera |
| Pose | MediaPipe Pose legacy 0.10.21 | MediaPipe Tasks Pose Landmarker Lite 0.10.35 |
| Ángulo de rodilla | 2D | 2D, misma fórmula |
| Conteo | histéresis 155°/110° + EMA 0.45 | misma lógica |
| Consistencia | 100*(1 - desvío estándar / media), 2+ reps | misma fórmula |
| Seguimiento | SQLite escritorio | SQLite privado Android (NO se sincronizan) |
| Validación | conteo manual y referencia angular | mismos campos; error absoluto |
| Informe | CSV | CSV compatible para análisis |
| Recomendación | reglas reproducibles | reglas reproducibles |

**Importante:** el modelo de detección cambió de API/modelo. Es posible que los landmarks y errores de conteo cambien. No asumir equivalencia de precisión entre PC y Android sin estudio.

## Pruebas de aceptación en teléfono REAL

- [ ] La app solicita permiso de cámara y muestra video.
- [ ] Al cambiar a frontal, la imagen y las líneas mantienen alineación razonable (si no, documentar desviación).
- [ ] El cuerpo completo de perfil produce un ángulo aproximado y esqueleto.
- [ ] Si no hay pose, el ángulo aparece como `--` y no genera conteos falsos.
- [ ] 5 sentadillas lentas se comparan con conteo manual (anotar diferencia, NO exigir 0 sin medición).
- [ ] No contabiliza repetición cuando solo se baja y no se vuelve a la posición de pie.
- [ ] Ante una oclusión >1 s no retoma una repetición antigua.
- [ ] Los resultados se guardan y permanecen al reiniciar la app.
- [ ] Las dos sesiones del mismo participante aparecen en su historial.
- [ ] Se exporta CSV legible por Excel/Sheets con las métricas y error.
- [ ] La app funciona en modo avión **después de instalar**.
- [ ] Android muestra la app como segura y no se requieren permisos de almacenamiento adicionales (Storage Access Framework).
- [ ] No se observa sobrecalentamiento ni cierre inesperado en una sesión de prueba de 3–5 minutos.

## Diseño de validación sugerido

1. Solicitar consentimiento y asignar seudónimos (`P01`, `P02`, etc.). No guardar videos por defecto.
2. Realizar varios ensayos por participante: luz natural y tenue; 1.5 y 2.5 m; cámara frontal/trasera; lateral izquierdo/derecho.
3. Registrar cantidad de repeticiones observadas manualmente. Si se mide ángulo, usar un método independiente y comparable; evitar escribir un ángulo estimado a ojo.
4. Exportar CSV y calcular MAE de conteo: `sum(abs(reps - manual_reps))/n` usando solo ensayos con conteo manual válido.
5. Calcular porcentaje de ensayos con error 0, error >0, tasa de fotogramas con pose válida y FPS por dispositivo; describir fallas.
6. Evitar afirmar precisión clínica o capacidad de prevención de lesiones. Esta etapa solo valida un prototipo de visión por computadora.

**Limitaciones:** el ángulo 2D depende de la perspectiva, la cámara y la ropa; la visibilidad no mide exactitud anatómica; «consistencia» mide variación de ROM, no calidad biomecánica ni seguridad. La lógica de recomendaciones es heurística, no ha sido entrenada con ensayos ni validada profesionalmente.

## Posibles mejoras tras validar el MVP

- Calibrar umbrales individuales y adaptar a otros ejercicios.
- Mejorar alineación de esqueleto con ViewPort CameraX y probar resoluciones.
- Añadir un selector de ejercicios y base de datos de protocolos.
- Si la investigación lo requiere, crear backend (FastAPI/PostgreSQL) con autenticación, consentimiento y sincronización voluntaria. La base SQLite del teléfono no sincroniza automáticamente.
- Diseñar comparativa de precisión entre Android y Windows con mismo protocolo, sin asumir equivalencia.
