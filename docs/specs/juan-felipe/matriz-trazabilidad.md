# Matriz de trazabilidad actualizada — Juan Felipe

Los estados reflejan lo comprobado en esta rama. “Implementado” no equivale a
integración verificada contra una base compartida; no se inventan puntuaciones
de rúbrica.

| ID | Requisito/criterio | Rúbrica relacionada | Implementación | Prueba/evidencia | Estado |
|---|---|---|---|---|---|
| ING-01 | Consultar planes/pagos reales; conservar planes sin actividad | Aplicación/integración (10%), Oracle (5%) | CTE separadas, JOINs por PK y outer joins | `PlanRevenueReportOracleIntegrationTest` en Oracle del curso; consulta `USER_*` | Consulta real verificada; estado de constraints documentado |
| ING-02 | Sumar pagos registrados válidos y asociar suscripciones | Aplicación/integración | Suma por paidAt; EXISTS de pago por adquisición; esquema no tiene estado de pago | Test SQL y consulta Oracle real; cero huérfanos y pagos múltiples en noviembre | 3 planes, COP 69.900, 1 adquisición; no hay estado transaccional en el esquema |
| ING-03 | Evitar fanout y duplicidad | Consultas/índices (5%) | Agregaciones independientes por plan antes del join | PlanRevenueReportRepositoryContractTest | Implementado |
| ING-04 | Filtrar rango inclusivo local y manejar última fecha/vacío | Aplicación | Desde/hasta Bogotá a [UTC,UTC) y LocalDate.MAX inválido | ServiceTest; MVC invalid filters | Implementado con tests unitarios |
| ING-05 | COP, nombre, cantidad, totales y top KPIs | Aplicación | DTO calculado desde filas Oracle | ServiceTest, ControllerTest | Implementado con fixtures |
| ING-06 | Gráficas y tabla consistentes con mismos resultados | Interfaz/admin | Barras horizontales Thymeleaf/CSS, modelo PlanRevenueReport | Render MVC y captura real | Implementado; ver `output/playwright/ingresos-por-plan-real.png` |
| ING-07 | CSV filtrado con valores/totales | Aplicación | Misma consulta/servicio, export UTF-8 con totales | ControllerTest | Implementado con mock |
| CON-01 | Mongo agrega sesiones por subscriptionId/tipo | Persistencia poliglota (10%) | match UTC, group/count/sum/addToSet | Benchmark local 500k y lectura Atlas real de noviembre | Pipeline medida en Mongo real local y ejecutada con datos Atlas; dos referencias quedan visibles sin plan Oracle |
| CON-02 | Integrar a plan histórico Oracle | Aplicación/integración (10%) | IDs únicos por lote máximo 900; no consulta plan actual | Test poliglota real Mongo+Oracle, noviembre 2026 | Join histórico real ejecutado; 2 suscripciones sin coincidencia Oracle quedan reportadas |
| CON-03 | Películas/series/documentales y episodios como series | Persistencia poliglota | contentTypeSnapshot de sesión | Test unitario y fixture esperado | Implementado; dependiente del contrato Playback |
| CON-04 | Minutos derivados de segundos | Aplicación/admin | BigDecimal a dos decimales; segundos exactos se conservan | Service y MVC/CSV tests | Implementado |
| CON-05 | Perfiles únicos por grupo/plan y global | Aplicación | Unión de IDs sin sumar grupos | ServiceTest (perfil repetido entre planes) | Implementado |
| CON-06 | Sesión pausada/salto no agrega segundos de posición | Persistencia poliglota (10%) | Informe suma watchedSeconds persistido por Playback | Revisión código Playback; su lógica tiene pruebas propias | Contrato verificado en código, no cambiado por esta parte |
| CON-07 | IDs históricos inexistentes visibles | Integración | Fila “Sin plan histórico” y aviso | Test Mongo+Oracle real reportó 2 suscripciones sin correspondencia | Implementado; reconciliación de los datos corresponde a Fajardo/Santiago |
| CON-08 | Fecha local consistente Mongo/Oracle | Aplicación/integración | America/Bogota y UTC semiabierto en ambos repositorios | Tests de servicio, predicados BSON y fixture Mongo aislada para inicio/fin y cruce de medianoche; lectura Oracle real de noviembre | Límites verificados en Mongo local y Oracle real; no se escribieron sesiones en Atlas |
| CON-09 | CSV y gráficas dinámicas | Aplicación/admin | Todos alimentados por ConsumptionReport | Tests MVC de vistas/CSV | Implementado con mocks |
| SEC-01 | Reportes/CSV solo para admin, errores genéricos | Seguridad (5%) | Rutas /admin y cadena AdminSecurityConfig | AdministrativeReportsControllerTest | Autorización verificada con MockMvc; capturas son render de prueba, no login E2E |
| PERF-ORA-01 | Benchmark de Oracle antes/después | Optimización (5%) | Runner de 200k, query real, índices justificados, planes estimados, 5 muestras, comparación | JSON/log `oracle-results-20261129-193602` | Ejecutado; mediana 70→60 ms (-14,29%), resultados equivalentes; cursor real limitado por V$SESSION |
| PERF-MONGO-01 | Benchmark Mongo antes/después y explain JSON | Optimización (5%) | Runner aislado de 500k, explain completo, métricas/equivalencia y fixture temporal | JSON/log `mongodb-plans-20261129-191854` y `mongodb-plans-20261129-210545` | Dos corridas guardadas; segunda explain 158→40 ms, mediana 246→82 ms, docs -97,94%; equivalencia y fixture de límites correctas |
| MR-01 | Modelo actualizado de 7 tablas y constraints | Modelo relacional (5%) | Modelo Markdown con tipos, nulabilidad y cardinalidades, más snapshot Oracle | DDL y consulta `USER_*` de 2026-11-29 | 7 tablas CineConecta verificadas; checks de negocio e índices funcionales del DDL no están desplegados |
| CAT-01 | Inventario de tablas/constraints/indexes/sequences/grants | Integración (10%) | Catálogo documental y query/test de solo lectura `USER_*`/`ALL_*` | `catalogo-esquema-20261129.md` y test opt-in | Verificado; 15 tablas totales, 8 ajenas; secuencias visibles fuera del esquema y sin sinónimos observados |
| QA-01 | Pruebas e integridad final | General | Suite y pruebas optativas contra motores reales | `mvn -B test`, `npm.cmd run build`, `pruebas.md` | 249/0/0/20 y build React; 3 integraciones poliglotas actuales omitidas sin Atlas/shared; resultados reales anteriores son históricos |
| DOC-01 | Consolidar docs, decisión y trazabilidad | General | README, modelos, catálogo, specs, evidencia, reflexión IA | Git diff, logs, JSON, capturas y revalidación post-develop | Documentación integrada; faltan referencias históricas confirmadas y sesión administrativa real |

