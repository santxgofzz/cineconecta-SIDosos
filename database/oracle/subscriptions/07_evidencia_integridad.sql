-- consultar en sql developer para guardar evidencia, no modifica registros.
SET PAGESIZE 100
SET LINESIZE 180
PROMPT === reglas de pagos y suscripciones ===
SELECT table_name, constraint_name, constraint_type, status, validated
FROM user_constraints
WHERE constraint_name IN (
 'CK_CC_PLANS_PRICE','CK_CC_PLANS_PROFILES','CK_CC_SUBS_DATES',
 'CK_CC_SUBS_30_DAYS','CK_CC_PAY_AMOUNT','UK_CC_PAY_SUB','UK_CC_PAY_REFERENCE')
ORDER BY table_name, constraint_name;

PROMPT === columnas de restricciones de unicidad ===
SELECT constraint_name, column_name, position FROM user_cons_columns
WHERE constraint_name IN ('UK_CC_PAY_SUB','UK_CC_PAY_REFERENCE')
ORDER BY constraint_name, position;

PROMPT === datos sin pago (debe ser 0) ===
SELECT COUNT(*) suscripciones_sin_pago FROM SUBSCRIPTIONS s
WHERE NOT EXISTS (SELECT 1 FROM PAYMENTS p
                  WHERE p.SUBSCRIPTIONS_subscriptionId = s.subscriptionId);

PROMPT === periodos cruzados (debe ser 0) ===
SELECT COUNT(*) periodos_cruzados FROM SUBSCRIPTIONS a JOIN SUBSCRIPTIONS b
 ON a.ACCOUNTS_accountId = b.ACCOUNTS_accountId
 AND a.subscriptionId < b.subscriptionId
 AND a.startsAt < b.endsAt AND b.startsAt < a.endsAt;
