# Despliegue autorizado de Atlas — 30 de noviembre de 2026

**Actualización de cierre:** la [auditoría final](auditoria-final-20261130.md)
actualiza documentos y diagramas, cubre los dos casos límite adicionales y
registra **274 pruebas aprobadas sin omisiones**, incluyendo las ocho locales
que antes no se ejecutaban. Las cifras siguientes conservan la secuencia de
verificación anterior. El permiso `collMod` compartido continúa pendiente.

## Aplicación y resultado

El usuario autorizó el respaldo y la migración. El respaldo privado está en
`target/atlas-before-final-migration.json`, ignorado por Git. Conserva sesiones,
progreso, documentos de catálogo afectados, validadores e índices previos.

| Comprobación | Antes | Después |
|---|---:|---:|
| Clasificaciones inválidas | 2 | 0 |
| Sesiones abiertas | 9 | 5 |
| Unidades con duplicados abiertos | 4 | 0 |
| Sesiones abiertas con marcador open | 0 | 5 |
| Sesiones históricas conservadas | 54 | 54 |
| Documentos de progreso originales | 13 | 13 |

Quedaron instalados `uq_sessions_open_profile_unit`,
`ix_sessions_profile_recovery` e `ix_sessions_unit_recovery`. La comparación
contra el respaldo confirmó que las 54 sesiones mantienen posición, consumo,
duración, secuencia y timestamps de actividad. Cuatro duplicados cambiaron a
interrumpidos, además del ajuste del marcador técnico de apertura.

Un fallo de fechas de mongosh se reprodujo en una colección temporal y se
corrigió calculando la fecha de cierre en MongoDB mediante `$max`. La regresión
real comprueba cierre, conservación del historial e idempotencia:
[`11_migrate_open_sessions.test.js`](../../database/mongodb/runtime/tests/11_migrate_open_sessions.test.js).

Se confirmó el dataset de 2.295 títulos y se añadieron 24 títulos completos sin
sobrescribir los 56 existentes. El catálogo quedó en **80 títulos: 78 publicados,
uno borrador y uno retirado**. La segunda carga insertó cero documentos. Todos
los documentos añadidos y el catálogo completo superaron la comprobación contra
el esquema versionado. Véase la
[procedencia y normalización del dataset](../datos/movie-details-2295.md).

El smoke con Oracle y Atlas reales pasó para Iron Man, Toy Story y el documental
AC/DC: Let There Be Rock: registro, login, compra, perfil, detalle, inicio, SEEK,
PAUSE, Continuar viendo y reanudación. Las cuentas, perfiles y actividad de cada
prueba se eliminaron por sus propios IDs al finalizar. La auditoría de las 54
sesiones históricas siguió mostrando cero incidencias.

## Validadores pendientes y decisión según la rúbrica

Atlas rechazó `collMod` con la cuenta actual. **Los validadores nuevos no están
instalados**: se mantienen los validadores estrictos anteriores. Las reglas de
tipo de `open` y `viewing_progress.lastEventSeq` siguen pendientes en el motor;
el código es compatible con los 13 documentos heredados sin secuencia.

La rúbrica, página 1, evalúa validaciones de MongoDB (15 %) y limitación de
privilegios de usuarios de BD dentro de seguridad (5 %). El enunciado, página 4,
exige casos suficientes y volumen declarado para las mediciones; no exige
cargar todos los títulos ni un dataset exclusivo de Netflix.

La opción elegida es una cuenta separada de despliegue con `readWrite` y
`dbAdmin` solo sobre `cineconecta`, o un rol personalizado equivalente.
La aplicación conserva su cuenta limitada. No se requiere administración
global del clúster. El propietario de Atlas debe habilitar esa cuenta o ejecutar
desde la raíz del repositorio:

```powershell
# PowerShell 7; entrada oculta, sin secretos en el historial ni en el repositorio.
$env:MONGO_MIGRATION_URI = Read-Host -MaskInput 'URI de despliegue con base cineconecta'
$env:CINE_MONGO_TARGET_DB = 'cineconecta'
try {
    mongosh $env:MONGO_MIGRATION_URI --file database/mongodb/runtime/02_catalog_admin.js
    if ($LASTEXITCODE -ne 0) { throw 'Falló el validador de catálogo/administradores' }
    mongosh $env:MONGO_MIGRATION_URI --file database/mongodb/runtime/01_playback_activity.js
    if ($LASTEXITCODE -ne 0) { throw 'Fallaron los validadores de actividad' }
    mongosh $env:MONGO_MIGRATION_URI --file database/mongodb/runtime/10_audit_final_readonly.js
    if ($LASTEXITCODE -ne 0) { throw 'Falló la auditoría posterior' }
} finally {
    Remove-Item Env:MONGO_MIGRATION_URI -ErrorAction SilentlyContinue
}
```

La URI debe seleccionar `/cineconecta`; `MONGO_URI` de la aplicación no se
cambia. Después se retiran los permisos temporales o se deshabilita la cuenta
de despliegue. La auditoría debe mostrar `progressHasLastEventSeq: true` y
`sessionsHasOpen: true`. No se declara completado ese paso hasta comprobarlo.

Las salidas privadas están en `target/`: migración, comprobación del respaldo,
regresión del script, ampliación y segunda carga del catálogo, auditoría y smoke.

## Suite final y arranque

La suite completa con integraciones remotas activadas terminó con **272 pruebas,
cero fallos, cero errores y ocho omitidas**: 264 ejecutadas. Las ocho omitidas
requieren la instancia MongoDB local de pruebas; las pruebas Oracle/Atlas,
incluidos los tres escenarios HTTP nuevos, sí se ejecutaron. Log:
`target/final-post-deployment-suite.log`.

Variables de activación: `RUN_ORACLE_IT`, `RUN_REPORT_ORACLE_IT`,
`RUN_REPORT_POLYGLOT_IT`, `RUN_RELATIONAL_CATALOG_ORACLE_IT`,
`RUN_HISTORICAL_REFERENCE_AUDIT`, `RUN_PLAYBACK_MONGO_IT` y
`RUN_SHARED_PLAYBACK_SMOKE`, todas en `true`. Se utilizó
`ORACLE_READ_TIMEOUT_MS=60000` para el inventario de metadatos.

El backend arrancó con su configuración compartida y verificó los índices en
el puerto 8080; React arrancó en el puerto 5174. No se cambió la cuenta de
ejecución ni se otorgaron permisos globales. La verificación en dos computadores
físicos distintos sigue siendo una comprobación externa pendiente.

## Portada pública y carátulas anteriores

Se restauró la vista previa de los 48 títulos del dataset y los seis títulos
de demostración. La integración anterior había desconectado `moviesDataset.json`
de HomePage y mostraba solo la demostración a visitantes sin perfil autorizado.
Los documentos de Atlas y el archivo de carátulas no se habían eliminado.

La portada vuelve a mostrar los pósteres reales; el catálogo autenticado sigue
utilizando exclusivamente los resultados autorizados del backend. No se usa
la muestra pública como fallback ante un error de autorización del perfil.
También se alineó la clasificación de Código nocturno en la muestra con el
valor 15 ya corregido en Atlas.

`npm.cmd run test:home-preview`: dos pruebas aprobadas de renderizado React;
la primera reprodujo el defecto antes del arreglo. `npm.cmd run build` aprobado.
Se comprobó en el navegador que los pósteres originales de Star Wars, Shutter
Island e Iron Man cargan desde sus URLs reales, con dimensiones de imagen
válidas. No se modificaron documentos de las bases durante este arreglo.
