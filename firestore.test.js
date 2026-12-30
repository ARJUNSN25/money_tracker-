const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";
const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validExpense(userId, overrides = {}) {
  const past = new Date(Date.now() - 5000);
  return {
    userId,
    title: "Lunch at canteen",
    amountMinor: 12050,
    category: "FOOD",
    paymentMethod: "PHONEPE",
    dateEpochDay: 20450,
    note: "With friends",
    receiptAttached: false,
    createdAt: past,
    updatedAt: past,
    ...overrides,
  };
}

function validSummary(userId, overrides = {}) {
  return {
    userId,
    yearMonth: 2026 * 12 + 11,
    totalMinor: 45050,
    expenseCount: 3,
    dailyTotals: { "5": 30000, "28": 15050 },
    updatedAt: new Date(Date.now() - 2000),
    ...overrides,
  };
}

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated user cannot read or write preferences, expenses, or summaries", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("expenses").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("summaries").doc("2026-12").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("expenses").doc("exp_1").set(validExpense(ALICE_UID))
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("summaries").doc("2026-12").set(validSummary(ALICE_UID))
  );
});

test("Owner can merge-write currency preferences without extra read; invalid values denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const userDoc = aliceDb.collection("users").doc(ALICE_UID);

  // Merge create path (replaces prior get() + set()/update())
  await assertSucceeds(
    userDoc.set(
      {
        userId: ALICE_UID,
        currencyCode: "INR",
        updatedAt: new Date(Date.now() - 2000),
      },
      { merge: true }
    )
  );
  await assertSucceeds(userDoc.get());
  // Merge update path
  await assertSucceeds(
    userDoc.set(
      {
        userId: ALICE_UID,
        currencyCode: "USD",
        updatedAt: new Date(Date.now() - 1000),
      },
      { merge: true }
    )
  );

  // Unsupported currency must fail
  await assertFails(
    userDoc.set(
      {
        userId: ALICE_UID,
        currencyCode: "XYZ",
        updatedAt: new Date(Date.now() - 1000),
      },
      { merge: true }
    )
  );
  // Listing all users must fail
  await assertFails(aliceDb.collection("users").get());
  // Ghost field must fail
  await assertFails(
    userDoc.update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Owner can run paginated composite-ordered expense queries, CRUD, and scoped month query", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const expensesRef = aliceDb.collection("users").doc(ALICE_UID).collection("expenses");

  const paginatedQuery = expensesRef
    .orderBy("dateEpochDay", "desc")
    .orderBy("createdAt", "desc")
    .limit(25);

  // Empty collection list must succeed
  await assertSucceeds(paginatedQuery.get());

  // Valid creates
  const t1 = new Date(Date.now() - 10000);
  const t2 = new Date(Date.now() - 5000);
  await assertSucceeds(expensesRef.doc("exp_1").set(validExpense(ALICE_UID, { dateEpochDay: 20450, createdAt: t1, updatedAt: t1 })));
  await assertSucceeds(expensesRef.doc("exp_2").set(validExpense(ALICE_UID, { dateEpochDay: 20450, createdAt: t2, updatedAt: t2 })));

  // Composite query + cursor pagination + scoped month backfill query succeed
  await assertSucceeds(paginatedQuery.get());
  await assertSucceeds(paginatedQuery.startAfter(20450, t2).get());
  await assertSucceeds(
    expensesRef.where("dateEpochDay", ">=", 20420).where("dateEpochDay", "<=", 20450).get()
  );

  // Valid partial update preserves createdAt and userId
  await assertSucceeds(
    expensesRef.doc("exp_1").update({
      title: "Dinner at home",
      amountMinor: 25000,
      paymentMethod: "CASH",
      note: "Updated note",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Owner can delete
  await assertSucceeds(expensesRef.doc("exp_1").delete());
});

test("Rejects whitespace titles, invalid expenses, immutable mutations, ghost fields, and future timestamps", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const expensesRef = aliceDb.collection("users").doc(ALICE_UID).collection("expenses");

  await assertSucceeds(expensesRef.doc("exp_base").set(validExpense(ALICE_UID)));

  // Storing @DocumentId `id` field must fail
  await assertFails(expensesRef.doc("exp_id").set({ ...validExpense(ALICE_UID), id: "exp_id" }));
  // Non-positive amount must fail
  await assertFails(expensesRef.doc("exp_zero").set(validExpense(ALICE_UID, { amountMinor: 0 })));
  await assertFails(expensesRef.doc("exp_neg").set(validExpense(ALICE_UID, { amountMinor: -50 })));
  // Blank, whitespace-only, or oversized title must fail
  await assertFails(expensesRef.doc("exp_blank").set(validExpense(ALICE_UID, { title: "" })));
  await assertFails(expensesRef.doc("exp_spaces").set(validExpense(ALICE_UID, { title: "   " })));
  await assertFails(expensesRef.doc("exp_long").set(validExpense(ALICE_UID, { title: "a".repeat(121) })));
  // Invalid category or paymentMethod must fail
  await assertFails(expensesRef.doc("exp_cat").set(validExpense(ALICE_UID, { category: "CRYPTO" })));
  await assertFails(expensesRef.doc("exp_pay").set(validExpense(ALICE_UID, { paymentMethod: "BARTER" })));
  // Oversized note must fail
  await assertFails(expensesRef.doc("exp_note").set(validExpense(ALICE_UID, { note: "n".repeat(301) })));
  // Future timestamp must fail
  await assertFails(
    expensesRef.doc("exp_future").set(validExpense(ALICE_UID, { createdAt: new Date(Date.now() + 60000) }))
  );
  // Immutable createdAt mutation must fail
  await assertFails(
    expensesRef.doc("exp_base").update({
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  // Ghost field update must fail
  await assertFails(
    expensesRef.doc("exp_base").update({
      verified: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Owner can manage own monthly summary; invalid keys, negatives, oversized maps, list, and cross-user denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const summariesRef = aliceDb.collection("users").doc(ALICE_UID).collection("summaries");

  await assertSucceeds(summariesRef.doc("2026-12").set(validSummary(ALICE_UID)));
  await assertSucceeds(summariesRef.doc("2026-12").get());
  await assertSucceeds(
    summariesRef.doc("2026-12").update({
      totalMinor: 50000,
      expenseCount: 4,
      dailyTotals: { "5": 30000, "28": 20000 },
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Listing all summaries is disabled (UI only reads current month doc)
  await assertFails(summariesRef.get());
  // Invalid month key format rejected
  await assertFails(summariesRef.doc("2026-13").set(validSummary(ALICE_UID)));
  await assertFails(summariesRef.doc("bad-key").set(validSummary(ALICE_UID)));
  // Negative total/count rejected
  await assertFails(summariesRef.doc("2026-11").set(validSummary(ALICE_UID, { totalMinor: -1 })));
  await assertFails(summariesRef.doc("2026-11").set(validSummary(ALICE_UID, { expenseCount: -1 })));
  // Oversized dailyTotals (> 31 entries) rejected
  const tooManyDays = {};
  for (let d = 1; d <= 32; d++) tooManyDays[String(d)] = 100;
  await assertFails(summariesRef.doc("2026-10").set(validSummary(ALICE_UID, { dailyTotals: tooManyDays })));
  // Immutable yearMonth mutation rejected
  await assertFails(
    summariesRef.doc("2026-12").update({
      yearMonth: 2027 * 12,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  // Ghost field rejected
  await assertFails(
    summariesRef.doc("2026-12").update({
      extra: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Cross-user access to preferences, expenses, and summaries is denied", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const adminDb = context.firestore();
    await adminDb.collection("users").doc(BOB_UID).set({
      userId: BOB_UID,
      currencyCode: "EUR",
      updatedAt: new Date(Date.now() - 5000),
    });
    await adminDb.collection("users").doc(BOB_UID).collection("expenses").doc("bob_exp").set(validExpense(BOB_UID));
    await adminDb.collection("users").doc(BOB_UID).collection("summaries").doc("2026-12").set(validSummary(BOB_UID));
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("users").doc(BOB_UID).get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("expenses").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("expenses").doc("bob_exp").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("summaries").doc("2026-12").get());
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("summaries").doc("2026-12").set(validSummary(ALICE_UID))
  );
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).collection("expenses").doc("bob_exp").update({
      title: "Hijacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("expenses").doc("bob_exp").delete());
  // Spoofing userId under own path must fail
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("expenses").doc("spoof").set(validExpense(BOB_UID))
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("summaries").doc("2026-11").set(validSummary(BOB_UID))
  );
});
