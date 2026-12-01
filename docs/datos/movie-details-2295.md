# Dataset de 2.295 títulos y ampliación del catálogo

Se identificó y el usuario confirmó el dataset `loadMovieDetailsDataset.js` de
2.295 títulos. La copia inspeccionada está en
[Naxus28/mongodb-tutorial](https://github.com/Naxus28/mongodb-tutorial/blob/master/loadMovieDetailsDataset.js),
blob `233493c7ee0411f5452d5395e4f3896cbf11e020`. El repositorio ya citaba ese
nombre como origen de su semilla de 48 películas y documentales; los 48 títulos
se encontraron en esta copia y estaban publicados en Atlas.

Es un dataset de detalles de películas usado en ejemplos de MongoDB. No se
presenta como un inventario vigente o exclusivo de Netflix. Se analizó su
contenido como datos, sin ejecutar el script original que elimina y recrea su
colección de ejemplo.

## Selección y normalización

La fuente contiene 2.295 registros `movie`, de los cuales 1.863 tienen duración
positiva y 1.599 no informan certificado de edad. No se cargó indiscriminadamente
el conjunto completo. Se seleccionaron 24 títulos adicionales con identificador
IMDb, duración positiva, dirección, reparto, carátula y certificado reconocido.
Se distribuyeron en cuatro clasificaciones para ampliar los casos de prueba:
cuatro de clasificación 0, seis de 7, ocho de 12 y seis de 18. Dentro de cada
grupo se priorizaron valoración y votos IMDb de la copia del dataset.

- ID estable `MV-<imdbId>`, sin modificar los 48 IDs originales.
- Duración original en minutos convertida a segundos enteros.
- Certificados: G → 0; PG → 7; PG-13 → 12; R/TV-MA → 18, siguiendo la
  convención de la semilla de demostración. Se excluyeron certificados ausentes
  o no mapeados.
- Los dos títulos con género Documentary se adaptaron al tipo `documentary` y
  sus temas; los otros 22 usan `movie` y reparto. No se inventaron personajes.
- Audio `en` y subtítulos `es` son metadatos sintéticos de demostración para la
  reproducción simulada, como en la semilla anterior; la fuente no aporta esos
  idiomas. Se seleccionaron títulos que incluyen USA entre sus países.
- Las sinopsis de los títulos añadidos describen año y dirección con datos
  verificables de la fuente. No se copiaron sus argumentos completos.

## Títulos incorporados

| Clasificación | Títulos |
|---|---|
| 0 | Toy Story; Planet of the Apes; The Straight Story; The Little Mermaid |
| 7 | The Empire Strikes Back; Return of the Jedi; AC/DC: Let There Be Rock; The Truman Show; Groundhog Day; A Christmas Story |
| 12 | Once Upon a Time in the West; Ferris Bueller's Day Off; As Good as It Gets; Dawn of the Planet of the Apes; I Am Sam; The Naked Gun; Star Trek: First Contact; DC Showcase Original Shorts Collection |
| 18 | The Godfather: Part II; Louis C.K.: Shameless; Terminator 2: Judgment Day; Alien; Once Upon a Time in America; L.A. Confidential |

Los nombres completos, IDs, carátulas y metadatos están en
[`movies_dataset_extra.json`](../../database/mongodb/runtime/fixtures/movies_dataset_extra.json).

## Carga y verificación

Desde la raíz del repositorio, con la URI configurada fuera de Git:

```powershell
$env:CINE_MONGO_TARGET_DB = 'cineconecta'
# Vista previa, sin escrituras.
mongosh $env:MONGO_URI --file database/mongodb/runtime/12_expand_movies_dataset.js
# Aplicación explícita.
$env:CINE_APPLY_MOVIE_EXPANSION = 'yes'
try {
    mongosh $env:MONGO_URI --file database/mongodb/runtime/12_expand_movies_dataset.js
    if ($LASTEXITCODE -ne 0) { throw 'Falló la ampliación' }
} finally {
    Remove-Item Env:CINE_APPLY_MOVIE_EXPANSION -ErrorAction SilentlyContinue
}
```

El script usa `$setOnInsert`, omite IDs o pares título/año ya existentes y no
sobrescribe ediciones. Primera ejecución en Atlas: 24 inserciones; segunda:
cero. Los 24 documentos se verificaron contra el esquema versionado antes de
insertar; después se verificó el catálogo almacenado completo. El total pasó de
56 a 80 títulos, con 78 publicados, uno borrador y uno retirado.

La prueba optativa `SharedPlaybackSmokeIntegrationTest` recorre registro, login,
compra, perfil, detalle, inicio, SEEK, PAUSE, Continuar viendo y reanudación con
Iron Man, Toy Story y AC/DC: Let There Be Rock. Usa registros temporales propios
y los limpia en ambas bases al finalizar.
