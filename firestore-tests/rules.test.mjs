import { initializeTestEnvironment, assertSucceeds, assertFails } from "@firebase/rules-unit-testing";
import { doc, setDoc, getDoc, updateDoc, deleteDoc, serverTimestamp, Timestamp, writeBatch, increment } from "firebase/firestore";
import fs from "node:fs";

const env = await initializeTestEnvironment({
  projectId: "demo-tiffinbox",
  firestore: { host: "127.0.0.1", port: 8899, rules: fs.readFileSync(new URL("../firestore.rules", import.meta.url), "utf8") },
});

const CUST = "cust1", CHEF_UID = "chefuid1", CHEF = "chef1", ADMIN = "admin1";

await env.withSecurityRulesDisabled(async (ctx) => {
  const db = ctx.firestore();
  await setDoc(doc(db, "admins", ADMIN), { role: "admin", email: "a@b.c" });
  await setDoc(doc(db, "chefs", CHEF), { userId: CHEF_UID, kitchenName: "K", isVerified: true, maxDeliveryFee: 0 });
  await setDoc(doc(db, "users", CUST), { role: "customer", name: "C" });
});

const cust = env.authenticatedContext(CUST).firestore();
const chef = env.authenticatedContext(CHEF_UID).firestore();
const admin = env.authenticatedContext(ADMIN).firestore();
const anon = env.unauthenticatedContext().firestore();
const other = env.authenticatedContext("someOtherChefUid").firestore();

// Exactly the shape FirestoreOrderRepository.placeOrder writes.
const order = (over = {}) => ({
  customerId: CUST, chefId: CHEF,
  items: [{ mealId: "m1", mealName: "Biryani", quantity: 2, unitPrice: 150 }],
  subtotal: 300, deliveryFee: 35, platformFee: 10,
  couponCode: "", discount: 0, pointsRedeemed: 0, rankDiscount: 0,
  estimatedDeliveryMinutes: 35, totalPrice: 345,
  deliveryAddress: "Ashulia", customerName: "C", customerPhone: "017",
  deliveryLatitude: 23.8, deliveryLongitude: 90.4,
  paymentMethod: "cod", paymentTransactionId: "", paymentScreenshotBase64: "",
  deliveryHandledBy: "self", deliveryPartnerId: "", status: "Placed",
  placedAt: Date.now(), mealIds: ["m1"], mealQuantities: { m1: 2 },
  platesReserved: true, platesRestored: false, isPreOrder: false, scheduledFor: 0,
  ...over,
});

let pass = 0, fail = 0;
async function t(name, fn) {
  try { await fn(); console.log("  PASS  " + name); pass++; }
  catch (e) { console.log("  FAIL  " + name + "\n        " + String(e).split("\n")[0]); fail++; }
}
const place = (id, over) => setDoc(doc(cust, "orders", id), order(over));

console.log("\n--- orders: a real order must still go through ---");
await t("plain COD order", () => assertSucceeds(place("o1")));
await t("free delivery (chef charges nothing)", () => assertSucceeds(place("o2", { deliveryFee: 0, totalPrice: 310 })));
await t("top-rank order: points + rank discount + coupon", () =>
  assertSucceeds(place("o3", { discount: 50, pointsRedeemed: 60, rankDiscount: 60, couponCode: "EID50", deliveryFee: 0, totalPrice: 146 })));
await t("everything free (total 0)", () => assertSucceeds(place("o4", { discount: 310, totalPrice: 0 })));
await t("pre-order, no money fields beyond the required ones", () =>
  assertSucceeds(place("o5", { isPreOrder: true, platesReserved: false, scheduledFor: Date.now() + 86400000 })));
await t("surcharged TiffinBox order, 1200 fee", () =>
  assertSucceeds(place("o6", { deliveryHandledBy: "tiffinbox", deliveryFee: 1200, totalPrice: 1510 })));
await t("admin restores an order from the Recycle Bin", () =>
  assertSucceeds(setDoc(doc(admin, "orders", "o7"), order({ status: "Delivered", totalPrice: 345 }))));

console.log("\n--- orders: tampering must be blocked ---");
await t("negative total", () => assertFails(place("x1", { totalPrice: -500 })));
await t("negative delivery fee", () => assertFails(place("x2", { deliveryFee: -100 })));
await t("negative platform fee", () => assertFails(place("x3", { platformFee: -10 })));
await t("negative coupon discount", () => assertFails(place("x4", { discount: -999 })));
await t("negative points redeemed", () => assertFails(place("x5", { pointsRedeemed: -50 })));
await t("rank discount above the 60 cap", () => assertFails(place("x6", { rankDiscount: 5000 })));
await t("absurd delivery fee (9999)", () => assertFails(place("x7", { deliveryFee: 9999 })));
await t("absurd platform fee (900)", () => assertFails(place("x8", { platformFee: 900 })));
await t("fee as a string instead of a number", () => assertFails(place("x9", { deliveryFee: "0" })));
await t("someone else's customerId", () => assertFails(place("x10", { customerId: "someoneelse" })));
await t("self-assigned Delivered status", () => assertFails(place("x11", { status: "Delivered" })));

