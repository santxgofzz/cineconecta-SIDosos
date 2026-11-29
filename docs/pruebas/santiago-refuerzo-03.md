# santiago - commit 3: bloqueos y concurrencia

`JdbcBillingRepository.lockAccount` usa `SELECT ... FOR UPDATE WAIT 4`.
El proyecto configura `spring.jdbc.template.query-timeout: 5s`, por eso se
reduce la espera del lado Oracle para que el timeout de JDBC no se adelante.
Un bloqueo no obtenido se reporta como `PURCHASE_BUSY` (HTTP 409), sin escritura parcial.

El módulo `ProfileService.createProfile` / `reactivateProfile` también bloquea la
misma fila de ACCOUNTS con `PESSIMISTIC_WRITE`, así se coordinan compra y capacidad.
Los cambios de nombre de perfil no afectan la cuenta de perfiles activos.

Se restringe `countActiveProfiles` al estado `'A'`, coherente con `DM_PROFILE_STATES`
y `ProfileEntity.ACTIVE`; no se inventan valores de estados.

Prueba aislada:

```powershell
mvn "-Dtest=BillingConcurrencyRulesTest,BillingJdbcRepositoryContractTest" test
```

**La comprobación real de bloqueo entre dos sesiones Oracle está en el commit 4.**
Las pruebas con Mockito no prueban el bloqueo físico del listener/servidor.
