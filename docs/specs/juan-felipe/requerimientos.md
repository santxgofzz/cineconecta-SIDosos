# Especificación de requisitos y aceptación

## Ingresos por plan

1. Consultar `PLANS`, `SUBSCRIPTIONS` y `PAYMENTS` en Oracle.
2. Devolver todos los planes, incluso con cero ingresos/adquisiciones.
3. Ingresos = suma de `PAYMENTS.amount` para pagos registrados en el intervalo; la fila de pago es la evidencia disponible de pago aprobado, pues el esquema no tiene estado de pago.
4. Adquisiciones = suscripciones con `startsAt` en el intervalo y pago asociado, comprobado con `EXISTS` para no multiplicar conteos ni depender de un join con fanout.
5. Filtrar por fecha local inclusiva desde/hasta y ejecutar Oracle con rango UTC semiabierto `[desde, hasta+1 día)`.
6. Mostrar nombre del plan, COP, cantidad adquirida, totales, cuatro KPIs solicitados y dos gráficos. Tabla, KPIs, gráficos y CSV deben partir de las mismas filas calculadas por el servicio.
7. Aceptación: rango inválido se rechaza; día final completo se incluye; rango sin pagos devuelve filas de planes con cero; catálogo vacío muestra estado vacío; exportación contiene filtro y totales correctos.

## Consumo por plan histórico y tipo

1. Filtrar `viewing_sessions.startedAt` como BSON Date UTC mediante los límites del día civil `America/Bogota` convertidos a `[inicioUTC, finUTC)`.
2. Sumar `watchedSeconds` en Mongo por `subscriptionId` y `contentTypeSnapshot`; el tiempo interno permanece entero en segundos.
3. Resolver `subscriptionId -> SUBSCRIPTIONS -> PLANS` en Oracle en lotes menores que 1.000 IDs; el plan es el asociado a esa suscripción histórica.
4. Agrupar filas por plan histórico y tipo; episodios se reportan bajo `series`. Perfiles por grupo son distintos aun con varias sesiones. KPI global usa unión de perfiles distintos y no la suma de grupos.
5. Mostrar minutos derivados de segundos (precisión explícita), rango, KPIs, barras agrupadas por plan/tipo, distribución por tipo y perfiles por plan. CSV exporta las mismas filas y minutos.
6. Referencia Oracle ausente no se descarta: fila legible marcada como inconsistencia y aviso con conteo. Caídas Oracle/Mongo no se presentan como informe vacío exitoso.
7. Aceptación: cubre sin datos, tipo desconocido, sesiones de medianoche/cruce de día, perfiles repetidos, cuenta con cambio histórico de plan, sesión pausada/salto, IDs huérfanos, rango inválido y CSV.

## Rendimiento

- **Oracle:** misma consulta del informe, mismos parámetros, misma base y dataset aislados antes/después. Guardar conteos, resultados de consulta, planes (`DBMS_XPLAN` si está disponible), lecturas/filas y múltiples tiempos. Índices candidatos con justificación y orden de columnas; sin forzar mejora.
- **MongoDB:** reproducir script en base aislada, obtener explain `executionStats` antes/después, tiempos, `totalDocsExamined`, `totalKeysExamined`, resultados/grupos y planes JSON completos. El volumen reproducido se declara; los 500k/173→44 ms históricos no se presentan como réplica.

## Modelo, catálogo y documentación

- Modelo basado en los siete objetos tabulares DDL (cinco principales y dos catálogos auxiliares), con campos, tipos Oracle, nullabilidad, PK/FK/UNIQUE/CHECK y cardinalidades exactas.
- Diferenciar DDL versionado de cambios locales sin confirmar y de objetos que solo se proponen/no se crean.
- Catálogo con nombre, tipo, propósito, definición resumida, relación, regla soportada, archivo y evidencia. Marcar vistas, triggers, procedimientos, funciones/roles ausentes si aplica.
- README orienta la ejecución; documentos IA y de rúbrica no atribuyen trabajo de otros sin evidencia.
