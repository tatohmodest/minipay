"use client";

import { useRef, useState } from "react";
import {
  amountError, api, errorMessage, feeFor, money, networkOf, newKey, type Channel, type Me, type MomoPayment, type Receipt,
} from "@/lib/api";
import { useFees } from "@/lib/useFees";
import { AmountInput, ChannelPicker, ErrorBox, PinInput, Sheet, Success, channelLabel } from "./ui";
import { MomoProgress } from "./MomoProgress";

export function WithdrawSheet({ me, onClose, onDone }: { me: Me; onClose: () => void; onDone: () => void }) {
  const { currency, balance } = me.wallet;
  const { payoutPercent, limits, mobileMoney } = useFees();
  const max = limits[currency]?.withdrawalMax ?? null;
  const min = limits[currency]?.withdrawalMin ?? null;
  const [step, setStep] = useState<"details" | "pin">("details");
  const [channel, setChannel] = useState<Channel>(networkOf(me.phone) ?? "MTN_MOMO");
  const [account, setAccount] = useState(me.phone);
  const [amount, setAmount] = useState("");
  const [pin, setPin] = useState("");
  const [key, setKey] = useState(newKey);
  const [momo, setMomo] = useState<MomoPayment | null>(null);
  const [busy, setBusy] = useState(false);
  const inFlight = useRef(false);
  const [error, setError] = useState<string | null>(null);
  const [receipt, setReceipt] = useState<Receipt | null>(null);

  const n = Number(amount) || 0;
  const fee = feeFor(n, payoutPercent, currency);
  const total = n + fee;

  /** The most you can withdraw so that amount + fee still fits in the balance. */
  function maxWithdrawable(): number {
    const f = 1;   // whole units only
    let guess = Math.floor((balance / (1 + payoutPercent / 100)) * f) / f;
    if (max !== null) guess = Math.min(guess, max);
    while (guess > 0 && guess + feeFor(guess, payoutPercent, currency) > balance) guess = Math.round((guess - 1 / f) * f) / f;
    return Math.max(0, guess);
  }

  function next(e: React.FormEvent) {
    e.preventDefault();
    const err = amountError(amount, currency)
      ?? (min !== null && n < min ? `The minimum withdrawal is ${money(min, currency)}` : null)
      ?? (max !== null && n > max ? `The maximum per withdrawal is ${money(max, currency)}` : null)
      ?? (total > balance ? `Amount + ${payoutPercent}% fee (${money(total, currency)}) is more than your balance` : null)
      ?? (account.trim() ? null : "Enter where to send the money")
      ?? (mobileMoney && !networkOf(account) ? "Enter a valid MTN or Orange number, like 650 31 88 56" : null);
    if (err) return setError(err);
    setError(null);
    setStep("pin");
  }

  async function confirm(e: React.FormEvent) {
    e.preventDefault();
    if (pin.length !== 4) return setError("Enter your 4-digit PIN");
    // A ref changes at once, unlike state: a 2nd or 3rd fast tap stops here before any request is sent.
    if (inFlight.current) return;
    inFlight.current = true;
    setBusy(true);
    setError(null);
    try {
      if (mobileMoney) {
        setMomo(await api.momoPayout(key, amount, channel, account, "", "", pin));
        onDone();
      } else {
        setReceipt(await api.withdraw(key, amount, channel, account, pin));
        onDone();
      }
    } catch (e) {
      setError(errorMessage(e));
      setPin("");
    } finally {
      inFlight.current = false;
      setBusy(false);
    }
  }

  if (momo) {
    return (
      <Sheet title={momo.status === "SUCCESS" ? "Withdrawal sent" : "Withdraw"} onClose={onClose}>
        <MomoProgress initial={momo} onSettled={onDone} onClose={onClose}
                      onRetry={() => { setMomo(null); setPin(""); setStep("details"); setKey(newKey()); }} />
      </Sheet>
    );
  }

  if (receipt) {
    return (
      <Sheet title="Withdrawal sent" onClose={onClose}>
        <Success title="On its way to you" amount={receipt.amount} currency={receipt.currency} onDone={onClose}
                 lines={[
                   ["To", receipt.reference ?? channelLabel(channel)],
                   [`Fee (${payoutPercent}%)`, money(receipt.fee, currency)],
                   ["Total taken", money(receipt.amount + receipt.fee, currency)],
                   ["New balance", money(receipt.newBalance, currency)],
                 ]} />
      </Sheet>
    );
  }

  if (step === "pin") {
    return (
      <Sheet title="Confirm withdrawal" onClose={onClose} onBack={() => { setStep("details"); setError(null); }}>
        <form className="form" onSubmit={confirm}>
          <div className="summary">
            <div className="summary-row"><span>You receive</span><b className="num">{money(n, currency)}</b></div>
            <div className="summary-row"><span>To</span><b>{channelLabel(channel)} · {account}</b></div>
            <div className="summary-row"><span>Fee ({payoutPercent}%)</span><b className="num">{money(fee, currency)}</b></div>
            <div className="summary-row"><span>Taken from wallet</span><b className="num">{money(total, currency)}</b></div>
          </div>
          <PinInput value={pin} onChange={setPin} autoFocus showForgot />
          <ErrorBox message={error} />
          <button className="btn lime" disabled={busy || pin.length !== 4}>{busy ? "Processing…" : "Withdraw"}</button>
        </form>
      </Sheet>
    );
  }

  return (
    <Sheet title="Withdraw" onClose={onClose}>
      <form className="form" onSubmit={next}>
        <ChannelPicker options={mobileMoney ? ["MTN_MOMO", "ORANGE_MONEY"] : ["MTN_MOMO", "ORANGE_MONEY", "BANK"]}
                       value={channel} onChange={setChannel} />
        <label className="field">
          <span>{channel === "BANK" ? "Account number" : "Mobile money number"}</span>
          <input className="input" inputMode={channel === "BANK" ? "text" : "tel"} value={account}
                 onChange={(e) => { setAccount(e.target.value); const net = networkOf(e.target.value); if (net) setChannel(net); }} />
        </label>
        <AmountInput value={amount} onChange={setAmount} currency={currency} />
        <div className="hint">
          Available: <b className="num">{money(balance, currency)}</b>{" · "}
          <button type="button" className="link" onClick={() => setAmount(String(maxWithdrawable()))}>Withdraw max</button>
          {min !== null && max !== null && <> · Limits <b className="num">{money(min, currency)}</b> to <b className="num">{money(max, currency)}</b></>}
        </div>
        {n > 0 && (
          <div className="summary">
            <div className="summary-row"><span>Fee ({payoutPercent}%)</span><b className="num">{money(fee, currency)}</b></div>
            <div className="summary-row"><span>Taken from wallet</span><b className="num">{money(total, currency)}</b></div>
          </div>
        )}
        <ErrorBox message={error} />
        <button className="btn">Continue</button>
      </form>
    </Sheet>
  );
}
