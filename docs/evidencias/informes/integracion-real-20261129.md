# Integración real de informes — 2026-11-29

Se ejecutaron las pruebas optativas de informes con `SPRING_PROFILES_ACTIVE=shared`.
La conexión Oracle y la URI Mongo se suministraron únicamente mediante variables
de entorno del proceso. No se guardaron credenciales en el repositorio ni en
esta evidencia. En la prueba poliglota se desactivó `cineconecta.mongo.ensure-indexes`.

## Ingresos por plan

`PlanRevenueReportOracleIntegrationTest` ejecutó el SQL del informe contra el
Oracle del curso para el período 2026-11-01 a 2026-11-30. Resultado: 1 prueba,
0 fallos, 0 errores, 0 omitidas. El informe devolvió 3 planes, COP 69.900 en
ingresos y 1 adquisición. La consulta devolvió planes sin duplicar y el test
verificó nombres, importes/cantidades no negativos y que ingresos y
suscripciones totales coinciden con la suma de sus filas. Una consulta
adicional encontró 0 pagos huérfanos y 0 suscripciones con más de un pago en el
período. Fue una prueba de lectura; no ejecutó DDL ni cambios de datos.

## Consumo poliglota

`ConsumptionReportPolyglotIntegrationTest` ejecutó la agregación de MongoDB
Atlas y la resolución histórica por `subscriptionId` en Oracle para el mismo
período. Resultado: 2 pruebas, 0 fallos, 0 errores, 0 omitidas: agregación real
y renderizado de las dos vistas Thymeleaf con servicios conectados a las
fuentes compartidas. La salida fue:

| Métrica | Resultado |
|---|---:|
| Grupos del informe | 10 |
| Sesiones | 54 |
| Segundos visualizados | 19.525 |
| Perfiles únicos globales | 6 |
| Suscripciones sin plan resoluble | 2 |

Las filas y los totales de sesiones/segundos coincidieron. Las dos referencias
sin resolución no se descartaron: el informe las mantiene bajo “Sin plan
histórico” y las cuenta. Este hallazgo requiere reconciliar los `subscriptionId`
de las sesiones con `SUBSCRIPTIONS` en Oracle. Fajardo debe confirmar las
referencias persistidas por Playback y Santiago verificar el histórico Oracle.
La prueba no creó índices, documentos ni otros datos. Las capturas revisadas
del informe de ingresos y consumo se conservan en `output/playwright/`.
El test asignó un principal administrador sintético a las solicitudes MockMvc
para renderizar las vistas Thymeleaf con los servicios conectados a los motores
reales. Playwright abrió los HTML renderizados con CSS inline y JavaScript
retirado para obtener una captura estática; estas imágenes prueban la
presentación y los valores de ese período, no una sesión interactiva persistente.

## Alcance y reproducción

Estas integraciones son de solo lectura sobre el período indicado, no son
benchmarks ni fixtures controlados, y no permiten afirmar que el contenido de
las fuentes sea íntegro por sí mismo. Los resultados pueden cambiar si los
datos compartidos cambian.

En una revisión posterior del mismo día se añadió un tercer caso optativo a
`ConsumptionReportPolyglotIntegrationTest`: compara los CSV de ingresos y consumo
con los mismos objetos de informe devueltos por sus páginas, incluidos filtros,
filas y totales. Compila y se omite en la suite predeterminada. No se ejecutó
contra motores reales durante esa revisión porque el .env activo apunta a Mongo
local y no establece `shared`; las dos pruebas poliglotas descritas arriba
siguen siendo la evidencia de integración real disponible y el CSV real queda pendiente.

Con variables de conexión exportadas solo al proceso:

```powershell
$env:SPRING_PROFILES_ACTIVE = 'shared'
$env:RUN_REPORT_ORACLE_IT = 'true'
mvn -B -Dtest=PlanRevenueReportOracleIntegrationTest test

$env:RUN_REPORT_POLYGLOT_IT = 'true'
mvn -B -Dtest=ConsumptionReportPolyglotIntegrationTest test
```

Para la prueba poliglota también se debe suministrar una URI válida de MongoDB
en `MONGO_URI` y desactivar la creación automática de índices. No pegar
credenciales en los logs ni subir `.env`.
