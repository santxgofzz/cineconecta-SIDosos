# MongoDB de la aplicación (`cineconecta`)

## Cierre de despliegue y dataset

- `10_audit_final_readonly.js`: auditoría sin escrituras de clasificaciones,
  índices, validadores, sesiones duplicadas y progreso.
- `11_migrate_open_sessions.js`: vista previa por defecto; con
  `CINE_APPLY_OPEN_SESSIONS=yes` reconcilia sesiones heredadas sin borrar el
  historial. Requiere las instancias detenidas y respaldo previo.
- `tests/11_migrate_open_sessions.test.js`: regresión real en una colección
  temporal propia para fechas, conservación del historial e idempotencia.
- `12_expand_movies_dataset.js`: selección adicional de 24 títulos del dataset
  de 2.295. Vista previa por defecto; aplicar con
  `CINE_APPLY_MOVIE_EXPANSION=yes`. No sobrescribe documentos existentes.

Los scripts se ejecutan desde la raíz con la base explícita en la URI y
`CINE_MONGO_TARGET_DB=cineconecta`. La
[evidencia de despliegue](../../../docs/evidencias/atlas-despliegue-20261130.md)
explica el permiso `collMod` pendiente y los comandos para una cuenta separada
de despliegue. La [trazabilidad del dataset](../../../docs/datos/movie-details-2295.md)
describe selección y normalización.

## Hecho

- `01_playback_activity.js`: crea/actualiza `my_list`, `viewing_sessions` y
  `viewing_progress` con `$jsonSchema` estricto e índices (rama
  `feature/playback-activity`). Idempotente; no borra datos.
  La aplicación además verifica los mismos índices al arrancar
  (`MongoActivityIndexes`, desactivable con `cineconecta.mongo.ensure-indexes=false`).

```powershell
mongosh "mongodb://localhost:27017" --file database/mongodb/runtime/01_playback_activity.js
```

Para probar el informe de consumo con las suscripciones de
`database/oracle/03_seed.sql`, el fixture local
`05_seed_consumption_demo.js` agrega diez sesiones a `cineconecta`. Inserta
solo IDs de sesión que falten; no reemplaza ni elimina documentos.

Si `mongosh` no está instalado en Windows, ejecuta el fixture desde el
contenedor Mongo local:

```powershell
docker cp .\database\mongodb\runtime\05_seed_consumption_demo.js cineconecta-mongodb:/tmp/05_seed_consumption_demo.js
docker exec cineconecta-mongodb mongosh "mongodb://localhost:27017/cineconecta" --file /tmp/05_seed_consumption_demo.js
```

Usa el periodo `2026-11-01` a `2026-12-01` en
`/admin/reportes/consumo-por-plan` para incluir las sesiones de ejemplo.

- `05_verificar_playback_activity.js`: verificación **de solo lectura** de `01_playback_activity.js`.
  Comprueba validadores e índices, que las consultas del backend (Mi lista, Continuar
  viendo, historial, sesiones abiertas, informes por periodo) usen su índice sin
  `COLLSCAN` ni `SORT` en memoria, y avisa de datos inconsistentes (progreso ≥ 90 %
  sin completar, progreso huérfano, sesiones cerradas a medias). Sale con código 1 si
  algo falla; su salida sirve como evidencia para `docs/evidencias/`.

```powershell
mongosh "mongodb://localhost:27017" --file database/mongodb/runtime/05_verificar_playback_activity.js
# con un perfil concreto para los planes de consulta:
mongosh "mongodb://localhost:27017" --eval "var profileId = 7" --file database/mongodb/runtime/05_verificar_playback_activity.js
```

- `06_benchmark_playback_activity.js`: compara Continuar viendo, historial y el informe de
  consumo por periodo **antes y después** de crear su índice, con 200 000 sesiones y 80 000 progresos
  generados en la base aislada `cineconecta_benchmark` (se borra al terminar). Resultados en
  `docs/evidencias/reproduccion-actividad.md`.

