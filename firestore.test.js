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
const CHARLIE_UID = "charlie_789";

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

function validPlayerEntry(name, x = 1600, y = 720) {
  return {
    name,
    x,
    y,
    facingAngle: 0,
    toolId: "pistol",
    hp: 100,
    sessionKills: 0,
  };
}

function validRoom(roomCode, hostUid, timestamp) {
  return {
    roomCode,
    hostUserId: hostUid,
    hostName: "Alice",
    publicRoom: true,
    roomStatus: "open",
    aiMode: "CHAOS_FFA",
    sharedKills: 0,
    memberUids: [hostUid],
    players: {
      [hostUid]: validPlayerEntry("Alice"),
    },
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

test("Unauthenticated user cannot read or write user profiles or rooms", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").get());
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .set(validInitialProfile(ALICE_UID, new Date(Date.now() - 1000)))
  );
  await assertFails(unauthDb.collection("rooms").doc("PLZ101").get());
  await assertFails(unauthDb.collection("rooms").where("publicRoom", "==", true).where("roomStatus", "==", "open").get());
});

test("Authenticated owner can create profile, upgrade tool in shop, and commit tally", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set(validInitialProfile(ALICE_UID, created))
  );
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).get());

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

test("Multiplayer rooms: create, public query, join, own-player sync, spawn broadcast, leave, and terminal close", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  // Alice creates public room PLZ777
  await assertSucceeds(
    aliceDb.collection("rooms").doc("PLZ777").set(validRoom("PLZ777", ALICE_UID, created))
  );

  // Filtered public open room query succeeds; unfiltered query fails
  await assertSucceeds(
    bobDb.collection("rooms").where("publicRoom", "==", true).where("roomStatus", "==", "open").get()
  );
  await assertFails(bobDb.collection("rooms").get());

  // Non-member Charlie cannot sync state or spawn enemies before joining
  await assertFails(
    charlieDb.collection("rooms").doc("PLZ777").update({
      sharedKills: 5,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Bob joins room cleanly
  await assertSucceeds(
    bobDb.collection("rooms").doc("PLZ777").update({
      memberUids: [ALICE_UID, BOB_UID],
      [`players.${BOB_UID}`]: validPlayerEntry("Bob", 1680, 740),
      updatedAt: new Date(Date.now() - 3000),
    })
  );

  // Bob CANNOT overwrite Alice's player entry
  await assertFails(
    bobDb.collection("rooms").doc("PLZ777").update({
      [`players.${ALICE_UID}`]: validPlayerEntry("HackedAlice", 100, 100),
      updatedAt: new Date(Date.now() - 2500),
    })
  );

  // Bob updates own position + sharedKills + latestSpawn with his own UID
  await assertSucceeds(
    bobDb.collection("rooms").doc("PLZ777").update({
      [`players.${BOB_UID}`]: validPlayerEntry("Bob", 1720, 760),
      sharedKills: 3,
      latestSpawn: {
        seq: 1,
        typeId: "win_xp",
        count: 2,
        x: 1740,
        y: 780,
        byUid: BOB_UID,
      },
      updatedAt: new Date(Date.now() - 2000),
    })
  );

  // Alice updates her own position while Bob's latestSpawn remains on document
  await assertSucceeds(
    aliceDb.collection("rooms").doc("PLZ777").update({
      [`players.${ALICE_UID}`]: validPlayerEntry("Alice", 1550, 700),
      updatedAt: new Date(Date.now() - 1500),
    })
  );

  // Reject ghost field on room creation
  await assertFails(
    aliceDb.collection("rooms").doc("PLZ888").set({
      ...validRoom("PLZ888", ALICE_UID, created),
      isAdminRoom: true,
    })
  );

  // Non-host Bob leaves room cleanly (Action 2)
  await assertSucceeds(
    bobDb.collection("rooms").doc("PLZ777").update({
      memberUids: [ALICE_UID],
      players: {
        [ALICE_UID]: validPlayerEntry("Alice", 1550, 700),
      },
      updatedAt: new Date(Date.now() - 1300),
    })
  );

  // Non-host Bob cannot close Alice's room
  await assertFails(
    bobDb.collection("rooms").doc("PLZ777").update({
      roomStatus: "closed",
      updatedAt: new Date(Date.now() - 1200),
    })
  );

  // Host Alice closes the room -> further updates are locked!
  await assertSucceeds(
    aliceDb.collection("rooms").doc("PLZ777").update({
      roomStatus: "closed",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(
    aliceDb.collection("rooms").doc("PLZ777").update({
      sharedKills: 99,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});
