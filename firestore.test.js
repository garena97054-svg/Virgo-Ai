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

test("Unauthenticated user cannot read or write any user collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("notes").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("notes").doc("note_1").set({
      userId: ALICE_UID,
      title: "Hack",
      body: "No auth",
      source: "text",
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("User profile create, partial update, and cross-user isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Aarav",
      preferredLanguage: "auto",
      personalityTone: "warm",
      memoryEnabled: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      preferredLanguage: "ne",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject ghost field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      preferredLanguage: "hi",
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Cross-user read/write blocked
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).update({ displayName: "Bob" }));
});

test("Chat sessions and messages CRUD + edit message + ownership", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 5000);

  const sessionRef = aliceDb.collection("users").doc(ALICE_UID).collection("chat_sessions").doc("sess_1");
  await assertSucceeds(
    sessionRef.set({
      userId: ALICE_UID,
      title: "Morning Plan",
      lastMessagePreview: "Namaste Virgo!",
      messageCount: 1,
      createdAt: now,
      updatedAt: now,
    })
  );

  const msgRef = sessionRef.collection("messages").doc("msg_1");
  await assertSucceeds(
    msgRef.set({
      userId: ALICE_UID,
      sessionId: "sess_1",
      role: "user",
      content: "Namaste Virgo!",
      inputSource: "voice",
      createdAt: now,
    })
  );

  // Allowed edit of content only
  await assertSucceeds(msgRef.update({ content: "Namaste Virgo, help me plan today!" }));

  // Disallowed edit of role
  await assertFails(msgRef.update({ role: "model" }));

  // Reject unexpected `id` field
  await assertFails(
    sessionRef.collection("messages").doc("msg_2").set({
      id: "msg_2",
      userId: ALICE_UID,
      sessionId: "sess_1",
      role: "user",
      content: "Invalid id field",
      inputSource: "text",
      createdAt: now,
    })
  );

  // Empty/cross-user list checks
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("chat_sessions").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("chat_sessions").get());
});

test("Memories, routines, notes, reminders, and voice commands", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const now = new Date(Date.now() - 3000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("memories").doc("mem_1").set({
      userId: ALICE_UID,
      category: "language",
      key: "Greeting Style",
      value: "Prefers polite Nepali or English greetings",
      approved: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("routines").doc("rt_1").set({
      userId: ALICE_UID,
      name: "Gaming Mode",
      description: "Launch Free Fire and open Game Booster",
      triggerType: "voice",
      triggerValue: "start gaming",
      actions: ["OPEN_FREE_FIRE", "OPEN_GAME_BOOSTER"],
      requiredPermissions: ["QUERY_ALL_APPS_INTENT"],
      enabled: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("notes").doc("note_1").set({
      userId: ALICE_UID,
      title: "Grocery List",
      body: "Milk, eggs, ginger tea",
      source: "voice",
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("reminders").doc("rem_1").set({
      userId: ALICE_UID,
      title: "Drink water",
      dueTimeText: "10:30 AM",
      completed: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("reminders").doc("rem_1").update({
      completed: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("voice_commands").doc("cmd_1").set({
      userId: ALICE_UID,
      transcript: "Turn on flashlight",
      intent: "FLASHLIGHT_ON",
      actionResult: "Flashlight turned on",
      succeeded: true,
      createdAt: now,
    })
  );

  // Voice command logs are immutable
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("voice_commands").doc("cmd_1").update({
      succeeded: false,
    })
  );
});
