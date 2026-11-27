"use client";

import { useEffect, useRef, useState } from "react";
import { api, errorMessage, type Me } from "@/lib/api";
import { IconArrowRight } from "./Icons";
import { ErrorBox } from "./ui";

/**
 * "Enter the 6-digit code we emailed you". Six boxes that behave like one field: typing moves to the
 * next box, Backspace goes back, and pasting the whole code fills all six.
 */
export function OtpForm({ identifier, maskedEmail, onVerified }: {
  identifier: string;
  maskedEmail: string;
  onVerified: (me: Me) => void;
}) {
  const [digits, setDigits] = useState<string[]>(Array(6).fill(""));
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [info, setInfo] = useState<string | null>(null);
  const [cooldown, setCooldown] = useState(60);
  const refs = useRef<(HTMLInputElement | null)[]>([]);

  useEffect(() => { refs.current[0]?.focus(); }, []);
  useEffect(() => {
    if (cooldown <= 0) return;
    const t = setTimeout(() => setCooldown((c) => c - 1), 1000);
    return () => clearTimeout(t);
  }, [cooldown]);

  const code = digits.join("");

  async function submit(value = code) {
    if (value.length !== 6) return setError("Enter all 6 digits");
    setBusy(true);
    setError(null);
    try {
      onVerified(await api.verifyEmail(identifier, value));
    } catch (e) {
      setError(errorMessage(e));
      setDigits(Array(6).fill(""));
      refs.current[0]?.focus();
      setBusy(false);
    }
  }

  function setAt(i: number, v: string) {
    const clean = v.replace(/\D/g, "");
    if (clean.length > 1) {
      // Pasted the whole code (or most of it)
      const next = clean.slice(0, 6).split("");
      const filled = [...next, ...Array(6 - next.length).fill("")];
      setDigits(filled);
      refs.current[Math.min(next.length, 5)]?.focus();
      if (next.length === 6) void submit(next.join(""));
      return;
    }
    const next = [...digits];
    next[i] = clean;
    setDigits(next);
    if (clean && i < 5) refs.current[i + 1]?.focus();
    if (clean && i === 5 && next.join("").length === 6) void submit(next.join(""));
  }

  async function resend() {
    setError(null);
    setInfo(null);
    try {
      await api.resendCode(identifier);
      setInfo(`A new code is on its way to ${maskedEmail}.`);
      setCooldown(60);
    } catch (e) {
      setError(errorMessage(e));
    }
  }

  return (
    <form className="form" onSubmit={(e) => { e.preventDefault(); void submit(); }}>
      <p className="hint" style={{ margin: 0, fontSize: 14 }}>
        We sent a 6-digit code to <b style={{ color: "var(--text)" }}>{maskedEmail}</b>. It expires in 10 minutes.
      </p>
      <div className="otp" role="group" aria-label="6-digit code">
        {digits.map((d, i) => (
          <input key={i} ref={(el) => { refs.current[i] = el; }} className="input otp-box num" inputMode="numeric"
                 autoComplete={i === 0 ? "one-time-code" : "off"} maxLength={6} value={d}
                 aria-label={`Digit ${i + 1}`}
                 onChange={(e) => setAt(i, e.target.value)}
                 onKeyDown={(e) => { if (e.key === "Backspace" && !digits[i] && i > 0) refs.current[i - 1]?.focus(); }} />
        ))}
      </div>
      <ErrorBox message={error} />
      {info && <div className="notice">{info}</div>}
      <button className="btn" disabled={busy || code.length !== 6}>
        {busy ? "Checking…" : <>Verify email <IconArrowRight size={18} /></>}
      </button>
      <p className="hint" style={{ margin: 0, textAlign: "center" }}>
        Didn&apos;t get it? Check spam, or{" "}
        {cooldown > 0
          ? <span>resend in {cooldown}s</span>
          : <button type="button" className="link" onClick={resend}>send a new code</button>}
      </p>
    </form>
  );
}
