"use client";

import { useState } from "react";
import { amountError, api, errorMessage, feeFor, money, newKey, type Channel, type Me, type Receipt } from "@/lib/api";
import { SANDBOX, useFees } from "@/lib/useFees";
import { AmountInput, ChannelPicker, ErrorBox, Sheet, Success, channelLabel } from "./ui";

export function DepositSheet({ me, onClose, onDone }: { me: Me; onClose: () => void; onDone: () => void }) {
  const currency = me.wallet.currency;
  const { collectionPercent } = useFees();
  const [channel, setChannel] = useState<Channel>("MTN_MOMO");
  const [account, setAccount] = useState(me.phone);
  const [amount, setAmount] = useState("");
  // One idempotency key for this sheet: if the user taps "Add money" again after a network error,
  // the retry carries the same key and the server credits the wallet only once.
  const [key] = useState(newKey);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [receipt, setReceipt] = useState<Receipt | null>(null);

  const quick = currency === "XAF" ? ["5000", "10000", "25000", "50000"] : ["10", "25", "50", "100"];
  const n = Number(amount) || 0;
  const fee = feeFor(n, collectionPercent, currency);

  async function submit(e: React.FormEvent) {
    e.preventDefault();
    const err = amountError(amount, currency);
    if (err) return setError(err);
    setBusy(true);
    setError(null);
    try {
      setReceipt(await api.deposit(key, amount, channel, account));
      onDone();
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setBusy(false);
    }
  }

  if (receipt) {
    return (
      <Sheet title="Money added" onClose={onClose}>
        <Success title="Added to your wallet" amount={receipt.amount - receipt.fee} currency={receipt.currency} onDone={onClose}
                 lines={[
                   ["From", receipt.reference ?? channelLabel(channel)],
                   ["Top-up", money(receipt.amount, currency)],
                   [`Fee (${collectionPercent}%)`, money(receipt.fee, currency)],
                   ["New balance", money(receipt.newBalance, currency)],
                 ]} />
      </Sheet>
    );
  }

  return (
    <Sheet title="Add money" onClose={onClose}>
      <form className="form" onSubmit={submit}>
        <ChannelPicker options={["MTN_MOMO", "ORANGE_MONEY", "CARD"]} value={channel} onChange={setChannel} />
        <label className="field">
          <span>{channel === "CARD" ? "Card number (last digits)" : "Mobile money number"}</span>
          <input className="input" inputMode="tel" value={account} onChange={(e) => setAccount(e.target.value)} />
        </label>
        <AmountInput value={amount} onChange={setAmount} currency={currency} />
        <div className="chips">
          {quick.map((q) => (
            <button type="button" key={q} className="chip" aria-pressed={amount === q} onClick={() => setAmount(q)}>
              {money(Number(q), currency)}
            </button>
          ))}
        </div>
        {n > 0 && (
          <div className="summary">
            <div className="summary-row"><span>Top-up</span><b className="num">{money(n, currency)}</b></div>
            <div className="summary-row"><span>Fee ({collectionPercent}%)</span><b className="num">−{money(fee, currency)}</b></div>
            <div className="summary-row"><span>You receive</span><b className="num">{money(n - fee, currency)}</b></div>
          </div>
        )}
        {SANDBOX && <div className="notice">Sandbox mode: top-ups are simulated until a payment provider is connected.</div>}
        <ErrorBox message={error} />
        <button className="btn lime" disabled={busy}>{busy ? "Processing…" : "Add money"}</button>
      </form>
    </Sheet>
  );
}
