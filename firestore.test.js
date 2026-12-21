const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ADMIN_EMAIL = "luckykumar222637@gmail.com";
const ALICE_UID = "alice_123";
const ALICE_EMAIL = "alice@gmail.com";
const BOB_UID = "bob_456";
const BOB_EMAIL = "bob@gmail.com";
const ADMIN_UID = "admin_owner";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function baseUserDoc(uid, email, name, now) {
  return {
    userId: uid,
    email,
    displayName: name,
    plan: "FREE",
    planStatus: "active",
    imagesUsed: 0,
    imageLimit: 10,
    videosUsed: 0,
    videoLimit: 5,
    chatsUsed: 0,
    chatLimit: 100,
    coins: 50,
    dailyClaimDate: "",
    role: "user",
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
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

test("Unauthenticated users cannot read or write profiles or payment requests", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);
  await assertFails(db.collection("users").doc(ALICE_UID).get());
  await assertFails(db.collection("users").doc(ALICE_UID).set(baseUserDoc(ALICE_UID, ALICE_EMAIL, "Alice", now)));
  await assertFails(db.collection("paymentRequests").get());
  await assertFails(db.collection("announcements").get());
});

test("User signup creates FREE profile only and blocks privilege escalation", async () => {
  const now = new Date(Date.now() - 2000);
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: ALICE_EMAIL, email_verified: true }).firestore();

  // Valid FREE signup succeeds
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).set(baseUserDoc(ALICE_UID, ALICE_EMAIL, "Alice", now)));

  // Trying to self-assign ULTRA or admin fails
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).set({
      ...baseUserDoc(BOB_UID, BOB_EMAIL, "Bob", now),
      plan: "ULTRA",
    })
  );
  await assertFails(
    testEnv.authenticatedContext(BOB_UID, { email: BOB_EMAIL, email_verified: true }).firestore()
      .collection("users").doc(BOB_UID).set({
        ...baseUserDoc(BOB_UID, BOB_EMAIL, "Bob", now),
        role: "admin",
      })
  );

  // Alice cannot list all users (PII isolation)
  await assertFails(aliceDb.collection("users").get());
});