console.log("\n--- the highest fee the app can now produce (MAX_FEE 1000, doubled by a surcharge) ---");
await t("fee 2000 (ceiling + a x2 surcharge)", () => assertSucceeds(place("y1", { deliveryFee: 2000, totalPrice: 2310 })));
await t("fee 5500 from the old unbounded config", () => assertFails(place("y2", { deliveryFee: 5500, totalPrice: 5810 })));

console.log("\n--- delivery_surcharges ---");
await t("app reads surcharges while signed out", () => assertSucceeds(getDoc(doc(anon, "delivery_surcharges", "s1"))));
await t("admin creates a surcharge", () => assertSucceeds(setDoc(doc(admin, "delivery_surcharges", "s1"), { areaName: "Ashulia", latitude: 23.8, longitude: 90.4, radiusKm: 3, type: "flat", amount: 20, isActive: true, validFrom: 0, validUntil: 0 })));
await t("chef cannot create a surcharge", () => assertFails(setDoc(doc(chef, "delivery_surcharges", "s2"), { areaName: "hack", amount: 500 })));
await t("customer cannot create a surcharge", () => assertFails(setDoc(doc(cust, "delivery_surcharges", "s3"), { areaName: "hack", amount: 500 })));

console.log("\n--- maxDeliveryFee is the admin's to set ---");
await t("chef cannot raise their own cap", () => assertFails(updateDoc(doc(chef, "chefs", CHEF), { maxDeliveryFee: 999 })));
await t("chef can still set their own rates", () => assertSucceeds(updateDoc(doc(chef, "chefs", CHEF), { selfDeliveryBaseFee: 30, selfDeliveryPerKmFee: 8, selfDeliveryIncludedKm: 2 })));
await t("admin sets the cap", () => assertSucceeds(updateDoc(doc(admin, "chefs", CHEF), { maxDeliveryFee: 60 })));


console.log("\n--- AI agent (MCP) pairing codes and connections ---");
const pair = (db, code, over = {}) => setDoc(doc(db, "mcp_pairing", code), { uid: CUST, createdAt: serverTimestamp(), ...over });
await t("customer creates a pairing code for themselves", () => assertSucceeds(pair(cust, "K7P2M9QX")));
await t("nobody can read a code back, not even its owner", () => assertFails(getDoc(doc(cust, "mcp_pairing", "K7P2M9QX"))));
await t("someone else cannot read a code", () => assertFails(getDoc(doc(chef, "mcp_pairing", "K7P2M9QX"))));
await t("a code for another user's account", () => assertFails(pair(chef, "A2B3C4D5")));
await t("a code that doesn't look like one (lowercase, 0/O/1/I/L)", () => assertFails(pair(cust, "k0o1il23")));
await t("a code with a forged createdAt", () => assertFails(pair(cust, "B2C3D4E5", { createdAt: Timestamp.fromMillis(Date.now() + 3600000) })));
await t("a code with extra fields", () => assertFails(pair(cust, "C2D3E4F5", { trusted: true })));
await t("signed out: no codes", () => assertFails(pair(anon, "D2E3F4G5")));
await t("owner cancels their own code", () => assertSucceeds(deleteDoc(doc(cust, "mcp_pairing", "K7P2M9QX"))));
await t("someone else cannot cancel it", async () => {
  await pair(cust, "E2F3G4H5");
  await assertFails(deleteDoc(doc(chef, "mcp_pairing", "E2F3G4H5")));
});

await env.withSecurityRulesDisabled(async (ctx) => {
  await setDoc(doc(ctx.firestore(), "users", CUST, "agent_connections", "conn1"), { clientName: "Claude", createdAt: 1 });
});
const conn = (db) => doc(db, "users", CUST, "agent_connections", "conn1");
await t("owner sees their connected agents", () => assertSucceeds(getDoc(conn(cust))));
await t("other users cannot see them", () => assertFails(getDoc(conn(chef))));
await t("a client cannot fake a connection", () => assertFails(setDoc(doc(cust, "users", CUST, "agent_connections", "fake"), { clientName: "x" })));
await t("a client cannot edit a connection", () => assertFails(updateDoc(conn(cust), { clientName: "renamed" })));
await t("admin can view a user's agents", () => assertSucceeds(getDoc(conn(admin))));
await t("owner disconnects an agent", () => assertSucceeds(deleteDoc(conn(cust))));

