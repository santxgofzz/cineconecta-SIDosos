-- Entrada única del benchmark Oracle. Primero ejecuta 01_prepare_volume.sql.
WHENEVER SQLERROR EXIT SQL.SQLCODE ROLLBACK
SET DEFINE OFF
ALTER SESSION SET NLS_TIMESTAMP_FORMAT = 'YYYY-MM-DD HH24:MI:SS';
VARIABLE fecha_inicio CHAR(19)
VARIABLE fecha_fin CHAR(19)
BEGIN
    :fecha_inicio := '2026-11-01 05:00:00';
    :fecha_fin := '2026-12-01 05:00:00';
END;
/

@/benchmark/02_measure_before.sql
@/benchmark/03_create_indexes.sql
@/benchmark/04_measure_after.sql
