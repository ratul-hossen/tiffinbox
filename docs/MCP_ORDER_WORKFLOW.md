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
| **Chef** | TiffinBox app, chef dashboard | Accepts and cooks the order, delivers it |
| **Admin** | admin-web, Agent Payments page | **Tracks only.** No approval step. Handles refunds |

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

## 4. Customer pays: the order goes to the kitchen

1. The customer sends the money by **bKash/Nagad Send Money** to TiffinBox's
   number (shown in the app and told by the agent). No cash on delivery for
   agent orders.
2. They give three things, either to the agent (`submit_payment`) or in the
   app's order card:
   - the **TrxID**,
   - the **method** (bKash or Nagad),
   - the **last 4 digits** of the number they paid from.
3. **At that moment the order is placed:** status `Placed`, marked paid.
   No admin approval. In the same step:
   - the chef gets a "New order (prepaid)" notification,
   - the order message appears in the customer-kitchen chat,
   - the coupon (if any) is counted as used,
   - the TrxID is locked to this order (it can't pay for another).
4. Not paid within the window → cancelled automatically, plates go back.

## 5. The chef

1. The order appears **live** on the chef dashboard under incoming orders,
   with a prepaid badge. The dashboard doesn't need to be reopened.
2. Chef taps **Accept** → Cooking → Out for delivery → Delivered, exactly
   like an app order. No cash to collect.
3. Chef **rejects**, or doesn't accept within **12 hours** → the order is
   cancelled and a **refund is due** to the customer.

The chef is paid by TiffinBox later, outside the app.

## 6. The admin (tracking only)

admin-web → **Agent Payments** (live):
- **Paid today**: every paid agent order with its TrxID and sender digits.
  The admin can match them against the bKash/Nagad SMS. If a TrxID never
  arrives, cancel that order from **Orders**.
- **Waiting on customer**: orders not confirmed or not paid yet.
- **Refunds due**: send the money back by bKash/Nagad, then **Mark refunded**
  with the refund TrxID. The customer is notified.
- **Check payment - old app**: only for orders paid with an app version from
  before this flow. They still need Approve.

## 7. What the agent can and can't do

- **Can:** browse kitchens, menus, meals, coupons, delivery quotes; read the
  customer's profile, addresses, orders, points, notifications and chats;
  prepare, place and cancel (unpaid) orders; submit the payment details;
  message a kitchen the customer has a paid order with (last 30 days).
- **Can't:** confirm an order, change the profile or addresses, cancel a paid
  order (refunds go through support), or set prices. Every price comes from
  the server.

The 19 tools: `search_kitchens`, `get_menu`, `get_meal`,
`get_delivery_quote`, `list_my_addresses`, `find_coupons`, `list_areas`,
`get_my_profile`, `get_my_rewards`, `list_my_orders`, `get_order_status`,
`list_my_notifications`, `list_my_chats`, `read_chat`,
`send_message_to_kitchen`, `prepare_order`, `place_order`, `submit_payment`,
`cancel_order`.

## Status summary

```
AwaitingConfirmation ──Confirm (app, 15 min)──▶ AwaitingPayment
AwaitingPayment ──TrxID + method + last 4 (60 + 30 min)──▶ Placed  ◀── chef sees it here
Placed ──Accept──▶ Accepted ──▶ Cooking ──▶ OutForDelivery ──▶ Delivered
Any unpaid state ──timeout or customer cancel──▶ Cancelled (plates back)
Placed (paid) ──chef rejects / 12 h / admin cancels──▶ Cancelled + refund due
```

## Before this goes live

- Paste the updated `firestore.rules` into Firebase Console → Firestore →
  Rules → Publish. The rules are not deployed automatically, and without
  this the app's payment step is refused.
- Deploy the MCP server (`cd mcp-server && npx wrangler deploy`).
- Ship a new app build. Older app builds still work but leave the order in
  "Check payment - old app" for an admin to approve.