await t("customer cannot unblock themselves", () => assertFails(setDoc(doc(cust, "mcp_blocks", CUST), { blocked: false })));
await t("admin blocks a customer's AI agent access", () => assertSucceeds(setDoc(doc(admin, "mcp_blocks", CUST), { blocked: true })));
await t("customer can see they are blocked", () => assertSucceeds(getDoc(doc(cust, "mcp_blocks", CUST))));
await t("customer cannot remove the block", () => assertFails(deleteDoc(doc(cust, "mcp_blocks", CUST))));
await t("app_config MCP switch is admin-only", () => assertFails(setDoc(doc(cust, "app_config", "settings"), { mcpEnabled: true }, { merge: true })));


console.log("\n--- AI agent orders: confirm, pay in advance, admin verifies ---");
const now = Date.now();
const agentOrder = (over = {}) => ({
  ...order({ status: "AwaitingConfirmation", paymentMethod: "", source: "agent", confirmBy: now + 15 * 60000, payBy: 0 }),
  mealQuantities: { m1: 2 }, platesReserved: true, platesRestored: false,
  ...over,
});
await env.withSecurityRulesDisabled(async (ctx) => {
  const db = ctx.firestore();
  await setDoc(doc(db, "meals", "m1"), { name: "Biryani", chefId: CHEF, price: 150, availableQuantity: 8 });
  await setDoc(doc(db, "orders", "a1"), agentOrder());
  await setDoc(doc(db, "orders", "a2"), agentOrder({ confirmBy: now - 10 * 60000 }));
  await setDoc(doc(db, "orders", "a3"), agentOrder({ status: "AwaitingPayment", payBy: now + 3600000 }));
  await setDoc(doc(db, "orders", "a4"), agentOrder({ status: "AwaitingPayment", payBy: now + 3600000 }));
  await setDoc(doc(db, "orders", "a5"), agentOrder({ status: "PaymentSubmitted", paymentMethod: "BKASH", paymentTransactionId: "ABC1234567" }));
  await setDoc(doc(db, "orders", "a6"), agentOrder({ status: "Placed", placedAt: now - 60000 }));
  await setDoc(doc(db, "orders", "g1"), agentOrder({ status: "AwaitingPayment", payBy: now - 10 * 60000 }));
  await setDoc(doc(db, "orders", "g2"), agentOrder({ status: "AwaitingPayment", payBy: now - 31 * 60000 }));
  await setDoc(doc(db, "orders", "g3"), agentOrder({ status: "AwaitingPayment", payBy: now - 10 * 60000 }));
  await setDoc(doc(db, "orders", "L1"), agentOrder({ status: "AwaitingPayment", payBy: now + 3600000 }));
  await setDoc(doc(db, "orders", "x1"), agentOrder({ status: "AwaitingPayment", payBy: now + 3600000 }));
  // Paid (admin-verified) agent orders waiting for the chef.
  const paid = (over) => agentOrder({ status: "Placed", placedAt: now - 60000, paymentMethod: "BKASH", paymentVerifiedAt: now - 60000, ...over });
  await setDoc(doc(db, "orders", "p1"), paid());
  await setDoc(doc(db, "orders", "c1"), paid({ paymentVerifiedBy: "auto" }));
  await setDoc(doc(db, "orders", "c2"), paid({ paymentVerifiedBy: "auto" }));
  await setDoc(doc(db, "orders", "c3"), paid({ paymentVerifiedBy: "auto" }));
  await setDoc(doc(db, "orders", "p2"), paid({ refundStatus: "due", refundAmount: 15, refundReason: "overpaid" }));
  await setDoc(doc(db, "orders", "p3"), paid({ placedAt: now - 13 * 3600000, paymentVerifiedAt: now - 13 * 3600000 }));
  await setDoc(doc(db, "orders", "n2"), order({ placedAt: now - 13 * 3600000 }));
});
const confirm = (db, id, over = {}) =>
  updateDoc(doc(db, "orders", id), { status: "AwaitingPayment", confirmedAt: Date.now(), payBy: Date.now() + 3600000, ...over });
await t("customer confirms their agent's order in time", () => assertSucceeds(confirm(cust, "a1")));
await t("…but not after the 15-minute window", () => assertFails(confirm(cust, "a2")));
await t("…and can't give themselves days to pay", () => assertFails(confirm(cust, "a2", { payBy: Date.now() + 86400000 })));
await t("someone else can't confirm it", () => assertFails(confirm(chef, "a1")));
await t("the chef can't accept an unpaid agent order", () => assertFails(updateDoc(doc(chef, "orders", "a3"), { status: "Accepted" })));
await t("the customer can't skip payment and mark it Placed", () =>
  assertFails(updateDoc(doc(cust, "orders", "a3"), { status: "Placed" })));

