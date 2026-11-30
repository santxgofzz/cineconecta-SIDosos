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
- Estos chequeos de sintaxis no ejecutan SQL Oracle ni la pipeline contra Mongo.

## Pendiente

- Compilar y ejecutar cada script SQL en Oracle Free aislado.
- Repetir MongoDB explain en el servicio local, guardar JSON y verificar
  equivalencia antes/después.
- Repetir la suite con integraciones existentes cuando se entregue una URI
  aislada y las variables de ejecución necesarias.
- Revisar capturas visuales con las bases conectadas.
