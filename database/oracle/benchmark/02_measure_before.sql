-- Medición inicial del SQL del informe de ingresos (sin índices candidatos).
-- Debe ejecutarse desde 05_benchmark.sql tras 01_prepare_volume.sql.
WHENEVER SQLERROR EXIT SQL.SQLCODE ROLLBACK
SET TIMING ON
SET PAGESIZE 100
SET LINESIZE 220
SET ARRAYSIZE 100
SET SERVEROUTPUT ON
DECLARE
    v_user VARCHAR2(30) := SYS_CONTEXT('USERENV', 'SESSION_USER');
    v_con  VARCHAR2(30) := SYS_CONTEXT('USERENV', 'CON_NAME');
    v_db   VARCHAR2(30) := SYS_CONTEXT('USERENV', 'DB_NAME');
BEGIN
    IF v_user <> 'CINE_BENCH' OR v_con <> 'FREEPDB1' OR v_db NOT IN ('FREE', 'FREEPDB1') THEN
        RAISE_APPLICATION_ERROR(-20001, 'Benchmark execution is allowed only in local CINE_BENCH/FREEPDB1.');
    END IF;
END;
/
ALTER SESSION SET statistics_level = ALL;

PROMPT === Oracle baseline: solo PK/UK de integridad ===
PROMPT === Rango local Bogotá 2026-11-01 a 2026-11-30, enlazado como UTC [05:00, 05:00) ===

EXPLAIN PLAN SET STATEMENT_ID = 'CINE_REVENUE_BEFORE' FOR
WITH parametros AS (
    SELECT CAST(:fecha_inicio AS TIMESTAMP) AS fecha_inicio,
           CAST(:fecha_fin AS TIMESTAMP) AS fecha_fin
    FROM dual
),
suscripciones_periodo AS (
    SELECT s.PLANS_planId AS planId,
           COUNT(*) AS cantidad_suscripciones
    FROM SUBSCRIPTIONS s
    CROSS JOIN parametros p
    WHERE s.startsAt >= p.fecha_inicio
      AND s.startsAt < p.fecha_fin
      AND EXISTS (
          SELECT 1 FROM PAYMENTS pago_confirmado
          WHERE pago_confirmado.SUBSCRIPTIONS_subscriptionId = s.subscriptionId
      )
    GROUP BY s.PLANS_planId
),
ingresos_periodo AS (
    SELECT s.PLANS_planId AS planId,
           SUM(pg.amount) AS ingresos
    FROM PAYMENTS pg
    JOIN SUBSCRIPTIONS s ON s.subscriptionId = pg.SUBSCRIPTIONS_subscriptionId
    CROSS JOIN parametros p
    WHERE pg.paidAt >= p.fecha_inicio
      AND pg.paidAt < p.fecha_fin
    GROUP BY s.PLANS_planId
)
SELECT pl.planId AS plan_id,
       pl.name AS nombre_plan,
       NVL(ip.ingresos, 0) AS ingresos,
       NVL(sp.cantidad_suscripciones, 0) AS cantidad_suscripciones
FROM PLANS pl
LEFT JOIN ingresos_periodo ip ON ip.planId = pl.planId
LEFT JOIN suscripciones_periodo sp ON sp.planId = pl.planId
ORDER BY pl.planId;

PROMPT ESTIMATED_PLAN_BEFORE_BEGIN
SELECT plan_table_output
FROM TABLE(DBMS_XPLAN.DISPLAY(NULL, 'CINE_REVENUE_BEFORE', 'BASIC +PREDICATE +ALIAS'));
PROMPT ESTIMATED_PLAN_BEFORE_END

