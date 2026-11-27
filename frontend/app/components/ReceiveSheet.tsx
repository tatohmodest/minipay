"use client";

import { useRef, useState } from "react";
import { amountError, api, errorMessage, money, type Me, type MoneyRequest } from "@/lib/api";
import { IconCheck, IconCopy } from "./Icons";
import { AmountInput, ErrorBox, Sheet, Success } from "./ui";

/** Receive money: share your details so someone can send to you, or request an amount from them. */
export function ReceiveSheet({ me, onClose, onDone }: { me: Me; onClose: () => void; onDone: () => void }) {
  const currency = me.wallet.currency;
  const [mode, setMode] = useState<"share" | "request">("share");
  const [from, setFrom] = useState("");
  const [amount, setAmount] = useState("");
  const [note, setNote] = useState("");
  const [busy, setBusy] = useState(false);
  const inFlight = useRef(false);
  const [error, setError] = useState<string | null>(null);
  const [created, setCreated] = useState<MoneyRequest | null>(null);

  async function submit(e: React.FormEvent) {
    e.preventDefault();
    const err = (from.trim() ? null : "Who should pay you?") ?? amountError(amount, currency);
    if (err) return setError(err);
    // A ref changes at once, unlike state: a 2nd or 3rd fast tap stops here before any request is sent.
    if (inFlight.current) return;
    inFlight.current = true;
    setBusy(true);
    setError(null);
    try {
      setCreated(await api.createRequest(from.trim(), amount, note));
      onDone();
    } catch (e) {
      setError(errorMessage(e).includes("does not exist") ? "No MiniPay user with that phone or email." : errorMessage(e));
    } finally {
      inFlight.current = false;
      setBusy(false);
    }
  }

  if (created) {
    return (
      <Sheet title="Request sent" onClose={onClose}>
        <Success title={`Requested from ${created.payerName}`} amount={created.amount} currency={created.currency}
                 onDone={onClose} lines={[["Note", created.note ?? "—"], ["Status", "Waiting for payment"]]} />
      </Sheet>
    );
  }

  return (
    <Sheet title="Receive money" onClose={onClose}>
      <div className="seg" role="tablist" style={{ marginBottom: 16 }}>
        <button role="tab" aria-selected={mode === "share"} onClick={() => setMode("share")}>My details</button>
        <button role="tab" aria-selected={mode === "request"} onClick={() => setMode("request")}>Request money</button>
      </div>

      {mode === "share" ? (
        <div className="form">
          <p className="hint" style={{ margin: 0 }}>Anyone on MiniPay can send you money using your phone number or email.</p>
          <CopyRow label="Name" value={me.fullName} />
          <CopyRow label="Phone number" value={me.phone} />
          <CopyRow label="Email" value={me.email} />
          <div className="hint">Your wallet receives <b>{currency}</b>.</div>
        </div>
      ) : (
        <form className="form" onSubmit={submit}>
          <label className="field">
            <span>Request from (phone or email)</span>
            <input className="input" autoComplete="off" placeholder="+237 6XX XXX XXX or name@email.com"
                   value={from} onChange={(e) => setFrom(e.target.value)} />
          </label>
          <AmountInput value={amount} onChange={setAmount} currency={currency} />
          <label className="field">
            <span>Note (optional)</span>
            <input className="input" maxLength={140} placeholder="e.g. Dinner on Friday" value={note}
                   onChange={(e) => setNote(e.target.value)} />
          </label>
          <ErrorBox message={error} />
          <button className="btn lime" disabled={busy}>
            {busy ? "Sending request…" : amount ? `Request ${money(Number(amount) || 0, currency)}` : "Request"}
          </button>
        </form>
      )}
    </Sheet>
  );
}

function CopyRow({ label, value }: { label: string; value: string }) {
  const [copied, setCopied] = useState(false);
  return (
    <div className="copy-row">
      <div>
        <small>{label}</small>
        <b>{value}</b>
      </div>
      <button className="icon-btn" aria-label={`Copy ${label}`} onClick={async () => {
        try {
          await navigator.clipboard.writeText(value);
          setCopied(true);
          setTimeout(() => setCopied(false), 1500);
        } catch {
          // Clipboard can be blocked (e.g. non-secure origin); the value is still visible to copy by hand.
        }
      }}>
        {copied ? <IconCheck size={18} /> : <IconCopy size={18} />}
      </button>
    </div>
  );
}
