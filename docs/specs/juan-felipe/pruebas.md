# Evidencia de pruebas

Fecha de ejecuciones: 2026-11-29.

## Suite completa después de los cambios

Comando: `mvn -B test`

- Resultado: `BUILD SUCCESS`.
- Total: 249 pruebas; 0 fallidas; 0 errores; 20 omitidas.
- Las 20 omitidas son opt-in: ocho integraciones Mongo (catálogo y Mi lista),
  siete pruebas Oracle de facturación, una de ingresos Oracle, una de catálogo
  Oracle y tres poliglotas Oracle+Mongo. Las tres poliglotas (agregación real,
  render Thymeleaf y comparación exacta de CSV) quedaron omitidas en esta
  ejecución porque el entorno no apunta a Atlas/shared.

Fuera de la suite completa se ejecutaron, ya con `develop` integrado, dos casos
Oracle opt-in de solo lectura: informe de ingresos y catálogo del esquema. Ambos
pasaron (1/1 cada uno). Sus resultados actuales están en
[`revalidacion-post-develop-20261129.md`](../../evidencias/informes/revalidacion-post-develop-20261129.md)
y [`catalogo-post-develop-20261129.md`](../../evidencias/oracle/catalogo-post-develop-20261129.md).

La revalidación posterior a `origin/develop` está en
[`revalidacion-post-develop-20261129.md`](../../evidencias/informes/revalidacion-post-develop-20261129.md).
`npm.cmd run build` terminó con 2.196 módulos. No se repitió la integración
poliglota Atlas ni los benchmarks; no se usó Mongo local como sustituto de Atlas.

## Pruebas añadidas de informes

Comando:

```powershell
mvn -B "-Dtest=PlanRevenueReportServiceTest,PlanRevenueReportRepositoryContractTest,ConsumptionReportServiceTest,MongoConsumptionReportRepositoryTest,AdministrativeReportsControllerTest" test
```

Resultado observado: 14 pruebas, 0 fallidas, 0 errores, 0 omitidas.

Cobertura comprobada con mocks/unit tests:

- Ingresos: límites inclusivos Bogotá a UTC, totales, top plans, sin actividad,
  planes con cero, inválidos y contrato SQL anti-fanout/EXISTS.
- Consumo: segundos/minutos, plan histórico, tipos, perfiles distintos por
  grupo/plan/global, perfil repetido entre planes, suscripción huérfana,
  rango y límite de lote Oracle en 900+1 IDs.
- Repositorio Mongo: forma de pipeline y conversión de filas simuladas.
- Controlador: rutas bajo admin, anónimo/no-admin/admin, descarga CSV, fechas
  inválidas y fallos de conexión con mensajes sin detalle interno.

Los tests MVC y de repositorio usan Mockito; no son integración real. Las pruebas
opt-in se ejecutaron contra las fuentes reales; el inventario Oracle se consultó
por separado. Se detallan a continuación.

## Integraciones reales de informes ejecutadas antes de integrar develop

- **Ingresos Oracle:** `PlanRevenueReportOracleIntegrationTest`, período
  2026-11-01–2026-11-30; 1 prueba, 0 fallos, 0 errores, 0 omitidas. Consultó el
  Oracle real; verificó planes únicos, filas válidas e igualdad entre las
  sumas de filas y los indicadores. Solo lectura.
- **Consumo Oracle + MongoDB Atlas:**
  `ConsumptionReportPolyglotIntegrationTest`, período 2026-11-01–2026-11-30;
  2 de 3 pruebas optativas ejecutadas, 0 fallos, 0 errores, 0 omitidas. Una
  ejecutó agregación y
  resolución de datos reales (10 grupos, 54 sesiones, 19.525 segundos, 6
  perfiles únicos globales y 2 `subscriptionId` sin plan resoluble); la otra
  renderizó ambas vistas Thymeleaf, ingresos y consumo, desde los mismos
  servicios Oracle/Atlas usados por los informes. Las referencias pendientes
  aparecen como “Sin plan histórico”; no se ocultaron ni descartaron. No
  insertó documentos ni creó índices.
- El caso nuevo `exportsFilteredRealReportRowsAndTotalsAsCsv` compara cada CSV
  UTF-8 servido con las mismas filas y totales de las páginas del informe, y
  valida filtros, nombre, MIME y `Cache-Control`. Compila, pero no se ejecutó
  contra Atlas/Oracle: el `.env` activo no apunta a Atlas ni establece `shared`.
- Ambas pruebas se activan explícitamente con sus variables `RUN_REPORT_*_IT`.
  La integración poliglota tiene
  `cineconecta.mongo.ensure-indexes=false` para evitar cualquier modificación
  de índices compartidos. El resumen sin identificadores ni credenciales está
  en [integracion-real-20261129.md](../../evidencias/informes/integracion-real-20261129.md).