PROMPT === Cinco ejecuciones comparables antes del índice ===
PROMPT BEFORE_RUN_1
WITH parametros AS (
    SELECT CAST(:fecha_inicio AS TIMESTAMP) AS fecha_inicio, CAST(:fecha_fin AS TIMESTAMP) AS fecha_fin FROM dual
), suscripciones_periodo AS (
    SELECT s.PLANS_planId AS planId, COUNT(*) AS cantidad_suscripciones
    FROM SUBSCRIPTIONS s CROSS JOIN parametros p
    WHERE s.startsAt >= p.fecha_inicio AND s.startsAt < p.fecha_fin
      AND EXISTS (SELECT 1 FROM PAYMENTS pago_confirmado
                  WHERE pago_confirmado.SUBSCRIPTIONS_subscriptionId = s.subscriptionId)
    GROUP BY s.PLANS_planId
), ingresos_periodo AS (
    SELECT s.PLANS_planId AS planId, SUM(pg.amount) AS ingresos
    FROM PAYMENTS pg JOIN SUBSCRIPTIONS s ON s.subscriptionId = pg.SUBSCRIPTIONS_subscriptionId
    CROSS JOIN parametros p
    WHERE pg.paidAt >= p.fecha_inicio AND pg.paidAt < p.fecha_fin
    GROUP BY s.PLANS_planId
)
SELECT pl.planId AS plan_id, pl.name AS nombre_plan, NVL(ip.ingresos, 0) AS ingresos,
       NVL(sp.cantidad_suscripciones, 0) AS cantidad_suscripciones
FROM PLANS pl LEFT JOIN ingresos_periodo ip ON ip.planId = pl.planId
LEFT JOIN suscripciones_periodo sp ON sp.planId = pl.planId ORDER BY pl.planId;

PROMPT BEFORE_RUN_2
WITH parametros AS (
    SELECT CAST(:fecha_inicio AS TIMESTAMP) AS fecha_inicio, CAST(:fecha_fin AS TIMESTAMP) AS fecha_fin FROM dual
), suscripciones_periodo AS (
    SELECT s.PLANS_planId AS planId, COUNT(*) AS cantidad_suscripciones
    FROM SUBSCRIPTIONS s CROSS JOIN parametros p
    WHERE s.startsAt >= p.fecha_inicio AND s.startsAt < p.fecha_fin
      AND EXISTS (SELECT 1 FROM PAYMENTS pago_confirmado
                  WHERE pago_confirmado.SUBSCRIPTIONS_subscriptionId = s.subscriptionId)
    GROUP BY s.PLANS_planId
), ingresos_periodo AS (
    SELECT s.PLANS_planId AS planId, SUM(pg.amount) AS ingresos
    FROM PAYMENTS pg JOIN SUBSCRIPTIONS s ON s.subscriptionId = pg.SUBSCRIPTIONS_subscriptionId
    CROSS JOIN parametros p
    WHERE pg.paidAt >= p.fecha_inicio AND pg.paidAt < p.fecha_fin
    GROUP BY s.PLANS_planId
)
SELECT pl.planId AS plan_id, pl.name AS nombre_plan, NVL(ip.ingresos, 0) AS ingresos,
       NVL(sp.cantidad_suscripciones, 0) AS cantidad_suscripciones
FROM PLANS pl LEFT JOIN ingresos_periodo ip ON ip.planId = pl.planId
LEFT JOIN suscripciones_periodo sp ON sp.planId = pl.planId ORDER BY pl.planId;

PROMPT BEFORE_RUN_3
WITH parametros AS (
    SELECT CAST(:fecha_inicio AS TIMESTAMP) AS fecha_inicio, CAST(:fecha_fin AS TIMESTAMP) AS fecha_fin FROM dual
), suscripciones_periodo AS (
    SELECT s.PLANS_planId AS planId, COUNT(*) AS cantidad_suscripciones
    FROM SUBSCRIPTIONS s CROSS JOIN parametros p
    WHERE s.startsAt >= p.fecha_inicio AND s.startsAt < p.fecha_fin
      AND EXISTS (SELECT 1 FROM PAYMENTS pago_confirmado
                  WHERE pago_confirmado.SUBSCRIPTIONS_subscriptionId = s.subscriptionId)
    GROUP BY s.PLANS_planId
), ingresos_periodo AS (
    SELECT s.PLANS_planId AS planId, SUM(pg.amount) AS ingresos
    FROM PAYMENTS pg JOIN SUBSCRIPTIONS s ON s.subscriptionId = pg.SUBSCRIPTIONS_subscriptionId
    CROSS JOIN parametros p
    WHERE pg.paidAt >= p.fecha_inicio AND pg.paidAt < p.fecha_fin
    GROUP BY s.PLANS_planId
)
SELECT pl.planId AS plan_id, pl.name AS nombre_plan, NVL(ip.ingresos, 0) AS ingresos,
       NVL(sp.cantidad_suscripciones, 0) AS cantidad_suscripciones
