// Shapes mirror the Firestore documents written by the TiffinBox Android app.
// Every field is optional-ish on read because older/partial docs may be
// missing fields (especially `users`, which only started being populated
// via the new signup flow) — code should not assume completeness.

export type ChefApprovalStatus = "pending" | "approved" | "rejected";

export interface Chef {
  id: string;
  kitchenName?: string;
  ownerName?: string;
  emoji?: string;
  distanceKm?: number;
  bio?: string;
  specialty?: string[];
  overallRating?: number;
  taste?: number;
  hygiene?: number;
  packaging?: number;
  onTime?: number;
  totalOrders?: number;
  isVerified?: boolean;
  isAvailableToday?: boolean;
  latitude?: number;
  longitude?: number;
  /** Reverse-geocoded kitchen address saved next to latitude/longitude. */
  address?: string;
  deliveryMode?: "self" | "tiffinbox" | string;
  /** End of the TiffinBox Delivery agreement (epoch ms); past it the chef counts as self-delivery. */
  deliveryUntil?: number;
  photoBase64?: string;
  /** Admin-set ceiling on this kitchen's self-delivery fee; 0/absent = the App Settings default. */
  maxDeliveryFee?: number;
  /** The chef's own self-delivery rates; absent or negative = the app's default rate. */
  selfDeliveryBaseFee?: number;
  selfDeliveryPerKmFee?: number;
  selfDeliveryIncludedKm?: number;
  kitchenType?: string;
  yearsOfExperience?: number;
  bkashNumber?: string;
  nagadNumber?: string;
  whatsappNumber?: string;
  phoneNumber?: string;
  // Set by admin-web's Chef Approvals page (lib/chefApproval.ts). Older docs
  // have none - treat a missing status as "pending" when !isVerified.
  approvalStatus?: ChefApprovalStatus;
  approvalUpdatedAt?: number;
  // true only for chefs created via the "Seed demo chefs" button on
  // ChefsPage - lets "Remove all demo chefs" find exactly this data and
  // nothing else, and lets the app show a "Demo" badge to real users.
  isDemo?: boolean;
  /** The chef's longer "our story" text (Edit Profile in the app). */
  story?: string;
  /** Admin-only: set on the Chef Verification page after checking the NID / kitchen photo. */
  nidVerified?: boolean;
  kitchenVerified?: boolean;
  mealPlanEnabled?: boolean;
  mealPlanDescription?: string;
  mealPlanPricePerMealMin?: number;
  mealPlanPricePerMealMax?: number;
  mealPlanPackages?: string[];
  mealPlanMealTypes?: string[];
  mealPlanBaseBreakfastPrice?: number;
  mealPlanBaseLunchPrice?: number;
  mealPlanBaseDinnerPrice?: number;
  mealPlanDayPrices?: Record<string, Record<string, number>>;
}

/**
 * chef_verifications/{chefUid} - private (owner + admins only): the chef's NID
 * photo for the "Verified" badge. Never put this on the public chef doc.
 */
export interface ChefVerification {
  id: string;
  chefId?: string;
  nidPhotoBase64?: string;
  status?: "pending" | "verified" | "rejected" | string;
  submittedAt?: number;
  reviewedAt?: number;
  reviewedBy?: string;
  note?: string;
}

/**
 * coupons/{CODE} - doc id is the uppercase code itself, so a code is unique
 * across the platform. chefId "" = valid at every kitchen (admin-only);
 * otherwise only for that chef's orders. Times are epoch millis.
 */
export interface Coupon {
  id: string;
  code?: string;
  discountType?: "percent" | "flat";
  value?: number;
  minOrder?: number;
  maxDiscount?: number; // percent coupons only; 0 = no cap
  chefId?: string;
  createdBy?: "admin" | "chef";
  validFrom?: number;
  validUntil?: number;
  isActive?: boolean;
  usedCount?: number;
  maxUses?: number; // 0 = unlimited
  createdAt?: number;
  cancelledByAdmin?: boolean;
}

