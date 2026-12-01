# CineConecta — Sistemas Intensivos de Datos II

Plataforma universitaria de streaming con Java 21, Spring Boot, React, Thymeleaf,
Oracle y MongoDB. Oracle es fuente de verdad para cuentas, perfiles,
suscripciones y pagos; MongoDB conserva catálogo y actividad de reproducción.

## Configurar y ejecutar

Se requieren JDK 21, Maven y acceso a los motores configurados. Spring Boot no
carga `.env` automáticamente: las variables deben existir en el entorno del
proceso o en la configuración del IDE.

`application.yml` exige `ORACLE_JDBC_URL`, `ORACLE_USERNAME`,
`ORACLE_PASSWORD` y `MONGO_URI`; no contiene fallback a Mongo local. El perfil
`shared` conserva `ddl-auto: validate` y toma las conexiones remotas del entorno.
También reconoce `ORACLE_SCHEMA`, `SERVER_PORT` y `CORS_ALLOWED_ORIGINS`. No
incluyas credenciales en Git ni en las evidencias.

Desde la raíz del repositorio, usa dos terminales. En la primera, inicia el
backend compartido en el puerto 8080 con el `.env` de la raíz:

```powershell
.\runB.bat
```

En la segunda terminal, inicia React:

```powershell
.\runF.bat
```

Si aún no tienes las dependencias de React, ejecuta `npm.cmd --prefix frontend ci`
desde la raíz antes de iniciar el frontend. Abre <http://127.0.0.1:5174/>.
Desde `frontend`, los comandos son `..\runB.bat` y `..\runF.bat`.

Para detener un servicio, presiona `Ctrl+C` en la terminal donde lo iniciaste.
Desde otra terminal en la raíz, `./stopB.bat` detiene el backend y
`./stopF.bat` detiene el frontend. Desde `frontend`, usa `../stopB.bat` y
`../stopF.bat`.

`application-shared.yml` deja `cineconecta.mongo.ensure-indexes=true`; al iniciar
la aplicación puede crear índices en Atlas. Las pruebas optativas de informes
sobrescriben esa opción a `false` para hacer lecturas sin cambiar índices. No
uses un URI `mongodb://localhost` como evidencia del entorno compartido.

Para desarrollo local, separa el perfil y las bases de prueba según
[`docs/despliegue-compartido.md`](docs/despliegue-compartido.md). La demostración
Mongo tiene scripts aislados en `database/mongodb/demo/`; la aplicación compartida
usa los scripts de `database/mongodb/runtime/` solo cuando el equipo lo autoriza.

```powershell
mvn -B test
Set-Location frontend
npm ci
npm run build
```

El frontend React y el backend pueden ejecutarse por separado; la guía de
conexión entre ambos y los motores está en
[`docs/despliegue-compartido.md`](docs/despliegue-compartido.md).

## Módulos y responsabilidades

- `frontend/`: autenticación, planes, perfiles, catálogo, Mi lista y reproducción.
- `src/main/java/.../account`, `profile`, `subscription`, `catalog`, `watchlist`,
  `playback`, `admin` e `integration`: backend modular.
- `src/main/java/.../report` y `src/main/resources/templates/report/`: informes
  administrativos Thymeleaf y exportaciones CSV.
- `database/oracle/`: esquema, restricciones, semillas, facturación e informe
  SQL de ingresos.
- `database/mongodb/`: modelo documental, catálogo, sesiones y fixtures.
- `docs/`: enunciado, rúbrica, modelos, despliegue, pruebas y evidencias.

El trabajo de cada módulo permanece a cargo de su responsable. La evidencia de
Aponza sobre el flujo React con Oracle ESTUD y MongoDB Atlas está en
[`docs/evidencias/integracion-react-compartida.md`](docs/evidencias/integracion-react-compartida.md).
Esa evidencia cubre cuentas, perfiles, catálogo y reproducción; no equivale a
una sesión administrativa de informes.

## Informes administrativos

`/admin/reportes` y las páginas bajo `/admin/reportes/**` requieren una sesión
con rol administrativo. La configuración de seguridad del administrador está
aislada de las sesiones de titulares.

- **Ingresos por plan:** Oracle, pagos asociados a suscripciones, período de días
  locales, totales COP, contrataciones, indicadores, tabla, gráficas horizontales
  y CSV.
