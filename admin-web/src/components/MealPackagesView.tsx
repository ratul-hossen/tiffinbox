import { useMemo, useState } from "react";
import { useCollection } from "../hooks/useCollection";
import type { MealPackage, Subscription } from "../types";
import { formatCurrency, formatDate } from "../lib/format";
import Badge from "./ui/Badge";
import StatCard from "./StatCard";

/**
 * Subscriptions -> Packages: every kitchen's own meal packages (chefs make
 * them in the app; the admin only looks). One card per kitchen with each
 * package's length, meals, weekdays, price, discount and how many customers
 * are on it, plus the money those plans brought in.
 */

const WEEK = ["Sat", "Sun", "Mon", "Tue", "Wed", "Thu", "Fri"];
const PAID = new Set(["Active", "Completed"]);

function weekdaysText(days?: string[]): string {
  const idx = WEEK.map((d, i) => (days?.includes(d) ? i : -1)).filter((i) => i >= 0);
  if (idx.length === 0) return "-";
  if (idx.length === 7) return "Every day";
  const contiguous = idx.every((v, i) => i === 0 || v === idx[i - 1] + 1);
  return contiguous && idx.length >= 3 ? `${WEEK[idx[0]]}-${WEEK[idx[idx.length - 1]]}` : idx.map((i) => WEEK[i]).join(", ");
}

interface KitchenGroup {
  chefId: string;
  kitchenName: string;
  packages: MealPackage[];
  running: number;
  waiting: number;
  revenue: number;
}

