# Matriz de trazabilidad actualizada — Juan Felipe

Los estados reflejan lo comprobado en esta rama. “Implementado” no equivale a
integración verificada contra una base compartida; no se inventan puntuaciones
de rúbrica.

| ID | Requisito/criterio | Rúbrica relacionada | Implementación | Prueba/evidencia | Estado |
|---|---|---|---|---|---|
| ING-01 | Consultar planes/pagos reales; conservar planes sin actividad | Aplicación/integración (10%), Oracle (5%) | CTE separadas, JOINs por PK y outer joins | Contrato SQL unitario; conexión real pendiente | Implementado, Oracle no comprobado |
| ING-02 | Sumar pagos registrados válidos y asociar suscripciones | Aplicación/integración | Suma por paidAt; EXISTS de pago por adquisición; esquema no tiene estado de pago | Prueba de query contract; fixture esperado | Implementado; sin prueba Oracle |
| ING-03 | Evitar fanout y duplicidad | Consultas/índices (5%) | Agregaciones independientes por plan antes del join | PlanRevenueReportRepositoryContractTest | Implementado |
| ING-04 | Filtrar rango inclusivo local y manejar última fecha/vacío | Aplicación | Desde/hasta Bogotá a [UTC,UTC) y LocalDate.MAX inválido | ServiceTest; MVC invalid filters | Implementado con tests unitarios |
| ING-05 | COP, nombre, cantidad, totales y top KPIs | Aplicación | DTO calculado desde filas Oracle | ServiceTest, ControllerTest | Implementado con fixtures |
| ING-06 | Gráficas y tabla consistentes con mismos resultados | Interfaz/admin | Barras horizontales Thymeleaf/CSS, modelo PlanRevenueReport | Render MVC | Implementado; captura visual real pendiente |
| ING-07 | CSV filtrado con valores/totales | Aplicación | Misma consulta/servicio, export UTF-8 con totales | ControllerTest | Implementado con mock |
| CON-01 | Mongo agrega sesiones por subscriptionId/tipo | Persistencia poliglota (10%) | match UTC, group/count/sum/addToSet | Reproducción aislada 500k; COLLSCAN/IXSCAN y equivalencia | Pipeline medida en Mongo real local; endpoint integrado pendiente |
| CON-02 | Integrar a plan histórico Oracle | Aplicación/integración (10%) | IDs únicos por lote máximo 900; no consulta plan actual | ConsumptionServiceTest (900+1) | Implementado; Oracle real pendiente |
| CON-03 | Películas/series/documentales y episodios como series | Persistencia poliglota | contentTypeSnapshot de sesión | Test unitario y fixture esperado | Implementado; dependiente del contrato Playback |
| CON-04 | Minutos derivados de segundos | Aplicación/admin | BigDecimal a dos decimales; segundos exactos se conservan | Service y MVC/CSV tests | Implementado |
| CON-05 | Perfiles únicos por grupo/plan y global | Aplicación | Unión de IDs sin sumar grupos | ServiceTest (perfil repetido entre planes) | Implementado |
| CON-06 | Sesión pausada/salto no agrega segundos de posición | Persistencia poliglota (10%) | Informe suma watchedSeconds persistido por Playback | Revisión código Playback; su lógica tiene pruebas propias | Contrato verificado en código, no cambiado por esta parte |
| CON-07 | IDs históricos inexistentes visibles | Integración | Fila “Sin plan histórico” y aviso | ConsumptionServiceTest | Implementado con mock Oracle |
| CON-08 | Fecha local consistente Mongo/Oracle | Aplicación/integración | America/Bogota y UTC semiabierto en ambos repositorios | ServiceTests límites 05:00Z | Implementado; prueba real de motores pendiente |
| CON-09 | CSV y gráficas dinámicas | Aplicación/admin | Todos alimentados por ConsumptionReport | Tests MVC de vistas/CSV | Implementado con mocks |
| SEC-01 | Reportes/CSV solo para admin, errores genéricos | Seguridad (5%) | Rutas /admin y cadena AdminSecurityConfig | AdministrativeReportsControllerTest | Tests MVC pasan; sin prueba navegador |
| PERF-ORA-01 | Benchmark de Oracle antes/después | Optimización (5%) | Runner de 200k, query real, índices justificados, planes estimados, 5 muestras, comparación | JSON/log `oracle-results-20261129-193602` | Ejecutado; mediana 70→60 ms (-14,29%), resultados equivalentes; cursor real limitado por V$SESSION |
| PERF-MONGO-01 | Benchmark Mongo antes/después y explain JSON | Optimización (5%) | Runner aislado de 500k, explain completo, métricas/equivalencia | JSON/log `mongodb-plans-20261129-191854` | Ejecutado; 321→62 ms, mediana 434→127 ms, docs -97,94%; equivalente |
| MR-01 | Modelo actualizado de 7 tablas y constraints | Modelo relacional (5%) | Modelo en Markdown con tipos, nulabilidad y cardinalidades | Contraste con 01/02_schema SQL; Oracle dictionary pendiente | Documentado desde scripts |
| CAT-01 | Inventario de tablas/constraints/indexes/sequences/grants | Integración (10%) | Catálogo explícito + script solo lectura USER_* | DDL, SQL catalog query | DDL revisado; estado real de Oracle pendiente |
| QA-01 | Pruebas e integridad final | General | 14 pruebas nuevas; suite completa 209/0/0/9 | mvn -B test | BUILD SUCCESS; 9 tests de DB omitidos |
| DOC-01 | Consolidar docs, decisión y trazabilidad | General | README, modelos, catálogo, specs, evidencia, reflexión IA | Git diff, logs y JSON reproducibles | Implementado; captura visual, consulta real de informes y diccionario Oracle pendientes |

## Restricciones de atribución

- Rúbrica oficial revisada en `docs/rubrica/proyecto-Eval3.pdf`; la matriz no
  afirma una nota ni un porcentaje obtenido.
- La restricción `PAYMENTS_SUBS_UK` en el archivo Oracle es una edición local
  preexistente y no está incluida en nuestros commits.
- La discrepancia horaria de la semilla se documentó para Santiago. No se
  modificó su archivo de seed.
- El backend validó el esquema del Oracle del curso al arrancar, pero no se
  ejecutó el informe real; MongoDB Atlas no se alcanzó porque el `.env` local
  apuntaba a `localhost:27017`. El benchmark Oracle tiene planes estimados; el
  cursor real está limitado por privilegios V$. La captura visual y el
  diccionario Oracle siguen pendientes; Quality Gate no cerrado.
