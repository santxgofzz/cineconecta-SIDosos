# CineConecta — Sistemas Intensivos de Datos II

Proyecto universitario de plataforma de streaming con persistencia políglota.
La aplicación combina Java 21, Spring Boot, Thymeleaf para administración,
React en el cliente y Oracle/MongoDB. Los datos de cuentas, perfiles,
suscripciones y pagos pertenecen al modelo Oracle; MongoDB conserva el catálogo
y la actividad de reproducción. Cada módulo mantiene sus contratos y fuentes
de verdad documentados.

## Requisitos y ejecución

- JDK 21 y Maven.
- MongoDB de desarrollo local o de pruebas.
- Acceso autorizado a un esquema Oracle de desarrollo.
- Docker Desktop es opcional para MongoDB local y los benchmarks aislados.

Spring no carga el archivo `.env` automáticamente. Define en el entorno de la
aplicación `ORACLE_JDBC_URL`, `ORACLE_USERNAME`, `ORACLE_PASSWORD` y
`MONGO_URI`; usa `.env.example` solo como referencia, sin guardar credenciales
reales en Git.

Para levantar MongoDB local:

```powershell
docker compose up -d mongodb
```

En el esquema Oracle de desarrollo, revisa y ejecuta en orden
`database/oracle/01_schema.sql`, `02_constraints.sql` y, una sola vez,
`03_seed.sql`. La semilla usa registros sintéticos identificados como tales.
Para la estructura de actividad MongoDB, consulta
`database/mongodb/runtime/README.md`; las semillas de actividad y catálogo
deben mantenerse en sus bases de prueba autorizadas.

Con las cuatro variables anteriores en el entorno:

```powershell
mvn spring-boot:run
```

La aplicación arranca con conexiones configuradas a ambos motores. La batería
automatizada se ejecuta con:

```powershell
mvn -B test
```

Algunas pruebas de integración usan `CINE_CATALOG_TEST_URI` o
`RUN_ORACLE_IT=true` y se omiten si no hay una base de pruebas real
configurada. Un resultado de MockMvc o Mockito no demuestra conectividad ni
integridad entre motores.

Las verificaciones de solo lectura de los informes usan
`RUN_REPORT_ORACLE_IT=true` y `RUN_REPORT_POLYGLOT_IT=true`; la segunda también
requiere `MONGO_URI` y desactiva la creación automática de índices. Resultados
observados y limitaciones están en
[`docs/evidencias/informes/integracion-real-20261129.md`](docs/evidencias/informes/integracion-real-20261129.md).
El catálogo Oracle tiene una lectura optativa separada con
`RUN_RELATIONAL_CATALOG_ORACLE_IT=true`; requiere elevar el timeout de lectura
solo para esa consulta de metadatos.

## Informes administrativos

`GET /admin/reportes` y las dos páginas de informe requieren una sesión
administrativa. Las rutas y parámetros están descritos en
[`src/main/java/co/edu/icesi/cineconecta/report/README.md`](src/main/java/co/edu/icesi/cineconecta/report/README.md).

- Ingresos y adquisiciones por plan: Oracle, rango de días local inclusivo,
  pagos asociados, totales COP y CSV.
- Consumo por plan histórico y tipo: agregación de sesiones en MongoDB,
  integración por `subscriptionId` hacia la suscripción/plan histórico de
  Oracle, minutos derivados de segundos y perfiles deduplicados.
- Los rangos de informe se interpretan en `America/Bogota` y se convierten a
  límites UTC semiabiertos para consultar los dos motores.
- Tabla, KPIs, gráficas horizontales y CSV se generan a partir del mismo
  resultado del servicio.
- La lectura integrada de noviembre 2026 encontró dos sesiones cuyo
  `subscriptionId` no se resolvió a un plan en Oracle. El informe mantiene esas
  filas visibles como “Sin plan histórico”; los responsables de Playback y
  Oracle deben reconciliar esas referencias.

El cambio de plan de una cuenta no reescribe la suscripción referenciada por la
sesión. Playback guarda `subscriptionId` al iniciar; su `watchedSeconds`
acumula eventos `WATCH`, mientras que `SEEK` mueve la posición y `PAUSE`
cierra la sesión. El informe agrega ese tiempo persistido.

Los resultados matemáticos esperados para las semillas disponibles, incluida
una discrepancia UTC en fechas del seed de facturación que debe confirmar su
responsable, están en
[`docs/specs/juan-felipe/datos-sinteticos-esperados.md`](docs/specs/juan-felipe/datos-sinteticos-esperados.md).

## Esquema relacional y catálogo

El modelo del profesor se conserva como referencia. El esquema declarado en los
scripts se documenta en
[`docs/modelos/modelo-relacional-implementado.md`](docs/modelos/modelo-relacional-implementado.md);
el inventario de objetos y las ausencias observadas en DDL están en
[`docs/modelos/catalogo-relacional.md`](docs/modelos/catalogo-relacional.md).
El script de solo lectura `database/oracle/09_catalogo_objetos.sql` permite
contrastar estos documentos con el diccionario de un Oracle autorizado. El
snapshot del esquema consultado y sus diferencias frente al DDL están en
[`docs/evidencias/oracle/catalogo-esquema-20261129.md`](docs/evidencias/oracle/catalogo-esquema-20261129.md).

## Benchmarks

Oracle es el benchmark relacional principal porque es el motor de la aplicación.
MongoDB se mide por separado con `explain("executionStats")`. Ambos runners
crean servicios Docker locales sin volúmenes persistentes ni acceso a bases
compartidas; no se debe apuntar sus scripts de preparación a una base externa.
Consulta:

- [Benchmark Oracle](database/oracle/benchmark/README.md)
- [Benchmark MongoDB](database/mongodb/benchmark/README.md)
- [Evidencias y estado de ejecución](docs/evidencias/benchmarks/README.md)

Última repetición local aislada (2026-11-29): Oracle, 200k pagos/suscripciones,
mediana 70→60 ms con resultado equivalente y cambio a índices de rango en el
plan estimado; MongoDB, 500k sesiones, en dos corridas explain 321→62 ms y
158→40 ms, con 500k→10.290 documentos examinados en ambas. Los tiempos calientes
variaron y se conservan ambos. Oracle no permitió leer el cursor real mediante
`DISPLAY_CURSOR`; los detalles, fixture temporal y gráfica están en la evidencia
enlazada. Estas medidas no representan rendimiento de producción.

Las cifras históricas de PostgreSQL se conservan únicamente como referencia
complementaria. No sustituyen una medición Oracle ni predicen su rendimiento.

## Documentación y trazabilidad

- [Enunciado oficial](docs/enunciado/EnunciadoPlataformaCineConecta.pdf)
- [Rúbrica oficial](docs/rubrica/proyecto-Eval3.pdf)
- [Decisiones y modelos](docs/modelos/)
- [Especificación, pruebas y trazabilidad de Juan Felipe](docs/specs/juan-felipe/)
- [Matriz de requisitos no funcionales](docs/specs/juan-felipe/matriz-no-funcionales.md)
- [Matriz de cumplimiento de la rúbrica](docs/specs/juan-felipe/matriz-rubrica.md)
- [Pruebas documentadas de otros módulos](docs/pruebas/)
- [Reflexión del equipo sobre uso de IA](docs/ia/uso-de-ia.md)

Los requisitos de los demás responsables se describen únicamente según código,
pruebas y documentos disponibles; la matriz de trazabilidad registra las
integraciones que requieren confirmación en motores o ramas externas.
