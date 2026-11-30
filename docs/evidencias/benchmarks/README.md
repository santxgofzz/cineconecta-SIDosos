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

| Corrida | Explain (`COLLSCAN`→`IXSCAN`) | Mediana caliente (5 lecturas) | Docs examinados | Equivalencia |
|---|---:|---:|---:|---|
| 2026-11-29 19:18 | 321→62 ms (-80,69%) | 434→127 ms (-70,74%) | 500.000→10.290 (-97,94%) | 10.290 grupos; sesiones y segundos equivalentes |
| 2026-11-29 21:05 | 158→40 ms (-74,68%) | 246→82 ms (-66,67%) | 500.000→10.290 (-97,94%) | 10.290 grupos; sesiones y segundos equivalentes |

Los dos ensayos usaron el mismo volumen sintético y la misma definición de
consulta, pero sus tiempos variaron; se conservan ambos para no ocultar esa
variación. La corrida de 19:18 devolvió 19.144.935 segundos agregados. Se usó
`ix_benchmark_period_subscription_type` con prefijo `startedAt` y luego
`subscriptionId`/`contentTypeSnapshot`. El volumen fue de 500.000 sesiones en
`mongo:8.0` (servidor 8.0.38), en la base aislada `cineconecta_benchmark`.

La corrida de 21:05 también ejecutó `03_verify_report_date_boundaries.js` en
una colección efímera separada. El intervalo del 1 de noviembre local, de
`05:00:00.000Z` inclusivo a `05:00:00.000Z` del día siguiente exclusivo,
devolvió 3 sesiones, 210 segundos y 2 perfiles. Se comprobó el inicio justo en
ambos bordes, 1 ms antes del inicio y una sesión cuya finalización cruza el
límite superior. La colección de prueba se borró dentro del contenedor efímero.

Evidencias completas:

- `mongodb-plans-20261129-191854.json` (planes explain JSON, muestras y
  comparación de equivalencia)
- `mongodb-20261129-191854.log`
- `mongodb-prepare-20261129-191854.log`
- `mongodb-start-20261129-191854.log`
- `mongodb-plans-20261129-210545.json` (segunda corrida, explain, mediciones y
  fixture de límites horarios)
- `mongodb-20261129-210545.log`
- `mongodb-boundary-20261129-210545.log`
- `mongodb-prepare-20261129-210545.log`
- `mongodb-start-20261129-210545.log`

## Gráfica comparativa

[Abrir SVG antes/después](comparacion-oracle-mongodb-20261129-210703.svg). La
figura se genera desde los JSON, con escala independiente para cada panel.

## Referencia histórica y límites

PostgreSQL se conserva únicamente como referencia histórica y no sustituye el
benchmark Oracle, motor relacional de la aplicación. Las cifras Mongo del
25 de noviembre tampoco sustituyen estas corridas. Las integraciones reales de
los informes contra Oracle/Atlas fueron pruebas separadas de solo lectura; no
son benchmarks de esos servicios compartidos.

Los runners no guardan contraseñas: Oracle recibe claves aleatorias efímeras
por proceso y los contenedores no conservan volúmenes de datos.