// The app's submit: TrxID + method + last 4 digits of the sender's number, claimed in payment_txn_ids in one batch.
// last4 / claimLast4 = null leaves that field out.
// Paying places the order at once (no admin approval); legacy = the old
// PaymentSubmitted write from app versions before that change. [extra]
// overrides fields of the order update.
const pay = (db, id, method, txn, claimTxn = true, claimFor = id, last4 = "5678", claimLast4 = last4, legacy = false, extra = {}) => {
  const b = writeBatch(db);
  if (claimTxn) {
    const claim = { orderId: claimFor, customerId: CUST, method, createdAt: Date.now() };
    if (claimLast4 !== null) claim.senderLast4 = claimLast4;
    b.set(doc(db, "payment_txn_ids", `${method}_${txn}`), claim);
  }
  const at = Date.now();
  const upd = legacy
    ? { status: "PaymentSubmitted", paymentMethod: method, paymentTransactionId: txn, paymentSubmittedAt: at, paymentSubmittedVia: "app" }
    : { status: "Placed", placedAt: at, paymentVerifiedAt: at, paymentVerifiedBy: "auto", paymentMethod: method, paymentTransactionId: txn, paymentSubmittedAt: at, paymentSubmittedVia: "app" };
  if (last4 !== null) upd.paymentSenderLast4 = last4;
  Object.assign(upd, extra);
  b.update(doc(db, "orders", id), upd);
  return b.commit();
};
await t("customer submits a bKash TrxID from the app and the order is Placed", () => assertSucceeds(pay(cust, "a3", "BKASH", "TRX1234567")));
await t("…the chef can then accept it straight away (no admin step)", () => assertSucceeds(updateDoc(doc(chef, "orders", "a3"), { status: "Accepted" })));
await t("an older app's PaymentSubmitted write is still accepted", () =>
  assertSucceeds(pay(cust, "L1", "BKASH", "TRXLEGACY1", true, "L1", "5678", "5678", true)));
await t("paying can't claim an admin verified it", () =>
  assertFails(pay(cust, "x1", "BKASH", "TRXFAKEADM", true, "x1", "5678", "5678", false, { paymentVerifiedBy: "admin@x" })));
await t("paying can't backdate placedAt", () =>
  assertFails(pay(cust, "x1", "BKASH", "TRXBACKDT1", true, "x1", "5678", "5678", false, { placedAt: Date.now() - 86400000, paymentVerifiedAt: Date.now() - 86400000 })));
await t("paying can't write other fields (e.g. totalPrice)", () =>
  assertFails(pay(cust, "x1", "BKASH", "TRXTOTAL01", true, "x1", "5678", "5678", false, { totalPrice: 1 })));
await t("the same TrxID can't pay for a second order", () => assertFails(pay(cust, "a4", "BKASH", "TRX1234567")));
await t("a TrxID without claiming it in payment_txn_ids", () => assertFails(pay(cust, "a4", "NAGAD", "NGD7654321", false)));
await t("a malformed TrxID", () => assertFails(pay(cust, "a4", "NAGAD", "bad-id")));
await t("an unknown payment method", () => assertFails(pay(cust, "a4", "CASH_ON_DELIVERY", "TRX9999999")));
await t("a payment without the sender's last 4 digits", () => assertFails(pay(cust, "a4", "NAGAD", "NGD1111111", true, "a4", null, null)));
await t("sender digits that aren't exactly 4 digits", () => assertFails(pay(cust, "a4", "NAGAD", "NGD2222222", true, "a4", "56a8")));
await t("sender digits only on the order, not on the TrxID claim", () => assertFails(pay(cust, "a4", "NAGAD", "NGD3333333", true, "a4", "5678", null)));
await t("different sender digits on the claim and the order", () => assertFails(pay(cust, "a4", "NAGAD", "NGD4444444", true, "a4", "5678", "1234")));
await t("a TrxID claim with extra fields", async () => {
  const b = writeBatch(cust);
  b.set(doc(cust, "payment_txn_ids", "NAGAD_NGD5555555"), { orderId: "a4", customerId: CUST, method: "NAGAD", senderLast4: "5678", createdAt: Date.now(), verified: true });
  b.update(doc(cust, "orders", "a4"), { status: "PaymentSubmitted", paymentMethod: "NAGAD", paymentTransactionId: "NGD5555555", paymentSenderLast4: "5678", paymentSubmittedAt: Date.now(), paymentSubmittedVia: "app" });
  await assertFails(b.commit());
});
await t("…the TrxID claim stores the sender digits", async () => {
  let claim;
  await env.withSecurityRulesDisabled(async (ctx) => { claim = (await getDoc(doc(ctx.firestore(), "payment_txn_ids", "BKASH_TRX1234567"))).data(); });
  if (claim?.senderLast4 !== "5678") throw new Error(JSON.stringify(claim));
});
await t("paying 10 minutes after payBy is still accepted (30-min grace)", () => assertSucceeds(pay(cust, "g1", "BKASH", "TRXGRACE01")));
await t("…but not 31 minutes after payBy", () => assertFails(pay(cust, "g2", "BKASH", "TRXLATE001")));
await t("the customer may still cancel during the grace period", () =>
  assertSucceeds(updateDoc(doc(cust, "orders", "g3"), { status: "Cancelled", cancelReason: "customer", cancelledAt: Date.now() })));
