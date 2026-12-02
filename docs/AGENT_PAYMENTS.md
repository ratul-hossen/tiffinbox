# Agent orders: payments, refunds and hardening

This is the contract for AI-agent (MCP) orders. The MCP server
(`mcp-server/`), the Android app (`app/`), admin-web (`admin-web/`) and
`firestore.rules` all follow it. **Change it here first, then in all four.**
The step-by-step story (who does what, in which app) is
[`MCP_ORDER_WORKFLOW.md`](MCP_ORDER_WORKFLOW.md).

> **2026-12-02 (owner): no admin approval; the chef checks the payment.**
> The customer pays **the kitchen's own bKash/Nagad number** (`payToBkash` /
> `payToNagad`, copied from the chef's profile when the order is placed).
> Submitting the payment places the order (`Placed`, `paymentVerifiedBy:
> "auto"`). The chef finds the money in their own bKash/Nagad app and accepts
> (`paymentConfirmedByChefAt`), or cancels as `"payment_not_received"` (no
> refund, optional `chefCancelNote`). admin-web only tracks and keeps the
> evidence. The `PaymentSubmitted` state and the Approve / Ask again / Reject
> buttons remain only for orders paid with app versions from before this.
> The sections below about TiffinBox's own number describe those old orders.
> Since v1.7.0 admin-web no longer shows or edits that number (App Settings ->
> AI agents); old orders without kitchen numbers still fall back to the saved
> value or the default.

## Why it works this way

TiffinBox has no bKash/Nagad merchant or agent account yet. So agent orders
are paid by **Send Money to TiffinBox's personal number**
(`app_config/settings.agentPaymentNumber`, default `01304376749`). No API can
confirm those payments. The order goes to the kitchen as soon as the customer
submits the payment details; an admin can check them afterwards against the
SMS or statement on that phone (tracking, not a gate). The design keeps that
check reliable:

- The customer gives **three facts**:
  - the **TrxID**,
  - the **method** (bKash/Nagad),
  - the **last 4 digits of the number they paid from**.
- The admin matches all three, plus the **amount** and **time**, against the
  received-money SMS: *"You have received Tk 385.00 from 01XXXXXX5678 ...
  TrxID ABC123XYZ at 19/11/2026 14:30"*.
- A TrxID can be claimed by one order only (`payment_txn_ids`).
- Every outcome is recorded on the order, including money that has to go
  back (`refundStatus`), so nothing is lost.

The risk of placing without a check: a customer can submit a made-up TrxID
and the kitchen cooks an unpaid order. The TrxID is claimed once, the
customer is signed in, and the admin sees every paid order on **Agent
Payments → Paid today**; an order whose TrxID never shows up can be cancelled
from Orders. When a merchant account exists later, the merchant API confirms
the payment before placing. Everything else stays.

## Order states (agent orders, `source: "agent"`)

```
AwaitingConfirmation --customer taps Confirm (15 min)--> AwaitingPayment
AwaitingPayment --TrxID + method + sender last 4 (60 min + 30 min grace)--> Placed
    (chef sees it at once; placedAt reset; paymentVerifiedAt = placedAt; paymentVerifiedBy "auto")
Legacy only (older app versions): AwaitingPayment --> PaymentSubmitted --admin Approve / Ask again / Reject
AwaitingConfirmation / AwaitingPayment --deadline passed--> Cancelled ("auto_expired", plates back)
AwaitingConfirmation / AwaitingPayment --customer or agent cancel--> Cancelled ("customer", plates back)
Placed --chef finds the money: Accept--> Accepted (paymentConfirmedByChefAt)
Placed --chef: payment not received--> Cancelled ("payment_not_received", no refund, plates back, chefCancelNote)
Placed (paid) --chef can't make it / 12 h not accepted / admin cancels--> Cancelled + refundStatus "due" (the kitchen pays it back)
```

The chef can't see or touch an order until it is `Placed`. A paid order can
never be self-cancelled by the customer; money goes back only through a refund.

## Fields

On `orders/{id}` (agent orders):

