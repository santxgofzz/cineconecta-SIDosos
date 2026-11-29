# Diagnóstico inicial — CineConecta

**Responsable:** Juan Felipe Zuñiga  
**Corte de auditoría:** 2026-11-29  
**Rama de trabajo:** `fix/reports-benchmarks-documentation`  
**Base auditada:** `main` en `4e52a37` más el estado de trabajo local ya existente.

## Alcance revisado

Se inspeccionaron el árbol completo del repositorio (sin artefactos `target/`), README, ramas e historial Git, enunciado y rúbrica oficiales, modelo relacional PDF, propuesta/modelo documental, scripts Oracle y MongoDB, configuración Spring, informes Thymeleaf, seguridad, pruebas y scripts/evidencias de benchmarks.

La rúbrica oficial asigna 10% a persistencia políglota, 10% al modelo documental, 5% a implementación y datos relacionales, 15% a MongoDB, 10% a aplicación e integración, 10% a transacciones/concurrencia, 5% a optimización de consultas/índices, 5% a seguridad y 30% a sustentación individual. La matriz de trazabilidad relaciona los requisitos de informes y rendimiento con estos criterios.

## Estado Git y límites de cambios

- La rama solicitada no existía y se creó desde `main`.
- Antes de comenzar ya estaban modificados `database/oracle/01_schema.sql` y `frontend/package-lock.json`. No se editarán ni prepararán para commits como parte de este trabajo.
- El diff local de `01_schema.sql` agrega `PAYMENTS_SUBS_UK` sobre `SUBSCRIPTIONS_subscriptionId`. Es una mejora relevante para la integridad, pero está sin confirmar y no forma parte del commit base; se documenta como dependencia de integración, no como cambio de esta tarea.
- `.env` existe y está ignorado por Git. Se revisaron únicamente nombres de variables, nunca sus valores. No hay variables Oracle/Mongo cargadas en el proceso actual.
- No se encontraron `AGENTS.md` locales.

## Hallazgos técnicos iniciales

1. Los informes Thymeleaf ya consultan Oracle/MongoDB y sus rutas de informe/CSV están dentro de `/admin/**`. El acceso de administración usa una cadena Spring Security independiente con rol `ADMIN`.
2. Ingresos usa CTE separadas para pagos y suscripciones y luego las une por plan, evitando multiplicar montos por el join. Sin embargo, el conteo de suscripciones no exige que exista un pago asociado.
3. `PAYMENTS` tiene FK hacia `SUBSCRIPTIONS`; el esquema de trabajo local añade una restricción única por suscripción, pero ese cambio local aún no está en Git. El script `database/oracle/subscriptions/01_reglas_facturacion.sql` está vacío; no se encontraron en los scripts SQL las secuencias `CC_SUBSCRIPTIONS_SEQ` y `CC_PAYMENTS_SEQ` que usa el módulo de facturación.
4. Consumo agrega en Mongo por `subscriptionId` y tipo y resuelve IDs de suscripción en Oracle por lotes de 900. Lee el plan histórico, no el actual. Deduplica perfiles dentro de cada grupo plan/tipo al fusionar conjuntos.
5. Mongo se guarda como BSON Date UTC y la consulta de consumo convierte fechas civiles de Bogotá a instantes UTC. Billing guarda Oracle `TIMESTAMP` sin zona como fecha-hora UTC; ingresos hoy envía medianoches locales sin convertirlas a UTC. Los datos existentes no deben transformarse masivamente.
6. Los informes no tienen gráficas ni indicadores requeridos. Consumo presenta segundos como `hh:mm:ss`, pero no minutos; su CSV no tiene columna de minutos. La ausencia de referencias Oracle se conserva como fila `Sin plan histórico`, pero no hay indicador/aviso de inconsistencias.
7. El conjunto actual de pruebas no tiene clases específicas de `report`. La ejecución base `mvn -B test` terminó con BUILD SUCCESS: 195 pruebas, 0 fallos, 0 errores y 9 omitidas (6 pruebas Mongo sujetas a `CINE_CATALOG_TEST_URI` y 3 Oracle sujetas a `RUN_ORACLE_IT`).
8. Existe benchmark histórico de PostgreSQL y MongoDB. El script MongoDB genera 500.000 sesiones en `cineconecta_benchmark`; su evidencia del 2026-11-25 informa 173 ms frente a 44 ms y 500.000 frente a 10.290 documentos examinados. No se ha reproducido en esta auditoría. PostgreSQL no satisface el requisito de benchmark Oracle.
9. No hay cliente `mongosh` ni `sqlplus` disponible en PATH. Docker está instalado, pero el daemon no está activo. Los benchmarks locales aislados no pueden ejecutarse hasta disponer del motor local.
10. El PDF del MR es el diagrama original; los scripts implementan siete tablas (cinco principales y dos auxiliares), con restricciones CHECK, índices funcionales y secuencias adicionales en scripts separados. No existe un catálogo integral de objetos relacionales ni evidencia de lectura del diccionario de una instancia Oracle real.
11. `README.md` aún describe el repositorio como scaffold inicial. `docs/ia/uso-de-ia.md` conserva el formato de plantilla y no es una reflexión final completa del equipo.

