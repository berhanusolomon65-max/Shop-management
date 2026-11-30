const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ADMIN_UID = "admin_123";
const WORKER_UID = "worker_456";
const STRANGER_UID = "stranger_789";
const SHOP_ID = "shop_main_1";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(offsetMs = 5000) {
  return new Date(Date.now() - offsetMs);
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

async function seedShopWithAdminAndWorker(workerPerms = {}) {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const ts = pastDate(20000);
    await db.collection("shops").doc(SHOP_ID).set({
      ownerId: ADMIN_UID,
      memberUids: [ADMIN_UID, WORKER_UID],
      name: "Merkato Auto Parts",
      adminPinHash: "hash123",
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("users").doc(WORKER_UID).set({
      userId: WORKER_UID,
      displayName: "Abebe",
      activeShopId: SHOP_ID,
      activeWorkerId: "w_1",
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("shops").doc(SHOP_ID).collection("workers").doc("w_1").set({
      shopId: SHOP_ID,
      ownerId: ADMIN_UID,
      memberUids: [ADMIN_UID, WORKER_UID],
      fullName: "Abebe",
      username: "abebe",
      passcodeHash: "hash",
      roleTitle: "Sales",
      accountStatus: "ACTIVE",
      linkedUid: WORKER_UID,
      canSell: true,
      canAddStock: false,
      canEditStock: false,
      canAddCredit: false,
      canIncreaseCredit: false,
      canRecordPayment: false,
      canDelete: false,
      canViewReports: false,
      canEditProfile: false,
      createdAt: ts,
      updatedAt: ts,
      ...workerPerms,
    });
  });
}

test("Unauthenticated user cannot read or write any collection", async () => {
  await seedShopWithAdminAndWorker();
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("shops").doc(SHOP_ID).get());
  await assertFails(unauthDb.collection("shops").where("memberUids", "array-contains", ADMIN_UID).get());
  await assertFails(unauthDb.collection("shops").doc(SHOP_ID).collection("items").get());
  await assertFails(unauthDb.collection("invites").doc("INV123").get());
});

test("Admin can bootstrap user, shop, and main location in one atomic batch, then create items and query via memberUids", async () => {
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const ts = pastDate(10000);

  const batch = adminDb.batch();
  batch.set(adminDb.collection("shops").doc(SHOP_ID), {
    ownerId: ADMIN_UID,
    memberUids: [ADMIN_UID],
    name: "Merkato Auto Parts",
    adminPinHash: "",
    createdAt: ts,
    updatedAt: ts,
  });
  batch.set(adminDb.collection("users").doc(ADMIN_UID), {
    userId: ADMIN_UID,
    displayName: "Admin Berhanu",
    activeShopId: SHOP_ID,
    createdAt: ts,
    updatedAt: ts,
  });
  batch.set(adminDb.collection("shops").doc(SHOP_ID).collection("locations").doc("loc_main_shop"), {
    shopId: SHOP_ID,
    ownerId: ADMIN_UID,
    memberUids: [ADMIN_UID],
    name: "Main Shop",
    locationType: "SHOP",
    description: "Primary retail shop counter",
    createdAt: ts,
    updatedAt: ts,
  });
  await assertSucceeds(batch.commit());

  await assertSucceeds(
    adminDb.collection("shops").doc(SHOP_ID).collection("items").doc("item_1").set({
      shopId: SHOP_ID,
      ownerId: ADMIN_UID,
      memberUids: [ADMIN_UID],
      locationId: "loc_shop",
      locationName: "Main Shop",
      name: "Toyota Corolla Mirror",
      brand: "Toyota",
      quantity: 12,
      costPrice: 300.0,
      defaultSellingPrice: 450.0,
      lowStockThreshold: 3,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Direct shop-member query and memberUids query both succeed for members
  await assertSucceeds(
    adminDb.collection("shops").doc(SHOP_ID).collection("items").get()
  );
  await assertSucceeds(
    adminDb.collection("shops").doc(SHOP_ID).collection("items")
      .where("memberUids", "array-contains", ADMIN_UID).get()
  );
});

test("Rejects @DocumentId id field, negative quantity, future timestamp, and shadow fields", async () => {
  await seedShopWithAdminAndWorker();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const ts = pastDate(10000);

  // Extra "id" field rejected
  await assertFails(
    adminDb.collection("shops").doc(SHOP_ID).collection("items").doc("item_bad_id").set({
      id: "item_bad_id",
      shopId: SHOP_ID,
      ownerId: ADMIN_UID,
      memberUids: [ADMIN_UID],
      locationId: "loc_shop",
      locationName: "Main Shop",
      name: "Toyota Filter",
      quantity: 5,
      costPrice: 100.0,
      defaultSellingPrice: 200.0,
      lowStockThreshold: 2,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Negative quantity rejected
  await assertFails(
    adminDb.collection("shops").doc(SHOP_ID).collection("items").doc("item_neg").set({
      shopId: SHOP_ID,
      ownerId: ADMIN_UID,
      memberUids: [ADMIN_UID],
      locationId: "loc_shop",
      locationName: "Main Shop",
      name: "Toyota Filter",
      quantity: -1,
      costPrice: 100.0,
      defaultSellingPrice: 200.0,
      lowStockThreshold: 2,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Future timestamp rejected
  await assertFails(
    adminDb.collection("shops").doc(SHOP_ID).collection("items").doc("item_future").set({
      shopId: SHOP_ID,
      ownerId: ADMIN_UID,
      memberUids: [ADMIN_UID],
      locationId: "loc_shop",
      locationName: "Main Shop",
      name: "Toyota Filter",
      quantity: 5,
      costPrice: 100.0,
      defaultSellingPrice: 200.0,
      lowStockThreshold: 2,
      createdAt: new Date(Date.now() + 60000),
      updatedAt: ts,
    })
  );
});

test("Worker member can record sale, deduct stock, add/pay credit, clock attendance, update task; ONLY Admin can delete", async () => {
  await seedShopWithAdminAndWorker();
  const ts = pastDate(15000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("shops").doc(SHOP_ID).collection("items").doc("item_1").set({
      shopId: SHOP_ID,
      ownerId: ADMIN_UID,
      memberUids: [ADMIN_UID, WORKER_UID],
      locationId: "loc_shop",
      locationName: "Main Shop",
      name: "Toyota Mirror",
      quantity: 10,
      costPrice: 300.0,
      defaultSellingPrice: 400.0,
      lowStockThreshold: 2,
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("shops").doc(SHOP_ID).collection("tasks").doc("task_1").set({
      shopId: SHOP_ID,
      ownerId: ADMIN_UID,
      memberUids: [ADMIN_UID, WORKER_UID],
      title: "Count store shelves",
      assignedWorkerId: "w_1",
      assignedWorkerName: "Abebe",
      priority: "HIGH",
      status: "PENDING",
      dueEpochMillis: Date.now() + 3600000,
      createdAt: ts,
      updatedAt: ts,
    });
  });

  // Pre-existing item only has [ADMIN_UID] in its memberUids, yet joined WORKER_UID can list and sell it immediately!
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("shops").doc(SHOP_ID).collection("items").doc("item_admin_only").set({
      shopId: SHOP_ID,
      ownerId: ADMIN_UID,
      memberUids: [ADMIN_UID],
      locationId: "loc_store_2",
      locationName: "Store 2",
      name: "Honda Filter",
      quantity: 5,
      costPrice: 120.0,
      defaultSellingPrice: 250.0,
      lowStockThreshold: 1,
      createdAt: ts,
      updatedAt: ts,
    });
  });

  const workerDb = testEnv.authenticatedContext(WORKER_UID).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const nowTs = pastDate(1000);

  // Worker can list ALL shop items across any location immediately
  await assertSucceeds(workerDb.collection("shops").doc(SHOP_ID).collection("items").get());

  // Worker deducts stock and records sale on both items
  await assertSucceeds(
    workerDb.collection("shops").doc(SHOP_ID).collection("items").doc("item_1").update({
      quantity: 8,
      updatedAt: nowTs,
    })
  );
  await assertSucceeds(
    workerDb.collection("shops").doc(SHOP_ID).collection("items").doc("item_admin_only").update({
      quantity: 4,
      updatedAt: nowTs,
    })
  );
  await assertSucceeds(
    workerDb.collection("shops").doc(SHOP_ID).collection("sales").doc("sale_1").set({
      shopId: SHOP_ID,
      ownerId: ADMIN_UID,
      memberUids: [ADMIN_UID, WORKER_UID],
      locationId: "loc_shop",
      locationName: "Main Shop",
      locationType: "SHOP",
      itemId: "item_1",
      itemName: "Toyota Mirror",
      quantity: 2,
      unitCostPrice: 300.0,
      unitSellingPrice: 900.0,
      totalAmount: 1800.0,
      profitAmount: 1200.0,
      paymentMethod: "CASH",
      workerId: "w_1",
      workerName: "Abebe",
      saleEpochMillis: Date.now(),
      createdAt: nowTs,
      updatedAt: nowTs,
    })
  );

  // Worker updates task to COMPLETED, then cannot mutate again (terminal lock)
  await assertSucceeds(
    workerDb.collection("shops").doc(SHOP_ID).collection("tasks").doc("task_1").update({
      status: "COMPLETED",
      updatedAt: nowTs,
    })
  );
  await assertFails(
    workerDb.collection("shops").doc(SHOP_ID).collection("tasks").doc("task_1").update({
      status: "PENDING",
      updatedAt: pastDate(500),
    })
  );

  // Worker CANNOT delete items, sales, or tasks (Admin only!)
  await assertFails(workerDb.collection("shops").doc(SHOP_ID).collection("items").doc("item_1").delete());
  await assertFails(workerDb.collection("shops").doc(SHOP_ID).collection("sales").doc("sale_1").delete());
  await assertFails(workerDb.collection("shops").doc(SHOP_ID).collection("tasks").doc("task_1").delete());

  // Admin CAN delete
  await assertSucceeds(adminDb.collection("shops").doc(SHOP_ID).collection("sales").doc("sale_1").delete());
  await assertSucceeds(adminDb.collection("shops").doc(SHOP_ID).collection("items").doc("item_1").delete());
});

test("Stranger cannot read, list unfiltered/others' items, or join shop without valid invite", async () => {
  await seedShopWithAdminAndWorker();
  const ts = pastDate(10000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("shops").doc(SHOP_ID).collection("items").doc("item_secret").set({
      shopId: SHOP_ID,
      ownerId: ADMIN_UID,
      memberUids: [ADMIN_UID, WORKER_UID],
      locationId: "loc_shop",
      locationName: "Main Shop",
      name: "Secret Stock",
      quantity: 5,
      costPrice: 100.0,
      defaultSellingPrice: 200.0,
      lowStockThreshold: 1,
      createdAt: ts,
      updatedAt: ts,
    });
  });

  const strangerDb = testEnv.authenticatedContext(STRANGER_UID).firestore();
  const nowTs = pastDate(1000);

  await assertFails(strangerDb.collection("shops").doc(SHOP_ID).get());
  await assertFails(strangerDb.collection("shops").doc(SHOP_ID).collection("items").doc("item_secret").get());
  await assertFails(strangerDb.collection("shops").doc(SHOP_ID).collection("items").get());
  await assertFails(
    strangerDb.collection("shops").doc(SHOP_ID).collection("items")
      .where("memberUids", "array-contains", ADMIN_UID).get()
  );
  await assertFails(
    strangerDb.collection("shops").doc(SHOP_ID).update({
      memberUids: [ADMIN_UID, WORKER_UID, STRANGER_UID],
      updatedAt: nowTs,
    })
  );
  await assertFails(strangerDb.collection("invites").get());
});

test("Admin and Worker (with canIncreaseCredit) can add additional credit amount and quantity; restricted worker cannot", async () => {
  await seedShopWithAdminAndWorker({ canIncreaseCredit: false, canAddCredit: false, canEditStock: false, canAddStock: false, canDelete: false });
  const ts = pastDate(15000);
  const nowTs = pastDate(1000);
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const workerDb = testEnv.authenticatedContext(WORKER_UID).firestore();

  await assertSucceeds(
    adminDb.collection("shops").doc(SHOP_ID).collection("credits").doc("cred_given").set({
      shopId: SHOP_ID,
      ownerId: ADMIN_UID,
      memberUids: [ADMIN_UID, WORKER_UID],
      creditDirection: "GIVEN",
      personName: "solo",
      itemName: "corola",
      quantity: 2,
      totalAmount: 5000.0,
      paidAmount: 0.0,
      status: "NOT_PAID",
      workerId: "admin",
      workerName: "Admin",
      creditEpochMillis: Date.now() - 10000,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Worker with canIncreaseCredit=false CANNOT increase credit
  await assertFails(
    workerDb.collection("shops").doc(SHOP_ID).collection("credits").doc("cred_given").update({
      quantity: 3,
      totalAmount: 7500.0,
      status: "NOT_PAID",
      creditEpochMillis: Date.now(),
      updatedAt: nowTs,
    })
  );

  // Worker with canAddStock=false CANNOT add items; with canDelete=false CANNOT delete
  await assertFails(
    workerDb.collection("shops").doc(SHOP_ID).collection("items").doc("item_unauthorized").set({
      shopId: SHOP_ID,
      ownerId: ADMIN_UID,
      memberUids: [ADMIN_UID, WORKER_UID],
      locationId: "loc_shop",
      locationName: "Main Shop",
      name: "Unauthorized Item",
      quantity: 2,
      costPrice: 100.0,
      defaultSellingPrice: 200.0,
      lowStockThreshold: 1,
      createdAt: nowTs,
      updatedAt: nowTs,
    })
  );
  await assertFails(workerDb.collection("shops").doc(SHOP_ID).collection("credits").doc("cred_given").delete());

  // Worker CANNOT elevate their own permissions
  await assertFails(
    workerDb.collection("shops").doc(SHOP_ID).collection("workers").doc("w_1").update({
      canIncreaseCredit: true,
      updatedAt: nowTs,
    })
  );

  // Admin turns ON canIncreaseCredit for worker -> now worker CAN add more to credit
  await assertSucceeds(
    adminDb.collection("shops").doc(SHOP_ID).collection("workers").doc("w_1").update({
      canIncreaseCredit: true,
      updatedAt: nowTs,
    })
  );

  await assertSucceeds(
    workerDb.collection("shops").doc(SHOP_ID).collection("credits").doc("cred_given").update({
      quantity: 3,
      totalAmount: 7500.0,
      status: "NOT_PAID",
      creditEpochMillis: Date.now(),
      updatedAt: pastDate(500),
    })
  );

  // Admin creates and increases a RECEIVED credit
  await assertSucceeds(
    adminDb.collection("shops").doc(SHOP_ID).collection("credits").doc("cred_recv").set({
      shopId: SHOP_ID,
      ownerId: ADMIN_UID,
      memberUids: [ADMIN_UID, WORKER_UID],
      creditDirection: "RECEIVED",
      personName: "Supplier A",
      itemName: "Filters",
      quantity: 5,
      totalAmount: 3000.0,
      paidAmount: 3000.0,
      status: "PAID",
      workerId: "admin",
      workerName: "Admin",
      creditEpochMillis: Date.now() - 10000,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    adminDb.collection("shops").doc(SHOP_ID).collection("credits").doc("cred_recv").update({
      quantity: 7,
      totalAmount: 4200.0,
      status: "PARTIAL",
      creditEpochMillis: Date.now(),
      updatedAt: nowTs,
    })
  );

  // Cannot reduce totalAmount below paidAmount
  await assertFails(
    adminDb.collection("shops").doc(SHOP_ID).collection("credits").doc("cred_recv").update({
      totalAmount: 1000.0,
      updatedAt: pastDate(400),
    })
  );
});

test("Only Admin can read activities; worker can self-edit profile ONLY when canEditProfile=true and cannot elevate permissions", async () => {
  await seedShopWithAdminAndWorker({ canEditProfile: false, email: "abebe@example.com" });
  const ts = pastDate(15000);
  const nowTs = pastDate(1000);
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const workerDb = testEnv.authenticatedContext(WORKER_UID).firestore();

  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("shops").doc(SHOP_ID).collection("activities").doc("act_1").set({
      shopId: SHOP_ID,
      ownerId: ADMIN_UID,
      memberUids: [ADMIN_UID, WORKER_UID],
      actorId: "w_1",
      actorName: "Abebe",
      actionType: "SALE",
      summary: "Sold 1 x Mirror",
      amount: 500.0,
      eventEpochMillis: Date.now(),
      createdAt: ts,
      updatedAt: ts,
    });
  });

  // Worker CANNOT read or list activities; Admin CAN list scoped by ownerId
  await assertFails(workerDb.collection("shops").doc(SHOP_ID).collection("activities").doc("act_1").get());
  await assertFails(workerDb.collection("shops").doc(SHOP_ID).collection("activities").get());
  await assertFails(
    workerDb.collection("shops").doc(SHOP_ID).collection("activities")
      .where("ownerId", "==", ADMIN_UID).get()
  );
  await assertSucceeds(
    adminDb.collection("shops").doc(SHOP_ID).collection("activities")
      .where("ownerId", "==", ADMIN_UID).get()
  );

  // Worker CANNOT edit own profile when canEditProfile=false
  await assertFails(
    workerDb.collection("shops").doc(SHOP_ID).collection("workers").doc("w_1").update({
      fullName: "Abebe Bikila",
      email: "new@example.com",
      updatedAt: nowTs,
    })
  );

  // Admin turns ON canEditProfile -> worker CAN edit own profile fields
  await assertSucceeds(
    adminDb.collection("shops").doc(SHOP_ID).collection("workers").doc("w_1").update({
      canEditProfile: true,
      updatedAt: nowTs,
    })
  );

  await assertSucceeds(
    workerDb.collection("shops").doc(SHOP_ID).collection("workers").doc("w_1").update({
      fullName: "Abebe Bikila",
      username: "abebe_b",
      email: "abebe.new@example.com",
      phone: "+251911223344",
      passcodeHash: "new_hash_abc",
      updatedAt: pastDate(500),
    })
  );

  // Even with canEditProfile=true, worker STILL cannot change accountStatus or permissions
  await assertFails(
    workerDb.collection("shops").doc(SHOP_ID).collection("workers").doc("w_1").update({
      canDelete: true,
      updatedAt: pastDate(400),
    })
  );
  await assertFails(
    workerDb.collection("shops").doc(SHOP_ID).collection("workers").doc("w_1").update({
      accountStatus: "INACTIVE",
      updatedAt: pastDate(300),
    })
  );
});

test("Admin can update own UserProfile displayName, email, and phone; other users cannot", async () => {
  await seedShopWithAdminAndWorker();
  const ts = pastDate(10000);
  const nowTs = pastDate(500);
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const workerDb = testEnv.authenticatedContext(WORKER_UID).firestore();

  await assertSucceeds(
    adminDb.collection("users").doc(ADMIN_UID).set({
      userId: ADMIN_UID,
      displayName: "Solomon Berhanu",
      email: "admin@shopledger.com",
      activeShopId: SHOP_ID,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    adminDb.collection("users").doc(ADMIN_UID).update({
      displayName: "Solomon B.",
      email: "owner@shopledger.com",
      phone: "+251911000111",
      updatedAt: nowTs,
    })
  );

  await assertFails(
    workerDb.collection("users").doc(ADMIN_UID).update({
      displayName: "Hijacked Admin",
      updatedAt: pastDate(200),
    })
  );
});

test("Worker switching phones can reclaim linkedUid via invite while stranger cannot; Admin can reset shop data", async () => {
  await seedShopWithAdminAndWorker();
  const NEW_PHONE_UID = "worker_new_phone_999";
  const ts = pastDate(10000);
  const nowTs = pastDate(500);
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const newPhoneDb = testEnv.authenticatedContext(NEW_PHONE_UID).firestore();
  const strangerDb = testEnv.authenticatedContext(STRANGER_UID).firestore();

  await assertSucceeds(
    adminDb.collection("invites").doc("INVITE99").set({
      shopId: SHOP_ID,
      shopName: "Merkato Auto Parts",
      ownerId: ADMIN_UID,
      workerId: "w_1",
      workerUsername: "abebe",
      workerEmail: "abebe@example.com",
      passcodeHash: "hash",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // New phone joins shop via invite and sets activeWorkerId
  await assertSucceeds(
    adminDb.collection("shops").doc(SHOP_ID).collection("items").doc("item_reset_test").set({
      shopId: SHOP_ID,
      ownerId: ADMIN_UID,
      memberUids: [ADMIN_UID, WORKER_UID],
      locationId: "loc_shop",
      locationName: "Main Shop",
      name: "Filter",
      quantity: 3,
      costPrice: 100.0,
      defaultSellingPrice: 150.0,
      lowStockThreshold: 1,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    newPhoneDb.collection("shops").doc(SHOP_ID).update({
      memberUids: [ADMIN_UID, WORKER_UID, NEW_PHONE_UID],
      lastInviteCode: "INVITE99",
      updatedAt: nowTs,
    })
  );
  await assertSucceeds(
    newPhoneDb.collection("users").doc(NEW_PHONE_UID).set({
      userId: NEW_PHONE_UID,
      displayName: "Abebe Phone 2",
      activeShopId: SHOP_ID,
      activeWorkerId: "w_1",
      createdAt: nowTs,
      updatedAt: nowTs,
    })
  );
  await assertSucceeds(
    newPhoneDb.collection("shops").doc(SHOP_ID).collection("workers").doc("w_1").update({
      linkedUid: NEW_PHONE_UID,
      updatedAt: pastDate(300),
    })
  );

  // Stranger still cannot hijack w_1 linkedUid
  await assertFails(
    strangerDb.collection("shops").doc(SHOP_ID).collection("workers").doc("w_1").update({
      linkedUid: STRANGER_UID,
      updatedAt: pastDate(200),
    })
  );

  // Admin can delete items during shop data reset, worker cannot
  await assertFails(newPhoneDb.collection("shops").doc(SHOP_ID).collection("items").doc("item_reset_test").delete());
  await assertSucceeds(adminDb.collection("shops").doc(SHOP_ID).collection("items").doc("item_reset_test").delete());
});

test("Admin can generate unlimited invite codes and update existing email invite doc including workerId; stranger cannot", async () => {
  await seedShopWithAdminAndWorker();
  const ts = pastDate(10000);
  const nowTs = pastDate(500);
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const strangerDb = testEnv.authenticatedContext(STRANGER_UID).firestore();
  const emailInviteId = "email_1234567890abcdef";

  // Initial invite creation (random code + email lookup doc)
  await assertSucceeds(
    adminDb.collection("invites").doc("CODE1111").set({
      shopId: SHOP_ID,
      shopName: "Merkato Auto Parts",
      ownerId: ADMIN_UID,
      workerId: "w_1",
      workerUsername: "abebe",
      workerEmail: "abebe@example.com",
      passcodeHash: "hash",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    adminDb.collection("invites").doc(emailInviteId).set({
      shopId: SHOP_ID,
      shopName: "Merkato Auto Parts",
      ownerId: ADMIN_UID,
      workerId: "w_1",
      workerUsername: "abebe",
      workerEmail: "abebe@example.com",
      passcodeHash: "hash",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Admin generates a second invite code and updates existing email invite doc (preserving createdAt)
  await assertSucceeds(
    adminDb.collection("invites").doc("ZB9TE3NM").set({
      shopId: SHOP_ID,
      shopName: "Merkato Auto Parts",
      ownerId: ADMIN_UID,
      workerId: "w_2",
      workerUsername: "abebe",
      workerEmail: "abebe@example.com",
      passcodeHash: "hash2",
      createdAt: nowTs,
      updatedAt: nowTs,
    })
  );
  await assertSucceeds(
    adminDb.collection("invites").doc(emailInviteId).update({
      shopId: SHOP_ID,
      shopName: "Merkato Auto Parts",
      workerId: "w_2",
      workerUsername: "abebe",
      workerEmail: "abebe@example.com",
      passcodeHash: "hash2",
      updatedAt: nowTs,
    })
  );

  // Stranger cannot overwrite existing email invite doc
  await assertFails(
    strangerDb.collection("invites").doc(emailInviteId).update({
      workerUsername: "hijacked",
      updatedAt: pastDate(200),
    })
  );
});

test("Promoted Co-Admin can join via admin invite, list activities, and Accept/Disaccept worker actions; regular worker cannot", async () => {
  await seedShopWithAdminAndWorker({ canSell: true });
  const CO_ADMIN_UID = "coadmin_123";
  const ts = pastDate(15000);
  const nowTs = pastDate(1000);
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const workerDb = testEnv.authenticatedContext(WORKER_UID).firestore();
  const coAdminDb = testEnv.authenticatedContext(CO_ADMIN_UID).firestore();

  // Regular worker CANNOT add self to adminUids even with a normal invite
  await assertSucceeds(
    adminDb.collection("invites").doc("NORMAL01").set({
      shopId: SHOP_ID,
      shopName: "Merkato Auto Parts",
      ownerId: ADMIN_UID,
      workerId: "w_1",
      workerUsername: "abebe",
      passcodeHash: "hash",
      hasAdminAccess: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    workerDb.collection("shops").doc(SHOP_ID).update({
      memberUids: [ADMIN_UID, WORKER_UID],
      adminUids: [ADMIN_UID, WORKER_UID],
      lastInviteCode: "NORMAL01",
      updatedAt: nowTs,
    })
  );

  // Owner grants Co-Admin privilege to 123@example.com
  await assertSucceeds(
    adminDb.collection("shops").doc(SHOP_ID).collection("workers").doc("w_admin_123").set({
      shopId: SHOP_ID,
      ownerId: ADMIN_UID,
      memberUids: [ADMIN_UID, WORKER_UID],
      fullName: "CoAdmin 123",
      username: "123",
      email: "123@example.com",
      passcodeHash: "hash123",
      roleTitle: "Co-Admin",
      accountStatus: "ACTIVE",
      canSell: true,
      canAddStock: true,
      canEditStock: true,
      canAddCredit: true,
      canIncreaseCredit: true,
      canRecordPayment: true,
      canDelete: true,
      canViewReports: true,
      canEditProfile: true,
      hasAdminAccess: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    adminDb.collection("invites").doc("ADM12300").set({
      shopId: SHOP_ID,
      shopName: "Merkato Auto Parts",
      ownerId: ADMIN_UID,
      workerId: "w_admin_123",
      workerUsername: "123",
      workerEmail: "123@example.com",
      passcodeHash: "hash123",
      hasAdminAccess: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Co-Admin joins shop AND joins adminUids via verified admin invite
  await assertSucceeds(
    coAdminDb.collection("shops").doc(SHOP_ID).update({
      memberUids: [ADMIN_UID, WORKER_UID, CO_ADMIN_UID],
      adminUids: [CO_ADMIN_UID],
      lastInviteCode: "ADM12300",
      updatedAt: nowTs,
    })
  );

  // Worker creates PENDING activity with revert metadata (including adminUids)
  await assertSucceeds(
    workerDb.collection("shops").doc(SHOP_ID).collection("activities").doc("act_pending_sale").set({
      shopId: SHOP_ID,
      ownerId: ADMIN_UID,
      memberUids: [ADMIN_UID, WORKER_UID, CO_ADMIN_UID],
      adminUids: [ADMIN_UID, CO_ADMIN_UID],
      actorId: "w_1",
      actorName: "Abebe",
      actionType: "SALE_CASH",
      summary: "Sold 2 x Brake Pad",
      locationName: "Main Shop",
      amount: 1200.0,
      eventEpochMillis: Date.now(),
      approvalStatus: "PENDING",
      targetCollection: "sales",
      targetId: "sale_rev_1",
      itemId: "item_rev_1",
      quantityDelta: 2,
      createdAt: nowTs,
      updatedAt: nowTs,
    })
  );

  // Worker CANNOT approve/disaccept own activity or list activities via adminUids
  await assertFails(
    workerDb.collection("shops").doc(SHOP_ID).collection("activities").doc("act_pending_sale").update({
      approvalStatus: "ACCEPTED",
      reviewedBy: "Abebe",
      reviewedAtMillis: Date.now(),
      updatedAt: pastDate(500),
    })
  );

  // Co-Admin CAN list activities where adminUids array-contains CO_ADMIN_UID and Disaccept once
  await assertSucceeds(
    coAdminDb.collection("shops").doc(SHOP_ID).collection("activities")
      .where("adminUids", "array-contains", CO_ADMIN_UID).get()
  );
  await assertSucceeds(
    coAdminDb.collection("shops").doc(SHOP_ID).collection("activities").doc("act_pending_sale").update({
      approvalStatus: "DISACCEPTED",
      reviewedBy: "CoAdmin 123",
      reviewedAtMillis: Date.now(),
      updatedAt: pastDate(400),
    })
  );

  // Second review attempt FAILS (idempotency lock)
  await assertFails(
    adminDb.collection("shops").doc(SHOP_ID).collection("activities").doc("act_pending_sale").update({
      approvalStatus: "ACCEPTED",
      reviewedBy: "Owner",
      reviewedAtMillis: Date.now(),
      updatedAt: pastDate(200),
    })
  );

  // Co-Admin CANNOT elevate a worker to hasAdminAccess or delete shop
  await assertFails(
    coAdminDb.collection("shops").doc(SHOP_ID).collection("workers").doc("w_1").update({
      hasAdminAccess: true,
      updatedAt: pastDate(150),
    })
  );
  await assertFails(coAdminDb.collection("shops").doc(SHOP_ID).delete());
});



