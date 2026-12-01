# Cierre del feedback del monitor — 30 de noviembre de 2026

Rama: `fix/final-monitor-feedback`, base `340c013`. Este registro separa
implementación verificada de despliegue pendiente. No sustituye una prueba en
dos computadores físicos.

**Actualización posterior:** el usuario autorizó el respaldo y la migración.
Las clasificaciones, índices y sesiones ya fueron reconciliados; se añadieron
24 títulos del dataset confirmado. La instalación de los validadores nuevos
sigue bloqueada por `collMod`. El estado vigente y los comandos de despliegue
están en [Despliegue autorizado de Atlas](atlas-despliegue-20261130.md).
La tabla siguiente conserva el diagnóstico previo al despliegue.

## Estado del backlog

| Tarea | Resultado |
|---|---|
| T01 | Reconciliación central de duración, umbral del 90 %, posición acotada y reinicio de completados. Las respuestas al reproductor usan la duración vigente; el snapshot histórico se conserva. |
| T02 | Índice único parcial por perfil/unidad y cierre con CAS. Reintentos acotados; agotamiento devuelve `409 SESSION_CONFLICT`. El despliegue del índice en Atlas sigue pendiente. |
| T03 | Secuencia estrictamente creciente para eventos de la misma sesión; repetir una secuencia no deshace una reconciliación. La reconciliación puede escribir la misma revisión. Desempate determinista entre sesiones. |
| T04 | Recuperación desde sesiones al iniciar o consultar actividad. Se recorren páginas de sesiones para que muchos inicios del mismo título no oculten otras unidades. |
| T05 | Auditoría real: 54 sesiones, 6 suscripciones, 9 perfiles, cero incidencias de referencias o vigencia. No se reasignaron referencias históricas. |
| T06 | Inventario real confirma esquema actualizado: cinco columnas en PROFILES, FKs directas de clasificación/estado, checks, unicidad de pagos, cuatro secuencias propias e índices funcionales. No se ejecutó DDL. |
| T07 | Atlas aún tiene las clasificaciones 16/13 en CNT-006/CNT-008, validadores anteriores y carece del índice único de sesiones abiertas. Scripts y vista previa preparados; aplicación pendiente. |
| T08 | Continúa buscando títulos válidos hasta diez páginas; lee candidatos antes de reconciliar para no saltar filas al cambiar completed. |
| T09 | React detiene y cierra su estado local ante SESSION_CLOSED/SESSION_CONFLICT y permite iniciar de nuevo. Al fallar un inicio, descarta la sesión anterior. Build de producción verificado. |
| T10 | Configuración compartida existente usa URL Oracle y URI Mongo explícitas, validación JPA sin recrear tablas, esquema Oracle configurable y write concern majority en Atlas por defecto. |
| T11 | Modelo documental y esta evidencia actualizados; se conservan los documentos históricos como evidencia de su fecha. |
| T12 | Suite local, pruebas remotas de facturación e informes y regresiones de reproducción ejecutadas. Consultar resultados finales del cierre; quedan pendientes la prueba física entre computadores y el smoke posterior a migrar Atlas. |

## Decisiones de consistencia

- Completar es persistente aunque aumente la duración; una nueva reproducción de
  un completado comienza en cero. Reconciliar no modifica duración ni consumo de
  sesiones históricas.
- Un evento duplicado no reemplaza el progreso de la misma revisión. Las
  reconciliaciones de catálogo usan una operación diferenciada, protegida frente
  a eventos con secuencia superior.
- Al reemplazar una sesión se conserva su `lastEventAt`. La sucesora recibe una
  marca de orden al menos un milisegundo posterior a la última sesión persistida
  de esa unidad, si los relojes empatan o difieren. Los eventos no hacen
  retroceder esa marca. Coste: con desfase entre relojes puede haber una pequeña
  diferencia entre el inicio físico y la marca usada para ordenar actividad.
- Continuar viendo lee hasta diez páginas de candidatos antes de reconciliar.
  Coste: una consulta adicional puede leer más candidatos de los que devuelve;
  se mantiene el límite preexistente de exploración de progreso. La recuperación
  de sesiones sí recorre las páginas completas y usa índices específicos.

## Auditoría y despliegue de Atlas

Auditoría inicial: 56 títulos, 54 sesiones, 13 unidades con progreso; nueve
sesiones abiertas sin marcador `open`, repartidas en cinco unidades. Cuatro
unidades tienen duplicados abiertos. Trece documentos de progreso aún no tienen
`lastEventSeq`; el código conserva compatibilidad con esos documentos.

La vista previa de `11_migrate_open_sessions.js` conserva abierta la sesión de
inicio más reciente por unidad, con desempate por ID; cierra cuatro duplicados
como interrumpidos sin cambiar posición, consumo, secuencia o duración. Debe
ejecutarse con todas las instancias detenidas. No borra sesiones.

Orden del despliegue, una vez autorizado el respaldo local y detenidas las
instancias:

1. Respaldar localmente documentos afectados, validadores e índices, fuera de Git.
2. Ejecutar `09_reclassify_catalog_fixtures.js` con
   `CINE_MONGO_TARGET_DB=cineconecta` y
   `CINE_APPLY_CATALOG_RECLASSIFICATION=yes`.
3. Ejecutar `02_catalog_admin.js` y `01_playback_activity.js` para los validadores
   y los índices; los documentos antiguos aún no tienen `open:true`.
4. Ejecutar `11_migrate_open_sessions.js` con `CINE_APPLY_OPEN_SESSIONS=yes`.
5. Repetir `10_audit_final_readonly.js`, comprobar ausencia de duplicados y
   clasificaciones inválidas, arrancar el backend y hacer smoke de reproducción.

La revisión automática rechazó el respaldo completo solicitado en
`target/atlas-before-final-migration.json`, por contener sesiones y progreso
potencialmente sensibles sin aprobación explícita para ese payload y destino.
No se eludió el rechazo ni se aplicó la migración compartida.

## Incidencias durante la verificación

- La red remota y la instrumentación de Mockito necesitaron ejecución fuera
  del sandbox; el inventario de Oracle necesitó timeout de lectura de 60 s.
- La prueba de la vista de consumo exigía una advertencia incluso con cero
  referencias sin resolver. Ahora contrasta la presencia del aviso con el modelo.
- Dos versiones iniciales de la prueba concurrente insertaron ocho sesiones sintéticas cada una
  en la colección compartida por aislar solo MongoTemplate y no el mapeo del
  repositorio. Se identificaron los ocho IDs de cada ejecución y se eliminaron exclusivamente esas
  inserciones (dos limpiezas de `deletedCount=8`; quedaron las 54 sesiones originales,
  cero sesiones sintéticas). La prueba usa ahora un contexto de
  mapeo propio para dirigir todas las operaciones a colecciones temporales.

Resultados finales: `mvn -B test`: 269 pruebas, cero fallos/errores, 23 omitidas
por activación de entorno (246 ejecutadas). La selección remota ejecutó 14
pruebas sin fallos ni omisiones: siete de facturación, cuatro de informes, una
de auditoría y dos de recuperación/concurrencia. El inventario Oracle pasó
separadamente (una prueba). `npm.cmd run build` produjo el bundle React.

Las salidas completas quedan en `target/`, ignorado por Git. No se incluyen
credenciales ni cadenas de conexión en este documento.
