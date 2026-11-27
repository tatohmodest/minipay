"use client";

import { motion } from "motion/react";
import { IconContactless, IconEye, IconEyeOff, IconSparkle } from "./Icons";
import { AnimatedMoney } from "./motion";

/** The dark wallet card with the lime side panel. Used in the app and on the landing page's phone mockup. */
export function BalanceCard({ name, balance, currency, number, hidden = false, onToggle }: {
  name: string;
  balance: number;
  currency: string;
  number: string;
  hidden?: boolean;
  onToggle?: () => void;
}) {
  return (
    <motion.section className="bcard" aria-label="Wallet balance"
                    initial={{ opacity: 0, y: 20, rotateX: 12 }} animate={{ opacity: 1, y: 0, rotateX: 0 }}
                    whileHover={{ rotateX: 4, rotateY: -4, y: -2 }} whileTap={{ scale: 0.99 }}
                    transition={{ type: "spring", stiffness: 220, damping: 22 }}
                    style={{ transformPerspective: 900 }}>
      <motion.span className="sparkle" aria-hidden animate={{ rotate: [0, 90, 180], scale: [1, 1.3, 1] }}
                   transition={{ duration: 4, repeat: Infinity, ease: "easeInOut" }}>
        <IconSparkle size={16} />
      </motion.span>
      <div className="bcard-main">
        <div className="bcard-brand">MINIPAY</div>
        <div className="bcard-label">
          Balance
          {onToggle && (
            <button onClick={onToggle} aria-label={hidden ? "Show balance" : "Hide balance"}>
              {hidden ? <IconEyeOff size={15} /> : <IconEye size={15} />}
            </button>
          )}
        </div>
        <div className="bcard-amount num">
          {hidden ? "••••••" : <AnimatedMoney value={balance} currency={currency} />}
        </div>
        <div className="bcard-number num">•••• •••• •••• {number}</div>
        <div className="bcard-foot">
          <b>{name}</b>
          <span>{currency} wallet</span>
        </div>
      </div>
      <div className="bcard-side" aria-hidden>
        <motion.span animate={{ opacity: [0.5, 1, 0.5] }} transition={{ duration: 2.4, repeat: Infinity }} style={{ display: "grid" }}>
          <IconContactless size={26} />
        </motion.span>
      </div>
    </motion.section>
  );
}
