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

function validBlueprintPayload(userId, nowDate) {
  return {
    userId,
    title: "Neon Dodge Lab",
    sourceSummary: "Extracted from 6 video keyframes",
    videoDurationMs: 12000,
    genre: "ARENA_SHOOTER",
    objective: "Survive waves and collect energy orbs.",
    winCondition: "Reach 500 points",
    loseCondition: "HP drops to 0",
    difficulty: "MEDIUM",
    themePrimaryHex: "#00E5FF",
    themeAccentHex: "#FFB300",
    themeHazardHex: "#FF5252",
    playerSpeed: 1.2,
    enemySpeed: 1.0,
    spawnRate: 1.1,
    sensorRadius: 0.28,
    botReactionMs: 90,
    gravityEnabled: false,
    hasProjectiles: true,
    rules: [
      {
        id: "rule_dodge",
        name: "Dodge Hazard",
        trigger: "ENEMY_NEAR",
        conditionValue: 0.22,
        action: "DODGE",
        priority: 100,
        cooldownMs: 180,
        enabled: true,
        rationale: "Avoid oncoming threats spotted in video",
      },
    ],
    visualElements: [
      {
        label: "Player Craft",
        category: "PLAYER",
        colorHex: "#00E5FF",
        confidence: 0.94,
        frameTimestampMs: 2000,
        description: "Central glowing triangle",
      },
    ],
    detectedActions: [
      {
        actionName: "DODGE",
        triggerHint: "Hazard enters close range",
        frequency: "HIGH",
        firstSeenMs: 2400,
        notes: "Rapid lateral strafe",
      },
    ],
    bestScore: 0,
    lastTestMode: "AUTO_BOT",
    createdAt: nowDate,
    updatedAt: nowDate,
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

test("Unauthenticated user cannot read or write blueprints", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const ref = unauthDb.collection("users").doc(ALICE_UID).collection("blueprints").doc("bp_1");
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("blueprints").get());
  await assertFails(ref.get());
  await assertFails(ref.set(validBlueprintPayload(ALICE_UID, new Date(Date.now() - 1000))));
});

test("Owner can create, list, tune rules, update score, and delete blueprint", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const col = aliceDb.collection("users").doc(ALICE_UID).collection("blueprints");
  const docRef = col.doc("bp_1");
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(docRef.set(validBlueprintPayload(ALICE_UID, created)));
  await assertSucceeds(col.get());

  // Rule tuning update action
  await assertSucceeds(
    docRef.update({
      title: "Neon Dodge v2",
      difficulty: "HARD",
      playerSpeed: 1.5,
      enemySpeed: 1.3,
      spawnRate: 1.4,
      sensorRadius: 0.32,
      botReactionMs: 60,
      gravityEnabled: false,
      hasProjectiles: true,
      rules: [
        {
          id: "rule_dodge",
          name: "Dodge Fast",
          trigger: "ENEMY_NEAR",
          conditionValue: 0.3,
          action: "DASH",
          priority: 100,
          cooldownMs: 250,
          enabled: true,
          rationale: "Tuned in debugger",
        },
      ],
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Score update action
  await assertSucceeds(
    docRef.update({
      bestScore: 420,
      lastTestMode: "MANUAL",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  await assertSucceeds(docRef.delete());
});

test("Rejects cross-user access, extra fields, future timestamps, and immutable mutation", async () => {
  const created = new Date(Date.now() - 10000);
  await testEnv.withSecurityRulesDisabled(async (context) => {
    await context
      .firestore()
      .collection("users")
      .doc(BOB_UID)
      .collection("blueprints")
      .doc("bob_bp")
      .set(validBlueprintPayload(BOB_UID, created));
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobRef = aliceDb.collection("users").doc(BOB_UID).collection("blueprints").doc("bob_bp");
  await assertFails(bobRef.get());
  await assertFails(bobRef.delete());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("blueprints").get());

  // Extra @DocumentId field rejected
  const withId = { ...validBlueprintPayload(ALICE_UID, created), id: "bp_bad" };
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("blueprints").doc("bp_bad").set(withId)
  );

  // Future timestamp rejected
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("blueprints")
      .doc("bp_future")
      .set(validBlueprintPayload(ALICE_UID, new Date(Date.now() + 60000)))
  );

  // Ghost field rejected
  const withGhost = { ...validBlueprintPayload(ALICE_UID, created), isAdmin: true };
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("blueprints").doc("bp_ghost").set(withGhost)
  );

  // Immutable createdAt mutation rejected
  const aliceRef = aliceDb.collection("users").doc(ALICE_UID).collection("blueprints").doc("bp_immut");
  await assertSucceeds(aliceRef.set(validBlueprintPayload(ALICE_UID, created)));
  await assertFails(
    aliceRef.update({
      createdAt: new Date(Date.now() - 2000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});
