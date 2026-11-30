// Ejecutar después de 01_prepare_volume.js en cineconecta_benchmark.
(function () {
  const databaseName = "cineconecta_benchmark";
  const collectionName = "benchmark_viewing_sessions";
  const indexName = "ix_benchmark_period_subscription_type";
  if (db.getName() !== databaseName) {
    throw Error(`Conecta a ${databaseName}; base actual: ${db.getName()}`);
  }

  const sessions = db.getCollection(collectionName);
  if (sessions.countDocuments({}) !== 500000) {
    throw Error("Prepara primero las 500000 sesiones con 01_prepare_volume.js.");
  }
  if (sessions.getIndexes().some(index => index.name === indexName)) {
    sessions.dropIndex(indexName);
  }

  const pipeline = [
    { $match: { startedAt: {
      $gte: ISODate("2026-11-01T05:00:00Z"),
      $lt: ISODate("2026-12-01T05:00:00Z")
    } } },
    { $group: {
      _id: { subscriptionId: "$subscriptionId", contentType: "$contentTypeSnapshot" },
      sessions: { $sum: 1 },
      watchedSeconds: { $sum: "$watchedSeconds" },
      profileIds: { $addToSet: "$profileId" }
    } }
  ];

  function collectPlanDetails(value, stages, indexes) {
    if (Array.isArray(value)) {
      value.forEach(child => collectPlanDetails(child, stages, indexes));
      return;
    }
    if (value && typeof value === "object") {
      if (typeof value.stage === "string") stages.add(value.stage);
      if (typeof value.indexName === "string") indexes.add(value.indexName);
      Object.values(value).forEach(child => collectPlanDetails(child, stages, indexes));
    }
  }

  function median(values) {
    const sorted = [...values].sort((left, right) => left - right);
    return sorted[Math.floor(sorted.length / 2)];
  }

  function normalizeResults(results) {
    return results.map(row => ({
      subscriptionId: String(row._id.subscriptionId),
      contentType: row._id.contentType,
      sessions: String(row.sessions),
      watchedSeconds: String(row.watchedSeconds),
      profileIds: row.profileIds.map(String).sort()
    })).sort((left, right) =>
      left.subscriptionId.localeCompare(right.subscriptionId)
      || left.contentType.localeCompare(right.contentType));
  }

  let beforeResults;
  let afterResults;
  let beforeMeasurement;
  let afterMeasurement;

  function measure(phase) {
    const explain = sessions.explain("executionStats").aggregate(pipeline);
    const cursorStage = (explain.stages || []).find(stage => stage.$cursor)?.$cursor;
    const planRoot = cursorStage || explain;
    const stats = planRoot.executionStats || {};
    const winningPlan = planRoot.queryPlanner?.winningPlan || {};
    const stages = new Set();
    const indexes = new Set();
    collectPlanDetails(winningPlan, stages, indexes);

    const runTimesMs = [];
    let results = [];
    for (let run = 0; run < 5; run++) {
      const start = Date.now();
      results = sessions.aggregate(pipeline).toArray();
      runTimesMs.push(Date.now() - start);
    }

    const normalized = normalizeResults(results);
    if (phase === "before") beforeResults = normalized;
    else afterResults = normalized;

    const summary = {
      phase,
      mongoVersion: db.version(),
      queryWindowUtc: ["2026-11-01T05:00:00Z", "2026-12-01T05:00:00Z"],
      inputDocuments: stats.nReturned,
      totalDocsExamined: stats.totalDocsExamined,
      totalKeysExamined: stats.totalKeysExamined,
      executionTimeMillis: stats.executionTimeMillis,
      outputGroups: normalized.length,
      warmRunTimesMs: runTimesMs,
      warmRunMedianMs: median(runTimesMs),
      winningPlanStages: [...stages],
      indexNames: [...indexes],
      winningPlan,
      executionStages: planRoot.executionStats?.executionStages || null,
      aggregationStages: (explain.stages || []).map(stage => Object.keys(stage)[0])
    };
    print(`EXPLAIN_JSON_BEGIN_${phase.toUpperCase()}`);
    print(EJSON.stringify(explain, null, 2, { relaxed: false }));
    print(`EXPLAIN_JSON_END_${phase.toUpperCase()}`);
    print(`MEASUREMENT_JSON_BEGIN_${phase.toUpperCase()}`);
    print(JSON.stringify(summary, null, 2));
    print(`MEASUREMENT_JSON_END_${phase.toUpperCase()}`);
    if (phase === "before") beforeMeasurement = summary;
    else afterMeasurement = summary;
  }

  print("ANTES: solo el índice automático _id_. Las cinco ejecuciones son lecturas calientes.");
  measure("before");

  sessions.createIndex(
    { startedAt: 1, subscriptionId: 1, contentTypeSnapshot: 1 },
    { name: indexName }
  );

  print("DESPUÉS: índice temporal y de agrupación. Misma consulta y periodo.");
  measure("after");
  const beforeJson = EJSON.stringify(beforeResults, null, 0, { relaxed: false });
  const afterJson = EJSON.stringify(afterResults, null, 0, { relaxed: false });
  print("RESULT_EQUIVALENCE_JSON_BEGIN");
  print(EJSON.stringify({
    equivalent: beforeJson === afterJson,
    beforeGroups: beforeResults.length,
    afterGroups: afterResults.length,
    beforeSessionTotal: beforeResults.reduce((sum, row) => sum + Number(row.sessions), 0),
    afterSessionTotal: afterResults.reduce((sum, row) => sum + Number(row.sessions), 0),
    beforeWatchedSeconds: beforeResults.reduce((sum, row) => sum + Number(row.watchedSeconds), 0),
    afterWatchedSeconds: afterResults.reduce((sum, row) => sum + Number(row.watchedSeconds), 0)
  }, null, 2, { relaxed: false }));
  print("RESULT_EQUIVALENCE_JSON_END");
  if (beforeJson !== afterJson) throw Error("Before/after result groups are not equivalent.");
  const reduction = (before, after) => before > 0 ? Number(((before - after) * 100 / before).toFixed(2)) : null;
  print("METRICS_COMPARISON_JSON_BEGIN");
  print(JSON.stringify({
    executionTimeReductionPercent: reduction(beforeMeasurement.executionTimeMillis, afterMeasurement.executionTimeMillis),
    documentsExaminedReductionPercent: reduction(beforeMeasurement.totalDocsExamined, afterMeasurement.totalDocsExamined),
    keysExaminedBefore: beforeMeasurement.totalKeysExamined,
    keysExaminedAfter: afterMeasurement.totalKeysExamined,
    warmMedianBeforeMs: beforeMeasurement.warmRunMedianMs,
    warmMedianAfterMs: afterMeasurement.warmRunMedianMs,
    warmMedianReductionPercent: reduction(beforeMeasurement.warmRunMedianMs, afterMeasurement.warmRunMedianMs),
    outputGroupsBefore: beforeMeasurement.outputGroups,
    outputGroupsAfter: afterMeasurement.outputGroups,
    equivalenceVerified: true
  }, null, 2));
  print("METRICS_COMPARISON_JSON_END");
  printjson({ indexes: sessions.getIndexes() });
  const storage = db.runCommand({ collStats: collectionName, scale: 1 });
  printjson({
    collectionStats: {
      count: storage.count,
      documentBytes: storage.size,
      storageBytes: storage.storageSize,
      totalIndexBytes: storage.totalIndexSize,
      indexSizesBytes: storage.indexSizes
    }
  });
}());
