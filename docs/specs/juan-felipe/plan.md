# Plan SDD y estado real

| Etapa | Requisito | Criterio verificable | Estado |
|---|---|---|---|
| 0. Auditoría | Enunciado, rúbrica, Git, modelos, scripts, pruebas e informes | Matriz inicial, historia y propietarios | Completa; commit documental `e3aa8f8` |
| 1. Ingresos | Pagos, anti-fanout, COP, rango UTC, CSV | Consulta/servicio/indicadores y tests | Implementada; integración de solo lectura ejecutada en Oracle real |
| 2. Consumo | Suscripción/plan histórico, tipo, segundos/minutos, perfiles | Agregación y batches <1000; tests deterministas | Integración Oracle+Atlas ejecutada; 2 referencias a suscripción sin plan pendientes de reconciliar |
| 3. Presentación | Gráficas y KPIs accesibles | Barras horizontales, filtros, estados y CSV | Implementada; capturas de las vistas reales en `output/playwright/` |
| 4. Seguridad/pruebas | Admin, entradas y fallos | MockMvc, autorización, CSV, errores genéricos | 14 tests de informes; suite 214/0/0/14; comparación CSV real optativa pendiente del entorno Atlas/shared |
| 5. Benchmark Oracle | Consulta usada por informe antes/después | Runner local, 200k, 5 tiempos, planes, equivalencia | Ejecutado; mediana 70→60 ms (-14,29%), EXPLAIN PLAN guardado, cursor real no disponible por permisos V$ |
| 6. Benchmark MongoDB | Pipeline de consumo antes/después | Runner local, 500k, explain JSON, métricas, equivalencia y bordes horarios | Dos corridas ejecutadas; explain 321→62 y 158→40 ms; docs -97,94%; equivalencia y fixture de fechas correctas |
| 7. Modelo/catálogo | DDL real y objetos relacionales | Modelo detallado + catálogo SQL de solo lectura | Snapshot Oracle ejecutado; checks de negocio, índices funcionales y secuencias locales ausentes frente a DDL |
| 8. Cierre | Evidencias, rúbrica, documentación y calidad | Tests, diff check, revisión de archivos y dependencias | Parcial; faltan reconciliación de dos suscripciones y confirmación del seed/DDL Oracle |

## Restricciones SDD vigentes

- Trabajar en informes, documentación de Juan Felipe y scripts aislados de benchmark.
- No cambiar frontend React, Playback ni facturación de Santiago fuera de un
  contrato coordinado.
- No hacer benchmark sobre Atlas/Oracle compartidos ni almacenar credenciales.
- Separar tests con mocks, pruebas automatizadas reales e históricos.
- Mantener fuera de staging las modificaciones locales preexistentes en el
  esquema Oracle y el lockfile de React.

## Próximos pasos externos

1. Fajardo confirma los `subscriptionId` hallados en las sesiones y Santiago
   revisa si existen con su plan histórico en Oracle.
2. Santiago confirma checks/índices ausentes y cómo resuelve el usuario de
   aplicación las secuencias visibles fuera de su esquema.
3. Revisar los JSON/logs Oracle y Mongo y la figura comparativa generada.
4. Coordinar con Santiago el significado UTC de las fechas de su seed.
