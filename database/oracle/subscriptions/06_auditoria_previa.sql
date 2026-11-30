-- revisar datos antes de ejecutar 01_reglas_facturacion.sql.
-- es solo lectura: no modifica las tablas compartidas del curso.
SET SERVEROUTPUT ON
WHENEVER SQLERROR EXIT SQL.SQLCODE ROLLBACK

DECLARE
    v_count NUMBER;
    PROCEDURE revisar(p_nombre VARCHAR2, p_consulta VARCHAR2) IS
    BEGIN
        EXECUTE IMMEDIATE p_consulta INTO v_count;
        DBMS_OUTPUT.PUT_LINE(p_nombre || ': ' || v_count);
        IF v_count > 0 THEN
            RAISE_APPLICATION_ERROR(-20510, 'primero corrige ' || p_nombre || ' (' || v_count || ')');
        END IF;
    END;
BEGIN
    revisar('planes invalidos', q'[SELECT COUNT(*) FROM PLANS WHERE price < 0 OR maxProfiles < 1]');
    revisar('periodos invalidos', q'[SELECT COUNT(*) FROM SUBSCRIPTIONS
        WHERE endsAt <= startsAt OR endsAt <> startsAt + INTERVAL '30' DAY]');
    revisar('pagos negativos', q'[SELECT COUNT(*) FROM PAYMENTS WHERE amount < 0]');
    revisar('pagos duplicados por suscripcion', q'[SELECT COUNT(*) FROM (
        SELECT SUBSCRIPTIONS_subscriptionId FROM PAYMENTS
        GROUP BY SUBSCRIPTIONS_subscriptionId HAVING COUNT(*) > 1)]');
    revisar('referencias duplicadas', q'[SELECT COUNT(*) FROM (
        SELECT reference FROM PAYMENTS GROUP BY reference HAVING COUNT(*) > 1)]');
    revisar('suscripciones sin pago', q'[SELECT COUNT(*) FROM SUBSCRIPTIONS s
        WHERE NOT EXISTS (SELECT 1 FROM PAYMENTS p
                          WHERE p.SUBSCRIPTIONS_subscriptionId = s.subscriptionId)]');
    revisar('periodos cruzados', q'[SELECT COUNT(*) FROM SUBSCRIPTIONS a
        JOIN SUBSCRIPTIONS b ON a.ACCOUNTS_accountId = b.ACCOUNTS_accountId
         AND a.subscriptionId < b.subscriptionId
         AND a.startsAt < b.endsAt AND b.startsAt < a.endsAt]');
    DBMS_OUTPUT.PUT_LINE('ok: datos consistentes antes de reforzar las restricciones');
END;
/