FROM PLANS pl LEFT JOIN ingresos_periodo ip ON ip.planId = pl.planId
LEFT JOIN suscripciones_periodo sp ON sp.planId = pl.planId ORDER BY pl.planId;

PROMPT BEFORE_RUN_4
WITH parametros AS (
    SELECT CAST(:fecha_inicio AS TIMESTAMP) AS fecha_inicio, CAST(:fecha_fin AS TIMESTAMP) AS fecha_fin FROM dual
), suscripciones_periodo AS (
    SELECT s.PLANS_planId AS planId, COUNT(*) AS cantidad_suscripciones
    FROM SUBSCRIPTIONS s CROSS JOIN parametros p
    WHERE s.startsAt >= p.fecha_inicio AND s.startsAt < p.fecha_fin
      AND EXISTS (SELECT 1 FROM PAYMENTS pago_confirmado
                  WHERE pago_confirmado.SUBSCRIPTIONS_subscriptionId = s.subscriptionId)
    GROUP BY s.PLANS_planId
), ingresos_periodo AS (
    SELECT s.PLANS_planId AS planId, SUM(pg.amount) AS ingresos
    FROM PAYMENTS pg JOIN SUBSCRIPTIONS s ON s.subscriptionId = pg.SUBSCRIPTIONS_subscriptionId
    CROSS JOIN parametros p
    WHERE pg.paidAt >= p.fecha_inicio AND pg.paidAt < p.fecha_fin
    GROUP BY s.PLANS_planId
)
SELECT pl.planId AS plan_id, pl.name AS nombre_plan, NVL(ip.ingresos, 0) AS ingresos,
       NVL(sp.cantidad_suscripciones, 0) AS cantidad_suscripciones
FROM PLANS pl LEFT JOIN ingresos_periodo ip ON ip.planId = pl.planId
LEFT JOIN suscripciones_periodo sp ON sp.planId = pl.planId ORDER BY pl.planId;

PROMPT BEFORE_RUN_5
WITH parametros AS (
    SELECT CAST(:fecha_inicio AS TIMESTAMP) AS fecha_inicio, CAST(:fecha_fin AS TIMESTAMP) AS fecha_fin FROM dual
), suscripciones_periodo AS (
    SELECT s.PLANS_planId AS planId, COUNT(*) AS cantidad_suscripciones
    FROM SUBSCRIPTIONS s CROSS JOIN parametros p
    WHERE s.startsAt >= p.fecha_inicio AND s.startsAt < p.fecha_fin
      AND EXISTS (SELECT 1 FROM PAYMENTS pago_confirmado
                  WHERE pago_confirmado.SUBSCRIPTIONS_subscriptionId = s.subscriptionId)
    GROUP BY s.PLANS_planId
), ingresos_periodo AS (
    SELECT s.PLANS_planId AS planId, SUM(pg.amount) AS ingresos
    FROM PAYMENTS pg JOIN SUBSCRIPTIONS s ON s.subscriptionId = pg.SUBSCRIPTIONS_subscriptionId
    CROSS JOIN parametros p
    WHERE pg.paidAt >= p.fecha_inicio AND pg.paidAt < p.fecha_fin
    GROUP BY s.PLANS_planId
)
SELECT pl.planId AS plan_id, pl.name AS nombre_plan, NVL(ip.ingresos, 0) AS ingresos,
       NVL(sp.cantidad_suscripciones, 0) AS cantidad_suscripciones