export interface Meal {
  id: string;
  chefId?: string;
  name?: string;
  emoji?: string;
  description?: string;
  price?: number;
  category?: string;
  isVeg?: boolean;
  allergens?: string[];
  dietaryTags?: string[];
  availableQuantity?: number;
  portionSize?: string;
  isAvailable?: boolean;
  photoBase64?: string;
  // Mirrors the owning chef's isDemo flag, set at creation time so "Remove
  // all demo chefs" can delete demo meals directly without a join query.
  isDemo?: boolean;
}

export interface AppUser {
  id: string; // Firebase Auth uid
  name?: string;
  email?: string;
  role?: "CUSTOMER" | "CHEF" | string;
  phoneNumber?: string;
  whatsappNumber?: string;
  createdAt?: number; // epoch millis
  /** Default delivery location (customers) - the point Home's "nearby chefs" distances use. */
  address?: string;
  latitude?: number;
  longitude?: number;
  savedAddresses?: { label?: string; address?: string; latitude?: number; longitude?: number }[];
  defaultAddressIndex?: number;
  fcmToken?: string;
}

export interface OrderItem {
  mealId?: string;
  mealName?: string;
  quantity?: number;
  unitPrice?: number;
}

export type OrderStatus =
  | "Placed"
  | "Accepted"
  | "Cooking"
  | "OutForDelivery"
  | "Delivered"
  | "Cancelled"
  // AI agent orders before the advance payment is verified (mcp-server, AgentPaymentsPage).
  | "AwaitingConfirmation"
  | "AwaitingPayment"
  | "PaymentSubmitted";

/** Agent-order states that aren't real orders yet: not counted in sales, not shown to the chef. */
export const AGENT_PENDING_STATUSES: string[] = ["AwaitingConfirmation", "AwaitingPayment", "PaymentSubmitted"];

export const ORDER_STATUSES: OrderStatus[] = [
  "Placed",
  "Accepted",
  "Cooking",
  "OutForDelivery",
  "Delivered",
  "Cancelled",
];

/** Every status including the agent pre-payment ones (filters, charts). */
export const ALL_ORDER_STATUSES: OrderStatus[] = [
  "AwaitingConfirmation",
  "AwaitingPayment",
  "PaymentSubmitted",
  ...ORDER_STATUSES,
];

export interface Order {
  id: string;
  customerId?: string;
  chefId?: string;
  items?: OrderItem[];
  subtotal?: number;
  deliveryFee?: number;
  platformFee?: number;
  totalPrice?: number;
  deliveryAddress?: string;
  paymentMethod?: string;
  // Manual mobile-banking proof (bKash or Nagad - same field for both; which one is in paymentMethod).
  paymentTransactionId?: string;
  paymentScreenshotBase64?: string;
  deliveryHandledBy?: "self" | "tiffinbox" | string;
  deliveryPartnerId?: string;
  status?: OrderStatus | string;
  placedAt?: number; // epoch millis
  cancelReason?: string; // "customer" | "auto_expired" | ...
  cancelledAt?: number;
  couponCode?: string;
  discount?: number; // amount taken off by couponCode
  pointsRedeemed?: number; // TiffinBox Points spent (10 points = ৳1)
  rankDiscount?: number; // taka off from the customer's rewards rank
  estimatedDeliveryMinutes?: number;
  // Pre-order: delivery slot (epoch millis); 0/absent = as soon as possible.
  isPreOrder?: boolean;
  scheduledFor?: number;
  // Plates bookkeeping: an order for now takes plates off each meal's
  // availableQuantity; cancelling gives them back once.
  mealQuantities?: Record<string, number>;
  platesReserved?: boolean;
  platesRestored?: boolean;
  // AI agent orders (mcp-server): prepaid by bKash/Nagad straight to the
  // kitchen's own number; the chef checks it (docs/AGENT_PAYMENTS.md).
  source?: "agent" | string;
  /** The kitchen's numbers the customer was told to pay (copied when the order was placed). */
  payToBkash?: string;
  payToNagad?: string;
  /** When the customer tapped Confirm in the app. */
  confirmedAt?: number;
  /** When the chef said they found the money in their bKash/Nagad and accepted. */
  paymentConfirmedByChefAt?: number;
  /** The chef's note when cancelling as "payment_not_received". */
  chefCancelNote?: string;
  agentClientName?: string;
  customerName?: string;
  customerPhone?: string;
  confirmBy?: number;
  payBy?: number;
  paymentSubmittedAt?: number;
  paymentSubmittedVia?: "agent" | "app" | string;
  paymentVerifiedAt?: number;
  paymentVerifiedBy?: string;
  rejectReason?: string;
  /** Last 4 digits of the number the customer paid from (docs/AGENT_PAYMENTS.md). */
  paymentSenderLast4?: string;
  /** What the admin actually saw arrive (Approve). */
  paymentAmountReceived?: number;
  /** Admin's "Ask again" note, shown to the customer. */
  paymentNote?: string;
  // Money owed back on a paid order (overpaid, or cancelled after payment).
  refundStatus?: "due" | "refunded" | string;
  refundAmount?: number;
  refundReason?: string;
  refundTrxId?: string;
  refundMethod?: string;
  refundedAt?: number;
  refundedBy?: string;
}

