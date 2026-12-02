# TiffinBox — Project Memory & In-Progress Plan

This file is the durable cross-session memory for this project. Read it
first in any new session before making changes. Update it whenever the
plan below changes or a phase completes.

## What TiffinBox is

A Bangladeshi home-chef food marketplace with three codebases/surfaces in
one repo (`ratul-hossen/tiffinbox`):
- `app/` — Android app (Kotlin + Jetpack Compose + Firebase), for
  customers and chefs.
- `admin-web/` — React + Vite + TS + Tailwind admin panel (Firebase client
  SDK), deployed to Vercel at tiffinbox-admin.vercel.app.
- A planned, separate **delivery-partner app** (not yet built) — see
  "Delivery system" below.

Firebase project: `tiffinbox-2cb8b`, on the **free Spark plan**. The
project owner has repeatedly and explicitly declined to add a Google
Cloud / Firebase billing account (Blaze plan). **Every feature must work
without Firebase Storage, Cloud Functions, or Google Maps Platform**
unless the owner explicitly says otherwise in a given conversation. See
"Known billing constraint" below for the established workarounds.

## How to talk to the owner (important, don't skip)

- **In the Claude app / web chat:** reply in **Bengali script (বাংলা)**,
  keeping technical English terms in English (PR, commit, build, Firestore,
  Menu Manager, etc.).
