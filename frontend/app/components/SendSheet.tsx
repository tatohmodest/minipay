"use client";

import { useEffect, useState } from "react";
import {
  amountError, api, avatarTone, errorMessage, initials, money, newKey, type Me, type Receipt, type Recipient,
} from "@/lib/api";
import { AmountInput, ErrorBox, PinInput, Sheet, Success } from "./ui";

type Step = "who" | "amount" | "pin";

/** Send money in three steps: who (looked up and shown by name), how much, then confirm with the PIN. */
export function SendSheet({ me, onClose, onDone, initialRecipient }: {
  me: Me;
  onClose: () => void;
  onDone: () => void;
  initialRecipient?: string;
}) {
  const { currency, balance } = me.wallet;
  const [step, setStep] = useState<Step>("who");
  const [query, setQuery] = useState(initialRecipient ?? "");
  const [recipient, setRecipient] = useState<Recipient | null>(null);
  const [amount, setAmount] = useState("");
  const [note, setNote] = useState("");
  const [pin, setPin] = useState("");
  const [key] = useState(newKey);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [receipt, setReceipt] = useState<Receipt | null>(null);

  // Quick Send: a person was tapped, so look them up straight away and jump to the amount step.
  useEffect(() => {
    if (initialRecipient) void lookup(initialRecipient);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  async function findRecipient(e: React.FormEvent) {
    e.preventDefault();
    await lookup(query);
  }

  async function lookup(value: string) {
    const query = value.trim();
    if (!query) return setError("Enter a phone number or email");
    setBusy(true);
    setError(null);
    try {
      const r = await api.lookup(query);
      if (r.currency !== currency) {
        setError(`${r.fullName}'s wallet is in ${r.currency}. You can only send ${currency}.`);
      } else {
        setRecipient(r);
        setStep("amount");
      }
    } catch (e) {
      setError(errorMessage(e).includes("does not exist") ? "No MiniPay user with that phone or email." : errorMessage(e));
    } finally {
      setBusy(false);
    }
  }

  function toPin(e: React.FormEvent) {
    e.preventDefault();
    const err = amountError(amount, currency, balance);
    if (err) return setError(err);
    setError(null);
    setStep("pin");
  }

  async function confirm(e: React.FormEvent) {
    e.preventDefault();
    setBusy(true);
    setError(null);
    try {
      setReceipt(await api.send(key, query.trim(), amount, note, pin));
      onDone();
    } catch (e) {
      setError(errorMessage(e));
      setPin("");
    } finally {
      setBusy(false);
    }
  }

  if (receipt && recipient) {
    return (
      <Sheet title="Sent" onClose={onClose}>
        <Success title={`Sent to ${recipient.fullName}`} amount={receipt.amount} currency={receipt.currency} onDone={onClose}
                 lines={[
                   ["Note", note || "—"],
                   ["Reference", receipt.transactionId.slice(0, 8).toUpperCase()],
                   ["New balance", money(receipt.newBalance, currency)],
                 ]} />
      </Sheet>
    );
  }

  const back = () => { setError(null); setStep(step === "pin" ? "amount" : "who"); };
  const who = recipient && (
    <div className="who">
      <div className={`avatar sm ${avatarTone(recipient.fullName)}`}>{initials(recipient.fullName)}</div>
      <div className="row-main">
        <div className="row-title">{recipient.fullName}</div>
        <div className="row-sub num">{recipient.maskedPhone}</div>
      </div>
    </div>
  );

  if (step === "pin" && recipient) {
    return (
      <Sheet title="Confirm" onClose={onClose} onBack={back}>
        <form className="form" onSubmit={confirm}>
          {who}
          <div className="summary">
            <div className="summary-row"><span>Amount</span><b className="num">{money(Number(amount), currency)}</b></div>
            {note && <div className="summary-row"><span>Note</span><b>{note}</b></div>}
            <div className="summary-row"><span>Fee</span><b>Free</b></div>
          </div>
          <PinInput value={pin} onChange={setPin} autoFocus showForgot />
          <ErrorBox message={error} />
          <button className="btn lime" disabled={busy || pin.length !== 4}>
            {busy ? "Sending…" : `Send ${money(Number(amount), currency)}`}
          </button>
        </form>
      </Sheet>
    );
  }

  if (step === "amount" && recipient) {
    return (
      <Sheet title="Send money" onClose={onClose} onBack={back}>
        <form className="form" onSubmit={toPin}>
          {who}
          <AmountInput value={amount} onChange={setAmount} currency={currency} autoFocus />
          <div className="hint">Available: <b className="num">{money(balance, currency)}</b></div>
          <label className="field">
            <span>Note (optional)</span>
            <input className="input" maxLength={140} placeholder="What's it for?" value={note}
                   onChange={(e) => setNote(e.target.value)} />
          </label>
          <ErrorBox message={error} />
          <button className="btn">Continue</button>
        </form>
      </Sheet>
    );
  }

  return (
    <Sheet title="Send money" onClose={onClose}>
      <form className="form" onSubmit={findRecipient}>
        <label className="field">
          <span>Recipient&apos;s phone number or email</span>
          <input className="input" autoComplete="off" placeholder="+237 6XX XXX XXX or name@email.com"
                 value={query} onChange={(e) => setQuery(e.target.value)} />
        </label>
        <ErrorBox message={error} />
        <button className="btn" disabled={busy}>{busy ? "Looking up…" : "Continue"}</button>
      </form>
    </Sheet>
  );
}