FROM PLANS pl LEFT JOIN ingresos_periodo ip ON ip.planId = pl.planId
LEFT JOIN suscripciones_periodo sp ON sp.planId = pl.planId ORDER BY pl.planId;

INSERT INTO BENCH_RESULT_BEFORE
WITH parametros AS (
    SELECT CAST(:fecha_inicio AS TIMESTAMP) AS fecha_inicio, CAST(:fecha_fin AS TIMESTAMP) AS fecha_fin FROM dual
), suscripciones_periodo AS (
    SELECT s.PLANS_planId AS planId, COUNT(*) AS cantidad_suscripciones
    FROM SUBSCRIPTIONS s CROSS JOIN parametros p
    WHERE s.startsAt >= p.fecha_inicio AND s.startsAt < p.fecha_fin
      AND EXISTS (SELECT 1 FROM PAYMENTS pago_confirmado
                  WHERE pago_confirmado.SUBSCRIPTIONS_subscriptionId = s.subscriptionId)
    GROUP BY s.PLANS_planId
), ingresos_periodo AS (
    SELECT s.PLANS_planId AS planId, SUM(pg.amount) AS ingresos
    FROM PAYMENTS pg JOIN SUBSCRIPTIONS s ON s.subscriptionId = pg.SUBSCRIPTIONS_subscriptionId
    CROSS JOIN parametros p
    WHERE pg.paidAt >= p.fecha_inicio AND pg.paidAt < p.fecha_fin
    GROUP BY s.PLANS_planId
)
SELECT pl.planId, pl.name, NVL(ip.ingresos, 0), NVL(sp.cantidad_suscripciones, 0)
FROM PLANS pl LEFT JOIN ingresos_periodo ip ON ip.planId = pl.planId
LEFT JOIN suscripciones_periodo sp ON sp.planId = pl.planId ORDER BY pl.planId;
COMMIT;

-- This final report execution ensures DBMS_XPLAN reads the report cursor, not the snapshot INSERT.
WITH parametros AS (
    SELECT CAST(:fecha_inicio AS TIMESTAMP) AS fecha_inicio, CAST(:fecha_fin AS TIMESTAMP) AS fecha_fin FROM dual
), suscripciones_periodo AS (
    SELECT s.PLANS_planId AS planId, COUNT(*) AS cantidad_suscripciones
    FROM SUBSCRIPTIONS s CROSS JOIN parametros p
    WHERE s.startsAt >= p.fecha_inicio AND s.startsAt < p.fecha_fin
      AND EXISTS (SELECT 1 FROM PAYMENTS pago_confirmado
                  WHERE pago_confirmado.SUBSCRIPTIONS_subscriptionId = s.subscriptionId)
    GROUP BY s.PLANS_planId
), ingresos_periodo AS (
    SELECT s.PLANS_planId AS planId, SUM(pg.amount) AS ingresos
    FROM PAYMENTS pg JOIN SUBSCRIPTIONS s ON s.subscriptionId = pg.SUBSCRIPTIONS_subscriptionId
    CROSS JOIN parametros p
    WHERE pg.paidAt >= p.fecha_inicio AND pg.paidAt < p.fecha_fin
    GROUP BY s.PLANS_planId
)
SELECT pl.planId AS plan_id, pl.name AS nombre_plan, NVL(ip.ingresos, 0) AS ingresos,
       NVL(sp.cantidad_suscripciones, 0) AS cantidad_suscripciones
FROM PLANS pl LEFT JOIN ingresos_periodo ip ON ip.planId = pl.planId
LEFT JOIN suscripciones_periodo sp ON sp.planId = pl.planId ORDER BY pl.planId;

PROMPT ACTUAL_PLAN_BEFORE_BEGIN
SELECT plan_table_output
FROM TABLE(DBMS_XPLAN.DISPLAY_CURSOR(NULL, NULL, 'ALLSTATS LAST +IOSTATS +MEMSTATS +PREDICATE +ALIAS +PEEKED_BINDS'));
PROMPT ACTUAL_PLAN_BEFORE_END