await t("customer can't read another person's TrxID claims", () =>
  assertFails(getDoc(doc(chef, "payment_txn_ids", "BKASH_TRX1234567"))));

// The chef checks the agent order's payment in their own bKash/Nagad app.
await t("chef accepts a paid agent order, stamping that they found the money", () =>
  assertSucceeds(updateDoc(doc(chef, "orders", "c1"), { status: "Accepted", paymentConfirmedByChefAt: Date.now() })));
await t("…the stamp can't be backdated", () =>
  assertFails(updateDoc(doc(chef, "orders", "c3"), { status: "Accepted", paymentConfirmedByChefAt: Date.now() - 86400000 })));
await t("…and 'payment not received' isn't possible once accepted", () =>
  assertFails(updateDoc(doc(chef, "orders", "c1"), { status: "Cancelled", cancelReason: "payment_not_received", cancelledAt: Date.now() })));
await t("chef cancels as 'payment not received' with a note and no refund", () =>
  assertSucceeds(updateDoc(doc(chef, "orders", "c2"), { status: "Cancelled", cancelReason: "payment_not_received", cancelledAt: Date.now(), chefCancelNote: "This TrxID isn't in my bKash" })));
await t("the customer can't cancel their paid order as 'payment not received'", () =>
  assertFails(updateDoc(doc(cust, "orders", "c3"), { status: "Cancelled", cancelReason: "payment_not_received", cancelledAt: Date.now() })));
await t("another chef can't do it either", () =>
  assertFails(updateDoc(doc(other, "orders", "c3"), { status: "Cancelled", cancelReason: "payment_not_received", cancelledAt: Date.now() })));
await t("an over-long note is refused", () =>
  assertFails(updateDoc(doc(chef, "orders", "c3"), { status: "Cancelled", cancelReason: "payment_not_received", cancelledAt: Date.now(), chefCancelNote: "x".repeat(301) })));

await t("customer cancels an unpaid agent order and plates go back", () => {
  const b = writeBatch(cust);
  b.update(doc(cust, "meals", "m1"), { availableQuantity: increment(2), lastRestoreOrderId: "a4" });
  b.update(doc(cust, "orders", "a4"), { status: "Cancelled", cancelReason: "customer", cancelledAt: Date.now(), platesRestored: true });
  return assertSucceeds(b.commit());
});
await t("a paid order can't be cancelled by the customer", () =>
  assertFails(updateDoc(doc(cust, "orders", "a5"), { status: "Cancelled", cancelReason: "customer", cancelledAt: Date.now() })));
await t("a verified (Placed) agent order can't be self-cancelled - refunds go through support", () =>
  assertFails(updateDoc(doc(cust, "orders", "a6"), { status: "Cancelled", cancelReason: "customer", cancelledAt: Date.now() })));
await t("once verified, the chef accepts it like any order", () => assertSucceeds(updateDoc(doc(chef, "orders", "a6"), { status: "Accepted" })));
await t("admin verifies a payment", () => assertSucceeds(updateDoc(doc(admin, "orders", "a5"), { status: "Placed", paymentVerifiedAt: Date.now() })));
await t("a normal app order can still be self-cancelled within 5 minutes", async () => {
  await env.withSecurityRulesDisabled((ctx) => setDoc(doc(ctx.firestore(), "orders", "n1"), order({ placedAt: Date.now() - 60000 })));
  await assertSucceeds(updateDoc(doc(cust, "orders", "n1"), { status: "Cancelled", cancelReason: "customer", cancelledAt: Date.now() }));
});

console.log("\n--- paid agent orders: cancelling records the refund ---");
const chefCancel = (id, over = {}) =>
  updateDoc(doc(chef, "orders", id), { status: "Cancelled", cancelReason: "chef_rejected", cancelledAt: Date.now(), ...over });
await t("the chef can't cancel a paid agent order without recording the refund", () => assertFails(chefCancel("p1")));
await t("…or with the wrong amount", () => assertFails(chefCancel("p1", { refundStatus: "due", refundAmount: 100, refundReason: "chef" })));
await t("…or with a made-up reason", () => assertFails(chefCancel("p1", { refundStatus: "due", refundAmount: 345, refundReason: "whatever" })));
await t("…or by marking it already refunded", () => assertFails(chefCancel("p1", { refundStatus: "refunded", refundAmount: 345, refundReason: "chef" })));
await t("the chef cancels a paid agent order with refundStatus due and the full total", () =>
  assertSucceeds(chefCancel("p1", { refundStatus: "due", refundAmount: 345, refundReason: "chef" })));
