// Additional curated data from loadMovieDetailsDataset.js (2,295 source titles).
// Run from repository root. Preview by default; CINE_APPLY_MOVIE_EXPANSION=yes inserts.
// Source and normalization: docs/datos/movie-details-2295.md.
(function () {
  const name = process.env.CINE_MONGO_TARGET_DB;
  if (name !== db.getName() || !/^cineconecta(?:_test_[a-z0-9_]+)?$/.test(name || "")) {
    throw Error("Select the explicit target database in the URI and CINE_MONGO_TARGET_DB.");
  }
  const docs = JSON.parse(require("fs").readFileSync(
    "database/mongodb/runtime/fixtures/movies_dataset_extra.json", "utf8"));
  const ids = new Set();
  for (const d of docs) {
    if (ids.has(d._id) || !/^MV-tt\d+$/.test(d._id) || ![0, 7, 12, 15, 18].includes(d.ageRating)
        || !Number.isInteger(d.durationSeconds) || d.durationSeconds < 1) {
      throw Error("Invalid or duplicate movie fixture: " + d._id);
    }
    ids.add(d._id);
  }
  const pending = docs.filter(d => !db.contents.findOne({ $or: [
    { _id: d._id }, { title: d.title, releaseYear: Int32(d.releaseYear) }
  ] }, { _id: 1 }));
  printjson({ fixtureTitles: docs.length, alreadyPresent: docs.length - pending.length,
              pending: pending.map(d => ({ id: d._id, title: d.title })) });
  if (process.env.CINE_APPLY_MOVIE_EXPANSION !== "yes") {
    print("Preview only; no catalog documents changed.");
    return;
  }
  let inserted = 0;
  const now = new Date();
  for (const raw of pending) {
    const { _id, ...fields } = raw;
    fields.releaseYear = Int32(fields.releaseYear);
    fields.ageRating = Int32(fields.ageRating);
    fields.durationSeconds = Int32(fields.durationSeconds);
    fields.createdAt = now;
    fields.updatedAt = now;
    inserted += db.contents.updateOne({ _id }, { $setOnInsert: fields }, { upsert: true }).upsertedCount;
  }
  printjson({ inserted, existingDocumentsOverwritten: 0 });
}());
