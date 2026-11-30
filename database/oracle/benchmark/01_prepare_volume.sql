-- Datos sintéticos deterministas. Este archivo ejecuta DDL destructivo solo en
-- el esquema CINE_BENCH de la instancia FREEPDB1 local y aislada.
WHENEVER SQLERROR EXIT SQL.SQLCODE ROLLBACK
SET SERVEROUTPUT ON
SET FEEDBACK ON
SET TIMING ON
SET PAGESIZE 100
SET LINESIZE 180

DECLARE
    v_user VARCHAR2(30) := SYS_CONTEXT('USERENV', 'SESSION_USER');
    v_con  VARCHAR2(30) := SYS_CONTEXT('USERENV', 'CON_NAME');
    v_db   VARCHAR2(30) := SYS_CONTEXT('USERENV', 'DB_NAME');
BEGIN
    IF v_user <> 'CINE_BENCH' OR v_con <> 'FREEPDB1' OR v_db NOT IN ('FREE', 'FREEPDB1') THEN
        RAISE_APPLICATION_ERROR(-20001,
            'Conecta solo al esquema CINE_BENCH de FREEPDB1 local. Contexto actual: user='
            || v_user || ', container=' || v_con || ', database=' || v_db || '.');
    END IF;
END;
/

BEGIN EXECUTE IMMEDIATE 'DROP TABLE BENCH_RESULT_AFTER PURGE'; EXCEPTION WHEN OTHERS THEN IF SQLCODE <> -942 THEN RAISE; END IF; END;
/
BEGIN EXECUTE IMMEDIATE 'DROP TABLE BENCH_RESULT_BEFORE PURGE'; EXCEPTION WHEN OTHERS THEN IF SQLCODE <> -942 THEN RAISE; END IF; END;
/
BEGIN EXECUTE IMMEDIATE 'DROP TABLE PAYMENTS PURGE'; EXCEPTION WHEN OTHERS THEN IF SQLCODE <> -942 THEN RAISE; END IF; END;
/
BEGIN EXECUTE IMMEDIATE 'DROP TABLE SUBSCRIPTIONS PURGE'; EXCEPTION WHEN OTHERS THEN IF SQLCODE <> -942 THEN RAISE; END IF; END;
/
BEGIN EXECUTE IMMEDIATE 'DROP TABLE ACCOUNTS PURGE'; EXCEPTION WHEN OTHERS THEN IF SQLCODE <> -942 THEN RAISE; END IF; END;
/
BEGIN EXECUTE IMMEDIATE 'DROP TABLE PLANS PURGE'; EXCEPTION WHEN OTHERS THEN IF SQLCODE <> -942 THEN RAISE; END IF; END;
/

CREATE TABLE ACCOUNTS (
    accountId INTEGER NOT NULL,
    CONSTRAINT BENCH_ACCOUNTS_PK PRIMARY KEY (accountId)
);

CREATE TABLE PLANS (
    planId INTEGER NOT NULL,
    price NUMBER(12, 2) NOT NULL,
    maxProfiles INTEGER NOT NULL,
    name VARCHAR2(60) NOT NULL,
    CONSTRAINT BENCH_PLANS_PK PRIMARY KEY (planId),
    CONSTRAINT BENCH_PLANS_NAME_UK UNIQUE (name),
    CONSTRAINT BENCH_PLANS_PRICE_CK CHECK (price >= 0),
    CONSTRAINT BENCH_PLANS_PROFILES_CK CHECK (maxProfiles >= 1)
);

CREATE TABLE SUBSCRIPTIONS (
    subscriptionId INTEGER NOT NULL,
    startsAt TIMESTAMP NOT NULL,
    endsAt TIMESTAMP NOT NULL,
    ACCOUNTS_accountId INTEGER NOT NULL,
    PLANS_planId INTEGER NOT NULL,
    CONSTRAINT BENCH_SUBSCRIPTIONS_PK PRIMARY KEY (subscriptionId),
    CONSTRAINT BENCH_SUBS_ACCOUNTS_FK FOREIGN KEY (ACCOUNTS_accountId) REFERENCES ACCOUNTS (accountId),
    CONSTRAINT BENCH_SUBS_PLANS_FK FOREIGN KEY (PLANS_planId) REFERENCES PLANS (planId),
    CONSTRAINT BENCH_SUBS_WINDOW_CK CHECK (endsAt > startsAt)
);

CREATE TABLE PAYMENTS (
    paymentId INTEGER NOT NULL,
    paidAt TIMESTAMP NOT NULL,
    amount NUMBER(12, 2) NOT NULL,
    reference VARCHAR2(1200) NOT NULL,
    SUBSCRIPTIONS_subscriptionId INTEGER NOT NULL,
    CONSTRAINT BENCH_PAYMENTS_PK PRIMARY KEY (paymentId),
    CONSTRAINT BENCH_PAYMENTS_SUB_FK FOREIGN KEY (SUBSCRIPTIONS_subscriptionId)
        REFERENCES SUBSCRIPTIONS (subscriptionId),
    CONSTRAINT BENCH_PAYMENTS_SUB_UK UNIQUE (SUBSCRIPTIONS_subscriptionId),
    CONSTRAINT BENCH_PAYMENTS_AMOUNT_CK CHECK (amount >= 0)
);