- **In the terminal (Claude Code CLI):** reply in **plain English only**.
- **Never write Banglish** (Bengali words in Latin letters, e.g. "ami
  korchi") anywhere.

## Git workflow (important, don't skip)

- Develop on `claude/great-cray-r5ziwz`, push there.
- **Never merge to `main` yourself.** Open a PR; the repo owner clicks
  "Merge pull request" on GitHub themselves, so the merge is attributed to
  their own GitHub account for their contribution graph.
- If that branch's PR has already been merged and you have new work,
  follow the repo's standard instructions for restarting a branch after a
  merged PR (see the session's own system prompt / CONTRIBUTING-style
  guidance) rather than stacking commits silently on an already-merged
  branch history.

## Known billing constraint — the single most important recurring decision

Firebase Storage, Cloud Functions (2nd gen), and Google Maps Platform all
require the paid Blaze plan (a Google Cloud billing account on file,
i.e. a credit card). The owner has said no to this multiple times. The
established free-tier workarounds, already built and proven in this
codebase:

- **Image uploads (payment screenshots, kitchen photos, food photos):**
  compress client-side (see `app/src/main/java/.../util/ImageCompressor.kt`)
  and store as a base64 string directly on the Firestore document. Works
  because Firestore documents allow up to 1 MiB; a resized/compressed JPEG
  comfortably fits. Already used for bKash payment screenshots
  (`bkashScreenshotBase64` on `orders/{orderId}`). **Reuse this exact
  pattern for kitchen photos and food item photos** — do not reach for
  Firebase Storage.
- **Location / "nearby chefs":** plain Android location APIs
  (`FusedLocationProviderClient`, free Play Services) + the device's
  built-in `Geocoder` (free, on-device) + a pure-math Haversine distance
  calculation (`app/src/main/java/.../util/GeoUtils.kt`). No Google Maps
  SDK, no API key, no billing. There is a **map view** using
  **osmdroid 6.1.20** + OpenStreetMap tiles (free, no API key, no billing):
  `ChefMapScreen.kt` shows the user's position, a `NEARBY_RADIUS_KM` circle
  polygon and a marker for each nearby chef — tap opens their profile. The
  distance numbers / sorted lists continue to work alongside it. If the owner
  ever says yes to Maps billing, replace the osmdroid `MapView` with a
  Google Maps `GoogleMap` composable; the lat/lng Firestore fields are the same.
- **Video posts (chef video content) — NEW, not yet built:** true video
  file upload needs Firebase Storage (Blaze). The free-tier approach
  decided unilaterally this session (owner's instructions explicitly
  authorize "take a better approach yourself" when there's a cost
  problem): chefs paste an **external video link** (YouTube/Facebook/Google
  Drive share link) rather than uploading a file. The app stores the URL
  string and opens it externally (or embeds a WebView/YouTube player) —
  zero storage cost. If the owner wants true native upload/hosting later,
  that requires Blaze and should be confirmed explicitly first.
- **Delivery-partner accounts:** admin-web creates them via a **secondary
  Firebase App instance** (`admin-web/src/firebase.ts` → `secondaryAuth`)
  so account creation doesn't need a Cloud Function and doesn't hijack the
  admin's own session. No self-signup for delivery partners, by design.

**Rule of thumb for all future features:** before reaching for Storage,
Cloud Functions, or Maps, check whether the base64-in-Firestore /
on-device / link-paste pattern above already solves it for free. If a
feature genuinely cannot be done without Blaze, stop and ask the owner
explicitly — don't silently add a billing dependency.

## Already-built features (as of this plan being written)

Everything below is implemented, committed, and either merged to `main`
or sitting in an open PR on `claude/great-cray-r5ziwz`:

- Full customer + chef Android app: browse chefs/meals, cart, checkout,
  order tracking (real Firestore-backed, not a fake timer), reviews,
  favorites, subscriptions (weekly/monthly plans), chef dashboard with
  real earnings/forecast charts (Vico), chef menu manager.
- Firebase Auth (email/password + Google Sign-In via Credential Manager).
  **Email verification is enforced** (2026-10-16, free on Spark):
  `EmailVerificationScreen` (route `email_verification/{role}/{next}`)
  blocks an unverified email/password account after signup (next =
  location setup), on login and on app reopen (Splash reloads the user
  first) until the emailed link is clicked; resend + logout buttons.
  `FirebaseAuthRepository.needsEmailVerification()` exempts Google
  accounts and demo chefs' fake `@tiffinbox.app` emails.
- **No fake sample data shown to real users** (2026-10-16): Home, Chef
  list, Search, Favorites, Orders and Menu Manager start empty and show
  only Firestore data (previously they fell back to `SampleData` chefs/
  meals/orders whenever Firestore was empty, so a brand-new account saw 3
  fake orders). `SampleData.categories` (static filter chips) is still
  used. The old Profile "Developer: Send sample data" button
  (`FirestoreSeedRepository`) was removed - admin-web's "Seed demo chefs"
  replaces it. **No SMS OTP** - it was
  built once (Firebase Phone Auth) but removed 2026-10-16 on the owner's
  explicit instruction: Phone Auth SMS needs the paid Blaze plan (Spark
  can only use Console "test numbers"), which violates the free-only rule.
  Don't re-add it unless the owner explicitly opts into Blaze.
- Signup contact rules (both signup paths, shared validator
  `ui/screens/auth/SignupContactValidation.kt`): phone number + WhatsApp
  number mandatory for both roles (BD-format checked, stored as
  `phoneNumber`/`whatsappNumber` on `users/{uid}` and, for chefs,
  `chefs/{uid}`); chefs must also give **at least one of bKash or Nagad**.
  Numbers aren't SMS-verified - chefs are still gated by admin approval,
  and admin-web shows these numbers on Chefs cards / Users table so the
  admin can check them before approving. Collected via `CompleteGoogleProfileScreen`
  for Google sign-ups (mirrors the email/password signup form fields).
- **Mandatory location setup** right after signup for both roles
  (`LocationSetupScreen`): GPS auto-detect or manual address →
  on-device Geocoder. Chef location is required ("verified location"
  requirement). Home screen and the full chef list compute real haversine
  distances and filter to the chef's ~3km `NEARBY_RADIUS_KM` radius once a
  customer has a saved location.
- **Chef admin-approval workflow:** the existing `isVerified` boolean
  field on `chefs/{uid}` (already toggleable in admin-web's Chefs page,
  now labeled "Approved"/"Pending approval") gates everything — an
  unverified chef's own dashboard shows a waiting-for-approval screen
  instead of the real one, and unverified chefs are filtered out of every
  customer-facing listing (`FirestoreCatalogRepository.getChefs()`).
- **bKash payment at checkout:** mandatory transaction ID + a payment
  screenshot (compressed, base64-in-Firestore, see billing section above)
  before an order can be placed with that method. Chef dashboard shows an
  in-app image-preview dialog; admin-web shows it inline in the order
  detail drawer.
- **WhatsApp-style chat:** a green chat button on Home (next to cart) →
  customer-side chat inbox (`CustomerChatListScreen`, mirrors the
  chef-side one) → redesigned chat thread (tinted wallpaper, tailed
  bubbles, per-message timestamps, pill input + circular send button).
- **Delivery-system groundwork (not the full delivery app yet):** a chef
  can set `deliveryMode` to `"self"` or `"tiffinbox"` from their dashboard
  (shown as a "🛵 TiffinBox Delivery" badge to customers on chef
  cards/detail). Orders record `deliveryHandledBy` and an (unassigned)
  `deliveryPartnerId`. admin-web has a **Delivery Partners** page that
  creates admin-provisioned accounts in a new `delivery_partners`
  Firestore collection (see billing section — secondary Firebase App
  instance trick). `firestore.rules` already has a `delivery_partners`
  match block and lets an assigned delivery partner read/update their
  order. **The actual delivery-partner Android app (job list,
  accept/decline, live location, navigation) does not exist yet** — that's
  the single largest remaining piece of unbuilt work in the whole project.
  **Delivery Option + TiffinBox Delivery subscription (2026-10-16, owner
  decision):** every kitchen is on **Self Delivery by default**. Chef's
  kitchen settings → **Delivery Option** (`DeliveryOptionScreen`, route
  `delivery_option`; reached from the dashboard's Delivery summary card
  "Change" and Edit Profile's kitchen section) shows two cards like the
  reference design: Self Delivery and "TiffinBox Delivery Service". The
  latter needs an application (`DeliveryApplicationScreen`, route
  `delivery_application` → `delivery_applications/{chefUid}`: contact,
  pickup address, ~orders/day, radius, meal slots, note). admin-web
  **Delivery Applications** page (tabs Waiting / Active / Ended): **Accept
  request** with an agreement length (1/3/6/12 months) → app doc
  `status: "approved"`, `validUntil`; chef doc `deliveryMode: "tiffinbox"`,
  `deliveryUntil` → customers see the "🛵 TiffinBox Delivery" badge.
  **Renew** extends from the current end; **Cancel subscription** ends it
  now; Reject / Back to waiting. While an agreement runs the chef can
  switch Self ↔ TiffinBox in Delivery Option. **When it ends it falls back
  to Self automatically:** `FirestoreCatalogRepository.toChefUi()` treats
  a past `deliveryUntil` as "self" (badge gone instantly for everyone), and
  the first client to notice (chef app `syncExpiry()` or the admin page)
  records `status: "expired"`, writes `deliveryMode: "self"` and notifies
  the chef - no Cloud Functions. Chef can re-apply after rejected /
  cancelled / expired. Rules: `deliveryUntil` is admin-only
  (`chefLockedFields`), `chefDeliveryModeAllowed()` requires an approved,
  unexpired application. The actual delivery operation (partner app,
  assignment) is still manual / not built - phase 7.
- admin-web: Dashboard, Chefs, Meals, Users, Orders, Reviews,
  Subscriptions, Activity Log, Chats, Delivery Partners, Admins (with a
  super-admin tier) pages — all built and deployed.

## Current task: Visual redesign toward the "Feathers" reference mockups

On 2026-10-18ish the owner shared a set of reference UI screenshots (a
different, more polished food-delivery app concept, labeled "this
screenshot is TiffinBox's previous/original idea") and asked for the
**whole app** to be restyled and extended to match, "sob ekbar e" (all at
once). Given honest scope, this is being done incrementally with this
file as the tracker — do not promise a single-pass full redesign to the
owner; work through the phases below and update this file as each lands.

**Color theme — the one explicit, unambiguous instruction:** change the
app's color theme to a **black + white + red combination**, and make it
**user-selectable** (a theme picker in Settings), not just a hardcoded
swap. The reference screenshots themselves are green/orange — the owner
is not asking to copy their color, just their general polish/layout; the
black+white+red request is a separate, explicit instruction to follow
literally.

**Reference screenshots show (for context, not literal pixel targets):**
- A 3-step stepper onboarding for chef signup (Personal Info → Kitchen
  Info → Location), collecting: kitchen name, kitchen type (dropdown:
  Home Kitchen/etc.), years of experience, a kitchen photo, then a
  location/delivery-radius step with a map + circular radius overlay and a
  radius slider (5km etc.).
- A role-select screen with **three** roles: Seller, Buyer, **and
  Delivery Man** shown side by side. **Do not copy this as a public
  self-signup Delivery Man role** — the owner's own, more recent,
  explicit instruction earlier this same project (and already built) is
  that delivery-partner accounts are admin-provisioned only, via a
  separate app, with no public self-signup. Reconcile in favor of the
  already-built, more recent instruction.
- Food/package management: a food item form (photo, name, description,
  price, meal type Lunch/Dinner/Both), and a "package" concept (7/10/15/30
  day subscription-style bundles with a meal type and daily capacity) —
  TiffinBox already has a simpler weekly/monthly subscription model
  (`FirestoreSubscriptionRepository.kt`); extending it to match 7/10/15/30
  day increments + daily capacity is a reasonable, scoped enhancement, not
  a rebuild.
- Chef dashboard stat tiles (today's orders/earnings), order
  accept/reject cards, order detail with a vertical status timeline,
  earnings with daily/weekly/monthly tabs and a bar chart (TiffinBox
  already has most of this via `EarningsChart`/Vico).
- Customer-side: nearby sellers list with distance + availability badges,
  a seller profile with packages vs. daily menu tabs, order payment method
  selection (bKash/Nagad/Card/COD — TiffinBox already has bKash + COD),
  order tracking with a live-location "view map" link (groundwork only,
  per the no-maps-billing constraint — a real embedded live map needs
  Blaze).
- Real **food/kitchen photos** throughout instead of the current emoji
  placeholders (`chef.emoji`, meal emoji) — this is a genuine, valuable,
  scoped piece of work: swap to the base64-in-Firestore image pattern.
- A **video posts** feature for chefs ("video add korte parbe, post korte
  parbe") — new feature, not in the reference screenshots at all but
  asked for directly in chat. Build as a link-paste field (see billing
  section), not a native upload, unless told otherwise.

### Phased plan (update statuses here as work lands)

1. **[x] Theme system — DONE.** `ThemePreferences` (SharedPreferences-backed,
   `ui/theme/ThemePreferences.kt`), `ThemePalette.BLACK_RED` (new default)
   and `.CLASSIC_GREEN` in `ui/theme/Color.kt`/`Theme.kt`, a real
   `SettingsScreen` (`ui/screens/settings/SettingsScreen.kt`) wired from
   Profile's "Settings" menu item → `Routes.SETTINGS`, `MainActivity`
   calls `ThemePreferences.init(this)` before `setContent`. Every other
   screen already reads `MaterialTheme.colorScheme.*` rather than hardcoded
   colors, so they automatically follow whichever palette is selected —
   no per-screen changes were needed for this step.
2. **[x] Kitchen/food photo uploads — DONE.** `ChefUi.photoBase64` and
   `MealUi.photoBase64` (`data/model/UiModels.kt`), read/written via
   `FirestoreCatalogRepository`/`FirestoreChefRepository.updatePhoto()`/
   `FirestoreMealRepository.addMeal()`. A reusable `Base64Thumbnail`
   composable (`ui/components/Base64Thumbnail.kt`) decodes the base64 and
   falls back to the emoji when blank — used in `ChefCard`,
   `ChefDetailScreen`, `MealCard`, and the `MenuManagerScreen` meal list.
   Photo pickers (`ActivityResultContracts.PickVisualMedia` +
   `ImageCompressor.compressToBase64`) are wired into
   `MenuManagerScreen`'s add-meal dialog (food photo) and
   `ChefDashboardScreen` (kitchen photo, its own Card above the
   availability toggle). Not yet done: a kitchen-photo step inside the
   chef *signup* flow itself — that's folded into step 4
   (onboarding restructuring) below, not a gap in this step.
3. **[x] Chef video posts — DONE.** `ChefUi.videos: List<ChefVideoUi>`
   (`{url, caption, postedAt}`), appended via
   `FirestoreChefRepository.addVideo()` (`FieldValue.arrayUnion`, no
   sub-collection needed). `ChefDashboardScreen` has a "Post a video" card
   (URL + caption fields, Post button, list of the chef's own posted
   videos). `ChefDetailScreen` shows a public "Videos" section — tapping
   an entry opens the link externally via `Intent.ACTION_VIEW` (no
   embedded WebView; simplest option, per the plan).
4. **[x] Onboarding/signup visual restructuring (task #64) — DONE.** — restructure
   the existing single-screen chef signup form (`LoginScreen.kt` signup
   mode) into a 3-step stepper: **Step 1 Personal Info** (name, email,
   password) → **Step 2 Kitchen Info** (kitchen name, new `kitchenType`
   dropdown e.g. Home Kitchen/Cloud Kitchen/Restaurant, new
   `yearsOfExperience`, WhatsApp number) → **Step 3 Confirm** (bKash
   number required, Nagad number optional) → submit goes through the
   existing location-setup step (the OTP step was removed later, 2026-10-16) unchanged (not
   duplicating `LocationSetupScreen`; the reference's in-stepper map step
   is *this app's* separate mandatory LocationSetupScreen right after, not
   a 4th stepper step — same outcome, reuses existing code). New fields
   (`kitchenType`, `yearsOfExperience`) added to `ChefUi` +
   `FirestoreChefRepository.createChefProfile` + mirrored into
   `CompleteGoogleProfileScreen` (Google sign-up path) for parity, per the
   fix already applied for WhatsApp/bKash/location in that path. Customer
   signup stays single-screen (reference emphasizes multi-step for Seller
   only).
5. **[x] Package system enhancement (task #63) — DONE.** — `SubscriptionPlan`
   gets day-count-based entries (`DAYS_7`, `DAYS_10`, `DAYS_15`,
   `DAYS_30`) alongside the legacy `WEEKLY`/`MONTHLY` (kept, never
   removed — existing subscribers' stored plan name must keep resolving).
   `SubscribeScreen` adds a Lunch/Dinner/Both meal-type chip row next to
   the existing meals-per-week stepper, matching the reference's "Package
   Details" screen (Package Type day-count, Meal Type). The reference's
   separate "Daily Capacity" field is **not** duplicated as new state —
   `MealUi.availableQuantity` (already built) already is each meal's daily
   capacity; re-use it rather than adding a second, parallel capacity
   number that could drift out of sync.
6. **[x] General visual polish pass — DONE.** Extracted a shared
   `StatTile` composable (`ui/components/StatTile.kt`) from what was a
   private `EarningStat` in `ChefDashboardScreen.kt`, and used it in both
   places. `OrdersScreen` (customer order history) — which was silently
   showing `SampleData.pastOrders` forever and never real orders — now
   fetches real data via a new `FirestoreOrderRepository.getMyOrders()`,
   shows a Total Orders/Total Spent stat-tile row at the top, and replaced
   the old binary "Delivered or not" badge with a `MiniProgressTimeline`
   (small dot-and-line stepper matching `OrderTrackingScreen`'s visual
   language) for any order still in progress; Delivered/Cancelled keep a
   badge, now correctly color-coded (Cancelled was previously drawn with
   the same tone as "in progress" — a real bug, not just cosmetic).
7. **[ ] (Much larger, separate effort, not in this redesign pass) The
   actual delivery-partner Android app** — tracked here only as a
   pointer, see "Delivery system groundwork" above. Do not start this
   inside the same pass as the visual redesign; it's a distinct project.

### New items added after owner reviewed the reference screenshots a second time (2026-10-15)

Owner asked for a single reconciled plan covering done work + phases
4–6 + these additional screens spotted in the reference images that
weren't in the original phase list. Tracked as tasks #62–67 (see task
list), all free-tier:

- **[x] Nagad payment (task #62) — DONE.** `CheckoutScreen`'s
  `PaymentMethod.NAGAD` is now `available = true`, using the same manual-
  proof flow as bKash (transaction ID + screenshot). Ended up *better*
  than originally planned: rather than reusing bKash-named fields, the
  order's proof fields were generalized to `paymentTransactionId`/
  `paymentScreenshotBase64` (app + admin-web `OrderDetail.tsx`), so the
  label shown is correct for whichever method was actually used. Added
  `nagadNumber` on the chef doc alongside `bkashNumber`. **Card stays
  "coming soon"** — real card processing needs a paid merchant gateway
  (SSLCommerz/Stripe/etc.), out of scope for the free-tier constraint;
  an honest limitation, not an oversight.
- **[x] Settings sub-pages (task #65) — DONE.** Change Password
  (functional, `FirebaseAuthRepository.changePassword()` — reauthenticate
  + `updatePassword`; `hasPasswordProvider` guards Google-only accounts),
  Payment Methods, Help & Support, Terms & Conditions, Privacy Policy
  (the last three static — Terms/Privacy explicitly labeled early-stage
  placeholders, not legal advice). Wired from `SettingsScreen` and from
  `ProfileScreen`'s previously-dead "Payment Method"/"Notifications" menu
  items.
- **[x] In-app Notifications screen (task #66) — DONE.** A
  `notifications/{uid}/items` Firestore subcollection
  (`FirestoreNotificationRepository.kt`, free — no Cloud Functions,
  written directly by the client at the moment each event happens: order
  placed, order status change by the chef, chef-approval granted via
  admin-web), read by `NotificationsScreen`. In addition to the existing
  FCM push (`NotificationHelper.kt`), not a replacement. Wired from
  ProfileScreen (customer) and a new bell icon on ChefDashboardScreen's
  header (chef). `firestore.rules` documents why writes are deliberately
  cross-user here (no Cloud Function to broker it).
- **[~] Self Service + Hire Delivery Man (task #67) — REMOVED 2026-10-16**
  on the owner's instruction: a customer-side point-to-point delivery
  request made no sense ("eita to chef side e thaker kotha"). Replaced by
  the chef-side **TiffinBox Delivery application** (see "Delivery
  applications" below). The old `self_service_requests` collection, screens,
  repo and admin page are gone.

### Explicit owner delegation on this task

The owner said, in their own words (paraphrased from Bengali): make all
of this match, mix it all together, and if there's any problem with an
approach, take a better one yourself — i.e. implementation-detail
judgment calls are pre-authorized. This does **not** extend to taking on
new Blaze/billing costs (that pattern has been asked and declined
multiple times already — always use the free-tier equivalents above) or
to silently dropping the admin-provisioned-only delivery-partner design
in favor of the reference screenshots' public self-signup role.

## admin-web Chef Approvals page (2026-10-16)

Sidebar "Chef Approvals" (Catalog group, red pending-count pill) →
`ChefApprovalsPage.tsx`: tabs "Waiting for review" / "Rejected"; each card
shows kitchen photo, name/owner, kitchen type, experience, menu-item count,
photo/location checks, bio, phone/WhatsApp/bKash/Nagad, a Google Maps link
to the saved lat/lng, and **WhatsApp + Gmail buttons for contacting the
chef manually** (owner explicitly said: no in-app messaging to chefs -
follow-ups happen by hand over WhatsApp/email). Actions: Approve, Reject
(confirm), and "Back to waiting" on rejected ones. All writes go through
`lib/chefApproval.ts` `setChefApproval()` (also used by ChefsPage's
Approved toggle): sets `isVerified` + `approvalStatus`
("pending"/"approved"/"rejected") + `approvalUpdatedAt`; approval also
drops an in-app notification. Android reads `approvalStatus`
(`ChefUi.approvalStatus`) to show a "not approved" message instead of the
waiting message on `ChefDashboardScreen`.

## Visual refresh: 5 themes, gradient buttons, Apple-style polish (2026-10-16)

Owner (frustrated the app still looked "basic/boring", wanted Apple-smooth,
colorful, image-rich, multiple user-selectable themes, new buttons):
- **Themes** (`ui/theme/`): `ThemePalette` = BLACK_RED (default),
  SUNSET_ORANGE, OCEAN_BLUE, CLASSIC_GREEN, DYNAMIC (Material You wallpaper
  colors on Android 12+, falls back to Black&Red). Separate `ThemeMode`
  SYSTEM/LIGHT/DARK. Both persisted in `ThemePreferences`. Each palette is a
  `BrandColors` (Color.kt) on shared iOS-style neutrals; its two gradient
  colors are exposed via `LocalBrandGradient` / `brandGradient()`.
  Never rename enum entries (persisted by name).
- **`TiffinButton`** (`ui/components/TiffinButton.kt`): gradient pill +
  colored glow + springy press - a drop-in for Material `Button(onClick,
  modifier, enabled) {}`; every screen's primary `Button` was switched to it.
- Home: gradient header (location/greeting/profile/search), hero banner
  photo `res/drawable-nodpi/hero_food.jpg` (placeholder - owner may replace
  it with a Nano Banana-generated image; keep the same filename), round
  emoji category tiles, animated reveal, empty state. Settings: swatch-card
  theme picker + segmented mode picker. Bottom bar: rounded floating
  surface with tinted active pill. Cards: bigger images, softer shadows,
  larger radii (Shape.kt).

## Rules hardening, order expiry/cancel, addresses, review photos, category filter, revenue, coupons (2026-10-16)

- **firestore.rules** (owner must re-paste into Console): chefs can't
  touch `isVerified`/`approvalStatus`/`approvalUpdatedAt`/`isDemo`/`userId`
  and must be created unapproved (except admin-seeded demo chefs on
  `demo.*@tiffinbox.app`); users can't change their own `role`; order
  updates are field-scoped (customer may only cancel while "Placed"; chef
  only status/cancel fields; delivery partner only status); new `coupons`
  block.
- **12h auto-cancel** (`FirestoreOrderRepository.ORDER_ACCEPT_TIMEOUT_MS`):
  no Cloud Functions, so whichever client reads a still-"Placed" order older
  than 12h (customer Orders, chef dashboard, admin-web OrdersPage) flips it
  to Cancelled with `cancelReason: "auto_expired"` and notifies the customer.
  **Customer cancel**: `cancelOrderByCustomer()` (transaction, only while
  Placed) via a button on OrdersScreen; notifies the chef.
- **Saved addresses**: up to 2 (`MAX_SAVED_ADDRESSES`) in
  `users/{uid}.savedAddresses` + `defaultAddressIndex`; default mirrored to
  top-level address/lat/lng. UI `ui/screens/profile/SavedAddressesSection.kt`
  on Edit Profile (customers; chefs keep the single kitchen location card);
  Checkout shows them as chips and pre-fills the default.
- **Review photos**: optional `photoBase64` on reviews (ReviewScreen picker);
  ChefDetailScreen now lists reviews (it never showed them before);
  admin-web ReviewsPage shows the photo.
- **Home category filter**: tapping a category tile shows that category's
  meals and filters chef rows to chefs having such meals. MenuManager's
  add-meal dialog now has a category picker (it used to hardcode "Lunch").
- **admin-web Revenue page** (`RevenuePage.tsx`, Overview group): range
  7/30/90/all, daily/monthly bars with hover, sales / platform earnings
  (platformFee+deliveryFee) / avg order / coupon discounts / cancelled,
  top-10 chefs table. Cancelled orders excluded from sales.
- **Coupons**: `coupons/{CODE}` (doc id = uppercase code). Fields:
  discountType percent|flat, value, minOrder, maxDiscount, chefId (""=all
  kitchens, admin only), createdBy admin|chef, validFrom/validUntil,
  isActive, usedCount, maxUses, cancelledByAdmin. admin-web `CouponsPage.tsx`
  (create global/per-chef with datetime validity, cancel/reactivate/delete
  any incl. chefs'); app `ChefCouponsScreen` (tag icon on chef dashboard;
  validity in hours/days; pause/resume own; can't revive admin-cancelled);
  Checkout "Promo code" field -> `FirestoreCouponRepository.validate()`,
  order stores `couponCode`/`discount`, total already discounted.

## Location fix, WhatsApp-same-as-phone, Edit Profile (2026-10-16)

- **Location detection** (`data/location/LocationRepository.kt`):
  `detectCurrentLocation()` returns `LocationResult` with a
  `LocationFailure` reason (NO_PERMISSION / LOCATION_OFF / NO_FIX). Asks for
  FINE + COARSE together (Android 12+ "approximate" used to count as denied),
  checks the device Location toggle (shows an "Open location settings"
  button), tries a fresh fix (high accuracy, 15s timeout) then the fused
  last-known then any platform provider's last-known. Saves a
  reverse-geocoded readable `address` next to lat/lng on `users/{uid}` /
  `chefs/{uid}`. On an emulator, a location must be set in Extended
  Controls → Location or no fix ever arrives.
- **WhatsApp same as phone:** `ui/components/ContactFields.kt`
  `PhoneAndWhatsappFields` (checkbox ticked by default hides the WhatsApp
  field) + `effectiveWhatsapp()`; used in both signup paths (chef stepper:
  phone + WhatsApp both on step 1 now) and Edit Profile.
- **Edit Profile** (`ui/screens/profile/EditProfileScreen.kt`, route
  `edit_profile`): name, phone/WhatsApp, read-only email, location card with
  "Change location" (route `location_edit/{uid}/{role}` = same
  LocationSetupScreen but pops back); chefs also edit kitchen name +
  bKash/Nagad. Same validator as signup. Reached from Profile (header tap,
  new first menu item, and the previously-dead "Address Management") and
  a pencil icon on ChefDashboard's header. Profile's dead "My Orders" /
  "Favorites" items now switch to those tabs.

## Home location header + admin User Details (2026-10-16)

- Home's gradient-header location pill used to be a **hardcoded string**
  ("Ashulia, Dhaka", resource `home_location`, now removed). It now shows the
  customer's real saved address (`users/{uid}.address`, falling back to an
  on-device reverse geocode of the saved lat/lng, else "Set your location"),
  i.e. the exact point the nearby-chef distances use; tapping it opens Edit
  Profile (saved addresses). Deleting the last saved address now also clears
  the top-level address/lat/lng mirror so Home doesn't keep a stale point.
- admin-web `UserDetail.tsx` (Users → View details) shows everything:
  phone / WhatsApp / email with WhatsApp, Call and Gmail buttons, FCM status,
  order count + spend; customers: current location (the Home one) + every
  saved address with coordinates and a Google Maps link, plus a check that
  the default saved address matches it; chefs: kitchen location (chefs/{uid}),
  approval, delivery mode/until, bKash/Nagad, type, experience, menu size;
  full order list (orders received for chefs).

## Chef photos, Menu Manager, Today's Special (2026-10-16)

- **Photo pipeline** (`util/ImageCompressor.kt`): applies the EXIF rotation
  (camera photos used to show sideways), decodes with `inSampleSize` (no OOM
  on 12MP photos), and centre-crops to a fixed frame - `compressMealPhoto()`
  4:3 / 800px / ~160KB, `compressKitchenPhoto()` 16:9 / 1280px / ~240KB.
  Display uses the same frames (`MEAL_ASPECT` / `KITCHEN_ASPECT`) in
  MealCard, MealDetail (now actually shows the photo - it only showed the
  emoji before), ChefDetail cover and the dashboard. `Base64Thumbnail`
  decodes off the main thread with an LRU cache.
- **Menu Manager rewrite**: add / edit / delete meals, add or change a photo
  on any existing meal straight from the list, availability switch actually
  saved (`isAvailable`, customers no longer see switched-off meals),
  `addMeal()` now returns the real doc id (the list used a fake id before).
  Photos stay optional; meals without one get a "📷 add a photo" nudge.
- Cart rows also show the meal photo (`Base64Thumbnail`, emoji fallback) -
  every meal/chef image spot now goes through the same component.
- **Chef dashboard**: kitchen photo becomes the banner; large 16:9 preview;
  "Available today" switch is now saved; a "Set up your kitchen" checklist
  (kitchen photo, menu, meal photos, today's special, video) - suggestions
  only, hidden once complete.
- **Today's Special**: chef stars up to 2 meals in Menu Manager
  (`meals.specialDate` = today, "yyyy-MM-dd" - lapses at midnight with no
  job). Home's banner is now a swipeable row of today's specials from listed
  chefs (nearest first, real photos, tap opens the meal); with none marked
  it shows the top AI picks with photos as "Today's pick", else the stock
  banner. Specials are badged on MealCard / MealDetail and listed first on
  ChefDetail.

## Points & ranks, delivery ETA, 5-min cancel, animated header (2026-10-16)

From the owner's (and a friend's) feedback + a reference food-app video.
- **TiffinBox Points** (`domain/Rewards.kt`): 1 point per ৳10 of a
  *Delivered* order; 10 points = ৳1 off at checkout (max 20% of the food
  subtotal). The balance is **derived from the customer's own orders**
  (`FirestoreOrderRepository.getMyRewards()`: earned on Delivered minus
  `pointsRedeemed` on non-cancelled orders), never stored as an editable
  number, so it can't be inflated without Cloud Functions; cancelled orders
  refund automatically. Ranks by lifetime points (original anime-flavoured
  titles, no third-party IP): Rookie Eater 0 → Food Ninja 100 (2% off) →
  Snack Pirate 300 (4%) → Flavor Samurai 700 (6%) → Legendary Glutton 1500
  (8% + free delivery), rank discount capped ৳60. Checkout shows rank, the
  "use points" switch and the points this order will earn; orders store
  `pointsRedeemed` / `rankDiscount` (deliveryFee 0 when free). Game-style
  `RewardsScreen` (route `rewards`; Profile menu + the ⚡ points chip in the
  Home header): bouncing rank badge, XP bar, rank ladder, how it works.
- **Delivery ETA**: `Rewards.estimatedDeliveryMinutes(distanceKm)` = 20 min
  prep + 4 min/km + 5, rounded to 5 (haversine kitchen→customer, no Maps).
  Shown at checkout, stored as `estimatedDeliveryMinutes`, shown as "by
  h:mm" on in-progress orders and in admin-web's order drawer.
- **5-minute cancel window**: `CUSTOMER_CANCEL_WINDOW_MS`; Orders shows a
  live countdown on the Cancel button; `cancelOrderByCustomer()` re-checks in
  its transaction and `firestore.rules` enforces it (`cancelReason ==
  "customer"` only < 5.5 min after `placedAt`; `"auto_expired"` only > 12h).
- **Animated Home header** (`ui/components/AnimatedHeader.kt`):
  `shiftingBrandBackground()` drifts through the theme colours (draw-phase
  only) and `FoodOrbit` spins food photos around a central plate, like the
  reference video.
- **Planned art direction (owner, 2026-10-16):** replace the realistic
  "AI-looking" photos with **anime / cartoon** art with a One Piece +
  Naruto *vibe* (pirate-adventure + ninja energy) for a university-student
  audience - but **original characters only**; never use those series'
  characters, logos or names (copyright/trademark; Play Store takedown
  risk). Owner generates the images; keep the same `drawable-nodpi`
  filenames so they drop in.
- **2026-10-16 follow-up:** the owner kept `splash_bg`, `onboarding_1`,
  `role_customer` (realistic) as-is and shared 9 anime images in Drive.
  8 of them depict actual One Piece / Naruto characters or symbols (Luffy,
  Naruto, Hinata, Sakura, Tsunade, Konoha leaf, Straw Hat flag) and were
  **deliberately not added** to the app (IP risk, explained to the owner);
  only the character-free "Steaming Chicken Biryani Feast" replaced
  `hero_food.jpg` (720px, also the FoodOrbit centre). Regenerate the rest
  with original characters before swapping them in.
- **"Dynamic like the video":** `FullBleedPhoto` now does a slow Ken Burns
  zoom/drift by default (`animated = true`, draw-phase only) everywhere it
  is used (splash, role select, login, location, chef banner), and
  `FloatingFoodParticles` (AnimatedHeader.kt) drifts spices / leaves /
  sparkles up over Splash. **Onboarding's 3 cards stay still** (owner: the
  animation looked bad there, "age vlo cilo") - `animated = false`, no
  particles.

## Motion clean-up + Lottie motion graphics (2026-10-16)

Owner: wants "Illustrator / After Effects-style motion graphics, not 3rd-class
animation". Audit found too many always-running effects; principle now:
**motion happens when something happens** (open, success, level-up) or
when something is genuinely in progress - not as a constant background.
- Removed: Splash emoji particles (`FloatingFoodParticles` deleted) and
  splash zoom; the global backdrop blobs (`AnimatedGradientBackground`) are
  now **static**; Ken Burns on chef-pending + delivery-application banners;
  the Rewards badge's endless bounce (now one spring pop).
- Refined: `FullBleedPhoto` zoom is a one-time 2.4s settle (1.08x -> 1x),
  not an infinite drift; `FoodOrbit` steps one slot (900ms ease-in-out),
  holds 2.2s, repeats, and the front slot grows - like the reference video.
- **Lottie** (`com.airbnb.android:lottie-compose:6.6.0`, free, Apache-2.0),
  helper `ui/components/TiffinLottie.kt`. 7 original animations in
  `res/raw/lottie_*.json`, generated by `tools/lottie/make_lottie.py`
  (see its README for where each plays). Splash ripple (once), order-placed
  success dialog in Checkout (navigates on after it ends), Rewards star
  burst (once), Order tracking per stage (hourglass / cooking pot / pin /
  tick), chef waiting-for-approval hourglass, all empty states
  (`PhotoEmptyState(animation = R.raw.lottie_empty_bowl)` by default).
- Still running continuously: only the slow Home header colour shift and
  loading shimmer, plus the "in progress" Lottie loops above.

## Animated gradient backdrop everywhere (2026-10-16)

Owner felt plain white screens looked dull and asked for an animated,
colorful background "everywhere it fits". `ui/components/AnimatedGradientBackground.kt`
draws three large, soft radial-gradient "light blobs" in the current
palette's brand gradient colors (+ tertiary), slowly drifting (18s loop,
draw-phase only, no recomposition). Mounted once at the root in
`MainActivity.TiffinBoxApp()` (replacing the old plain root `Surface`), so
it follows the selected theme and light/dark mode. Every `Scaffold` (except
the WhatsApp-style `ChatScreen`, which keeps its own wallpaper) now has
`containerColor = Color.Transparent` and its `TopAppBar` uses a transparent
container, so the backdrop shows behind all screens; cards stay opaque for
readability. New Scaffold screens should follow the same pattern.

## Real photos across the app (2026-10-16)

Owner generated ~21 images with Nano Banana from prompts written in chat
(shared via a Google Drive folder) and asked for as many images as possible.
All live in `app/src/main/res/drawable-nodpi/` as compressed JPEGs (~1.6MB
total): `splash_bg`, `onboarding_1..3` (full-screen 9:16, dark bottom third
for text), `role_customer`/`role_chef` (3:4 photo cards; role_chef is a crop
of the meal-prep shot), `login_header`, `hero_food` (Home banner),
`chef_dashboard_banner`, `chef_pending`, `location_setup`, `delivery_rider`,
`cat_*` (Home category circles), `empty_*` + `email_verify` (round
empty-state illustrations). Shared helpers in
`ui/components/PhotoComponents.kt`: `FullBleedPhoto` (+ `bottomScrim()`),
`CirclePhoto`, `PhotoEmptyState`. To swap an image, replace the file with
the same name. Two images show real people the owner knows (onboarding_1,
chef_pending) - owner was reminded to get their OK before public release.

## Role Selection redesign (2026-10-16)

`ui/screens/roleselect/RoleSelectionScreen.kt`, design only (owner: no new
text, no language changes): brand logo tile + "TiffinBox" fills the old empty
top; photo cards get a ring/tick selection badge, a brand-gradient border when
chosen, and the other card dims. Motion: one staggered entrance only. Texts
and the `role_customer` photo unchanged.

## Home header + Meal Details full-bleed photo (2026-10-16)

- Home no longer has the shared top bar (MainScreen shows it only on the
  other tabs; Home gets no top padding). Its gradient header runs up behind
  the status bar: row 1 = profile circle, "TiffinBox", chat (green) + cart
  (badge) circles (`HeaderCircleButton`); row 2 = location pill + points chip;
  then greeting + `FoodOrbit` (owner likes it - keep), search.
- Meal Details has no top bar: the 4:3 photo starts at the very top behind
  the status bar with a dark top fade and a floating round back button; the
  Today's Special badge moved to the photo's bottom-left.
- Home header address shows instantly: `HomeAddressCache` (SharedPreferences,
  per uid) seeds it, and a separate LaunchedEffect refreshes it from
  `users/{uid}` right away (it used to wait for meals/coupons/orders/chefs
  to load and stayed "…" if there were no chefs). A failed/offline read
  keeps the cached copy.
- **Recommendations stay within 10 km** (`RECOMMEND_RADIUS_KM`, GeoUtils
  `recommendable()`; owner's choice): Home "Recommended for you", "AI
  Recommended For You", the Today's Special / Today's pick banner and the
  chef list's Recommended sort skip kitchens farther than 10 km once the
  customer has a saved location ("Nearby" stays 3 km). Owner tests from
  Malaysia against Bangladesh kitchens - to test, set a Dhaka address as
  the default saved address.
- **Radius is admin-set (owner, 2026-10-16):** admin-web **App Settings**
  page (`AppSettingsPage.tsx`, System group) writes
  `app_config/settings.recommendRadiusKm` (1-50 km, presets 2/5/10/15,
  logged to the activity log); the app reads it via
  `FirestoreAppConfigRepository.recommendRadiusKm()` (cached per run,
  default 10 km). New rules block `app_config` (read all, write admin).
- **Recommender v2** (`domain/RecommendationEngine.kt`, owner: distance is a
  plus, not everything): 0.25 rating + 0.20 delivery (customers' on-time
  stars) - both Bayesian-smoothed from the public `reviews` collection via
  `FirestoreReviewRepository.getChefReviewStats()` (5-min memory cache) -
  + 0.20 proximity + 0.10 review volume + 0.10 order volume + 0.10 repeat
  orders + 0.05 active offer, x0.7 when not available today. AI meal picks =
  ML score + 0.15 kitchen quality + 0.10 proximity + the existing personal
  boosts. Reading all reviews is fine at this scale; if it grows, have
  admin-web write per-chef aggregates instead.
- **Colours:** the Home header drift and the root backdrop now use only the
  theme's brand pair + a deep shade (no tertiary), so Black & Red stays
  red/black (it used to turn orange / amber-brown).
- **Final recheck fixes:** Home hides "Recommended for you" / "Home Chefs
  Nearby" when they'd be empty and shows the "No chefs yet / will show up
  once they join" empty state when kitchens exist but none is in reach;
  `LightStatusBarIcons()` (ui/components/StatusBarIcons.kt) keeps the status
  bar icons white on Home and Meal Details (both draw behind the status bar;
  in light mode the icons were dark on red/dark).
- **Review follow-ups (owner said do them):** unrated kitchens show a
  "New" badge (`isNewKitchen()` / `NewKitchenBadge()` in ChefCard.kt) on chef
  cards, Chef Detail and Meal Details instead of "0.0 (0)"; Home's AI row
  skips meals already in the banner (`aiListMeals`); Meal Details has a
  "Cooked by" row (kitchen photo, name, rating/New, opens Chef Detail -
  `onChefClick`); content cards get a hairline `cardEdge()` border and the
  backdrop blobs are softer (dark 0.28 / light 0.22) so cards separate.

## UI/UX self-review (2026-10-16)

Owner asked for a professional UI/UX critique of this session's changes and
to keep improving from it: **`docs/UI_UX_REVIEW.md`** is the tracker (issue
ids H/C/M/R/G, status ✅ Fixed / 🕓 Later / ❓ Owner). Fixed so far: Home
header buttons 48dp + orbit 112dp, "See all" as a text link, distances
formatted (`formatDistanceKm`, "2,636 km"), Meal Details read-only info pills,
allergen section hidden when empty, plates-left amber (red at <= 3). Work the
🕓 items in the order listed there; ❓ items need the owner's answer (they
change copy/behaviour). Update the file whenever an item lands.
- **Orbit reuse:** `FoodOrbit`'s ring is now `OrbitRing` (AnimatedHeader.kt,
  angle read only in layout/draw) + `orbitFrontAngle()`. Used once more, in
  RewardsScreen's RankHero: the 5 ranks step from Rookie to the user's rank
  on open, land in front, then pop + star burst, then rest. Rule (owner loves
  the orbit, said don't overdo it): never two orbits on one screen, only where
  the motion means something; rejected spots are listed in the review doc.

## On-device ML: recommendation engine + natural-language search (2026-10)

Owner's explicit ask (paraphrased from Bengali): real AI integration, not an
API call — train real models on a real, famous, well-used food-delivery
dataset, keep it simple (exactly 2 features: a recommendation engine and
natural-language search), document the dataset/models/F1 scores in a
`.docx`, integrate the trained models into the app, and **no external
hosting** — consistent with the project's existing free-tier-only
constraint (see "Known billing constraint" above).

- **Dataset:** Swiggy restaurant dataset (India-wide, real production
  listings from one of the largest food-delivery platforms — the closest
  available analogue to Foodpanda-type data). Kaggle and HuggingFace (the
  usual mirrors) are network-policy-blocked from this project's dev
  environment, so a GitHub mirror of the same dataset was used instead
  (verified identical in structure to the commonly-cited Kaggle
  `ashishjangra27/swiggy-restaurants-dataset`). Full provenance, pinned
  commit hash, and reproduction steps: `ml/data/SOURCE.md`.
- **Model 1 — Recommendation engine:** logistic regression trained on
  price / veg-status / offers / popularity to predict a binary
  "recommended" label (rating ≥ 4.0). Shipped model F1 = 0.668 (a
  gradient-boosting model was also trained as a comparison-only ceiling,
  F1 = 0.789, but is NOT shipped — a tree ensemble can't be reduced to the
  simple on-device arithmetic this project needs). Training script:
  `ml/train_recommend_model.py`. Integrated as a new, additive "✨ AI
  Recommended For You" meal section on `HomeScreen` (deliberately
  separate from the pre-existing chef-level `RecommendationEngine.kt`
  formula, which lacks the price/veg fields this model needs).
- **Model 2 — Natural-language search:** TF-IDF + logistic regression
  trained on restaurant names, with two heads: veg-intent (binary, F1 =
  0.668) and price-tier intent (3-class budget/mid/premium, macro F1 =
  0.418 — reported as-measured, including this modest number, since the
  owner asked for honest documentation, not inflated numbers). Training
  script: `ml/train_search_model.py`. Integrated into `SearchScreen` as a
  **re-ranking** signal only — the existing substring-match filter is
  never overridden or hidden by the model, so a misprediction can only
  reorder results, never make a result the user typed exactly disappear.
- **No external hosting, by design:** both models are small enough to
  export as plain weight JSON (`recommend_model.json` 1KB,
  `search_model.json` 480KB) bundled into `app/src/main/assets/ml/`, with
  scikit-learn's exact TF-IDF/logistic-regression math hand-reimplemented
  as plain Kotlin arithmetic in `app/src/main/java/.../domain/ml/`
  (`MlRecommendModel.kt`, `MlSearchIntentModel.kt`) — no TensorFlow Lite
  runtime, no server, no new Gradle dependency (uses Android's built-in
  `org.json`). Both load once in `MainActivity.onCreate` and fail
  gracefully to a neutral/no-op result if the asset can't be parsed.
- **Full report with dataset/model/F1 details:** `ml/MODEL_REPORT.md` —
  plain Markdown (not `.docx`) so it reads directly on GitHub when
  browsing the `ml/` folder. Training data CSVs and build output
  (`ml/data/*.csv`, `ml/export/`) are gitignored as large/regenerable —
  see `ml/data/SOURCE.md` for exact reproduction steps; the shipped model
  artifacts the app actually reads live in `app/src/main/assets/ml/` and
  **are** committed.
- **2026-10-16 update:** the model's `numOffers` input now gets the real
  count of active coupons usable at each chef
  (`FirestoreCouponRepository.getActiveOfferCounts()`, was a constant 0),
  and Home adds a small rule-based personal boost (+0.15 max for chefs the
  customer ordered from, +0.08 for categories they ordered) from
  `FirestoreOrderRepository.getMyOrderSignals()`. Documented in
  `ml/MODEL_REPORT.md`; F1 scores unchanged (they measure the model alone).
- **Scope note:** this covers exactly the 2 features the owner asked for
  (recommendation + NL search) — not a general ML platform. Don't expand
  it with more trained models without a fresh explicit ask.

## Demo chefs (seed/remove from admin-web, 2026-10)

Owner's ask: replace any old placeholder/junk chef accounts with 5 fresh,
fully-detailed demo chefs (unique names, kitchen details, bios, menus),
clearly marked to real users as demo (not quietly mixed in), skip the
normal approval workflow (demo data doesn't need verifying), and give the
admin panel a one-click way to wipe all of it later.

- **Can't be done from this sandbox directly** — this session has no
  Firebase Admin credential for the live `tiffinbox-2cb8b` project (by
  design; a service-account key is not something to put in this repo or
  sandbox). So this is built as an **admin-web feature the owner clicks
  themselves**, not a one-time script run from here — same reasoning as
  why delivery-partner accounts are created from admin-web via
  `secondaryAuth` rather than a backend script.
- **`admin-web/src/components/ChefsPage.tsx`** now has two buttons above
  the chef grid: **"🌱 Seed 5 demo chefs"** and **"🗑️ Remove all demo
  chefs (N)"**. Seeding is safe to click more than once — a demo chef
  whose fixed email already has a Firebase Auth account is skipped rather
  than duplicated. Removal is a `writeBatch` delete of every
  `chefs`/`meals` doc with `isDemo: true` — nothing else is touched, so a
  real chef or any old non-flagged test account is never affected by this
  button. **If the owner has older junk/test chef accounts from before
  this feature existed (no `isDemo` flag), those aren't matched by this
  button — remove them with ChefsPage's existing per-chef Delete button,
  which already worked before this feature and needed no changes.**
- **Update (2026-10-16): full demo lifecycle, `admin-web/src/lib/demoData.ts`.**
  Seed is idempotent and works again after a removal (an existing demo
  login is signed into and only the missing chef doc + menu are recreated).
  "Remove all demo data" is now a **permanent cascade** (not Recycle Bin):
  demo chef docs, their meals, and every order / review / chat (+messages)
  / coupon / subscription / notification with that `chefId`, their Recycle
  Bin copies, `users/{uid}`, and finally the demo **Auth account itself**
  (signed in on `secondaryAuth` → `deleteUser`, free on Spark). So revenue
  and order stats carry no demo leftovers. Never touches admins,
  `admin_activity_log` (append-only audit trail) or real chefs/customers.
  Needed rule additions: admin `delete` on `orders` (also fixes the
  Cancelled → Recycle Bin move, which had no delete permission), chat
  `messages`, and `notifications/{uid}/items`.
- **`admin-web/src/data/demoChefSeed.ts`** — the fixed seed data: 5 unique
  Bangladeshi home-chef personas (Rashida's Rannaghor / Karim Bhai's
  Biryani House / Ayesha's Daily Tiffin / Nasreen's Village Flavors /
  Chittagong Spice Corner), each with a real bio, specialty tags,
  kitchen type, years of experience, WhatsApp/bKash/Nagad numbers, a
  Dhaka-area lat/lng, realistic ratings/order counts, and 3 menu items
  with name/description/price/category/dietary info. Each demo chef
  account is created via `secondaryAuth` (same pattern as
  `DeliveryPartnersPage.tsx`) since `firestore.rules` only allows
  `chefs/{uid}` creation by the signed-in uid itself.
- **Real photos on 4 of the 5 chefs** — the owner supplied 5 real thali/
  curry photos directly in chat; 4 were a good thematic fit and are
  compressed (JPEG, base64, no `data:` prefix — same format
  `ImageCompressor.kt` produces) into each matching chef's
  `photoBase64` in `demoChefSeed.ts` (Rashida/Karim/Ayesha/Nasreen). The
  5th supplied photo (an American chili bowl) didn't fit any of the 5
  personas' cuisine, so it was deliberately **not** used — forcing a
  mismatched photo onto a Bangladeshi chef profile would look wrong, not
  just filler. Chittagong Spice Corner currently has no photo and falls
  back to its `emoji`, exactly like any other chef/meal that hasn't
  uploaded one. If the owner wants a photo for it (or wants to replace
  any of the 4), the existing upload flow (`ChefDashboardScreen`/
  `MenuManagerScreen`) works on these accounts like any other — sign in
  as that demo chef with the fixed password from `demoChefSeed.ts`.
- **`isVerified: true` at creation** — demo chefs skip the normal
  admin-approval workflow entirely (they're pre-approved since there's no
  real kitchen to verify).
- **`isDemo: true`** on both the chef doc and its meal docs is the only
  new field. It's also read by the Android app
  (`ChefUi.isDemo`, mapped in `FirestoreCatalogRepository.toChefUi()`) to
  show a small "DEMO" badge next to the kitchen name on `ChefCard.kt` and
  `ChefDetailScreen.kt`, so real customers are never misled into thinking
  a demo chef is a real one.

## admin-web redesign: dark/light "portfolio admin" theme (2026-10)

Owner's ask: restyle the whole admin-web panel to match the Apple-style
theme on their own portfolio site (`ratul.world/admin`, screenshots shared
in chat — dark-by-default, grouped sidebar, big page-title headers, stat
tiles with no icons), make it "user friendly" and fully manageable, and
keep both a dark and a light mode (explicit follow-up: "Dark mood and
light mood rakho").

- **Theming mechanism** — `admin-web/src/index.css` defines every
  `apple-*` color as a CSS variable under `:root` (dark, the default) and
  `:root[data-theme="light"]` (the original light palette, preserved
  byte-for-byte so nothing regressed for anyone who prefers it).
  `tailwind.config.js` maps `apple.bg`/`apple.surface`/`apple.text`/
  `apple.secondary`/`apple.blue`/`apple.green`/`apple.amber`/`apple.red`
  through Tailwind's `rgb(var(--x) / <alpha-value>)` pattern (so
  `bg-apple-blue/10`-style opacity modifiers keep working), plus flat
  (non-alpha-modifiable) tokens `apple-border`/`apple-border2`/
  `apple-hover`/`apple-hover2`/`apple-subtle`/`apple-surface2` that
  replace every hardcoded `border-black/5`, `bg-black/10`, `bg-white/70`,
  etc. that used to only make sense in light mode. **No component branches
  on theme** — they just use the same token class names in both modes.
  `admin-web/src/hooks/useTheme.ts` toggles `data-theme` on `<html>` and
  persists the choice to `localStorage` (`tiffinbox-admin-theme`); the
  toggle (sun/moon icon) lives in the sidebar header, next to "TiffinBox /
  Admin panel".
- **Sidebar/shell** (`admin-web/src/App.tsx`) — rebuilt to match the
  portfolio's grouped nav: small uppercase section labels (Overview /
  Catalog / Operations / People / System) above clusters of nav items,
  active item gets a blue pill highlight, bottom-of-sidebar status pill
  ("Writes go live instantly" — this admin's equivalent of the
  portfolio's "Saves go live instantly", since writes here also go
  straight to Firestore with no publish step), a "View repo ↗" link (the
  real GitHub repo — there's no public "site" to link to for an admin
  panel of a mobile app, so this is the honest equivalent), then
  email + Sign out. The page title moved from a slim sticky top bar into
  a large bold `<h1>` + description line at the top of `<main>` itself
  (matching the portfolio's prominent page-intro block); the Dashboard
  tab specifically shows a personalized "Hello, {name}." greeting instead
  of a plain "Dashboard" title. Each page's own now-redundant "X (count)"
  `<h2>` was downgraded to a small `{count} items` caption under the
  shared title, so there's no duplicate heading.
- **`StatCard.tsx`** — simplified to label/huge-number/caption with no
  icon, matching the portfolio's stat-tile style exactly.
- **No Firestore/`firestore.rules` changes needed** — this was a pure
  CSS/presentation change; no new fields, collections, or write paths
  were introduced (the `isDemo` field from the prior session's demo-chef
  work was already covered by the existing `chefs`/`meals` rules).
- Verified visually with Playwright screenshots (dark + light, several
  pages) against a temporarily-mocked `useAdminAuth` (reverted before
  commit — real Firestore reads still require real admin sign-in, which
  this sandbox doesn't have credentials for).

## Build fix: KitchenTypeDropdown.kt `ExposedDropdownMenu` unresolved (2026-10)

Owner hit a local Android Studio build failure: `:app:compileDebugKotlin`
failed with `Unresolved reference 'ExposedDropdownMenu'` in
`ui/components/KitchenTypeDropdown.kt`, plus cascading "errors" reported
in a couple of unrelated files (`HireDeliveryManScreen.kt`,
`StaticInfoScreen.kt`) that don't actually reference
`ExposedDropdownMenu` at all — those were downstream noise, not separate
bugs.

Root cause: this project's `compose-bom` (`2026.08.00`,
`app/build.gradle.kts`) pulls in a Material3 version where the
`ExposedDropdownMenuBoxScope.ExposedDropdownMenu` composable no longer
exists. First attempt swapped to `DropdownMenu` +
`Modifier.exposedDropdownSize()` (the documented replacement) - that
*also* failed to resolve on this version. Final fix: rebuilt the
dropdown from plain `Box` + `DropdownMenu` + a transparent
click-catching overlay (`ui/components/KitchenTypeDropdown.kt`) - the
oldest, most stable Compose/Material3 widgets, not at risk of being
renamed/removed by a BOM bump. No `@OptIn(ExperimentalMaterial3Api)`
needed anymore either.

**Owner then pushed a "Manual Changes" commit directly to `main`**
(bypassing the PR flow, their own repo/prerogative) with a few of their
own IDE-driven import cleanups: added a genuinely-missing
`import androidx.compose.runtime.setValue` to `HireDeliveryManScreen.kt`
(fixes `by remember { mutableStateOf(...) }` there), and removed a
redundant/wrong-package `import androidx.compose.ui.ColumnScope` from
`StaticInfoScreen.kt` (the real `ColumnScope` was already covered by
that file's existing `import androidx.compose.foundation.layout.*`
wildcard) - both fine. But it also **removed
`import androidx.compose.foundation.layout.matchParentSize` from
`KitchenTypeDropdown.kt` while the `.matchParentSize()` call on the
click-overlay `Box` was still there** - almost certainly their IDE's
auto-"optimize imports" misfiring on an extension-function import,
since the call site is still present. Caught and re-added the import in
the very next commit so this didn't silently re-break the build on
`main`.

## Google Sign-In failure diagnostics (2026-10)

Owner hit "Google sign-in failed, please try again" on a fresh/different
machine. This generic message (string `login_google_signin_failed`,
shown in `LoginScreen.kt`'s `submitGoogle()`) is almost always a
**Firebase Console config issue, not a code bug**: either the
`default_web_client_id` resource is missing entirely (meaning
`google-services.json` has no web OAuth client - Google Sign-In isn't
enabled in Firebase Console and/or this build's signing SHA-1 isn't
registered there), or the `CredentialManager.getCredential()` call
itself throws for the same underlying reason. The previous code's
`catch (e: Exception)` swallowed the real exception entirely, making
this hard to diagnose remotely - added `Log.e("GoogleSignIn", ...)` at
both failure points (missing web client id, and the generic catch
block) so the exact exception is visible in Logcat next time, without
changing the user-facing message. The fix for an actual mismatch is
always on the Firebase Console / local-machine side (register the
current SHA-1, re-download `google-services.json`), not something
fixable by changing this repo's code.

## admin-web Recycle Bin (soft delete, 2026-10)

Owner's ask: a Recycle Bin section in admin-web — deleting something
removes it from the app, but it stays in the Recycle Bin until an admin
either restores it or permanently deletes it.

- **`admin-web/src/lib/recycleBin.ts`** — `softDelete(sourceCollection,
  sourceId, data, label)` snapshots the full doc into
  `recycle_bin/{collection}__{id}` (deterministic id, so a given doc never
  produces duplicate trash entries) and then deletes the real doc.
  `restoreFromRecycleBin(entry)` writes the snapshot back to its original
  collection/id and removes the recycle_bin entry.
  `permanentlyDelete(entryId)` just removes the recycle_bin entry — gone
  for good. `buildRecycleBinData`/`recycleBinEntryId` are exported
  separately so a bulk operation (see below) can fold the snapshot write
  and the real delete into one atomic `writeBatch`.
- **Every existing "Delete" button now soft-deletes**: `ChefsPage.tsx`
  (single chef, and the bulk "Remove all demo chefs" button — both now
  batch-write to `recycle_bin` first), `MealsPage.tsx`,
  `ReviewsPage.tsx`, `DeliveryPartnersPage.tsx`, `AdminsPage.tsx`. Every
  confirm() dialog was reworded from "This cannot be undone" to "It'll
  move to the Recycle Bin, not disappear forever" — the old wording would
  now be false.
- **`admin-web/src/components/RecycleBinPage.tsx`** — new page under the
  sidebar's System group (Trash2 icon), lists every `recycle_bin` entry
  (type badge, name, deleted-at, deleted-by-email) with **Restore** and
  **Delete forever** buttons. Restoring an `admins`-type entry is hidden
  for a non-super-admin (matches `firestore.rules`: admin `create` is
  super-admin-only) rather than letting them hit a confusing
  permission-denied error.
- **`firestore.rules` changes** (owner must re-paste into Firebase
  Console — not auto-deployed, see below): added an admin-only
  `recycle_bin/{entryId}` match block, and widened `chefs/{chefId}` and
  `reviews/{reviewId}` `create` to also accept `isAdmin()` (previously
  only the doc's own owner could `create`) — restoring one of these via
  Recycle Bin is a fresh `create` under a different uid (the admin's, not
  the original owner's), so without this an admin's own Restore click
  would fail with the exact "Missing or insufficient permissions" error
  the owner already hit once this session for an unrelated reason (stale
  live rules). **The owner must re-paste the full `firestore.rules`
  content into Firebase Console → Firestore Database → Rules → Publish
  again for Restore to work live** — this file is never auto-synced.
- **Follow-up (owner): "Jakono user k remova kore dwa, jakono order
  cancel kore dwa eigula rakho"** — extended coverage to the two cases
  called out explicitly by name:
  - **`UsersPage.tsx`** now has a "Remove" button (there wasn't one
    before) that soft-deletes a user the same way as every other page.
  - **`OrdersPage.tsx`**'s status dropdown: picking **Cancelled**
    specifically now soft-deletes the order (snapshot to `recycle_bin`,
    then remove from `orders`) instead of just updating its `status`
    field in place — a cancelled order disappears from the active Orders
    list and shows up in the Recycle Bin, restorable like anything else.
    Every other status change is still a plain `updateDoc` (only
    Cancelled is treated as a removal).
  - `firestore.rules`: `orders/{orderId}` `create` now also accepts
    `isAdmin()` (same reasoning as chefs/reviews above — restoring is a
    fresh `create` under the admin's own uid, not the original
    customer's). `users/{userId}` already allowed `isAdmin()` on create,
    so no rule change was needed for user-restore.
  - `subscriptions` still has no delete/cancel-to-bin action — the owner
    didn't ask for that one and admin-web's Subscriptions page has no
    delete button to begin with. Route it through `softDelete()` the
    same way if that's ever added.
- **Chats delete (2026-10-16)** — the Recycle Bin pass had missed
  `ChatsPage.tsx` entirely: it had no delete button at all, so no chat
  thread could ever be removed. Old junk/test conversations (e.g. a
  pre-demo-seed test chef) stayed in the list forever, since "Remove all
  demo data" only cascades chats whose `chefId` is an `isDemo: true` chef.
  Each thread now has a **Delete** button in its header, going through a
  new `softDeleteChat()` in `lib/recycleBin.ts`.
  **Why it isn't just `softDelete("chats", ...)`:** deleting a Firestore
  document does not touch its subcollections, so that would orphan every
  message in `chats/{id}/messages` — invisible but still stored, and
  unreachable once the Recycle Bin entry is purged. `softDeleteChat()`
  snapshots the messages into the entry under a reserved `__messages` key,
  then deletes them with the thread (chunked at Firestore's 500-op
  `writeBatch` limit); `restoreFromRecycleBin()` strips that key back out
  and re-creates the subcollection, so Restore returns the whole
  conversation rather than an empty thread. **No `firestore.rules` change
  was needed** — the existing `chats/{chatId}` block already grants admins
  `write` (create/update/delete) and the `messages` block already allows
  admin `create` + `delete`, which covers both delete and restore.

## Delivery pricing: admin cap, chef's own charge, area surcharges (2026-10-17)

Owner's rule: **the admin fixes a maximum, the chef chooses anything up to it**
(including free). Three layers, all free-tier:

- **App Settings** (`app_config/settings`, admin-web `AppSettingsPage.tsx`)
  holds the platform-wide numbers: `deliveryBaseFee` / `deliveryIncludedKm` /
  `deliveryPerKmFee`, plus `deliveryMaxFee` (global ceiling on a
  self-delivering kitchen, 0 = no cap), `platformFee`, `preOrderMaxPlates`
  and `fewPlatesThreshold`. Those last three used to be hardcoded Kotlin
  constants; they now live in `data/AppConfigStore.kt` (Compose state) and are
  filled by `FirestoreAppConfigRepository`.
- **Per-kitchen cap**: `chefs/{uid}.maxDeliveryFee`, set by the admin in
  `ChefDetail.tsx` ("Delivery charge cap"). It beats the global one. It is in
  `chefLockedFields()`, so a chef cannot raise their own ceiling.
- **Chef's own rates**: `selfDeliveryBaseFee` / `selfDeliveryPerKmFee` /
  `selfDeliveryIncludedKm` on their chef doc, set in `DeliveryOptionScreen`'s
  "Delivery charge" card. Blank = charge exactly what the app would; **0 in
  both fee boxes = free delivery**; the form refuses a base fee above the cap
  and `DeliveryQuotes.quote()` clamps the total anyway.
- **Area surcharges**: `delivery_surcharges/{id}` (admin-web
  `DeliverySurchargesPage.tsx`, Operations group) - a centre point + radius
  (picked on an OpenStreetMap map via `ui/LocationPicker.tsx`, Leaflet, no API
  key), flat ৳ or a multiplier, with an optional start/end time. Applied
  **only to TiffinBox-delivered orders** - when the chef delivers, the fee is
  their income, so TiffinBox doesn't surge on top of it.
- **Every screen quotes the same way**: `DeliveryContext` (`data/DeliveryQuoter.kt`)
  is the rates + global cap + the customer's live area surcharge, loaded once per
  screen; `DeliveryQuoter.quote(chef, distanceKm, context)` is pure, so a list can
  quote each card without a read per card. Home, the chef list and **Favorites**
  used `DeliveryQuotes.quote(distance, appPricing)` instead, so a card showed the
  app's rate even for a kitchen delivering free, and Favorites passed no fee at
  all - fixed 2026-10-17, covered by `app/src/test/.../data/DeliveryQuoterTest.kt`.
- **Config freshness**: `FirestoreAppConfigRepository` caches for
  `CACHE_TTL_MS` (5 min) instead of once per app run, so an admin's change
  reaches a running app without a restart. A failed read keeps the last good
  value rather than snapping back to defaults.
- **One hard ceiling**: `DeliveryQuotes.MAX_FEE` (৳1000) clamps a kitchen's fee
  whatever the admin or chef configured, because App Settings' own maximums
  (৳500 base, ৳100/km, a 50 km radius) multiply out to ৳5500 - above the sanity
  bound in the rules, so such an order would have been refused outright. An
  area surcharge's multiplier is likewise capped at 2 in admin-web.
- **Rules**: `delivery_surcharges` is public-read / admin-write;
  `maxDeliveryFee` is admin-only; `orders` create now also runs
  `orderMoneySane()` - wide bounds on deliveryFee / platformFee / discounts /
  total. It is **not** a recomputation (rules can't do haversine and there are
  no Cloud Functions), just a floor/ceiling so a tampered client can't write a
  negative or absurd total. Bound at ৳3000, comfortably above the ৳2000 the app
  can now produce at most (MAX_FEE doubled by a surcharge).

## Rules tests (2026-10-17)

`firestore-tests/` runs the **real** rules engine (the Firestore emulator) against
`firestore.rules` - 27 cases: every order shape the app actually writes must be
allowed, the tampered ones refused, plus `delivery_surcharges` access and the
`maxDeliveryFee` lock. `cd firestore-tests && npm install && npm test` (needs
Java 11+; the emulator is local and never touches `tiffinbox-2cb8b`). **These
ones have been executed here - 27/27 pass.** Extend them whenever a rule
changes: a mistake in this file is not a crash, it is a customer who cannot
place an order.

## Unit tests (2026-10-17)

First tests in the project: `app/src/test/java/.../domain/DeliveryQuotesTest.kt`
and `RewardsTest.kt` - plain JVM JUnit (the `junit:junit:4.13.2`
`testImplementation` was already in `app/build.gradle.kts`; there was simply no
`src/test` folder). They cover the money maths that decides what a customer
pays: fee per started km, the admin cap, free delivery, surcharge on top of the
cap, point earning/redeeming caps, rank discounts and the ETA. Run with
`./gradlew :app:testDebugUnitTest`. **They have never been executed** - this
sandbox has no Android SDK, so the owner should run them once locally; the
expected numbers were cross-checked against a port of the same formulas.

## File map for things mentioned above

- `app/src/main/java/com/ratulhossen/tiffinbox/ui/theme/Color.kt`,
  `Theme.kt` — color schemes.
- `app/src/main/java/com/ratulhossen/tiffinbox/MainActivity.kt` — theme
  entry point.
- `app/src/main/java/com/ratulhossen/tiffinbox/util/ImageCompressor.kt` —
  reusable base64 image compression.
- `app/src/main/java/com/ratulhossen/tiffinbox/util/GeoUtils.kt` —
  haversine distance + `NEARBY_RADIUS_KM`.
- `app/src/main/java/com/ratulhossen/tiffinbox/data/location/LocationRepository.kt`
  — GPS + Geocoder.
- `app/src/main/java/com/ratulhossen/tiffinbox/ui/screens/auth/LoginScreen.kt`,
  `CompleteGoogleProfileScreen.kt`, `LocationSetupScreen.kt` — the full
  signup chain, both paths (signup → location setup, no OTP step).
- `app/src/main/java/com/ratulhossen/tiffinbox/ui/screens/chefside/ChefDashboardScreen.kt`
  — approval gate, delivery-mode toggle, bKash screenshot viewer.
- `app/src/main/java/com/ratulhossen/tiffinbox/ui/screens/profile/ProfileScreen.kt`
  — has the dead "Settings" menu item to wire up.
- `admin-web/src/components/DeliveryPartnersPage.tsx`,
  `admin-web/src/firebase.ts` (`secondaryAuth`) — delivery-partner account
  creation.
- `firestore.rules` — source of truth for security rules; **not
  auto-deployed** — any change here must be manually re-pasted into
  Firebase Console → Firestore Database → Rules by the owner.
- `app/src/main/java/com/ratulhossen/tiffinbox/data/AppConfigStore.kt`,
  `data/firebase/FirestoreAppConfigRepository.kt` — admin-tunable numbers.
- `app/src/main/java/com/ratulhossen/tiffinbox/data/DeliveryQuoter.kt`,
  `domain/DeliveryQuote.kt` — delivery fee, cap and surcharge maths.
- `admin-web/src/components/DeliverySurchargesPage.tsx`,
  `src/components/ui/LocationPicker.tsx` — area surcharges + the OSM picker.
- `app/src/test/java/com/ratulhossen/tiffinbox/domain/` — the unit tests.
- `firestore-tests/` — emulator-backed tests for `firestore.rules`.

## Delivery fee, map, verification, meal plans, polish (2026-10-16)

Owner requested: delivery fee estimate, map view, chef verification badge,
chef profile improvements (bio/story/specialty/experience), distance filter,
meal plan highlights, pre-orders, plates-left enforcement, and review leftovers.

- **Distance-based delivery fee + ETA** (`domain/DeliveryQuote.kt`,
  `data/DeliveryQuoter.kt`): `DeliveryQuote(fee, minutes)` computed from
  admin-set `app_config/settings` fields `deliveryBaseFee`,
  `deliveryFeePerKm`, `deliveryIncludedKm`. Shown as "🛵 ৳25 · ~35 min"
  via `DeliveryQuoteLine` component on `ChefCard`, `ChefListScreen`,
  `ChefDetailScreen`, and the "Cooked by" byline on `MealDetailScreen`.
  Fee also pre-fills the checkout `deliveryFee` field — customers see the
  real cost before they order. Admin sets the fee structure on the
  **App Settings** page in admin-web.
- **OSM map view** (`ChefMapScreen.kt`, osmdroid 6.1.20, free, no API key):
  Chef List has a map icon → opens `ChefMapScreen` (route `chef_map`). Shows
  the user's GPS position as a blue dot, the `NEARBY_RADIUS_KM` radius as a
  circle polygon, and each visible chef as a marker; tap opens their profile.
  `osmdroid-android` is the only new Gradle dependency — Apache-2.0, no API
  key, tiles from OpenStreetMap (free). Added to `app/build.gradle.kts`.
- **Distance filter chips** (`DistanceFilterChips.kt`): 1 km / 3 km / 5 km /
  All chips on `ChefListScreen` (and Home's nearby section). Chips call
  through to the list's `distanceFilter` state; filter logic is pure
  Haversine — no new billing.
- **Pre-orders** (`orderPlates.ts` in admin-web, `FirestoreOrderRepository`
  `reservePlates`/`releasePlates`): a meal's `availableQuantity` is
  decremented atomically when an order is placed and restored if the order
  auto-expires or is cancelled. `MealDetailScreen` and `MealCard` show
  "N plates left" (amber; red at ≤ 3). A sold-out meal shows "Pre-order"
  instead of "Add to cart" — capped at `PRE_ORDER_MAX_PLATES = 10`.
- **Chef verification badge** (`ChefVerificationScreen.kt`, route
  `chef_verification`; `FirestoreVerificationRepository.kt`): chefs can
  submit their NID photo (base64-in-Firestore, private `chef_verifications/{uid}`
  collection) and a kitchen photo (already stored in `chefs/{uid}.photoBase64`).
  Admin sets `nidVerified`/`kitchenVerified` (locked fields, admin-only).
  When both are true, `ChefUi.isFullyVerified` is true → blue checkmark
  badge on `ChefCard` and `ChefDetailScreen`. admin-web has a
  **Verifications** page listing pending NID submissions with approve/reject.
  `firestore.rules`: `chef_verifications` readable by admin or the chef
  themselves; chef can only create/update with `status == "pending"` and
  cannot write `nidVerified`/`kitchenVerified` (admin-only via `chefLockedFields`).
- **Chef profile improvements** (`ChefDetailScreen.kt`): bio (markdown-free
  paragraph), story, specialty list, years of experience, verified badge,
  and `ChefFactRow` tiles (total orders, experience, overall rating). Fields
  `bio`, `story`, `specialty: List<String>`, `yearsOfExperience: Int` on
  `ChefUi` and Firestore `chefs/{uid}`. Chef edits them via Edit Profile
  (`EditProfileScreen.kt`) — bio label, story label, specialty chip input.
- **Meal plans highlight** (`MealPlansScreen.kt`, route `meal_plans`;
  `MealPlanPromoCard.kt`): a dedicated screen listing all subscription plans
  (weekly/monthly/7-day/10-day etc.) from every available chef. A "Meal Plan
  Promo" card on Home nudges student-audience customers. Plans show starting
  price per day. Tapping subscribes via the existing `SubscribeScreen`.
- **Profile initial avatar** (`HomeScreen.kt`): the header `HeaderCircleButton`
  profile circle now shows the user's first initial (white bold text) when
  their `displayName` / Firestore `users/{uid}.name` is available, instead of
  a generic Person icon. Seeded from Firebase Auth on first render, refreshed
  from Firestore.
- **Kitchen placeholder letter** (`Base64Thumbnail.kt`): added `initial: String?`
  parameter. When no photo is set and `initial` is passed (from
  `chef.kitchenName.firstOrNull()`), the gradient placeholder shows a large
  bold uppercase letter instead of an emoji — far more polished for new
  kitchens. Emoji path gets `Modifier.semantics { clearAndSetSemantics {} }`
  so TalkBack skips the decorative icon (fixes UI_UX_REVIEW G3, H6, C3).
- **Delivery fee on admin-web App Settings** (`AppSettingsPage.tsx`): three
  new numeric fields — base fee (৳), per-km fee (৳), included km — written to
  `app_config/settings.deliveryBaseFee/deliveryFeePerKm/deliveryIncludedKm`.
  `admin-web/src/types.ts` extended with these fields.
- **Admin Verifications page** (`VerificationsPage.tsx`, sidebar Operations
  group): lists pending `chef_verifications` docs with the NID photo (base64
  thumbnail), chef name, submission date, approve/reject buttons. Approve
  writes `nidVerified: true` on the `chefs/{uid}` doc (admin-only field).
  Sidebar `App.tsx` wired to route `/verifications`.

## Tester feedback round + release system (v1.2.0, 2026-11-18)

Worked on branch `feat/parvej-work` (a teammate's branch; the admin merges PRs).
- **Auth:** `ui/components/AuthFields.kt` - `EmailField` / `PasswordField` (eye
  toggle + autofill `ContentType`), `offerToSavePassword()` (Credential Manager
  `CreatePasswordRequest` after login/sign-up). `data/RoleCache.kt` keeps the
  last confirmed role per uid; Splash and login fall back to it when the
  Firestore role read fails (it used to fall back to CUSTOMER). Google sign-in
  uses `FirestoreUserRepository.lookupRole()` (Found / NotFound / Failed) and
  refuses a role mismatch with a message instead of opening the other home.
- **Not reproduced:** "logged out again and again" - no code path signs a user
  out except the Logout buttons. Held for tester details.
- **Navigation:** `MainScreen` tab is `rememberSaveable` + `BackHandler` to Home.
- **Order flow without riders:** chef dashboard "Active orders"
  (`FirestoreOrderRepository.getActiveOrders`, `ACTIVE_ORDER_STATUSES`):
  Accepted -> Cooking -> OutForDelivery -> Delivered, COD cash reminder.
- **Phone notifications (free):** `notifications/InAppNotificationWatcher.kt`
  listens to `notifications/{uid}/items` (createdAt > last seen) while the
  process lives and posts a local notification; started from
  `MainActivity`'s AuthStateListener. True push when the app is killed still
  needs a server (Blaze) - not done.
- **Favorites:** `FavoritesStore` now has `chefIds` + `mealIds`, saved in
  SharedPreferences and `users/{uid}.favoriteChefIds/favoriteMealIds`.
  Favorites screen has Food / Kitchens tabs; `FavoriteHeartButton` on MealCard
  and Meal Details.
- **Chat unread:** `chats/{id}.unreadForCustomer/unreadForChef` incremented
  per message, reset by `markRead()` when the thread is open;
  `UnreadCountBadge` / `rememberCustomerUnreadChatCount()` on Home, the Main
  top bar, chat lists and the chef dashboard Messages button.
- **Edge-to-edge insets:** bottom bars use `navigationBarsPadding()` (Chat
  also `imePadding()`); non-Scaffold screens use `systemBarsPadding()`.
- **Release system:** `version.properties` (VERSION_NAME, versionCode =
  major*10000+minor*100+patch), `CHANGELOG.md`, `docs/RELEASING.md`,
  `.github/workflows/release.yml` (tag `v*` -> APK + GitHub Release; needs
  secret `GOOGLE_SERVICES_JSON`, optional keystore secrets) and
  `android-ci.yml` (build + unit tests on PRs). Settings shows the version.
- **Local build on this Windows PC:** `JAVA_HOME="D:\C Drive Replica\android-studio\jbr"`;
  `git config core.fileMode false` is set locally (keeps gradlew's exec bit out of diffs).

## AI Agent (MCP), phase A (2026-11-18, branch feat/mcp-server)

Customers connect their own AI agent (Claude/ChatGPT/any MCP client) to browse
TiffinBox. Owner's rules: **login is mandatory for every tool**, and the feature
lives in **Profile -> "AI Agent (MCP)"**. No AI runs on our side (no LLM cost).
In-app assistant = later, separate decision.
- `mcp-server/` - Cloudflare Worker (free plan), TypeScript. MCP over Streamable
  HTTP (stateless, `@modelcontextprotocol/sdk`), OAuth 2.1 + PKCE via
  `@cloudflare/workers-oauth-provider` (KV `OAUTH_KV`). Firestore through the
  REST API with a service account (`src/firestore.ts`). **The service account
  bypasses firestore.rules - every check is in server code; the uid always
  comes from the token, never from tool input.** README.md has deploy steps
  and the security table.
- Sign-in = one-time code: the app writes `mcp_pairing/{CODE}` = {uid,
  createdAt: serverTimestamp}. 8 chars from `ABCDEFGHJKMNPQRSTUVWXYZ23456789`,
  5 min, single use. The server records `users/{uid}/agent_connections/{id}`
  and notifies the user. Disconnect = deleting that doc (checked every call,
  1-min cache). Customers only.
- Tools (read-only): search_kitchens, get_menu, get_meal, get_delivery_quote,
  list_my_addresses, list_areas. Field masks keep phone/bKash/Nagad/NID/
  address/photos off the server. `src/pricing.ts` is a port of DeliveryQuote.kt
  + DeliveryQuoter.kt; `test/pricing.test.ts` mirrors the Kotlin tests - change
  both together. `src/areas.ts` = fixed Dhaka area table (no Maps billing).
- Limits (`src/limits.ts`, `wrangler.jsonc`): 60 req/min/IP and 30/min/agent
  (edge), 1000 calls/agent/day, 5 wrong codes/IP -> 15-min lockout, 10 client
  registrations/IP/day, 64KB bodies, 60-s catalog cache, and an MCP-wide daily
  Firestore read budget (`app_config/settings.mcpDailyReadBudget`, default
  15000) kept in the `Guard` Durable Object - when it runs out only MCP stops.
- Admin: App Settings -> AI agents card (`mcpEnabled` kill switch,
  `mcpServerUrl` shown in the app, read budget). User Details -> AI agents
  (Disconnect, Block via admin-only `mcp_blocks/{uid}` - not on users/{uid}
  because owners can delete/recreate their own user doc).
- App: `FirestoreAgentRepository.kt`, `ui/screens/profile/AgentMcpScreen.kt`,
  route `agent_mcp`.
- Tests: `npm test` (vitest), `scripts/e2e-emulator.mjs` (real OAuth flow vs the
  Firestore emulator), firestore-tests (MCP rule cases added; run with
  `npm install --legacy-peer-deps` - firebase 13 vs rules-unit-testing's
  peer ^12).
- **Phase B - BUILT (2026-11-19, branch feat/mcp-orders, v1.4.0).** Owner's
  rules: build all of it in one go; **no COD for agent orders** - advance
  bKash/Nagad Send Money to TiffinBox's number (`app_config/settings.
  agentPaymentNumber`, default 01304376749), TrxID via agent (`submit_payment`)
  or the app, **admin verifies by hand** (admin-web Agent Payments) before the
  chef sees the order; chef paid personally later, outside the app. Every
  order needs the customer's Confirm in the app. Agent may read orders/chats/
  notifications/points/name/email; profile & addresses read-only; it may
  message kitchens the customer ordered from (`viaAgent: true`, chat label).
  - Statuses: AwaitingConfirmation (15 min, `confirmBy`) -> AwaitingPayment
    (60 min, `payBy`) -> PaymentSubmitted -> admin Approve = "Placed" (placedAt
    reset so the chef's 12h window starts) / Reject = Cancelled + rejectReason.
    Orders carry `source: "agent"`, `agentClientName`. Chef app and revenue
    ignore the pending states; a verified agent order can't be self-cancelled
    (refund via support). Late orders are cancelled lazily by server/app.
  - Server: `src/orders.ts` (quote = server-priced, stored in the Guard DO 10
    min; plates reserved in one commit with updateTime preconditions;
    `payment_txn_ids/{METHOD}_{TXN}` claimed atomically), `src/chat.ts`,
    `src/rewards.ts` (port of Rewards.kt + test), `src/coupons.ts` (port of
    FirestoreCouponRepository.validate/discountFor + test). Coupons: tool
    `find_coupons` (live coupons at approved kitchens only, best first, no
    counters exposed), counts in search_kitchens, list in get_menu,
    `prepare_order` takes `couponCode` and *suggests* the best one (never
    auto-applies); re-checked at place_order; `usedCount` is incremented by
    admin-web when the payment is approved. Spending points not via agents
    yet. Trust tiers in `src/limits.ts`.
  - Scopes: new connections get `menu:read account orders chat`; phase-A
    connections (stored `scopes: ["menu:read"]`) must reconnect for phase B.
  - App: `AgentOrdersSection.kt` on Orders; `FirestoreOrderRepository`
    listen/confirm/submitAgentPayment/cancelAgentOrder. admin-web:
    `AgentPaymentsPage.tsx` (+ sidebar count), payment number in
    `McpSettingsCard.tsx`.
  - Tests: firestore-tests 66, mcp vitest 46, e2e 79 (`--slow` adds the
    1-minute cache checks; the e2e pauses twice for the 30/min agent limit).
- **Hardening + payment verification (2026-11-19, branch feat/agent-hardening,
  released as v1.5.0 - v1.4.0 had already been tagged before this merged).** Owner: hackathon/preliminary
  stage, no bKash/Nagad merchant or agent account, so payments stay Send Money
  to TiffinBox's personal number with **manual admin verification**. The full
  contract is **`docs/AGENT_PAYMENTS.md`** (states, fields, windows, admin
  checklist) - change it first, then server/app/admin-web/rules.
  - The customer gives TrxID + method + `paymentSenderLast4`; the admin
    enters `paymentAmountReceived` and confirms the digits. Approve (a
    transaction; an overpay becomes refund due), Ask again (back to
    AwaitingPayment with `paymentNote`, TrxID claim deleted), Reject. 30-min
    grace after `payBy`.
  - Refunds: any cancel of a paid agent order (chef, 12 h `chef_timeout`,
    admin) sets `refundStatus "due"` + `refundAmount` (+ any overpay already
    due) + `refundReason`. admin-web Refunds tab -> `refunded` + `refundTrxId`
    / `refundMethod`. Rules `refundRuleOk()` enforce it for chef/customer writes.
  - MCP server:
    - Cron `*/5` sweep (`runSweep`, orders.ts `sweepExpiredOrders`).
    - Consent page shows the redirect host (known list in `src/util.ts`,
      others "Unverified agent"); connections store `redirectHost` /
      `knownClient`; max 3 per customer.
    - Central path validation (`assertSafePath`) + zod id patterns.
    - Guard has per-customer read caps, global pairing/registration caps and
      IPv6 /64 keys.
    - Deterministic order id = sha256(uid:idempotencyKey); `takeQuote`.
    - Messages only to kitchens with a real order in 30 days, 5/kitchen/day,
      on the Dhaka day.
    - GET/DELETE /mcp -> 405; grant revoked on disconnect; browse-only
      connections only see browse tools; Workers observability on.
  - App: `AgentOrdersSection` (breakdown, last-4, grace, Expired, paymentNote),
    refund/cancel-reason texts, chef prepaid badge + payment-request warning,
    `PendingNavigation` (notification -> Orders tab, MainActivity singleTop),
    AgentMcpScreen host/unverified/browse-only.
  - admin-web: `AgentPaymentsPage` (4 tabs, SLA badge, coupon warnings),
    `lib/orderPlates.ts` transactional cancel with refund fields, `lib/sales.ts`
    `isRealSale` shared by Dashboard/Orders/Revenue.
  - Tests: firestore-tests 98, mcp vitest 64, e2e 104.

## Agent orders without admin approval (2026-12-02, owner)

Owner: the admin panel must not gate agent orders. **Submitting the payment
(TrxID + method + sender last 4, via `submit_payment` or the app) places the
order at once**: `status "Placed"`, `placedAt`/`paymentVerifiedAt` = now,
`paymentVerifiedBy: "auto"`; the chef is notified, the order message goes
into the chat and the coupon use is counted in the same step (MCP server
`submitPayment`, app `submitAgentPayment` + `announceAgentOrderPlaced`).
admin-web Agent Payments only tracks (Paid today / Waiting / Refunds; the
Approve queue stays only for legacy `PaymentSubmitted` orders from old app
builds, which the rules still accept). The chef dashboard's order lists are
live (`FirestoreOrderRepository.listenChefOrders`). Workflow for the team:
`docs/MCP_ORDER_WORKFLOW.md`; contract: `docs/AGENT_PAYMENTS.md`. Tests:
firestore-tests 103, mcp vitest 64, e2e 107.

**Same day, follow-up (owner): the chef checks the payment, not the admin.**
The customer pays the **kitchen's own bKash/Nagad** (`payToBkash`/`payToNagad`
copied onto the order by `placeFromQuote`; a kitchen without either can't take
agent orders). The chef's incoming-order card shows TrxID / sender last 4 /
amount / time (`AgentPaymentCheck`); **"Payment found - Accept"** writes
`paymentConfirmedByChefAt` (`acceptAgentOrder`), **Reject** offers "Payment
not received" (`rejectAgentOrderNoPayment`, `cancelReason
"payment_not_received"`, no refund, optional `chefCancelNote`) or "Can't make
it" (refund due, paid back by the kitchen). Rule `chefAgentDecisionOk()`. The
customer is notified of every decision. admin-web Agent Payments adds
**Payment problems** and **All agent orders** tabs with an `AgentTimeline`
(evidence for complaints). Tests: firestore-tests 110, mcp vitest 64, e2e 109.

## Chef-made meal packages (2026-12-03, owner)

Owner: the chef decides which packages exist and the discount on bigger ones;
the admin only sees them. Full workflow: **`docs/MEAL_PACKAGES.md`**.
- `meal_packages/{id}` (chefId, name, description, durationDays = meal days
  1-60, daysOfWeek, slots, slotPrices, discountPercent 0-50, basePrice, price,
  mealsTotal, pricePerMeal, isActive). Maths in `domain/MealPackages.kt`
  (+ `MealPackagesTest.kt`), ported to `mcp-server/src/mealPlans.ts`; rules
  `mealPackageOk()` check the numbers add up.
- Chef: dashboard card **Meal packages** → `ChefMealPackagesScreen` (editor,
  4 ready-made templates, hide/delete, max 12) and
  `ChefPackageSubscribersScreen` (Check payment → Accept / Reject with
  "payment not received" or "can't make it"; Today ticks; Running log;
  Finished). Removed: the ignored per-meal price slider (SubscribeScreen) and
  the chef's min/max price inputs.
- Customer: route `subscribe/{chefId}?pkg=` is now `PackagePickerScreen`
  (pick package, start day, pay the kitchen's bKash/Nagad, TrxID + last 4 →
  `Payment Submitted`); the old builder moved to `custom_plan/{chefId}`.
  Subscriptions carry packageId, deliveryDates, `endsAt`, deliveredSlots
  ("yyyy-MM-dd|Slot"); Active past `endsAt` = Completed (lazy, chef app writes
  it). Custom plans also get `endsAt` when the chef confirms in chat.
  `SubscriptionPlan.PACKAGE` (never rename enum entries). My Subscriptions:
  search + Running / Waiting / Ended / All, progress and day log. Meal Plans
  screen lists packages with search, meal/length filters and 4 sorts.
- Rules: `subscriptions` are now field-scoped (customer creates a package plan
  only at the package's price as Payment Submitted, may only withdraw while
  waiting; chef can't change price/TrxID of a package plan).
- admin-web Subscriptions: **Kitchen packages** view (`MealPackagesView.tsx`)
  + Customer plans with progress, end date, payment evidence.
- MCP: `search_meal_plans`, `get_meal_plan` (browse), `list_my_subscriptions`
  (account) - 22 tools; agents don't buy plans.
- Tests: firestore-tests 149, mcp vitest 74, e2e 121, app unit tests 42.

## License + judging README (2026-11-19)

Owner switched the license from "All Rights Reserved" to **GNU AGPL v3**
(official text from gnu.org in `LICENSE`; `NOTICE` holds the copyright line
"Md Ratul Hossen and the TiffinBox team" and an AGPL 7(e) term: no right to
the TiffinBox name/logo). `README.md` was rewritten for hackathon judging and
describes only what is actually built (app, admin-web, MCP server, on-device
ML, tests). Keep its numbers (test counts, tool count) in sync when they change.

## BiteDash theme + non-Home restyle + purple clean-up (2026-12-03, branch feat/parvej-figma-theme)

Reference: the "UI/UX Case Study Template - BiteDash" Figma community file
(flat bright orange on white). The Figma MCP can't open community files (no
file key until someone duplicates it into their drafts), so the look was
taken from its public preview.
- **New palette `ThemePalette.BITEDASH`** (Settings -> Theme, between Classic
  Green and Dynamic; persisted by name like the rest). `BiteDashBrand` +
  its own `BiteDashNeutralsLight/Dark` (pure white page, warm greys) in
  Color.kt; root backdrop blobs at 30 % for it (`LocalBackdropStrength`).
- **No purple:** `lightScheme`/`darkScheme` now set *every* `ColorScheme`
  role from a `Neutrals` set (`surfaceContainer*`, `surfaceDim/Bright`,
  `inverse*`, `scrim`, `surfaceTint`...). Left out, Material 3 filled them
  with its lavender baseline - that was the purple on the white theme.
  Ocean Blue's indigo secondary/gradient end became navy, the Dynamic swatch
  lost its purple stop, and Dynamic now takes only accent roles from the
  wallpaper (surfaces stay ours). `themes.xml` sets `colorPrimary/Accent`.
  `ThemePaletteTest` fails if any fixed palette has a purple/M3-baseline role.
- **Shared kit** `ui/components/BiteDashKit.kt`: `PillChip`,
  `PillSegmentedControl`, `SectionHeader`, `FlatCard`, `IconBadge`,
  `CountPill`. Used by Search (pill search field, pill chips with icons
  instead of emoji, results header, flat filter sheet), Orders (summary card,
  All/Active/Delivered/Cancelled pills, flat order cards with status pill),
  Profile (header card with initial avatar, Account/More groups, outlined
  logout) and Favorites (pill toggle). The shared top bar on non-Home tabs
  shows the tab name in bold instead of "TiffinBox". **Home is untouched.**
- **Default theme (owner, 2026-12-03):** `DEFAULT_PALETTE = BITEDASH`
  (ThemePreferences.kt) with mode SYSTEM, i.e. a fresh install follows the
  phone's light/dark setting. Saved choices are kept.
- **Real logo:** `BrandLogo()` (ui/components/BrandLogo.kt) shows
  `res/drawable-nodpi/tiffinbox_logo.jpg` (from `AppIcon/play_store_icon_512.png`)
  on Splash, Login and Role Select instead of the old 🍱 emoji tile. The
  launcher icons already matched `AppIcon/res`. Released as **v1.7.0**.
- **admin-web McpSettingsCard** no longer has the TiffinBox payment-number
  field (owner: payments go to the kitchen, avoid questions in the demo).
  `agentPaymentNumber` stays in the app/server only as the legacy fallback for
  old orders without `payToBkash`/`payToNagad`.
