# Tareas y decisiones pendientes

| ID | Tarea | Responsable | Criterio | Estado |
|---|---|---|---|---|
| T-01 | Rehacer límites Oracle de ingresos con UTC a partir de Bogotá | Juan Felipe | `TIMESTAMP` UTC wall-clock y pruebas de 00:00 Bogotá | Pendiente |
| T-02 | Contar suscripciones pagadas con `EXISTS`; conservar CTE anti-fanout | Juan Felipe | No sumar suscripciones sin pago; no duplicar por pagos | Pendiente |
| T-03 | Completar DTO/indicadores de ingresos y COP | Juan Felipe | Tabla, dos gráficos, cuatro KPIs y CSV del mismo servicio | Pendiente |
| T-04 | Añadir minutos, unión global de perfiles y anomalías huérfanas | Juan Felipe | Tests deterministas por plan/tipo y globales | Pendiente |
| T-05 | Crear dos presentaciones gráficas administrativas adaptables | Juan Felipe | Gráficas responden al rango y marcan unidades | Pendiente |
| T-06 | Añadir tests de servicio, controller, CSV y autorización | Juan Felipe | Casos de la especificación cubiertos | Pendiente |
| T-07 | Preparar/reproducir benchmark real de Oracle en esquema aislado | Juan Felipe + acceso local | Mismos datos/consulta; plan y mediciones | Bloqueado por Docker inactivo y falta de SQL*Plus |
| T-08 | Reproducir benchmark MongoDB de 500k en motor local | Juan Felipe + acceso local | Misma pipeline y JSON de explain antes/después | Bloqueado por Docker inactivo y falta de mongosh |
| T-09 | Actualizar MR y catálogo relacional | Juan Felipe | Incluye objetos reales de scripts y límites de evidencia | Pendiente |
| T-10 | Consolidar README, guía, matrices, reflexión IA y evidencia final | Juan Felipe + equipo para reflexión común | No atribuir aportes de otros sin evidencia | Pendiente |
