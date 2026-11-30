# Registro de evidencias

| Evidencia | Fecha | Fuente/volumen | Ubicación | Estado |
|---|---|---|---|---|
| Auditoría inicial y cumplimiento | 2026-11-29 | Enunciado, rúbrica, código y Git | diagnostico-inicial.md, commit e3aa8f8 | Revisado antes de cambios |
| Suite base | 2026-11-29 | 195 pruebas, 9 omitidas | Diagnóstico inicial y reporte Surefire local | BUILD SUCCESS |
| Suite completa tras integrar develop | 2026-11-29 | 249 pruebas, 20 omitidas | `pruebas.md`, `target/surefire-reports` | BUILD SUCCESS; 0 fallos ni errores |
| Tests de informes | 2026-11-29 | 14 unitarias/MVC; 3 opt-in omitidos | `src/test/java/.../report`, `pruebas.md` | 14 pasaron; 3 integraciones del árbol integrado omitidas sin Atlas/shared |
| Dataset con resultado esperado | 2026-11-29 | 10 sesiones y 3 suscripciones de fixture | datos-sinteticos-esperados.md | Cálculo manual reproducible; seed UTC discrepante documentado |
| Benchmark PostgreSQL | 2026-11-25 | 250k suscripciones/500k pagos | database/benchmark/measurements-local.md | Histórica; complementaria |
| Benchmark Mongo previo | 2026-11-25 | 500k sesiones | database/benchmark/measurements-local.md | Histórica; no se declara reproducida |
| Benchmark Oracle de esta rama | 2026-11-29 | 200k cuentas/suscripciones/pagos | docs/evidencias/benchmarks/oracle-results-20261129-193602.json y log | Ejecutado; equivalencia OK; planes estimados disponibles, cursor real limitado por privilegios V$ |
| Benchmark Mongo de esta rama | 2026-11-29 | 500k sesiones aisladas | docs/evidencias/benchmarks/mongodb-plans-20261129-191854.json y log | Ejecutado; explain, métricas, resultados equivalentes |
| Repetición Mongo + límites horarios | 2026-11-29 | 500k sesiones y 6 sesiones sintéticas de borde, contenedor efímero | `mongodb-plans-20261129-210545.json`, `mongodb-boundary-20261129-210545.log` | Explain 158→40 ms; mediana 246→82 ms; docs -97,94%; equivalencia y fecha-límite correctas; logs se versionan |
| Modelo/catálogo relacional | 2026-11-29 | DDL y diccionario Oracle en solo lectura | docs/modelos/modelo-relacional-implementado.md, catalogo-relacional.md y `docs/evidencias/oracle/catalogo-esquema-20261129.md` | 7 tablas CineConecta verificadas; diferencias frente a scripts registradas |
| Gráfica comparativa antes/después | 2026-11-29 | JSON Oracle y segunda corrida Mongo | `docs/evidencias/benchmarks/comparacion-oracle-mongodb-20261129-210703.svg` | Generada desde resultados medidos |
| Conexión de motores | 2026-11-29 | Perfil shared; Hibernate `validate` | Log inicial y luego integraciones opt-in | Oracle conectó; el `.env` local inicial apuntaba Mongo a localhost; la integración posterior sí conectó con Atlas |
| Informe ingresos con Oracle real | 2026-11-29 | Oracle, período noviembre 2026 | `PlanRevenueReportOracleIntegrationTest`; `docs/evidencias/informes/integracion-real-20261129.md`; reejecución post-develop | 3 planes, COP 69.900, 1 adquisición, 0 pagos huérfanos/múltiples; test opt-in 1/1 aprobado |
| Informe poliglota con Atlas y Oracle | 2026-11-29 | Pruebas reales pre-merge; salida de noviembre 2026 | `integracion-real-20261129.md` | 10 grupos, 54 sesiones, 19.525 s, 6 perfiles, 2 referencias sin plan; árbol post-develop no revalidado porque `.env` no apunta a Atlas/shared |
| Catálogo real de objetos Oracle | 2026-11-29 | Vistas `USER_*`/`ALL_*`, sin filas de negocio | `RelationalObjectCatalogOracleIntegrationTest`; evidencias pre y post-develop bajo `docs/evidencias/oracle/` | Dos lecturas opt-in 1/1 aprobadas; post-develop confirma que el esquema compartido no tiene aplicado el DDL actual |
| Vista de ingresos real | 2026-11-29 | Oracle; noviembre 2026 | `output/playwright/ingresos-por-plan-real.png` | Render administrativo real; tabla, KPIs y barras coinciden |
| Vista poliglota real | 2026-11-29 | Atlas + Oracle; noviembre 2026 | `output/playwright/consumo-por-plan-real.png` | Render administrativo real; muestra filtros, KPIs, grupos, referencias pendientes y tabla |
| Vista poliglota móvil | 2026-11-29 | Atlas + Oracle; viewport 390 px | `output/playwright/consumo-por-plan-real-mobile.png` | Sin desbordamiento de página: viewport y documento 390 px; tabla con desplazamiento interno 370/672 px |
| Matriz de requisitos no funcionales | 2026-11-29 | Evidencia de informes y límites de alcance | `matriz-no-funcionales.md` | Estados y limitaciones explícitos |
| Revalidación post-develop | 2026-11-29 | Suite/build, Oracle real de solo lectura, perfil shared | `docs/evidencias/informes/revalidacion-post-develop-20261129.md` y `docs/evidencias/oracle/catalogo-post-develop-20261129.md` | 249/0/0/20, build y 2 tests Oracle 1/1; sin Atlas, CSV integrado ni sesión admin real |

Las capturas son PNG de páginas estáticas generadas a partir de las vistas
Thymeleaf renderizadas por Spring con datos de los motores reales. El detalle
del paso de render y sus límites está en `integracion-real-20261129.md`.

No incluir archivos .env, variables de CI ni credenciales en los logs/artefactos.