export default function MealPackagesView({ search }: { search: string }) {
  const { data: packages, loading, error } = useCollection<MealPackage>("meal_packages");
  const { data: subs } = useCollection<Subscription>("subscriptions");
  const [showHidden, setShowHidden] = useState(true);

  const subsByPackage = useMemo(() => {
    const m = new Map<string, Subscription[]>();
    for (const s of subs) {
      if (!s.packageId) continue;
      const list = m.get(s.packageId) ?? [];
      list.push(s);
      m.set(s.packageId, list);
    }
    return m;
  }, [subs]);

  const groups = useMemo<KitchenGroup[]>(() => {
    const q = search.trim().toLowerCase();
    const byChef = new Map<string, KitchenGroup>();
    for (const p of packages) {
      if (!showHidden && p.isActive === false) continue;
      const hay = `${p.kitchenName ?? ""} ${p.name ?? ""} ${p.description ?? ""} ${p.chefId ?? ""}`.toLowerCase();
      if (q && !hay.includes(q)) continue;
      const key = p.chefId ?? "?";
      const g = byChef.get(key) ?? { chefId: key, kitchenName: p.kitchenName || key, packages: [], running: 0, waiting: 0, revenue: 0 };
      g.packages.push(p);
      for (const s of subsByPackage.get(p.id) ?? []) {
        if (s.status === "Active") g.running++;
        if (s.status === "Payment Submitted") g.waiting++;
        if (PAID.has(s.status ?? "")) g.revenue += s.totalPrice ?? 0;
      }
      byChef.set(key, g);
    }
    for (const g of byChef.values()) g.packages.sort((a, b) => (a.durationDays ?? 0) - (b.durationDays ?? 0));
    return [...byChef.values()].sort((a, b) => b.running - a.running || a.kitchenName.localeCompare(b.kitchenName));
  }, [packages, subsByPackage, search, showHidden]);

  const totals = useMemo(() => {
    const active = packages.filter((p) => p.isActive !== false);
    const kitchens = new Set(active.map((p) => p.chefId)).size;
    const withDiscount = active.filter((p) => (p.discountPercent ?? 0) > 0);
    const avgDiscount = withDiscount.length
      ? Math.round(withDiscount.reduce((n, p) => n + (p.discountPercent ?? 0), 0) / withDiscount.length)
      : 0;
    const pkgSubs = subs.filter((s) => s.packageId);
    return {
      packages: active.length,
      kitchens,
      avgDiscount,
      running: pkgSubs.filter((s) => s.status === "Active").length,
      waiting: pkgSubs.filter((s) => s.status === "Payment Submitted").length,
      revenue: pkgSubs.filter((s) => PAID.has(s.status ?? "")).reduce((n, s) => n + (s.totalPrice ?? 0), 0),
    };
  }, [packages, subs]);

  if (loading) return <p className="text-sm text-apple-secondary">Loading packages…</p>;
  if (error) return <p className="text-sm text-apple-red">Error: {error}</p>;

  return (
    <div className="space-y-5">
      <div className="grid grid-cols-2 md:grid-cols-3 xl:grid-cols-6 gap-3">
        <StatCard label="Live packages" value={totals.packages} />
        <StatCard label="Kitchens with packages" value={totals.kitchens} />
        <StatCard label="Avg discount" value={`${totals.avgDiscount}%`} />
        <StatCard label="Running plans" value={totals.running} />
        <StatCard label="Payment to check (chef)" value={totals.waiting} />
        <StatCard label="Package sales" value={formatCurrency(totals.revenue)} />
      </div>

      <div className="flex items-center justify-between">
        <p className="text-sm text-apple-secondary">
          Chefs make and price these in the app (dashboard → Meal packages). Read-only here.
        </p>
        <label className="text-sm text-apple-secondary inline-flex items-center gap-2">
          <input type="checkbox" checked={showHidden} onChange={(e) => setShowHidden(e.target.checked)} /> Show hidden
        </label>
      </div>

      {groups.length === 0 && <p className="text-sm text-apple-secondary">No packages match.</p>}

      {groups.map((g) => (
        <section key={g.chefId} className="bg-apple-surface rounded-2xl border border-apple-border shadow-card p-4 space-y-3">
          <div className="flex items-center justify-between flex-wrap gap-2">
            <div>
              <h3 className="font-semibold text-apple-text">{g.kitchenName}</h3>
              <p className="text-xs text-apple-secondary">
                {g.packages.length} package{g.packages.length === 1 ? "" : "s"} · {g.running} running · {g.waiting} waiting for
                the chef · {formatCurrency(g.revenue)} sold
              </p>
            </div>
          </div>

          <div className="grid gap-3 sm:grid-cols-2 xl:grid-cols-3">
            {g.packages.map((p) => {
              const list = subsByPackage.get(p.id) ?? [];
              const running = list.filter((s) => s.status === "Active").length;
              const ever = list.filter((s) => PAID.has(s.status ?? "")).length;
              const maxDays = Math.max(...g.packages.map((x) => x.durationDays ?? 0), 1);
              return (
                <div key={p.id} className="rounded-xl border border-apple-border2 p-3 space-y-2">
                  <div className="flex items-start justify-between gap-2">
                    <div className="font-medium text-apple-text">{p.name || "Untitled"}</div>
                    {p.isActive === false ? <Badge tone="neutral">Hidden</Badge> : <Badge tone="green">Live</Badge>}
                  </div>
                  {p.description && <p className="text-xs text-apple-secondary">{p.description}</p>}
                  {/* Length bar: how long this package is next to the kitchen's longest one. */}
                  <div className="h-1.5 rounded-full bg-apple-hover overflow-hidden">
                    <div className="h-full bg-apple-blue" style={{ width: `${((p.durationDays ?? 0) / maxDays) * 100}%` }} />
                  </div>
                  <div className="text-xs text-apple-secondary">
                    {p.durationDays} meal days · {(p.slots ?? []).join(" + ")} · {weekdaysText(p.daysOfWeek)}
                  </div>
                  <div className="flex items-baseline gap-2">
                    {(p.discountPercent ?? 0) > 0 && (
                      <span className="text-xs line-through text-apple-secondary">{formatCurrency(p.basePrice ?? 0)}</span>
                    )}
                    <span className="text-lg font-semibold text-apple-text">{formatCurrency(p.price ?? 0)}</span>
                    {(p.discountPercent ?? 0) > 0 && <Badge tone="amber">{p.discountPercent}% off</Badge>}
                  </div>
                  <div className="text-xs text-apple-secondary">
                    {formatCurrency(p.pricePerMeal ?? 0)}/meal · {p.mealsTotal} meals ·{" "}
                    {Object.entries(p.slotPrices ?? {})
                      .map(([slot, v]) => `${slot} ${formatCurrency(v)}`)
                      .join(", ")}
                  </div>
                  <div className="text-xs">
                    <span className="font-medium text-apple-text">{running}</span> running ·{" "}
                    <span className="font-medium text-apple-text">{ever}</span> sold · updated {formatDate(p.updatedAt)}
                  </div>
                </div>
              );
            })}
          </div>
        </section>
      ))}
    </div>
  );
}
