-- ejecucion de evidencia final, no cambia datos.
SET SERVEROUTPUT ON
SET LINESIZE 180
PROMPT === comprobacion de pagos ===
SELECT COUNT(*) AS suscripciones FROM SUBSCRIPTIONS;
SELECT COUNT(*) AS pagos FROM PAYMENTS;
SELECT COUNT(*) AS pagos_duplicados FROM (
 SELECT SUBSCRIPTIONS_subscriptionId FROM PAYMENTS
 GROUP BY SUBSCRIPTIONS_subscriptionId HAVING COUNT(*) > 1
);
SELECT COUNT(*) AS suscripciones_sin_pago FROM SUBSCRIPTIONS s
 WHERE NOT EXISTS (SELECT 1 FROM PAYMENTS p
                   WHERE p.SUBSCRIPTIONS_subscriptionId = s.subscriptionId);
PROMPT === cruces de fechas ===
SELECT COUNT(*) AS solapamientos FROM SUBSCRIPTIONS a JOIN SUBSCRIPTIONS b
 ON a.ACCOUNTS_accountId = b.ACCOUNTS_accountId
 AND a.subscriptionId < b.subscriptionId
 AND a.startsAt < b.endsAt AND b.startsAt < a.endsAt;
PROMPT === indice y restricciones ===
SELECT constraint_name, status, validated FROM user_constraints
WHERE constraint_name IN ('UK_CC_PAY_SUB', 'UK_CC_PAY_REFERENCE', 'CK_CC_SUBS_30_DAYS')
ORDER BY constraint_name;