```powershell
mongosh "mongodb://localhost:27017" --file database/mongodb/runtime/06_benchmark_playback_activity.js
```

- `07_seed_activity_dev.js`: datos de actividad de desarrollo (10 sesiones, 9 progresos y
  6 elementos de Mi lista) para los perfiles 15, 16 y 21 y las suscripciones 8, 9 y 10 de
  `database/oracle/03_seed.sql`. Cubre películas, series por episodio, documentales,
  sesiones pausadas y finalizadas, progreso completado y un título retirado. Se ejecuta
  después de `01`, `02` y `03`; no sobrescribe documentos existentes y se puede repetir.

```powershell
$env:CINE_MONGO_TARGET_DB = "cineconecta"
mongosh "mongodb://localhost:27017/cineconecta" --file database/mongodb/runtime/07_seed_activity_dev.js
```

## Catálogo y administradores

En una instalación de desarrollo de la aplicación, ejecuta primero
`01_playback_activity.js` para la actividad y luego `02_catalog_admin.js`
para catálogo y administración. El script de actividad selecciona
`cineconecta` explícitamente. El ejemplo aislado de catálogo que sigue
ejecuta únicamente el script de catálogo y sus semillas. Evita ejecutar
el script de actividad en un servidor que contenga una base de uso
compartido durante las pruebas.

`02_catalog_admin.js` prepara `contents` y `admin_users`. Ejecuta la migración
con un usuario de despliegue autorizado a listar colecciones, leer los
documentos para verificar compatibilidad, crear colecciones e índices y
ejecutar `collMod`. Si detecta documentos incompatibles o nombres de usuario
duplicados, se detiene antes de modificar los validadores. Haz la migración
sin otros escritores activos. La cuenta habitual de la aplicación solo
necesita permisos para sus operaciones de datos.

El validador de `contents` admite las clasificaciones de Oracle 0, 7, 12, 15 y 18.
Identifica valores anteriores con esta consulta de solo lectura. Revisa cada
título con el equipo y corrige su clasificación antes de aplicar el validador.

```javascript
db.contents.find(
  { $nor: [{ $jsonSchema: { required: ["ageRating"], properties: {
    ageRating: { bsonType: "int", enum: [0, 7, 12, 15, 18].map(Int32) }
  } } }] },
  { title: 1, ageRating: 1 }
)
```

`09_reclassify_catalog_fixtures.js` migra los dos títulos sintéticos
identificados por la auditoría. `CNT-006` cambia de 16 a 18 y `CNT-008` de 13 a
15. Conserva el estado, los IDs y las referencias. Usa la revisión del
contenido para detectar escrituras concurrentes y se puede repetir.

Desde la raíz, carga `MONGO_URI` en la sesión con la cuenta de despliegue y
revisa primero la vista previa:

```powershell
$env:CINE_MONGO_TARGET_DB = 'cineconecta'
mongosh $env:MONGO_URI --file database/mongodb/runtime/09_reclassify_catalog_fixtures.js
```

Con las dos clasificaciones confirmadas para la base compartida, aplica la
migración y comprueba las clasificaciones almacenadas con la consulta anterior.

```powershell
$env:CINE_APPLY_CATALOG_RECLASSIFICATION = 'yes'
try {
    mongosh $env:MONGO_URI --file database/mongodb/runtime/09_reclassify_catalog_fixtures.js
    if ($LASTEXITCODE -ne 0) { throw 'Falló la reclasificación' }
    mongosh $env:MONGO_URI --file database/mongodb/runtime/02_catalog_admin.js
    if ($LASTEXITCODE -ne 0) { throw 'Falló la actualización de validadores' }
} finally {
    Remove-Item Env:CINE_APPLY_CATALOG_RECLASSIFICATION
}
```

Ejemplo desde la raíz del repositorio para verificar en una base local nueva.
Usa la URI de `cineconecta` y el mismo nombre en `CINE_MONGO_TARGET_DB` para
instalar los validadores en la base de la aplicación.

