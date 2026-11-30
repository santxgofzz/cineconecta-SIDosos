# Plan SDD y estado real tras integrar develop

| Etapa | Requisito | Criterio verificable | Estado |
|---|---|---|---|
| 0. Auditoría | Enunciado, rúbrica, Git, modelos, scripts, pruebas e informes | Matriz inicial, historia y propietarios | Completa; diagnóstico en `diagnostico-inicial.md` |
| 1. Ingresos | Pagos, anti-fanout, COP, rango UTC, CSV | Consulta/servicio/indicadores y tests | Implementada; lectura Oracle real documentada antes de este merge; requiere revalidación contra la configuración compartida actual |
| 2. Consumo | Suscripción/plan histórico, tipo, segundos/minutos, perfiles | Agregación y batches <1000; tests deterministas | Implementada; ejecución Atlas+Oracle anterior al merge encontró 2 referencias sin plan; la evidencia de Aponza no confirma su corrección |
| 3. Presentación | Gráficas, filtros, indicadores y exportación | Un mismo resultado para tabla, visualizaciones e informe CSV | Implementada; render estático previo con datos reales; sesión admin y descargas interactivas post-merge pendientes |
| 4. Seguridad/pruebas | Admin, entradas y fallos | MockMvc, autorización, CSV y errores genéricos | 14 tests de informes pasan; suite integrada 249/0/0/20; los 3 tests Oracle+Mongo opt-in actuales quedaron omitidos |
| 5. Benchmark Oracle | Consulta del informe antes/después | Runner aislado, 200k, 5 tiempos, planes y equivalencia | Ejecutado; mediana 70→60 ms (-14,29%); plan estimado disponible, cursor real no disponible por permisos V$ |
| 6. Benchmark MongoDB | Pipeline de consumo antes/después | Runner aislado, 500k, explain JSON, equivalencia y bordes horarios | Ejecutado dos veces; planes, mediciones y fixture temporal documentados; no repetir sin regresión |
| 7. Modelo/catálogo | DDL implementado y objetos relacionales | Modelo detallado y catálogo basado en scripts/diccionario | Documentación actualizada al DDL de `develop`; el snapshot Oracle existente es histórico y falta comparar el diccionario actual |
| 8. Cierre | Evidencias, rúbrica, Git y calidad | Tests, diff check, revisión y dependencias declaradas | Integración local de develop comprometida y rama preparada para push/PR; Quality Gate funcional sigue abierto por verificaciones externas |

## Restricciones SDD vigentes

- Mantener Thymeleaf y acotar cambios de Java/UI a informes.
- No cambiar Playback, facturación de Santiago ni frontend React fuera de la
  integración de `develop` solicitada.
- No ejecutar benchmarks en Oracle/Atlas compartidos ni almacenar credenciales.
- Separar tests con mocks, integraciones contra motores reales e históricos.
- Conservar los cambios locales ajenos de `database/oracle/01_schema.sql` y
  `frontend/package-lock.json` fuera de los commits propios.

## Dependencias externas para cerrar la verificación

1. Fajardo confirma las referencias guardadas en sesiones reales; Santiago
   verifica suscripciones y planes históricos en Oracle.
2. Disponer de variables Atlas/Oracle correctas en el entorno `shared` y volver
   a ejecutar los 3 tests poliglotas con `cineconecta.mongo.ensure-indexes=false`.
3. Disponer de una sesión autenticada como administrador para probar filtros,
   gráficas, indicadores y descargas en navegador.
4. Santiago confirma la instalación de restricciones/objetos Oracle y las
   diferencias detectadas entre el snapshot anterior y el DDL integrado.