- **Catálogo Oracle:** `RelationalObjectCatalogOracleIntegrationTest`; 1 prueba,
  0 fallos, 0 errores, 0 omitidas al activarla. Lee columnas, constraints,
  índices, secuencias, sinónimos, roles y privilegios de las vistas de
  diccionario. `USER_CONSTRAINTS` tarda más de 5 s en este entorno, por lo que
  la ejecución optativa eleva el timeout a 30–60 s. No usa `NEXTVAL` ni modifica
  el esquema. Resultado en
  [catalogo-esquema-20261129.md](../../evidencias/oracle/catalogo-esquema-20261129.md).

La consulta repetida después de integrar `develop` volvió a detectar la
desalineación del esquema descrita en la evidencia post-develop. Durante el
desarrollo del lector hubo tres intentos fallidos, todos sin
efectos en Oracle: `ORA-18730` por el timeout de 5 s; `ORA-00942` al consultar
`USER_ROLES`, vista que no existe en este Oracle; y `ORA-00904` al asumir que
ambas vistas de privilegios de columnas exponían `OWNER`. Se elevó el timeout,
se cambió la consulta de roles a `USER_ROLE_PRIVS` y se separaron las vistas de
privilegios. El test final pasó después de esas correcciones.

## Validación de scripts

- Parser PowerShell: los runners Oracle/Mongo validan sintaxis; el runner Mongo
  ejecutó la medición y el fixture nuevo de fechas.
- `node --check`: script JavaScript de bordes horarios válido sintácticamente.
- `docker compose --profile benchmarks config --quiet`: configuración YAML
  válida.
- Ambos runners también se ejecutaron contra contenedores locales aislados; ver
  los resultados reproducibles más abajo.

## Benchmarks ejecutados en motores locales

- **Oracle Free 23.26.3:** 200.000 cuentas, 200.000 suscripciones y 200.000
  pagos; cero pagos faltantes/duplicados y cero períodos superpuestos. Cinco
  ejecuciones calientes dieron medianas de 70 ms antes y 60 ms después
  (-14,29%). Ambos `MINUS` devolvieron cero diferencias. El plan estimado
  cambió de full scans de `PAYMENTS`/`SUBSCRIPTIONS` a range scans por los
  índices candidatos. `DBMS_XPLAN.DISPLAY_CURSOR` reportó que faltaba acceso a
  una vista V$ incluso con grants locales; el runner conserva esa limitación y
  no presenta un plan estimado como si fuera el cursor real.
- **MongoDB 8.0.38:** dos corridas con 500.000 sesiones en
  `cineconecta_benchmark`. Primera: explain 321→62 ms, mediana caliente
  434→127 ms. Segunda: 158→40 ms, mediana 246→82 ms. Ambas redujeron
  documentos examinados 500.000→10.290 (97,94%), cambiaron `COLLSCAN` a
  `IXSCAN` y conservaron resultados equivalentes. La segunda también ejecutó
  la fixture de fecha en contenedor desechable: 3 sesiones/210 s/2 perfiles,
  comprobando el límite inferior inclusivo, el superior exclusivo, 1 ms antes
  de cada borde y un final que cruza el día local. No se escribió en Atlas.
- [Planes, logs, límites y gráfica SVG](../../evidencias/benchmarks/README.md).

## Revisión visual adaptable

Las vistas de ingresos y consumo se renderizaron con los servicios conectados a
Oracle/Atlas y se capturaron a 1440 px. La vista poliglota también se revisó a
390 px: Playwright midió `documentElement.clientWidth=390` y
`scrollWidth=390`. La tabla mantiene un contenedor de 370 px con 672 px de
contenido desplazable, sin ensanchar la página. Ver
`output/playwright/consumo-por-plan-real-mobile.png`. Es una previsualización
estática de una vista renderizada por Spring, no una prueba E2E de login o
interacción persistente.

## Pendiente

- Reconciliar las 2 referencias de sesión sin suscripción histórica con
  Fajardo (Playback) y Santiago (Oracle/facturación).
- La semilla sintética integrada alinea Oracle y Mongo en suscripciones 8/9/10;
  las dos referencias históricas del Atlas compartido siguen sin consulta actual.
- Actualizar el `.env` local a Atlas/shared y ejecutar los tres casos poliglotas,
  incluida la comparación de CSV, con índices automáticos desactivados.
- Verificar filtros, indicadores, gráficas y descargas desde una sesión admin
  real. Las capturas actuales son renders estáticos con principal de prueba.