```powershell
$env:CINE_MONGO_TARGET_DB = "cineconecta_test_catalog"
$catalogUri = "mongodb://127.0.0.1:27017/cineconecta_test_catalog?directConnection=true"
1..2 | ForEach-Object {
    mongosh $catalogUri --file database/mongodb/runtime/02_catalog_admin.js
    if ($LASTEXITCODE) { throw "Falló la migración" }
    mongosh $catalogUri --file database/mongodb/runtime/03_seed_catalog_dev.js
    if ($LASTEXITCODE) { throw "Falló la semilla" }
}
mongosh $catalogUri --file database/mongodb/runtime/04_verify_catalog_test.js
$env:CINE_CATALOG_TEST_URI = $catalogUri
mvn -B "-Dtest=CatalogPersistenceTest,CatalogMongoIntegrationTest" test
```

En mongosh, usa `db.getCollectionInfos({name: "contents"})`,
`db.contents.getIndexes()` y `db.admin_users.getIndexes()`. La semilla local
reutiliza únicamente los ocho títulos sintéticos con los IDs de la demo
referenciados por playback. Inserta por ID y conserva ediciones existentes.
La verificación espera esos ocho títulos e inserta un administrador ficticio
deshabilitado para comprobar que el índice rechaza duplicados. Conserva las
semillas de actividad y los datos de medición en sus propios conjuntos.

- `ix_contents_visibility` permite acotar por estado y clasificación,
  con `_id` como último componente para un desempate estable. Puede requerir
  ordenamiento adicional cuando la clasificación es un rango.
- `ix_contents_filters` usa el prefijo estado/tipo para explorar años y
  aplicar clasificación. Sin tipo pierde eficacia para consultar por año.
- El catálogo busca subcadenas literales del título sin distinguir mayúsculas.
  `ix_contents_title_text` de la demo trabaja por términos y no acelera esta
  búsqueda. El runtime usa los índices de estado, tipo, año y clasificación.
  Componer un índice con varios arreglos independientes produce claves
  multikey paralelas incompatibles. Un índice único multikey tampoco
  valida números de temporadas y episodios dentro del mismo documento.
- `uq_admin_username` protege la unicidad del nombre normalizado.

El validador admite extensiones opcionales, exige los campos de cada tipo y
rechaza campos específicos de otros tipos. Usa años 1888–2100 y las
clasificaciones 0, 7, 12, 15 y 18.
Se permiten listas vacías de subtítulos y reparto, y las fuentes y
entrevistas son opcionales.

### Administrador local opcional

Configura `MONGO_URI` apuntando a la base local migrada y las variables Oracle
que requiera el arranque de la aplicación. Activa temporalmente el perfil
`dev-admin-bootstrap` en `SPRING_PROFILES_ACTIVE`. Proporciona
`CINE_ADMIN_USERNAME` y `CINE_ADMIN_PASSWORD` mediante el entorno del proceso
o un gestor de secretos, sin escribir la contraseña en archivos ni en el
historial. El arranque usa el `PasswordEncoder` BCrypt de Spring y crea
la cuenta solo si el nombre normalizado es nuevo. Arrancar sin ambas
credenciales omite el bootstrap. Desactiva el perfil y retira las variables
cuando termine la preparación local. La autenticación de esta cuenta
se hace desde `/admin/login`. Para iniciar la aplicación,
configura `MONGO_URI`, `ORACLE_JDBC_URL`, `ORACLE_USERNAME` y
`ORACLE_PASSWORD` en el entorno de ejecución y usa `mvn spring-boot:run`.

Las referencias del fixture Mongo coinciden con los IDs de
`database/oracle/03_seed.sql`. Si cambias esos IDs, actualízalos en ambos lados
antes de cargar actividad en MongoDB. La semilla Oracle no carga documentos
MongoDB ni valida que el fixture se haya ejecutado en esa base.
