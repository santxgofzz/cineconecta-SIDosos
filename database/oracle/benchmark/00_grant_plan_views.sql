-- Ejecutar únicamente dentro del contenedor Oracle local de benchmark.
-- Concede a CINE_BENCH solo la lectura de vistas V$ requerida por DBMS_XPLAN.DISPLAY_CURSOR.
WHENEVER SQLERROR EXIT SQL.SQLCODE ROLLBACK
SET SERVEROUTPUT ON

DECLARE
    v_user VARCHAR2(30) := SYS_CONTEXT('USERENV', 'SESSION_USER');
    v_con  VARCHAR2(30) := SYS_CONTEXT('USERENV', 'CON_NAME');
    v_db   VARCHAR2(30) := SYS_CONTEXT('USERENV', 'DB_NAME');
BEGIN
    IF v_user <> 'SYS' OR v_con <> 'FREEPDB1' OR v_db <> 'FREE' THEN
        RAISE_APPLICATION_ERROR(-20001, 'Este grant solo se permite en el Oracle Free local de benchmark.');
    END IF;
END;
/

GRANT SELECT ON SYS.V_$SQL TO CINE_BENCH;
GRANT SELECT ON SYS.V_$SQL_PLAN TO CINE_BENCH;
GRANT SELECT ON SYS.V_$SQL_PLAN_STATISTICS_ALL TO CINE_BENCH;

PROMPT Grants locales de DBMS_XPLAN aplicados a CINE_BENCH.
