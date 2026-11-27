"use client";

import { useEffect, useRef } from "react";
import { AnimatePresence, motion } from "motion/react";
import { money, openForgotPin, type Channel } from "@/lib/api";
import { IconBack, IconClose } from "./Icons";

/** A modal sheet: slides up from the bottom on phones, centred dialog on larger screens. Esc closes it. */
export function Sheet({ title, onClose, onBack, children }: {
  title: string;
  onClose: () => void;
  onBack?: () => void;
  children: React.ReactNode;
}) {
  const ref = useRef<HTMLDivElement>(null);
  // Keep the latest onClose in a ref so the effect below runs once (on open), not on every render.
  const closeRef = useRef(onClose);
  closeRef.current = onClose;
  useEffect(() => {
    const onKey = (e: KeyboardEvent) => e.key === "Escape" && closeRef.current();
    document.addEventListener("keydown", onKey);
    document.body.style.overflow = "hidden";
    ref.current?.querySelector<HTMLElement>("input, button.btn")?.focus();
    return () => {
      document.removeEventListener("keydown", onKey);
      document.body.style.overflow = "";
    };
  }, []);

  // The sheet springs up from the bottom; the backdrop fades. Wrapping the parent's {open && <XSheet/>}
  // in <AnimatePresence> lets the exit animation (slide back down) play before it's removed.
  // Each step (title) slides in sideways, like moving forward in a native app.
  return (
    <motion.div className="overlay" onMouseDown={(e) => e.target === e.currentTarget && onClose()}
                initial={{ opacity: 0 }} animate={{ opacity: 1 }} exit={{ opacity: 0 }} transition={{ duration: 0.2 }}>
      <motion.div className="sheet" role="dialog" aria-modal="true" aria-label={title} ref={ref}
                  initial={{ y: "100%" }} animate={{ y: 0 }} exit={{ y: "100%" }}
                  transition={{ type: "spring", stiffness: 340, damping: 34 }}
                  drag="y" dragConstraints={{ top: 0, bottom: 0 }} dragElastic={{ top: 0, bottom: 0.6 }}
                  onDragEnd={(_, info) => { if (info.offset.y > 120 || info.velocity.y > 600) onClose(); }}>
        <div className="grabber" />
        <div className="sheet-head">
          {onBack ? (
            <button className="icon-btn" onClick={onBack} aria-label="Back"><IconBack /></button>
          ) : <span style={{ width: 40 }} />}
          <AnimatePresence mode="wait" initial={false}>
            <motion.h3 key={title} initial={{ opacity: 0, y: 6 }} animate={{ opacity: 1, y: 0 }} exit={{ opacity: 0, y: -6 }}
                       transition={{ duration: 0.15 }}>{title}</motion.h3>
          </AnimatePresence>
          <button className="icon-btn" onClick={onClose} aria-label="Close"><IconClose /></button>
        </div>
        <AnimatePresence mode="wait" initial={false}>
          <motion.div key={title} initial={{ opacity: 0, x: 28 }} animate={{ opacity: 1, x: 0 }} exit={{ opacity: 0, x: -28 }}
                      transition={{ type: "spring", stiffness: 420, damping: 36 }}>
            {children}
          </motion.div>
        </AnimatePresence>
      </motion.div>
    </motion.div>
  );
}

export function AmountInput({ value, onChange, currency, autoFocus }: {
  value: string;
  onChange: (v: string) => void;
  currency: string;
  autoFocus?: boolean;
}) {
  return (
    <label className="field">
      <span>Amount ({currency})</span>
      <input
        className="input big num"
        inputMode="numeric"
        autoComplete="off"
        placeholder="0"
        autoFocus={autoFocus}
        value={value}
        // Whole numbers only: digits are kept, everything else (dots, commas, spaces) is dropped.
        onChange={(e) => onChange(e.target.value.replace(/\D/g, "").replace(/^0+(?=\d)/, ""))}
      />
    </label>
  );
}

export function PinInput({ value, onChange, label = "Enter your 4-digit PIN", autoFocus, showForgot }: {
  value: string;
  onChange: (v: string) => void;
  label?: string;
  autoFocus?: boolean;
  /** Show a "Forgot PIN?" link that opens the reset flow. */
  showForgot?: boolean;
}) {
  const ref = useRef<HTMLInputElement>(null);
  // Focus explicitly when the PIN step appears (the autoFocus attribute alone is unreliable here).
  useEffect(() => {
    if (autoFocus) ref.current?.focus();
  }, [autoFocus]);
  return (
    <label className="field">
      <span>{label}</span>
      <input
        ref={ref}
        className="input pin num"
        type="password"
        inputMode="numeric"
        autoComplete="off"
        maxLength={4}
        placeholder="••••"
        value={value}
        onChange={(e) => onChange(e.target.value.replace(/\D/g, "").slice(0, 4))}
      />
      {showForgot && (
        <button type="button" className="link" style={{ justifySelf: "end", fontSize: 12.5 }}
                onClick={(e) => { e.preventDefault(); openForgotPin(); }}>
          Forgot PIN?
        </button>
      )}
    </label>
  );
}

