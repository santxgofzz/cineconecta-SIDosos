# Resultados esperados de fixtures locales

Los cálculos siguientes se obtienen directamente de las filas de
`database/oracle/03_seed.sql` y las diez sesiones de
`database/mongodb/runtime/05_seed_consumption_demo.js`. No son mediciones de
una base real; sirven como valores de referencia para pruebas/semilla local.

## Ingresos Oracle: hallazgo de zona horaria pendiente del responsable del seed

El código de escritura de facturación convierte `Instant` a hora UTC antes de
persistir en las columnas `TIMESTAMP` sin zona. El reporte conserva ese contrato
y convierte los días locales de Bogotá a UTC antes de filtrar.

La semilla actual guarda los pagos de suscripciones 9 y 10 a las
`00:00:00` de Oracle, aunque sus comentarios los describen como inicio del día
local. Bajo el contrato UTC, ambas marcas representan las 19:00 del día anterior
en Bogotá. Por tanto, el rango de noviembre local
`[2026-11-01 05:00 UTC, 2026-12-01 05:00 UTC)` incluye el pago de la suscripción
10, pero excluye el de la 9. Con los datos exactos hoy sembrados, el resultado
esperado del reporte bajo UTC es:

| Plan | Ingresos | Suscripciones iniciadas en rango con pago |
|---|---:|---:|
| Básico (id 1) | COP 0 | 0 |
| Familiar (id 2) | COP 0 | 0 |
| Premium (id 3) | COP 69 900 | 1 |
| **Total** | **COP 69 900** | **1** |

El comentario al final de la semilla indica COP 99 800 y 2 suscripciones porque
compara las fechas sin conversión horaria. No cambié el seed, que pertenece al
módulo de facturación de Santiago. Criterio para Santiago: confirmar si esas
marcas son UTC o medianoche Bogotá; si son medianoche local, actualizar de forma
coordinada el seed a las 05:00 UTC y volver a verificar la suma y el conteo.
Hasta entonces, no usar la expectativa comentada de la semilla como evidencia
de la interpretación UTC del reporte.

## Consumo MongoDB integrado con Oracle

Las diez sesiones tienen `startedAt` dentro de noviembre local y referencian
estas suscripciones históricas:

- Suscripción 8 → Familiar; cuatro sesiones: 3 000 s de películas, 900 s de
  series y 2 800 s de documentales.
- Suscripción 9 → Básico; tres sesiones: 6 400 s de películas, 850 s de
  series y 500 s de documentales.
- Suscripción 10 → Premium; tres sesiones: 1 000 s de películas y 3 100 s de
  series.

Resultado matemático de esas sesiones:

| Plan histórico | Tipo | Sesiones | Segundos | Minutos (2 decimales) | Perfiles distintos |
|---|---|---:|---:|---:|---:|
| Básico | Película | 1 | 6 400 | 106,67 | 1 |
| Básico | Serie | 1 | 850 | 14,17 | 1 |
| Básico | Documental | 1 | 500 | 8,33 | 1 |
| Familiar | Película | 2 | 3 000 | 50,00 | 1 |
| Familiar | Serie | 1 | 900 | 15,00 | 1 |
| Familiar | Documental | 1 | 2 800 | 46,67 | 1 |
| Premium | Película | 1 | 1 000 | 16,67 | 1 |
| Premium | Serie | 2 | 3 100 | 51,67 | 1 |
| **Total** | **Todos** | **10** | **18 550** | **309,17** | **3 globales** |

El total por tipo es: película 10 400 s (173,33 min), series 4 850 s
(80,83 min), documentales 3 300 s (55,00 min). Película es el tipo más
consumido y Básico el plan con más consumo (7 750 s). Hay cuatro apariciones
de perfiles al sumar los tres planes, pero solo tres perfiles globales: el
perfil 15 usó Familiar y Premium. La diferencia verifica que el KPI global usa
una unión de IDs y no suma los conteos por plan.

Las sesiones pausadas con `lastPositionSeconds` superior a
`watchedSeconds` verifican que el informe suma tiempo reproducido persistido,
no posición ni duración de pared. Para la implementación de Playback, `WATCH`
incrementa `watchedSeconds`, `SEEK` solo cambia posición y `PAUSE` cierra la
sesión; las pruebas de eventos de reproducción están en el módulo dueño.
