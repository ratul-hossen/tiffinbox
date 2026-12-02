import { useMemo, useState } from "react";
import { doc, updateDoc } from "firebase/firestore";
import { Check, Ban, RotateCcw, Trash2 } from "lucide-react";
import { db } from "../firebase";
import { useCollection } from "../hooks/useCollection";
import type { Subscription } from "../types";
import { logActivity } from "../lib/activityLog";
import { softDelete } from "../lib/recycleBin";
import { formatCurrency, formatDate } from "../lib/format";
import Badge from "./ui/Badge";
import MealPackagesView from "./MealPackagesView";

interface Props {
  search: string;
}

type Filter = "all" | "active" | "pending" | "completed" | "inactive";

/** Package plans wait for the chef's payment check; old custom plans for the chef's approval. */
function isPendingSub(s: Subscription): boolean {
  if (s.status === "Payment Submitted" || s.status === "Pending Chef Approval") return true;
  return !s.packageId && s.isApprovedByChef === false && s.status !== "Cancelled";
}

/** An Active plan whose last delivery day is over counts as Completed (the app records it lazily). */
function effectiveStatus(s: Subscription): string {
  if (s.status === "Active" && (s.endsAt ?? 0) > 0 && Date.now() > (s.endsAt ?? 0)) return "Completed";
  return s.status ?? (s.isActive ? "Active" : "Cancelled");
}

export default function SubscriptionsPage({ search }: Props) {
  const [view, setView] = useState<"plans" | "packages">("plans");
  return (
    <div className="space-y-4">
      <div className="inline-flex rounded-xl border border-apple-border2 p-1 bg-apple-surface">
        {(
          [
            ["plans", "Customer plans"],
            ["packages", "Kitchen packages"],
          ] as const
        ).map(([v, label]) => (
          <button
            key={v}
            onClick={() => setView(v)}
            className={`text-sm px-3 py-1.5 rounded-lg ${view === v ? "bg-apple-blue text-white" : "text-apple-secondary hover:bg-apple-hover"}`}
          >
            {label}
          </button>
        ))}
      </div>
      {view === "plans" ? <SubscriptionPlans search={search} /> : <MealPackagesView search={search} />}
    </div>
  );
}

