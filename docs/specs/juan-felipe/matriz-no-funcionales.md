# Matriz de requisitos no funcionales — Juan Felipe Zuñiga

Los estados distinguen implementación de evidencia. “Parcial” indica que hay
verificación concreta, pero no alcanza el criterio completo o depende de una
validación externa. Los aspectos asignados a otros responsables se registran
como dependencias y no como cumplimiento de Juan Felipe.

| ID | Requisito no funcional | Criterio verificable | Evidencia | Estado y límite |
|---|---|---|---|---|
| NFR-CONF-01 | Conexiones compartidas | `shared` usa Oracle remoto y Mongo Atlas, sin fallback local | `application.yml`, `application-shared.yml`, `MongoAtlasConfigTest`, pruebas Oracle post-develop | Oracle remoto verificado. El perfil toma `MONGO_URI` obligatoria, pero la configuración no rechaza un URI local; `.env` actual no es Atlas y no se ejecutó integración Atlas. Contrato/configuración a confirmar con Aponza |
| NFR-SEC-01 | Acceso administrativo protegido | Páginas y CSV rechazan solicitudes no autenticadas y usuarios sin rol `ADMIN` | `AdministrativeReportsControllerTest`, rutas `/admin/reportes/**` | Verificado con MockMvc y Spring Security Test; no se hizo login E2E de navegador |
| NFR-SEC-02 | Manejo seguro de credenciales | No guardar URI, contraseñas ni `.env` en código, logs o evidencias | Revisión del diff preparado, tests por variables de entorno, `.env` ignorado | No se encontró secreto en cambios propios; las credenciales pegadas en el chat deben rotarse |
| NFR-ERR-01 | Fallos explícitos y seguros | Filtros inválidos se rechazan; errores de conexión no se convierten en informe vacío ni filtran detalles internos | Tests del controlador de informes | Verificado con pruebas MVC/mocks; no se inyectaron fallos en Oracle/Atlas compartidos |
| NFR-TIME-01 | Semántica temporal consistente | Días civiles de `America/Bogota` se traducen a `[inicioUTC, finUTC)` para Oracle `TIMESTAMP` y Mongo BSON Date | Tests de servicios; BSON `$gte`/`$lt`; script aislado `03_verify_report_date_boundaries.js` | Verificado en Mongo real aislado con sesiones en ambos bordes, 1 ms antes del límite y finalización que cruza día; no se escribió en Atlas |
| NFR-INT-01 | Integración poliglota sin N+1 | Agregar Mongo por `subscriptionId`/tipo y resolver IDs en lotes Oracle menores a 1.000 | Test de lote 900+1 y ejecución Atlas+Oracle: 54 sesiones, 10 grupos | Verificado; dos referencias reales permanecen sin plan Oracle y requieren reconciliación externa |
| NFR-DATA-01 | No ocultar inconsistencias | Consumo sin suscripción histórica permanece visible y se anuncia | Test y vista real con aviso y filas “Sin plan histórico” | Verificado para las dos referencias observadas; Fajardo/Santiago deben confirmar la fuente |
| NFR-CONS-01 | Coherencia entre resultados de informe | Tabla, indicadores y visualizaciones consumen el mismo objeto; CSV conserva filtros y métricas | Tests de servicio/controlador; comparación MVC/CSV optativa; capturas de las vistas reales | Vista/KPIs/gráficas verificadas; comparación MVC/CSV añadida pero no ejecutada contra Atlas/Oracle porque el `.env` local no corresponde a `shared`/Atlas |
| NFR-PERF-01 | Rendimiento medido y explicado | Consulta representativa antes/después, mismo dataset y parámetros, índices justificados y equivalencia | Runners y JSON/logs locales Oracle 200k y Mongo 500k | Medido en contenedores aislados; no extrapolar a producción. Cursor real Oracle/lecturas V$ no disponibles |
| NFR-REPRO-01 | Experimentos reproducibles | Scripts separan preparación, medición e índices; resultados crudos y comandos documentados | `database/oracle/benchmark/`, `database/mongodb/benchmark/`, `docs/evidencias/benchmarks/` | Runner Mongo repetido con fixture de bordes; el contenedor efímero se retiró al finalizar |
| NFR-SAFE-01 | No alterar motores compartidos | Informes solo lectura; runner efímero; índices automáticos apagados en los tests de informe | Tests propios fijan `ensure-indexes=false`; runners locales | Juan Felipe no escribió ni ejecutó DDL en esta revisión. Aponza documenta su E2E con escrituras; `shared` activa `ensure-indexes=true` al iniciar |
| NFR-UI-01 | Presentación adaptable y sin desbordamiento global | En viewport móvil los controles y tarjetas se reordenan; una tabla ancha se desplaza dentro de su contenedor | Captura escritorio y `consumo-por-plan-real-mobile.png`; Playwright: viewport/documento 390 px, tabla 370/672 px | Verificado a 390 px para consumo; falta inspección visual de tabletas y prueba E2E interactiva |
| NFR-TEAM-01 | No interferir con otros módulos | Cambios de informe aislados; conservar contratos y diffs preexistentes de otros integrantes | Historial de rama, diff y `git status` | Verificado para este cierre; cambios locales preexistentes en `01_schema.sql` y `frontend/package-lock.json` quedaron fuera del commit |
| NFR-TEAM-02 | Concurrencia y rollback de todo el sistema | Evidencia Oracle transaccional/concurrente y Playback según contratos de responsables | `docs/pruebas/santiago-refuerzo-04.md`, `docs/evidencias/integracion-react-compartida.md` | Santiago documenta 7 pruebas Oracle aprobadas y Aponza un E2E compartido; no se reejecutaron en esta revisión |

La integración móvil es una vista HTML de evidencia, no una sesión autenticada
persistente. El control del ancho de la tabla se realizó en el navegador: el
documento conservó `scrollWidth=390`, mientras que el contenedor de la tabla
permitió desplazarse sobre 672 px de contenido.
