"use client";

import { useState } from "react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { ApiError, api, clearUnlocked, errorMessage, markUnlocked, type Me } from "@/lib/api";
import { AuthLayout } from "../components/AuthLayout";
import { IconArrowRight } from "../components/Icons";
import { OtpForm } from "../components/OtpForm";
import { ErrorBox } from "../components/ui";

export default function LoginPage() {
  const router = useRouter();
  const [identifier, setIdentifier] = useState("");
  const [password, setPassword] = useState("");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [verifyFor, setVerifyFor] = useState<string | null>(null); // masked email when a code is needed
  // Forgot password: "ask" (enter email/phone) -> "reset" (code + new password) -> back to sign-in.
  const [forgot, setForgot] = useState<null | "ask" | "reset">(null);
  const [code, setCode] = useState("");
  const [newPassword, setNewPassword] = useState("");
  const [notice, setNotice] = useState<string | null>(null);

  async function requestReset(e: React.FormEvent) {
    e.preventDefault();
    setBusy(true);
    setError(null);
    try {
      await api.forgotPassword(identifier);
      setCode(""); setNewPassword("");
      setForgot("reset");
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setBusy(false);
    }
  }

  async function saveNewPassword(e: React.FormEvent) {
    e.preventDefault();
    if (!/^\d{6}$/.test(code)) return setError("Enter the 6-digit code from the email");
    if (newPassword.length < 8) return setError("Password must be at least 8 characters");
    setBusy(true);
    setError(null);
    try {
      await api.resetPassword(identifier, code, newPassword);
      setForgot(null);
      setPassword("");
      setNotice("Password changed. Sign in with your new password.");
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setBusy(false);
    }
  }

  // Like a banking app: after the password, the wallet still asks for the 4-digit PIN (AppLock), so a
  // stolen password alone can't open it. Admins have no wallet PIN screen.
  const go = (me: Me) => {
    clearUnlocked();
    if (me.role === "ADMIN") markUnlocked();
    router.replace(me.role === "ADMIN" ? "/admin" : "/wallet");
  };

  async function submit(e: React.FormEvent) {
    e.preventDefault();
    setBusy(true);
    setError(null);
    try {
      go(await api.login(identifier, password));
    } catch (e) {
      if (e instanceof ApiError && e.problem.maskedEmail) {
        // Account exists but the email was never confirmed: send a fresh code and ask for it.
        try { await api.resendCode(identifier); } catch { /* a code was sent less than a minute ago */ }
        setVerifyFor(e.problem.maskedEmail);
      } else {
        setError(errorMessage(e));
      }
      setBusy(false);
    }
  }

  if (verifyFor) {
    return (
      <AuthLayout title="Check your email" lead="Confirm your email to finish signing in."
                  foot={<button className="link" onClick={() => setVerifyFor(null)}>Use a different account</button>}>
        <OtpForm identifier={identifier} maskedEmail={verifyFor} onVerified={go} />
      </AuthLayout>
    );
  }

  if (forgot === "ask") {
    return (
      <AuthLayout title="Reset your password" lead="Enter your email or phone number and we'll email you a code."
                  foot={<button className="link" onClick={() => { setForgot(null); setError(null); }}>Back to sign in</button>}>
        <form className="form" onSubmit={requestReset}>
          <label className="field">
            <span>Phone number or email</span>
            <input className="input" autoComplete="username" required value={identifier} autoFocus
                   onChange={(e) => setIdentifier(e.target.value)} />
          </label>
          <ErrorBox message={error} />
          <button className="btn" disabled={busy}>{busy ? "Sending…" : <>Email me a code <IconArrowRight size={18} /></>}</button>
        </form>
      </AuthLayout>
    );
  }

  if (forgot === "reset") {
    return (
      <AuthLayout title="Choose a new password" lead="If an account matches, a 6-digit code is on its way. It expires in 10 minutes."
                  foot={<button className="link" onClick={() => { setForgot("ask"); setError(null); }}>Didn&apos;t get it? Try again</button>}>
        <form className="form" onSubmit={saveNewPassword}>
          <label className="field">
            <span>6-digit code</span>
            <input className="input" inputMode="numeric" autoComplete="one-time-code" required value={code} autoFocus
                   onChange={(e) => setCode(e.target.value.replace(/\D/g, "").slice(0, 6))} />
          </label>
          <label className="field">
            <span>New password (8+ characters)</span>
            <input className="input" type="password" autoComplete="new-password" required minLength={8} value={newPassword}
                   onChange={(e) => setNewPassword(e.target.value)} />
          </label>
          <ErrorBox message={error} />
          <button className="btn" disabled={busy}>{busy ? "Saving…" : <>Save new password <IconArrowRight size={18} /></>}</button>
        </form>
      </AuthLayout>
    );
  }

  return (
    <AuthLayout title="Welcome back" lead="Sign in to send, receive and manage your money."
                foot={<>New to MiniPay? <Link href="/signup">Create an account</Link></>}>
      <form className="form" onSubmit={submit}>
        {notice && <div className="notice">{notice}</div>}
        <label className="field">
          <span>Phone number or email</span>
          <input className="input" autoComplete="username" required value={identifier}
                 onChange={(e) => setIdentifier(e.target.value)} />
        </label>
        <label className="field">
          <span>Password</span>
          <input className="input" type="password" autoComplete="current-password" required value={password}
                 onChange={(e) => setPassword(e.target.value)} />
          <button type="button" className="link" style={{ justifySelf: "end", fontSize: 12.5 }}
                  onClick={(e) => { e.preventDefault(); setError(null); setNotice(null); setForgot("ask"); }}>
            Forgot password?
          </button>
        </label>
        <ErrorBox message={error} />
        <button className="btn" disabled={busy}>{busy ? "Signing in…" : <>Sign in <IconArrowRight size={18} /></>}</button>
      </form>
    </AuthLayout>
  );
}
