# Módulo report

El centro administrativo de informes está en `GET /admin/reportes` y requiere
un administrador autenticado (`ROLE_ADMIN`). Desde allí se accede a cada informe.
El informe de ingresos y cantidad de suscripciones por plan está en
`GET /admin/reportes/ingresos-por-plan`; recibe fechas inclusivas y el servicio
convierte la fecha final al límite exclusivo del día siguiente antes de consultar
Oracle con `NamedParameterJdbcTemplate`. La ruta anterior
`GET /reportes/ingresos-por-plan` solo redirige al destino protegido.

Su exportación CSV está en `GET /admin/reportes/ingresos-por-plan.csv` y exige
los mismos parámetros `desde` y `hasta` que la pantalla. La descarga conserva
ese rango y agrega una fila de totales.

El informe de consumo está en `GET /admin/reportes/consumo-por-plan` y requiere
un administrador autenticado. Filtra sesiones MongoDB por `startedAt` en el
rango inclusivo de fechas locales (`cineconecta.report.time-zone`, por defecto
`America/Bogota`), convertido a instantes UTC y aplicado como intervalo
semiabierto. Mongo agrega por `subscriptionId` y tipo de contenido, sumando
`watchedSeconds` y reuniendo IDs de perfil distintos. El tiempo es el campo
persistido por Playback: allí `WATCH` suma tiempo reproducido, `SEEK` solo
mueve la posición y `PAUSE` cierra la sesión. El informe no resta posiciones
ni infiere consumo a partir de `endedAt`.

Después resuelve las suscripciones únicas en Oracle (`SUBSCRIPTIONS` → `PLANS`)
en lotes de hasta 900 IDs y agrupa por el plan guardado en la suscripción asociada
a cada sesión. No consulta el plan actual de la cuenta. Presenta segundos exactos,
minutos con dos decimales, duración hh:mm:ss, perfiles distintos por grupo y una
unión de perfiles únicos global. Si una sesión refiere a una suscripción
inexistente en Oracle, conserva el consumo en una fila identificada como
`Sin plan histórico` y muestra una advertencia de integridad.

Los gráficos horizontales, indicadores, tabla y CSV usan el mismo objeto de
informe. Para consumo, el total global de perfiles se deduplica por ID sobre todas
las filas; no se obtiene sumando los perfiles de cada grupo. Los gráficos y la
tabla muestran cantidades separadas por plan/tipo y la exportación lleva los
minutos derivados del mismo total de segundos.

La descarga CSV está en `GET /admin/reportes/consumo-por-plan.csv` y recibe los
mismos parámetros `desde` y `hasta`. La página y la descarga usan el mismo servicio
de agregación y validación del rango. Ambas rutas de informe y sus exportaciones
están dentro del espacio `/admin/**`, protegido por la cadena administrativa.

La consulta SQL ejecutable directamente en Oracle está en
`database/oracle/06_report_ingresos_y_suscripciones_por_plan.sql`.
La conexión se configura con `ORACLE_JDBC_URL`, `ORACLE_USERNAME` y
`ORACLE_PASSWORD`, según `src/main/resources/application.yml`. También se
requiere `MONGO_URI` para iniciar la aplicación. Spring no carga `.env`
automáticamente; define esas variables en el entorno o en la configuración de
ejecución del IDE. El esquema y sus datos sintéticos de desarrollo están en
`database/oracle/01_schema.sql` y `database/oracle/03_seed.sql`.

El contrato de agregación, fechas y límites de integración está en este módulo.
Las comprobaciones con MockMvc/mocks prueban el comportamiento de la aplicación,
pero no equivalen a una prueba integrada con Oracle/MongoDB reales. Consulta la
matriz y la evidencia de pruebas en `docs/specs/juan-felipe/`.
