-- Entrada única del benchmark Oracle. Primero ejecuta 01_prepare_volume.sql.
WHENEVER SQLERROR EXIT SQL.SQLCODE ROLLBACK
SET DEFINE OFF
VARIABLE fecha_inicio TIMESTAMP
VARIABLE fecha_fin TIMESTAMP
BEGIN
    :fecha_inicio := TO_TIMESTAMP('2026-11-01 05:00:00', 'YYYY-MM-DD HH24:MI:SS');
    :fecha_fin := TO_TIMESTAMP('2026-12-01 05:00:00', 'YYYY-MM-DD HH24:MI:SS');
END;
/

@/benchmark/02_measure_before.sql
@/benchmark/03_create_indexes.sql
@/benchmark/04_measure_after.sql