/** Agent-order windows, same values as mcp-server and the app (docs/AGENT_PAYMENTS.md). */
export const PAYMENT_WINDOW_MS = 60 * 60 * 1000;
export const PAYMENT_GRACE_MS = 30 * 60 * 1000;
export const PAYMENT_SLA_ALERT_MS = 30 * 60 * 1000;

export interface Review {
  id: string;
  customerId?: string;
  chefId?: string;
  tasteRating?: number;
  hygieneRating?: number;
  packagingRating?: number;
  onTimeRating?: number;
  overallRating?: number;
  comment?: string;
  createdAt?: number;
  photoBase64?: string; // optional food photo, compressed base64
}

// A Firestore Timestamp as it comes back from onSnapshot (serverTimestamp()
// resolves to an object with toDate()/toMillis(), not a plain number).
export interface FirestoreTimestampLike {
  toMillis?: () => number;
  toDate?: () => Date;
  seconds?: number;
}

export interface AdminActivityLogEntry {
  id: string;
  adminUid?: string | null;
  adminEmail?: string | null;
  action?: string;
  targetCollection?: string;
  targetId?: string;
  details?: Record<string, unknown> | null;
  timestamp?: FirestoreTimestampLike | number | null;
}

export interface Admin {
  id: string; // Firebase Auth uid
  email?: string;
  role?: "super_admin" | "admin";
  addedAt?: number | FirestoreTimestampLike | null;
  note?: string;
}

// chats/{customerId_chefId} — mirrors FirestoreChatRepository.kt's schema.
// sentAt/lastMessageAt are plain epoch-millis numbers (System.currentTimeMillis()
// on the Android side), not Firestore server timestamps — admin-web writes
// Date.now() for the same reason, so every client reads the same shape.
export interface ChatThread {
  id: string;
  customerId?: string;
  chefId?: string;
  chefName?: string;
  lastMessage?: string;
  lastMessageAt?: number;
}

export interface ChatMessage {
  id: string;
  senderId?: string;
  text?: string;
  sentAt?: number;
  isAdmin?: boolean;
  adminEmail?: string | null;
}

// delivery_partners/{uid} - the uid belongs to a Firebase Auth account
// created ONLY by an admin (DeliveryPartnersPage), via a secondary app
// instance (see firebase.ts) - there is no self-signup for delivery
// partners, by design.
export interface DeliveryPartner {
  id: string; // Firebase Auth uid
  name?: string;
  email?: string;
  phone?: string;
  isActive?: boolean;
  createdAt?: number | FirestoreTimestampLike | null;
}

