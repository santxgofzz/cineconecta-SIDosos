# Evidencias reproducibles de benchmarks

Las ejecuciones se realizaron en servicios Docker locales efímeros; no usaron
Oracle compartido ni MongoDB Atlas. Cada runner conserva su log, plan y
mediciones. Los tiempos corresponden a este equipo y volumen, y no se extrapolan
a producción.

## Oracle

| Medida | Antes | Con índices | Cambio |
|---|---:|---:|---:|
| Mediana SQL*Plus (5 ejecuciones calientes) | 70 ms | 60 ms | -14,29% |
| Volumen | 200.000 suscripciones y 200.000 pagos | igual | — |
| Diferencias del resultado agrupado (`MINUS`) | — | 0 en ambas direcciones | equivalente |

El plan estimado inicial muestra full scans de `PAYMENTS` y `SUBSCRIPTIONS`.
Después aparecen `IX_BENCH_PAY_PAID_SUB_AMT` e
`IX_BENCH_SUBS_START_PLAN` como range scans; el join conserva operaciones hash
y la verificación de pago usa la restricción única. La mejora temporal fue
modesta y los cinco tiempos variaron, por lo que el resultado solo respalda la
reducción de lecturas candidatas en este conjunto sintético.

`DBMS_XPLAN.DISPLAY_CURSOR` no pudo mostrar el cursor real: Oracle Free informó
falta de privilegio `SELECT` sobre una vista V$ aun con los grants de benchmark.
El JSON conserva este error como limitación y los planes estimados de
`DBMS_XPLAN.DISPLAY`; no se presenta el error como un plan real.

Evidencias completas:

- `oracle-results-20261129-193602.json`
- `oracle-benchmark-20261129-193602.log`
- `oracle-volume-20261129-193602.log`
- `oracle-start-20261129-193602.log`

## MongoDB

| Medida | Antes (`COLLSCAN`) | Con índice (`IXSCAN`) | Cambio |
|---|---:|---:|---:|
| `executionTimeMillis` de explain | 321 ms | 62 ms | -80,69% |
| Mediana de 5 ejecuciones calientes | 434 ms | 127 ms | -70,74% |
| Documentos examinados | 500.000 | 10.290 | -97,94% |
| Llaves examinadas | 0 | 10.290 | índice consultado |

La pipeline devolvió 10.290 grupos en ambas fases; sesiones y segundos
agregados coinciden exactamente (19.144.935 segundos). Se usó
`ix_benchmark_period_subscription_type` con prefijo `startedAt` y luego
`subscriptionId`/`contentTypeSnapshot`. El volumen fue de 500.000 sesiones en
`mongo:8.0` (servidor 8.0.38), en la base aislada `cineconecta_benchmark`.

Evidencias completas:

- `mongodb-plans-20261129-191854.json` (planes explain JSON, muestras y
  comparación de equivalencia)
- `mongodb-20261129-191854.log`
- `mongodb-prepare-20261129-191854.log`
- `mongodb-start-20261129-191854.log`

## Gráfica comparativa

[Abrir SVG antes/después](comparacion-oracle-mongodb-20261129-194932.svg). La
figura se genera desde los JSON, con escala independiente para cada panel.

## Referencia histórica y límites

PostgreSQL se conserva únicamente como referencia histórica y no sustituye el
benchmark Oracle, motor relacional de la aplicación. Las cifras Mongo del
25 de noviembre tampoco sustituyen esta repetición. La integración de los
informes contra instancias reales del curso sigue pendiente; el arranque de
Spring validó Oracle en modo solo lectura, mientras que el `.env` local apuntó
MongoDB a `localhost:27017`, donde no había servidor.

Los runners no guardan contraseñas: Oracle recibe claves aleatorias efímeras
por proceso y los contenedores no conservan volúmenes de datos.
