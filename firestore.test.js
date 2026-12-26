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

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validScorePayload(uid, overrides = {}) {
  const ts = new Date(Date.now() - 2000);
  return {
    userId: uid,
    title: "Fanfarria en Sib",
    composer: "Estudio de Metales",
    instrumentKey: "TRUMPET_BB",
    tempoBpm: 116,
    timeSigNumerator: 4,
    timeSigDenominator: 4,
    keyFifths: -2,
    clef: "TREBLE",
    referenceA4Hz: 440.0,
    notesData: [
      { concertMidi: 58, durationBeats: 1.0, startBeat: 0.0, accidental: "" },
      { concertMidi: 62, durationBeats: 1.0, startBeat: 1.0, accidental: "" },
    ],
    source: "AUDIO_TRANSCRIPTION",
    audioDurationSec: 12.5,
    createdAt: ts,
    updatedAt: ts,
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
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

test("Unauthenticated user cannot read or write scores or preferences", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/scores`).get());
  await assertFails(
    unauthDb
      .collection(`users/${ALICE_UID}/scores`)
      .doc("score_1")
      .set(validScorePayload(ALICE_UID))
  );
  await assertFails(
    unauthDb.doc(`users/${ALICE_UID}/preferences/tuning`).get()
  );
});

test("Authenticated owner can create, list, update, and delete scores", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ref = aliceDb.collection(`users/${ALICE_UID}/scores`).doc("score_1");

  await assertSucceeds(ref.set(validScorePayload(ALICE_UID)));
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/scores`).get());
  await assertSucceeds(
    ref.update({
      title: "Fanfarria Editada",
      instrumentKey: "SAX_ALTO_EB",
      clef: "TREBLE",
      tempoBpm: 120,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertSucceeds(ref.delete());
});

test("Rejects extra @DocumentId field, future timestamps, and immutable mutations", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ref = aliceDb.collection(`users/${ALICE_UID}/scores`).doc("score_1");

  // Extra id field must be denied
  await assertFails(
    aliceDb
      .collection(`users/${ALICE_UID}/scores`)
      .doc("score_extra")
      .set(validScorePayload(ALICE_UID, { id: "score_extra" }))
  );

  // Future timestamp must be denied
  await assertFails(
    aliceDb
      .collection(`users/${ALICE_UID}/scores`)
      .doc("score_future")
      .set(
        validScorePayload(ALICE_UID, {
          createdAt: new Date(Date.now() + 60000),
          updatedAt: new Date(Date.now() + 60000),
        })
      )
  );

  // Invalid instrument key must be denied
  await assertFails(
    aliceDb
      .collection(`users/${ALICE_UID}/scores`)
      .doc("score_bad_inst")
      .set(validScorePayload(ALICE_UID, { instrumentKey: "UNKNOWN_HORN" }))
  );

  // Immutable createdAt mutation must be denied
  await assertSucceeds(ref.set(validScorePayload(ALICE_UID)));
  await assertFails(
    ref.update({
      createdAt: new Date(Date.now() - 100),
      updatedAt: new Date(Date.now() - 100),
    })
  );
});

test("Cross-user isolation blocks Bob from reading or modifying Alice's scores", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx
      .firestore()
      .collection(`users/${ALICE_UID}/scores`)
      .doc("alice_score")
      .set(validScorePayload(ALICE_UID));
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(
    bobDb.collection(`users/${ALICE_UID}/scores`).doc("alice_score").get()
  );
  await assertFails(bobDb.collection(`users/${ALICE_UID}/scores`).get());
  await assertFails(
    bobDb
      .collection(`users/${ALICE_UID}/scores`)
      .doc("alice_score")
      .update({ title: "Hijacked", updatedAt: new Date(Date.now() - 500) })
  );
  await assertFails(
    bobDb.collection(`users/${ALICE_UID}/scores`).doc("alice_score").delete()
  );
});

test("Owner can manage tuning preference; invalid doc id and cross-user fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const prefRef = aliceDb.doc(`users/${ALICE_UID}/preferences/tuning`);

  await assertSucceeds(
    prefRef.set({
      userId: ALICE_UID,
      defaultInstrumentKey: "TROMBONE_TENOR",
      referenceA4Hz: 442.0,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertSucceeds(
    prefRef.update({
      defaultInstrumentKey: "SAX_TENOR_BB",
      referenceA4Hz: 440.0,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/preferences/other`).set({
      userId: ALICE_UID,
      defaultInstrumentKey: "TRUMPET_BB",
      referenceA4Hz: 440.0,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(bobDb.doc(`users/${ALICE_UID}/preferences/tuning`).get());
});
