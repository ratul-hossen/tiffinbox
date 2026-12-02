/**
 * Meal plans for agents: the packages chefs make for their own kitchens
 * (`meal_packages`, app: FirestoreMealPackageRepository.kt) and the
 * customer's own plans (`subscriptions`).
 *
 * The maths is a port of app/src/main/java/.../domain/MealPackages.kt and the
 * tests mirror MealPackagesTest.kt - change them together.
 *
 * Agents can search, compare and explain plans; buying one happens in the app
 * (Meal Plans -> the package -> pay the kitchen's bKash/Nagad -> TrxID), where
 * the chef checks the money before the plan starts.
 */
import { cleanText, loadKitchens, type Kitchen } from "./catalog";
import type { Firestore, FsDoc } from "./firestore";
import { LIMITS } from "./limits";

export const WEEKDAYS = ["Sat", "Sun", "Mon", "Tue", "Wed", "Thu", "Fri"] as const;
export const SLOTS = ["Breakfast", "Lunch", "Dinner"] as const;
export const MAX_DISCOUNT_PERCENT = 50;

export interface MealPackage {
  id: string;
  kitchenId: string;
  name: string;
  description: string;
  durationDays: number;
  daysOfWeek: string[];
  slots: string[];
  slotPrices: Record<string, number>;
  discountPercent: number;
  basePrice: number;
  price: number;
  mealsTotal: number;
  pricePerMeal: number;
}

// ---- pure maths (MealPackages.kt) ----

export const mealsTotal = (days: number, slots: string[]) => days * slots.length;
export const dayPrice = (slots: string[], prices: Record<string, number>) =>
  slots.reduce((n, s) => n + Math.max(0, prices[s] ?? 0), 0);
export const basePrice = (days: number, slots: string[], prices: Record<string, number>) => days * dayPrice(slots, prices);
export function finalPrice(base: number, discountPercent: number): number {
  const d = Math.min(MAX_DISCOUNT_PERCENT, Math.max(0, discountPercent));
  return Math.round((base * (100 - d)) / 100);
}
export const pricePerMeal = (price: number, meals: number) => (meals <= 0 ? 0 : Math.round(price / meals));

const DAY_MS = 24 * 60 * 60 * 1000;
const DHAKA_OFFSET_MS = 6 * 60 * 60 * 1000; // Bangladesh has no daylight saving.

/** "yyyy-MM-dd" and weekday code of the Dhaka day [ms] falls on. */
function dhakaDay(ms: number): { key: string; weekday: string } {
  const d = new Date(ms + DHAKA_OFFSET_MS);
  const key = d.toISOString().slice(0, 10);
  // getUTCDay: 0 = Sunday ... 6 = Saturday.
  const weekday = ["Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat"][d.getUTCDay()] ?? "Sun";
  return { key, weekday };
}

/** The [days] delivery dates from [startMs]'s Dhaka day, skipping weekdays not chosen. */
export function deliveryDates(startMs: number, days: number, weekdays: string[]): string[] {
  if (days <= 0 || !weekdays.some((w) => (WEEKDAYS as readonly string[]).includes(w))) return [];
  const out: string[] = [];
  for (let i = 0; out.length < days && i < 400; i++) {
    const { key, weekday } = dhakaDay(startMs + i * DAY_MS);
    if (weekdays.includes(weekday)) out.push(key);
  }
  return out;
}

export function weekdaysSummary(weekdays: string[]): string {
  const idx = WEEKDAYS.map((w, i) => (weekdays.includes(w) ? i : -1)).filter((i) => i >= 0);
  if (idx.length === 0) return "";
  if (idx.length === 7) return "Every day";
  const contiguous = idx.every((v, i) => i === 0 || v === (idx[i - 1] ?? -9) + 1);
  const first = idx[0] ?? 0;
  const last = idx[idx.length - 1] ?? 0;
  return contiguous && idx.length >= 3 ? `${WEEKDAYS[first]}-${WEEKDAYS[last]}` : idx.map((i) => WEEKDAYS[i]).join(", ");
}

/** An Active plan past its last delivery day counts as Completed (the app writes it lazily). */
export function effectiveStatus(status: string, endsAt: number, now = Date.now()): string {
  return status === "Active" && endsAt > 0 && now > endsAt ? "Completed" : status;
}