const CHANNELS: Record<Channel, { label: string; short: string; bg: string; fg: string }> = {
  MTN_MOMO: { label: "MTN MoMo", short: "MTN", bg: "#ffcb05", fg: "#1a1a1a" },
  ORANGE_MONEY: { label: "Orange Money", short: "OM", bg: "#ff7900", fg: "#ffffff" },
  CARD: { label: "Card", short: "VISA", bg: "#1a1f71", fg: "#ffffff" },
  BANK: { label: "Bank", short: "BANK", bg: "#334155", fg: "#ffffff" },
};

export function ChannelPicker({ options, value, onChange }: {
  options: Channel[];
  value: Channel;
  onChange: (c: Channel) => void;
}) {
  return (
    <div className="field">
      <span>Method</span>
      <div className="channels">
        {options.map((c) => (
          <motion.button key={c} type="button" className="channel" aria-pressed={value === c} onClick={() => onChange(c)}
                         whileTap={{ scale: 0.95 }} whileHover={{ y: -2 }}>
            <span className="logo" style={{ background: CHANNELS[c].bg, color: CHANNELS[c].fg }}>{CHANNELS[c].short}</span>
            {CHANNELS[c].label}
          </motion.button>
        ))}
      </div>
    </div>
  );
}

export function channelLabel(c: Channel): string {
  return CHANNELS[c].label;
}

export function Success({ title, amount, currency, lines, onDone }: {
  title: string;
  amount: number;
  currency: string;
  lines: [string, string][];
  onDone: () => void;
}) {
  return (
    <div className="form">
      <div className="success">
        {/* Circle pops in with a spring, then the tick draws itself (pathLength 0 -> 1). */}
        <motion.div className="success-ic" initial={{ scale: 0, rotate: -30 }} animate={{ scale: 1, rotate: 0 }}
                    transition={{ type: "spring", stiffness: 420, damping: 16 }}>
          <svg width="34" height="34" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="2.6"
               strokeLinecap="round" strokeLinejoin="round" aria-hidden>
            <motion.path d="M20 6 9 17l-5-5" initial={{ pathLength: 0 }} animate={{ pathLength: 1 }}
                         transition={{ duration: 0.45, delay: 0.25, ease: "easeOut" }} />
          </svg>
        </motion.div>
        <motion.p initial={{ opacity: 0 }} animate={{ opacity: 1 }} transition={{ delay: 0.3 }}>{title}</motion.p>
        <motion.h4 className="num" initial={{ opacity: 0, y: 10 }} animate={{ opacity: 1, y: 0 }} transition={{ delay: 0.38 }}>
          {money(amount, currency)}
        </motion.h4>
      </div>
      <motion.div className="summary" initial="hidden" animate="show"
                  variants={{ hidden: {}, show: { transition: { staggerChildren: 0.06, delayChildren: 0.45 } } }}>
        {lines.map(([k, v]) => (
          <motion.div className="summary-row" key={k}
                      variants={{ hidden: { opacity: 0, x: -10 }, show: { opacity: 1, x: 0 } }}>
            <span>{k}</span><b className="num">{v}</b>
          </motion.div>
        ))}
      </motion.div>
      <motion.button className="btn" onClick={onDone} whileTap={{ scale: 0.97 }}
                     initial={{ opacity: 0 }} animate={{ opacity: 1 }} transition={{ delay: 0.6 }}>Done</motion.button>
    </div>
  );
}

/** Errors slide in with a small shake so they're noticed. */
export function ErrorBox({ message }: { message: string | null }) {
  return (
    <AnimatePresence>
      {message && (
        <motion.div className="error" role="alert" key={message}
                    initial={{ opacity: 0, height: 0, x: 0 }}
                    animate={{ opacity: 1, height: "auto", x: [0, -8, 8, -4, 4, 0] }}
                    exit={{ opacity: 0, height: 0 }} transition={{ duration: 0.35 }}>
          {message}
        </motion.div>
      )}
    </AnimatePresence>
  );
}
