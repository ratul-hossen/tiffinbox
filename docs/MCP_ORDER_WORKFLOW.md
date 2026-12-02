# MCP order workflow: who does what

How an order travels when a customer orders through their own AI agent
(Claude, ChatGPT or any MCP client) instead of the app's checkout. The exact
states, fields and time windows are in [`AGENT_PAYMENTS.md`](AGENT_PAYMENTS.md).

## The people and systems

| Who | Where | What they do |
|---|---|---|
| **Customer** | TiffinBox app + their AI agent | Connects the agent, chats with it, taps **Confirm**, pays |
| **AI agent** | Claude / ChatGPT / other MCP client | Searches, prices, places the order, submits the payment details |
| **MCP server** | Cloudflare Worker (`mcp-server/`) | Checks the login, prices everything itself, writes to Firestore |
| **Chef** | TiffinBox app, chef dashboard | **Checks the payment in their own bKash/Nagad app**, then accepts or cancels; cooks and delivers |
| **Admin** | admin-web, Agent Payments page | **Tracks only.** No approval step. Keeps the evidence for complaints, tracks refunds |

No AI runs on TiffinBox's side; the customer's own agent does the talking.

## 1. One-time setup: connect the agent

1. The customer adds the TiffinBox MCP server URL to their agent.
2. The agent opens TiffinBox's sign-in page (OAuth 2.1 + PKCE).
3. In the app, **Profile → AI Agent (MCP)** shows an 8-letter code (valid
   5 minutes, one use). The customer types it on the sign-in page.
4. The connection is saved under the customer's account. Up to 3 agents per
   customer. **Disconnect** in the same screen cuts the agent off at once.

## 2. Ordering

```
Customer ──"I want lunch under ৳200"──▶ AI agent
AI agent ──search_kitchens / get_menu / find_coupons──▶ MCP server
AI agent ──prepare_order──▶ MCP server   (server prices it: food, delivery, fees, coupon)
AI agent ──shows the summary──▶ Customer ──"yes"──▶ AI agent
AI agent ──place_order──▶ MCP server
        order created: AwaitingConfirmation, plates reserved
        customer gets a notification: "Confirm your agent's order"
```

The chef sees **nothing** yet.

## 3. Customer confirms in the app (15 minutes)

1. The customer opens **Orders → AI agent orders** and checks the order.
2. Taps **Confirm** → the order is `AwaitingPayment`. The payment clock
   starts: 60 minutes, plus a 30-minute grace.
3. Not confirmed in 15 minutes → cancelled automatically, plates go back.

The agent cannot confirm for the customer. Every agent order needs a human
tap in the app.

## 4. Customer pays the kitchen: the order goes to the kitchen

1. The customer sends the money by **bKash/Nagad Send Money straight to the
   kitchen's own number**. The number comes from the chef's profile and is
   saved on the order when it is placed (`payToBkash` / `payToNagad`). The
   app's order card and the agent both show it. No cash on delivery for agent
   orders. A kitchen with no bKash/Nagad number can't take agent orders.
2. They give three things, either to the agent (`submit_payment`) or in the
   app's order card:
   - the **TrxID**,
   - the **method** (bKash or Nagad; only methods the kitchen has),
   - the **last 4 digits** of the number they paid from.
