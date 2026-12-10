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

test("Unauthenticated user cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const past = new Date(Date.now() - 2000);

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("watchHistory").get()
  );
  await assertFails(
    unauthDb.collection("reviews").where("publicVisible", "==", true).get()
  );
  await assertFails(
    unauthDb.collection("reviews").doc("movie_101_alice_123").set({
      userId: ALICE_UID,
      authorName: "Alice",
      mediaId: "movie_101",
      mediaType: "MOVIE",
      mediaTitle: "Inception",
      rating: 5,
      headline: "Masterpiece",
      body: "Incredible layered thriller.",
      containsSpoilers: false,
      publicVisible: true,
      createdAt: past,
      updatedAt: past,
    })
  );
});

test("User profile: owner create/update succeeds; cross-user and ghost fields fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice Cinema",
      favoriteGenres: ["Sci-Fi", "Drama"],
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      favoriteGenres: ["Sci-Fi", "Thriller", "Drama"],
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      displayName: "Hijacked",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("WatchHistory: owner CRUD and list succeed; cross-user and invalid payloads fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("watchHistory").get()
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("watchHistory")
      .doc("movie_27205")
      .set({
        userId: ALICE_UID,
        mediaId: "movie_27205",
        mediaType: "MOVIE",
        title: "Inception",
        posterUrl: "https://example.com/poster.jpg",
        genres: ["Sci-Fi", "Action"],
        castNames: ["Leonardo DiCaprio", "Joseph Gordon-Levitt"],
        director: "Christopher Nolan",
        releaseYear: "2010",
        status: "WATCHED",
        userRating: 5,
        createdAt: created,
        updatedAt: created,
      })
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("watchHistory")
      .doc("movie_27205")
      .update({
        status: "WATCHLIST",
        userRating: 4,
        updatedAt: new Date(Date.now() - 1000),
      })
  );

  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("watchHistory")
      .doc("movie_999")
      .set({
        userId: ALICE_UID,
        mediaId: "movie_999",
        mediaType: "MOVIE",
        title: "Future Film",
        genres: ["Drama"],
        castNames: [],
        releaseYear: "2026",
        status: "WATCHLIST",
        userRating: 0,
        createdAt: new Date(Date.now() + 60000),
        updatedAt: new Date(Date.now() + 60000),
      })
  );

  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("watchHistory")
      .doc("movie_27205")
      .update({
        status: "WATCHED",
        userRating: 6,
        updatedAt: new Date(Date.now() - 1000),
      })
  );

  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("watchHistory").get()
  );

  await assertSucceeds(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("watchHistory")
      .doc("movie_27205")
      .delete()
  );
});

test("Reviews: author create/update/delete, community filtered reads, and strict isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("reviews").doc("tv_169_alice_123").set({
      userId: ALICE_UID,
      authorName: "Alice Cinema",
      mediaId: "tv_169",
      mediaType: "TV_SHOW",
      mediaTitle: "Breaking Bad",
      rating: 5,
      headline: "Peak Television",
      body: "Unmatched character transformation and cinematography.",
      containsSpoilers: false,
      publicVisible: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("reviews").doc("tv_169_alice_123").update({
      authorName: "Alice Cinema",
      rating: 5,
      headline: "All-Time Peak Television",
      body: "Still holds up on every rewatch.",
      containsSpoilers: false,
      publicVisible: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertSucceeds(
    bobDb
      .collection("reviews")
      .where("mediaId", "==", "tv_169")
      .where("publicVisible", "==", true)
      .get()
  );

  await assertSucceeds(
    aliceDb.collection("reviews").where("userId", "==", ALICE_UID).get()
  );

  await assertFails(bobDb.collection("reviews").get());

  await assertFails(
    bobDb.collection("reviews").doc("tv_169_alice_123").update({
      rating: 1,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(bobDb.collection("reviews").doc("tv_169_alice_123").delete());

  await assertSucceeds(
    aliceDb.collection("reviews").doc("tv_169_alice_123").delete()
  );
});
