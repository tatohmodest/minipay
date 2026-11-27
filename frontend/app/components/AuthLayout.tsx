"use client";

import { useEffect } from "react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { motion } from "motion/react";
import { api } from "@/lib/api";
import { IconArrowRight, IconReceive, IconSparkle } from "./Icons";

/** Split screen: lime brand panel on the left (on top on phones), the form on the right. */
export function AuthLayout({ title, lead, children, foot }: {
  title: string;
  lead: string;
  children: React.ReactNode;
  foot: React.ReactNode;
}) {
  const router = useRouter();
  // Already signed in? Go straight to the wallet.
  useEffect(() => {
    api.me().then((m) => router.replace(m.role === "ADMIN" ? "/admin" : "/wallet")).catch(() => {});
  }, [router]);

  return (
    <main className="auth">
      <aside className="auth-art">
        <Link href="/" className="brand"><span className="brand-mark"><IconSparkle size={16} /></span>MiniPay</Link>
        <div className="art-stage" aria-hidden>
          <motion.div className="art-card" initial={{ opacity: 0, y: 40, rotate: -2 }}
                      animate={{ opacity: 1, y: [0, -10, 0], rotate: -8 }}
                      transition={{ opacity: { duration: 0.5 }, rotate: { type: "spring", stiffness: 80, damping: 12 },
                        y: { duration: 5, repeat: Infinity, ease: "easeInOut", delay: 0.6 } }}>
            <span style={{ fontWeight: 800, letterSpacing: ".12em", fontSize: 12 }}>MINIPAY</span>
            <b>FCFA 254,530</b>
            <small>•••• •••• •••• 7281</small>
          </motion.div>
          <motion.div className="art-chip" style={{ left: "6%", top: 6 }} initial={{ opacity: 0, x: -30 }}
                      animate={{ opacity: 1, x: 0, y: [0, 8, 0] }}
                      transition={{ delay: 0.3, y: { duration: 4, repeat: Infinity, ease: "easeInOut" } }}>
            <span className="avatar c2">BM</span>
            <div>+FCFA 12,500<br /><small style={{ fontWeight: 500, color: "var(--muted)" }}>from Bob</small></div>
          </motion.div>
          <motion.div className="art-chip" style={{ right: "4%", bottom: 10 }} initial={{ opacity: 0, x: 30 }}
                      animate={{ opacity: 1, x: 0, y: [0, -8, 0] }}
                      transition={{ delay: 0.45, y: { duration: 4.5, repeat: Infinity, ease: "easeInOut" } }}>
            <span className="avatar c0"><IconReceive size={14} /></span>
            <div>Request paid<br /><small style={{ fontWeight: 500, color: "var(--muted)" }}>Taxi share</small></div>
          </motion.div>
          <motion.span className="art-coin" style={{ right: "14%", top: 0 }}
                       animate={{ rotateY: [0, 360] }} transition={{ duration: 3, repeat: Infinity, ease: "linear" }}>₣</motion.span>
          <motion.span className="art-coin" style={{ left: "10%", bottom: 30, width: 34, height: 34, fontSize: 13 }}
                       animate={{ rotateY: [0, 360] }} transition={{ duration: 3.6, repeat: Infinity, ease: "linear", delay: 1 }}>$</motion.span>
        </div>
        <h1>Banking made for how you <span className="arrow"><IconArrowRight size={18} /></span> move money</h1>
        <p>Send, receive and track every franc from one simple wallet.</p>
      </aside>
      <section className="auth-form">
        <motion.div className="auth-box" initial={{ opacity: 0, x: 30 }} animate={{ opacity: 1, x: 0 }}
                    transition={{ type: "spring", stiffness: 160, damping: 22 }}>
          <h2>{title}</h2>
          <p className="lead">{lead}</p>
          {children}
          <p className="auth-foot">{foot}</p>
        </motion.div>
      </section>
    </main>
  );
}