| Field | Written by | Meaning |
|---|---|---|
| `source` = `"agent"`, `agentClientName`, `agentConnectionId` | MCP server | Origin |
| `confirmBy` | MCP server | Confirm deadline (placedAt + 15 min) |
| `payBy` | app on Confirm, admin on Ask again | Payment deadline (+60 min). Submissions accepted until `payBy + 30 min` (grace) |
| `paymentMethod` (`BKASH`/`NAGAD`), `paymentTransactionId` (8-12 A-Z0-9), `paymentSenderLast4` (4 digits), `paymentSubmittedAt`, `paymentSubmittedVia` (`agent`/`app`) | MCP server or app | What the customer paid with |
| `paymentVerifiedAt`, `paymentVerifiedBy` = `"auto"` | MCP server or app, with the payment | Marks the order as paid (refund rules key off `paymentVerifiedAt`) |
| `paymentAmountReceived` | admin (legacy Approve only) | What the admin actually saw arrive |
| `payToBkash`, `payToNagad` | MCP server (place_order) | The kitchen's numbers the customer was told to pay |
| `confirmedAt` | app (Confirm) | When the customer confirmed |
| `paymentConfirmedByChefAt` | chef app (Accept) | The chef found the money in their bKash/Nagad |
| `chefCancelNote` | chef app (payment not received) | Shown to the customer and in admin-web |
| `paymentNote` | admin (Ask again) | Shown to the customer, e.g. "TrxID not found, check it" |
| `rejectReason` | admin (Reject) | Shown to the customer |
| `refundStatus` (`"due"`/`"refunded"`), `refundAmount`, `refundReason` | whoever cancels a paid order (chef app, admin, expiry) | Money owed back |
| `refundTrxId`, `refundMethod`, `refundedAt`, `refundedBy` | admin | Refund done |

On `payment_txn_ids/{METHOD}_{TXNID}` (one per TrxID, never reused):
`{ orderId, customerId, method, senderLast4, createdAt }`. Created by the MCP
server or the customer's app in the same atomic write that places the order
(rules: the order must go from `AwaitingPayment` to `Placed`, or
`PaymentSubmitted` from old apps, in that batch). Only an admin may delete
one, and only on "Ask again".

Constants (same value everywhere):
- `CONFIRM_WINDOW` = 15 min
- `PAYMENT_WINDOW` = 60 min
- `PAYMENT_GRACE` = 30 min
- `ACCEPT_TIMEOUT` = 12 h (existing)
- `PAYMENT_SLA_ALERT` = 30 min (admin warning)

## Admin (Agent Payments page) - tracking only

- **Paid today** (default tab, live): every agent order paid today, with
  method, TrxID, sender last 4, amount and current status. Optional: match it
  against the bKash/Nagad SMS; if a TrxID never arrives, cancel the order from
  Orders (plates go back).
- **Waiting on customer**: not confirmed or not paid yet.
- **Refunds due**: every order with `refundStatus "due"` → **Mark refunded**
  with the refund TrxID → the customer is notified. Paid orders are never
  moved to the Recycle Bin while a refund is due.
- **Check payment - old app**: shown only while a legacy `PaymentSubmitted`
  order exists. Approve (enter the amount; an overpay becomes a refund due),
  Ask again (note + new `payBy`, TrxID claim deleted) or Reject.

The coupon use is counted when the payment is submitted (MCP server or app).
The chef is notified and the order message is posted in the customer-kitchen
chat at the same moment.

## Expiry without Cloud Functions

- The MCP Worker runs a **Cron Trigger every 5 minutes** (free plan). It
  cancels `AwaitingConfirmation` orders past `confirmBy` and `AwaitingPayment`
  orders past `payBy + grace`, giving the plates back. Once an hour it also
  cancels paid agent orders still `Placed` 12 h after payment, with
  `refundStatus "due"` and `refundReason "chef_timeout"`.
- The app and admin-web do the same lazily on read, as a backup.

## Abuse limits (MCP server)

- Pairing codes:
  - Wrong-code lockout is keyed by IP, with IPv6 bucketed by /64.
  - A global daily cap on pairing attempts.
  - The MCP read budget is checked before the code lookup.
  - At most 3 agent connections per customer.
- Per-customer daily Firestore read cap, as well as the MCP-wide budget.
- Messages to kitchens:
  - Only to kitchens the customer has a real order with (`Placed` →
    `Delivered`) in the last 30 days.
  - 20 a day per customer, 5 a day per kitchen, 15 s apart.
- "Per day" for orders and messages means the **Dhaka** day.
- The consent page shows **where the tokens go** (the redirect host).
  Unknown hosts are labelled "Unverified agent". The host is saved on the
  connection and shown in the app.
