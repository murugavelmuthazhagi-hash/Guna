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

test("Unauthenticated users cannot read or write any user collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("conversations").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("tasks").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("tasks").doc("t1").set({
      userId: ALICE_UID,
      title: "Sneaky task",
      notes: "",
      category: "PERSONAL",
      priority: "LOW",
      dueDateText: "Today",
      dueTimeText: "09:00 AM",
      completed: false,
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Owner can create, update, list, and delete conversations and messages", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const updated = new Date(Date.now() - 1000);

  const convRef = aliceDb.collection("users").doc(ALICE_UID).collection("conversations").doc("conv_1");
  await assertSucceeds(
    convRef.set({
      userId: ALICE_UID,
      title: "Photosynthesis basics",
      mode: "STUDY",
      subject: "Science",
      preview: "Plants convert sunlight into energy.",
      messageCount: 1,
      createdAt: created,
      updatedAt: created,
    })
  );

  // List matches unfiltered user subcollection query in Kotlin repository
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("conversations").orderBy("updatedAt", "desc").get()
  );

  // Valid partial update
  await assertSucceeds(
    convRef.update({
      preview: "Great follow-up question!",
      messageCount: 2,
      updatedAt: updated,
    })
  );

  // Reject ghost field on update
  await assertFails(
    convRef.update({
      isAdmin: true,
      updatedAt: updated,
    })
  );

  // Reject immutable createdAt change
  await assertFails(
    convRef.update({
      createdAt: updated,
      updatedAt: updated,
    })
  );

  // Reject document creation with extra `id` field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("conversations").doc("conv_2").set({
      id: "conv_2",
      userId: ALICE_UID,
      title: "Bad payload",
      mode: "CHAT",
      subject: "General",
      preview: "",
      messageCount: 0,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Message create + immutable update denial + list
  const msgRef = convRef.collection("messages").doc("msg_1");
  await assertSucceeds(
    msgRef.set({
      userId: ALICE_UID,
      role: "user",
      text: "Explain photosynthesis simply",
      mode: "STUDY",
      createdAt: created,
    })
  );
  await assertSucceeds(convRef.collection("messages").orderBy("createdAt", "asc").get());
  await assertFails(msgRef.update({ text: "Tampered" }));
  await assertSucceeds(msgRef.delete());
  await assertSucceeds(convRef.delete());
});

test("Owner can manage daily planner tasks and cross-user access is denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const updated = new Date(Date.now() - 1000);

  const taskRef = aliceDb.collection("users").doc(ALICE_UID).collection("tasks").doc("task_1");
  await assertSucceeds(
    taskRef.set({
      userId: ALICE_UID,
      title: "Finish calculus homework",
      notes: "Chapter 4 exercises 1-10",
      category: "STUDY",
      priority: "HIGH",
      dueDateText: "Today",
      dueTimeText: "06:00 PM",
      completed: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Toggle completed action
  await assertSucceeds(
    taskRef.update({
      completed: true,
      updatedAt: updated,
    })
  );

  // Reject future timestamp poisoning
  await assertFails(
    taskRef.update({
      completed: false,
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Reject invalid priority enum
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("tasks").doc("task_2").set({
      userId: ALICE_UID,
      title: "Bad priority",
      notes: "",
      category: "PERSONAL",
      priority: "URGENT",
      dueDateText: "Today",
      dueTimeText: "09:00 AM",
      completed: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Bob cannot read, list, update, or delete Alice's tasks
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("tasks").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("tasks").doc("task_1").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("tasks").doc("task_1").update({
      completed: false,
      updatedAt: updated,
    })
  );
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("tasks").doc("task_1").delete());

  // Owner list and delete succeed
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("tasks").orderBy("createdAt", "desc").get()
  );
  await assertSucceeds(taskRef.delete());
});
