"use client";

import { useEffect, useRef, useState } from "react";
import {
  amountError, api, avatarTone, errorMessage, feeFor, initials, money, networkOf, newKey,
  type Me, type MomoPayment, type Receipt, type Recipient,
} from "@/lib/api";
import { useFees } from "@/lib/useFees";
import { AmountInput, ErrorBox, PinInput, Sheet, Success, channelLabel } from "./ui";
import { MomoProgress } from "./MomoProgress";

type Step = "who" | "amount" | "pin";
/** "wallet" = to another MiniPay user (instant, free). "momo" = to any MTN / Orange number (real mobile money). */
type To = "wallet" | "momo";

/** Send money in three steps: who, how much, then confirm with the PIN. */
export function SendSheet({ me, onClose, onDone, initialRecipient }: {
  me: Me;
  onClose: () => void;
  onDone: () => void;
  initialRecipient?: string;
}) {
  const { currency, balance } = me.wallet;
  const { mobileMoney, payoutPercent, limits } = useFees();
  const [to, setTo] = useState<To>("wallet");
  const [step, setStep] = useState<Step>("who");
  const [query, setQuery] = useState(initialRecipient ?? "");
  const [recipient, setRecipient] = useState<Recipient | null>(null);
  const [momoName, setMomoName] = useState("");
  const [amount, setAmount] = useState("");
  const [note, setNote] = useState("");
  const [pin, setPin] = useState("");
  const [key, setKey] = useState(newKey);
  const [busy, setBusy] = useState(false);
  const inFlight = useRef(false);
  const [error, setError] = useState<string | null>(null);
  const [hint, setHint] = useState<string | null>(null);
  const [receipt, setReceipt] = useState<Receipt | null>(null);
  const [momo, setMomo] = useState<MomoPayment | null>(null);

  const n = Number(amount) || 0;
  const network = networkOf(query);
  const momoFee = feeFor(n, payoutPercent, currency);
  const min = limits[currency]?.withdrawalMin ?? null;
  const max = limits[currency]?.withdrawalMax ?? null;

  // Quick Send: a person was tapped, so look them up straight away and jump to the amount step.
  useEffect(() => {
    if (initialRecipient) void lookup(initialRecipient);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  async function findRecipient(e: React.FormEvent) {
    e.preventDefault();
    if (to === "momo") {
      if (!network) return setError("Enter a valid MTN or Orange number, like 650 31 88 56");
      setError(null);
      return setStep("amount");
    }
    await lookup(query);
  }

  async function lookup(value: string) {
    const q = value.trim();
    if (!q) return setError("Enter a phone number or email");
    // A ref changes at once, unlike state: a 2nd or 3rd fast tap stops here before any request is sent.
    if (inFlight.current) return;
    inFlight.current = true;
    setBusy(true);
    setError(null);
    setHint(null);
    try {
      const r = await api.lookup(q);
      if (r.currency !== currency) {
        setError(`${r.fullName}'s wallet is in ${r.currency}. You can only send ${currency}.`);
      } else {
        setRecipient(r);
        setStep("amount");
      }
    } catch (e) {
      const notFound = errorMessage(e).includes("does not exist");
      if (notFound && mobileMoney && networkOf(q)) {
        // Not on MiniPay, but it's an MTN / Orange number: offer to send it as mobile money.
        setTo("momo");
        setHint(`${q} isn't on MiniPay. You can send to their ${channelLabel(networkOf(q)!)} instead.`);
      } else {
        setError(notFound ? "No MiniPay user with that phone or email." : errorMessage(e));
      }
    } finally {
      inFlight.current = false;
      setBusy(false);
    }
  }

  function toPin(e: React.FormEvent) {
    e.preventDefault();
    const err = to === "momo"
      ? amountError(amount, currency)
        ?? (min !== null && n < min ? `The minimum is ${money(min, currency)}` : null)
        ?? (max !== null && n > max ? `The maximum per transfer is ${money(max, currency)}` : null)
        ?? (n + momoFee > balance ? `Amount + ${payoutPercent}% fee (${money(n + momoFee, currency)}) is more than your balance` : null)
      : amountError(amount, currency, balance);
    if (err) return setError(err);
    setError(null);
    setStep("pin");
  }

  async function confirm(e: React.FormEvent) {
    e.preventDefault();
    // A ref changes at once, unlike state: a 2nd or 3rd fast tap stops here before any request is sent.
    if (inFlight.current) return;
    inFlight.current = true;
    setBusy(true);
    setError(null);
    try {
      if (to === "momo") {
        setMomo(await api.momoPayout(key, amount, network!, query.trim(), momoName.trim(), note, pin));
      } else {
        setReceipt(await api.send(key, query.trim(), amount, note, pin));
      }
      onDone();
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
      <Sheet title={momo.status === "SUCCESS" ? "Sent" : "Send money"} onClose={onClose}>
        <MomoProgress initial={momo} onSettled={onDone} onClose={onClose}
                      onRetry={() => { setMomo(null); setPin(""); setStep("amount"); setKey(newKey()); }} />
      </Sheet>
    );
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
  const who = to === "momo" ? (
    <div className="who">
      <div className={`avatar sm ${avatarTone(momoName || query)}`}>{initials(momoName || "Mobile Money")}</div>
      <div className="row-main">
        <div className="row-title">{momoName || "Mobile money number"}</div>
        <div className="row-sub num">{network ? channelLabel(network) : ""} · {query.trim()}</div>
      </div>
    </div>
  ) : recipient && (
    <div className="who">
      <div className={`avatar sm ${avatarTone(recipient.fullName)}`}>{initials(recipient.fullName)}</div>
      <div className="row-main">
        <div className="row-title">{recipient.fullName}</div>
        <div className="row-sub num">{recipient.maskedPhone}</div>
      </div>
    </div>
  );

  if (step === "pin" && (recipient || to === "momo")) {
    return (
      <Sheet title="Confirm" onClose={onClose} onBack={back}>
        <form className="form" onSubmit={confirm}>
          {who}
          <div className="summary">
            <div className="summary-row"><span>They receive</span><b className="num">{money(n, currency)}</b></div>
            {note && <div className="summary-row"><span>Note</span><b>{note}</b></div>}
            {to === "momo"
              ? <>
                  <div className="summary-row"><span>Fee ({payoutPercent}%)</span><b className="num">{money(momoFee, currency)}</b></div>
                  <div className="summary-row"><span>Taken from wallet</span><b className="num">{money(n + momoFee, currency)}</b></div>
                </>
              : <div className="summary-row"><span>Fee</span><b>Free</b></div>}
          </div>
          <PinInput value={pin} onChange={setPin} autoFocus showForgot />
          <ErrorBox message={error} />
          <button className="btn lime" disabled={busy || pin.length !== 4}>
            {busy ? "Sending…" : `Send ${money(n, currency)}`}
          </button>
        </form>
      </Sheet>
    );
  }

  if (step === "amount" && (recipient || to === "momo")) {
    return (
      <Sheet title="Send money" onClose={onClose} onBack={back}>
        <form className="form" onSubmit={toPin}>
          {who}
          <AmountInput value={amount} onChange={setAmount} currency={currency} autoFocus />
          <div className="hint">
            Available: <b className="num">{money(balance, currency)}</b>
            {to === "momo" && <> · Fee {payoutPercent}%</>}
          </div>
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
        {mobileMoney && (
          <div className="seg" role="group" aria-label="Send to">
            <button type="button" aria-pressed={to === "wallet"} onClick={() => { setTo("wallet"); setHint(null); setError(null); }}>
              MiniPay user · free
            </button>
            <button type="button" aria-pressed={to === "momo"} onClick={() => { setTo("momo"); setError(null); }}>
              MTN / Orange number
            </button>
          </div>
        )}
        <label className="field">
          <span>{to === "momo" ? "Their MTN or Orange number" : "Recipient's phone number or email"}</span>
          <input className="input" autoComplete="off" inputMode={to === "momo" ? "tel" : "text"}
                 placeholder={to === "momo" ? "6XX XX XX XX" : "+237 6XX XXX XXX or name@email.com"}
                 value={query} onChange={(e) => setQuery(e.target.value)} />
        </label>
        {to === "momo" && (
          <>
            {network && <div className="hint">Network: <b>{channelLabel(network)}</b></div>}
            <label className="field">
              <span>Their name (optional)</span>
              <input className="input" maxLength={60} placeholder="Who is receiving it?" value={momoName}
                     onChange={(e) => setMomoName(e.target.value)} />
            </label>
          </>
        )}
        {hint && <div className="notice">{hint}</div>}
        <ErrorBox message={error} />
        <button className="btn" disabled={busy}>{busy ? "Looking up…" : "Continue"}</button>
      </form>
    </Sheet>
  );
}
