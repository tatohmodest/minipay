"use client";

import { useState } from "react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { api, errorMessage, markUnlocked } from "@/lib/api";
import { AuthLayout } from "../components/AuthLayout";
import { IconArrowRight } from "../components/Icons";
import { OtpForm } from "../components/OtpForm";
import { ErrorBox, PinInput } from "../components/ui";

export default function SignupPage() {
  const router = useRouter();
  const [form, setForm] = useState({ fullName: "", email: "", phone: "", password: "", currency: "XAF" });
  const [pin, setPin] = useState("");
  const [pin2, setPin2] = useState("");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [maskedEmail, setMaskedEmail] = useState<string | null>(null); // set once the code is emailed

  const set = (k: keyof typeof form) => (e: React.ChangeEvent<HTMLInputElement | HTMLSelectElement>) =>
    setForm((f) => ({ ...f, [k]: e.target.value }));

  async function submit(e: React.FormEvent) {
    e.preventDefault();
    if (form.password.length < 8) return setError("Password must be at least 8 characters");
    if (pin.length !== 4) return setError("Choose a 4-digit PIN");
    if (pin !== pin2) return setError("The two PINs don't match");
    setBusy(true);
    setError(null);
    try {
      const res = await api.signup({ ...form, pin });
      setMaskedEmail(res.maskedEmail); // step 2: enter the code
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setBusy(false);
    }
  }

  if (maskedEmail) {
    return (
      <AuthLayout title="Check your email" lead="One last step: confirm it's really your email."
                  foot={<>Wrong email? <button className="link" onClick={() => setMaskedEmail(null)}>Go back</button></>}>
        <OtpForm identifier={form.email} maskedEmail={maskedEmail} onVerified={() => { markUnlocked(); router.replace("/wallet"); }} />
      </AuthLayout>
    );
  }

  return (
    <AuthLayout title="Create your wallet" lead="It takes about a minute. Your wallet is ready the moment you sign up."
                foot={<>Already have an account? <Link href="/login">Sign in</Link></>}>
      <form className="form" onSubmit={submit}>
        <label className="field">
          <span>Full name</span>
          <input className="input" autoComplete="name" required value={form.fullName} onChange={set("fullName")} />
        </label>
        <div className="two">
          <label className="field">
            <span>Phone number</span>
            <input className="input" type="tel" autoComplete="tel" placeholder="+237 6XX…" required
                   value={form.phone} onChange={set("phone")} />
          </label>
          <label className="field">
            <span>Wallet currency</span>
            <select className="input" value={form.currency} onChange={set("currency")}>
              <option value="XAF">XAF (FCFA)</option>
              <option value="USD">USD ($)</option>
              <option value="EUR">EUR (€)</option>
            </select>
          </label>
        </div>
        <label className="field">
          <span>Email</span>
          <input className="input" type="email" autoComplete="email" required value={form.email} onChange={set("email")} />
        </label>
        <label className="field">
          <span>Password (8+ characters)</span>
          <input className="input" type="password" autoComplete="new-password" required minLength={8}
                 value={form.password} onChange={set("password")} />
        </label>
        <div className="two">
          <PinInput value={pin} onChange={setPin} label="4-digit PIN" />
          <PinInput value={pin2} onChange={setPin2} label="Confirm PIN" />
        </div>
        <p className="hint" style={{ margin: 0 }}>Your PIN confirms every payment and withdrawal. Never share it.</p>
        <ErrorBox message={error} />
        <button className="btn" disabled={busy}>{busy ? "Creating…" : <>Create account <IconArrowRight size={18} /></>}</button>
      </form>
    </AuthLayout>
  );
}
