# Evidencia de catálogo y administración

## Verificación de concurrencia e integración compartida

- Dos editores iniciaron la actualización del mismo borrador con la misma
  revisión. MongoDB aceptó una escritura y el servicio devolvió HTTP 409
  para la otra.
- La prueba con MongoDB local confirmó que una serie con progreso desaparece
  de Continuar viendo cuando el perfil tiene una clasificación inferior y
  que se rechaza su reproducción. El retiro conservó los documentos de Mi
  lista, sesiones y progreso. El historial mantuvo el título de la serie y
  la marcó como no disponible.
- La vista y la API devolvieron HTTP 404 para el detalle de un contenido
  restringido. El cuerpo de la API incluyó `CONTENT_NOT_FOUND`.
- En la base local `cineconecta_test_catalog_closeout`, el validador rechazó
  el esquema con los dos documentos antiguos, antes y después de la vista
  previa. La reclasificación actualizó ambos títulos, una segunda ejecución
  confirmó los valores y el validador se instaló correctamente.
- Con el servicio de catálogo, JDBC contra Oracle y lectura de Atlas, se
  verificaron perfiles activos con suscripción vigente. Los límites de
  7, 15 y 18 años devolvieron 13, 38 y 53 títulos, respectivamente. Entre
  cuatro títulos de control, el detalle ocultó dos, uno y cero en esos
  mismos perfiles.
- `mvn -B test` reportó 203 pruebas, 200 aprobadas y tres de integración de
  facturación Oracle omitidas. `mvn -B -DskipTests package` generó el JAR.
- La cuenta de aplicación de Atlas puede
  actualizar contenidos. Instalar el validador requiere una cuenta de
  despliegue con permiso `collMod`.

## Verificación de clasificaciones del 28 de noviembre de 2026

- Oracle compartido devolvió `0, 7, 12, 15, 18` al consultar `DM_AGE_RATINGS`.
- Atlas tenía 56 títulos, las cinco colecciones de ejecución con validación
  `strict/error` y los índices de catálogo `ix_contents_visibility` e
  `ix_contents_filters`.
- La consulta de compatibilidad en Atlas identificó `CNT-006` (16, borrador)
  y `CNT-008` (13, publicado). La revisión fue de solo lectura. Los fixtures
  locales asignan 18 y 15, respectivamente, para conservar el umbral más
  restrictivo de las clasificaciones disponibles. Confirma esas dos
  reclasificaciones con el equipo antes de la migración compartida.
- En `cineconecta_test_age_validation`, dos ejecuciones de la migración
  terminaron correctamente. La semilla insertó ocho títulos la primera vez y
  cero la segunda. El verificador rechazó ocho escrituras inválidas, incluida
  una clasificación 13.
- Pasaron 51 pruebas de catálogo, administración, autorización de reproducción
  y Mi lista con MongoDB local y Java 21. Las pruebas de catálogo verificaron
  listado y acceso directo de los tres tipos de contenido con perfiles de
  distintas clasificaciones. La edición administrativa conservó los IDs y la
  proyección de reproducción leyó el cambio de clasificación.
- `mvn -B test` reportó 201 pruebas, sin fallos ni errores y con tres
  pruebas de integración de facturación Oracle omitidas por su configuración.
- Las diez sesiones sintéticas de noviembre referencian los perfiles
  15, 16 y 21 y las suscripciones 8, 9 y 10 de `database/oracle/03_seed.sql`.
  Cada sesión comienza dentro de la vigencia de su suscripción y corresponde
  a un perfil de la misma cuenta.

## Verificación del 24 de noviembre de 2026

Ejecución del 24 de noviembre de 2026 en Windows con Corretto 21.0.6,
Maven 3.9.16, MongoDB local 9.0.8 y mongosh 2.14.2. La base principal
de esta ejecución aislada fue `cineconecta_test_j5_johan`.

## Scripts MongoDB

Desde la raíz, sobre una base nueva de prueba

```powershell
$env:CINE_MONGO_TARGET_DB = 'cineconecta_test_j5_johan'
$env:CINE_CATALOG_TEST_URI = 'mongodb://127.0.0.1:27017/cineconecta_test_j5_johan?directConnection=true'
1..2 | ForEach-Object {
    mongosh $env:CINE_CATALOG_TEST_URI --quiet --file database/mongodb/runtime/02_catalog_admin.js
    mongosh $env:CINE_CATALOG_TEST_URI --quiet --file database/mongodb/runtime/03_seed_catalog_dev.js
}
mongosh $env:CINE_CATALOG_TEST_URI --quiet --file database/mongodb/runtime/04_verify_catalog_test.js
```

| Control | Resultado observado |
| --- | --- |
| `node --check`, tres scripts Mongo y `catalog.js` | Salida 0 para cada archivo. |
| Migración J1, dos ejecuciones | Salida 0 en ambas, validadores de `contents` y `admin_users` listos. |
| Semilla inicial y repetición | Salida 0 en ambas, 8 títulos nuevos y luego 0. |
| Verificador Mongo | Salida 0, 8 títulos, 3 tipos, 3 estados, 7 escrituras inválidas rechazadas e índice único comprobado. |
| Documento legado incompatible en otra base aislada | La migración devolvió 1. La comprobación posterior confirmó que el documento seguía presente y que la configuración previa se conservó. |

Para repetir el rechazo de migración, crea una colección sin validador
en otra base local `cineconecta_test_*` e inserta solo
`{_id: "LEGACY-J5", type: "series"}`. Ejecuta el script `02` y
comprueba el documento y las opciones con `db.contents.findOne()` y
`db.getCollectionInfos({name: "contents"})`.

## Pruebas de integración del módulo

| Comando | Salida | Resultado |
| --- | --- | --- |
| `mvn -B "-Dtest=CatalogRetirementMongoTest,AdminLoginMongoTest" test` | 0 | 2 ejecutadas, 0 fallos, 0 errores, 0 omitidas. |
| `mvn -B test` | 0 | 34 ejecutadas, 0 fallos, 0 errores, 0 omitidas con MongoDB local habilitado. |
| `mvn -B -DskipTests package` | 0 | JAR ejecutable de Spring Boot generado. |

- `AdminLoginMongoTest` usó MongoDB y el proveedor Spring Security con
  hashes BCrypt generados en ejecución. MockMvc comprobó las respuestas de
  login para cuenta activa, contraseña incorrecta y cuenta inactiva.
- `CatalogRetirementMongoTest` leyó la proyección de episodios con el gateway
  de playback, agregó a Mi lista y comparó los tres documentos BSON de
  actividad antes y después de retirar. Mi lista marcó el título como
  retirado y una nueva reproducción se denegó. Los documentos de sesión y
  progreso eran fixtures y Oracle se simuló.
- Las pruebas del catálogo ejercitaron filtros, paginación y estados en
  MongoDB. Las pruebas de autorización y de fallos de conexión simularon
  respuestas de Oracle o Mongo. Las vistas se renderizaron con MockMvc.

Pendientes de integración del equipo

- Recorrido visual con sesión de titular contra Oracle real. El módulo
  cliente y el esquema de pruebas no estaban configurados en este entorno.
- Guardado automático de progreso y Continuar viendo, que están pendientes en
  el contrato de playback del que partió esta rama.
- Medición comparativa de ambos motores. El
  [anexo](../modelos/catalogo-mongodb.md) deja la consulta de MongoDB y los
  contadores que debe registrar el equipo.
