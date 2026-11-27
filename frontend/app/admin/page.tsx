"use client";

import { useCallback, useEffect, useState } from "react";
import { motion } from "motion/react";
import { api, errorMessage, money, type AdminOverview } from "@/lib/api";
import { Stagger, StaggerItem } from "../components/motion";
import { IconCheck, IconClose } from "../components/Icons";

export default function AdminOverviewPage() {
  const [data, setData] = useState<AdminOverview | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [currency, setCurrency] = useState("XAF");

  const load = useCallback(async () => {
    try {
      setData(await api.adminOverview(currency));
      setError(null);
    } catch (e) {
      setError(errorMessage(e));
    }
  }, [currency]);

  useEffect(() => {
    load();
    const t = setInterval(load, 15000);
    return () => clearInterval(t);
  }, [load]);

  if (!data) return <div className="loading">{error ?? "Loading overview…"}</div>;

  const pick = (list: { currency: string; amount: number }[]) => list.find((x) => x.currency === currency)?.amount ?? 0;
  const row = (type: string) => data.byType.find((t) => t.type === type && t.currency === currency);
  const volume = ["DEPOSIT", "WITHDRAWAL", "TRANSFER"].reduce((s, t) => s + (row(t)?.volume ?? 0), 0);

  return (
    <>
      <header className="admin-head">
        <div><h1>Overview</h1><p className="muted">Live view of the platform. Refreshes every 15 seconds.</p></div>
        <div className="seg" role="tablist" aria-label="Currency">
          {["XAF", "USD", "EUR"].map((c) => (
            <button key={c} role="tab" aria-selected={currency === c} onClick={() => setCurrency(c)}>{c}</button>
          ))}
        </div>
      </header>
      {error && <div className="error" style={{ marginBottom: 14 }}>{error}</div>}

      <Stagger className="admin-kpis">
        <Kpi tone="lime" label="Fees earned" value={money(pick(data.feesEarned), currency)} sub="2% on top-ups and cash-outs" />
        <Kpi tone="dark" label="Customer funds held" value={money(pick(data.customerFunds), currency)} sub="What MiniPay owes its users" />
        <Kpi label="Payment volume" value={money(volume, currency)} sub="Deposits + withdrawals + transfers" />
        <Kpi label="Users" value={String(data.users)} sub={`${data.verifiedUsers} verified · ${data.frozenUsers} frozen`} />
      </Stagger>

      <div className="admin-grid">
        <section className="panel">
          <div className="panel-head"><h2>Daily payment volume ({currency}, last 14 days)</h2></div>
          <DailyBars days={data.last14Days} currency={currency} />
        </section>

        <section className="panel">
          <div className="panel-head"><h2>Ledger health</h2></div>
          <div className={`health ${data.ledgerBalanced ? "ok" : "bad"}`}>
            <span className="ic">{data.ledgerBalanced ? <IconCheck size={20} /> : <IconClose size={20} />}</span>
            <div>
              <b>{data.ledgerBalanced ? "Books balance" : "Books DO NOT balance"}</b>
              <small>Total debits = total credits across every account</small>
            </div>
          </div>
          <table className="data-table num" style={{ marginTop: 10 }}>
            <tbody>
              <tr><td>All debits</td><td>{data.totalDebits.toLocaleString()}</td></tr>
              <tr><td>All credits</td><td>{data.totalCredits.toLocaleString()}</td></tr>
              <tr><td>Settlement ({currency})</td><td>{money(pick(data.settlement), currency)}</td></tr>
              <tr><td>Pending money requests</td><td>{data.pendingRequests}</td></tr>
            </tbody>
          </table>
          <p className="hint" style={{ marginBottom: 0 }}>
            Settlement is the mirror of money that entered or left through MTN/Orange/cards: it goes negative as customers top up.
          </p>
        </section>
      </div>

      <section className="panel">
        <div className="panel-head"><h2>By transaction type ({currency})</h2></div>
        <table className="data-table num">
          <thead><tr><th>Type</th><th>Count</th><th>Volume</th></tr></thead>
          <tbody>
            {["DEPOSIT", "WITHDRAWAL", "TRANSFER", "FEE"].map((t) => (
              <tr key={t}><td>{t.toLowerCase()}</td><td>{row(t)?.count ?? 0}</td><td>{money(row(t)?.volume ?? 0, currency)}</td></tr>
            ))}
          </tbody>
        </table>
      </section>
    </>
  );
}

function Kpi({ label, value, sub, tone }: { label: string; value: string; sub: string; tone?: "lime" | "dark" }) {
  return (
    <StaggerItem className={`admin-kpi ${tone ?? ""}`}>
      <small>{label}</small>
      <b className="num">{value}</b>
      <span>{sub}</span>
    </StaggerItem>
  );
}

/** One series (payment volume per day), single hue, thin bars with rounded tops, hover tooltip, table fallback via title. */
function DailyBars({ days, currency }: { days: AdminOverview["last14Days"]; currency: string }) {
  const [active, setActive] = useState<number | null>(null);
  const max = Math.max(1, ...days.map((d) => d.volume));
  const a = active === null ? null : days[active];
  if (days.every((d) => d.volume === 0)) return <div className="empty">No payments in the last 14 days.</div>;
  return (
    <div className="daily" onMouseLeave={() => setActive(null)}>
      {days.map((d, i) => (
        <button key={d.date} className={`daily-col ${active === i ? "on" : ""}`} onMouseEnter={() => setActive(i)}
                onFocus={() => setActive(i)} onClick={() => setActive(i)}
                aria-label={`${d.date}: ${money(d.volume, currency)} in ${d.count} payments, fees ${money(d.fees, currency)}`}>
          <motion.span className="daily-bar" initial={{ height: 0 }}
                       animate={{ height: `${Math.max(d.volume > 0 ? 3 : 0, (d.volume / max) * 100)}%` }}
                       transition={{ type: "spring", stiffness: 120, damping: 18, delay: i * 0.03 }} />
          <span className="daily-x">{new Date(d.date + "T00:00:00Z").getUTCDate()}</span>
        </button>
      ))}
      {a && (
        <div className="tip" style={{ left: `${((active! + 0.5) / days.length) * 100}%`, top: 0,
          transform: active! > days.length * 0.7 ? "translate(calc(-100% + 16px), -100%)" : active! < days.length * 0.3 ? "translate(-16px, -100%)" : undefined }}>
          <b>{new Date(a.date + "T00:00:00Z").toLocaleDateString("en-US", { day: "numeric", month: "long", timeZone: "UTC" })}</b>
          <span>Volume {money(a.volume, currency)}</span>
          <span>{a.count} payments · fees {money(a.fees, currency)}</span>
        </div>
      )}
    </div>
  );
}
