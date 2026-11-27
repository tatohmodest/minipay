"use client";

import { AnimatePresence, motion } from "motion/react";
import { avatarTone, initials, money, relativeTime, type Activity, type MoneyRequest } from "@/lib/api";
import { IconBank, IconPercent, IconPlus, IconReceive, IconSend } from "./Icons";

const KIND_LABEL: Record<Activity["kind"], string> = {
  DEPOSIT: "Money added",
  WITHDRAWAL: "Withdrawal",
  SENT: "Sent",
  RECEIVED: "Received",
  FEE: "Fee",
  REFUND: "Refund",
};

export function ActivityList({ items, hidden, emptyText }: { items: Activity[]; hidden: boolean; emptyText?: string }) {
  if (items.length === 0) {
    return <div className="empty">{emptyText ?? "No transactions yet. Add money to get started."}</div>;
  }
  // "layout" + AnimatePresence: when new money arrives the new row slides in at the top and the
  // existing rows glide down to make room, instead of jumping.
  return (
    <motion.div layout>
      <AnimatePresence initial={true}>
      {items.map((a, i) => {
        const transfer = a.kind === "SENT" || a.kind === "RECEIVED";
        const icon = a.kind === "FEE" ? <IconPercent size={18} /> : a.kind === "DEPOSIT" || a.kind === "REFUND" ? <IconPlus size={18} /> : a.kind === "WITHDRAWAL" ? <IconBank size={18} />
          : a.kind === "SENT" ? <IconSend size={18} /> : <IconReceive size={18} />;
        const name = a.counterparty ?? "";
        return (
          <motion.div className="list-row" key={a.transactionId + a.direction} layout
                      initial={{ opacity: 0, x: -16 }} animate={{ opacity: 1, x: 0 }} exit={{ opacity: 0, height: 0 }}
                      transition={{ type: "spring", stiffness: 320, damping: 30, delay: Math.min(i, 8) * 0.04 }}>
            {transfer
              ? <div className={`avatar sm ${avatarTone(name)}`}>{initials(name)}</div>
              : <div className={`row-ic ${a.direction === "IN" ? "in" : ""}`}>{icon}</div>}
            <div className="row-main">
              <div className="row-title">{transfer ? name : KIND_LABEL[a.kind]}</div>
              <div className="row-sub">
                {transfer ? (a.note ? `${KIND_LABEL[a.kind]} · ${a.note}` : KIND_LABEL[a.kind]) : name} · {relativeTime(a.createdAt)}
              </div>
            </div>
            <div className={`row-amt num ${a.direction === "IN" ? "in" : ""}`}>
              {hidden ? "••••" : `${a.direction === "IN" ? "+" : "−"}${money(a.amount, a.currency)}`}
            </div>
          </motion.div>
        );
      })}
      </AnimatePresence>
    </motion.div>
  );
}

export function RequestList({ items, onPay, onDecline, onCancel, busyId }: {
  items: MoneyRequest[];
  onPay: (r: MoneyRequest) => void;
  onDecline: (r: MoneyRequest) => void;
  onCancel: (r: MoneyRequest) => void;
  busyId: string | null;
}) {
  if (items.length === 0) {
    return <div className="empty">No requests yet. Use Receive to ask someone for money.</div>;
  }
  return (
    <div>
      {items.map((r) => {
        const incoming = r.direction === "INCOMING";
        const other = incoming ? r.requesterName : r.payerName;
        const pending = r.status === "PENDING";
        return (
          <motion.div className="req-card" key={r.id} layout initial={{ opacity: 0, y: 10 }} animate={{ opacity: 1, y: 0 }}>
            <div className="req-top">
              <div className={`avatar sm ${avatarTone(other)}`}>{initials(other)}</div>
              <div className="row-main">
                <div className="row-title">{incoming ? `${other} requested` : `You asked ${other}`}</div>
                <div className="row-sub">{r.note ? `${r.note} · ` : ""}{relativeTime(r.createdAt)}</div>
              </div>
              <div className="row-amt num">
                {money(r.amount, r.currency)}
                <small><span className={`pill ${r.status}`}>{r.status.toLowerCase()}</span></small>
              </div>
            </div>
            {pending && incoming && (
              <div className="req-actions">
                <button className="btn small ghost" disabled={busyId === r.id} onClick={() => onDecline(r)}>Decline</button>
                <button className="btn small lime" disabled={busyId === r.id} onClick={() => onPay(r)}>Pay now</button>
              </div>
            )}
            {pending && !incoming && (
              <div className="req-actions">
                <button className="btn small danger" disabled={busyId === r.id} onClick={() => onCancel(r)}>Cancel request</button>
              </div>
            )}
          </motion.div>
        );
      })}
    </div>
  );
}
