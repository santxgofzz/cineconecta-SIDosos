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

Codex ayudó a inspeccionar el enunciado, la rúbrica, el historial Git, los
informes, las consultas, los esquemas y los scripts de benchmark; propuso y
editó cambios acotados al módulo de reportes y su documentación. Revisé
manualmente el SQL del informe, la agregación MongoDB, el mapeo de sesiones,
la conversión de zona horaria y el flujo de Playback antes de integrar esos
cambios.

Acepté mantener Thymeleaf y usar barras horizontales como solicitó el integrante.
La integración conserva Oracle como fuente de planes/suscripciones y MongoDB
como fuente de sesiones; los perfiles se deduplican desde los IDs reunidos por
la agregación. No reemplacé los cambios preexistentes en el DDL Oracle ni el
lockfile de React.

Las pruebas unitarias y de controlador usan datos de fixture y mocks, por lo que
no prueban conectividad real. El benchmark PostgreSQL existente no se atribuye
a Oracle. Los runners Oracle/Mongo locales quedaron preparados para producir
planes y mediciones reproducibles, pero sus resultados solo se registrarán
después de ejecutar los contenedores. Juan Felipe debe explicar los límites de
esa evidencia y la diferencia entre un mock, el explain y una ejecución real.
