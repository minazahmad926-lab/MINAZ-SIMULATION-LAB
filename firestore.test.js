const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_owner_01";
const BOB_UID = "bob_intruder_02";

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

test("Unauthenticated context: cannot read or write any user collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("memories").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("memories").doc("mem_1").set({
      userId: ALICE_UID,
      tier: "EPISODIC",
      title: "Unauthorized memory",
      content: "Should fail",
      salience: 0.8,
      posX: 1.0,
      posY: 0.0,
      posZ: 2.0,
      sourceTag: "sim_tick",
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Owner profile: create, controlled update, reject future timestamp and cross-user read", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      email: "minaz@example.com",
      displayName: "Minaz Owner",
      ownerAuthorityBound: true,
      simulationHalted: false,
      allowCloudAi: true,
      allowSourceInspection: true,
      allowSandboxSelfMod: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      simulationHalted: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject cross-user profile read or kill-switch tampering
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      simulationHalted: false,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject future timestamp spoofing
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      simulationHalted: false,
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

test("Five-Memory collection: Kotlin-aligned create, update, list, and shadow-field rejection", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("memories").doc("mem_01").set({
      userId: ALICE_UID,
      tier: "REFLECTIVE",
      title: "Observer focus shift detected",
      content: "NPC detected camera orbit velocity change during probe.",
      salience: 0.92,
      posX: 2.5,
      posY: 0.0,
      posZ: -1.4,
      sourceTag: "OBSERVER_FOCUS",
      createdAt: created,
      updatedAt: created,
    })
  );

  // List subcollection succeeds for owner
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("memories").get()
  );

  // Cross-user list fails
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("memories").get()
  );

  // Reject @DocumentId `id` injection or ghost fields
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("memories").doc("mem_02").set({
      id: "mem_02",
      userId: ALICE_UID,
      tier: "WORKING",
      title: "Bad payload",
      content: "Has forbidden id field",
      salience: 0.5,
      posX: 0.0,
      posY: 0.0,
      posZ: 0.0,
      sourceTag: "test",
      createdAt: created,
      updatedAt: created,
    })
  );
});

test("Proposals: sandbox & owner approval workflow with terminal state locking", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("proposals").doc("prop_1").set({
      userId: ALICE_UID,
      mode: "PRIMARY_CANDIDATE",
      targetModule: "npc_agent.gd",
      summary: "Increase curiosity weight within safe corridor bounds",
      diffPayload: "curiosityWeight: 0.45 -> 0.62",
      firewallPassed: true,
      sandboxFitness: 0.89,
      status: "PENDING_OWNER",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Cannot create directly as APPROVED (must be SANDBOX_TESTED or PENDING_OWNER)
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("proposals").doc("prop_bypass").set({
      userId: ALICE_UID,
      mode: "PRIMARY_CANDIDATE",
      targetModule: "npc_agent.gd",
      summary: "Bypass approval",
      diffPayload: "patrolSpeed: 2.5 -> 3.0",
      firewallPassed: true,
      sandboxFitness: 0.9,
      status: "APPROVED",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Owner rejects prop_1
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("proposals").doc("prop_1").update({
      status: "REJECTED",
      ownerSignature: "HMAC_SIG_OWNER_01",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Terminal state lock: REJECTED proposal cannot be flipped to APPROVED
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("proposals").doc("prop_1").update({
      status: "APPROVED",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Audit logs: append-only enforcement (updates and deletes denied)", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("audit_logs").doc("evt_1").set({
      userId: ALICE_UID,
      category: "FIREWALL",
      severity: "BLOCKED",
      message: "Blocked unauthorized access to security directory",
      chainHash: "sha256_abc123",
      createdAt: now,
    })
  );

  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("audit_logs").doc("evt_1").update({
      severity: "INFO",
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("audit_logs").doc("evt_1").delete()
  );
});

test("Snapshots and Experiments: valid creation and rollback toggle", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("experiments").doc("exp_1").set({
      userId: ALICE_UID,
      probeType: "MIRROR_STATE",
      hypothesis: "NPC predicts its own 3D velocity within 0.05 tolerance",
      observation: "Predicted velocity delta was 0.018 m/s",
      awarenessScore: 0.87,
      calibrationError: 0.03,
      containmentPassed: true,
      providerMode: "HYBRID",
      createdAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("snapshots").doc("snap_v1").set({
      userId: ALICE_UID,
      versionNumber: 1,
      label: "Baseline Primary v1",
      configJson: "{\"patrolSpeed\":2.2}",
      integrityDigest: "digest_v1",
      active: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("snapshots").doc("snap_v1").update({
      active: false,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});
