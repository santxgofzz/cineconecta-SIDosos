# Matriz de trazabilidad de Juan Felipe

La matriz completa de estado inicial y archivos se encuentra en [diagnostico-inicial.md](diagnostico-inicial.md). Este documento se actualizará durante cada etapa para enlazar requisito → implementación → prueba → evidencia → rúbrica.

| Requisito | Rúbrica oficial | Implementación | Prueba/evidencia | Estado final |
|---|---|---|---|---|
| ING-01 a ING-07 | Aplicación/integración (10%), consultas/índices (5%) | Pendiente de completar | Pendiente | Pendiente |
| CON-01 a CON-09 | Aplicación/integración (10%), persistencia poliglota (10%) | Parcial inicial | Pendiente | Pendiente |
| SEC-01 | Seguridad y acceso (5%) | `/admin/**` protege la cadena; cobertura de informes pendiente | Tests admin | Pendiente |
| PERF-ORA-01 | Optimización (5%) | Pendiente | Requiere Oracle local aislado | Pendiente |
| PERF-MONGO-01 | Optimización (5%) | Script + evidencia histórica, réplica actual pendiente | Requiere Mongo local aislado | Pendiente |
| MR-01/CAT-01 | Relacional (5%), integración (10%) | DDL disperso; catálogo pendiente | Consulta de diccionario si se habilita Oracle | Pendiente |
| DOC-01/QA-01 | Todos | Línea base pasa; documentación final pendiente | 195 tests, 9 skip en línea base | Pendiente |
