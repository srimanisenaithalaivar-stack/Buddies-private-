const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";

const OWNER_UID = "owner_001";
const OWNER_EMAIL = "moopanar11@gmail.com";
const A1_UID = "user_a1";
const A2_UID = "user_a2";
const B1_UID = "user_b1";
const NEW_UID = "user_new";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(msOffset = 2000) {
  return new Date(Date.now() - msOffset);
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

async function seedOwnerAndUsers() {
  const ts = pastDate(10000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("admins").doc(OWNER_UID).set({
      uid: OWNER_UID,
      email: OWNER_EMAIL,
      createdAt: ts,
    });
    await db.collection("appConfig").doc("owner").set({
      ownerUid: OWNER_UID,
      ownerDisplayName: "Buddies Owner",
      ownerAbout: "Welcome to Buddies",
      requireCircleForCalls: true,
      allowMediaSharing: true,
      allowVoiceNotes: true,
      updatedAt: ts,
    });
    await db.collection("users").doc(OWNER_UID).set({
      uid: OWNER_UID,
      displayName: "Owner",
      fullName: "Network Owner",
      about: "Admin",
      role: "OWNER",
      accountStatus: "ACTIVE",
      circleIds: ["circle_a", "circle_b"],
      online: true,
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("users").doc(A1_UID).set({
      uid: A1_UID,
      displayName: "Alice A1",
      fullName: "Alice One",
      role: "MEMBER",
      accountStatus: "ACTIVE",
      circleIds: ["circle_a"],
      online: true,
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("users").doc(A2_UID).set({
      uid: A2_UID,
      displayName: "Arjun A2",
      fullName: "Arjun Two",
      role: "MEMBER",
      accountStatus: "ACTIVE",
      circleIds: ["circle_a"],
      online: false,
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("users").doc(B1_UID).set({
      uid: B1_UID,
      displayName: "Bharat B1",
      fullName: "Bharat One",
      role: "MEMBER",
      accountStatus: "ACTIVE",
      circleIds: ["circle_b"],
      online: true,
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("users").doc(NEW_UID).set({
      uid: NEW_UID,
      displayName: "Neha New",
      fullName: "Neha Newcomer",
      role: "MEMBER",
      accountStatus: "PENDING",
      circleIds: [],
      online: true,
      createdAt: ts,
      updatedAt: ts,
    });

    await db.collection("users").doc(A1_UID).collection("private").doc("info").set({
      uid: A1_UID,
      countryCode: "+91",
      phoneNumber: "+919876543210",
      email: "a1@example.com",
      emailHash: "hash_a1_0123456789abcdef",
      phoneVerified: true,
      emailVerified: true,
      createdAt: ts,
      updatedAt: ts,
    });

    await db.collection("circles").doc("circle_a").set({
      name: "School Friends",
      description: "Classmates",
      ownerId: OWNER_UID,
      memberUids: [OWNER_UID, A1_UID, A2_UID],
      conversationId: "circle_circle_a",
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("circles").doc("circle_b").set({
      name: "Gaming Friends",
      description: "Squad",
      ownerId: OWNER_UID,
      memberUids: [OWNER_UID, B1_UID],
      conversationId: "circle_circle_b",
      createdAt: ts,
      updatedAt: ts,
    });

    await db.collection("conversations").doc("circle_circle_a").set({
      type: "CIRCLE_GROUP",
      circleId: "circle_a",
      title: "School Friends",
      participantUids: [OWNER_UID, A1_UID, A2_UID],
      pinnedByUids: [],
      lastMessageText: "",
      lastMessageType: "TEXT",
      lastMessageSenderId: OWNER_UID,
      unreadCounts: {},
      typingUids: {},
      createdBy: OWNER_UID,
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("conversations").doc("circle_circle_b").set({
      type: "CIRCLE_GROUP",
      circleId: "circle_b",
      title: "Gaming Friends",
      participantUids: [OWNER_UID, B1_UID],
      pinnedByUids: [],
      lastMessageText: "",
      lastMessageType: "TEXT",
      lastMessageSenderId: OWNER_UID,
      unreadCounts: {},
      typingUids: {},
      createdBy: OWNER_UID,
      createdAt: ts,
      updatedAt: ts,
    });
  });
}

test("Unauthenticated users are denied everywhere", async () => {
  await seedOwnerAndUsers();
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("users").doc(A1_UID).get());
  await assertFails(unauth.collection("circles").where("memberUids", "array-contains", A1_UID).get());
  await assertFails(unauth.collection("conversations").doc("circle_circle_a").get());
});

test("TEST 1 & Registration: New user registers as PENDING MEMBER with 0 circles, sees only owner chat, cannot list users", async () => {
  await seedOwnerAndUsers();
  const ts = pastDate();
  const regUid = "reg_user_1";
  const regDb = testEnv.authenticatedContext(regUid, {
    email: "reg1@example.com",
    email_verified: true,
  }).firestore();

  // Cannot self-assign OWNER or circles
  await assertFails(
    regDb.collection("users").doc(regUid).set({
      uid: regUid,
      displayName: "Hacker",
      fullName: "Hacker",
      role: "OWNER",
      accountStatus: "ACTIVE",
      circleIds: [],
      online: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    regDb.collection("users").doc(regUid).set({
      uid: regUid,
      displayName: "Sneaky",
      fullName: "Sneaky",
      role: "MEMBER",
      accountStatus: "PENDING",
      circleIds: ["circle_a"],
      online: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Valid registration succeeds
  await assertSucceeds(
    regDb.collection("users").doc(regUid).set({
      uid: regUid,
      displayName: "Riya",
      fullName: "Riya Sharma",
      role: "MEMBER",
      accountStatus: "PENDING",
      circleIds: [],
      online: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    regDb.collection("users").doc(regUid).collection("private").doc("info").set({
      uid: regUid,
      countryCode: "+91",
      phoneNumber: "+919999988888",
      email: "reg1@example.com",
      emailHash: "hash_reg1_0123456789abcdef",
      phoneVerified: false,
      emailVerified: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Can create OWNER_DIRECT conversation and message the owner
  const ownerConvId = `owner_${regUid}`;
  await assertSucceeds(
    regDb.collection("conversations").doc(ownerConvId).set({
      type: "OWNER_DIRECT",
      participantUids: [regUid, OWNER_UID],
      pinnedByUids: [],
      lastMessageText: "",
      lastMessageType: "TEXT",
      lastMessageSenderId: regUid,
      unreadCounts: {},
      typingUids: {},
      createdBy: regUid,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    regDb.collection("conversations").doc(ownerConvId).collection("messages").doc("msg_1").set({
      conversationId: ownerConvId,
      senderId: regUid,
      senderName: "Riya",
      type: "TEXT",
      text: "Hello Owner! Please add me to School Friends.",
      forwarded: false,
      reactions: {},
      starredByUids: [],
      readByUids: [regUid],
      deliveredToUids: [regUid],
      edited: false,
      deleted: false,
      participantUids: [regUid, OWNER_UID],
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Cannot list users or read other users or circles
  await assertFails(regDb.collection("users").get());
  await assertFails(regDb.collection("users").doc(A1_UID).get());
  await assertFails(regDb.collection("circles").doc("circle_a").get());
});

test("TEST 2 & 3: Circle A member sees Circle A members/group, denied access to Circle B and PII", async () => {
  await seedOwnerAndUsers();
  const ts = pastDate();
  const a1Db = testEnv.authenticatedContext(A1_UID).firestore();

  // Can list own circles & read A2 profile
  await assertSucceeds(a1Db.collection("circles").where("memberUids", "array-contains", A1_UID).get());
  await assertSucceeds(a1Db.collection("users").doc(A2_UID).get());
  await assertSucceeds(a1Db.collection("conversations").doc("circle_circle_a").get());

  // Can send message to Circle A group
  await assertSucceeds(
    a1Db.collection("conversations").doc("circle_circle_a").collection("messages").doc("m1").set({
      conversationId: "circle_circle_a",
      senderId: A1_UID,
      senderName: "Alice A1",
      type: "TEXT",
      text: "Hey Circle A!",
      forwarded: false,
      reactions: {},
      starredByUids: [],
      readByUids: [A1_UID],
      deliveredToUids: [A1_UID],
      edited: false,
      deleted: false,
      participantUids: [OWNER_UID, A1_UID, A2_UID],
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // TEST 3: Denied access to B1, Circle B, Circle B group, and A2's private PII
  await assertFails(a1Db.collection("users").doc(B1_UID).get());
  await assertFails(a1Db.collection("circles").doc("circle_b").get());
  await assertFails(a1Db.collection("conversations").doc("circle_circle_b").get());
  await assertFails(a1Db.collection("users").doc(A2_UID).collection("private").doc("info").get());
  await assertFails(a1Db.collection("users").doc(A1_UID).collection("private").doc("info").set({})); // bad write
});

test("TEST 6 & 9: Cross-circle direct message, forged doc ID message, and circle creation by member are denied", async () => {
  await seedOwnerAndUsers();
  const ts = pastDate();
  const a1Db = testEnv.authenticatedContext(A1_UID).firestore();

  // TEST 6: A1 tries to create a DIRECT conversation with B1 -> DENIED
  await assertFails(
    a1Db.collection("conversations").doc("dm_a1_b1").set({
      type: "DIRECT",
      participantUids: [A1_UID, B1_UID],
      pinnedByUids: [],
      lastMessageText: "",
      lastMessageType: "TEXT",
      lastMessageSenderId: A1_UID,
      unreadCounts: {},
      typingUids: {},
      createdBy: A1_UID,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // TEST 9: A1 tries to write a message directly into Circle B's conversation ID -> DENIED
  await assertFails(
    a1Db.collection("conversations").doc("circle_circle_b").collection("messages").doc("hack_msg").set({
      conversationId: "circle_circle_b",
      senderId: A1_UID,
      senderName: "Alice A1",
      type: "TEXT",
      text: "Intrusion",
      forwarded: false,
      reactions: {},
      starredByUids: [],
      readByUids: [A1_UID],
      deliveredToUids: [A1_UID],
      edited: false,
      deleted: false,
      participantUids: [OWNER_UID, A1_UID, B1_UID],
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // TEST 7: Normal member cannot create circles, assign memberships, or elevate role
  await assertFails(
    a1Db.collection("circles").doc("hack_circle").set({
      name: "Rogue Circle",
      ownerId: A1_UID,
      memberUids: [A1_UID],
      conversationId: "circle_hack",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    a1Db.collection("users").doc(A1_UID).update({
      role: "OWNER",
      updatedAt: ts,
    })
  );
  await assertFails(
    a1Db.collection("users").doc(A1_UID).update({
      circleIds: ["circle_a", "circle_b"],
      updatedAt: ts,
    })
  );
});

test("TEST 4, 5 & 8: Owner assigns/revokes circles and communicates across all circles; removed user loses access", async () => {
  await seedOwnerAndUsers();
  const ts = pastDate();
  const ownerDb = testEnv.authenticatedContext(OWNER_UID, {
    email: OWNER_EMAIL,
    email_verified: true,
  }).firestore();
  const a1Db = testEnv.authenticatedContext(A1_UID).firestore();

  // Owner lists all users and assigns A1 to Circle B as well
  await assertSucceeds(ownerDb.collection("users").get());
  await assertSucceeds(
    ownerDb.collection("users").doc(A1_UID).update({
      circleIds: ["circle_a", "circle_b"],
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    ownerDb.collection("circles").doc("circle_b").update({
      memberUids: [OWNER_UID, B1_UID, A1_UID],
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    ownerDb.collection("conversations").doc("circle_circle_b").update({
      participantUids: [OWNER_UID, B1_UID, A1_UID],
      updatedAt: ts,
    })
  );

  // TEST 4: A1 can now see B1 and read Circle B
  await assertSucceeds(a1Db.collection("users").doc(B1_UID).get());
  await assertSucceeds(a1Db.collection("conversations").doc("circle_circle_b").get());

  // TEST 5: Owner removes A1 from Circle A while keeping Circle B
  await assertSucceeds(
    ownerDb.collection("users").doc(A1_UID).update({
      circleIds: ["circle_b"],
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    ownerDb.collection("circles").doc("circle_a").update({
      memberUids: [OWNER_UID, A2_UID],
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    ownerDb.collection("conversations").doc("circle_circle_a").update({
      participantUids: [OWNER_UID, A2_UID],
      updatedAt: ts,
    })
  );

  // A1 immediately loses Circle A access and A2 profile access, but keeps Circle B!
  await assertFails(a1Db.collection("users").doc(A2_UID).get());
  await assertFails(a1Db.collection("conversations").doc("circle_circle_a").get());
  await assertSucceeds(a1Db.collection("users").doc(B1_UID).get());
  await assertSucceeds(a1Db.collection("conversations").doc("circle_circle_b").get());
});

test("TEST 10: Voice and video calls allowed only between owner or shared-circle members", async () => {
  await seedOwnerAndUsers();
  const ts = pastDate();
  const a1Db = testEnv.authenticatedContext(A1_UID).firestore();

  // A1 calling A2 (shared Circle A) -> SUCCEEDS
  await assertSucceeds(
    a1Db.collection("calls").doc("call_a1_a2").set({
      callerId: A1_UID,
      callerName: "Alice A1",
      calleeId: A2_UID,
      calleeName: "Arjun A2",
      callType: "VIDEO",
      status: "RINGING",
      participantUids: [A1_UID, A2_UID],
      durationSeconds: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // A1 calling Owner -> SUCCEEDS
  await assertSucceeds(
    a1Db.collection("calls").doc("call_a1_owner").set({
      callerId: A1_UID,
      callerName: "Alice A1",
      calleeId: OWNER_UID,
      calleeName: "Owner",
      callType: "VOICE",
      status: "RINGING",
      participantUids: [A1_UID, OWNER_UID],
      durationSeconds: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // A1 calling B1 (no shared circle) -> DENIED
  await assertFails(
    a1Db.collection("calls").doc("call_a1_b1").set({
      callerId: A1_UID,
      callerName: "Alice A1",
      calleeId: B1_UID,
      calleeName: "Bharat B1",
      callType: "VOICE",
      status: "RINGING",
      participantUids: [A1_UID, B1_UID],
      durationSeconds: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );
});
