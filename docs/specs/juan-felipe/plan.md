# Plan de implementación SDD

## Etapas y criterios de salida

| Etapa | Requisito | Criterio verificable | Estado |
|---|---|---|---|
| 0. Auditoría | Enunciado, rúbrica, git, fuentes, pruebas y benchmarks revisados | Matriz inicial con hallazgos y propietarios | Completa |
| 1. Ingresos | Pago válido, no fanout, COP, límites UTC, CSV | Servicio/controlador/SQL y tests de cálculos/fecha/CSV | Pendiente |
| 2. Consumo | Plan histórico, perfiles únicos, minutos, huérfanos | Servicio/DTO/repos y tests; lote Oracle <1000 | Pendiente |
| 3. Presentación | Gráficas, KPIs y estados accesibles/responsivos | Ambas vistas usan las mismas filas del informe/CSV | Pendiente |
| 4. Seguridad/pruebas | Autorización y errores | Tests MVC autenticado, anónimo, no admin y admin | Pendiente |
| 5. Oracle benchmark | Medición Oracle auténtica e aislada | Scripts reproducibles, plan, lecturas/tiempos y resultados equivalentes | Bloqueo de infraestructura local |
| 6. Mongo benchmark | Reproducción local aislada | Explain JSON, conteos, latencias y comparativo actual | Bloqueo de infraestructura local |
| 7. Modelo/catálogo | Documentar DDL real y deltas | Modelo actualizado, catálogo y consulta de diccionario | Pendiente |
| 8. Cierre | Documentación, evidencia y Quality Gate | Suite, `git diff --check`, revisión de archivos propios y matriz final | Pendiente |

## Restricciones de ejecución

- Mantener Thymeleaf y trabajar dentro de `report`, documentos de Juan Felipe y scripts de benchmark aislados.
- No editar `frontend/`, playback, seguridad general, ni DDL del equipo sin contrato del responsable.
- No leer ni imprimir secretos de `.env`; no consultar el esquema Oracle compartido ni Atlas para benchmark.
- No declarar integración real a partir de mocks; separar pruebas unitarias, MVC, Mongo local y Oracle local.
- Los archivos locales ya modificados en `database/oracle/01_schema.sql` y `frontend/package-lock.json` se dejan intactos y fuera de staging.
