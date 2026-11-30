# Evidencias reproducibles de benchmarks

Los runners locales generan sus logs y el JSON de planes en esta carpeta. Los
archivos usan fecha/hora en el nombre y conservan el volumen, parámetros,
planes y mediciones de cada ejecución.

**Aún no hay evidencia de una ejecución nueva en esta carpeta.** Los runners
quedaron preparados, pero el motor Docker local no estaba iniciado durante la
auditoría. Por ese motivo, ningún número histórico se publica como resultado
de una repetición actual.

## Resultados disponibles

| Motor | Estado de repetición | Fuente |
|---|---|---|
| Oracle | Pendiente de ejecutar el runner aislado | [Instrucciones Oracle](../../../database/oracle/benchmark/README.md) |
| MongoDB | Pendiente de ejecutar el runner aislado | [Instrucciones MongoDB](../../../database/mongodb/benchmark/README.md) |
| PostgreSQL | Referencia histórica complementaria, no es el motor relacional de la aplicación | [Mediciones históricas](../../../database/benchmark/measurements-local.md) |

La carpeta puede contener salidas técnicas de las futuras repeticiones.
Credenciales no se guardan en la evidencia; el runner Oracle usa credenciales
aleatorias efímeras dentro de un contenedor sin volumen persistente.
