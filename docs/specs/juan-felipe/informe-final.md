# Informe de finalización — responsabilidades de Juan Felipe Zuñiga

**Estado:** implementación de informes y documentación disponible; Quality Gate
**abierto** por benchmarks Oracle/Mongo y verificación contra motores reales.

## Resumen

Se corrigieron los filtros temporales a días civiles de Bogotá convertidos a
UTC, la separación de métricas Oracle para evitar fanout, el conteo de
suscripciones que requieren pago, la agregación Mongo de consumo por
suscripción/tipo, la resolución del plan histórico en lotes, los minutos y los
conteos únicos globales. Se añadieron vistas Thymeleaf con barras horizontales,
KPIs, estados, tablas y CSV, además de pruebas automatizadas, modelo/catálogo y
runners reproducibles de benchmark aislado.

## Pruebas ejecutadas

- `mvn -B test`: BUILD SUCCESS, 209 pruebas, 0 fallos, 0 errores, 9 omitidas.
- 14 pruebas nuevas de informes: servicio, contrato SQL, agregación Mongo
  simulada, controlador/autorización, filtros y CSV; 0 fallos.
- 9 omitidas: 6 integraciones Mongo y 3 Oracle preexistentes que necesitan
  variables/instancias de pruebas.
- Parser PowerShell, `node --check` y validación de configuración Compose:
  exitosos.
- Tests MVC/repositorio usan mocks; no se contó ninguno como integración real.

## Resultados de bases y benchmarks

No se ejecutaron nuevas consultas contra Oracle/Mongo reales. El engine Docker
local estaba apagado y no estaban disponibles SQL*Plus ni mongosh en PATH. Los
runners ya están preparados en `database/oracle/benchmark/` y
`database/mongodb/benchmark/`; los archivos de `measurements-local.md` siguen
marcados como históricos y PostgreSQL sigue como referencia complementaria.
No hay comparación antes/después de esta rama ni gráfica generada.

Las instrucciones para una ejecución local están en los README de cada
benchmark. Después de ambas ejecuciones, se genera la gráfica derivada de los
JSON con `database/benchmark/render_comparison.ps1`.

## Resultados matemáticos del fixture

`datos-sinteticos-esperados.md` muestra 10 sesiones, 18 550 s
(309,17 min), 3 perfiles globales y plan Básico como mayor consumo. También
registra que el seed Oracle actual marca algunos tiempos a 00:00 sin conversión
desde Bogotá; con el contrato UTC, noviembre produce COP 69 900 y 1 adquisición
en los IDs sintéticos disponibles, mientras el comentario del seed espera
COP 99 800 y 2. El cambio debe coordinarse con Santiago.

## Archivos principales

- Informes: servicios, repositorios, DTOs, controladores, templates y
  CSS/JS namespaced dentro de las rutas administrativas.
- Tests: `src/test/java/co/edu/icesi/cineconecta/report/`.
- Modelo/catálogo: `docs/modelos/modelo-relacional-implementado.md`,
  `docs/modelos/catalogo-relacional.md`,
  `database/oracle/09_catalogo_objetos.sql`.
- Benchmarks: `compose.yaml`, scripts `database/oracle/benchmark/`,
  `database/mongodb/benchmark/`, y renderer SVG.
- Trazabilidad y sustentación: documentos hermanos en
  `docs/specs/juan-felipe/`, README y reflexión de IA.

## Dependencias y riesgos pendientes

1. Iniciar Docker Desktop con aprobación local para ejecutar los dos
   contenedores. Debe generarse y revisarse la evidencia JSON/log real.
2. Ejecutar el catálogo SQL de solo lectura en Oracle autorizado y comprobar el
   DDL del esquema desplegado.
3. Santiago debe confirmar si los timestamps en el seed significan UTC o
   medianoche de Bogotá y alinear los inserts/comentario. No se modificaron sus
   archivos.
4. No existe DDL creador confirmado para `CC_SUBSCRIPTIONS_SEQ` ni
   `CC_PAYMENTS_SEQ`, ni grants de facturación a `PAYMENTS`; Santiago debe
   entregar/confirmar el script.
5. Se conserva sin stage el cambio preexistente `PAYMENTS_SUBS_UK` de
   `database/oracle/01_schema.sql` y el diff ajeno de
   `frontend/package-lock.json`.
6. No hay captura con navegador y bases reales conectadas.

## Comandos de reproducción

```powershell
mvn -B test
powershell -NoProfile -ExecutionPolicy Bypass -File database/oracle/benchmark/run-local.ps1
powershell -NoProfile -ExecutionPolicy Bypass -File database/mongodb/benchmark/run-local.ps1
powershell -NoProfile -ExecutionPolicy Bypass -File database/benchmark/render_comparison.ps1
git diff --check
```

## Sustentación individual

- **Ingresos:** las CTE de suscripciones y pagos se agregan por separado para
  prevenir fanout. `EXISTS` prueba que la suscripción tiene un pago, mientras
  que el importe se suma una sola vez por fila de pago según `paidAt`. El
  modelo no dispone de estado transaccional de pago.
- **Consumo:** Mongo reduce sesiones antes de transferir datos, con
  `$sum` para segundos y `$addToSet` para IDs de perfil. El join poliglota no
  es un join remoto: se consulta Oracle por lotes de `subscriptionId`, que
  está guardado al iniciar Playback y conserva el plan histórico.
- **Tiempo:** se elige el día local Bogotá; los extremos se convierten al
  intervalo UTC semiabierto. Oracle `TIMESTAMP` no lleva zona, así que la
  aplicación escribe/lee horas UTC; BSON Date representa instantes UTC.
- **Índices:** `startsAt`/`paidAt` son prefijos porque filtran rangos; las
  columnas posteriores cubren plan, llave de unión e importe. En Mongo el
  prefijo es `startedAt`, seguido de las dimensiones de agrupación. Un índice
  no se considera útil hasta revisar el plan real y mediciones.
- **Planes:** `DBMS_XPLAN` muestra operaciones/filas/lecturas en Oracle;
  `explain("executionStats")` aporta docs/keys/time/stages en Mongo. Los
  runners fallan si la salida funcional cambia; el tiempo no se extrapola al
  Oracle del curso sin medirlo.

## Propuesta de commits

El commit inicial de auditoría ya existe (`e3aa8f8`). Los cambios restantes
siguen sin commit para no mezclar mediciones pendientes. Propuesta: reportes y
pruebas; benchmark Oracle/Mongo y evidencia después de ejecutarlos; documentación
relacional y de cierre. No se hizo push ni merge.
