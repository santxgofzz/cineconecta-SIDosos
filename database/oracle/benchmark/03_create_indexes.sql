-- Índices candidatos para la consulta real de ingresos por plan.
-- Ejecutar únicamente en el esquema local CINE_BENCH/FREEPDB1.
WHENEVER SQLERROR EXIT SQL.SQLCODE ROLLBACK
SET TIMING ON

DECLARE
    v_user VARCHAR2(30) := SYS_CONTEXT('USERENV', 'SESSION_USER');
    v_con  VARCHAR2(30) := SYS_CONTEXT('USERENV', 'CON_NAME');
    v_db   VARCHAR2(30) := SYS_CONTEXT('USERENV', 'DB_NAME');
BEGIN
    IF v_user <> 'CINE_BENCH' OR v_con <> 'FREEPDB1' OR v_db NOT IN ('FREE', 'FREEPDB1') THEN
        RAISE_APPLICATION_ERROR(-20001, 'Índices permitidos solo en el esquema local de benchmark.');
    END IF;
END;
/

CREATE INDEX IX_BENCH_SUBS_START_PLAN ON SUBSCRIPTIONS (startsAt, PLANS_planId);
CREATE INDEX IX_BENCH_PAY_PAID_SUB_AMT ON PAYMENTS (paidAt, SUBSCRIPTIONS_subscriptionId, amount);

BEGIN
    DBMS_STATS.GATHER_TABLE_STATS(USER, 'SUBSCRIPTIONS', cascade => TRUE);
    DBMS_STATS.GATHER_TABLE_STATS(USER, 'PAYMENTS', cascade => TRUE);
END;
/

PROMPT Índices candidatos creados y estadísticas actualizadas.
SELECT index_name, table_name, uniqueness, status
FROM user_indexes
WHERE index_name IN ('IX_BENCH_SUBS_START_PLAN', 'IX_BENCH_PAY_PAID_SUB_AMT')
ORDER BY index_name;
