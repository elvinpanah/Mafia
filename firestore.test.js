const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const HOST_UID = "host_alice";
const PLAYER_B = "player_bob";
const PLAYER_C = "player_carol";
const ROOM_ID = "MAF7K2";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function nowPast() {
  return new Date(Date.now() - 2000);
}

function makeRoomPayload(overrides = {}) {
  const ts = nowPast();
  return {
    hostId: HOST_UID,
    title: "Baku Noir Salon",
    visibility: "PUBLIC",
    status: "WAITING",
    phase: "LOBBY",
    roundNumber: 0,
    phaseEndTimeMs: 0,
    minPlayers: 4,
    maxPlayers: 10,
    playerIds: [HOST_UID],
    alivePlayerIds: [HOST_UID],
    includeManiac: true,
    includeLover: false,
    voiceEnabled: true,
    winnerTeam: "NONE",
    lastAnnouncement: "",
    lastEliminatedId: "",
    lastEliminatedName: "",
    lastEliminatedRole: "",
    discussionSeconds: 90,
    nightSeconds: 35,
    voteSeconds: 30,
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

test("Unauthenticated users cannot read or write profiles or rooms", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.collection("users").doc(HOST_UID).get());
  await assertFails(db.collection("rooms").where("status", "==", "WAITING").where("visibility", "==", "PUBLIC").get());
  await assertFails(db.collection("rooms").doc(ROOM_ID).set(makeRoomPayload()));
});

