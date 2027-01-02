const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { serverTimestamp } = require("firebase/firestore");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE = "alice_123";
const BOB = "bob_456";

const [host, port] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");

function profile(userId) {
  return {
    userId,
    targetClubName: "Real Madrid",
    targetClubId: "rma",
    playerPosition: "ST",
    statUpgradeMode: "BY_POSITION",
    customStatPriorityOrder: ["FINISHING", "SHOT_POWER"],
    playerStatsSerialized: "5|FINISHING:70",
    conqueredTrophyIds: [],
    powerPercent: 85,
    curvePercent: 55,
    intervalMs: 1100,
    ballOriginX: 0.5,
    ballOriginY: 0.773,
    targetX: 0.535,
    targetY: 0.5,
    calibrationPreset: "RATIO_20_9",
    passShareTargetPercent: 38,
    healthyLifestyleOnly: true,
    autoStatUpgradeEnabled: true,
    autoEntityVision: true,
    autoDribbleLongShotCombo: true,
    autoDistanceShotStyle: true,
    balancePassShootEnabled: true,
    trophyHunterEnabled: true,
    prioritizeTop1Club: true,
    useGeminiReasoning: false,
    updatedAt: serverTimestamp(),
  };
}

const profileRef = (db, uid) =>
  db.collection("users").doc(uid).collection("profiles").doc("football_legacy");

before(async () => {
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      host,
      port: Number(port),
      rules: fs.readFileSync("firestore.rules", "utf8"),
    },
  });
});

after(async () => {
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  await testEnv.clearFirestore();
});

test("unauthenticated users cannot read or write", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(profileRef(db, ALICE).get());
  await assertFails(profileRef(db, ALICE).set(profile(ALICE)));
});

test("owner can create, read, update and delete the profile", async () => {
  const db = testEnv.authenticatedContext(ALICE).firestore();
  await assertSucceeds(profileRef(db, ALICE).set(profile(ALICE)));
  await assertSucceeds(profileRef(db, ALICE).get());
  await assertSucceeds(profileRef(db, ALICE).set({ ...profile(ALICE), powerPercent: 90 }));
  await assertSucceeds(profileRef(db, ALICE).delete());
});

test("rejects other users, extra fields and out-of-range values", async () => {
  const db = testEnv.authenticatedContext(ALICE).firestore();
  await assertFails(profileRef(db, BOB).set(profile(BOB)));
  await assertFails(profileRef(db, ALICE).set({ ...profile(ALICE), isAdmin: true }));
  await assertFails(profileRef(db, ALICE).set({ ...profile(ALICE), powerPercent: 101 }));
});

test("rejects invalid enums, list items and serialized stats", async () => {
  const db = testEnv.authenticatedContext(ALICE).firestore();
  const invalidPatches = [
    { playerPosition: "GK" },
    { calibrationPreset: "UNKNOWN_PRESET" },
    { statUpgradeMode: "ANYTHING" },
    { customStatPriorityOrder: ["FINISHING", "HACK_STAT"] },
    { customStatPriorityOrder: [123] },
    { customStatPriorityOrder: ["FINISHING", "FINISHING"] },
    { customStatPriorityOrder: ["FINISHING", "SHOT_POWER", "CURVE_FREE_KICK", "DRIBBLING", "SPEED", "PASSING", "STAMINA", "STRENGTH_DEF", "FINISHING"] },
    { conqueredTrophyIds: ["liga", "not_a_real_trophy"] },
    { conqueredTrophyIds: [42] },
    { conqueredTrophyIds: ["liga", "liga"] },
    { playerStatsSerialized: "<script>alert(1)</script>" },
  ];
  for (const patch of invalidPatches) {
    await assertFails(profileRef(db, ALICE).set({ ...profile(ALICE), ...patch }));
  }
});

test("accepts valid enum values and all known trophy ids", async () => {
  const db = testEnv.authenticatedContext(ALICE).firestore();
  const trophies = [
    "all_time_scorer", "assist_king", "ballon_dor", "champions", "conference",
    "continental_nt", "copa", "copaliga", "europa", "golden_boot", "golden_boy",
    "intercontinental", "liga", "mundial", "mundialito", "mvp_season",
    "olimpicos", "supercopa", "supereuropa",
  ];
  for (const position of ["ST", "CAM", "WINGER", "CM", "CB"]) {
    await assertSucceeds(profileRef(db, ALICE).set({
      ...profile(ALICE),
      playerPosition: position,
      conqueredTrophyIds: trophies,
    }));
  }
});

test("user document only accepts the server sync time", async () => {
  const db = testEnv.authenticatedContext(ALICE).firestore();
  const ref = db.collection("users").doc(ALICE);
  await assertSucceeds(ref.set({ lastSyncAt: serverTimestamp() }, { merge: true }));
  await assertFails(ref.set({ role: "admin" }, { merge: true }));
  await assertFails(db.collection("users").doc(BOB).set({ lastSyncAt: serverTimestamp() }));
});
