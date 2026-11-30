# Benchmark Oracle del informe de ingresos

El runner usa exclusivamente un Oracle Free local en Docker. La base de
benchmark se crea desde cero en el contenedor efímero, con el esquema
`CINE_BENCH`; no se conecta al Oracle compartido del curso. No publica el
puerto Oracle, no monta volúmenes persistentes y genera contraseñas aleatorias
solo para la ejecución actual.

## Reproducir

Requisitos: Docker Desktop activo, espacio para Oracle Free y PowerShell. Desde
la raíz del repositorio:

```powershell
powershell -NoProfile -ExecutionPolicy Bypass -File database/oracle/benchmark/run-local.ps1
```

El runner espera que Oracle esté saludable, concede en el contenedor local los
privilegios de lectura de catálogo de `DBMS_XPLAN.DISPLAY_CURSOR` (grants
directos de V$ y `SELECT_CATALOG_ROLE`),
prepara los datos y ejecuta la medición inicial y posterior. Si esos privilegios
no están disponibles, SQL*Plus conserva el error en el log y la limitación debe
reportarse; el plan explicativo `EXPLAIN PLAN` también queda en la evidencia.

La preparación crea 8 planes, 200 000 cuentas, 200 000 suscripciones no
superpuestas y exactamente 200 000 pagos, con una restricción UNIQUE por pago y
suscripción. La ventana se interpreta como noviembre inclusivo de Bogotá y se
envía a Oracle TIMESTAMP sin zona como UTC
`[2026-11-01 05:00:00, 2026-12-01 05:00:00)`.

`02_measure_before.sql` ejecuta la consulta del informe sin índices secundarios
candidatos; conserva solo PK y la restricción de unicidad de pagos necesaria
para representar cardinalidad. `03_create_indexes.sql` añade:

- `SUBSCRIPTIONS(startsAt, PLANS_planId)`: primero el predicado por rango de
  inicio; incluye el plan de salida para favorecer filtrado/agrupación.
- `PAYMENTS(paidAt, SUBSCRIPTIONS_subscriptionId, amount)`: primero el rango
  temporal; las columnas restantes permiten cubrir la llave de unión y el monto.

El optimizador decide si usa los índices. El benchmark no fuerza planes. Reúne
estadísticas, muestra el plan estimado y el cursor real con I/O/memoria cuando
los grants locales lo permiten, ejecuta cinco mediciones calientes por fase y
compara los resultados agrupados con `MINUS`. Si encuentra diferencias, falla.

Los scripts `01_prepare_volume.sql`, `02_measure_before.sql`,
`03_create_indexes.sql`, `04_measure_after.sql` y `05_benchmark.sql` pueden
revisarse por separado. Los dos scripts de medición y el de índices tienen una
guarda de base, contenedor y esquema para impedir ejecución fuera de la instancia
local nombrada.

La evidencia reproducida se guarda bajo `docs/evidencias/benchmarks/` con logs
de grants, volumen, cada fase y metadatos. Los resultados históricos PostgreSQL
siguen como referencia complementaria y no sustituyen este benchmark Oracle.
Después de ejecutar ambos motores, genera el SVG comparativo con
`powershell -NoProfile -ExecutionPolicy Bypass -File database/benchmark/render_comparison.ps1`;
la figura lee los JSON más recientes y usa una escala independiente por panel.
