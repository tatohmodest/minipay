"use client";

import { useEffect, useRef, useState } from "react";
import { motion } from "motion/react";
import { api, money, type MomoPayment } from "@/lib/api";
import { Success, channelLabel } from "./ui";

/**
 * Follows a real mobile-money payment until it finishes. While PENDING it asks the server every
 * 3 seconds (the server checks with PayUnit); then it shows the result. The wallet only changes when
 * the server has confirmed the payment, never because this screen says so.
 */
export function MomoProgress({ initial, onSettled, onClose, onRetry }: {
  initial: MomoPayment;
  onSettled: () => void;
  onClose: () => void;
  onRetry: () => void;
}) {
  const [p, setP] = useState(initial);
  const settled = useRef(false);

  useEffect(() => {
    if (p.status !== "PENDING") {
      if (!settled.current) { settled.current = true; onSettled(); }
      return;
    }
    const t = setTimeout(() => {
      api.momoStatus(p.id).then(setP).catch(() => { /* keep the last state, try again next tick */ });
    }, 3000);
    return () => clearTimeout(t);
  }, [p, onSettled]);

  const payout = p.kind === "PAYOUT";
  const net = payout ? p.amount : p.amount - p.fee;

  if (p.status === "SUCCESS") {
    return (
      <Success title={payout ? (p.name ? `Sent to ${p.name}` : "Money sent") : "Added to your wallet"}
               amount={net} currency={p.currency} onDone={onClose}
               lines={[
                 [payout ? "To" : "From", `${channelLabel(p.channel)} · ${p.phone}`],
                 [payout ? "Fee" : "Fee taken", money(p.fee, p.currency)],
                 ...(payout ? [["Total taken", money(p.amount + p.fee, p.currency)] as [string, string]] : []),
                 ["New balance", money(p.newBalance, p.currency)],
               ]} />
    );
  }

  if (p.status === "FAILED") {
    return (
      <div className="form">
        <div className="momo-wait failed">
          <div className="momo-ring"><span>!</span></div>
          <b>{payout ? "Transfer failed" : "Payment not completed"}</b>
          <p>{p.message ?? (payout ? "Your money was returned to your wallet." : "Nothing was taken.")}</p>
          {payout && <p className="hint">Any amount taken, fee included, is back in your wallet.</p>}
        </div>
        <button className="btn lime" onClick={onRetry}>Try again</button>
        <button className="btn ghost" onClick={onClose}>Close</button>
      </div>
    );
  }

  return (
    <div className="form">
      <div className="momo-wait">
        <motion.div className="momo-ring" animate={{ rotate: 360 }} transition={{ repeat: Infinity, duration: 1.4, ease: "linear" }} />
        <b className="num">{money(payout ? p.amount : p.amount, p.currency)}</b>
        {payout
          ? <p>Sending to <b>{channelLabel(p.channel)} · {p.phone}</b>…</p>
          : <p>Check your phone <b>{p.phone}</b> and approve the payment with your {channelLabel(p.channel)} PIN.</p>}
        {p.message && <p className="hint">{p.message}</p>}
      </div>
      <button className="btn ghost" onClick={onClose}>
        {payout ? "Close (it keeps going)" : "Close (I'll approve later)"}
      </button>
    </div>
  );
}
