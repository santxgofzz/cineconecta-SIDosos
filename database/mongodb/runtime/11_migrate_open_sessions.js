// Run with all application instances stopped, after 01_playback_activity.js.
// Preview by default; CINE_APPLY_OPEN_SESSIONS=yes applies CAS updates.
(function () {
  if (process.env.CINE_MONGO_TARGET_DB !== db.getName() || db.getName() !== "cineconecta") {
    throw Error("Select cineconecta explicitly in the URI and CINE_MONGO_TARGET_DB.");
  }
  const apply = process.env.CINE_APPLY_OPEN_SESSIONS === "yes";
  const open = db.viewing_sessions.find({ endedAt: null }).sort({ startedAt: -1, _id: -1 }).toArray();
  const winners = new Map();
  for (const s of open) {
    const key = String(s.profileId) + ":" + s.unitKey;
    const winner = winners.get(key);
    if (!winner) winners.set(key, s);
    printjson({ sessionId: s._id, action: winner ? "interrupt-duplicate" : "mark-open", apply });
    if (!apply) continue;
    const expected = { _id: s._id, endedAt: null, lastEventSeq: s.lastEventSeq };
    const update = winner
      ? { $set: { endedAt: new Date(Math.max(winner.startedAt.getTime(), s.lastEventAt?.getTime() || s.startedAt.getTime())),
                   endReason: "interrupted" }, $unset: { open: "" } }
      : { $set: { open: true } };
    // Preserve event order, position, consumed time and historical duration snapshots.
    if (db.viewing_sessions.updateOne(expected, update).matchedCount !== 1) {
      throw Error("Session changed during migration. Stop every backend and rerun.");
    }
  }
  if (apply) {
    db.viewing_sessions.updateMany({ endedAt: { $ne: null }, open: true }, { $unset: { open: "" } });
    const duplicates = db.viewing_sessions.aggregate([
      { $match: { endedAt: null } },
      { $group: { _id: { profileId: "$profileId", unitKey: "$unitKey" }, n: { $sum: 1 } } },
      { $match: { n: { $gt: 1 } } }
    ]).toArray();
    if (duplicates.length) throw Error("Open duplicates remain; migration incomplete.");
  }
}());
