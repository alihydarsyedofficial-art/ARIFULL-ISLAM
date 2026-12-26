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
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated user: denied across all collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);

  await assertFails(unauthDb.collection(`users/${ALICE_UID}/savedBookmarks`).get());
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/chatMessages`).get());
  await assertFails(unauthDb.collection(`users/${ALICE_UID}/aiCreations`).get());
  await assertFails(
    unauthDb.doc(`users/${ALICE_UID}/savedBookmarks/bm_1`).set({
      userId: ALICE_UID,
      mediaId: "abc12345678",
      title: "Unauthorized",
      channel: "Channel",
      playlistName: "Favorites",
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("SavedBookmarks: owner create, list, partial update, delete succeed; invalid payloads & cross-user denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);

  // Valid Kotlin-mirrored create payload (NO `id` field)
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/savedBookmarks/bm_1`).set({
      userId: ALICE_UID,
      mediaId: "dQw4w9WgXcQ",
      title: "Bangla Cinema Classic",
      channel: "Cinema Hub",
      thumbnailUrl: "https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg",
      durationText: "12:34",
      playlistName: "Favorites",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Owner list succeeds
  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/savedBookmarks`).get());

  // Valid partial update preserving createdAt and userId
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/savedBookmarks/bm_1`).update({
      playlistName: "Weekend Watch",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject mutating immutable createdAt
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/savedBookmarks/bm_1`).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject ghost field / @DocumentId `id` field on create
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/savedBookmarks/bm_2`).set({
      id: "bm_2",
      userId: ALICE_UID,
      mediaId: "xyz98765432",
      title: "Ghost ID",
      channel: "Chan",
      playlistName: "Favs",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/savedBookmarks/bm_future`).set({
      userId: ALICE_UID,
      mediaId: "xyz98765432",
      title: "Future Time",
      channel: "Chan",
      playlistName: "Favs",
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Cross-user read/write/delete denied
  await assertFails(bobDb.doc(`users/${ALICE_UID}/savedBookmarks/bm_1`).get());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/savedBookmarks`).get());
  await assertFails(
    bobDb.doc(`users/${ALICE_UID}/savedBookmarks/bm_1`).update({
      playlistName: "Hijacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(bobDb.doc(`users/${ALICE_UID}/savedBookmarks/bm_1`).delete());

  // Owner delete succeeds
  await assertSucceeds(aliceDb.doc(`users/${ALICE_UID}/savedBookmarks/bm_1`).delete());
});

test("ChatMessages: owner create with groundedSources, list, delete succeed; invalid roles & cross-user denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 1000);

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/chatMessages/msg_1`).set({
      userId: ALICE_UID,
      role: "user",
      text: "Recommend top classic Bangla movies",
      modelUsed: "gemini-4-hydrogen",
      createdAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/chatMessages/msg_2`).set({
      userId: ALICE_UID,
      role: "model",
      text: "Here are acclaimed classics with search grounding.",
      modelUsed: "gemini-4-hydrogen",
      groundedSources: ["https://en.wikipedia.org/wiki/Cinema_of_Bangladesh"],
      createdAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection(`users/${ALICE_UID}/chatMessages`).orderBy("createdAt").get()
  );

  // Reject invalid role
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/chatMessages/msg_bad`).set({
      userId: ALICE_UID,
      role: "system",
      text: "Injected",
      modelUsed: "gemini-4-hydrogen",
      createdAt: now,
    })
  );

  // Reject update (chat messages are append-only)
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/chatMessages/msg_1`).update({ text: "Edited" })
  );

  // Cross-user denied
  await assertFails(bobDb.collection(`users/${ALICE_UID}/chatMessages`).get());

  // Owner delete succeeds
  await assertSucceeds(aliceDb.doc(`users/${ALICE_UID}/chatMessages/msg_1`).delete());
});