CREATE TABLE BENCH_RESULT_BEFORE (
    plan_id NUMBER NOT NULL,
    nombre_plan VARCHAR2(60) NOT NULL,
    ingresos NUMBER(20, 2) NOT NULL,
    cantidad_suscripciones NUMBER NOT NULL
);

CREATE TABLE BENCH_RESULT_AFTER (
    plan_id NUMBER NOT NULL,
    nombre_plan VARCHAR2(60) NOT NULL,
    ingresos NUMBER(20, 2) NOT NULL,
    cantidad_suscripciones NUMBER NOT NULL
);

INSERT INTO PLANS (planId, price, maxProfiles, name) VALUES (1, 29900, 1, 'Basico');
INSERT INTO PLANS (planId, price, maxProfiles, name) VALUES (2, 49900, 3, 'Familiar');
INSERT INTO PLANS (planId, price, maxProfiles, name) VALUES (3, 69900, 5, 'Premium');
INSERT INTO PLANS (planId, price, maxProfiles, name) VALUES (4, 19900, 1, 'Estudiante');
INSERT INTO PLANS (planId, price, maxProfiles, name) VALUES (5, 39900, 2, 'Duo');
INSERT INTO PLANS (planId, price, maxProfiles, name) VALUES (6, 89900, 6, 'Max');
INSERT INTO PLANS (planId, price, maxProfiles, name) VALUES (7, 24900, 1, 'Cineclub');
INSERT INTO PLANS (planId, price, maxProfiles, name) VALUES (8, 299000, 5, 'Anual');

-- Una suscripción por cuenta elimina solapamientos de forma estructural.
INSERT INTO ACCOUNTS (accountId)
SELECT LEVEL
FROM dual
CONNECT BY LEVEL <= 200000;

INSERT INTO SUBSCRIPTIONS (subscriptionId, startsAt, endsAt, ACCOUNTS_accountId, PLANS_planId)
SELECT generated.id,
       generated.starts_at,
       generated.starts_at + INTERVAL '30' DAY,
       generated.id,
       generated.plan_id
FROM (
    SELECT LEVEL AS id,
           TIMESTAMP '2023-01-01 00:00:00'
               + NUMTODSINTERVAL(MOD(LEVEL * 37, 1461), 'DAY') AS starts_at,
           MOD(LEVEL * 13, 8) + 1 AS plan_id
    FROM dual
    CONNECT BY LEVEL <= 200000
) generated;

INSERT INTO PAYMENTS (paymentId, paidAt, amount, reference, SUBSCRIPTIONS_subscriptionId)
SELECT s.subscriptionId, s.startsAt, p.price,
       'BENCH-' || TO_CHAR(s.subscriptionId, 'FM0000000000'), s.subscriptionId
FROM SUBSCRIPTIONS s
JOIN PLANS p ON p.planId = s.PLANS_planId;

BEGIN
    DBMS_STATS.GATHER_TABLE_STATS(USER, 'PLANS', cascade => TRUE);
    DBMS_STATS.GATHER_TABLE_STATS(USER, 'ACCOUNTS', cascade => TRUE);
    DBMS_STATS.GATHER_TABLE_STATS(USER, 'SUBSCRIPTIONS', cascade => TRUE);
    DBMS_STATS.GATHER_TABLE_STATS(USER, 'PAYMENTS', cascade => TRUE);
END;
/

PROMPT Volumen determinista preparado en esquema aislado CINE_BENCH:
SELECT 'PLANS' AS table_name, COUNT(*) AS row_count FROM PLANS
UNION ALL SELECT 'ACCOUNTS', COUNT(*) FROM ACCOUNTS
UNION ALL SELECT 'SUBSCRIPTIONS', COUNT(*) FROM SUBSCRIPTIONS
UNION ALL SELECT 'PAYMENTS', COUNT(*) FROM PAYMENTS;

PROMPT Integridad: cero pagos faltantes, cero pagos duplicados y cero cuentas con suscripciones solapadas.
SELECT
    (SELECT COUNT(*) FROM SUBSCRIPTIONS s WHERE NOT EXISTS
       (SELECT 1 FROM PAYMENTS p WHERE p.SUBSCRIPTIONS_subscriptionId = s.subscriptionId)) AS missing_payments,
    (SELECT COUNT(*) FROM (SELECT SUBSCRIPTIONS_subscriptionId FROM PAYMENTS
       GROUP BY SUBSCRIPTIONS_subscriptionId HAVING COUNT(*) <> 1)) AS payment_cardinality_errors,
    (SELECT COUNT(*) FROM SUBSCRIPTIONS s1 JOIN SUBSCRIPTIONS s2
       ON s1.ACCOUNTS_accountId = s2.ACCOUNTS_accountId
      AND s1.subscriptionId < s2.subscriptionId
      AND s1.startsAt < s2.endsAt AND s1.endsAt > s2.startsAt) AS overlapping_periods
FROM dual;