function SubscriptionPlans({ search }: Props) {
  const { data: subscriptions, loading, error } = useCollection<Subscription>("subscriptions");
  const [activeFilter, setActiveFilter] = useState<Filter>("all");
  const [busyId, setBusyId] = useState<string | null>(null);

  const filtered = useMemo(() => {
    const q = search.trim().toLowerCase();
    return subscriptions.filter((s) => {
      const isPending = isPendingSub(s);
      const st = effectiveStatus(s);
      if (activeFilter === "active" && (st !== "Active" || isPending)) return false;
      if (activeFilter === "pending" && !isPending) return false;
      if (activeFilter === "completed" && st !== "Completed") return false;
      if (activeFilter === "inactive" && st !== "Cancelled") return false;
      if (q) {
        const haystack = `${s.chefName ?? ""} ${s.chefId ?? ""} ${s.customerName ?? ""} ${s.customerPhone ?? ""} ${s.deliveryAddress ?? ""} ${s.paymentMethod ?? ""} ${s.paymentTransactionId ?? ""} ${s.plan ?? ""} ${s.packageName ?? ""} ${s.scheduleSummary ?? ""} ${s.status ?? ""} ${s.id}`.toLowerCase();
        if (!haystack.includes(q)) return false;
      }
      return true;
    });
  }, [subscriptions, activeFilter, search]);

  async function toggleStatus(subId: string, makeActive: boolean) {
    const actionLabel = makeActive ? "Reactivate" : "Force-cancel";
    if (!confirm(`${actionLabel} this subscription?`)) return;
    setBusyId(subId);
    try {
      await updateDoc(doc(db, "subscriptions", subId), {
        isActive: makeActive,
        isApprovedByChef: makeActive,
        status: makeActive ? "Active" : "Cancelled"
      });
      await logActivity(`${actionLabel}led subscription`, "subscriptions", subId);
    } catch (err) {
      alert(err instanceof Error ? err.message : "Failed to update subscription status.");
    } finally {
      setBusyId(null);
    }
  }

  async function rejectSubscription(subId: string) {
    if (!confirm("Reject and cancel this subscription request?")) return;
    setBusyId(subId);
    try {
      await updateDoc(doc(db, "subscriptions", subId), {
        isActive: false,
        isApprovedByChef: false,
        status: "Cancelled"
      });
      await logActivity("Rejected subscription request", "subscriptions", subId);
    } catch (err) {
      alert(err instanceof Error ? err.message : "Failed to reject subscription.");
    } finally {
      setBusyId(null);
    }
  }

  async function approveSubscription(subId: string) {
    if (!confirm("Approve and activate this subscription?")) return;
    setBusyId(subId);
    try {
      await updateDoc(doc(db, "subscriptions", subId), {
        isActive: true,
        isApprovedByChef: true,
        status: "Active"
      });
      await logActivity("Approved custom subscription", "subscriptions", subId);
    } catch (err) {
      alert(err instanceof Error ? err.message : "Failed to approve subscription.");
    } finally {
      setBusyId(null);
    }
  }

  /** Auto-cancels the subscription and moves it to the Recycle Bin */
  async function removeSubscription(sub: Subscription) {
    const customer = sub.customerName || sub.customerId || "customer";
    if (!confirm(`Delete subscription for ${customer}? It will be auto-cancelled and moved to the Recycle Bin.`)) return;
    setBusyId(sub.id);
    try {
      const cancelledSub = {
        ...sub,
        isActive: false,
        isApprovedByChef: false,
        status: "Cancelled"
      };
      await softDelete(
        "subscriptions",
        sub.id,
        cancelledSub,
        `Subscription: ${sub.customerName || sub.customerId || sub.id} (${sub.plan ?? "Plan"})`
      );
      await logActivity("Deleted subscription (auto-cancelled and moved to recycle bin)", "subscriptions", sub.id);
    } catch (err) {
      alert(err instanceof Error ? err.message : "Failed to delete subscription.");
    } finally {
      setBusyId(null);
    }
  }

  const cancelledSubscriptions = useMemo(
    () => subscriptions.filter((s) => s.status === "Cancelled" || (!s.isActive && s.isApprovedByChef !== false && s.status !== "Pending Chef Approval")),
    [subscriptions]
  );

  async function removeAllCancelled() {
    if (cancelledSubscriptions.length === 0) return;
    if (!confirm(`Move all ${cancelledSubscriptions.length} cancelled subscription(s) to the Recycle Bin?`)) return;
    setBusyId("__bulk__");
    try {
      for (const s of cancelledSubscriptions) {
        await softDelete(
          "subscriptions",
          s.id,
          { ...s, isActive: false, isApprovedByChef: false, status: "Cancelled" },
          `Subscription: ${s.customerName || s.customerId || s.id} (${s.plan ?? "Plan"})`
        );
      }
      await logActivity(`Moved ${cancelledSubscriptions.length} cancelled subscriptions to recycle bin`, "subscriptions", "__bulk__");
    } catch (err) {
      alert(err instanceof Error ? err.message : "Failed to clear cancelled subscriptions.");
    } finally {
      setBusyId(null);
    }
  }

  if (loading) return <p className="text-sm text-apple-secondary">Loading subscriptions…</p>;
  if (error) return <p className="text-sm text-apple-red">Error: {error}</p>;

  return (
    <div className="space-y-4">
      <div className="flex items-center justify-between flex-wrap gap-2">
        <p className="text-sm text-apple-secondary">{filtered.length} subscriptions</p>
        <div className="flex items-center gap-2">
          {cancelledSubscriptions.length > 0 && (
            <button
              onClick={removeAllCancelled}
              disabled={busyId === "__bulk__"}
              className="text-xs text-apple-red border border-apple-red/30 hover:bg-apple-red/10 rounded-lg px-2.5 py-1.5 transition-colors duration-150 inline-flex items-center gap-1 disabled:opacity-50"
            >
              <Trash2 size={13} /> Clear cancelled ({cancelledSubscriptions.length})
            </button>
          )}
          <select
            value={activeFilter}
            onChange={(e) => setActiveFilter(e.target.value as Filter)}
            className="text-sm border border-apple-border2 rounded-lg px-3 py-1.5 bg-apple-surface focus:outline-none focus:ring-2 focus:ring-apple-blue/50 transition-all duration-150"
          >
            <option value="all">All</option>
            <option value="active">Active</option>
            <option value="pending">Waiting for the chef</option>
            <option value="completed">Completed</option>
            <option value="inactive">Cancelled</option>
          </select>
        </div>
      </div>

      <div className="bg-apple-surface rounded-2xl border border-apple-border shadow-card overflow-x-auto">
        <table className="w-full text-sm">
          <thead>
            <tr className="text-left text-xs text-apple-secondary border-b border-apple-border">
              <th className="px-4 py-3">Customer</th>
              <th className="px-4 py-3">Chef</th>
              <th className="px-4 py-3">Plan</th>
              <th className="px-4 py-3">Meal / Schedule</th>
              <th className="px-4 py-3">Meals/wk</th>
              <th className="px-4 py-3">Total</th>
              <th className="px-4 py-3">Payment</th>
              <th className="px-4 py-3">Started</th>
              <th className="px-4 py-3">Status</th>
              <th className="px-4 py-3 text-right">Actions</th>
            </tr>
          </thead>
          <tbody>
            {filtered.map((sub) => {
              const isPending = isPendingSub(sub);
              const st = effectiveStatus(sub);
              const delivered = sub.deliveredSlots?.length ?? 0;
              return (
                <tr key={sub.id} className="border-b border-apple-border last:border-0">
                  <td className="px-4 py-3">
                    <div className="font-medium text-apple-text">{sub.customerName || sub.customerId || "–"}</div>
                    {sub.customerPhone && <div className="text-xs text-apple-secondary">{sub.customerPhone}</div>}
                    {sub.deliveryAddress && <div className="text-xs text-apple-secondary truncate max-w-xs">{sub.deliveryAddress}</div>}
                  </td>
                  <td className="px-4 py-3">{sub.chefName ?? sub.chefId}</td>
                  <td className="px-4 py-3 text-apple-secondary">
                    {sub.packageId ? (
                      <>
                        <div className="text-apple-text">{sub.packageName}</div>
                        <div className="text-xs">
                          {sub.durationDays} meal days{(sub.discountPercent ?? 0) > 0 ? ` · ${sub.discountPercent}% off` : ""}
                        </div>
                        {(sub.mealsTotal ?? 0) > 0 && (
                          <div className="mt-1 w-28">
                            <div className="h-1.5 rounded-full bg-apple-hover overflow-hidden">
                              <div
                                className="h-full bg-apple-green"
                                style={{ width: `${Math.min(100, (delivered / (sub.mealsTotal ?? 1)) * 100)}%` }}
                              />
                            </div>
                            <div className="text-[11px]">
                              {delivered}/{sub.mealsTotal} delivered
                            </div>
                          </div>
                        )}
                      </>
                    ) : (
                      sub.plan
                    )}
                  </td>
                  <td className="px-4 py-3 text-apple-secondary">
                    <div>{sub.mealType ?? "–"}</div>
                    {sub.scheduleSummary && (
                      <div className="text-[11px] text-apple-secondary font-mono mt-0.5 leading-tight max-w-[200px]" title={sub.scheduleSummary}>
                        🗓️ {sub.scheduleSummary}
                      </div>
                    )}
                  </td>
                  <td className="px-4 py-3">{sub.mealsPerWeek ?? "–"}</td>
                  <td className="px-4 py-3">{formatCurrency(sub.totalPrice ?? 0)}</td>
                  <td className="px-4 py-3">
                    <span className="text-xs font-medium text-apple-text">{sub.paymentMethod ?? "COD"}</span>
                    {sub.paymentTransactionId && (
                      <div className="text-xs text-apple-secondary font-mono">{sub.paymentTransactionId}</div>
                    )}
                    {sub.paymentSenderLast4 && <div className="text-xs text-apple-secondary">from …{sub.paymentSenderLast4}</div>}
                    {sub.payTo && <div className="text-xs text-apple-secondary">to kitchen {sub.payTo}</div>}
                    {sub.cancelReason === "payment_not_received" && (
                      <div className="text-xs text-apple-red">
                        Chef: payment not received{sub.chefCancelNote ? ` - "${sub.chefCancelNote}"` : ""}
                      </div>
                    )}
                  </td>
                  <td className="px-4 py-3 text-apple-secondary">
                    <div>{sub.startDate || formatDate(sub.startedAt)}</div>
                    {sub.endsAt ? <div className="text-xs">ends {formatDate(sub.endsAt)}</div> : null}
                  </td>
                  <td className="px-4 py-3">
                    {isPending ? (
                      <Badge tone="amber">{sub.packageId ? "Chef checking payment" : "Pending Approval"}</Badge>
                    ) : st === "Completed" ? (
                      <Badge tone="blue">Completed</Badge>
                    ) : (
                      <Badge tone={st === "Active" ? "green" : "neutral"}>{st === "Active" ? "Active" : "Cancelled"}</Badge>
                    )}
                  </td>
                  <td className="px-4 py-3">
                    <div className="flex items-center justify-end gap-3 text-xs font-medium">
                      {isPending && !sub.packageId ? (
                        <>
                          <button
                            onClick={() => approveSubscription(sub.id)}
                            disabled={busyId === sub.id}
                            className="inline-flex items-center gap-1 text-apple-green hover:underline disabled:opacity-50"
                          >
                            <Check size={13} /> Approve
                          </button>
                          <button
                            onClick={() => rejectSubscription(sub.id)}
                            disabled={busyId === sub.id}
                            className="inline-flex items-center gap-1 text-apple-amber hover:underline disabled:opacity-50"
                          >
                            <Ban size={13} /> Reject
                          </button>
                        </>
                      ) : isPending || st === "Completed" ? null : st === "Active" ? (
                        <button
                          onClick={() => toggleStatus(sub.id, false)}
                          disabled={busyId === sub.id}
                          className="inline-flex items-center gap-1 text-apple-amber hover:underline disabled:opacity-50"
                        >
                          <Ban size={13} /> Cancel
                        </button>
                      ) : (
                        <button
                          onClick={() => toggleStatus(sub.id, true)}
                          disabled={busyId === sub.id}
                          className="inline-flex items-center gap-1 text-apple-blue hover:underline disabled:opacity-50"
                        >
                          <RotateCcw size={13} /> Reactivate
                        </button>
                      )}

                      <button
                        onClick={() => removeSubscription(sub)}
                        disabled={busyId === sub.id}
                        className="inline-flex items-center gap-1 text-apple-red hover:underline disabled:opacity-50"
                        title="Delete and move to Recycle Bin"
                      >
                        <Trash2 size={13} /> Delete
                      </button>
                    </div>
                  </td>
                </tr>
              );
            })}
          </tbody>
        </table>
        {filtered.length === 0 && (
          <p className="text-sm text-apple-secondary px-4 py-6">No subscriptions match this filter.</p>
        )}
      </div>
    </div>
  );
}
