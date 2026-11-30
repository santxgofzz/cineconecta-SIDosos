# Plan SDD y estado real

| Etapa | Requisito | Criterio verificable | Estado |
|---|---|---|---|
| 0. Auditoría | Enunciado, rúbrica, Git, modelos, scripts, pruebas e informes | Matriz inicial, historia y propietarios | Completa; commit documental `e3aa8f8` |
| 1. Ingresos | Pagos, anti-fanout, COP, rango UTC, CSV | Consulta/servicio/indicadores y tests | Implementada; Oracle de desarrollo no disponible |
| 2. Consumo | Suscripción/plan histórico, tipo, segundos/minutos, perfiles | Agregación y batches <1000; tests deterministas | Implementada; motor real no verificado |
| 3. Presentación | Gráficas y KPIs accesibles | Barras horizontales, filtros, estados y CSV | Implementada; captura con backend real pendiente |
| 4. Seguridad/pruebas | Admin, entradas y fallos | MockMvc, autorización, CSV, errores genéricos | 14 nuevas pruebas y suite total pasan; sin integración de informe a motores |
| 5. Benchmark Oracle | Consulta usada por informe antes/después | Runner local, 200k, 5 tiempos, planes, equivalencia | Scripts listos; falta iniciar Docker y ejecutar |
| 6. Benchmark MongoDB | Pipeline de consumo antes/después | Runner local, 500k, explain JSON, métricas, equivalencia | Scripts listos; falta iniciar Docker y ejecutar |
| 7. Modelo/catálogo | DDL real y objetos relacionales | Modelo detallado + catálogo SQL de solo lectura | Markdown y SQL listos; sin salida de diccionario Oracle |
| 8. Cierre | Evidencias, rúbrica, documentación y calidad | Tests, diff check, revisión de archivos y dependencias | Parcial; benchmark/DB real y confirmación de seed bloquean cierre |

## Restricciones SDD vigentes

- Trabajar en informes, documentación de Juan Felipe y scripts aislados de benchmark.
- No cambiar frontend React, Playback ni facturación de Santiago fuera de un
  contrato coordinado.
- No hacer benchmark sobre Atlas/Oracle compartidos ni almacenar credenciales.
- Separar tests con mocks, pruebas automatizadas reales e históricos.
- Mantener fuera de staging las modificaciones locales preexistentes en el
  esquema Oracle y el lockfile de React.

## Próximos pasos externos

1. Iniciar Docker Desktop y permitir la descarga de las imágenes locales.
2. Ejecutar los dos runners, revisar logs/JSON y crear la figura comparativa.
3. Si hay acceso al Oracle del curso, ejecutar solo el catálogo de lectura y
   registrar sus resultados; no correr scripts de benchmark ahí.
4. Coordinar con Santiago el significado UTC de las fechas de su seed.
5. Revisar con Fajardo que la captura visual con las bases integradas respete
   el contrato de reproducción; no se cambió ese módulo.