test("AiCreations: owner transcript & music records succeed; invalid kind & cross-user denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 1000);

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/aiCreations/cr_1`).set({
      userId: ALICE_UID,
      kind: "transcript",
      title: "Voice Memo Transcript",
      content: "Hello, this is a transcribed audio recording.",
      modelUsed: "gemini-3.5-transcribe",
      createdAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/aiCreations/cr_2`).set({
      userId: ALICE_UID,
      kind: "music",
      title: "Lo-Fi Sunset Beat",
      content: "Warm acoustic guitar and gentle synth pad at 90 BPM",
      modelUsed: "lyria-3-clip-preview",
      createdAt: now,
    })
  );

  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/aiCreations`).get());

  // Invalid kind rejected
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/aiCreations/cr_bad`).set({
      userId: ALICE_UID,
      kind: "admin_override",
      title: "Bad",
      content: "Invalid",
      modelUsed: "lyria-3-clip-preview",
      createdAt: now,
    })
  );

  // Cross-user denied
  await assertFails(bobDb.doc(`users/${ALICE_UID}/aiCreations/cr_1`).get());
  await assertFails(bobDb.doc(`users/${ALICE_UID}/aiCreations/cr_1`).delete());
});

test("AppController: public point-get succeeds; only verified Master Admin alihydarsyedofficial@gmail.com can claim or update; other signed-in users & unverified email denied", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const masterAdminDb = testEnv
    .authenticatedContext(ALICE_UID, {
      email: "alihydarsyedofficial@gmail.com",
      email_verified: true,
    })
    .firestore();
  const unverifiedAdminDb = testEnv
    .authenticatedContext("unverified_admin", {
      email: "alihydarsyedofficial@gmail.com",
      email_verified: false,
    })
    .firestore();
  const bobDb = testEnv
    .authenticatedContext(BOB_UID, {
      email: "randomuser@gmail.com",
      email_verified: true,
    })
    .firestore();
  const aliceDb = masterAdminDb;
  const now = new Date(Date.now() - 1000);

  const validPayload = {
    adminUid: ALICE_UID,
    logoChangeLocked: true,
    activeLogoId: "default",
    welcomeMessage: "Welcome to TRICK A4IF TUBE!",
    promoTeamName: "TRICK A4IF CYBER TEAM",
    maintenanceMode: false,
    maintenanceMessage: "",
    antiTamperStrict: false,
    appDisplayName: "TRICK A4IF TUBE",
    showWelcomeBanner: true,
    apkDownloadUrl: "https://github.com/alihydarsyedofficial-art/TRICK-A4IF/releases/download/latest/TRICK-A4IF-TUBE-Android.apk",
    exeDownloadUrl: "https://github.com/alihydarsyedofficial-art/TRICK-A4IF/releases/download/latest/TRICK-A4IF-TUBE-Setup.exe",
    latestVersionLabel: "v2.5.0",
    showCustomAnnouncement: true,
    customAnnouncementTitle: "MP3 Background Mode Live!",
    customAnnouncementBody: "Switch to MP3 mode for video-off background playback.",
    customAnnouncementUrl: "https://github.com/alihydarsyedofficial-art/TRICK-A4IF/releases/tag/latest",
    customLogoUrl: "https://raw.githubusercontent.com/alihydarsyedofficial-art/TRICK-A4IF/main/logo.png",
    accentColorHex: "#22D3EE",
    defaultPlaybackMode: "MP4",
    defaultZoneId: "explore",
    minSupportedVersion: "1.0.0",
    features: {
      apkDownloadInDrawer: true,
      search: true,
      zones: true,
      mp4Mode: true,
      mp3Mode: true,
      backgroundAudio: true,
      downloads: true,
      aiAssistant: true,
      autoDub: true,
      sponsorSkip: true,
      faceBlur: true,
      playlists: true,
      queue: true,
      offlineLibrary: true,
      updateChecker: true,
    },
    updatedAt: now,
  };

  // Unauthenticated, random signed-in user (Bob), and unverified admin email CANNOT claim appController/config
  await assertFails(unauthDb.doc("appController/config").set(validPayload));
  await assertFails(unauthDb.collection("appController").get());
  await assertFails(
    bobDb.doc("appController/config").set({
      ...validPayload,
      adminUid: BOB_UID,
    })
  );
  await assertFails(
    unverifiedAdminDb.doc("appController/config").set({
      ...validPayload,
      adminUid: "unverified_admin",
    })
  );

  // Verified Master Admin (alihydarsyedofficial@gmail.com) can create config with all feature flags
  await assertSucceeds(aliceDb.doc("appController/config").set(validPayload));

  // Public point-get of config succeeds (list remains denied)
  await assertSucceeds(unauthDb.doc("appController/config").get());
  await assertFails(aliceDb.collection("appController").get());

  // Master Admin can update logo, lock state, and hide/show features
  await assertSucceeds(
    aliceDb.doc("appController/config").set({
      ...validPayload,
      logoChangeLocked: false,
      activeLogoId: "cyber_cyan",
      features: { ...validPayload.features, aiAssistant: false, faceBlur: false },
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Non-admin (Bob) cannot hijack or modify config
  await assertFails(
    bobDb.doc("appController/config").set({
      ...validPayload,
      adminUid: BOB_UID,
      logoChangeLocked: false,
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Invalid logo preset & non-HTTPS APK URL & unknown feature keys rejected
  await assertFails(
    aliceDb.doc("appController/config").set({
      ...validPayload,
      activeLogoId: "hacked_logo",
      updatedAt: new Date(Date.now() - 100),
    })
  );
  await assertFails(
    aliceDb.doc("appController/config").set({
      ...validPayload,
      apkDownloadUrl: "http://insecure.example.com/app.apk",
      updatedAt: new Date(Date.now() - 100),
    })
  );
  await assertFails(
    aliceDb.doc("appController/config").set({
      ...validPayload,
      features: { ...validPayload.features, injectedFlag: true },
      updatedAt: new Date(Date.now() - 100),
    })
  );
  await assertFails(
    aliceDb.doc("appController/config").set({
      ...validPayload,
      customLogoUrl: "http://insecure.example.com/logo.png",
      updatedAt: new Date(Date.now() - 100),
    })
  );
  await assertFails(
    aliceDb.doc("appController/config").set({
      ...validPayload,
      accentColorHex: "not-a-hex",
      updatedAt: new Date(Date.now() - 100),
    })
  );
  await assertFails(
    aliceDb.doc("appController/config").set({
      ...validPayload,
      defaultPlaybackMode: "AVI",
      updatedAt: new Date(Date.now() - 100),
    })
  );

  // Master Admin can save primary + up to 5 HTTPS backup Cloudflare Worker URLs
  await assertSucceeds(
    aliceDb.doc("appController/config").set({
      ...validPayload,
      cloudflareWorkerUrl: "https://trick-a4if-edge.example.workers.dev",
      cloudflareEnabled: true,
      cloudflareBackupWorkerUrls: [
        "https://trick-a4if-edge-b1.example.workers.dev",
        "https://trick-a4if-edge-b2.example.workers.dev",
      ],
      updatedAt: new Date(Date.now() - 80),
    })
  );

  // Non-HTTPS backup worker URL rejected
  await assertFails(
    aliceDb.doc("appController/config").set({
      ...validPayload,
      cloudflareBackupWorkerUrls: ["http://insecure-worker.example.com"],
      updatedAt: new Date(Date.now() - 70),
    })
  );

  // More than 5 backup worker URLs rejected
  await assertFails(
    aliceDb.doc("appController/config").set({
      ...validPayload,
      cloudflareBackupWorkerUrls: [
        "https://w1.example.workers.dev",
        "https://w2.example.workers.dev",
        "https://w3.example.workers.dev",
        "https://w4.example.workers.dev",
        "https://w5.example.workers.dev",
        "https://w6.example.workers.dev",
      ],
      updatedAt: new Date(Date.now() - 60),
    })
  );

  // Delete always denied
  await assertFails(aliceDb.doc("appController/config").delete());
});

test("AdminLoginAttempts & BannedClients: audit logging, dynamic allowedAdminEmails, and IP/Device ban rules", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv
    .authenticatedContext(ALICE_UID, {
      email: "alihydarsyedofficial@gmail.com",
      email_verified: true,
    })
    .firestore();
  const bobDb = testEnv
    .authenticatedContext(BOB_UID, {
      email: "intruder@gmail.com",
      email_verified: true,
    })
    .firestore();
  const now = new Date(Date.now() - 1000);

  // Authenticated intruder attempt can be logged to AdminAuthLog strictly for their own uid+email
  await assertSucceeds(
    bobDb.doc("AdminAuthLog/log_bob_1").set({
      uid: BOB_UID,
      email: "intruder@gmail.com",
      ipAddress: "203.0.113.42",
      ipHash: "1".repeat(64),
      deviceFingerprint: "and_dev-xyz-123|Pixel 8|203.0.113.42",
      deviceId: "dev-xyz-123",
      deviceHash: "2".repeat(64),
      deviceInfo: "Pixel 8 (Android 14)",
      platform: "android",
      status: "DENIED_UNAUTHORIZED",
      reason: "Unauthorized Google account attempted Master Admin login",
      attemptedAt: now,
    })
  );

  // Spoofing another user's email or reading AdminAuthLog as non-admin fails
  await assertFails(
    bobDb.doc("AdminAuthLog/log_spoof").set({
      uid: BOB_UID,
      email: "alihydarsyedofficial@gmail.com",
      ipAddress: "203.0.113.42",
      ipHash: "1".repeat(64),
      deviceFingerprint: "spoof_fp",
      deviceId: "dev-xyz-123",
      deviceHash: "2".repeat(64),
      deviceInfo: "Spoof",
      platform: "web",
      status: "SUCCESS",
      reason: "Spoof",
      attemptedAt: now,
    })
  );
  await assertFails(bobDb.collection("AdminAuthLog").get());
  await assertFails(unauthDb.collection("AdminAuthLog").get());

  // Master Admin can list & delete AdminAuthLog entries
  await assertSucceeds(aliceDb.collection("AdminAuthLog").get());
  await assertSucceeds(aliceDb.doc("AdminAuthLog/log_bob_1").delete());

  // Legacy adminLoginAttempts compatibility
  await assertSucceeds(
    bobDb.doc("adminLoginAttempts/att_bob_1").set({
      uid: BOB_UID,
      email: "intruder@gmail.com",
      ipAddress: "203.0.113.42",
      ipHash: "1".repeat(64),
      deviceId: "dev-xyz-123",
      deviceHash: "2".repeat(64),
      deviceInfo: "Pixel 8 (Android 14)",
      platform: "android",
      status: "DENIED_UNAUTHORIZED",
      reason: "Unauthorized Google account attempted Master Admin login",
      attemptedAt: now,
    })
  );
  await assertFails(bobDb.collection("adminLoginAttempts").get());
  await assertFails(unauthDb.collection("adminLoginAttempts").get());
  await assertSucceeds(aliceDb.collection("adminLoginAttempts").get());
  await assertSucceeds(aliceDb.doc("adminLoginAttempts/att_bob_1").delete());

  // Non-admin cannot create or list banList (or legacy bannedClients)
  const banKey = "ip_" + "1".repeat(48);
  const devBanKey = "dev_" + "2".repeat(48);
  await assertFails(
    bobDb.doc(`banList/${banKey}`).set({
      banType: "IP",
      targetValue: "203.0.113.42",
      active: true,
      reason: "Test",
      bannedByUid: BOB_UID,
      createdAt: now,
    })
  );
  await assertFails(bobDb.collection("banList").get());
  await assertFails(unauthDb.collection("banList").get());
  await assertFails(bobDb.collection("bannedClients").get());

  // Master Admin can create IP & Device bans in banList, list all bans, and lift bans; client can point-get its own hash key on startup
  await assertSucceeds(
    aliceDb.doc(`banList/${banKey}`).set({
      banType: "IP",
      targetValue: "203.0.113.42",
      active: true,
      reason: "Repeated unauthorized admin login attempts",
      email: "intruder@gmail.com",
      deviceInfo: "Pixel 8 (Android 14)",
      bannedByUid: ALICE_UID,
      createdAt: now,
    })
  );
  await assertSucceeds(
    aliceDb.doc(`banList/${devBanKey}`).set({
      banType: "DEVICE",
      targetValue: "and_device_abc123",
      active: true,
      reason: "Blocked device ID",
      bannedByUid: ALICE_UID,
      createdAt: now,
    })
  );
  await assertSucceeds(unauthDb.doc(`banList/${banKey}`).get());
  await assertSucceeds(unauthDb.doc(`banList/${devBanKey}`).get());
  await assertSucceeds(aliceDb.collection("banList").get());
  await assertSucceeds(aliceDb.doc(`banList/${banKey}`).delete());
  await assertSucceeds(aliceDb.doc(`banList/${devBanKey}`).delete());

  // Legacy bannedClients compatibility check
  await assertSucceeds(
    aliceDb.doc(`bannedClients/${banKey}`).set({
      banType: "IP",
      targetValue: "203.0.113.42",
      active: true,
      reason: "Legacy ban record",
      bannedByUid: ALICE_UID,
      createdAt: now,
    })
  );
  await assertSucceeds(unauthDb.doc(`bannedClients/${banKey}`).get());
  await assertSucceeds(aliceDb.doc(`bannedClients/${banKey}`).delete());
});

test("Global MovieForensicRegistry, ChannelTrustRegistry, and CommunityFakeReports security & atomicity", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv
    .authenticatedContext(ALICE_UID, {
      email: "alihydarsyedofficial@gmail.com",
      email_verified: true,
    })
    .firestore();
  const bobDb = testEnv
    .authenticatedContext(BOB_UID, {
      email: "viewer1@gmail.com",
      email_verified: true,
    })
    .firestore();
  const charlieUid = "charlie_789";
  const charlieDb = testEnv
    .authenticatedContext(charlieUid, {
      email: "viewer2@gmail.com",
      email_verified: true,
    })
    .firestore();

  const now = new Date(Date.now() - 1000);
  const videoId = "dQw4w9WgXcQ";
  const channelKey = "ch_UCFakeCinema123";

  const moviePayload = {
    videoId,
    uploadedTitle: "Pushpa 3 Full Movie 2026 HD",
    channelName: "Fake Movie Hub",
    channelKey,
    verdict: "NON_VERIFIED_FAKE",
    confidence: 92,
    suggestedRealTitle: "Old 2016 Action Film",
    fakeTitleDetected: "Pushpa 3 Full Movie 2026 HD",
    thumbnailMatchesContent: false,
    thumbnailVsVideoMismatch: true,
    thumbnailHeroName: "Allu Arjun",
    videoActualHeroName: "Different Actor",
    reason: "4-frame forensic check found mismatched hero between thumbnail and video frames.",
    communityFakeReports: 0,
    communityFlagged: false,
    submittedByUid: BOB_UID,
    auditedAt: now,
    updatedAt: now,
  };

  // Unauthenticated cannot create or list movieForensicRegistry
  await assertFails(unauthDb.doc(`movieForensicRegistry/${videoId}`).set(moviePayload));
  await assertFails(unauthDb.collection("movieForensicRegistry").get());

  // Signed-in user can create a valid forensic cache entry; ghost fields or invalid videoId rejected
  await assertSucceeds(bobDb.doc(`movieForensicRegistry/${videoId}`).set(moviePayload));
  await assertFails(
    bobDb.doc("movieForensicRegistry/bad_id").set({ ...moviePayload, videoId: "bad_id" })
  );
  await assertFails(
    bobDb.doc("movieForensicRegistry/abc12345678").set({
      ...moviePayload,
      videoId: "abc12345678",
      ghostAdminField: true,
    })
  );

  // Public point-get by valid 11-char videoId succeeds (instant 0ms badge lookup); list denied to non-admin
  await assertSucceeds(unauthDb.doc(`movieForensicRegistry/${videoId}`).get());
  await assertFails(bobDb.collection("movieForensicRegistry").get());
  await assertSucceeds(aliceDb.collection("movieForensicRegistry").get());

  // Standalone communityFakeReports increment WITHOUT creating the caller's report doc fails (existsAfter guard!)
  await assertFails(
    charlieDb.doc(`movieForensicRegistry/${videoId}`).update({
      communityFakeReports: 1,
      communityFlagged: false,
      updatedAt: now,
    })
  );

  // Atomic batch creating Charlie's deterministic report ({videoId}_{uid}) + incrementing counter by +1 succeeds!
  const batch = charlieDb.batch();
  batch.set(charlieDb.doc(`communityFakeReports/${videoId}_${charlieUid}`), {
    videoId,
    channelKey,
    channelName: "Fake Movie Hub",
    videoTitle: "Pushpa 3 Full Movie 2026 HD",
    reporterUid: charlieUid,
    reasonCode: "HERO_THUMBNAIL_MISMATCH",
    note: "Thumbnail shows Allu Arjun but inside is a completely different old movie.",
    platform: "web",
    createdAt: now,
  });
  batch.update(charlieDb.doc(`movieForensicRegistry/${videoId}`), {
    communityFakeReports: 1,
    communityFlagged: false,
    updatedAt: now,
  });
  await assertSucceeds(batch.commit());

  // Anti-spam: Charlie cannot submit a report under another ID or spoof another UID, and cannot edit/delete reports
  await assertFails(
    charlieDb.doc(`communityFakeReports/${videoId}_fake_second_id`).set({
      videoId,
      channelKey,
      channelName: "Fake Movie Hub",
      videoTitle: "Pushpa 3 Full Movie 2026 HD",
      reporterUid: charlieUid,
      reasonCode: "CLICKBAIT_TITLE",
      platform: "web",
      createdAt: now,
    })
  );
  await assertFails(
    charlieDb.doc(`communityFakeReports/${videoId}_${charlieUid}`).update({
      note: "Edited",
    })
  );
  await assertFails(charlieDb.doc(`communityFakeReports/${videoId}_${charlieUid}`).delete());

  // Privacy: Bob cannot read Charlie's report or list all reports; Charlie can read/list only own reports
  await assertFails(bobDb.doc(`communityFakeReports/${videoId}_${charlieUid}`).get());
  await assertFails(bobDb.collection("communityFakeReports").get());
  await assertSucceeds(charlieDb.doc(`communityFakeReports/${videoId}_${charlieUid}`).get());
  await assertSucceeds(bobDb.doc(`communityFakeReports/${videoId}_${BOB_UID}`).get());
  await assertSucceeds(
    charlieDb.collection("communityFakeReports").where("reporterUid", "==", charlieUid).get()
  );

  // ChannelTrustRegistry: signed-in user can record channel trust; public point-get works; +1 escalation works
  await assertSucceeds(
    bobDb.doc(`channelTrustRegistry/${channelKey}`).set({
      channelKey,
      channelName: "Fake Movie Hub",
      channelId: "UCFakeCinema123",
      status: "SUSPICIOUS",
      fakeVideoCount: 1,
      verifiedVideoCount: 0,
      communityReportCount: 0,
      reason: "1 fake movie detected.",
      updatedByUid: BOB_UID,
      auditedAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(unauthDb.doc(`channelTrustRegistry/${channelKey}`).get());
  await assertFails(bobDb.collection("channelTrustRegistry").get());
  await assertSucceeds(
    charlieDb.doc(`channelTrustRegistry/${channelKey}`).update({
      communityReportCount: 1,
      status: "SUSPICIOUS",
      reason: "Community reported fake hero thumbnail.",
      updatedByUid: charlieUid,
      updatedAt: now,
    })
  );
  // Reject jumping communityReportCount by +50 (anti-abuse)
  await assertFails(
    charlieDb.doc(`channelTrustRegistry/${channelKey}`).update({
      communityReportCount: 51,
      status: "FAKE_UPLOADER_CHANNEL",
      reason: "Spam jump",
      updatedByUid: charlieUid,
      updatedAt: now,
    })
  );

  // Master Admin can moderate/delete records
  await assertSucceeds(aliceDb.collection("communityFakeReports").get());
  await assertSucceeds(aliceDb.doc(`communityFakeReports/${videoId}_${charlieUid}`).delete());
  await assertSucceeds(aliceDb.doc(`movieForensicRegistry/${videoId}`).delete());
  await assertSucceeds(aliceDb.doc(`channelTrustRegistry/${channelKey}`).delete());
});

test("V3 RLS: watchEvents, playbackResume, watchHistory, playlists, offlineSync & userFeedback deny unauth, cross-user IDOR, and privilege escalation", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 1000);

  // Unauthenticated reads/writes denied across all user subcollections & userFeedback
  await assertFails(unauthDb.doc(`users/${ALICE_UID}/watchEvents/ev_1`).get());
  await assertFails(unauthDb.doc(`users/${ALICE_UID}/playbackResume/dQw4w9WgXcQ`).get());
  await assertFails(unauthDb.doc(`users/${ALICE_UID}/watchHistory/dQw4w9WgXcQ`).get());
  await assertFails(unauthDb.doc(`users/${ALICE_UID}/playlists/pl_1`).get());
  await assertFails(unauthDb.doc(`users/${ALICE_UID}/offlineSync/of_1`).get());
  await assertFails(unauthDb.doc("userFeedback/feedback_1234567890").get());

  // Owner writes succeed
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/watchHistory/dQw4w9WgXcQ`).set({
      ownerId: ALICE_UID,
      videoId: "dQw4w9WgXcQ",
      title: "Bangla Movie HD",
      watchedAt: now,
    })
  );
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/playlists/pl_1`).set({
      ownerId: ALICE_UID,
      name: "Favorites",
      videoIds: ["dQw4w9WgXcQ"],
      updatedAt: now,
    })
  );
  await assertSucceeds(
    aliceDb.doc(`users/${ALICE_UID}/offlineSync/of_1`).set({
      ownerId: ALICE_UID,
      mediaId: "dQw4w9WgXcQ",
      format: "mp4",
      syncedAt: now,
    })
  );

  // Privilege escalation fields rejected even for owner
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/playlists/pl_esc`).set({
      ownerId: ALICE_UID,
      name: "Escalation",
      videoIds: [],
      isAdmin: true,
      role: "admin",
      updatedAt: now,
    })
  );

  // Cross-user IDOR reads/writes denied
  await assertFails(bobDb.doc(`users/${ALICE_UID}/watchHistory/dQw4w9WgXcQ`).get());
  await assertFails(bobDb.doc(`users/${ALICE_UID}/playlists/pl_1`).get());
  await assertFails(bobDb.doc(`users/${ALICE_UID}/offlineSync/of_1`).get());
  await assertFails(
    bobDb.doc(`users/${ALICE_UID}/playlists/pl_1`).update({
      name: "Hijacked",
      updatedAt: now,
    })
  );
});

// V4 RLS assertions: userSettings owner lock & permissions privilege-escalation guard
assert.ok(rulesSource.includes("match /userSettings/{settingId}"), "userSettings RLS block required");
assert.ok(rulesSource.includes("!('permissions' in data)"), "permissions privilege escalation guard required");