test("User profile isolation and valid partial updates", async () => {
  const aliceDb = testEnv.authenticatedContext(HOST_UID).firestore();
  const bobDb = testEnv.authenticatedContext(PLAYER_B).firestore();
  const ts = nowPast();

  await assertSucceeds(
    aliceDb.collection("users").doc(HOST_UID).set({
      userId: HOST_UID,
      displayName: "Elvin",
      avatarKey: "fedora_gold",
      preferredLang: "az",
      gamesPlayed: 0,
      gamesWon: 0,
      mafiaWins: 0,
      citizenWins: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Cross-user read & write denied
  await assertFails(bobDb.collection("users").doc(HOST_UID).get());
  await assertFails(bobDb.collection("users").doc(HOST_UID).update({ displayName: "Hack", updatedAt: nowPast() }));

  // Owner partial update succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(HOST_UID).update({
      displayName: "Don Elvin",
      updatedAt: nowPast(),
    })
  );

  // Reject ghost field / @DocumentId 'id'
  await assertFails(
    aliceDb.collection("users").doc(HOST_UID).update({
      isAdmin: true,
      updatedAt: nowPast(),
    })
  );
  // Reject future timestamp
  await assertFails(
    aliceDb.collection("users").doc(HOST_UID).update({
      displayName: "Future",
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

test("Public matchmaking query, join, player sync, and room rules", async () => {
  const hostDb = testEnv.authenticatedContext(HOST_UID).firestore();
  const bobDb = testEnv.authenticatedContext(PLAYER_B).firestore();
  const ts = nowPast();

  // Host creates room
  await assertSucceeds(hostDb.collection("rooms").doc(ROOM_ID).set(makeRoomPayload()));
  await assertSucceeds(
    hostDb.collection("rooms").doc(ROOM_ID).collection("players").doc(HOST_UID).set({
      userId: HOST_UID,
      roomId: ROOM_ID,
      hostId: HOST_UID,
      displayName: "Alice",
      avatarKey: "fedora_gold",
      seatNumber: 1,
      alive: true,
      ready: true,
      muted: false,
      speaking: false,
      revealedRole: "",
      memberUids: [HOST_UID],
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Bob discovers room via exact public matchmaking query
  await assertSucceeds(
    bobDb.collection("rooms")
      .where("status", "==", "WAITING")
      .where("visibility", "==", "PUBLIC")
      .get()
  );

  // Unfiltered list fails
  await assertFails(bobDb.collection("rooms").get());

  // Bob joins atomically: room + own player doc + sync memberUids on Alice doc
  const joinTs = nowPast();
  await assertSucceeds(
    bobDb.collection("rooms").doc(ROOM_ID).update({
      playerIds: [HOST_UID, PLAYER_B],
      alivePlayerIds: [HOST_UID, PLAYER_B],
      updatedAt: joinTs,
    })
  );
  await assertSucceeds(
    bobDb.collection("rooms").doc(ROOM_ID).collection("players").doc(PLAYER_B).set({
      userId: PLAYER_B,
      roomId: ROOM_ID,
      hostId: HOST_UID,
      displayName: "Bob",
      avatarKey: "badge_blue",
      seatNumber: 2,
      alive: true,
      ready: false,
      muted: false,
      speaking: false,
      revealedRole: "",
      memberUids: [HOST_UID, PLAYER_B],
      createdAt: joinTs,
      updatedAt: joinTs,
    })
  );
  await assertSucceeds(
    bobDb.collection("rooms").doc(ROOM_ID).collection("players").doc(HOST_UID).update({
      memberUids: [HOST_UID, PLAYER_B],
      updatedAt: joinTs,
    })
  );

  // Bob lists room players aligned with memberUids
  await assertSucceeds(
    bobDb.collection("rooms").doc(ROOM_ID).collection("players")
      .where("memberUids", "array-contains", PLAYER_B)
      .get()
  );

  // Bob cannot hijack phase transitions (host only)
  await assertFails(
    bobDb.collection("rooms").doc(ROOM_ID).update({
      phase: "NIGHT",
      status: "PLAYING",
      updatedAt: nowPast(),
    })
  );
});

test("Secret role isolation prevents citizens from spying on Mafia roles", async () => {
  const hostDb = testEnv.authenticatedContext(HOST_UID).firestore();
  const bobDb = testEnv.authenticatedContext(PLAYER_B).firestore();
  const carolDb = testEnv.authenticatedContext(PLAYER_C).firestore();
  const ts = nowPast();

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("rooms").doc(ROOM_ID).set(
      makeRoomPayload({
        status: "PLAYING",
        phase: "NIGHT",
        roundNumber: 1,
        playerIds: [HOST_UID, PLAYER_B, PLAYER_C],
        alivePlayerIds: [HOST_UID, PLAYER_B, PLAYER_C],
      })
    );
  });

  // Host deals roles: Alice = DON (visible to Alice & Bob), Bob = MAFIA (visible to Alice & Bob), Carol = CITIZEN (visible to Alice & Carol)
  await assertSucceeds(
    hostDb.collection("rooms").doc(ROOM_ID).collection("roles").doc(HOST_UID).set({
      userId: HOST_UID,
      roomId: ROOM_ID,
      hostId: HOST_UID,
      role: "DON",
      visibleToUids: [HOST_UID, PLAYER_B],
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    hostDb.collection("rooms").doc(ROOM_ID).collection("roles").doc(PLAYER_C).set({
      userId: PLAYER_C,
      roomId: ROOM_ID,
      hostId: HOST_UID,
      role: "CITIZEN",
      visibleToUids: [PLAYER_C, HOST_UID],
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Mafia Bob can see Don Alice's role
  await assertSucceeds(bobDb.collection("rooms").doc(ROOM_ID).collection("roles").doc(HOST_UID).get());
  // Citizen Carol CANNOT spy on Don Alice's role
  await assertFails(carolDb.collection("rooms").doc(ROOM_ID).collection("roles").doc(HOST_UID).get());
  // Carol CAN query her own visible roles
  await assertSucceeds(
    carolDb.collection("rooms").doc(ROOM_ID).collection("roles")
      .where("visibleToUids", "array-contains", PLAYER_C)
      .get()
  );
});

test("Voice chat WebRTC signals are scoped strictly to sender and recipient", async () => {
  const hostDb = testEnv.authenticatedContext(HOST_UID).firestore();
  const bobDb = testEnv.authenticatedContext(PLAYER_B).firestore();
  const carolDb = testEnv.authenticatedContext(PLAYER_C).firestore();

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("rooms").doc(ROOM_ID).set(
      makeRoomPayload({
        playerIds: [HOST_UID, PLAYER_B, PLAYER_C],
        alivePlayerIds: [HOST_UID, PLAYER_B, PLAYER_C],
      })
    );
  });

  await assertSucceeds(
    hostDb.collection("rooms").doc(ROOM_ID).collection("signals").doc("sig_1").set({
      roomId: ROOM_ID,
      fromUserId: HOST_UID,
      toUserId: PLAYER_B,
      signalType: "OFFER",
      payload: "{\"sdp\":\"v=0...\"}",
      createdAt: nowPast(),
    })
  );

  // Bob can query incoming signals addressed to him
  await assertSucceeds(
    bobDb.collection("rooms").doc(ROOM_ID).collection("signals")
      .where("toUserId", "==", PLAYER_B)
      .get()
  );
  // Carol cannot snoop on Bob's WebRTC SDP signal
  await assertFails(carolDb.collection("rooms").doc(ROOM_ID).collection("signals").doc("sig_1").get());
  // Spoofing sender fails
  await assertFails(
    carolDb.collection("rooms").doc(ROOM_ID).collection("signals").doc("sig_spoof").set({
      roomId: ROOM_ID,
      fromUserId: HOST_UID,
      toUserId: PLAYER_B,
      signalType: "ICE",
      payload: "candidate",
      createdAt: nowPast(),
    })
  );
});

test("Terminal state locking prevents updates after room is FINISHED", async () => {
  const hostDb = testEnv.authenticatedContext(HOST_UID).firestore();
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("rooms").doc(ROOM_ID).set(
      makeRoomPayload({
        status: "FINISHED",
        phase: "GAME_OVER",
        winnerTeam: "CITIZENS",
      })
    );
  });

  await assertFails(
    hostDb.collection("rooms").doc(ROOM_ID).update({
      winnerTeam: "MAFIA",
      updatedAt: nowPast(),
    })
  );
});