// delivery_applications/{chefUid} - a chef's application to use TiffinBox's
// own delivery service once it launches (see
// FirestoreDeliveryApplicationRepository.kt). Reviewed on the Delivery
// Applications page; the delivery system itself isn't built yet.
export type DeliveryApplicationStatus = "pending" | "approved" | "rejected" | "cancelled" | "expired";
export interface DeliveryApplication {
  id: string;
  chefId?: string;
  kitchenName?: string;
  ownerName?: string;
  contactNumber?: string;
  pickupAddress?: string;
  latitude?: number;
  longitude?: number;
  expectedDailyOrders?: number;
  deliveryRadiusKm?: number;
  mealSlots?: string[];
  note?: string;
  status?: DeliveryApplicationStatus;
  adminNote?: string;
  /** End of the delivery agreement (epoch ms), set on approval / renewal. */
  validUntil?: number;
  approvedAt?: number;
  createdAt?: number | FirestoreTimestampLike | null;
  updatedAt?: number | null;
}

// recycle_bin/{collection}__{id} - a soft-deleted doc's full data snapshot,
// written by lib/recycleBin.ts right before the real doc is deleted from its
// own collection. "Restore" writes `data` back to `sourceCollection`/
// `sourceId`; "Delete forever" just removes this entry.
export interface RecycleBinEntry {
  id: string;
  sourceCollection: string;
  sourceId: string;
  data?: Record<string, unknown>;
  label?: string;
  deletedAt?: number;
  deletedByEmail?: string | null;
}

export interface Subscription {
  id: string;
  customerId?: string;
  customerName?: string;
  customerPhone?: string;
  deliveryAddress?: string;
  chefId?: string;
  chefName?: string;
  plan?: "WEEKLY" | "DAYS_10" | "DAYS_15" | "MONTHLY" | string;
  mealsPerWeek?: number;
  mealType?: "Lunch" | "Dinner" | "Both" | string;
  pricePerMeal?: number;
  totalPrice?: number;
  paymentMethod?: string;
  paymentTransactionId?: string;
  startedAt?: number;
  isActive?: boolean;
  scheduleSummary?: string;
  isApprovedByChef?: boolean;
  isCustomSchedule?: boolean;
  /** "Payment Submitted" | "Pending Chef Approval" | "Active" | "Completed" | "Cancelled" */
  status?: string;
  // Chef-made package plans (meal_packages) - docs/MEAL_PACKAGES.md
  packageId?: string;
  packageName?: string;
  durationDays?: number;
  slots?: string[];
  daysOfWeek?: string[];
  discountPercent?: number;
  basePrice?: number;
  mealsTotal?: number;
  startDate?: string;
  deliveryDates?: string[];
  endsAt?: number;
  deliveredSlots?: string[];
  paymentSenderLast4?: string;
  paymentSubmittedAt?: number;
  payTo?: string;
  paymentConfirmedByChefAt?: number;
  cancelReason?: string;
  chefCancelNote?: string;
  cancelledAt?: number;
}

/**
 * meal_packages/{id} - a package a chef made for their own kitchen: N meal
 * days on the chosen weekdays, each with the chosen slots, at the chef's
 * price per meal minus the chef's discount.
 */
export interface MealPackage {
  id: string;
  chefId?: string;
  kitchenName?: string;
  name?: string;
  description?: string;
  durationDays?: number;
  daysOfWeek?: string[];
  slots?: string[];
  slotPrices?: Record<string, number>;
  discountPercent?: number;
  basePrice?: number;
  price?: number;
  mealsTotal?: number;
  pricePerMeal?: number;
  isActive?: boolean;
  createdAt?: number;
  updatedAt?: number;
}

/**
 * delivery_surcharges/{id} - an area surcharge on TiffinBox-delivered orders
 * (see DeliverySurchargesPage). Times are epoch millis; 0/absent = open-ended.
 */
export interface DeliverySurcharge {
  id: string;
  areaName?: string;
  latitude?: number;
  longitude?: number;
  radiusKm?: number;
  type?: "flat" | "multiply" | string;
  amount?: number;
  validFrom?: number;
  validUntil?: number;
  isActive?: boolean;
}