- **Consumo por plan y tipo:** agregado Mongo de sesiones por
  `subscriptionId`/tipo; Oracle resuelve la suscripción y su plan histórico. Los
  segundos se conservan para el cálculo y también se muestran como minutos; los
  perfiles se deduplican por grupo y globalmente.
- Ambos filtros interpretan días de `America/Bogota` y consultan los motores con
  límites UTC semiabiertos. Tabla, indicadores, gráficas y CSV usan el mismo
  objeto calculado por el servicio.

La auditoría de referencias registrada el 30 de noviembre de 2026 revisó las
54 sesiones históricas y no encontró referencias inválidas ni incidencias de
vigencia. El resultado vigente está en
[despliegue y validación de Atlas](docs/evidencias/atlas-despliegue-20261130.md).
La [evidencia del 29 de noviembre](docs/evidencias/informes/integracion-real-20261129.md)
conserva el hallazgo anterior de dos referencias sin resolución como registro
histórico; no representa el estado posterior verificado.
Las capturas renderizadas de informes son una inspección visual; no prueban una
sesión de navegador iniciada con credenciales administrativas.

Para habilitar de forma optativa las integraciones de informes se usan
`RUN_REPORT_ORACLE_IT=true` o `RUN_REPORT_POLYGLOT_IT=true`. La segunda requiere
MongoDB Atlas y su test desactiva la creación de índices. Las pruebas con mocks
no cuentan como integración real.

## Esquema, facturación y benchmarks

El modelo relacional implementado, el catálogo y el contraste histórico del
diccionario Oracle están en `docs/modelos/` y `docs/evidencias/oracle/`. Los
scripts de Santiago en `database/oracle/subscriptions/` incorporan auditoría
previa, restricciones e informes de verificación. Ejecuta sus verificaciones
solo con autorización y en el esquema apropiado; algunos tests de facturación
escriben y limpian registros de prueba.

Los benchmarks Oracle y MongoDB se ejecutan en recursos locales aislados; nunca
apuntan a Oracle compartido ni a Atlas. Sus scripts, planes, mediciones y
limitaciones están en `database/oracle/benchmark/`,
`database/mongodb/benchmark/` y `docs/evidencias/benchmarks/`. PostgreSQL se
conserva como referencia histórica complementaria, no como benchmark relacional
principal.

## Documentación de entrega

- [Enunciado oficial](docs/enunciado/EnunciadoPlataformaCineConecta.pdf) y
  [rúbrica oficial](docs/rubrica/proyecto-Eval3.pdf).
- [Plan de pruebas](docs/pruebas/plan.md),
  [concurrencia y rollback](docs/pruebas/santiago-s3-concurrencia-rollback.md) y
  [pruebas de catálogo](docs/pruebas/catalogo-mongodb.md).
- [Cierre del monitor](docs/evidencias/cierre-monitor-20261130.md),
  [despliegue de Atlas y validación integrada](docs/evidencias/atlas-despliegue-20261130.md) y
  [benchmarks](docs/evidencias/benchmarks/README.md).
- [Auditoría final: documentos, diagramas, pruebas y casos límite](docs/evidencias/auditoria-final-20261130.md).
- [Revalidación tras integrar develop](docs/evidencias/informes/revalidacion-post-develop-20261129.md),
  con resultados, limitaciones y dependencias externas.
- [Catálogo MongoDB](docs/modelos/catalogo-mongodb.md) y
  [reflexión de IA](docs/ia/uso-de-ia.md).
- [Modelo documental visual](docs/modelos/diagrama-mongo.png),
  [modelo relacional visual actualizado](docs/modelos/modelo-relacional.pdf) y
  [diccionario relacional](docs/modelos/modelo-relacional-implementado.md).
- [Dataset confirmado y selección de títulos](docs/datos/movie-details-2295.md).

Pendientes de cierre: instalar los validadores nuevos de Atlas mediante una
cuenta de despliegue con `collMod`, comprobar el flujo en dos computadores
físicos y revisar/integrar el PR #31. Los comandos y límites de la verificación
están en la evidencia de despliegue. Las ocho pruebas locales que antes se
omitían ya se ejecutaron en MongoDB aislado; los resultados se detallan en la
auditoría final.

Usa `develop` como rama de integración y solicita un Pull Request para integrar
una rama de trabajo. La integración local de `origin/develop` no publica cambios
ni realiza merge sobre la rama compartida.
