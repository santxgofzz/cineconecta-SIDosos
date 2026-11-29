# santiago - commit 1: integridad en oracle

Este parche parte de `develop` del ZIP compartido, no crea tablas ni borra filas.

En SQL Developer, conectado al **esquema propietario**:

1. ejecutar `database/oracle/subscriptions/06_auditoria_previa.sql` (F5)
2. si todo da cero, ejecutar `database/oracle/subscriptions/01_reglas_facturacion.sql` (F5)
3. ejecutar `database/oracle/subscriptions/02_verificar_estructura.sql` (F5)
4. guardar resultados de `database/oracle/subscriptions/07_evidencia_integridad.sql` (F5)

El script 01 es repetible: ahora habilita y valida restricciones existentes.
Si encuentra datos inconsistentes, se debe detener y analizar antes de modificar datos. No se eliminan pagos de compañeros.

**Limite importante:** `UK_CC_PAY_SUB` garantiza *como maximo* un pago por suscripción desde Oracle.
La existencia del pago se garantiza en compras confirmadas del servicio transaccional (commit 2),
y el script de verificación detecta registros huérfanos antiguos o escritos por fuera del servicio.

El `.env` exacto solicitado se entrega solo en este primer parche, ignorado por `.gitignore`.
No ejecutar `git add -f .env` ni incluirlo en un PR. Conviene rotar ambas credenciales después de entregarlo.
