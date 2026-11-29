// Corrige exclusivamente las dos clasificaciones antiguas del catálogo de demostración.
(function () {
  const name = process.env.CINE_MONGO_TARGET_DB;
  if (!name || db.getName() !== name || !/^cineconecta(?:_test_[a-z0-9_]+)?$/.test(name)) {
    throw Error("Selecciona cineconecta o cineconecta_test_* en la URI y CINE_MONGO_TARGET_DB.");
  }

  const changes = [
    { id: "CNT-006", title: "El último vuelo", type: "movie", from: 16, to: 18 },
    { id: "CNT-008", title: "Código nocturno", type: "series", from: 13, to: 15 }
  ];
  const pending = [];
  for (const change of changes) {
    const { id, title, type, from, to } = change;
    const content = db.contents.findOne({ _id: id, title, type }, { ageRating: 1, updatedAt: 1 });
    if (!content || !(content.updatedAt instanceof Date)) {
      throw Error(id + " no coincide con el contenido esperado.");
    }
    const rating = Number(content.ageRating);
    if (rating === to) {
      print(id + ": clasificación " + to + " ya aplicada.");
      continue;
    }
    if (rating !== from) throw Error(id + " tiene una clasificación inesperada: " + rating);
    print(id + ": " + from + " -> " + to);
    pending.push({ ...change, revision: content.updatedAt });
  }

  if (process.env.CINE_APPLY_CATALOG_RECLASSIFICATION !== "yes") {
    print("Vista previa. Escribe CINE_APPLY_CATALOG_RECLASSIFICATION=yes para aplicar.");
    return;
  }
  for (const { id, title, type, from, to, revision } of pending) {
    const updatedAt = new Date(Math.max(Date.now(), revision.getTime() + 1));
    const result = db.contents.updateOne({ _id: id, title, type, ageRating: Int32(from), updatedAt: revision },
      { $set: { ageRating: Int32(to), updatedAt } });
    if (result.modifiedCount !== 1) throw Error(id + " cambió durante la operación. Repite la revisión.");
    print(id + ": clasificación guardada.");
  }
}());
