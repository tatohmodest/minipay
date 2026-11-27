"use client";

import { useCallback, useEffect, useRef, useState } from "react";
import { useRouter } from "next/navigation";
import { AnimatePresence, motion, useAnimationControls } from "motion/react";
import {
  FORGOT_PIN_EVENT, api, avatarTone, clearUnlocked, errorMessage, initials, markUnlocked, wasUnlocked, type Me,
} from "@/lib/api";
import { IconBack, IconSparkle } from "./Icons";

/** Away from the app for longer than this -> ask for the PIN again. Short, so a quick app switch is fine. */
const GRACE_MS = 10_000;

type Mode = "pin" | "forgot" | "reset";

/**
 * Banking-app style lock. The PIN screen covers the wallet:
 *   - when the app is opened fresh (sessionStorage is empty after the app/tab was closed), and
 *   - when the user comes back after more than GRACE_MS in another app/tab.
 * The PIN is checked by the SERVER (POST /api/session/unlock), so wrong tries count toward the same
 * 5-attempt lockout as payments.
 * "Forgot PIN?" (here, or from any PIN field via FORGOT_PIN_EVENT) emails a code; code + new PIN resets it.
 */
export function AppLock({ me }: { me: Me }) {
  const router = useRouter();
  const [open, setOpen] = useState(false);
  const [mode, setMode] = useState<Mode>("pin");
  const [pin, setPin] = useState("");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [maskedEmail, setMaskedEmail] = useState("");
  const [code, setCode] = useState("");
  const [newPin, setNewPin] = useState("");
  const [newPin2, setNewPin2] = useState("");
  const hiddenAt = useRef<number | null>(null);
  const shake = useAnimationControls();

  const lock = useCallback(() => {
    setPin(""); setError(null); setMode("pin"); setOpen(true);
  }, []);

  // Cold start: lock unless the user just signed in / unlocked in this app session.
  useEffect(() => {
    if (!wasUnlocked()) lock();
  }, [lock]);

  // Leaving and coming back.
  useEffect(() => {
    const onVisibility = () => {
      if (document.visibilityState === "hidden") {
        hiddenAt.current = Date.now();
      } else if (hiddenAt.current !== null && Date.now() - hiddenAt.current > GRACE_MS) {
        lock();
      }
    };
    document.addEventListener("visibilitychange", onVisibility);
    return () => document.removeEventListener("visibilitychange", onVisibility);
  }, [lock]);

  // "Forgot PIN?" from a payment sheet opens this overlay straight in forgot mode.
  useEffect(() => {
    const onForgot = () => { setError(null); setMode("forgot"); setOpen(true); };
    window.addEventListener(FORGOT_PIN_EVENT, onForgot);
    return () => window.removeEventListener(FORGOT_PIN_EVENT, onForgot);
  }, []);

  useEffect(() => {
    document.body.style.overflow = open ? "hidden" : "";
    return () => { document.body.style.overflow = ""; };
  }, [open]);

  const submit = useCallback(async (value: string) => {
    setBusy(true);
    setError(null);
    try {
      await api.unlock(value);
      markUnlocked();
      setOpen(false);
      setPin("");
    } catch (e) {
      setError(errorMessage(e));
      setPin("");
      void shake.start({ x: [0, -14, 14, -10, 10, -4, 0], transition: { duration: 0.45 } });
    } finally {
      setBusy(false);
    }
  }, [shake]);

  // The current PIN also lives in a ref, so the server call happens HERE, once. (Calling it inside a
  // setPin(updater) would be a bug: React may run updaters twice, which sent two wrong-PIN attempts.)
  const pinRef = useRef("");
  useEffect(() => { pinRef.current = pin; }, [pin]);

  const press = useCallback((d: string) => {
    if (busy || pinRef.current.length >= 4) return;
    setError(null);
    const next = pinRef.current + d;
    pinRef.current = next;
    setPin(next);
    if (next.length === 4) void submit(next);
  }, [busy, submit]);

  useEffect(() => {
    if (!open || mode !== "pin") return;
    const onKey = (e: KeyboardEvent) => {
      if (/^\d$/.test(e.key)) press(e.key);
      else if (e.key === "Backspace") setPin((p) => p.slice(0, -1));
    };
    window.addEventListener("keydown", onKey);
    return () => window.removeEventListener("keydown", onKey);
  }, [open, mode, press]);

  async function sendCode() {
    setBusy(true);
    setError(null);
    try {
      const res = await api.forgotPin();
      setMaskedEmail(res.maskedEmail);
      setCode(""); setNewPin(""); setNewPin2("");
      setMode("reset");
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setBusy(false);
    }
  }

  async function resetPin(e: React.FormEvent) {
    e.preventDefault();
    if (!/^\d{6}$/.test(code)) return setError("Enter the 6-digit code from the email");
    if (!/^\d{4}$/.test(newPin)) return setError("Choose a 4-digit PIN");
    if (newPin !== newPin2) return setError("The two PINs don't match");
    setBusy(true);
    setError(null);
    try {
      await api.resetPin(code, newPin);
      markUnlocked();
      setOpen(false);
      setMode("pin");
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setBusy(false);
    }
  }

  async function signOut() {
    clearUnlocked();
    try { await api.logout(); } finally { router.replace("/login"); }
  }

  const digits = (v: string, max: number) => v.replace(/\D/g, "").slice(0, max);

  return (
    <AnimatePresence>
      {open && (
        <motion.div className="lock" role="dialog" aria-modal="true"
                    aria-label={mode === "pin" ? "Enter your PIN to unlock" : "Reset your PIN"}
                    initial={{ opacity: 0 }} animate={{ opacity: 1 }} exit={{ opacity: 0, scale: 1.04 }}
                    transition={{ duration: 0.25 }}>
          <AnimatePresence mode="wait">
            <motion.div key={mode} className="lock-inner" initial={{ y: 30, opacity: 0 }} animate={{ y: 0, opacity: 1 }}
                        exit={{ y: -20, opacity: 0 }} transition={{ type: "spring", stiffness: 260, damping: 24 }}>
              <div className="lock-brand"><span className="brand-mark"><IconSparkle size={16} /></span>MiniPay</div>
              <motion.div className={`avatar lg ${avatarTone(me.fullName)}`} initial={{ scale: 0.6 }} animate={{ scale: 1 }}
                          transition={{ type: "spring", stiffness: 400, damping: 18, delay: 0.1 }}>
                {initials(me.fullName)}
              </motion.div>

              {mode === "pin" && (
                <>
                  <h2>Welcome back, {me.fullName.split(" ")[0]}</h2>
                  <p>Enter your PIN to unlock</p>
                  <motion.div className="lock-dots" animate={shake} aria-live="polite" aria-label={`${pin.length} of 4 digits entered`}>
                    {[0, 1, 2, 3].map((i) => (
                      <motion.span key={i} className={i < pin.length ? "on" : ""}
                                   animate={{ scale: i < pin.length ? [1, 1.35, 1] : 1 }} transition={{ duration: 0.2 }} />
                    ))}
                  </motion.div>
                  <div className="lock-error" role="alert">{error ?? (busy ? "Checking…" : "")}</div>
                  <div className="keypad">
                    {["1", "2", "3", "4", "5", "6", "7", "8", "9"].map((d) => (
                      <motion.button key={d} whileTap={{ scale: 0.88 }} onClick={() => press(d)} disabled={busy}>{d}</motion.button>
                    ))}
                    <button className="ghost" onClick={signOut}>Sign out</button>
                    <motion.button whileTap={{ scale: 0.88 }} onClick={() => press("0")} disabled={busy}>0</motion.button>
                    <motion.button whileTap={{ scale: 0.88 }} className="ghost" aria-label="Delete last digit"
                                   onClick={() => setPin((p) => p.slice(0, -1))} disabled={busy}>
                      <IconBack size={22} />
                    </motion.button>
                  </div>
                  <button className="lock-link" onClick={() => { setError(null); setMode("forgot"); }}>Forgot PIN?</button>
                </>
              )}

              {mode === "forgot" && (
                <>
                  <h2>Forgot your PIN?</h2>
                  <p>We&apos;ll email a 6-digit code to the address on your account. Enter it with a new PIN.</p>
                  <div className="lock-error" role="alert" style={{ marginTop: 14 }}>{error ?? ""}</div>
                  <button className="btn lime" style={{ marginTop: 6 }} onClick={sendCode} disabled={busy}>
                    {busy ? "Sending…" : "Email me a code"}
                  </button>
                  <button className="lock-link" onClick={() => { setError(null); setMode("pin"); }}>Back</button>
                </>
              )}

              {mode === "reset" && (
                <form className="lock-form" onSubmit={resetPin}>
                  <h2>Choose a new PIN</h2>
                  <p>Code sent to <b>{maskedEmail}</b>. It expires in 10 minutes.</p>
                  <input className="input lock-input" inputMode="numeric" autoComplete="one-time-code" placeholder="6-digit code"
                         aria-label="6-digit code" value={code} onChange={(e) => setCode(digits(e.target.value, 6))} autoFocus />
                  <div className="two">
                    <input className="input lock-input" type="password" inputMode="numeric" placeholder="New PIN"
                           aria-label="New PIN" value={newPin} onChange={(e) => setNewPin(digits(e.target.value, 4))} />
                    <input className="input lock-input" type="password" inputMode="numeric" placeholder="Repeat PIN"
                           aria-label="Repeat new PIN" value={newPin2} onChange={(e) => setNewPin2(digits(e.target.value, 4))} />
                  </div>
                  <div className="lock-error" role="alert">{error ?? ""}</div>
                  <button className="btn lime" disabled={busy}>{busy ? "Saving…" : "Save new PIN"}</button>
                  <button type="button" className="lock-link" onClick={sendCode} disabled={busy}>Send a new code</button>
                </form>
              )}
            </motion.div>
          </AnimatePresence>
        </motion.div>
      )}
    </AnimatePresence>
  );
}
