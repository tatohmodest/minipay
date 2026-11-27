"use client";

import { useState } from "react";
import Link from "next/link";
import { AnimatePresence, motion } from "motion/react";
import { IconCheck, IconReceive, IconSend, IconPlus, IconBank } from "../Icons";
import { PhoneMock, type MockVariant } from "./PhoneMock";

type Feature = {
  key: MockVariant;
  tab: string;
  eyebrow: string;
  title: string;
  text: string;
  points: string[];
  chips: [React.ReactNode, string, string][];
};

const FEATURES: Feature[] = [
  {
    key: "send", tab: "Send money", eyebrow: "Instant · PIN-protected · Free",
    title: "Send to anyone with just a phone number",
    text: "Type a number or an email and we show you who it belongs to before you confirm, so money never goes to the wrong person.",
    points: ["Arrives in seconds", "Confirm with your 4-digit PIN", "Retries never charge twice"],
    chips: [[<IconSend key="i" size={18} />, "Sent to Bob", "FCFA 12,500 · just now"], [<IconCheck key="i" size={18} />, "Name confirmed", "Bob Mbarga · •••• 0002"]],
  },
  {
    key: "receive", tab: "Receive & request", eyebrow: "Share · Request · Get paid",
    title: "Ask for what you're owed, get paid in one tap",
    text: "Share your number, or send a request. It pops up on their phone with Pay and Decline buttons.",
    points: ["Requests show up within seconds", "They pay with their PIN", "Cancel anytime before it's paid"],
    chips: [[<IconReceive key="i" size={18} />, "Request paid", "Alice paid FCFA 3,000"], [<IconCheck key="i" size={18} />, "Taxi share", "Waiting for you · Pay"]],
  },
  {
    key: "topup", tab: "Add money", eyebrow: "Mobile money · Card",
    title: "Top up from mobile money or a card",
    text: "Choose MTN MoMo, Orange Money or a card, pick an amount and your balance updates straight away.",
    points: ["Quick amounts: 5k, 10k, 25k, 50k", "Every top-up on your statement", "No hidden fees"],
    chips: [[<IconPlus key="i" size={18} />, "Money added", "FCFA 25,000 · MTN MoMo"], [<IconCheck key="i" size={18} />, "New balance", "FCFA 25,000"]],
  },
  {
    key: "withdraw", tab: "Withdraw", eyebrow: "Cash out · Any time",
    title: "Cash out to mobile money or your bank",
    text: "Withdraw all or part of your balance whenever you want. You can never withdraw more than you have.",
    points: ["Mobile money or bank account", "PIN locks after 5 wrong tries", "Instant receipt"],
    chips: [[<IconBank key="i" size={18} />, "Withdrawal sent", "FCFA 4,500 · Orange Money"], [<IconCheck key="i" size={18} />, "PIN confirmed", "Your money, your PIN"]],
  },
];

export function FeatureTabs() {
  const [active, setActive] = useState(0);
  const f = FEATURES[active];
  return (
    <>
      <div className="lp-tabs" role="tablist" aria-label="Features">
        {FEATURES.map((x, i) => (
          <button key={x.key} role="tab" aria-selected={i === active} onClick={() => setActive(i)} style={{ position: "relative" }}>
            {x.tab}
            {i === active && <motion.span layoutId="tab-underline" className="tab-underline" transition={{ type: "spring", stiffness: 500, damping: 38 }} />}
          </button>
        ))}
      </div>
      <AnimatePresence mode="wait">
      <motion.div className="lp-feature" role="tabpanel" key={f.key}
                  initial={{ opacity: 0, y: 16 }} animate={{ opacity: 1, y: 0 }} exit={{ opacity: 0, y: -16 }}
                  transition={{ duration: 0.28 }}>
        <div>
          <div className="eyebrow">{f.eyebrow}</div>
          <h3>{f.title}</h3>
          <p>{f.text}</p>
          <ul>
            {f.points.map((p, i) => (
              <motion.li key={p} initial={{ opacity: 0, x: -14 }} animate={{ opacity: 1, x: 0 }} transition={{ delay: 0.15 + i * 0.08 }}>
                <i><IconCheck size={13} /></i>{p}
              </motion.li>
            ))}
          </ul>
          <Link href="/signup" className="btn">Open an account</Link>
        </div>
        <div className="lp-visual">
          <motion.div initial={{ y: 80, opacity: 0 }} animate={{ y: 0, opacity: 1 }} transition={{ type: "spring", stiffness: 120, damping: 18 }}>
            <PhoneMock variant={f.key} />
          </motion.div>
          {f.chips.map(([icon, title, sub], i) => (
            <motion.div key={title} className={`float ${i === 0 ? "v1" : "v2"}`}
                        initial={{ opacity: 0, scale: 0.7, rotate: i === 0 ? -12 : 12 }}
                        animate={{ opacity: 1, scale: 1, rotate: i === 0 ? -4 : 4, y: [0, -8, 0] }}
                        transition={{ delay: 0.3 + i * 0.15, type: "spring", stiffness: 200, damping: 14,
                          y: { duration: 3.5 + i, repeat: Infinity, ease: "easeInOut", delay: 0.8 } }}>
              <span className="ic">{icon}</span>
              <div><b>{title}</b><small>{sub}</small></div>
            </motion.div>
          ))}
        </div>
      </motion.div>
      </AnimatePresence>
    </>
  );
}
