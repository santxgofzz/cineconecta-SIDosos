// CineConecta - Auditoría de SOLO LECTURA de la BD `cineconecta` (Atlas o local).
// No crea, modifica ni borra colecciones, índices ni documentos.
//
//   mongosh "$env:MONGO_URI" --quiet --file database/mongodb/runtime/10_audit_final_readonly.js
//
// Revisa: clasificaciones del catálogo frente a DM_AGE_RATINGS (0, 7, 12, 15, 18),
// validadores e índices esperados, sesiones abiertas duplicadas por (perfil, unidad)
// antes de crear uq_sessions_open_profile_unit, y progreso rezagado frente a la última sesión.
(function () {
  const RATINGS = [0, 7, 12, 15, 18];
  const out = { db: db.getName() };

  // --- Catálogo ---
  out.contents = db.contents.countDocuments({});
  out.contentsByStatus = db.contents.aggregate([{ $group: { _id: "$status", n: { $sum: 1 } } }, { $sort: { _id: 1 } }]).toArray();
  out.invalidRatings = db.contents.find(
    { ageRating: { $nin: RATINGS } },
    { _id: 1, title: 1, type: 1, status: 1, ageRating: 1 }
  ).toArray();

  // --- Validadores ---
  const infos = db.getCollectionInfos({});
  out.validators = infos
    .filter(c => ["contents", "admin_users", "my_list", "viewing_sessions", "viewing_progress"].includes(c.name))
    .map(c => ({
      name: c.name,
      hasValidator: !!(c.options && c.options.validator),
      level: c.options && c.options.validationLevel,
      action: c.options && c.options.validationAction,
      progressHasLastEventSeq: c.name === "viewing_progress"
        ? !!(c.options && c.options.validator && JSON.stringify(c.options.validator).includes("lastEventSeq")) : undefined,
      sessionsHasOpen: c.name === "viewing_sessions"
        ? !!(c.options && c.options.validator && JSON.stringify(c.options.validator).includes("\"open\"")) : undefined
    }));

  // --- Índices ---
  out.indexes = {};
  ["contents", "my_list", "viewing_sessions", "viewing_progress"].forEach(n => {
    out.indexes[n] = db.getCollection(n).getIndexes().map(i => i.name);
  });

  // --- Sesiones abiertas duplicadas (bloquearían el índice único parcial si tuvieran open:true) ---
  out.openSessions = db.viewing_sessions.countDocuments({ endedAt: null });
  out.openSessionsWithFlag = db.viewing_sessions.countDocuments({ open: true });
  out.duplicateOpenByUnit = db.viewing_sessions.aggregate([
    { $match: { endedAt: null } },
    { $group: { _id: { profileId: "$profileId", unitKey: "$unitKey" }, n: { $sum: 1 }, ids: { $push: "$_id" } } },
    { $match: { n: { $gt: 1 } } }
  ]).toArray();

  // --- Progreso rezagado frente a la última sesión de cada unidad (T04) ---
  const latest = db.viewing_sessions.aggregate([
    { $sort: { lastEventAt: -1, _id: -1 } },
    { $group: { _id: { profileId: "$profileId", unitKey: "$unitKey" }, sessionId: { $first: "$_id" },
                pos: { $first: "$lastPositionSeconds" }, at: { $first: "$lastEventAt" } } }
  ]).toArray();
  out.unitsWithSessions = latest.length;
  out.staleProgress = [];
  latest.forEach(l => {
    const p = db.viewing_progress.findOne({ profileId: l._id.profileId, unitKey: l._id.unitKey });
    if (!p || (l.at && p.lastActivityAt && l.at > p.lastActivityAt)) {
      out.staleProgress.push({ profileId: l._id.profileId, unitKey: l._id.unitKey, sessionId: l.sessionId,
                               sessionAt: l.at, progressAt: p ? p.lastActivityAt : null });
    }
  });
  out.progressWithoutLastEventSeq = db.viewing_progress.countDocuments({ lastEventSeq: { $exists: false } });

  printjson(out);
}());
