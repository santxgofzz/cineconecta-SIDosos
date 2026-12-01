// Integration regression: only test_final_session_migration is written/dropped.
// Run from repository root with CINE_MONGO_TARGET_DB=cineconecta and Atlas URI.
const fs = require("fs");
const source = fs.readFileSync("database/mongodb/runtime/11_migrate_open_sessions.js", "utf8")
  .replaceAll("db.viewing_sessions", 'db.getCollection("test_final_session_migration")');
fs.mkdirSync("target", { recursive: true });
fs.writeFileSync("target/test-session-migration-implementation.js", source);
process.env.CINE_APPLY_OPEN_SESSIONS = "yes";
const c = db.getCollection("test_final_session_migration");
if (c.countDocuments({}) !== 0) throw Error("Test collection already contains documents");
try {
  c.insertMany([
    { _id: "old", profileId: Long(15), unitKey: "test", startedAt: ISODate("2026-11-20T12:00:00Z"),
      lastEventAt: ISODate("2026-11-20T12:01:00Z"), lastEventSeq: Int32(2),
      lastPositionSeconds: Int32(60), watchedSeconds: Int32(60) },
    { _id: "new", profileId: Long(15), unitKey: "test", startedAt: ISODate("2026-11-20T13:00:00Z"),
      lastEventAt: ISODate("2026-11-20T13:01:00Z"), lastEventSeq: Int32(1),
      lastPositionSeconds: Int32(20), watchedSeconds: Int32(20) }
  ]);
  load("target/test-session-migration-implementation.js");
  if (c.countDocuments({ endedAt: null, open: true }) !== 1) throw Error("Expected one open session");
  const old = c.findOne({ _id: "old" });
  if (old.endReason !== "interrupted" || old.watchedSeconds !== 60 || old.lastPositionSeconds !== 60
      || old.lastEventSeq !== 2
      || c.countDocuments({ _id: "old", endedAt: ISODate("2026-11-20T13:00:00Z"),
                           lastEventAt: ISODate("2026-11-20T12:01:00Z") }) !== 1) {
    throw Error("Historical session fields were corrupted");
  }
  load("target/test-session-migration-implementation.js");
  if (c.countDocuments({ endedAt: null, open: true }) !== 1) throw Error("Migration is not idempotent");
  print("PASS: duplicate closure preserves history; rerun is idempotent");
} finally {
  c.drop();
}
