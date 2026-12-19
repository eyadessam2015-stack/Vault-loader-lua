const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ADMIN_UID = "admin_eyad_1";
const ADMIN_EMAIL = "eyad.essam2015@gmail.com";
const USER_UID = "member_alice_1";
const OTHER_UID = "member_bob_2";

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

function adminCtx(verified = true) {
  return testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: verified,
  }).firestore();
}

function userCtx(uid = USER_UID, email = "alice@example.com") {
  return testEnv.authenticatedContext(uid, {
    email,
    email_verified: true,
  }).firestore();
}

test("Unauthenticated users cannot read or write any collection", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.collection("vault_files").where("published", "==", true).get());
  await assertFails(db.collection("videos").where("published", "==", true).get());
  await assertFails(db.collection("lua_scripts").where("published", "==", true).get());
  await assertFails(db.collection("file_payloads").doc("vf_1").get());
  await assertFails(db.collection("users").doc(USER_UID).get());
});

test("Email spoofing (unverified admin email) is blocked", async () => {
  const spoofDb = adminCtx(false);
  const now = new Date(Date.now() - 1000);
  await assertFails(
    spoofDb.collection("vault_files").doc("vf_spoof").set({
      title: "Spoof",
      fileName: "spoof.bin",
      description: "bad",
      category: "CONFIG",
      version: "1.0.0",
      sizeBytes: 100,
      sha256: "abc",
      storageMode: "EXTERNAL_URL",
      downloadUrl: "https://example.com/spoof.bin",
      encrypted: false,
      downloadCount: 0,
      published: true,
      ownerId: ADMIN_UID,
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("User profile isolation and anti-role-escalation", async () => {
  const aliceDb = userCtx(USER_UID);
  const bobDb = userCtx(OTHER_UID, "bob@example.com");
  const now = new Date(Date.now() - 2000);

  // Alice can create own member profile
  await assertSucceeds(
    aliceDb.collection("users").doc(USER_UID).set({
      userId: USER_UID,
      displayName: "Alice",
      email: "alice@example.com",
      role: "member",
      downloadsCount: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Alice cannot self-assign admin role on create
  await assertFails(
    bobDb.collection("users").doc(OTHER_UID).set({
      userId: OTHER_UID,
      displayName: "Bob",
      role: "admin",
      downloadsCount: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Alice cannot escalate role on update
  await assertFails(
    aliceDb.collection("users").doc(USER_UID).update({
      role: "admin",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Bob cannot read Alice's PII profile
  await assertFails(bobDb.collection("users").doc(USER_UID).get());
  // Non-admin cannot list users
  await assertFails(aliceDb.collection("users").get());
  // Admin can list users
  await assertSucceeds(adminCtx().collection("users").get());
});

test("Vault files: admin writes, users read published and increment downloadCount only", async () => {
  const aDb = adminCtx();
  const uDb = userCtx();
  const now = new Date(Date.now() - 3000);

  // Admin creates file payload + metadata
  await assertSucceeds(
    aDb.collection("file_payloads").doc("vf_1").set({
      fileId: "vf_1",
      mimeType: "application/octet-stream",
      contentBase64: "SGVsbG8=",
      encrypted: true,
      ownerId: ADMIN_UID,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    aDb.collection("vault_files").doc("vf_1").set({
      title: "Core Config",
      fileName: "core.vcfg",
      description: "Encrypted release",
      category: "CONFIG",
      version: "1.0.0",
      sizeBytes: 120,
      sha256: "a".repeat(64),
      storageMode: "CLOUD_INLINE",
      encrypted: true,
      encryptionHint: "Ask @Eyad9123",
      downloadCount: 0,
      published: true,
      ownerId: ADMIN_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Draft file hidden from regular users
  await assertSucceeds(
    aDb.collection("vault_files").doc("vf_draft").set({
      title: "Hidden Draft",
      fileName: "draft.bin",
      description: "",
      category: "PACKAGE",
      version: "0.1",
      sizeBytes: 10,
      sha256: "",
      storageMode: "EXTERNAL_URL",
      downloadUrl: "https://example.com/draft.bin",
      encrypted: false,
      downloadCount: 0,
      published: false,
      ownerId: ADMIN_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Non-admin aligned query succeeds; unfiltered query fails
  await assertSucceeds(uDb.collection("vault_files").where("published", "==", true).get());
  await assertFails(uDb.collection("vault_files").get());
  await assertFails(uDb.collection("vault_files").doc("vf_draft").get());

  // Non-admin cannot bulk list file_payloads but can fetch specific payload
  await assertFails(uDb.collection("file_payloads").get());
  await assertSucceeds(uDb.collection("file_payloads").doc("vf_1").get());

  // Non-admin can increment downloadCount by exactly +1
  await assertSucceeds(uDb.collection("vault_files").doc("vf_1").update({ downloadCount: 1 }));
  // Non-admin cannot jump downloadCount by +5 or edit title or delete
  await assertFails(uDb.collection("vault_files").doc("vf_1").update({ downloadCount: 6 }));
  await assertFails(uDb.collection("vault_files").doc("vf_1").update({ title: "Hacked" }));
  await assertFails(uDb.collection("vault_files").doc("vf_1").delete());

  // Non-admin cannot upload file or payload
  await assertFails(
    uDb.collection("vault_files").doc("vf_user").set({
      title: "Evil",
      fileName: "evil.bin",
      description: "",
      category: "CONFIG",
      version: "1.0",
      sizeBytes: 10,
      sha256: "",
      storageMode: "EXTERNAL_URL",
      downloadUrl: "https://example.com/evil.bin",
      encrypted: false,
      downloadCount: 0,
      published: true,
      ownerId: USER_UID,
      createdAt: now,
      updatedAt: now,
    })
  );
  // Shadow update with ghost field rejected even for admin
  await assertFails(
    aDb.collection("vault_files").doc("vf_ghost").set({
      title: "Ghost",
      fileName: "g.bin",
      description: "",
      category: "CONFIG",
      version: "1.0",
      sizeBytes: 10,
      sha256: "",
      storageMode: "EXTERNAL_URL",
      downloadUrl: "https://example.com/g.bin",
      encrypted: false,
      downloadCount: 0,
      published: true,
      ownerId: ADMIN_UID,
      ghost: true,
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Videos and Lua scripts enforce admin-only writes and strict HTTPS URLs", async () => {
  const aDb = adminCtx();
  const uDb = userCtx();
  const now = new Date(Date.now() - 2000);

  // Reject http:// cleartext video URL
  await assertFails(
    aDb.collection("videos").doc("vid_http").set({
      title: "Insecure",
      description: "bad",
      category: "SETUP",
      videoUrl: "http://example.com/v.mp4",
      durationLabel: "01:00",
      steps: ["Step 1"],
      viewCount: 0,
      published: true,
      ownerId: ADMIN_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Valid HTTPS video succeeds
  await assertSucceeds(
    aDb.collection("videos").doc("vid_1").set({
      title: "How to Use VaultLoader",
      description: "Complete setup guide",
      category: "SETUP",
      videoUrl: "https://example.com/tutorial.mp4",
      durationLabel: "04:15",
      steps: ["Sign in with Google", "Select release", "Decrypt & save"],
      viewCount: 0,
      published: true,
      ownerId: ADMIN_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(uDb.collection("videos").where("published", "==", true).get());
  await assertSucceeds(uDb.collection("videos").doc("vid_1").update({ viewCount: 1 }));
  await assertFails(uDb.collection("videos").doc("vid_1").delete());

  // Lua script publish & export count
  await assertSucceeds(
    aDb.collection("lua_scripts").doc("lua_1").set({
      title: "Config Script",
      description: "Encrypted Lua",
      version: "1.0.0",
      scriptContent: "{\"v\":\"VLENC1\",\"ct\":\"abc\"}",
      encrypted: true,
      encryptionAlgo: "AES-256-GCM",
      keyHint: "Ask @Eyad9123",
      sha256: "b".repeat(64),
      copyCount: 0,
      published: true,
      ownerId: ADMIN_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(uDb.collection("lua_scripts").where("published", "==", true).get());
  await assertSucceeds(uDb.collection("lua_scripts").doc("lua_1").update({ copyCount: 1 }));
  await assertFails(uDb.collection("lua_scripts").doc("lua_1").update({ scriptContent: "tampered" }));
  await assertFails(uDb.collection("lua_scripts").doc("lua_1").delete());

  // Download history private to owner
  await assertSucceeds(
    uDb.collection("users").doc(USER_UID).collection("downloads").doc("dl_1").set({
      itemId: "lua_1",
      itemType: "LUA",
      title: "Config Script",
      fileName: "Config_Script.vlua",
      sha256: "b".repeat(64),
      downloadedAt: now,
    })
  );
  await assertFails(
    userCtx(OTHER_UID, "bob@example.com").collection("users").doc(USER_UID).collection("downloads").get()
  );
});