await t("an overpayment refund already due is added to the refund", () =>
  assertFails(chefCancel("p2", { refundStatus: "due", refundAmount: 345, refundReason: "chef" })));
await t("…total + the ৳15 already due goes through", () =>
  assertSucceeds(chefCancel("p2", { refundStatus: "due", refundAmount: 360, refundReason: "chef" })));
await t("the customer's 12 h auto-expiry of a paid agent order needs the refund too", () =>
  assertFails(updateDoc(doc(cust, "orders", "p3"), { status: "Cancelled", cancelReason: "auto_expired", cancelledAt: Date.now() })));
await t("…and goes through with refundStatus due, chef_timeout, the full total", () =>
  assertSucceeds(updateDoc(doc(cust, "orders", "p3"), {
    status: "Cancelled", cancelReason: "auto_expired", cancelledAt: Date.now(), refundStatus: "due", refundAmount: 345, refundReason: "chef_timeout",
  })));
await t("an app order's 12 h auto-expiry needs no refund fields", () =>
  assertSucceeds(updateDoc(doc(cust, "orders", "n2"), { status: "Cancelled", cancelReason: "auto_expired", cancelledAt: Date.now() })));
await t("nobody but an admin writes refund fields outside such a cancel", () =>
  assertFails(updateDoc(doc(chef, "orders", "a6"), { status: "Cooking", refundStatus: "refunded", refundAmount: 0 })));
await t("the customer can't mark their own refund as due on an unpaid cancel", () =>
  assertFails(updateDoc(doc(cust, "orders", "a1"), { status: "Cancelled", cancelReason: "customer", cancelledAt: Date.now(), refundStatus: "due", refundAmount: 345 })));
await t("admin marks a refund as done (refundMethod etc. are admin fields)", () =>
  assertSucceeds(updateDoc(doc(admin, "orders", "p1"), { refundStatus: "refunded", refundTrxId: "RF12345678", refundedAt: Date.now(), refundedBy: ADMIN, refundMethod: "bkash" })));

console.log("\n--- chats: only a participant opens a thread ---");
const thread = (customerId, chefId) => ({ customerId, chefId, chefName: "K", lastMessage: "hi", lastMessageAt: Date.now() });
await t("customer opens a thread with a chef", () => assertSucceeds(setDoc(doc(cust, "chats", `${CUST}_${CHEF_UID}`), thread(CUST, CHEF_UID), { merge: true })));
await t("chef opens a thread with a customer", () => assertSucceeds(setDoc(doc(chef, "chats", "cust9_" + CHEF_UID), thread("cust9", CHEF_UID))));
await t("nobody opens a thread between two other people", () =>
  assertFails(setDoc(doc(cust, "chats", "victim_otherchef"), thread("victim", "otherchef"))));
await t("…not even under their own chat id", () => assertFails(setDoc(doc(cust, "chats", `${CUST}_x`), thread("victim", "otherchef"))));
await t("signed out: no threads", () => assertFails(setDoc(doc(anon, "chats", "a_b"), thread("a", "b"))));
await t("admin can open any thread", () => assertSucceeds(setDoc(doc(admin, "chats", "z_y"), thread("z", "y"))));
await t("a participant still updates the thread", () => assertSucceeds(updateDoc(doc(chef, "chats", `${CUST}_${CHEF_UID}`), { unreadForChef: 0 })));
await t("a participant still sends messages", () =>
  assertSucceeds(setDoc(doc(cust, "chats", `${CUST}_${CHEF_UID}`, "messages", "m1"), { senderId: CUST, text: "hi", sentAt: Date.now(), type: "text" })));
await t("an outsider can't read the thread", () => assertFails(getDoc(doc(anon, "chats", `${CUST}_${CHEF_UID}`))));
await t("an outsider can't post into it", () =>
  assertFails(setDoc(doc(env.authenticatedContext("stranger").firestore(), "chats", `${CUST}_${CHEF_UID}`, "messages", "m2"), { senderId: "stranger", text: "x" })));

