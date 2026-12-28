const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_001";
const BOB_UID = "bob_uid_002";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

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

function nowPast(offsetMs = 2000) {
  return new Date(Date.now() - offsetMs);
}

test("Unauthenticated users are denied all access", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.collection(`users/${ALICE_UID}/transactions`).get());
  await assertFails(db.collection(`users/${ALICE_UID}/categories`).get());
  await assertFails(db.collection(`users/${ALICE_UID}/reportSchedules`).get());
  await assertFails(db.collection(`users/${ALICE_UID}/syncConfig`).get());
  await assertFails(
    db.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      currencyCode: "RUB",
      themeMode: "SYSTEM",
      createdAt: nowPast(),
      updatedAt: nowPast(),
    })
  );
});

test("User profile CRUD & immutable field protection", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = nowPast(5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Алиса",
      currencyCode: "RUB",
      themeMode: "LIGHT",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      currencyCode: "USD",
      updatedAt: nowPast(1000),
    })
  );

  // Reject ghost field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: nowPast(500),
    })
  );

  // Reject invalid enum
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      currencyCode: "BTC",
      updatedAt: nowPast(500),
    })
  );

  // Reject cross-user access
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      themeMode: "DARK",
      updatedAt: nowPast(500),
    })
  );
});

test("Categories CRUD, validation bounds, and isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = nowPast(5000);

  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/categories`).doc("cat_food").set({
      userId: ALICE_UID,
      name: "Продукты",
      type: "EXPENSE",
      iconKey: "shopping_cart",
      colorHex: "#0F6B4F",
      monthlyBudget: 35000,
      sortOrder: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Reject @DocumentId `id` inside payload
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/categories`).doc("cat_bad").set({
      id: "cat_bad",
      userId: ALICE_UID,
      name: "Bad",
      type: "EXPENSE",
      iconKey: "tag",
      colorHex: "#000000",
      monthlyBudget: 0,
      sortOrder: 1,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Update budget
  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/categories`).doc("cat_food").update({
      monthlyBudget: 40000,
      updatedAt: nowPast(1000),
    })
  );

  // List own categories works (empty or populated)
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/categories`).get());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/categories`).get());
});

test("Transactions CRUD, voice & sheets source, negative amount rejection, future timestamp rejection", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = nowPast(5000);

  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/transactions`).doc("tx_01").set({
      userId: ALICE_UID,
      type: "EXPENSE",
      amount: 1250.5,
      categoryId: "cat_food",
      categoryName: "Продукты",
      note: "ВкусВилл продукты",
      dateEpochDay: 20815,
      source: "VOICE",
      syncId: "sync-uuid-001",
      syncStatus: "PENDING",
      deletedFlag: false,
      clientUpdatedMs: Date.now() - 5000,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Reject zero/negative amount
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/transactions`).doc("tx_neg").set({
      userId: ALICE_UID,
      type: "EXPENSE",
      amount: -100,
      categoryId: "cat_food",
      categoryName: "Продукты",
      note: "Bad",
      dateEpochDay: 20815,
      source: "MANUAL",
      syncId: "sync-uuid-neg",
      syncStatus: "PENDING",
      deletedFlag: false,
      clientUpdatedMs: Date.now(),
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/transactions`).doc("tx_future").set({
      userId: ALICE_UID,
      type: "INCOME",
      amount: 50000,
      categoryId: "cat_salary",
      categoryName: "Зарплата",
      note: "Future",
      dateEpochDay: 20815,
      source: "MANUAL",
      syncId: "sync-uuid-fut",
      syncStatus: "PENDING",
      deletedFlag: false,
      clientUpdatedMs: Date.now(),
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Mark synced via partial update
  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/transactions`).doc("tx_01").update({
      syncStatus: "SYNCED",
      clientUpdatedMs: Date.now() - 1000,
      updatedAt: nowPast(1000),
    })
  );

  // Reject immutable createdAt modification
  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/transactions`).doc("tx_01").update({
      createdAt: nowPast(200),
      updatedAt: nowPast(200),
    })
  );

  // Bob cannot read or delete Alice's transaction
  await assertFails(bobDb.collection(`users/${ALICE_UID}/transactions`).doc("tx_01").get());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/transactions`).doc("tx_01").delete());
});

test("ReportSchedules and SyncConfig CRUD & bounds", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ts = nowPast(5000);

  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/reportSchedules`).doc("rep_daily").set({
      userId: ALICE_UID,
      title: "Вечерний отчёт",
      periodType: "DAY",
      hour: 21,
      minute: 0,
      enabled: true,
      includeIncome: true,
      includeExpense: true,
      includeBalance: true,
      includeTopCategories: true,
      includeBudgets: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/reportSchedules`).doc("rep_bad").set({
      userId: ALICE_UID,
      title: "Invalid hour",
      periodType: "DAY",
      hour: 25,
      minute: 0,
      enabled: true,
      includeIncome: true,
      includeExpense: true,
      includeBalance: true,
      includeTopCategories: false,
      includeBudgets: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/syncConfig`).doc("google_sheets").set({
      userId: ALICE_UID,
      spreadsheetId: "1BxiMVs0XRA5nFMdKvBdBZjgmUUqptlbs74OgvE2upms",
      spreadsheetTitle: "ФинТрек — Учёт",
      sheetTabName: "Операции",
      autoSync: true,
      conflictStrategy: "LATEST_WINS",
      lastSyncEpochMs: Date.now() - 10000,
      lastSyncSummary: "Отправлено: 5, загружено: 2",
      lastSyncDirection: "BIDIRECTIONAL",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertFails(
    aliceDb.collection(`users/${ALICE_UID}/syncConfig`).doc("google_sheets").update({
      accessToken: "should-never-store-tokens-here",
      updatedAt: nowPast(500),
    })
  );
});
