# Catálogo Oracle después de integrar develop — 2026-11-29

## Ejecución

Se ejecutó `RelationalObjectCatalogOracleIntegrationTest` con el perfil Spring
`shared`, cargando `.env` solo al proceso de Maven. El test consulta metadatos de
`USER_*` y `ALL_*`; no ejecuta DDL ni modifica filas. Resultado: 1 test, 0 fallos,
0 errores, 0 omitidos. Oracle respondió `ESTUD/ESTUD` y el esquema actual
coincidió con el usuario de sesión. No se guardaron valores de conexión.

Comando reproducible en PowerShell, suponiendo que `.env` contiene los secretos
locales y está excluido de Git:

```powershell
Get-Content .env | ForEach-Object { if ($_ -match '^\s*([^#][^=]+)=(.*)$') { [Environment]::SetEnvironmentVariable($matches[1].Trim(), $matches[2].Trim(), 'Process') } }
$env:SPRING_PROFILES_ACTIVE = 'shared'
$env:RUN_RELATIONAL_CATALOG_ORACLE_IT = 'true'
$env:ORACLE_READ_TIMEOUT_MS = '60000'
mvn -B -Dtest=RelationalObjectCatalogOracleIntegrationTest test
```

## Diferencias observadas contra el DDL integrado

- El esquema contiene 15 tablas: las siete de CineConecta (cinco principales y
  dos auxiliares) y ocho académicas. Las siete tablas de CineConecta tienen 30
  columnas en total.
- `PROFILES` sigue teniendo siete columnas. Junto con `MAXAGERATING` e
  `ISACTIVE`, aún existen `DM_AGE_RATINGS_AGEVALUE` y
  `DM_PROFILE_STATES_STATECODE`. Sus FKs `PROFILES_AGE_RATINGS_FK` y
  `PROFILES_STATES_FK` apuntan a las columnas duplicadas. El DDL actual de
  `develop` elimina esas dos columnas redundantes y tiene cinco columnas en
  `PROFILES`.
- El test no encontró checks de negocio en las siete tablas CineConecta. Sí
  encontró PKs, FKs y las restricciones UNIQUE básicas; no observó la
  unicidad de pago por suscripción ni de referencia, los checks de facturación
  o los dos índices funcionales definidos por scripts.
- `USER_SEQUENCES` no contiene secuencias propias. `ALL_SEQUENCES` muestra las
  cuatro secuencias conocidas bajo otro owner; `ALL_SYNONYMS` no muestra
  sinónimos para esos nombres. Hay grants directos de lectura sobre esos
  objetos, pero este inventario no demuestra cómo se resuelven las referencias
  en todos los flujos de escritura.
- El inventario tampoco encontró vistas, triggers, procedimientos o funciones
  persistentes en el esquema de sesión.

La conclusión es que los cambios DDL de `develop` y los scripts de refuerzo de
Santiago **no están desplegados completamente en el esquema Oracle consultado**.
No se aplicaron scripts porque esto requiere coordinación con el propietario de
facturación y alteraría el esquema compartido.

La salida detallada del test queda en los reportes locales de Surefire; este
resumen conserva las observaciones relevantes sin incluir secretos ni datos de
cuentas. El test fuente es
[`RelationalObjectCatalogOracleIntegrationTest.java`](../../../src/test/java/co/edu/icesi/cineconecta/report/RelationalObjectCatalogOracleIntegrationTest.java).
