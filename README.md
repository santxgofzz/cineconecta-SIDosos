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

En PowerShell, para ejecutar el perfil compartido con un `.env` local autorizado:

```powershell
Get-Content .env | ForEach-Object {
  if ($_ -match '^\s*([^#][^=]+)=(.*)$') {
    [Environment]::SetEnvironmentVariable($matches[1].Trim(), $matches[2].Trim(), 'Process')
  }
}
$env:SPRING_PROFILES_ACTIVE = 'shared'
mvn spring-boot:run
```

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

La ejecución de solo lectura registrada para noviembre de 2026 encontró dos
referencias a suscripción sin resolución en Oracle. Se conservaron visibles como
“Sin plan histórico” y el hallazgo se asignó a Playback/Facturación para
reconciliación. La evidencia y sus límites están en
[`docs/evidencias/informes/integracion-real-20261129.md`](docs/evidencias/informes/integracion-real-20261129.md).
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
- [Matriz de trazabilidad de Juan Felipe](docs/specs/juan-felipe/matriz-trazabilidad.md),
  [matriz de requisitos no funcionales](docs/specs/juan-felipe/matriz-no-funcionales.md)
  y [matriz de rúbrica](docs/specs/juan-felipe/matriz-rubrica.md).
- [Evidencias automatizadas](docs/specs/juan-felipe/pruebas.md) y
  [benchmarks](docs/evidencias/benchmarks/README.md).
- [Revalidación tras integrar develop](docs/evidencias/informes/revalidacion-post-develop-20261129.md),
  con resultados, limitaciones y dependencias externas.
- [Catálogo MongoDB](docs/modelos/catalogo-mongodb.md) y
  [reflexión de IA](docs/ia/uso-de-ia.md).

Usa `develop` como rama de integración y solicita un Pull Request para integrar
una rama de trabajo. La integración local de `origin/develop` no publica cambios
ni realiza merge sobre la rama compartida.
