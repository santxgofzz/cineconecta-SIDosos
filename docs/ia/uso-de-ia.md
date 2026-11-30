# Reflexión sobre el uso de IA (completar como equipo)

- Herramientas utilizadas y tareas en que ayudaron.
- Qué sugerencias se aceptaron, modificaron o rechazaron, y por qué.
- Qué verificamos ejecutando consultas, pruebas y revisiones manuales.
- Límites: código no probado, referencias Oracle ficticias, riesgos de seguridad.
- Qué decisiones puede explicar individualmente cada integrante.


## Catálogo y administración

Codex asistió la implementación, la revisión de cambios y la ejecución de
pruebas de la rama de Johan. Contrastó el esquema y la proyección de
episodios con los ejemplos BSON y contratos de playback. Una prueba detectó
que la proyección interpretaba el ID de episodio como un ID documental,
por lo que se fijó el mapeo al campo BSON `id`. La verificación separó los
resultados de MongoDB real, los de MockMvc y los escenarios con Oracle
simulado. El recorrido completo en navegador con Oracle y las mediciones
comparativas quedan pendientes.

Las decisiones que Johan debe poder explicar están en el
[anexo del catálogo](../modelos/catalogo-mongodb.md). La revisión de
integración por el equipo sigue el flujo del repositorio.

## Registro de Juan Felipe — informes y persistencia políglota

La asistencia de Codex se utilizó para inspeccionar el enunciado, la rúbrica,
el historial Git, los informes, los modelos, las consultas, las pruebas y los
scripts; después ayudó a implementar cambios acotados, ejecutar pruebas reales
y preparar evidencias reproducibles. La decisión de conservar Thymeleaf y usar
barras horizontales fue revisada y aceptada. También se aceptó convertir los
días locales de Bogotá a intervalos UTC semiabiertos, agregar Mongo antes de
resolver suscripciones por lotes en Oracle y mantener visibles los IDs sin
correspondencia. No se aceptó presentar PostgreSQL como benchmark de Oracle ni
inferir datos ausentes: se ejecutaron benchmarks aislados en ambos motores y
se dejaron sin modificar el seed de Santiago, Playback, React y los cambios
preexistentes del DDL.

Verifiqué las decisiones contrastando el SQL, el pipeline, el flujo de sesiones,
los resultados matemáticos del fixture, los planes de ejecución y los resultados
de `mvn -B test`. Además ejecuté integraciones de solo lectura contra Oracle y
Atlas, una lectura del diccionario Oracle y renders de los informes con esos
servicios. Las pruebas de controlador y CSV con mocks se reportan como tales,
no como integración real. La medición de Oracle es de una instancia local
aislada: se guardó `EXPLAIN PLAN`, pero no se obtuvo el cursor real por falta de
privilegios sobre `V$`. Mongo se midió localmente con 500.000 documentos; esos
tiempos no predicen producción ni Atlas.

La evidencia real también tiene límites: dos sesiones apuntan a suscripciones
que Oracle no resolvió; las vistas capturadas se generaron con un principal de
prueba y luego se inspeccionaron como HTML estático; el filtro Mongo tiene una
prueba de límites BSON `gte`/`lt`, pero no se insertaron sesiones sintéticas
cercanas a medianoche en Atlas compartido. El diccionario Oracle no coincide
por completo con las reglas e índices del DDL versionado. Estos hallazgos se
documentaron como pendientes de Fajardo y Santiago, sin atribuir sus módulos a
Juan Felipe ni declarar el Quality Gate cerrado.

Juan Felipe debe poder explicar la separación de agregaciones Oracle para
evitar fanout, el uso de `EXISTS`, la agregación `$sum`/`$addToSet`, la unión
políglota por `subscriptionId` histórico, el lote Oracle de hasta 900 IDs, los
índices medidos y la diferencia entre un plan estimado de Oracle y las
estadísticas `executionStats` de MongoDB.
