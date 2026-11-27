"use client";

import { useState } from "react";
import { motion } from "motion/react";
import { money } from "@/lib/api";

type Month = { month: string; in: number; out: number };

const W = 360;
const H = 210;
const PAD = { top: 14, right: 4, bottom: 26, left: 34 };
const BAR = 11; // bar width
const GAP = 2; // surface gap between the paired bars

/**
 * Money in vs money out per month: two thin bars side by side (not stacked: in and out are not parts
 * of one total). Rounded tops anchored to the baseline, recessive grid, per-month hover/focus tooltip.
 * Colors come from --series-in / --series-out, a pair validated for colour-blind separation.
 */
export function BarChart({ months, currency }: { months: Month[]; currency: string }) {
  const [active, setActive] = useState<number | null>(null);
  const max = Math.max(1, ...months.flatMap((m) => [m.in, m.out]));
  const top = niceCeil(max);
  const ticks = [0, 0.25, 0.5, 0.75, 1].map((f) => f * top);
  const plotW = W - PAD.left - PAD.right;
  const plotH = H - PAD.top - PAD.bottom;
  const step = plotW / months.length;
  const y = (v: number) => PAD.top + plotH - (v / top) * plotH;
  const compact = new Intl.NumberFormat("en-US", { notation: "compact", maximumFractionDigits: 1 });

  const a = active === null ? null : months[active];
  const tipX = active === null ? 0 : PAD.left + step * active + step / 2;
  const tipY = a ? y(Math.max(a.in, a.out)) - 8 : 0;

  return (
    <div className="chart" onMouseLeave={() => setActive(null)}>
      <svg viewBox={`0 0 ${W} ${H}`} role="img"
           aria-label={`Money in and out for the last ${months.length} months. Use the table view for exact values.`}>
        <g className="grid">
          {ticks.map((t) => (
            <g key={t}>
              <line x1={PAD.left} x2={W - PAD.right} y1={y(t)} y2={y(t)} />
              <text className="ylab" x={PAD.left - 6} y={y(t) + 3.5} textAnchor="end">{compact.format(t)}</text>
            </g>
          ))}
        </g>
        {months.map((m, i) => {
          const cx = PAD.left + step * i + step / 2;
          return (
            <g key={m.month}>
              <rect className={`hit ${active === i ? "on" : ""}`} x={cx - step / 2 + 2} y={PAD.top} width={step - 4} height={plotH}
                    rx={10} tabIndex={0} aria-label={`${monthName(m.month, true)}: in ${money(m.in, currency)}, out ${money(m.out, currency)}`}
                    onMouseEnter={() => setActive(i)} onFocus={() => setActive(i)} onBlur={() => setActive(null)}
                    onClick={() => setActive(i)} />
              <Bar x={cx - BAR - GAP / 2} top={y(m.in)} base={y(0)} fill="var(--series-in)" delay={i * 0.06} />
              <Bar x={cx + GAP / 2} top={y(m.out)} base={y(0)} fill="var(--series-out)" delay={i * 0.06 + 0.03} />
              <text className="xlab" x={cx} y={H - 8} textAnchor="middle">{monthName(m.month).toUpperCase()}</text>
            </g>
          );
        })}
      </svg>
      {a && (
        <motion.div className="tip" initial={{ opacity: 0, scale: 0.9 }} animate={{ opacity: 1, scale: 1 }} transition={{ duration: 0.12 }} style={{
          left: `${(tipX / W) * 100}%`,
          top: `${(tipY / H) * 100}%`,
          // Near the edges, anchor the tooltip to the bar's side so it stays inside the card.
          transform: tipX / W > 0.7 ? "translate(calc(-100% + 16px), -100%)"
            : tipX / W < 0.3 ? "translate(-16px, -100%)" : undefined,
        }}>
          <b>{monthName(a.month, true)}</b>
          <span><i style={{ background: "var(--series-in)" }} />In {money(a.in, currency)}</span>
          <span><i style={{ background: "var(--series-out)" }} />Out {money(a.out, currency)}</span>
        </motion.div>
      )}
    </div>
  );
}

/** A bar with 4px rounded top corners and a square base sitting on the baseline. */
function Bar({ x, top, base, fill, delay = 0 }: { x: number; top: number; base: number; fill: string; delay?: number }) {
  const h = base - top;
  if (h <= 0.5) return null;
  const r = Math.min(4, h, BAR / 2);
  const d = `M${x},${base} V${top + r} Q${x},${top} ${x + r},${top} H${x + BAR - r} Q${x + BAR},${top} ${x + BAR},${top + r} V${base} Z`;
  // Grows up from the baseline: scaleY 0 -> 1 with the transform origin at the bar's bottom.
  return (
    <motion.path d={d} fill={fill} pointerEvents="none" initial={{ scaleY: 0 }} animate={{ scaleY: 1 }}
                 style={{ transformBox: "fill-box", transformOrigin: "50% 100%" }}
                 transition={{ type: "spring", stiffness: 120, damping: 16, delay: 0.2 + delay }} />
  );
}

export function ChartTable({ months, currency }: { months: Month[]; currency: string }) {
  return (
    <table className="data-table num">
      <thead><tr><th>Month</th><th>Money in</th><th>Money out</th></tr></thead>
      <tbody>
        {months.map((m) => (
          <tr key={m.month}><td>{monthName(m.month, true)}</td><td>{money(m.in, currency)}</td><td>{money(m.out, currency)}</td></tr>
        ))}
      </tbody>
    </table>
  );
}

function monthName(yyyymm: string, long = false): string {
  const [y, m] = yyyymm.split("-").map(Number);
  return new Date(y, m - 1, 1).toLocaleDateString("en-US", long ? { month: "long", year: "numeric" } : { month: "short" });
}

/** Rounds up to a "nice" axis maximum: 1, 2, 2.5 or 5 times a power of ten. */
function niceCeil(v: number): number {
  const p = Math.pow(10, Math.floor(Math.log10(v)));
  for (const m of [1, 2, 2.5, 5, 10]) if (m * p >= v) return m * p;
  return 10 * p;
}
