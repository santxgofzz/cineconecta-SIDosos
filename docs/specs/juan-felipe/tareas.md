# Tareas y estado de implementación

| ID | Tarea | Responsable | Criterio de salida | Estado |
|---|---|---|---|---|
| T-01 | Límites Oracle de ingresos basados en días Bogotá y UTC | Juan Felipe | Rango semiabierto convertido; prueba verifica 05:00 UTC en los límites de noviembre | Implementada; tests unitarios/MVC |
| T-02 | Evitar fanout y contar adquisiciones con pago asociado | Juan Felipe | Agregaciones CTE separadas y condición `EXISTS`; caso sin pagos documentado | Implementada; lectura Oracle real verificó 0 pagos huérfanos y 0 suscripciones con pago múltiple en el período |
| T-03 | Indicadores, COP, barras y CSV de ingresos | Juan Felipe | Un único informe para filas/indicadores/gráficas/CSV; cero actividades visible | Implementada; servicio y vista con Oracle real; CSV cubierto por MVC/unit tests |
| T-04 | Agregación de consumo, minutos, plan histórico y perfiles | Juan Felipe | Mongo agrupa por suscripción/tipo; Oracle resuelve IDs en lotes de 900; CSV/minutos | Implementada; lectura real pre-merge encontró 2 referencias sin plan; árbol integrado pendiente de revalidar por configuración |
| T-05 | Presentación administrativa adaptativa | Juan Felipe | Barras horizontales, KPIs, tablas, filtros, carga/error/vacío | Implementada; capturas previas estáticas; sesión administrativa real tras el merge pendiente |
| T-06 | Pruebas de informes, CSV, filtros y autorización | Juan Felipe | Servicios/repositorio/controladores con casos deterministas | 14 pruebas unitarias/MVC pasan; suite integrada 249/0/0/20; los 3 tests Oracle+Mongo opt-in actuales, incluida la comparación CSV, quedaron omitidos porque el proceso no tiene Atlas/shared activo |
| T-07 | Benchmark Oracle real, aislado | Juan Felipe | Mismo SQL, 200k suscripciones/pagos, DBMS_XPLAN, 5 mediciones, resultado equivalente | Ejecutado; 70→60 ms mediana, planes estimados; `DISPLAY_CURSOR` limitado por privilegios V$ |
| T-08 | Benchmark MongoDB aislado | Juan Felipe | 500k sesiones, explain JSON, métricas antes/después, equivalencia exacta y bordes horarios | Dos corridas ejecutadas; explain 321→62 y 158→40 ms; docs -97,94%; fixture temporal exacta |
| T-09 | Modelo relacional y catálogo | Juan Felipe | Modelo Markdown basado en DDL; inventario explícito y consulta de diccionario | Modelo actualizado al DDL integrado; el catálogo real post-develop pasó 1/1 y confirmó que el esquema Oracle aún no está alineado; evidencia histórica y actual separadas |
| T-10 | README, requisitos, decisiones, IA y evidencias | Juan Felipe | Documentación separa evidencia real, mocks e históricos | README, reflexión IA, matrices funcional/NR/rúbrica, logs, JSON y capturas; faltan confirmaciones externas |
| T-11 | Integridad de fechas del seed de facturación | Santiago (dependencia) | Confirmar UTC frente a medianoche Bogotá y alinear seed/comentario | DDL de develop normaliza PROFILES; auditoría de Santiago está en scripts; confirmar el esquema Oracle compartido |

## Restricciones y límites

- Mantener Thymeleaf y acotar UI/Java a reportes. Los cambios en el fragmento de
  catálogo solo registran CSS namespaced de informes.
- No editar la semilla Oracle compartida, Playback, frontend React, ni la
  restricción única preexistente de `database/oracle/01_schema.sql`.
- No imprimir credenciales de `.env` ni usar Oracle/MongoDB compartidos para
  benchmarks.
- Las pruebas MVC/unitarias no cuentan como integración real.
- Los cambios locales preexistentes en `database/oracle/01_schema.sql` y
  `frontend/package-lock.json` quedan fuera de staging y de los commits propios.
