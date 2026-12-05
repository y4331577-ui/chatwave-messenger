const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_101";
const BOB_UID = "bob_202";
const CHARLIE_UID = "charlie_303";
const ADMIN_UID = "admin_999";
const ADMIN_EMAIL = "y4331577@gmail.com";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(msOffset = 2000) {
  return new Date(Date.now() - msOffset);
}

function publicProfilePayload(uid, username, discoverable = true) {
  const now = pastDate(5000);
  return {
    uid,
    username,
    usernameLower: username.toLowerCase(),
    displayName: `${username} Display`,
    bio: "Hello on ChatWave",
    avatarColorHex: "#0B57D0",
    online: true,
    lastSeen: now,
    lastSeenVisible: true,
    photoVisible: true,
    discoverable,
    accountStatus: "active",
    createdAt: now,
    updatedAt: now,
  };
}

function privateUserPayload(uid, email) {
  const now = pastDate(5000);
  return {
    uid,
    email,
    phoneNumber: "+15550101",
    themeMode: "system",
    notificationsEnabled: true,
    blockedUids: [],
    lastSeenVisible: true,
    photoVisible: true,
    accountStatus: "active",
    createdAt: now,
    updatedAt: now,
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

test("Unauthenticated users are blocked from all collections", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.collection("publicProfiles").where("discoverable", "==", true).get());
  await assertFails(db.collection("users").doc(ALICE_UID).get());
  await assertFails(db.collection("chats").where("participantUids", "array-contains", ALICE_UID).get());
  await assertFails(db.collection("reports").get());
  await assertFails(db.collection("adminLogs").get());
});

test("Profile creation, PII isolation, and username uniqueness", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();
  const now = pastDate(3000);

  await assertSucceeds(aliceDb.collection("publicProfiles").doc(ALICE_UID).set(publicProfilePayload(ALICE_UID, "AliceWave", true)));
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).set(privateUserPayload(ALICE_UID, "alice@example.com")));
  await assertSucceeds(aliceDb.collection("usernames").doc("alicewave").set({
    uid: ALICE_UID,
    username: "AliceWave",
    createdAt: now,
  }));

  // Bob cannot read Alice's private PII doc or overwrite Alice's username
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("usernames").doc("alicewave").delete());

  // Bob can query discoverable publicProfiles, but unfiltered query fails
  await assertSucceeds(bobDb.collection("publicProfiles").where("discoverable", "==", true).get());
  await assertFails(bobDb.collection("publicProfiles").get());

  // Alice cannot self-ban or add ghost fields
  await assertFails(aliceDb.collection("publicProfiles").doc(ALICE_UID).update({
    accountStatus: "banned",
    updatedAt: pastDate(1000),
  }));
  await assertFails(aliceDb.collection("publicProfiles").doc(ALICE_UID).update({
    isAdmin: true,
    updatedAt: pastDate(1000),
  }));
});

test("Friend request lifecycle & atomic friendship creation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const now = pastDate(3000);
  const reqId = `${ALICE_UID}_${BOB_UID}`;
  const friendId = `${ALICE_UID}_${BOB_UID}`;

  await assertSucceeds(aliceDb.collection("friendRequests").doc(reqId).set({
    fromUid: ALICE_UID,
    fromUsername: "alicewave",
    fromDisplayName: "Alice",
    fromAvatarColor: "#0B57D0",
    toUid: BOB_UID,
    toUsername: "bobwave",
    toDisplayName: "Bob",
    status: "pending",
    participantUids: [ALICE_UID, BOB_UID],
    createdAt: now,
    updatedAt: now,
  }));

  // Charlie cannot read or forge friendship without accepted request
  await assertFails(charlieDb.collection("friendRequests").doc(reqId).get());
  await assertFails(bobDb.collection("friends").doc(friendId).set({
    requestId: reqId,
    participantUids: [ALICE_UID, BOB_UID],
    participantNames: { [ALICE_UID]: "Alice", [BOB_UID]: "Bob" },
    createdAt: pastDate(1000),
  }));

  // Bob atomically accepts friendRequest and creates mutual friend doc
  const batch = bobDb.batch();
  batch.update(bobDb.collection("friendRequests").doc(reqId), {
    status: "accepted",
    updatedAt: pastDate(1000),
  });
  batch.set(bobDb.collection("friends").doc(friendId), {
    requestId: reqId,
    participantUids: [ALICE_UID, BOB_UID],
    participantNames: { [ALICE_UID]: "Alice", [BOB_UID]: "Bob" },
    createdAt: pastDate(1000),
  });
  await assertSucceeds(batch.commit());

  await assertSucceeds(aliceDb.collection("friends").where("participantUids", "array-contains", ALICE_UID).get());
});

