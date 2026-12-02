# Changelog

All notable changes to the TiffinBox Android app. Versions follow
[Semantic Versioning](https://semver.org): MAJOR.MINOR.PATCH.
How to cut a release: [docs/RELEASING.md](docs/RELEASING.md).

## [1.7.0] - 2026-12-03

A new white BiteDash theme as the default, a cleaner look for Search, Orders,
Profile and Favorites, and the real TiffinBox logo on the opening screens.

### Added
- **BiteDash theme** (Settings -> Theme): bright orange on clean white, after
  the BiteDash food-delivery design template. It is now the **default**, and it
  follows the phone's own light/dark setting (Mode: System). Anyone who already
  picked a theme keeps it; all the other themes are still there.

### Changed
- **Real logo**: Splash, Login and Role Select show the TiffinBox logo (the
  app icon) instead of the old lunch-box emoji tile.
- **Search**: rounded search box, Food / Kitchens pill toggle, filter pills with
  icons, a result count, and a cleaner Filter & sort sheet.
- **Orders**: a summary card, All / Active / Delivered / Cancelled filters, and
  flat order cards with a status pill and the total.
- **Profile**: a header card with your initial, menus grouped into Account and
  More, and a separate Log out button. **Favorites** uses the same pill toggle.
- Tabs other than Home show the tab's name as the page title. Home is unchanged.
- **admin-web App Settings -> AI agents** no longer has the TiffinBox
  bKash/Nagad number field: agent orders are paid to each kitchen's own number
  and the chef confirms the payment, so a note says that instead.

### Fixed
- **No more purple tints.** Every theme now sets all of its colours itself, so
  Material's default purple/lavender no longer shows on cards, text fields,
  menus or dialogs. Ocean Blue's indigo is now navy, and Dynamic keeps the
  app's own neutral backgrounds.

## [1.6.0] - 2026-12-03

Chef-made meal packages, and AI-agent orders that go straight to the kitchen.

### Added
- **Meal packages made by the chef.** Dashboard -> Meal packages: the chef
  picks the meal days, weekdays, meals (Breakfast / Lunch / Dinner), the price
  of each meal and their own discount (0-50 %). Four ready-made packages to
  start from; hide or delete any time.
- **Buy a package and pay the kitchen.** Pick a package and a start day, send
  the price to the kitchen's bKash/Nagad and enter the TrxID and the last 4
  digits. The chef checks the money, then accepts or rejects it.
- **Plans now end.** Each plan has its delivery days and an end date, and
  shows Completed when the last meal is delivered or the last day is over.
- **Daily delivery ticks.** The chef ticks each meal; the customer gets a
  notification and sees progress and a day-by-day log.
- **My Subscriptions**: search, and Running / Waiting / Ended / All filters.
- **Meal Plans** lists every kitchen's packages with search, meal and length
  filters, and sorting (best match, cheapest per meal, lowest total, nearest).
- AI-agent orders: after the customer pays, the order goes straight to the
  kitchen; the chef checks the TrxID in their own bKash/Nagad and accepts, or
  cancels with "payment not received". The customer is notified either way.

### Changed
- The custom plan builder no longer shows a price-per-meal slider (it was
  never used for the price). Custom plans also get an end date.
- AI agents can now find and compare meal plans and show the customer's plans.

## [1.5.0] - 2026-11-19

Everything from the AI-agent review, on top of 1.4.0 (which was tagged
before these fixes were merged).

### Added
- **Safer agent payments.** Give the TrxID **and the last 4 digits of the
  number you paid from**. You get 30 extra minutes if you're a little late.
  If something doesn't match, TiffinBox asks you to send it again instead of
  cancelling the order.
- **Refunds are tracked.** If a paid order is cancelled (the kitchen can't
  take it, or nobody accepts it within 12 hours), the order shows "৳X refund
  due", you get a notification, and TiffinBox records the refund TrxID when
  it sends the money back.
- The agent order card shows the address, the price breakdown and the
  delivery time. Expired orders show "Expired" instead of buttons.
- Tapping an order notification opens Orders.
- Kitchens see "🤖 AI agent order · Prepaid - don't collect money".
- The **AI Agent (MCP)** screen describes what agents can do now, shows where
  each agent sends your data, and warns about unverified agents and
  browse-only connections.
- admin-web **Agent Payments**: check the amount received and the sender's
  last 4 digits, then Approve, Ask again or Reject. There are **Refunds due**
  and Verified-today tabs, plus a warning when a payment has waited over
  30 minutes. Orders, Dashboard and Revenue now count sales the same way. The
  payment number is set in App Settings → AI agents.
- MCP server hardening:
  - The consent page shows where tokens go.
  - Every id is validated; a customer can have at most 3 agents.
  - Per-customer and global quota caps, with IPv6-aware lockouts.
  - Expired orders are cancelled every 5 minutes (Cron).
  - Duplicate orders are impossible.
  - Messages only go to kitchens you really ordered from (5 a day per kitchen).
  - Daily limits follow the Dhaka day.
- Firestore rules: sender last 4 digits, the 30-min grace, refund rules and
  stricter chat creation. **Re-paste the rules in Firebase Console** before
  releasing.

## [1.4.0] - 2026-11-19

### Added
- **AI agents can order for you (MCP phase B).** Your own AI agent (Claude,
  ChatGPT...) can now see your orders, chats, notifications and points,
  prepare and place orders, and message kitchens you've ordered from.
  - Every agent order shows up under **Orders → AI agent orders**. Tap
    **Confirm** within 15 minutes, then pay in advance: bKash/Nagad **Send
    Money** to TiffinBox's number and type the TrxID (or tell your agent).
    **No cash on delivery** for agent orders.
  - TiffinBox checks the payment, then the order goes to the kitchen.
  - Messages your agent sends are marked "🤖 Sent via AI agent" in the chat.
  - **Coupons:** your agent can find the coupons you can use right now (and
    which kitchen offers them), tells you the best one for your order, and
    applies it if you agree - with exactly the same rules as Checkout.
  - Connected before this version? Disconnect and connect your agent again
    to allow ordering.
- New Firestore rules: agent order states, `payment_txn_ids`. **Re-paste the
  rules in Firebase Console** before releasing.

## [1.3.0] - 2026-11-19

### Added
- **AI Agent (MCP), phase A:** customers can connect their own AI agent
  (Claude, ChatGPT or another MCP client) from Profile → **AI Agent (MCP)**.
  The agent can search kitchens, read menus and check delivery fees. It signs
  in with a one-time 8-letter code from the app; no password is typed on the
  web. Ordering through an agent comes in phase B.
  - New `mcp-server/` (Cloudflare Worker, free plan).
  - admin-web: an on/off switch, the server address and a daily read budget in
    App Settings; per-user Disconnect and Block in User Details.
  - New Firestore rules: `mcp_pairing`, `mcp_blocks`,
    `users/{uid}/agent_connections`. Re-paste the rules in Firebase Console.

## [1.2.1] - 2026-11-18

### Changed
- **Release APKs are now signed with TiffinBox's permanent release key**
  (stored as GitHub secrets), instead of a new temporary debug key on every
  build. Its fingerprint is registered in Firebase, so **"Continue with
  Google" now works in the APK from the Releases page**, and future versions
  install as normal updates on top of this one.

### Upgrade note
- Coming from **v1.2.0**: uninstall v1.2.0 once before installing v1.2.1
  (v1.2.0 was signed with a temporary key, so Android won't update over it).
  From v1.2.1 onwards, updates install directly.

### Fixed
- Android CI no longer fails before the build starts (the SDK setup step
  tried to install a package Google has removed). PR checks run once per
  pull request instead of twice.

## [1.2.0] - 2026-11-18

First tagged release. Fixes from the tester feedback round.

### Fixed
- **Login:** the password field now has a show/hide (eye) button, also on
  Change Password.
- **Saved passwords:** email and password fields are tagged for autofill, and
  after a successful login or sign-up the phone offers to save the password,
  so it can be filled in next time.
- **Chef stays a chef on reopen:** if the role couldn't be read from the server
  at start-up (slow or no internet), the app opened the customer home. It now
  uses the role last seen on the phone.
- **Chef "Continue with Google":** a Google account already registered as a
  customer used to open the customer home without saying why. It now explains
  which role the account belongs to. A network error no longer treats an
  existing account as a brand-new sign-up.
- **Back button from Profile pages:** going back from Settings, Edit Profile
  and other screens opened from a tab now returns to that tab instead of Home.
  The system back button on any other tab goes to Home first.
- **Kitchen search** now searches all kitchens by default ("Nearby" is
  optional), because map/location features are not complete yet.
- **Chat button:** the always-on green dot is replaced by a red count of
  unread messages. Chat lists and the chef dashboard show unread counts too.
- **Buttons hidden behind the phone's navigation bar:** the bottom bars on
  Meal Details, Cart, Checkout and Chat, plus the login, sign-up, location,
  order tracking, review and chef dashboard screens, now stay above the
  system back/home buttons and the keyboard.
- The Notifications list now always shows the newest 100 items.

### Added
- **Order notifications on the phone:** customers get a notification when an
  order is placed, accepted, cooking, on the way and delivered. Chefs get one
  for each new order. This works while the app is open or in the background.
- **Chef order progress (no rider needed):** an accepted order now moves to
  "Active orders" on the chef dashboard. The chef takes it through
  Start cooking, Send out for delivery and Delivered. For cash-on-delivery
  orders the chef is reminded to collect the cash. Before this, an order got
  stuck once accepted.
- **Favourite food:** a heart on every dish (meal cards and Meal Details).
  Favourites has two tabs, **Food** and **Kitchens**. Favourites are now
  saved to the account and kept after the app restarts.
- **Release system:** version lives in `version.properties`, and a
  `CHANGELOG.md`. A GitHub Actions workflow builds the APK and publishes a
  GitHub Release for every `v*` tag. Another workflow builds and tests every
  pull request.

## [0.1.0]

Development builds before tagged releases (pull requests #1-#38).
