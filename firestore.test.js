const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_pilot_01";
const BOB_UID = "bob_pilot_02";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validProfile(uid, ts) {
  return {
    userId: uid,
    displayName: "Commander Nova",
    totalStars: 0,
    completedLevels: 0,
    totalOrbs: 0,
    controlMode: "HYBRID",
    sensitivity: 1.0,
    hapticsEnabled: true,
    soundEnabled: true,
    createdAt: ts,
    updatedAt: ts,
  };
}

function validLevelProgress(uid, levelNumber, ts) {
  return {
    userId: uid,
    levelNumber,
    bestTimeMs: 24500,
    stars: 3,
    bestOrbs: 8,
    completedCount: 1,
    createdAt: ts,
    updatedAt: ts,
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

test("Unauthenticated users cannot read or write profiles or level progress", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set(validProfile(ALICE_UID, now))
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("level_progress")
      .get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("level_progress")
      .doc("level_1")
      .set(validLevelProgress(ALICE_UID, 1, now))
  );
});

test("Owner can create, read, and run allowed action updates on PilotProfile", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set(validProfile(ALICE_UID, created))
  );
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).get());

  // Action 1: Update settings
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      controlMode: "TILT",
      sensitivity: 1.5,
      hapticsEnabled: false,
      soundEnabled: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Action 2: Update aggregate stats
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      totalStars: 6,
      completedLevels: 2,
      totalOrbs: 15,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject ghost field / shadow update
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject mutating createdAt
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject invalid controlMode enum
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      controlMode: "HACKED",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      totalStars: 9,
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

test("Owner can create, list, and update LevelProgress; immutable fields protected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);

  // Empty subcollection list query must succeed (matches observeLevelProgress)
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("level_progress")
      .get()
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("level_progress")
      .doc("level_1")
      .set(validLevelProgress(ALICE_UID, 1, created))
  );

  // Partial update on improved run
  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("level_progress")
      .doc("level_1")
      .update({
        bestTimeMs: 19200,
        stars: 3,
        bestOrbs: 10,
        completedCount: 2,
        updatedAt: new Date(Date.now() - 1000),
      })
  );

  // Reject changing immutable levelNumber
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("level_progress")
      .doc("level_1")
      .update({
        levelNumber: 2,
        updatedAt: new Date(Date.now() - 500),
      })
  );

  // Reject out-of-range stars or @DocumentId 'id' leakage
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("level_progress")
      .doc("level_2")
      .set({
        id: "level_2",
        ...validLevelProgress(ALICE_UID, 2, created),
      })
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("level_progress")
      .doc("level_3")
      .set({
        ...validLevelProgress(ALICE_UID, 3, created),
        stars: 5,
      })
  );
});

test("Cross-user isolation: Alice cannot read, list, or write Bob's data", async () => {
  const created = new Date(Date.now() - 5000);
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await db.collection("users").doc(BOB_UID).set(validProfile(BOB_UID, created));
    await db
      .collection("users")
      .doc(BOB_UID)
      .collection("level_progress")
      .doc("level_1")
      .set(validLevelProgress(BOB_UID, 1, created));
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("users").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).get());
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).update({
      displayName: "Hijacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("level_progress")
      .get()
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("level_progress")
      .doc("level_1")
      .get()
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(BOB_UID)
      .collection("level_progress")
      .doc("level_1")
      .update({
        bestTimeMs: 1000,
        updatedAt: new Date(Date.now() - 1000),
      })
  );
});