test("User cannot self-upgrade plan or exceed monthly limits", async () => {
  const now = new Date(Date.now() - 5000);
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: ALICE_EMAIL, email_verified: true }).firestore();
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).set(baseUserDoc(ALICE_UID, ALICE_EMAIL, "Alice", now)));

  // Cannot self-upgrade plan
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      plan: "ULTRA",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Valid +1 image usage increment succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      imagesUsed: 1,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Cannot jump imagesUsed by +5
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      imagesUsed: 6,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Valid daily +10 coin claim succeeds once
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      coins: 60,
      dailyClaimDate: "2026-12-21",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Cannot claim again on same day
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      coins: 70,
      dailyClaimDate: "2026-12-21",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("UPI payment requests enforce anurag.k008@ptyes, matching INR amount, and admin-only approval", async () => {
  const now = new Date(Date.now() - 4000);
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: ALICE_EMAIL, email_verified: true }).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true }).firestore();
  const spoofAdminDb = testEnv.authenticatedContext("spoof_1", { email: ADMIN_EMAIL, email_verified: false }).firestore();

  const validPay = {
    userId: ALICE_UID,
    userEmail: ALICE_EMAIL,
    userName: "Alice",
    requestedPlan: "PRO",
    amountInr: 499,
    upiId: "anurag.k008@ptyes",
    utrNumber: "UTR1234567890",
    status: "pending",
    createdAt: now,
    updatedAt: now,
  };

  // Wrong UPI ID rejected
  await assertFails(aliceDb.collection("paymentRequests").doc("pay_bad_upi").set({ ...validPay, upiId: "hacker@upi" }));

  // Wrong INR amount rejected
  await assertFails(aliceDb.collection("paymentRequests").doc("pay_bad_amt").set({ ...validPay, amountInr: 1 }));

  // Valid request succeeds
  await assertSucceeds(aliceDb.collection("paymentRequests").doc("pay_1").set(validPay));

  // Alice can list her own requests, NOT unfiltered
  await assertSucceeds(aliceDb.collection("paymentRequests").where("userId", "==", ALICE_UID).get());
  await assertFails(aliceDb.collection("paymentRequests").get());

  // Unverified spoof admin cannot approve
  await assertFails(
    spoofAdminDb.collection("paymentRequests").doc("pay_1").update({
      status: "approved",
      reviewedBy: ADMIN_EMAIL,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Alice cannot self-approve
  await assertFails(
    aliceDb.collection("paymentRequests").doc("pay_1").update({
      status: "approved",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Verified real admin can list all and approve
  await assertSucceeds(adminDb.collection("paymentRequests").get());
  await assertSucceeds(
    adminDb.collection("paymentRequests").doc("pay_1").update({
      status: "approved",
      reviewedBy: ADMIN_EMAIL,
      adminNote: "UPI verified",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Terminal state lock: approved request cannot be flipped back
  await assertFails(
    adminDb.collection("paymentRequests").doc("pay_1").update({
      status: "rejected",
      reviewedBy: ADMIN_EMAIL,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Admin can issue free subscription gift and recipient atomically claims it", async () => {
  const now = new Date(Date.now() - 5000);
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: ALICE_EMAIL, email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: BOB_EMAIL, email_verified: true }).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true }).firestore();

  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).set(baseUserDoc(ALICE_UID, ALICE_EMAIL, "Alice", now)));

  // Non-admin cannot create giftGrants
  await assertFails(
    aliceDb.collection("giftGrants").doc("gift_1").set({
      recipientEmail: ALICE_EMAIL,
      plan: "ULTRA",
      durationDays: 30,
      expiresAt: "2027-01-20",
      giftedBy: ADMIN_EMAIL,
      status: "pending",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Verified admin creates free ULTRA gift for Alice
  await assertSucceeds(
    adminDb.collection("giftGrants").doc("gift_1").set({
      recipientEmail: ALICE_EMAIL,
      plan: "ULTRA",
      durationDays: 30,
      expiresAt: "2027-01-20",
      note: "Welcome VIP!",
      giftedBy: ADMIN_EMAIL,
      status: "pending",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Bob cannot read or claim Alice's gift
  await assertFails(bobDb.collection("giftGrants").doc("gift_1").get());
  await assertFails(bobDb.collection("giftGrants").where("recipientEmail", "==", ALICE_EMAIL).get());

  // Alice can query her pending gifts
  await assertSucceeds(aliceDb.collection("giftGrants").where("recipientEmail", "==", ALICE_EMAIL).get());

  // Alice atomically claims gift_1 in a batch
  const batch = aliceDb.batch();
  batch.update(aliceDb.collection("giftGrants").doc("gift_1"), {
    status: "claimed",
    recipientUid: ALICE_UID,
    recipientName: "Alice",
    updatedAt: new Date(Date.now() - 1000),
  });
  batch.update(aliceDb.collection("users").doc(ALICE_UID), {
    plan: "ULTRA",
    planStatus: "gifted",
    imageLimit: 500,
    videoLimit: 50,
    chatLimit: 10000,
    imagesUsed: 0,
    videosUsed: 0,
    chatsUsed: 0,
    giftedBy: ADMIN_EMAIL,
    giftExpiresAt: "2027-01-20",
    giftGrantId: "gift_1",
    updatedAt: new Date(Date.now() - 1000),
  });
  await assertSucceeds(batch.commit());
});

test("User conversations and messages are strictly owner-isolated", async () => {
  const now = new Date(Date.now() - 2000);
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: ALICE_EMAIL, email_verified: true }).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID, { email: BOB_EMAIL, email_verified: true }).firestore();

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("conversations").doc("conv_1").set({
      userId: ALICE_UID,
      title: "My Chat",
      modelId: "gemini-4-hydrogen",
      lastMessagePreview: "Hi",
      messageCount: 1,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("conversations").doc("conv_1").collection("messages").doc("msg_1").set({
      userId: ALICE_UID,
      role: "user",
      text: "Hello Aether!",
      createdAt: now,
    })
  );

  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("conversations").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("conversations").doc("conv_1").collection("messages").get());
});

test("Discount coupons enforce admin-only creation, single-code lookup, and atomic payment redemption", async () => {
  const now = new Date(Date.now() - 3000);
  const aliceDb = testEnv.authenticatedContext(ALICE_UID, { email: ALICE_EMAIL, email_verified: true }).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, { email: ADMIN_EMAIL, email_verified: true }).firestore();

  const couponDoc = {
    code: "SAVE20",
    discountPercent: 20,
    maxUses: 1,
    usedCount: 0,
    active: true,
    createdBy: ADMIN_EMAIL,
    createdAt: now,
    updatedAt: now,
  };

  // Non-admin cannot create or list coupons
  await assertFails(aliceDb.collection("coupons").doc("SAVE20").set(couponDoc));
  await assertFails(aliceDb.collection("coupons").get());

  // Verified admin creates coupon
  await assertSucceeds(adminDb.collection("coupons").doc("SAVE20").set(couponDoc));

  // Signed-in user can look up a single coupon code
  await assertSucceeds(aliceDb.collection("coupons").doc("SAVE20").get());

  // Payment with tampered discount amount (e.g., 1 INR instead of 400 INR for PRO 499 - 20% = 400) fails
  const badBatch = aliceDb.batch();
  badBatch.set(aliceDb.collection("paymentRequests").doc("pay_bad_disc"), {
    userId: ALICE_UID,
    userEmail: ALICE_EMAIL,
    userName: "Alice",
    requestedPlan: "PRO",
    amountInr: 1,
    originalAmountInr: 499,
    couponCode: "SAVE20",
    upiId: "anurag.k008@ptyes",
    utrNumber: "UTR999888777",
    status: "pending",
    createdAt: now,
    updatedAt: now,
  });
  badBatch.update(aliceDb.collection("coupons").doc("SAVE20"), {
    usedCount: 1,
    updatedAt: new Date(Date.now() - 1000),
  });
  await assertFails(badBatch.commit());

  // Payment with coupon but WITHOUT incrementing usedCount fails
  await assertFails(
    aliceDb.collection("paymentRequests").doc("pay_no_inc").set({
      userId: ALICE_UID,
      userEmail: ALICE_EMAIL,
      userName: "Alice",
      requestedPlan: "PRO",
      amountInr: 400, // 499 - floor(499*20/100) = 499 - 99 = 400
      originalAmountInr: 499,
      couponCode: "SAVE20",
      upiId: "anurag.k008@ptyes",
      utrNumber: "UTR999888776",
      status: "pending",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Valid atomic batch (exact discounted amount + usedCount increment 0 -> 1) succeeds
  const goodBatch = aliceDb.batch();
  goodBatch.set(aliceDb.collection("paymentRequests").doc("pay_disc_ok"), {
    userId: ALICE_UID,
    userEmail: ALICE_EMAIL,
    userName: "Alice",
    requestedPlan: "PRO",
    amountInr: 400,
    originalAmountInr: 499,
    couponCode: "SAVE20",
    upiId: "anurag.k008@ptyes",
    utrNumber: "UTR999888775",
    status: "pending",
    createdAt: now,
    updatedAt: now,
  });
  goodBatch.update(aliceDb.collection("coupons").doc("SAVE20"), {
    usedCount: 1,
    updatedAt: new Date(Date.now() - 1000),
  });
  await assertSucceeds(goodBatch.commit());

  // Reusing exhausted coupon (maxUses = 1, usedCount = 1) fails
  const overBatch = aliceDb.batch();
  overBatch.set(aliceDb.collection("paymentRequests").doc("pay_disc_over"), {
    userId: ALICE_UID,
    userEmail: ALICE_EMAIL,
    userName: "Alice",
    requestedPlan: "PRO",
    amountInr: 400,
    originalAmountInr: 499,
    couponCode: "SAVE20",
    upiId: "anurag.k008@ptyes",
    utrNumber: "UTR999888774",
    status: "pending",
    createdAt: now,
    updatedAt: now,
  });
  overBatch.update(aliceDb.collection("coupons").doc("SAVE20"), {
    usedCount: 2,
    updatedAt: new Date(Date.now() - 500),
  });
  await assertFails(overBatch.commit());
});

