# Revalidación tras integrar develop — 2026-11-29

Esta revisión corresponde a `origin/develop` `852f4f0` después de `git fetch origin`
y a su integración local en `fix/reports-benchmarks-documentation`. No se publicó
la rama. Los cambios locales ajenos de `database/oracle/01_schema.sql` y
`frontend/package-lock.json` se guardaron temporalmente en Git stash antes del
merge; el constraint `PAYMENTS_SUBS_UK` del stash es equivalente a la regla
`UK_CC_PAY_SUB` que ahora define el script de facturación y no debe añadirse como
segundo constraint sin revisión de Santiago.

## Configuración compartida

La configuración versionada usa `ORACLE_JDBC_URL`, `ORACLE_USERNAME`,
`ORACLE_PASSWORD` y `MONGO_URI` como variables obligatorias, sin default local en
`application.yml`. `application-shared.yml` conserva
`spring.jpa.hibernate.ddl-auto: validate`; la prueba de configuración Oracle y la
de Mongo Atlas pasaron en la suite automatizada. Ese perfil pone
`cineconecta.mongo.ensure-indexes: true`, por lo que iniciar el servicio puede
crear índices en MongoDB Atlas.

La URL de Mongo es una variable requerida pero `application-shared.yml` no
valida el esquema/host de `MONGO_URI`; `MongoAtlasConfig` también contempla URIs
locales. Por eso la configuración `shared` depende de que el operador suministre
un URI Atlas correcto. No cambié ese contrato de Aponza.

El `.env` del workspace no activa `SPRING_PROFILES_ACTIVE=shared` y su URI Mongo
no es `mongodb+srv`; los indicadores se verificaron sin imprimir valores. Oracle
sí está configurado como servicio remoto. Para las dos pruebas de Oracle se
cargó `.env` solo al proceso de Maven y se seleccionó `shared`. Esto no dio
acceso a Atlas: no se ejecutó la integración poliglota ni se usó Mongo local
como sustituto.

## Pruebas automatizadas

- `mvn -B test`: `BUILD SUCCESS`, 249 pruebas, 0 fallos, 0 errores y 20 omitidas.
- Los 20 casos opt-in omitidos son: 8 pruebas de integración Mongo (catálogo y Mi
  lista), 7 pruebas Oracle de facturación, 1 informe de ingresos Oracle, 1 lectura
  del catálogo Oracle y 3 pruebas poliglotas Oracle+Mongo.
- Las 14 pruebas unitarias/MVC del módulo de informes pasaron; incluyen
  autorización MockMvc, filtros, agregaciones simuladas y CSV. Las 3 pruebas
  poliglotas (lectura, render Thymeleaf y comparación exacta de CSV contra el
  modelo de cada página) se omitieron por falta de conexión Atlas/shared activa.
- `npm.cmd run build`: build React exitoso, 2.196 módulos transformados.
- Tras la suite, `PlanRevenueReportOracleIntegrationTest` contra Oracle remoto
  con `shared`: 1 prueba aprobada. Para noviembre de 2026 devolvió 3 planes,
  COP 69.900, 1 adquisición, 0 pagos huérfanos y 0 suscripciones con más de un
  pago. Esta prueba consulta el servicio; no compara una descarga CSV real.
- `RelationalObjectCatalogOracleIntegrationTest` en modo solo lectura: 1 prueba
  aprobada. Encontró el esquema desplegado desalineado del DDL integrado:
  `PROFILES` conserva dos columnas duplicadas, faltan checks de negocio,
  restricciones de pagos e índices funcionales; no hay secuencias propias ni
  sinónimos para las secuencias visibles bajo otro owner. El detalle está en
  [`catalogo-post-develop-20261129.md`](../oracle/catalogo-post-develop-20261129.md).
- Aponza documenta su propia integración live Oracle ESTUD+Atlas en
  `docs/evidencias/integracion-react-compartida.md`. Esa prueba cubre el flujo de
  cuentas, perfiles, catálogo y playback; no prueba informes ni acceso admin.

Las capturas de informes disponibles son HTML renderizado con principal MockMvc
sintético y una revisión visual estática. No equivalen a una sesión administrativa
real ni verifican interactivamente los botones de descarga después del merge.

## Historial de consumo y datos

Los scripts sintéticos actuales coinciden: Oracle `03_seed.sql` crea las
suscripciones 8, 9 y 10 y Mongo `05_seed_consumption_demo.js` asigna esas mismas
referencias a diez sesiones con fechas dentro de sus vigencias. Esto corrige la
inconsistencia de columnas duplicadas que tenía la semilla anterior.

La ejecución real de informes del 2026-11-29, anterior a este merge, había dejado
dos referencias Mongo sin resolución Oracle. `develop` incluye el ajuste de
Fajardo para leer timestamps de suscripciones como UTC en
`JdbcAccountDataGateway`; esto corrige la interpretación temporal de la consulta,
pero no demuestra que se hayan reconciliado esas referencias de consumo. La
evidencia E2E de Aponza tampoco vuelve a ejecutar el informe poliglota. El seed
sintético 8/9/10 no corrige los datos compartidos. Fajardo y Santiago deben
confirmar la correspondencia de Playback con suscripciones/planes históricos en
Oracle o aportar una consulta actual reproducible.

## Esquema Oracle

`develop` actualizó el DDL para eliminar las dos columnas redundantes de
`PROFILES`; `maxAgeRating` e `isActive` son directamente las FKs. `02_constraints`
retiró los checks de sincronización de columnas duplicadas. Santiago incorporó
scripts de auditoría y facturación idempotentes con checks de 30 días, máximo un
pago por suscripción, referencia única y secuencias de facturación. Su documento
`docs/pruebas/santiago-refuerzo-04.md` registra 7 tests Oracle aprobados, pero esta
revisión no los repitió porque esos tests escriben en el motor.

Los scripts generales y el de facturación declaran checks equivalentes con
nombres distintos para precio, cupos, ventana y monto; conviene consolidarlos.
El snapshot previo `docs/evidencias/oracle/catalogo-esquema-20261129.md` se
conserva como corte histórico. La consulta de solo lectura posterior a `develop`
está resumida en `docs/evidencias/oracle/catalogo-post-develop-20261129.md` y
confirma que el esquema actual aún no coincide con los scripts versionados.

## Resultado y pendientes externos

La implementación de informes y sus artefactos están en la rama. Oracle remoto
se pudo consultar en modo de solo lectura con `shared`; el entorno local no
proporciona Atlas. Para cerrar la validación faltan:

1. URI Atlas autorizada y perfil `shared` activado al ejecutar las pruebas, sin
   publicar el archivo `.env` ni sus valores.
2. Una sesión de navegador autenticada con rol admin para verificar filtros,
   gráficas, indicadores y CSV del árbol ya integrado.
3. Una ejecución optativa de los 3 tests poliglotas, contra conexiones reales y
   con `cineconecta.mongo.ensure-indexes=false`.
4. Santiago coordina un plan autorizado de despliegue para alinear el esquema
   Oracle compartido con el DDL de `develop` y luego repite la consulta de
   diccionario. Esta revisión no aplicó DDL.
5. Fajardo/Santiago confirman la correspondencia de las referencias históricas
   de sesiones con Oracle. `develop` ya contiene el ajuste UTC de JDBC; queda por
   confirmar la semántica de las fechas guardadas en Playback.

Los benchmarks ya medidos no se repitieron; esta revisión no alteró bases
compartidas ni índices.
