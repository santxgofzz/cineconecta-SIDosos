# Evidencia de pruebas

## Línea base anterior a cambios de Juan Felipe

Comando: `mvn -B test`  
Fecha: 2026-11-29  
Resultado real: BUILD SUCCESS; 195 pruebas, 0 fallos, 0 errores y 9 omitidas.

Las 9 omitidas son 6 pruebas Mongo (`CINE_CATALOG_TEST_URI` no configurada en el proceso) y 3 pruebas Oracle (`RUN_ORACLE_IT` no está en `true`). La línea base no ejecutó una integración de informe contra motores reales.

## Pruebas nuevas

Pendientes de implementar y ejecutar. Cada ejecución distinguirá unitarias/MVC con mocks de integración real con MongoDB u Oracle.