test("Chats, real-time messages, receipts, edits, and private isolation from outsiders and admins", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true }).firestore();

  const now = pastDate(4000);
  const chatId = `direct_${ALICE_UID}_${BOB_UID}`;
  const msgId = "msg_001";

  await assertSucceeds(aliceDb.collection("chats").doc(chatId).set({
    chatType: "direct",
    title: "",
    participantUids: [ALICE_UID, BOB_UID],
    adminUids: [],
    participantMeta: {
      [ALICE_UID]: { displayName: "Alice", username: "alicewave" },
      [BOB_UID]: { displayName: "Bob", username: "bobwave" },
    },
    lastMessageText: "Hey Bob!",
    lastMessageType: "text",
    lastMessageSenderUid: ALICE_UID,
    lastMessageAt: now,
    typingUids: [],
    unreadCounts: { [ALICE_UID]: 0, [BOB_UID]: 1 },
    createdBy: ALICE_UID,
    createdAt: now,
    updatedAt: now,
  }));

  await assertSucceeds(aliceDb.collection("chats").doc(chatId).collection("messages").doc(msgId).set({
    chatId,
    senderUid: ALICE_UID,
    senderName: "Alice",
    participantUids: [ALICE_UID, BOB_UID],
    messageType: "text",
    text: "Hey Bob!",
    forwarded: false,
    edited: false,
    deletedForEveryone: false,
    deliveredTo: [ALICE_UID],
    readBy: [ALICE_UID],
    reactions: {},
    createdAt: now,
    updatedAt: now,
  }));

  // Bob can query messages with matching participantUids filter and mark read
  await assertSucceeds(
    bobDb.collection("chats").doc(chatId).collection("messages")
      .where("participantUids", "array-contains", BOB_UID)
      .get()
  );
  await assertSucceeds(
    bobDb.collection("chats").doc(chatId).collection("messages").doc(msgId).update({
      deliveredTo: [ALICE_UID, BOB_UID],
      readBy: [ALICE_UID, BOB_UID],
      reactions: { "❤️": [BOB_UID] },
      updatedAt: pastDate(1000),
    })
  );

  // Bob cannot edit Alice's message text
  await assertFails(
    bobDb.collection("chats").doc(chatId).collection("messages").doc(msgId).update({
      text: "Tampered",
      edited: true,
      updatedAt: pastDate(500),
    })
  );

  // Alice can edit her own message
  await assertSucceeds(
    aliceDb.collection("chats").doc(chatId).collection("messages").doc(msgId).update({
      text: "Hey Bob (edited)",
      edited: true,
      updatedAt: pastDate(500),
    })
  );

  // Outsider Charlie and even Admin cannot read private chat or messages
  await assertFails(charlieDb.collection("chats").doc(chatId).get());
  await assertFails(charlieDb.collection("chats").doc(chatId).collection("messages").doc(msgId).get());
  await assertFails(adminDb.collection("chats").doc(chatId).get());
  await assertFails(adminDb.collection("chats").doc(chatId).collection("messages").doc(msgId).get());
});

test("Admin RBAC: spoofed email denied, verified super-admin allowed, audit logs immutable", async () => {
  const now = pastDate(3000);
  // Seed Bob's profile
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("publicProfiles").doc(BOB_UID).set(publicProfilePayload(BOB_UID, "BobWave", true));
  });

  // Spoofed admin with email_verified = false must fail
  const spoofAdminDb = testEnv.authenticatedContext("spoof_1", { email: ADMIN_EMAIL, email_verified: false }).firestore();
  await assertFails(spoofAdminDb.collection("publicProfiles").doc(BOB_UID).update({
    accountStatus: "suspended",
    updatedAt: pastDate(1000),
  }));
  await assertFails(spoofAdminDb.collection("adminUsers").doc(CHARLIE_UID).set({
    uid: CHARLIE_UID,
    email: "charlie@example.com",
    displayName: "Charlie",
    role: "moderator",
    addedByUid: "spoof_1",
    createdAt: now,
  }));

  // Verified super-admin succeeds
  const superAdminDb = testEnv.authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true }).firestore();
  await assertSucceeds(superAdminDb.collection("publicProfiles").doc(BOB_UID).update({
    accountStatus: "suspended",
    updatedAt: pastDate(1000),
  }));
  await assertSucceeds(superAdminDb.collection("adminLogs").doc("log_1").set({
    actorUid: ADMIN_UID,
    actorEmail: ADMIN_EMAIL,
    action: "SUSPEND_USER",
    targetType: "user",
    targetId: BOB_UID,
    details: "Suspended for policy violation",
    createdAt: pastDate(1000),
  }));

  // Audit logs are strictly immutable
  await assertFails(superAdminDb.collection("adminLogs").doc("log_1").update({ details: "tampered" }));
  await assertFails(superAdminDb.collection("adminLogs").doc("log_1").delete());
});

