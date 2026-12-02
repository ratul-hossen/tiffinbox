# Meal packages and subscriptions: who does what

How meal plans work since 2026-12-03 (owner's decision). Chefs make their own
packages and set their own discount; customers pick one, pay the chef's own
bKash/Nagad, and the chef checks the money before the plan starts. The admin
only watches. The same "customer pays the chef, chef checks" idea as agent
orders ([`MCP_ORDER_WORKFLOW.md`](MCP_ORDER_WORKFLOW.md)).

## The people

| Who | Where | What they do |
|---|---|---|
| **Chef** | App: dashboard → **Meal packages** | Makes packages (meal days, weekdays, meals, price per meal, discount), hides or deletes them, checks payments, ticks each day's deliveries |
| **Customer** | App: **Meal Plans** / kitchen page → package | Picks a package and a start day, pays the kitchen, gives the TrxID; follows the plan in **My Subscriptions** |
| **AI agent** | MCP: `search_meal_plans`, `get_meal_plan`, `list_my_subscriptions` | Finds and compares plans, explains them, shows the customer's plans. Buying happens in the app |
| **Admin** | admin-web → Subscriptions | **Kitchen packages**: every kitchen's packages, discounts, sales. **Customer plans**: every plan with progress and payment evidence |

## 1. The chef makes packages

Dashboard → **Meal packages → My packages** (`ChefMealPackagesScreen`).

A package (`meal_packages/{id}`) is:
- **name** and an optional description,
- **meal days** (1-60): the number of days food is delivered. Days off don't count,
- **weekdays** it is delivered (e.g. Sat-Thu),
- **meals** per day (Breakfast / Lunch / Dinner) with the chef's **price per meal** for each,
- **discount** 0-50 %, the chef's own choice (bigger package → bigger discount if they want).

The app works out the rest (`domain/MealPackages.kt`):

```
meals      = meal days × meals per day
base price = meal days × (sum of the chosen meals' prices)
price      = base price − discount (rounded to whole taka)
per meal   = price ÷ meals
```

Example: 15 days, Lunch ৳120 + Dinner ৳100, 10 % off → 30 meals, ৳3300 → **৳2970**, ৳99 per meal.

**Ready-made packages**: the screen offers 4 starting points (weekly lunch,
two weeks L+D 5 % off, monthly L+D 10 % off, full day monthly 15 % off). The
chef picks one and changes it. Up to 12 packages per kitchen. **Visible to
customers** switch hides a package without deleting it; plans already sold keep
running.

The rules (`mealPackageOk()`) refuse a package whose numbers don't add up, so a
modified app can't show ৳1 for a month.

## 2. The customer picks a package and pays the kitchen

**Meal Plans** (search, filter by meal and length, sort by best match / cheapest
per meal / lowest total / nearest) or the kitchen page → **PackagePickerScreen**:

1. Pick a package. The card shows meals, weekdays, the price, the discount and the price per meal.
2. Pick the **start day** (tomorrow up to a week ahead). The app shows the first and last delivery day.
3. Delivery address and phone.
4. **Send Money** the price to the **kitchen's own bKash/Nagad** (shown with a copy button; only the methods the kitchen has).
5. Type the **TrxID** and the **last 4 digits** of the number paid from → **"I sent ৳… - take this package"**.

The subscription is saved as **`Payment Submitted`** with the package, the
exact delivery dates, `endsAt` (end of the last day) and the payment details.
The chef gets "New meal package - check the payment" and the chat gets a
message. A kitchen without a bKash/Nagad number can't sell packages.

The customer can still **request a custom plan** (the older day-by-day builder,
chef approves in chat). Its ignored price slider is gone, and it now also gets
an end date when the chef confirms it.

## 3. The chef checks the payment

Dashboard → **Meal packages → Subscribers** → **Check payment** tab: TrxID (copy),
sender's last 4 digits, amount, time.

- **Payment found - Accept** → `Active`, `paymentConfirmedByChefAt`. The customer is notified: "Meal package started".
- **Reject → Payment not received** → `Cancelled`, `cancelReason: "payment_not_received"`, optional note. No refund (no money arrived).
- **Reject → Can't make it** → `Cancelled`, the kitchen sends the money back.

The customer can withdraw the plan only while it is still `Payment Submitted`.

## 4. Every day: deliveries

**Today** tab: each plan with a meal today, one tick per meal. Ticking writes
`deliveredSlots: ["2026-12-05|Lunch", ...]` and notifies the customer
("Lunch delivered, 5/30"). The **Running** tab has the full day-by-day log
(earlier days can be ticked late). When the last meal is ticked the plan is
**Completed**. A plan past its last day also counts as Completed (written by the
first chef app that sees it; no Cloud Functions).

## 5. The customer: My Subscriptions

Search (kitchen, package, TrxID, status) and filters **Running / Waiting / Ended / All**.
Each plan shows its status, dates, price and TrxID, today's meals (✓ / ⏳),
the next delivery day, progress (delivered / total) and the day-by-day log.

## 6. The admin

admin-web → **Subscriptions**:
- **Kitchen packages**: totals (live packages, kitchens, average discount,
  running plans, payments waiting for chefs, package sales) and one card per
  kitchen with each package's length bar, meals, weekdays, price, discount,
  price per meal, running and sold counts. Read-only; chefs own their packages.
- **Customer plans**: every plan with package, progress bar, start/end, payment
  (TrxID, sender's last 4, the kitchen number paid, "Chef: payment not
  received" + note) and status. Filters include Waiting for the chef and Completed.

## 7. AI agents

- `search_meal_plans`: live packages near the user; filters for meal, exact
  meals, budget, price per meal, length, distance, text; sorted by a value
  score (45 % cheap per meal, 25 % rating, 15 % near, 15 % discount) or by
  price per meal / total / distance / discount / rating. Prices are recomputed
  from the slot prices, never taken from the stored total.
- `get_meal_plan`: one package and the kitchen's other packages.
- `list_my_subscriptions`: the customer's plans, status, progress, today's meals.

Agents don't buy plans; they tell the user how to buy in the app.

## Statuses

```
Payment Submitted ──chef finds the money──▶ Active ──last meal ticked / last day over──▶ Completed
Payment Submitted ──chef: payment not received / can't make it──▶ Cancelled
Payment Submitted ──customer withdraws──▶ Cancelled
Pending Chef Approval (custom plan) ──chef confirms in chat──▶ Active (with endsAt)
```

## Before this goes live

- Paste `firestore.rules` into Firebase Console → Firestore → Rules → Publish
  (new `meal_packages` block; `subscriptions` is now field-scoped).
- Deploy the MCP server (`cd mcp-server && npm run deploy`).
- Ship a new app build. Chefs must add packages before customers can buy them.
