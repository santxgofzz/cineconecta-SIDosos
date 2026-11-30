# Evidencia de pruebas

Fecha de ejecuciones: 2026-11-29.

## Suite completa después de los cambios

Comando: `mvn -B test`

- Resultado: `BUILD SUCCESS`.
- Total: 209 pruebas; 0 fallidas; 0 errores; 9 omitidas.
- Las 9 omitidas son integraciones preexistentes: 6 requieren
  `CINE_CATALOG_TEST_URI` y 3 requieren `RUN_ORACLE_IT=true`.
- Ninguna de las 209 pruebas conectó el informe a Oracle/MongoDB reales.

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

Los tests MVC y de repositorio usan Mockito; no son integración real. Tampoco se
ejecutaron pruebas contra instancias Oracle/Mongo locales ni pruebas nuevas con
credenciales/URI reales. Sus runners están separados en documentación de
benchmarks.

## Validación de scripts

- Parser PowerShell: 3 runners validan sintaxis.
- `node --check`: scripts JavaScript de benchmark válidos sintácticamente.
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
- **MongoDB 8.0.38:** 500.000 sesiones en `cineconecta_benchmark`. Explain
  `executionTimeMillis`: 321→62 ms; mediana de cinco ejecuciones calientes:
  434→127 ms; documentos examinados: 500.000→10.290 (reducción 97,94%); llaves:
  0→10.290. `COLLSCAN` pasó a `IXSCAN` y grupos/sesiones/segundos fueron
  equivalentes. Estos son resultados locales sintéticos, no Atlas.
- [Planes, logs, límites y gráfica SVG](../../evidencias/benchmarks/README.md).

## Arranque de la aplicación contra Oracle

Se ejecutó `mvn spring-boot:run` con `SPRING_PROFILES_ACTIVE=shared` y
`cineconecta.mongo.ensure-indexes=false`. Hikari conectó al Oracle configurado
y Hibernate completó `ddl-auto: validate` sin cambios DDL. La variable local
`MONGO_URI` apuntó a `localhost:27017`; el driver no conectó y por eso no se
ejecutaron los informes completos ni una integración Oracle/Mongo. No se
modificaron índices compartidos; el servidor local se detuvo al terminar.

## Pendiente

- Repetir la suite con integraciones existentes cuando se entregue una URI
  aislada y las variables de ejecución necesarias.
- Ejecutar el informe de consumo con Oracle/Mongo conectados a fuentes reales y
  revisar una captura visual del informe administrativo.
- Consultar el catálogo `USER_*` en el Oracle del curso cuando haya acceso
  autorizado; el benchmark local no valida el diccionario desplegado.