console.log("\n--- meal_packages: the chef makes their own packages ---");
// Exactly what FirestoreMealPackageRepository.save writes: 15 days x (120 + 100) = 3300, 10 % off = 2970.
const pkg = (over = {}) => ({
  chefId: CHEF, kitchenName: "K", name: "Two weeks L+D", description: "",
  durationDays: 15, daysOfWeek: ["Sat", "Sun", "Mon", "Tue", "Wed", "Thu"], slots: ["Lunch", "Dinner"],
  slotPrices: { Lunch: 120, Dinner: 100 }, discountPercent: 10, basePrice: 3300, price: 2970,
  mealsTotal: 30, pricePerMeal: 99, isActive: true, sortOrder: 0, createdAt: Date.now(), updatedAt: Date.now(),
  ...over,
});
await t("chef creates a package for their kitchen", () => assertSucceeds(setDoc(doc(chef, "meal_packages", "p1"), pkg())));
await t("anyone (signed out too) reads packages", () => assertSucceeds(getDoc(doc(anon, "meal_packages", "p1"))));
await t("chef hides it", () => assertSucceeds(updateDoc(doc(chef, "meal_packages", "p1"), { isActive: false, updatedAt: Date.now() })));
await t("chef shows it again", () => assertSucceeds(updateDoc(doc(chef, "meal_packages", "p1"), { isActive: true, updatedAt: Date.now() })));
await t("a package for another kitchen is refused", () => assertFails(setDoc(doc(other, "meal_packages", "p2"), pkg())));
await t("a price that doesn't match the discount is refused", () => assertFails(setDoc(doc(chef, "meal_packages", "p3"), pkg({ price: 100 }))));
await t("a base price that doesn't add up is refused", () => assertFails(setDoc(doc(chef, "meal_packages", "p4"), pkg({ basePrice: 9999, price: 8999 }))));
await t("a discount above 50 % is refused", () => assertFails(setDoc(doc(chef, "meal_packages", "p5"), pkg({ discountPercent: 60, price: 1320 }))));
await t("a slot that isn't Breakfast/Lunch/Dinner is refused", () =>
  assertFails(setDoc(doc(chef, "meal_packages", "p6"), pkg({ slots: ["Lunch", "Snack"], slotPrices: { Lunch: 120, Snack: 100 } }))));
await t("a wrong meal count is refused", () => assertFails(setDoc(doc(chef, "meal_packages", "p7"), pkg({ mealsTotal: 15 }))));
await t("more than 60 days is refused", () => assertFails(setDoc(doc(chef, "meal_packages", "p8"), pkg({ durationDays: 90, basePrice: 19800, price: 17820, mealsTotal: 180 }))));
await t("the chef can't move a package to another kitchen", () => assertFails(updateDoc(doc(chef, "meal_packages", "p1"), { chefId: "chefX" })));
await t("a customer can't edit a package", () => assertFails(updateDoc(doc(cust, "meal_packages", "p1"), { isActive: false })));
await t("admin can edit any package", () => assertSucceeds(updateDoc(doc(admin, "meal_packages", "p1"), { isActive: true })));

console.log("\n--- subscriptions: buying a package, the chef checks the payment ---");
const dates15 = Array.from({ length: 15 }, (_, i) => `2026-12-${String(i + 5).padStart(2, "0")}`);
// Exactly what FirestoreSubscriptionRepository.subscribeToPackage writes.
const pkgSub = (over = {}) => ({
  customerId: CUST, customerName: "C", customerPhone: "017", deliveryAddress: "Ashulia",
  chefId: CHEF, chefName: "K", plan: "PACKAGE", packageId: "p1", packageName: "Two weeks L+D",
  durationDays: 15, slots: ["Lunch", "Dinner"], daysOfWeek: ["Sat", "Sun", "Mon", "Tue", "Wed", "Thu"],
  mealsPerWeek: 12, mealType: "Lunch+Dinner", mealsTotal: 30, basePrice: 3300, discountPercent: 10,
  pricePerMeal: 99, totalPrice: 2970, scheduleSummary: "Sat-Thu: Lunch+Dinner",
  startDate: dates15[0], deliveryDates: dates15, endsAt: Date.now() + 20 * 86400000, deliveredSlots: [],
  paymentMethod: "BKASH", paymentTransactionId: "ABC123XYZ9", paymentSenderLast4: "5678",
  paymentSubmittedAt: Date.now(), payTo: "01711111111", startedAt: Date.now(),
  isActive: false, isApprovedByChef: false, isCustomSchedule: false, status: "Payment Submitted",
  ...over,
});
await t("customer buys a package at its price", () => assertSucceeds(setDoc(doc(cust, "subscriptions", "s1"), pkgSub())));
await t("…not at a lower price", () => assertFails(setDoc(doc(cust, "subscriptions", "s2"), pkgSub({ totalPrice: 100 }))));
await t("…not already Active", () => assertFails(setDoc(doc(cust, "subscriptions", "s3"), pkgSub({ status: "Active", isActive: true }))));
await t("…not without a TrxID", () => assertFails(setDoc(doc(cust, "subscriptions", "s4"), pkgSub({ paymentTransactionId: "" }))));
await t("…not with more meals than the package", () => assertFails(setDoc(doc(cust, "subscriptions", "s5"), pkgSub({ mealsTotal: 60 }))));
await t("…not for a package of another kitchen", () => assertFails(setDoc(doc(cust, "subscriptions", "s6"), pkgSub({ chefId: "chefX" }))));
await t("…not with deliveries already ticked", () => assertFails(setDoc(doc(cust, "subscriptions", "s7"), pkgSub({ deliveredSlots: ["2026-12-05|Lunch"] }))));
await t("…not for someone else", () => assertFails(setDoc(doc(cust, "subscriptions", "s8"), pkgSub({ customerId: "victim" }))));
await env.withSecurityRulesDisabled((ctx) => setDoc(doc(ctx.firestore(), "meal_packages", "pHidden"), pkg({ isActive: false })));
await t("…not a hidden package", () => assertFails(setDoc(doc(cust, "subscriptions", "s9"), pkgSub({ packageId: "pHidden" }))));
await t("an old-style custom plan request still works", () =>
  assertSucceeds(setDoc(doc(cust, "subscriptions", "c1"), { customerId: CUST, chefId: CHEF, chefName: "K", plan: "WEEKLY", mealsPerWeek: 12, mealType: "Both", pricePerMeal: 100, totalPrice: 1200, status: "Pending Chef Approval", isActive: false, isApprovedByChef: false, isCustomSchedule: true, startedAt: Date.now() })));
