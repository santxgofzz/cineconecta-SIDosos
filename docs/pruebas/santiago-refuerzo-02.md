# santiago - commit 2: un pago por compra confirmada

La regla `UK_CC_PAY_SUB` en Oracle restringe el maximo a un pago por suscripción.
El `BillingService` inserta suscripción y pago con `@Transactional` y consulta el total
antes de responder 201. Si no hay **exactamente un pago**, lanza una excepción que
provoca rollback. Así el servicio no emite comprobantes de transacciones incompletas.

No se permite interpretar este chequeo como una restricción global de la BD que impida
inserts manuales de `SUBSCRIPTIONS`: ese escenario se detecta con los scripts de auditoría.

## validar localmente

```powershell
mvn "-Dtest=BillingServiceTest,BillingAdvancedRulesTest,BillingPaymentInvariantTest,BillingJdbcRepositoryContractTest" test
```

Para demostrar el rollback de verdad se ejecutan los tests de integración del commit 4
con `RUN_ORACLE_IT=true`, no basta con estos mocks.
