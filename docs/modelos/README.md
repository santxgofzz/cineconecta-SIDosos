# Modelos implementados

- [MongoDB en PNG](diagrama-mongo.png) y [PDF vectorial](diagrama-mongo.pdf):
  cinco colecciones, variantes embebidas, referencias lógicas, snapshots,
  apertura de sesiones, secuencia de eventos e índices.
- [Modelo relacional actual](modelo-relacional.pdf): siete tablas y 28 columnas
  del DDL. Muestra las FKs directas de `PROFILES` a edad y estado, sin columnas
  redundantes, y las reglas transaccionales que complementan las constraints.
- [Diccionario relacional](modelo-relacional-implementado.md),
  [catálogo de objetos Oracle](catalogo-relacional.md) y
  [diccionario BSON](catalogo-mongodb.md).
- [PDF relacional histórico](modelo-relacional-historico.pdf): se conserva
  como antecedente; no representa el esquema vigente.

Los diagramas describen el modelo del código. El despliegue real se documenta
por separado: [evidencia del 30 de noviembre](../evidencias/atlas-despliegue-20261130.md).
En particular, no se presume instalado un validador por aparecer dibujado:
`collMod` continúa pendiente con una cuenta autorizada de despliegue.

Para regenerar los artefactos, usar Python con `reportlab` y `pypdfium2`:

```powershell
python docs/modelos/generar_diagramas.py
```

La estructura relacional se lee del `01_schema.sql`, con comprobación de siete
tablas y 28 columnas. Las colecciones se contrastaron con `document/*.java` y
los validadores de `database/mongodb/runtime/`. Cada PDF generado tiene una sola
página horizontal; el PNG Mongo se renderiza desde su PDF. El script conserva
el PDF previo una sola vez como histórico y no accede a bases de datos.