// ---- loading ----

const num = (v: unknown, f = 0) => (typeof v === "number" && Number.isFinite(v) ? v : f);
const strList = (v: unknown) => (Array.isArray(v) ? v.filter((x): x is string => typeof x === "string") : []);

const PACKAGE_FIELDS = [
  "chefId", "name", "description", "durationDays", "daysOfWeek", "slots", "slotPrices",
  "discountPercent", "basePrice", "price", "mealsTotal", "pricePerMeal", "isActive",
];

/**
 * Turns a stored package into what agents see. Prices are recomputed from the
 * slot prices and discount, so a hand-edited document can't show a wrong price.
 */
export function toPackage(doc: FsDoc): MealPackage | null {
  const d = doc.data;
  const kitchenId = typeof d.chefId === "string" ? d.chefId : "";
  if (!kitchenId) return null;
  const slots = SLOTS.filter((s) => strList(d.slots).includes(s));
  const days = Math.min(60, Math.max(0, Math.floor(num(d.durationDays))));
  if (slots.length === 0 || days === 0) return null;
  const raw = (d.slotPrices && typeof d.slotPrices === "object" ? d.slotPrices : {}) as Record<string, unknown>;
  const slotPrices: Record<string, number> = {};
  for (const s of slots) slotPrices[s] = Math.max(0, Math.round(num(raw[s])));
  const discount = Math.min(MAX_DISCOUNT_PERCENT, Math.max(0, Math.round(num(d.discountPercent))));
  const base = basePrice(days, slots, slotPrices);
  const price = finalPrice(base, discount);
  const meals = mealsTotal(days, slots);
  if (price <= 0) return null;
  return {
    id: doc.id,
    kitchenId,
    name: cleanText(d.name, 60) || "Meal package",
    description: cleanText(d.description, 300),
    durationDays: days,
    daysOfWeek: WEEKDAYS.filter((w) => strList(d.daysOfWeek).includes(w)),
    slots,
    slotPrices,
    discountPercent: discount,
    basePrice: base,
    price,
    mealsTotal: meals,
    pricePerMeal: pricePerMeal(price, meals),
  };
}

let packagesCache: { at: number; value: MealPackage[] } | null = null;

/** Active packages of approved kitchens (cached like the rest of the catalog). */
export async function loadPackages(db: Firestore): Promise<MealPackage[]> {
  if (packagesCache && Date.now() - packagesCache.at < LIMITS.catalogCacheMs) return packagesCache.value;
  const approved = new Set((await loadKitchens(db)).map((k) => k.id));
  const docs = await db.query("meal_packages", {
    filters: [{ field: "isActive", op: "EQUAL", value: true }],
    select: PACKAGE_FIELDS,
  });
  const value = docs
    .map(toPackage)
    .filter((p): p is MealPackage => p !== null && approved.has(p.kitchenId));
  packagesCache = { at: Date.now(), value };
  return value;
}

/** Tests only. */
export function clearPackagesCache() {
  packagesCache = null;
}

// ---- ranking ----

export interface PlanCandidate {
  pkg: MealPackage;
  kitchen: Kitchen;
  distanceKm: number | null;
}

/**
 * "Good value" score 0-100: cheaper per meal (45 %), better rated kitchen
 * (25 %), nearer (15 %) and a bigger discount (15 %), each scaled across the
 * candidates being compared. New kitchens count as an average 3.5 stars.
 */
export function valueScores(list: PlanCandidate[]): Map<string, number> {
  const out = new Map<string, number>();
  if (list.length === 0) return out;
  const per = list.map((c) => c.pkg.pricePerMeal);
  const minP = Math.min(...per);
  const maxP = Math.max(...per);
  const dists = list.map((c) => c.distanceKm).filter((d): d is number => d !== null);
  const maxD = dists.length ? Math.max(...dists, 0.1) : 1;
  for (const c of list) {
    const cheap = maxP === minP ? 1 : (maxP - c.pkg.pricePerMeal) / (maxP - minP);
    const rating = (c.kitchen.rating > 0 ? c.kitchen.rating : 3.5) / 5;
    const near = c.distanceKm === null ? 0.5 : 1 - Math.min(1, c.distanceKm / maxD);
    const disc = c.pkg.discountPercent / MAX_DISCOUNT_PERCENT;
    out.set(c.pkg.id, Math.round((0.45 * cheap + 0.25 * rating + 0.15 * near + 0.15 * disc) * 100));
  }
  return out;
}

