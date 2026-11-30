(function verifyReportDateBoundaries() {
  const collectionName = `report_date_boundary_fixture_${Date.now()}`;
  const fixture = db.getCollection(collectionName);
  const from = ISODate("2026-11-01T05:00:00.000Z");
  const until = ISODate("2026-11-02T05:00:00.000Z");

  try {
    fixture.insertMany([
      {
        _id: "before-lower-crosses-into-window",
        subscriptionId: 88001,
        contentTypeSnapshot: "movie",
        profileId: 7999,
        startedAt: ISODate("2026-11-01T04:59:59.999Z"),
        endedAt: ISODate("2026-11-01T05:00:20.000Z"),
        watchedSeconds: 900
      },
      {
        _id: "at-lower-inclusive",
        subscriptionId: 88001,
        contentTypeSnapshot: "movie",
        profileId: 7001,
        startedAt: from,
        endedAt: ISODate("2026-11-01T05:02:00.000Z"),
        watchedSeconds: 60
      },
      {
        _id: "inside-window",
        subscriptionId: 88001,
        contentTypeSnapshot: "movie",
        profileId: 7001,
        startedAt: ISODate("2026-11-01T12:00:00.000Z"),
        endedAt: ISODate("2026-11-01T12:02:00.000Z"),
        watchedSeconds: 120
      },
      {
        _id: "before-upper-crosses-into-next-day",
        subscriptionId: 88001,
        contentTypeSnapshot: "movie",
        profileId: 7002,
        startedAt: ISODate("2026-11-02T04:59:59.999Z"),
        endedAt: ISODate("2026-11-02T05:00:20.000Z"),
        watchedSeconds: 30
      },
      {
        _id: "at-upper-exclusive",
        subscriptionId: 88001,
        contentTypeSnapshot: "movie",
        profileId: 7998,
        startedAt: until,
        endedAt: ISODate("2026-11-02T05:01:00.000Z"),
        watchedSeconds: 999
      },
      {
        _id: "after-upper-exclusive",
        subscriptionId: 88001,
        contentTypeSnapshot: "movie",
        profileId: 7997,
        startedAt: ISODate("2026-11-02T05:00:00.001Z"),
        endedAt: ISODate("2026-11-02T05:01:00.000Z"),
        watchedSeconds: 999
      }
    ]);

    const result = fixture.aggregate([
      { $match: { startedAt: { $gte: from, $lt: until } } },
      {
        $group: {
          _id: { subscriptionId: "$subscriptionId", contentType: "$contentTypeSnapshot" },
          sessionCount: { $sum: 1 },
          watchedSeconds: { $sum: "$watchedSeconds" },
          profileIds: { $addToSet: "$profileId" }
        }
      }
    ]).toArray();

    if (result.length !== 1) throw new Error(`Expected one group; found ${result.length}.`);
    const row = result[0];
    if (Number(row.sessionCount) !== 3) throw new Error(`Expected 3 sessions; found ${row.sessionCount}.`);
    if (Number(row.watchedSeconds) !== 210) throw new Error(`Expected 210 watched seconds; found ${row.watchedSeconds}.`);
    const profileIds = row.profileIds.map(Number).sort((left, right) => left - right);
    if (JSON.stringify(profileIds) !== JSON.stringify([7001, 7002])) {
      throw new Error(`Unexpected distinct profiles: ${JSON.stringify(profileIds)}.`);
    }

    print("REPORT_DATE_BOUNDARY_JSON_BEGIN");
    print(JSON.stringify({
      database: db.getName(),
      collection: collectionName,
      boundsUtc: { fromInclusive: from.toISOString(), untilExclusive: until.toISOString() },
      expected: { sessions: 3, watchedSeconds: 210, distinctProfiles: [7001, 7002] },
      actual: { sessions: Number(row.sessionCount), watchedSeconds: Number(row.watchedSeconds), distinctProfiles: profileIds },
      verifies: [
        "start exactly at lower bound is included",
        "start before lower bound is excluded even if endedAt is inside",
        "start just before upper bound is included even if endedAt crosses into next local day",
        "start exactly at upper bound is excluded",
        "profile IDs are deduplicated across included sessions"
      ],
      equivalent: true
    }, null, 2));
    print("REPORT_DATE_BOUNDARY_JSON_END");
  } finally {
    fixture.drop();
  }
}());
