"use client";

import { useCallback, useEffect, useState } from "react";
import Link from "next/link";
import { AnimatePresence, motion } from "motion/react";
import { AnimatedMoney, Stagger, StaggerItem } from "../../components/motion";
import { api, errorMessage, money, type PeriodKey, type Stats } from "@/lib/api";
import { useSendButton } from "../../components/BottomNav";
import { BarChart, ChartTable } from "../../components/BarChart";
import { SendSheet } from "../../components/SendSheet";
import { IconBack, IconChart, IconReceive, IconSend, IconTable } from "../../components/Icons";
import { useWallet } from "../useWallet";

const PERIODS: { key: PeriodKey; label: string; noun: string; previous: string }[] = [
  { key: "TODAY", label: "Today", noun: "today", previous: "yesterday" },
  { key: "WEEK", label: "Weekly", noun: "this week", previous: "last week" },
  { key: "MONTH", label: "Monthly", noun: "this month", previous: "last month" },
  { key: "YEAR", label: "Yearly", noun: "this year", previous: "last year" },
];

export default function StatsPage() {
  const { me, load } = useWallet();
  const [stats, setStats] = useState<Stats | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [period, setPeriod] = useState<PeriodKey>("MONTH");
  const [table, setTable] = useState(false);
  const [sending, setSending] = useState(false);

  useSendButton(useCallback(() => setSending(true), []));

  const refresh = useCallback(async () => {
    try {
      setStats(await api.stats());
      setError(null);
    } catch (e) {
      setError(errorMessage(e));
    }
  }, []);

  useEffect(() => {
    refresh();
  }, [refresh, me?.wallet.balance]); // re-fetch when the balance changes (e.g. money arrived)

  if (!me || !stats) {
    return <main className="app"><div className="loading">{error ?? "Loading statistics…"}</div></main>;
  }

  const p = PERIODS.find((x) => x.key === period)!;
  const t = stats.periods[period];
  const inChange = change(t.in, t.previousIn);
  const outChange = change(t.out, t.previousOut);
  const spentShare = t.in > 0 ? Math.min(100, Math.round((t.out / t.in) * 100)) : t.out > 0 ? 100 : 0;
  const c = stats.currency;
  const hasData = stats.months.some((m) => m.in > 0 || m.out > 0);

  return (
    <Stagger as="main" className="app">
      <StaggerItem>
      <header className="page-title">
        <Link href="/wallet" className="icon-btn" aria-label="Back to wallet"><IconBack /></Link>
        <h1>Statistics</h1>
        <span style={{ width: 44 }} />
      </header>
      </StaggerItem>

      <StaggerItem>
      <div className="periods" role="group" aria-label="Period">
        {PERIODS.map((x) => (
          <motion.button key={x.key} aria-pressed={period === x.key} onClick={() => setPeriod(x.key)}
                         whileTap={{ scale: 0.94 }} style={{ position: "relative" }}>
            {/* One lime pill shared by all buttons (layoutId): it slides to the selected period. */}
            {period === x.key && (
              <motion.span layoutId="period-pill" className="period-pill" transition={{ type: "spring", stiffness: 500, damping: 36 }} />
            )}
            <span style={{ position: "relative" }}>{x.label}</span>
          </motion.button>
        ))}
      </div>
      </StaggerItem>

      <StaggerItem className="kpis">
        <motion.section className="kpi light" aria-label="Money in" whileHover={{ y: -4, rotate: -0.6 }}>
          <div className="kpi-head">Money in <span className="ic"><IconReceive size={15} /></span></div>
          <AnimatePresence mode="wait">
            <motion.div key={period} className="kpi-big num" initial={{ opacity: 0, y: 12 }} animate={{ opacity: 1, y: 0 }}
                        exit={{ opacity: 0, y: -12 }} transition={{ duration: 0.2 }}>
              {inChange.pct === null ? <AnimatedMoney value={t.in} currency={c} /> : inChange.label}
            </motion.div>
          </AnimatePresence>
          <p>{sentence("received", t.in, t.previousIn, inChange, p.noun, p.previous, c)}</p>
          <div className="kpi-foot num"><span>Total</span><span>{money(t.in, c)}</span></div>
        </motion.section>
        <motion.section className="kpi dark" aria-label="Spending" whileHover={{ y: -4, rotate: 0.6 }}>
          <div className="kpi-head">Spending <span className="ic"><IconSend size={15} /></span></div>
          <AnimatePresence mode="wait">
            <motion.div key={period} className="kpi-big num" initial={{ opacity: 0, y: 12 }} animate={{ opacity: 1, y: 0 }}
                        exit={{ opacity: 0, y: -12 }} transition={{ duration: 0.2 }}>
              <AnimatedMoney value={t.out} currency={c} />
            </motion.div>
          </AnimatePresence>
          <p>
            {outChange.label === "—" ? `Nothing spent ${p.noun} or ${p.previous}.`
              : outChange.label === "New" ? `Spent ${p.noun}; nothing ${p.previous}.`
              : `${outChange.label} vs ${p.previous} (${money(t.previousOut, c)}).`}
          </p>
          <div className="kpi-foot num" style={{ display: "block" }}>
            <span style={{ display: "flex", justifyContent: "space-between" }}><span>Spent of money in</span><span>{spentShare}%</span></span>
            <div className="meter" role="img" aria-label={`${spentShare}% of money in was spent`}>
              <motion.i initial={{ width: 0 }} animate={{ width: `${spentShare}%` }} transition={{ type: "spring", stiffness: 120, damping: 20 }} />
            </div>
          </div>
        </motion.section>
      </StaggerItem>

      <StaggerItem>
      <section className="chart-card" aria-labelledby="ov">
        <div className="panel-head" style={{ marginBottom: 6 }}>
          <h2 id="ov" style={{ fontSize: 15, margin: 0 }}>Overview</h2>
          <button className="icon-btn" style={{ width: 38, height: 38 }} onClick={() => setTable((v) => !v)}
                  aria-pressed={table} aria-label={table ? "Show chart" : "Show as table"} title={table ? "Show chart" : "Show as table"}>
            {table ? <IconChart size={17} /> : <IconTable size={17} />}
          </button>
        </div>
        <div className="chart-top">
          <div><small>Total balance</small><b className="num">{money(stats.balance, c)}</b></div>
          <div className="legend">
            <span>Money in <i style={{ background: "var(--series-in)" }} /></span>
            <span>Money out <i style={{ background: "var(--series-out)" }} /></span>
          </div>
        </div>
        {!hasData ? (
          <div className="empty">No money in or out in the last 6 months yet.</div>
        ) : table ? (
          <ChartTable months={stats.months} currency={c} />
        ) : (
          <BarChart months={stats.months} currency={c} />
        )}
      </section>
      </StaggerItem>

      <AnimatePresence>
        {sending && (
          <SendSheet key="send" me={me} onClose={() => setSending(false)} onDone={() => { load(); refresh(); }} />
        )}
      </AnimatePresence>
    </Stagger>
  );
}

type Change = { label: string; pct: number | null };

/** "+24%", "−8%", "New" (nothing before), or "—" (nothing either time). */
function change(now: number, before: number): Change {
  if (before === 0) return now === 0 ? { label: "—", pct: null } : { label: "New", pct: null };
  const pct = Math.round(((now - before) / before) * 100);
  return { label: `${pct > 0 ? "+" : pct < 0 ? "−" : ""}${Math.abs(pct)}%`, pct };
}

function sentence(verb: string, now: number, before: number, ch: Change, noun: string, previous: string, c: string): string {
  if (ch.label === "—") return `Nothing ${verb} ${noun} or ${previous} yet.`;
  if (ch.label === "New") return `You ${verb} ${money(now, c)} ${noun}; nothing ${previous}.`;
  const dir = (ch.pct ?? 0) >= 0 ? "up" : "down";
  return `You ${verb} ${money(now, c)} ${noun}, ${dir} ${Math.abs(ch.pct ?? 0)}% on ${previous} (${money(before, c)}).`;
}
