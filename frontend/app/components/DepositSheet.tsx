"use client";

import { useRef, useState } from "react";
import {
  amountError, api, errorMessage, feeFor, money, networkOf, newKey, type Channel, type Me, type MomoPayment, type Receipt,
} from "@/lib/api";
import { SANDBOX, useFees } from "@/lib/useFees";
import { AmountInput, ChannelPicker, ErrorBox, Sheet, Success, channelLabel } from "./ui";
import { MomoProgress } from "./MomoProgress";

export function DepositSheet({ me, onClose, onDone }: { me: Me; onClose: () => void; onDone: () => void }) {
  const currency = me.wallet.currency;
  const { collectionPercent, mobileMoney } = useFees();
  const [channel, setChannel] = useState<Channel>(networkOf(me.phone) ?? "MTN_MOMO");
  const [account, setAccount] = useState(me.phone);
  const [amount, setAmount] = useState("");
  // One idempotency key per attempt: a retry after a network error carries the same key, so the
  // server starts only one payment (one phone prompt) and credits the wallet only once.
  const [key, setKey] = useState(newKey);
  const [busy, setBusy] = useState(false);
  const inFlight = useRef(false);
  const [error, setError] = useState<string | null>(null);
  const [receipt, setReceipt] = useState<Receipt | null>(null);
  const [momo, setMomo] = useState<MomoPayment | null>(null);

  const quick = currency === "XAF" ? ["1000", "5000", "10000", "25000"] : ["10", "25", "50", "100"];
  const n = Number(amount) || 0;
  const fee = feeFor(n, collectionPercent, currency);

  function onNumber(v: string) {
    setAccount(v);
    const net = networkOf(v);
    if (net) setChannel(net);    // pick MTN / Orange automatically from the number
  }

  async function submit(e: React.FormEvent) {
    e.preventDefault();
    const err = amountError(amount, currency) ?? (mobileMoney && n < 100 ? "The minimum top-up is 100 FCFA" : null)
      ?? (mobileMoney && !networkOf(account) ? "Enter a valid MTN or Orange number, like 650 31 88 56" : null);
    if (err) return setError(err);
    // A ref changes at once, unlike state: a 2nd or 3rd fast tap stops here before any request is sent.
    if (inFlight.current) return;
    inFlight.current = true;
    setBusy(true);
    setError(null);
    try {
      if (mobileMoney) {
        setMomo(await api.momoDeposit(key, amount, channel, account));
      } else {
        setReceipt(await api.deposit(key, amount, channel, account));
        onDone();
      }
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      inFlight.current = false;
      setBusy(false);
    }
  }

  if (momo) {
    return (
      <Sheet title={momo.status === "SUCCESS" ? "Money added" : "Add money"} onClose={onClose}>
        <MomoProgress initial={momo} onSettled={onDone} onClose={onClose}
                      onRetry={() => { setMomo(null); setKey(newKey()); }} />
      </Sheet>
    );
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
        <ChannelPicker options={mobileMoney ? ["MTN_MOMO", "ORANGE_MONEY"] : ["MTN_MOMO", "ORANGE_MONEY", "CARD"]}
                       value={channel} onChange={setChannel} />
        <label className="field">
          <span>{channel === "CARD" ? "Card number (last digits)" : "Mobile money number to pay from"}</span>
          <input className="input" inputMode="tel" value={account} onChange={(e) => onNumber(e.target.value)} />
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
            <div className="summary-row"><span>You pay</span><b className="num">{money(n, currency)}</b></div>
            <div className="summary-row"><span>Fee ({collectionPercent}%)</span><b className="num">−{money(fee, currency)}</b></div>
            <div className="summary-row"><span>Added to wallet</span><b className="num">{money(n - fee, currency)}</b></div>
          </div>
        )}
        {mobileMoney
          ? <div className="notice">You&apos;ll get a prompt on your phone. Approve it with your mobile money PIN and the money lands in your wallet.</div>
          : SANDBOX && <div className="notice">Sandbox mode: top-ups are simulated until a payment provider is connected.</div>}
        <ErrorBox message={error} />
        <button className="btn lime" disabled={busy}>{busy ? "Sending the prompt…" : "Add money"}</button>
      </form>
    </Sheet>
  );
}