export function packageView(pkg: MealPackage, startMs = Date.now() + DAY_MS) {
  const dates = deliveryDates(startMs, pkg.durationDays, pkg.daysOfWeek);
  return {
    id: pkg.id,
    name: pkg.name,
    description: pkg.description || undefined,
    mealDays: pkg.durationDays,
    meals: pkg.slots,
    weekdays: weekdaysSummary(pkg.daysOfWeek),
    totalMeals: pkg.mealsTotal,
    priceBdt: pkg.price,
    priceWithoutDiscountBdt: pkg.discountPercent > 0 ? pkg.basePrice : undefined,
    discountPercent: pkg.discountPercent || undefined,
    pricePerMealBdt: pkg.pricePerMeal,
    pricePerMealBySlot: pkg.slotPrices,
    ifStartedTomorrow: dates.length ? { firstDay: dates[0], lastDay: dates[dates.length - 1] } : undefined,
  };
}

// ---- the customer's own plans ----

const SUB_FIELDS = [
  "chefId", "chefName", "plan", "packageName", "packageId", "durationDays", "slots", "daysOfWeek",
  "mealsPerWeek", "mealType", "mealsTotal", "totalPrice", "discountPercent", "status", "isActive",
  "startDate", "deliveryDates", "endsAt", "deliveredSlots", "paymentMethod", "paymentTransactionId",
  "startedAt", "cancelReason", "scheduleSummary",
];

export async function loadMySubscriptions(db: Firestore, uid: string): Promise<FsDoc[]> {
  const docs = await db.query("subscriptions", {
    filters: [{ field: "customerId", op: "EQUAL", value: uid }],
    select: SUB_FIELDS,
    limit: 50,
  });
  return docs.sort((a, b) => num(b.data.startedAt) - num(a.data.startedAt));
}

const NEXT_STEP: Record<string, string> = {
  "Payment Submitted": "The kitchen is checking the payment in its own bKash/Nagad app; the plan starts when it accepts.",
  "Pending Chef Approval": "Custom plan request - the chef confirms it and asks for the payment in the TiffinBox chat.",
  Active: "Running. The chef ticks each meal as delivered; the customer sees it in My Subscriptions.",
  Completed: "Finished. The customer can pick a new plan in the app (Meal Plans).",
  Cancelled: "Cancelled.",
};

export function subscriptionView(doc: FsDoc, now = Date.now()) {
  const d = doc.data;
  const status = effectiveStatus(String(d.status ?? (d.isActive === false ? "Cancelled" : "Active")), num(d.endsAt), now);
  const dates = strList(d.deliveryDates);
  const delivered = strList(d.deliveredSlots);
  const today = dhakaDay(now).key;
  const isPackage = typeof d.packageId === "string" && d.packageId !== "";
  return {
    id: doc.id,
    kitchen: cleanText(d.chefName, 80),
    kitchenId: d.chefId,
    plan: isPackage ? cleanText(d.packageName, 60) : `${String(d.plan ?? "")} custom plan`,
    meals: isPackage ? strList(d.slots) : String(d.mealType ?? ""),
    weekdays: isPackage ? weekdaysSummary(strList(d.daysOfWeek)) : cleanText(d.scheduleSummary, 120) || undefined,
    totalBdt: num(d.totalPrice),
    discountPercent: num(d.discountPercent) || undefined,
    status,
    startDay: d.startDate || undefined,
    lastDay: dates.length ? dates[dates.length - 1] : undefined,
    delivered: isPackage ? `${delivered.length}/${num(d.mealsTotal)}` : undefined,
    today: isPackage && status === "Active" && dates.includes(today)
      ? strList(d.slots).map((s) => `${s}: ${delivered.includes(`${today}|${s}`) ? "delivered" : "not yet"}`)
      : undefined,
    nextDeliveryDay: status === "Active" ? dates.find((x) => x > today) : undefined,
    paymentTrxId: d.paymentTransactionId || undefined,
    cancelReason: status === "Cancelled" ? d.cancelReason || undefined : undefined,
    whatNext: NEXT_STEP[status] ?? "",
  };
}
