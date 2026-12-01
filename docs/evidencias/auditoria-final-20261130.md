# Cierre de la auditoría sobre d854fe8

## Hallazgos contrastados y corregidos

Se contrastó la auditoría externa con los archivos y con pruebas ejecutadas.
No se utiliza su estimación del 97-98 % como calificación ni como prueba de
terminación. Se verificaron y corrigieron:

- README: referencias históricas actualizadas y cuatro enlaces hacia matrices
  eliminadas sustituidos por documentación vigente. Se enlazan las evidencias
  del 30 de noviembre y ambos diagramas.
- Diccionario y catálogo relacionales: reflejan la verificación del 30 de
  noviembre, siete tablas y 28 columnas, FKs directas, checks, índices y
  secuencias propias. Los inventarios del día anterior siguen siendo históricos.
- Diagrama MongoDB: incorpora `open`, `lastEventSeq`, snapshots, reglas,
  referencias y los índices de recuperación. Se eliminó la duración inexistente
  de `viewing_progress` del dibujo anterior.
- PDF relacional: ya tenía siete tablas, pero mostraba columnas redundantes de
  `PROFILES`. Se reemplazó por un diagrama de las siete tablas vigentes,
  conservando el PDF previo como `modelo-relacional-historico.pdf`.
- Los diagramas tienen fuente reproducible en `generar_diagramas.py`. Ambos
  PDFs nuevos se renderizaron e inspeccionaron; el script comprueba las siete
  tablas y 28 columnas extraídas del DDL. Los enlaces locales del README y los
  documentos de modelos se comprobaron sin enlaces rotos. `.gitattributes`
  preserva PDF y PNG como binarios para evitar corrupción de saltos de línea.

## Regresiones funcionales adicionales

Las dos verificaciones complementarias de reproducción reprodujeron defectos
antes del arreglo:

1. Un WATCH que termina su CAS durante el reemplazo podía dejar 110 segundos
   en la sesión antigua y reanudar la sucesora en los 100 leídos antes del
   cierre. Ahora se recupera la posición después de cerrar las predecesoras,
   manteniendo el consumo de diez segundos en la sesión anterior y cero en la
   nueva. El cierre no queda antes de `lastEventAt`.
2. Después de reducir la duración de 1000 a 600 con posición 850, GET del estado
   devolvía duración 600 pero posición 850 y completado falso. Ahora devuelve
   posición 600 y completado verdadero, persiste el progreso reconciliado y no
   altera posición, duración ni secuencia de la sesión histórica por la lectura.

`PlaybackServiceTest` reprodujo ambas regresiones (dos fallos). Después de los
cambios, el grupo de reproducción, progreso y actividad pasó 58 pruebas. Una
revisión independiente de estos arreglos no encontró defectos críticos o
importantes. La UI recibe el cambio en su siguiente respuesta del servidor;
WATCH se envía cada cinco segundos al reproducir. No se implementó un canal
de notificaciones instantáneas para ediciones administrativas.

## Integraciones locales antes omitidas

Se inició MongoDB 8 local con Docker y se instalaron validadores y fixtures en
una base `cineconecta_test_*`, separada de Atlas. El grupo
`AdminCatalogMongoTest,AdminLoginMongoTest,CatalogQueryMongoTest,`
`CatalogRetirementMongoTest,CatalogMongoIntegrationTest,MyListMongoPersistenceTest`
pasó nueve pruebas, incluida la prueba BSON que ya se ejecutaba: quedan cubiertas
las ocho que antes estaban omitidas.

Antes de los dos nuevos arreglos se ejecutó la suite completa con todas las
integraciones: 272 pruebas, cero fallos, errores u omisiones. La ejecución final
posterior a los arreglos pasó **274 pruebas, cero fallos, cero errores y cero
omitidas**, y se registra en `target/final-all-integrations-tests.log`.
No se extrapola una prueba con mocks a una integración real.

Se habilitaron todas las variables `RUN_*` de la evidencia de despliegue y,
adicionalmente, `CINE_CATALOG_TEST_URI` y `CINE_MONGO_TEST_URI` apuntaron a
`mongodb://127.0.0.1:27017/cineconecta_test_final_edges?directConnection=true`.
Esa base local se preparó con `01_playback_activity.js`, `02_catalog_admin.js`
y `03_seed_catalog_dev.js`; Oracle y Atlas se tomaron del entorno compartido
autorizado. No se ejecutaron fixtures locales contra Atlas.

## Git e integración

Al comparar las referencias consultadas, `origin/main` y `origin/develop`
tenían el mismo árbol de archivos (`git diff --quiet`: 0). Sus historiales
diferían por los commits de merge de los PR #29 y #30. Eso no significa que
los cambios del PR #31 estén integrados: siguen en su rama de trabajo. Después
de integrar el PR se debe repetir la validación y decidir explícitamente la
promoción de `develop` a `main`, sin hacer merges automáticos como parte de
esta auditoría.

## Pendientes que requieren cierre externo

- Atlas: ejecutar `collMod` con una cuenta de despliegue autorizada y comprobar
  `progressHasLastEventSeq` / `sessionsHasOpen`. Los documentos, índices y
  sesiones ya fueron migrados; no se afirma que los validadores nuevos lo estén.
- Prueba física desde dos computadores distintos contra los motores compartidos.
- Revisión del PR #31, salida de borrador, merge y validación sobre `develop`
  integrado. No se fusionaron ramas durante esta auditoría.
- Inspección manual del panel administrativo, filtros, gráficas y CSV con una
  sesión administrativa autorizada. Las pruebas automatizadas de login local,
  informes reales y CSV sí se ejecutaron; no sustituyen esa sesión manual.

Los comandos de la cuenta de despliegue están en
[la evidencia de Atlas](atlas-despliegue-20261130.md). La auditoría no concede
privilegios administrativos a la cuenta de ejecución ni solicita contraseñas
en el chat.
