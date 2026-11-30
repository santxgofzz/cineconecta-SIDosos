# Reflexión sobre el uso de IA (equipo)

Se utilizó asistencia de IA para inspeccionar código y documentación, proponer
cambios acotados, generar pruebas, revisar consultas y consolidar evidencia.
Cada afirmación técnica debe distinguir la inspección de código, los tests con
mocks y una ejecución contra motores reales. La evidencia compartida no sustituye
la explicación individual de las decisiones ni permite inferir datos no medidos.

## Catálogo y administración (Johan David Mora Guzmán)

Codex asistió la implementación y la revisión del catálogo MongoDB, incluidos
contratos BSON, clasificación por edad y referencias de episodios. Se compararon
las proyecciones con datos de prueba y se mantuvieron separadas las pruebas con
Mongo local y los tests de servicios con mocks. La evidencia de integración React
con Oracle/Atlas de Aponza documenta un catálogo real y restricciones de perfil;
la prueba física de dos computadores continúa pendiente según esa evidencia.

## Informes y persistencia políglota (Juan Felipe Zuñiga)

La asistencia se usó para revisar el enunciado, la rúbrica, la historia Git, los
modelos, consultas, pruebas y scripts antes de modificar el módulo administrativo.
Se conservaron los informes Thymeleaf. Se aceptó transformar días locales de
Bogotá a intervalos UTC semiabiertos, agregar sesiones Mongo por suscripción y
tipo antes de resolver lotes de IDs en Oracle, y mantener visibles las referencias
históricas sin correspondencia. Se rechazó presentar PostgreSQL como benchmark
de Oracle o completar cifras sin mediciones.

La verificación incluyó contratos SQL contra fanout, pruebas del pipeline,
conversión de segundos a minutos, deduplicación de perfiles, autorización,
fechas, exportaciones y resultados esperados de fixtures. Se ejecutaron
benchmarks aislados de Oracle y MongoDB y se conservaron los planes y resultados.
La integración de informes observada el 29 de noviembre de 2026 fue de solo
lectura: devolvió diez grupos, 54 sesiones y dos referencias que no resolvían a
un plan Oracle. Esa ejecución no valida la integridad general de Atlas ni del
esquema compartido. Los CSV cuentan con cobertura MVC; su nueva comparación
optativa con resultados reales debe ejecutarse con el entorno Atlas/shared.

El informe de datos reales y sus limitaciones están en
[`docs/evidencias/informes/integracion-real-20261129.md`](../evidencias/informes/integracion-real-20261129.md).
Los benchmarks locales no predicen la latencia compartida: Oracle no permitió
leer el cursor real con `DBMS_XPLAN.DISPLAY_CURSOR` por privilegios V$, y las
capturas administrativas existentes son vistas estáticas renderizadas con un
principal de prueba, no un login administrativo real.

Juan Felipe debe explicar la separación de agregaciones Oracle para evitar
fanout, `EXISTS`, `$sum`/`$addToSet`, la integración histórica por
`subscriptionId`, los lotes Oracle de hasta 900 IDs y la diferencia entre un
plan estimado de Oracle y `executionStats` de MongoDB.

## Cuentas, perfiles, seguridad y frontend (Juan José Aponza)

La evidencia de esta rama documenta el flujo React con Oracle ESTUD y MongoDB
Atlas, el uso de cookies `HttpOnly`, CSRF, CORS, rutas protegidas y sincronización
entre sesiones. Durante ese recorrido se detectó y corrigió una conversión UTC
inconsistente en las consultas de suscripción, y se registraron resultados de
cuentas, perfiles, catálogo, Mi lista y reproducción. Los detalles verificables
están en [`docs/evidencias/integracion-react-compartida.md`](../evidencias/integracion-react-compartida.md).

La evidencia de Aponza no demuestra acceso administrativo ni valida los CSV de
informes. Su prueba física entre dos computadores sigue como pendiente externo.
No se incluyeron credenciales ni datos de sesión necesarios para autenticarse.