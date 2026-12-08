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

function validInitialProfile(uid, timestamp) {
  return {
    userId: uid,
    coins: 150,
    highestUnlockedStage: 1,
    totalKills: 0,
    killsWin95: 0,
    killsWinXp: 0,
    killsWin7: 0,
    killsWin11: 0,
    killsStickman: 0,
    killsBoss: 0,
    equippedWeaponId: "pistol",
    unlockedWeapons: ["pistol"],
    weaponDamageLevels: { pistol: 1 },
    weaponFireRateLevels: { pistol: 1 },
    weaponCapacityLevels: { pistol: 1 },
    stageStars: {},
    createdAt: timestamp,
    updatedAt: timestamp,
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

test("Unauthenticated user cannot read or write user profiles", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").get());
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .set(validInitialProfile(ALICE_UID, new Date(Date.now() - 1000)))
  );
});

test("Authenticated owner can create profile, upgrade weapon in shop, and commit stage tally", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  // Create initial profile (no @DocumentId `id` field)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set(validInitialProfile(ALICE_UID, created))
  );

  // Read own profile
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).get());

  // Shop action: unlock dual_smg, equip it, spend coins, upgrade pistol damage
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      coins: 50,
      equippedWeaponId: "dual_smg",
      unlockedWeapons: ["pistol", "dual_smg"],
      weaponDamageLevels: { pistol: 2, dual_smg: 1 },
      weaponFireRateLevels: { pistol: 1, dual_smg: 1 },
      weaponCapacityLevels: { pistol: 1, dual_smg: 1 },
      updatedAt: new Date(Date.now() - 2000),
    })
  );

  // Stage completion action: record kills, coins, stage stars, unlock stage 2
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      coins: 240,
      highestUnlockedStage: 2,
      totalKills: 18,
      killsWin95: 4,
      killsWinXp: 4,
      killsWin7: 2,
      killsWin11: 2,
      killsStickman: 6,
      killsBoss: 0,
      stageStars: { stage_1: 3 },
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Cross-user access and collection scraping are denied", async () => {
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context
      .firestore()
      .collection("users")
      .doc(BOB_UID)
      .set(validInitialProfile(BOB_UID, new Date(Date.now() - 10000)));
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(aliceDb.collection("users").doc(BOB_UID).get());
  await assertFails(aliceDb.collection("users").get());
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).update({
      coins: 999999,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Rejects @DocumentId id field, ghost fields, future timestamps, immutable createdAt mutation, and invalid shop values", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  // Reject document with `id` key
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set({
      ...validInitialProfile(ALICE_UID, created),
      id: ALICE_UID,
    })
  );

  // Reject shadow ghost field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set({
      ...validInitialProfile(ALICE_UID, created),
      isAdmin: true,
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).set(
      validInitialProfile(ALICE_UID, new Date(Date.now() + 60000))
    )
  );

  // Create valid doc first
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set(validInitialProfile(ALICE_UID, created))
  );

  // Reject immutable createdAt mutation
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject weapon upgrade level out of bounds (> 5)
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      weaponDamageLevels: { pistol: 99 },
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject equipping an unowned weapon
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      equippedWeaponId: "blast_launcher",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});
