"use client";

import { useRef, useState } from "react";
import { api, avatarTone, errorMessage, initials, money, type Me, type MoneyRequest } from "@/lib/api";
import { ErrorBox, PinInput, Sheet, Success } from "./ui";

export function PayRequestSheet({ me, request, onClose, onDone }: {
  me: Me;
  request: MoneyRequest;
  onClose: () => void;
  onDone: () => void;
}) {
  const [pin, setPin] = useState("");
  const [busy, setBusy] = useState(false);
  const inFlight = useRef(false);
  const [error, setError] = useState<string | null>(null);
  const [paid, setPaid] = useState<MoneyRequest | null>(null);
  const short = request.amount > me.wallet.balance;

  async function confirm(e: React.FormEvent) {
    e.preventDefault();
    // A ref changes at once, unlike state: a 2nd or 3rd fast tap stops here before any request is sent.
    if (inFlight.current) return;
    inFlight.current = true;
    setBusy(true);
    setError(null);
    try {
      setPaid(await api.payRequest(request.id, pin));
      onDone();
    } catch (e) {
      setError(errorMessage(e));
      setPin("");
    } finally {
      inFlight.current = false;
      setBusy(false);
    }
  }

  if (paid) {
    return (
      <Sheet title="Paid" onClose={onClose}>
        <Success title={`Paid ${paid.requesterName}`} amount={paid.amount} currency={paid.currency} onDone={onClose}
                 lines={[["Note", paid.note ?? "—"], ["Reference", (paid.transactionId ?? "").slice(0, 8).toUpperCase()]]} />
      </Sheet>
    );
  }

  return (
    <Sheet title="Pay request" onClose={onClose}>
      <form className="form" onSubmit={confirm}>
        <div className="who">
          <div className={`avatar sm ${avatarTone(request.requesterName)}`}>{initials(request.requesterName)}</div>
          <div className="row-main">
            <div className="row-title">{request.requesterName}</div>
            <div className="row-sub">is asking you for</div>
          </div>
          <b className="num">{money(request.amount, request.currency)}</b>
        </div>
        {request.note && <div className="summary"><div className="summary-row"><span>Note</span><b>{request.note}</b></div></div>}
        {short && <div className="error">Your balance ({money(me.wallet.balance, me.wallet.currency)}) is too low. Add money first.</div>}
        <PinInput value={pin} onChange={setPin} autoFocus showForgot />
        <ErrorBox message={error} />
        <button className="btn lime" disabled={busy || pin.length !== 4}>
          {busy ? "Paying…" : `Pay ${money(request.amount, request.currency)}`}
        </button>
      </form>
    </Sheet>
  );
}