test("Groups, notifications, moderation reports, promoted moderators, and stats rules", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: "alice@example.com", email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: "bob@example.com", email_verified: true }).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID, { email: "charlie@example.com", email_verified: true }).firestore();
  const superAdminDb = testEnv.authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true }).firestore();
  const now = pastDate(3000);
  const groupId = "grp_team_wave";

  // Alice creates a group and its backing chat
  const grpBatch = aliceDb.batch();
  grpBatch.set(aliceDb.collection("groups").doc(groupId), {
    chatId: groupId,
    name: "Wave Team",
    description: "Core discussion",
    ownerUid: ALICE_UID,
    adminUids: [ALICE_UID],
    memberUids: [ALICE_UID, BOB_UID],
    onlyAdminsCanSend: false,
    onlyAdminsCanAddMembers: false,
    mutedByUids: [],
    createdAt: now,
    updatedAt: now,
  });
  grpBatch.set(aliceDb.collection("chats").doc(groupId), {
    chatType: "group",
    title: "Wave Team",
    participantUids: [ALICE_UID, BOB_UID],
    adminUids: [ALICE_UID],
    participantMeta: {
      [ALICE_UID]: { displayName: "Alice" },
      [BOB_UID]: { displayName: "Bob" },
    },
    lastMessageText: "Group created",
    lastMessageType: "system",
    lastMessageSenderUid: ALICE_UID,
    lastMessageAt: now,
    typingUids: [],
    unreadCounts: { [ALICE_UID]: 0, [BOB_UID]: 0 },
    groupId,
    createdBy: ALICE_UID,
    createdAt: now,
    updatedAt: now,
  });
  await assertSucceeds(grpBatch.commit());

  // Bob can mute group and add Charlie because onlyAdminsCanAddMembers == false
  await assertSucceeds(bobDb.collection("groups").doc(groupId).update({
    mutedByUids: [BOB_UID],
    updatedAt: pastDate(1000),
  }));
  await assertSucceeds(bobDb.collection("groups").doc(groupId).update({
    memberUids: [ALICE_UID, BOB_UID, CHARLIE_UID],
    updatedAt: pastDate(900),
  }));

  // Notifications: Alice notifies Bob; Bob reads and marks read; Charlie cannot read Bob's notification
  await assertSucceeds(aliceDb.collection("notifications").doc("n1").set({
    recipientUid: BOB_UID,
    senderUid: ALICE_UID,
    senderName: "Alice",
    type: "group",
    title: "Added to Wave Team",
    body: "Alice added you",
    targetChatId: groupId,
    read: false,
    createdAt: now,
  }));
  await assertFails(charlieDb.collection("notifications").doc("n1").get());
  await assertSucceeds(bobDb.collection("notifications").doc("n1").update({ read: true }));

  // Bob submits moderation report; Super-admin promotes Charlie to moderator; Charlie can list & resolve reports
  await assertSucceeds(bobDb.collection("reports").doc("rep_1").set({
    reporterUid: BOB_UID,
    targetUid: ALICE_UID,
    targetUsername: "alicewave",
    reason: "Spam links",
    status: "open",
    createdAt: now,
    updatedAt: now,
  }));
  await assertFails(bobDb.collection("reports").get());

  await assertSucceeds(superAdminDb.collection("adminUsers").doc(CHARLIE_UID).set({
    uid: CHARLIE_UID,
    email: "charlie@example.com",
    displayName: "Charlie Mod",
    role: "moderator",
    addedByUid: ADMIN_UID,
    createdAt: now,
  }));
  await assertSucceeds(charlieDb.collection("reports").get());
  await assertSucceeds(charlieDb.collection("reports").doc("rep_1").update({
    status: "resolved",
    resolutionNote: "Warning issued",
    reviewedByUid: CHARLIE_UID,
    updatedAt: pastDate(500),
  }));

  // Global stats: user can initialize to 1 and increment by 1; non-admin cannot read global stats
  await assertSucceeds(aliceDb.collection("stats").doc("global").set({
    totalMessages: 1,
    updatedAt: now,
  }));
  await assertFails(aliceDb.collection("stats").doc("global").get());
  await assertSucceeds(charlieDb.collection("stats").doc("global").get());
});