## Restricciones de atribución

- Rúbrica oficial revisada en `docs/rubrica/proyecto-Eval3.pdf`; la matriz no
  afirma una nota ni un porcentaje obtenido.
- El diff local `PAYMENTS_SUBS_UK` está preservado en stash. `develop` implementa la regla equivalente `UK_CC_PAY_SUB` en el script de facturación; no se debe restaurar como segunda restricción sin revisión de Santiago.
- La semilla integrada usa IDs 8/9/10 coincidentes entre Oracle y Mongo, con sesiones dentro de sus vigencias. Las dos referencias históricas del Atlas siguen pendientes de confirmar.
- Los informes de ingresos y consumo se ejecutaron en modo de solo lectura
  contra Oracle real y MongoDB Atlas, con creación de índices desactivada. El
  período de consumo real produjo 2 referencias `subscriptionId` sin
  resolución en Oracle; se conservan en el informe y deben reconciliarse por
  Fajardo/Santiago. El snapshot del diccionario además revela que faltan
  constraints/indexes definidos en scripts y que las secuencias app son externas
  al esquema actual. El benchmark Oracle tiene planes estimados; el cursor real
  está limitado por privilegios V$. Las capturas de informes reales están en
  `output/playwright/`; Quality Gate no cerrado por las dependencias de datos y
  DDL compartido aún no resueltas.

## Revalidación después de integrar `origin/develop`

- Oracle remoto con perfil `shared`: el test real de ingresos pasó 1/1 y volvió
  a confirmar 3 planes, COP 69.900, 1 adquisición y cero pagos huérfanos o
  múltiples. El test de catálogo pasó 1/1 en modo read-only.
- El catálogo posterior a develop encontró 30 columnas en las siete tablas
  CineConecta; `PROFILES` desplegado conserva dos columnas redundantes. También
  faltan los checks funcionales, constraints de pagos e índices funcionales del
  DDL integrado. La evidencia está en
  `docs/evidencias/oracle/catalogo-post-develop-20261129.md`.
- `develop` contiene el ajuste de JDBC de Fajardo a UTC y los scripts de
  integridad de Santiago, pero la consulta no acredita que se hayan conciliado
  las dos referencias históricas de Playback ni que el DDL de Santiago esté
  desplegado.
- URI Atlas y sesión admin real no disponibles en el entorno actual. Por eso
  siguen pendientes los tres tests poliglotas, la comparación real de CSV y la
  interacción de gráficas/filtros/descargas en navegador.
