# Benchmark MongoDB del informe de consumo

Este benchmark usa el servicio local aislado `mongodb-benchmark` definido con
el perfil Docker Compose `benchmarks`. El servicio no publica puertos ni monta
volúmenes persistentes. Los scripts conectan solo a
`cineconecta_benchmark.benchmark_viewing_sessions`; la semilla reemplaza esa
colección únicamente dentro del contenedor desechable. Un tercer script crea y
retira una colección efímera con sesiones sintéticas para verificar los
límites de fecha reales de MongoDB.

## Reproducir

Con Docker Desktop activo, ejecuta desde la raíz:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File database/mongodb/benchmark/run-local.ps1
```

El runner crea el contenedor local, espera la condición saludable, carga 500 000
sesiones sintéticas, ejecuta explain y cinco lecturas calientes antes y después,
valida la equivalencia exacta de grupos/sesiones/segundos/perfiles, verifica
los bordes horarios y retira el contenedor. Los logs y un JSON con planes,
etapas, mediciones y resultado de los bordes se escriben en
`docs/evidencias/benchmarks/`.

El rango del script representa noviembre inclusivo en `America/Bogota`, como
instantes BSON UTC `[2026-11-01T05:00:00Z, 2026-12-01T05:00:00Z)`. El pipeline
es el de `MongoConsumptionReportRepository`: filtra por `startedAt`, agrupa
por `subscriptionId` y `contentTypeSnapshot`, suma `watchedSeconds` y aplica
`$addToSet` a `profileId`.

La comparación elimina un índice candidato preexistente solo en la colección
aislada, mide con el índice automático `_id_`, y luego crea
`{startedAt: 1, subscriptionId: 1, contentTypeSnapshot: 1}`. El campo inicial
acota el periodo; las siguientes claves siguen la llave de agrupación. El plan
puede requerir FETCH porque el pipeline también suma segundos y deduplica
perfiles, campos que el índice no cubre.

La verificación de borde usa la ventana local del 1 de noviembre
`[2026-11-01T05:00:00Z, 2026-11-02T05:00:00Z)`: incluye un inicio exactamente
en el límite inferior y uno 1 ms antes del límite superior; excluye el inicio
1 ms anterior al inferior y el que coincide con el superior. Dos sesiones
terminan después de un límite para confirmar que el período se asigna por
`startedAt`, sin prorratear `watchedSeconds`; los perfiles repetidos se deduplican.

El script imprime el explain completo en JSON extendido para las dos fases,
además de `executionTimeMillis`, documentos y claves examinados, salida,
etapas y mediana. Si MongoDB selecciona un plan distinto del esperado o la
equivalencia falla, se conserva el log de esa ejecución; no se afirma una mejora
por adelantado.

Los valores históricos publicados en
`database/benchmark/measurements-local.md` son evidencia del 25 de noviembre
de 2026, no una reproducción de este runner.
