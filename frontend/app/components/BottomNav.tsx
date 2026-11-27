"use client";

import Link from "next/link";
import { usePathname } from "next/navigation";
import { useEffect } from "react";
import { motion } from "motion/react";
import { IconChart, IconHome, IconSend } from "./Icons";

/**
 * Floating dark pill: Home, a big lime Send button in the middle, Statistics.
 * The lighter circle behind the active tab is ONE element with a shared layoutId, so Motion slides it
 * from Home to Statistics instead of making it disappear and reappear.
 */
export const SEND_EVENT = "minipay:send";

/** Lets any page react to the nav's Send button without passing callbacks through the layout. */
export function useSendButton(onSend: () => void) {
  useEffect(() => {
    window.addEventListener(SEND_EVENT, onSend);
    return () => window.removeEventListener(SEND_EVENT, onSend);
  }, [onSend]);
}

export function BottomNav() {
  const onSend = () => window.dispatchEvent(new Event(SEND_EVENT));
  const path = usePathname();
  const item = (href: string, label: string, icon: React.ReactNode) => {
    const active = path === href;
    return (
      <Link href={href} aria-label={label} aria-current={active ? "page" : undefined} className="nav-item">
        {active && <motion.span className="nav-active" layoutId="nav-active" transition={{ type: "spring", stiffness: 500, damping: 34 }} />}
        <motion.span className="nav-icon" whileTap={{ scale: 0.85 }}>{icon}</motion.span>
      </Link>
    );
  };
  return (
    <motion.nav className="bottom-nav" aria-label="Wallet"
                initial={{ y: 100, x: "-50%", opacity: 0 }} animate={{ y: 0, x: "-50%", opacity: 1 }}
                transition={{ type: "spring", stiffness: 260, damping: 24, delay: 0.3 }}>
      {item("/wallet", "Home", <IconHome />)}
      <motion.button className="center" onClick={onSend} aria-label="Send money"
                     whileHover={{ scale: 1.08, rotate: 8 }} whileTap={{ scale: 0.88, rotate: 45 }}>
        <IconSend size={26} />
      </motion.button>
      {item("/wallet/stats", "Statistics", <IconChart />)}
    </motion.nav>
  );
}