## Matriz inicial de cumplimiento

| ID | Requisito / criterio | Estado inicial | Evidencia revisada | Archivos involucrados | Acción correctiva |
|---|---|---|---|---|---|
| ING-01 | Ingresos y planes consultados en Oracle | Parcial | Consulta JDBC agrega `PAYMENTS` y `SUBSCRIPTIONS` con `PLANS` | `report/PlanRevenueReportRepository.java`, `database/oracle/06_report_ingresos_y_suscripciones_por_plan.sql` | Mantener fuente real; probar contrato Oracle y manejo de fallos |
| ING-02 | Solo pagos válidos y correspondencia pago/suscripción | Parcial | FK existe; UK por suscripción solo está en diff local; conteo de suscripciones no verifica pago | `01_schema.sql`, `02_constraints.sql`, `PlanRevenueReportRepository.java`, `database/oracle/subscriptions/01_reglas_facturacion.sql` | Contar adquisiciones con `EXISTS` de pago; documentar semántica y dependencia de DDL de Santiago |
| ING-03 | Sin duplicidad por joins | Implementado en SQL; sin prueba específica | CTE agregadas por separado antes de unir por plan | `PlanRevenueReportRepository.java`, SQL de informe | Preservar forma; añadir caso de varias filas y prueba de equivalencia |
| ING-04 | Filtro inclusivo de fechas y rango inválido | Parcial | Controlador valida fechas; servicio usa fin exclusivo `hasta + 1`; Oracle recibe hora local | Controlador/servicio/repo de ingresos | Aplicar límites Bogotá → UTC; probar medianoche y día final |
| ING-05 | Sin resultados y planes sin contrataciones | Implementado en la consulta/vista | `LEFT JOIN` desde `PLANS`; plantilla contempla lista vacía | Repositorio y plantilla ingresos | Añadir pruebas de plan cero y catálogo vacío |
| ING-06 | COP legible y CSV filtrado coherente | Parcial | CSV UTF-8 y servicio compartido; página presenta `BigDecimal` sin formato COP | Controlador y plantilla ingresos, `ReportCsvExport.java` | Formato COP en pantalla; usar mismas filas y totales para tabla, gráficas y CSV |
| ING-07 | Gráficas e indicadores de ingresos | Pendiente | No hay componente de visualización | Plantilla ingresos | Barras de ingresos/suscripciones y cuatro indicadores, derivados de filas reales |
| CON-01 | Agregar Mongo y atribuir plan histórico de Oracle | Implementado en código; sin prueba de informe | Agregación Mongo por suscripción/tipo, búsqueda Oracle por lotes de 900, `subscriptionId` | Servicio/repositorios de consumo | Añadir pruebas unitarias e integración aislada; conservar el contrato por lotes |
| CON-02 | Minutos vistos, manteniendo segundos internos | Parcial | Segundos acumulados y `hh:mm:ss`; sin minutos explícitos ni CSV de minutos | DTO, servicio, plantilla y controlador consumo | Exponer minutos derivados de segundos y añadirlos a vista/CSV |
| CON-03 | Perfiles distintos por grupo y globales | Parcial | `addToSet(profileId)` en Mongo y `Set` al unir grupos; no hay KPI global | Repositorio/servicio/DTO consumo | Probar duplicados entre sesiones, suscripciones, tipos y grupos; calcular unión global |
| CON-04 | Películas, episodios como series y documentales | Implementado en contrato | Snapshot `contentTypeSnapshot`, episodios guardan tipo `series` | Playback y agregación consumo | Validar tipos y agrupación con fixtures representativos |
| CON-05 | Pausas/saltos no suman consumo | Implementado fuera del módulo | `WATCH` suma tiempo, `SEEK` cambia posición; pruebas de Playback existentes | `PlaybackService.java`, pruebas playback | No modificar playback; fijar contrato en documentos y prueba de informe |
| CON-06 | Referencias huérfanas visibles | Parcial | Fila `Sin plan histórico (suscripción N)` conserva consumo | Servicio/plantilla consumo | Mostrar conteo/aviso de anomalías; probar sin ocultar minutos ni grupos |
| CON-07 | Fechas coherentes y suscripciones históricas | Parcial | Mongo: UTC/Bogotá; Oracle: UTC en `TIMESTAMP` sin zona; informe Oracle no convierte zona | `application.yml`, Billing, informes y fixture Mongo | Unificar límites UTC sin cambiar datos almacenados; caso medianoche/cruce de día |
| CON-08 | Exportación consumo con minutos y filtros | Parcial | CSV reutiliza servicio, contiene segundos y perfiles, no minutos | Controller consumo y `ReportCsvExport.java` | Añadir minutos y pruebas de filtros/rango vacío |
| CON-09 | Gráficas e indicadores de consumo | Pendiente | No hay gráficas ni KPIs solicitados | Plantilla/DTO/servicio consumo | Barras agrupadas, distribución por tipo, perfiles por plan y KPIs globales |
| SEC-01 | Informes solo para administradores | Parcial | `/admin/**` protegido por ROLE_ADMIN; no hay pruebas específicas de endpoints de reportes | Configuración de seguridad, controladores, tests admin | Pruebas no autenticado, usuario normal y administrador; no tocar la autenticación de Aponza |
| PERF-ORA-01 | Benchmark real de Oracle antes/después | Pendiente crítico | Evidencia solo PostgreSQL; no existe `04_indexes.sql`/`05_benchmark.sql` equivalente | `database/oracle`, documentación benchmark | Preparar scripts/data aislados, plan/estadísticas y medición reproducible en Oracle local |
| PERF-MONGO-01 | Reproducir benchmark Mongo con `executionStats` | Parcial | Script aislado 500k y evidencia histórica 2026-11-25, sin réplica actual | `database/mongodb/benchmark/*`, `docs/evidencias/reproduccion-actividad.md` | Ejecutar local, guardar explain JSON, tiempos, conteos, equivalencia y gráfica |
| MR-01 | Modelo relacional actualizado al DDL | Parcial | PDF original frente a `01_schema.sql` + `02_constraints.sql` | `docs/modelos/modelo-relacional.pdf`, `database/oracle/*.sql` | Publicar modelo equivalente actualizado, restricciones reales y deltas explícitos |
| CAT-01 | Catálogo completo de objetos Oracle verificable | Pendiente | DDL disperso; no hay inventario unificado; `07_least_privilege_grants.sql` solo declara privilegios | `database/oracle/*`, futura documentación/catálogo SQL | Inventariar tablas/columnas/llaves/check/index/sequence/privilegios; marcar categorías ausentes y consultar diccionario al tener Oracle |
| DAT-01 | Semillas con histórico y casos deterministas para informes | Parcial | Oracle tiene planes y suscripciones 8–10; Mongo tiene diez sesiones, tres tipos y planes 1/2/3 | Seeds Oracle/Mongo y tests | Crear fixtures aislados con resultados esperados, fechas frontera y perfil duplicado; no cambiar seeds compartidos sin necesidad |
| TEST-01 | Pruebas de informes, CSV, fechas, errores y seguridad | Pendiente | No hay pruebas `report`; 195 pruebas base pasan, 9 integración omitidas | `src/test/.../report`, evidencia de pruebas | Añadir pruebas unitarias/MVC y de integración con motores aislados |
| DOC-01 | Especificación, trazabilidad y documentación final | Parcial | README desactualizado, IA plantilla, evidencia histórica dispersa | `README.md`, `docs/` | Crear esta especificación, matriz final, catálogo, guías y evidencia honesta |
| QA-01 | Compilar, no introducir regresiones, `git diff --check` | En progreso | Línea base pasa; cambios de trabajo ajenos preexistentes | Repositorio completo | Repetir suites, revisar diff limitado a archivos propios y mantener archivos ajenos intactos |