await t("the customer can't make themselves Active", () =>
  assertFails(updateDoc(doc(cust, "subscriptions", "s1"), { status: "Active", isActive: true, isApprovedByChef: true })));
await t("the customer can't tick their own deliveries", () =>
  assertFails(updateDoc(doc(cust, "subscriptions", "s1"), { deliveredSlots: ["2026-12-05|Lunch"] })));
await t("the chef reads the plan", () => assertSucceeds(getDoc(doc(chef, "subscriptions", "s1"))));
await t("another chef can't read it", () => assertFails(getDoc(doc(other, "subscriptions", "s1"))));
await t("the chef can't change the price", () => assertFails(updateDoc(doc(chef, "subscriptions", "s1"), { totalPrice: 5000 })));
await t("the chef can't change the TrxID on a package plan", () =>
  assertFails(updateDoc(doc(chef, "subscriptions", "s1"), { paymentTransactionId: "OTHER12345" })));
await t("the chef accepts after finding the money", () =>
  assertSucceeds(updateDoc(doc(chef, "subscriptions", "s1"), { status: "Active", isActive: true, isApprovedByChef: true, paymentConfirmedByChefAt: Date.now() })));
await t("once Active the customer can't withdraw it", () =>
  assertFails(updateDoc(doc(cust, "subscriptions", "s1"), { status: "Cancelled", isActive: false, cancelReason: "customer", cancelledAt: Date.now() })));
await t("the chef ticks a delivery", () =>
  assertSucceeds(updateDoc(doc(chef, "subscriptions", "s1"), { deliveredSlots: ["2026-12-05|Lunch"], lastDeliveredAt: Date.now() })));
await t("the chef can't tick more meals than the plan has", () =>
  assertFails(updateDoc(doc(chef, "subscriptions", "s1"), { deliveredSlots: Array.from({ length: 31 }, (_, i) => `d${i}|Lunch`) })));
await t("the chef completes the plan", () =>
  assertSucceeds(updateDoc(doc(chef, "subscriptions", "s1"), { status: "Completed", isActive: false, completedAt: Date.now() })));
await setDoc(doc(cust, "subscriptions", "s10"), pkgSub());
await t("the chef cancels: payment not received", () =>
  assertSucceeds(updateDoc(doc(chef, "subscriptions", "s10"), { status: "Cancelled", isActive: false, cancelReason: "payment_not_received", chefCancelNote: "not in my bKash", cancelledAt: Date.now() })));
await setDoc(doc(cust, "subscriptions", "s11"), pkgSub());
await t("the customer withdraws before the chef accepts", () =>
  assertSucceeds(updateDoc(doc(cust, "subscriptions", "s11"), { status: "Cancelled", isActive: false, cancelReason: "customer", cancelledAt: Date.now() })));
await t("the chef approves an old custom plan in chat (with dates)", () =>
  assertSucceeds(updateDoc(doc(chef, "subscriptions", "c1"), { status: "Active", isActive: true, isApprovedByChef: true, paymentTransactionId: "TRX9", paymentMethod: "bKash", startDate: "2026-12-05", endsAt: Date.now() + 7 * 86400000 })));
await t("admin force-cancels", () => assertSucceeds(updateDoc(doc(admin, "subscriptions", "c1"), { status: "Cancelled", isActive: false })));

console.log(`\n${pass} passed, ${fail} failed`);
await env.cleanup();
process.exit(fail ? 1 : 0);
