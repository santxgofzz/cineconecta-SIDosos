# Decisiones técnicas y resultados medidos

1. **Oracle guarda UTC como TIMESTAMP sin zona.** `JdbcBillingRepository.asUtcTimestamp` convierte `Instant` a `LocalDateTime` UTC antes de insertar y su lector interpreta el mismo valor como UTC. Los parámetros de ingresos deben respetar esa convención; no se cambia el almacenamiento existente.
2. **Fechas de filtro son días civiles de Bogotá.** `desde` empieza a medianoche local inclusiva; `hasta` se convierte a medianoche local del día siguiente exclusiva. Después se transforma el instante a UTC para Mongo y a la representación UTC `TIMESTAMP` para Oracle. Esto incluye el día final incluso alrededor de medianoche.
3. **Una fila PAYMENTS representa el pago simulado aprobado.** No hay columna `status`. El total suma pagos por `paidAt`; adquisiciones se filtran por `startsAt` y requieren `EXISTS` de pago para no contar suscripciones huérfanas ni multiplicar filas.
4. **La integración usa subscriptionId histórico.** Mongo agrupa primero por suscripción/tipo; Oracle resuelve `SUBSCRIPTIONS` y `PLANS` por lotes. No se consulta el plan vigente de la cuenta.
5. **Perfiles distintos se mantienen como conjuntos hasta el nivel final.** Los conteos plan/tipo se calculan como unión de IDs; el total global es unión global, no suma de las filas.
6. **Segundos son la magnitud exacta persistida.** Minutos se presentan como `segundos / 60` con dos decimales para evitar pérdida de unidades; `hh:mm:ss` puede permanecer como dato auxiliar de lectura.
7. **Referencias huérfanas se muestran y se cuentan.** No se descarta consumo por falta de correspondencia Oracle; la vista identifica la suscripción sin plan y advierte la inconsistencia.
8. **Gráficas renderizadas con Thymeleaf/CSS.** No se agrega una biblioteca remota que dependa de red; barras accesibles y responsivas consumen los mismos objetos del modelo que la tabla/CSV.
9. **Índices Oracle medidos solo en el esquema efímero.** Los índices candidatos son `PAYMENTS(paidAt, SUBSCRIPTIONS_subscriptionId, amount)` y `SUBSCRIPTIONS(startsAt, PLANS_planId)`. El plan estimado pasó de full scans a range scans en ambos índices; la mediana local cambió de 70 a 60 ms (-14,29%) con variación entre las cinco muestras. `DISPLAY_CURSOR` no obtuvo acceso a V$; no se instalarán índices operativos sin medir el Oracle del curso.
10. **Índice Mongo compuesto medido en colección efímera.** `startedAt` es prefijo por el rango; `subscriptionId` y `contentTypeSnapshot` cubren dimensiones de agrupación. Con 500.000 sesiones, `COLLSCAN` pasó a `IXSCAN`; las dos corridas midieron `executionTimeMillis` 321→62 y 158→40 ms, y medianas calientes 434→127 y 246→82 ms. En ambas, los documentos examinados bajaron de 500.000 a 10.290. Se conserva la variación entre corridas; no se quitó ni modificó ningún índice de Atlas. La segunda también verificó los bordes UTC y una sesión que cruza el límite del día en una colección efímera.

11. **Los benchmarks nunca se ejecutan contra recursos compartidos.** Oracle y Mongo se levantan como servicios locales efímeros; solo el esquema/colección nombrado por cada script permite DDL o drop. Las credenciales Oracle son aleatorias por proceso y no se escriben en archivos.
12. **Los resultados históricos no se reutilizan.** PostgreSQL y las cifras Mongo anteriores sirven de contexto; los nuevos logs y JSON miden ejecuciones locales con equivalencia funcional comprobada. Los tiempos no predicen producción.
13. **La semilla Oracle y el contrato UTC no están alineados.** El runtime de facturación persiste UTC en `TIMESTAMP` sin zona, mientras que los inserts de la semilla usan medianoche sin conversión. No se corrige unilateralmente el seed de Santiago; el resultado esperado con UTC está documentado en `datos-sinteticos-esperados.md`.

## Dependencias de otros responsables

- La restricción de un pago por suscripción está en un diff local ajeno a esta rama, aunque `database/oracle/subscriptions/01_reglas_facturacion.sql` está vacío en el árbol auditado. Se documentará como pendiente de entrega de Santiago, sin editar esos archivos.
- Playback ya guarda `subscriptionId`, `startedAt` y `watchedSeconds`; Fajardo conserva la semántica UTC y de sesión.
- La cadena administrativa de seguridad existente se conservará; las pruebas añadirán cobertura específica de informe sin rediseñar autenticación.
