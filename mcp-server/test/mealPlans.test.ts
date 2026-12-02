// Mirrors app/src/test/.../domain/MealPackagesTest.kt, plus the agent-only parts.
import { describe, expect, it } from "vitest";
import type { Kitchen } from "../src/catalog";
import {
  basePrice,
  deliveryDates,
  effectiveStatus,
  finalPrice,
  mealsTotal,
  pricePerMeal,
  subscriptionView,
  toPackage,
  valueScores,
  weekdaysSummary,
  type PlanCandidate,
} from "../src/mealPlans";

const dhaka = (y: number, m: number, d: number, h = 10) => Date.UTC(y, m - 1, d, h - 6);

describe("MealPackages (MealPackagesTest.kt)", () => {
  it("pricing", () => {
    const prices = { Lunch: 120, Dinner: 100 };
    const slots = ["Lunch", "Dinner"];
    expect(mealsTotal(15, slots)).toBe(30);
    expect(basePrice(15, slots, prices)).toBe(3300);
    expect(finalPrice(3300, 10)).toBe(2970);
    expect(pricePerMeal(2970, 30)).toBe(99);
    expect(finalPrice(3300, 80)).toBe(1650);
    expect(finalPrice(3300, -5)).toBe(3300);
  });

  it("delivery dates skip Friday", () => {
    const dates = deliveryDates(dhaka(2026, 12, 3), 3, ["Sat", "Sun", "Mon", "Tue", "Wed", "Thu"]);
    expect(dates).toEqual(["2026-12-03", "2026-12-05", "2026-12-06"]);
  });

  it("uses the Dhaka day", () => {
    expect(deliveryDates(Date.UTC(2026, 11, 3, 20), 1, ["Sat", "Sun", "Mon", "Tue", "Wed", "Thu", "Fri"])).toEqual(["2026-12-04"]);
  });

  it("no weekdays, no dates", () => {
    expect(deliveryDates(dhaka(2026, 12, 3), 5, [])).toEqual([]);
  });

  it("weekday summary", () => {
    expect(weekdaysSummary(["Thu", "Sat", "Sun", "Mon", "Tue", "Wed"])).toBe("Sat-Thu");
    expect(weekdaysSummary(["Sat", "Sun", "Mon", "Tue", "Wed", "Thu", "Fri"])).toBe("Every day");
    expect(weekdaysSummary(["Mon", "Sat"])).toBe("Sat, Mon");
  });
});

describe("agent view of packages", () => {
  it("recomputes the price from slot prices, ignoring a tampered stored price", () => {
    const pkg = toPackage({
      id: "p1",
      data: {
        chefId: "k1", name: "Student lunch", durationDays: 10, slots: ["Lunch", "Snack"], daysOfWeek: ["Sat", "Sun"],
        slotPrices: { Lunch: 100 }, discountPercent: 90, price: 1,
      },
    } as never);
    expect(pkg).not.toBeNull();
    expect(pkg!.slots).toEqual(["Lunch"]);
    expect(pkg!.basePrice).toBe(1000);
    expect(pkg!.discountPercent).toBe(50);
    expect(pkg!.price).toBe(500);
    expect(pkg!.pricePerMeal).toBe(50);
  });

  it("drops packages without meals or price", () => {
    expect(toPackage({ id: "x", data: { chefId: "k", durationDays: 7, slots: [] } } as never)).toBeNull();
    expect(toPackage({ id: "y", data: { chefId: "k", durationDays: 7, slots: ["Lunch"], slotPrices: {} } } as never)).toBeNull();
  });

  it("best value prefers cheaper per meal, then rating", () => {
    const k = (id: string, rating: number) => ({ id, name: id, rating, specialty: [] }) as unknown as Kitchen;
    const mk = (id: string, per: number, discount = 0) =>
      toPackage({ id, data: { chefId: "k", durationDays: 10, slots: ["Lunch"], daysOfWeek: ["Sat"], slotPrices: { Lunch: per }, discountPercent: discount } } as never)!;
    const list: PlanCandidate[] = [
      { pkg: mk("cheap", 80), kitchen: k("a", 4), distanceKm: 2 },
      { pkg: mk("dear", 150), kitchen: k("b", 4), distanceKm: 2 },
    ];
    const s = valueScores(list);
    expect(s.get("cheap")!).toBeGreaterThan(s.get("dear")!);
  });

  it("an Active plan past its end is Completed", () => {
    expect(effectiveStatus("Active", 1000, 2000)).toBe("Completed");
    expect(effectiveStatus("Active", 0, 2000)).toBe("Active");
    expect(effectiveStatus("Payment Submitted", 1000, 2000)).toBe("Payment Submitted");
  });

  it("subscription view shows progress and today's meals", () => {
    const now = dhaka(2026, 12, 5, 12);
    const v = subscriptionView(
      {
        id: "s1",
        data: {
          chefName: "Rashida", packageId: "p1", packageName: "Lunch week", slots: ["Lunch"], daysOfWeek: ["Sat", "Sun"],
          status: "Active", mealsTotal: 3, deliveryDates: ["2026-12-05", "2026-12-06", "2026-12-12"],
          deliveredSlots: ["2026-12-05|Lunch"], endsAt: dhaka(2026, 12, 12, 23), totalPrice: 300,
        },
      } as never,
      now,
    );
    expect(v.status).toBe("Active");
    expect(v.delivered).toBe("1/3");
    expect(v.today).toEqual(["Lunch: delivered"]);
    expect(v.nextDeliveryDay).toBe("2026-12-06");
  });
});