3. **At that moment the order goes to the kitchen:** status `Placed`. No
   admin approval. In the same step:
   - the chef gets "New order - check the payment" with the TrxID and the
     sender's last 4 digits,
   - the order message appears in the customer-kitchen chat,
   - the coupon (if any) is counted as used,
   - the TrxID is locked to this order (it can't pay for another).
4. Not paid within the window → cancelled automatically, plates go back.

## 5. The chef checks the payment, then accepts or cancels

1. The order appears **live** on the chef dashboard under incoming orders.
   The card shows what the customer says they paid: method, **TrxID** (with
   a Copy button), the **last 4 digits** of the sender's number, the
   **amount** and the time.
2. The chef opens **their own bKash/Nagad app** and looks for that payment
   in their transactions: same TrxID, same amount, sender number ending in
   those 4 digits.
3. **Found it** → **"Payment found - Accept"**. The order is `Accepted` and
   the time the chef confirmed it is recorded (`paymentConfirmedByChefAt`).
   The customer gets "Order accepted".
4. **Not found / doesn't match** → **Reject → "Payment not received / TrxID
   doesn't match"**, with an optional note ("this TrxID isn't in my bKash").
   The order is cancelled with `cancelReason: "payment_not_received"`, no
   refund (no money arrived), plates go back. The customer gets "Payment not
   found" with the TrxID and the chef's note.
5. **Can't make the order** (money did arrive) → **Reject → "I can't make
   this order"**. Cancelled, and the customer is owed a refund from the
   kitchen (`refundStatus: "due"`).
6. Not accepted within **12 hours** → cancelled automatically, refund due.
7. After accepting: Cooking → Out for delivery → Delivered, like an app
   order. The customer is notified at every step. No cash to collect.

## 6. The admin (tracking only, evidence for complaints)

admin-web → **Agent Payments** (live):
- **Paid today**: every agent order paid today.
- **Waiting on customer**: orders not confirmed or not paid yet.
- **Payment problems**: orders the chef cancelled as "payment not
  received", each with its full timeline.
- **All agent orders**: the timeline of any agent order. Search by TrxID,
  phone, name or order id.
- **Refunds due**: the kitchen sends the money back; then **Mark refunded**
  with the refund TrxID. The customer is notified.
- **Check payment - old app**: only for orders paid with an app version from
  before this flow. They still need Approve.

**The timeline (evidence) for one order:** ordered by the agent (which
agent, when) → customer tapped Confirm (when) → payment submitted (method,
TrxID, sender's last 4, amount, the kitchen number it was sent to, via agent
or app, when) → chef accepted after finding the money (when) **or** chef
cancelled as "payment not received" (when, with the chef's note) → current
status and any refund.

When a customer complains ("I did pay" / "I never ordered"), the admin
searches the TrxID or phone and shows this timeline. For "I did pay", ask for
the bKash/Nagad SMS and compare it with what the chef saw.

## 7. What the agent can and can't do

- **Can:** browse kitchens, menus, meals, coupons, delivery quotes; read the
  customer's profile, addresses, orders, points, notifications and chats;
  prepare, place and cancel (unpaid) orders; submit the payment details;
  message a kitchen the customer has a paid order with (last 30 days).
- **Can't:** confirm an order, change the profile or addresses, cancel a paid
  order (refunds go through support), or set prices. Every price comes from
  the server.

The 22 tools: `search_kitchens`, `get_menu`, `get_meal`,
`get_delivery_quote`, `list_my_addresses`, `find_coupons`, `list_areas`,
`search_meal_plans`, `get_meal_plan`, `list_my_subscriptions`,
`get_my_profile`, `get_my_rewards`, `list_my_orders`, `get_order_status`,
`list_my_notifications`, `list_my_chats`, `read_chat`,
`send_message_to_kitchen`, `prepare_order`, `place_order`, `submit_payment`,
`cancel_order`.

## Status summary

```
AwaitingConfirmation ──Confirm (app, 15 min)──▶ AwaitingPayment
AwaitingPayment ──TrxID + method + last 4 (60 + 30 min)──▶ Placed  ◀── chef sees it here
Placed ──chef finds the money: Accept──▶ Accepted ──▶ Cooking ──▶ OutForDelivery ──▶ Delivered
Placed ──chef: payment not received──▶ Cancelled (no refund, plates back)
Placed ──chef: can't make it / 12 h / admin cancels──▶ Cancelled + refund due
Any unpaid state ──timeout or customer cancel──▶ Cancelled (plates back)
```

The customer gets a notification at every chef decision (accepted,
payment not found, cancelled with refund) and at each delivery step.

## Before this goes live

- Paste the updated `firestore.rules` into Firebase Console → Firestore →
  Rules → Publish. The rules are not deployed automatically, and without
  this the app's payment step is refused.
- Deploy the MCP server (`cd mcp-server && npx wrangler deploy`).
- Ship a new app build. Older app builds still work but leave the order in
  "Check payment - old app" for an admin to approve.