## Fuera de alcance directo / contratos de integración

- **Santiago Florez Solarte (Oracle y facturación):** confirmar e integrar la restricción única de pago por suscripción que hoy está solo en el árbol local; entregar el script no vacío de reglas `CC_SUBSCRIPTIONS_SEQ`, `CC_PAYMENTS_SEQ`, referencia única y duración de 30 días. Criterio: `02_verificar_estructura.sql` pasa en esquema aislado y una suscripción confirmada tiene un solo pago.
- **Juan David Fajardo (playback y fechas de sesión):** mantener contrato `startedAt` como instante UTC BSON y persistir `subscriptionId` vigente al iniciar. Criterio: una sesión iniciada cerca de medianoche se filtra según día civil `America/Bogota` y conserva su plan histórico; `WATCH` suma tiempo reproducido y `SEEK` solo mueve posición.
- **Johan David Mora Guzman (MongoDB):** el benchmark debe correrse en base/instancia local aislada, nunca Atlas compartido. No se tocarán sus validadores/catalogo.
- **Juan José Aponza (frontend y autenticación de clientes):** los informes siguen en Thymeleaf y bajo seguridad administrativa; no se cambiará React, sesión cliente ni contratos del API.

## Estado de acceso externo

`mvn -B test` sí es ejecutable localmente. Para datos reales Oracle/Mongo se requiere habilitar infraestructura local aislada: actualmente el daemon Docker no responde, y no hay `sqlplus`/`mongosh` en PATH. La integración con el esquema compartido del curso y MongoDB Atlas no se usará para experimentos destructivos ni benchmarks.
