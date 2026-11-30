# santiago - commit 4: pruebas contra oracle compartido

Los tests de integración **modifican temporalmente ACCOUNTS, PLANS, SUBSCRIPTIONS y PAYMENTS**.
Antes de ejecutarlos, hacer respaldo y usar un esquema/usuario de pruebas autorizado, no producción.
El `BillingOracleIntegrationTest` crea cuentas y planes propios, borra al finalizar por ID y usa
transacciones separadas. Si la limpieza falla, **detenerse y revisar esas filas**.

Se agregaron escenarios:
- dos compras en paralelo: 1 éxito y 1 `SUBSCRIPTION_OVERLAP`
- un periodo de 31 dias se rechaza por restriccion de Oracle
- rollback si falla antes de guardar el pago
- rollback si falla después de insertar el pago
- rechazo directo de un segundo pago por `UK_CC_PAY_SUB`
- bloqueo real mantenido en una sesión y liberado con commit en otra
- pago rechazado: cero escrituras

## ejecutar con PowerShell, dentro del proyecto

```powershell
# cargar el .env local (incluido en commit 1; ignorado por git)
Get-Content .env | ForEach-Object { if ($_ -match '^\s*([^#][^=]+)=(.*)$') { [Environment]::SetEnvironmentVariable($matches[1].Trim(), $matches[2].Trim(), 'Process') } }

# preferir que SQL Developer conecte primero y ejecutar auditoria previa
mvn "-Dtest=BillingServiceTest,BillingAdvancedRulesTest,BillingPaymentInvariantTest,BillingJdbcRepositoryContractTest,BillingConcurrencyRulesTest" test
$env:RUN_ORACLE_IT = 'true'
mvn "-Dtest=BillingOracleIntegrationTest" test
Remove-Item Env:RUN_ORACLE_IT -ErrorAction SilentlyContinue
```

No se debe correr `mvn test` con `RUN_ORACLE_IT=true` a ciegas: existen otros tests
Mongo de integración y podrían escribir fixtures. Este comando selecciona solo el módulo.

Si aparece `ORA-12541`: comprobar acceso a `200.3.193.24:1522` o conexión universitaria.
Si aparece `ORA-00942`: confirmar esquema Oracle y permisos de las tablas.
Si aparece `ORA-02290`, `ORA-00001`: los datos de la prueba incumplen una regla o la regla ya existe.
Si aparece un error de espera de lock, revisar el timeout JDBC (5 segundos) y WAIT 4.

Evidencia real: capturas de Maven con `Tests run: 7, Failures: 0, Errors: 0`
y salida de `database/oracle/subscriptions/08_resultados_finales.sql`.
No afirmar que paso si no se ejecutó contra Oracle.
