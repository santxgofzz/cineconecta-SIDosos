# Registro de evidencias

| Evidencia | Fecha | Fuente/volumen | Ubicación | Estado |
|---|---|---|---|---|
| Auditoría inicial y cumplimiento | 2026-11-29 | Enunciado, rúbrica, código y Git | diagnostico-inicial.md, commit e3aa8f8 | Revisado antes de cambios |
| Suite base | 2026-11-29 | 195 pruebas, 9 omitidas | Diagnóstico inicial y reporte Surefire local | BUILD SUCCESS |
| Suite completa posterior | 2026-11-29 | 209 pruebas, 9 omitidas | pruebas.md, target/surefire-reports | BUILD SUCCESS; 0 fallos |
| Tests de informes | 2026-11-29 | 14 unitarias/MVC con mocks | src/test/java/.../report, pruebas.md | 0 fallos; no integra motores |
| Dataset con resultado esperado | 2026-11-29 | 10 sesiones y 3 suscripciones de fixture | datos-sinteticos-esperados.md | Cálculo manual reproducible; seed UTC discrepante documentado |
| Benchmark PostgreSQL | 2026-11-25 | 250k suscripciones/500k pagos | database/benchmark/measurements-local.md | Histórica; complementaria |
| Benchmark Mongo previo | 2026-11-25 | 500k sesiones | database/benchmark/measurements-local.md | Histórica; no se declara reproducida |
| Benchmark Oracle de esta rama | — | Runner 200k cuentas/suscripciones/pagos | database/oracle/benchmark/ | Script listo; sin ejecución, Docker Desktop detenido |
| Benchmark Mongo de esta rama | — | Runner 500k sesiones aisladas | database/mongodb/benchmark/ | Script listo; sin ejecución, Docker Desktop detenido |
| Modelo/catálogo relacional | 2026-11-29 | DDL versionado/local identificado | docs/modelos/modelo-relacional-implementado.md y catalogo-relacional.md | Derivado de scripts; diccionario Oracle real pendiente |
| Gráfica comparativa antes/después | — | JSON generados por ambos runners | database/benchmark/render_comparison.ps1 | No generada; requiere mediciones reales |
| Modelo visual de informes | — | Rutas protegidas y vistas Thymeleaf | Tests MockMvc | Sin captura con base real/navegador |

No incluir archivos .env, variables de CI ni credenciales en los logs/artefactos.
